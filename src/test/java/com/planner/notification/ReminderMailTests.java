package com.planner.notification;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.support.TestAccounts;
import com.planner.user.User;
import com.planner.user.UserRepository;

// 메일을 켠 서버(planner.mail.enabled=true)에서 알림 메일이 나가는 길을 확인한다.
// 진짜 메일 서버 대신, 보낸 메일을 목록에 모아 두기만 하는 가짜 메일 발송기를 쓴다
@SpringBootTest(properties = "planner.mail.enabled=true")
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
@Import(ReminderMailTests.FakeMailConfig.class)
class ReminderMailTests {

    // 가짜 메일 발송기를 스프링에 등록한다. 진짜 발송기 대신 이것이 ReminderMailer 에 들어간다
    @TestConfiguration
    static class FakeMailConfig {

        @Bean
        FakeMailSender fakeMailSender() {
            return new FakeMailSender();
        }
    }

    // 보내는 대신 목록에 모은다. fail 을 true 로 바꾸면 메일 서버가 거절한 것처럼 오류를 낸다
    static class FakeMailSender extends JavaMailSenderImpl {

        final List<SimpleMailMessage> sent = new CopyOnWriteArrayList<>();
        volatile boolean fail;

        @Override
        public void send(SimpleMailMessage... messages) {
            if (fail) {
                throw new MailSendException("일부러 낸 오류");
            }
            sent.addAll(List.of(messages));
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ReminderService reminderService;

    @Autowired
    private ReminderMailer reminderMailer;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FakeMailSender fakeMailSender;

    @Autowired
    private ScheduleRepository scheduleRepository;

    @AfterEach
    void reset() {
        reminderService.sendDueReminders(LocalDateTime.of(2999, 12, 31, 23, 59));
        fakeMailSender.sent.clear();
        fakeMailSender.fail = false;
    }

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private void createSchedule(MockHttpSession session, String date, String start, String title) throws Exception {
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"" + date + "\",\"startTime\":\"" + start + "\",\"endTime\":\"\",\"title\":\""
                                + title + "\",\"remindMinutes\":10}"))
                .andExpect(status().isCreated());
    }

    private void turnOnEmail(String email) {
        User user = userRepository.findByEmail(email).orElseThrow();
        user.changeEmailNotify(true);
        userRepository.save(user);
    }

    @Test
    void mailGoesOnlyToPeopleWhoTurnedItOn() throws Exception {
        assertThat(reminderMailer.isAvailable()).isTrue();

        MockHttpSession on = TestAccounts.surveyed(mvc, "mail-on@example.com", "켬", "STUDENT", "SOLO");
        MockHttpSession off = TestAccounts.surveyed(mvc, "mail-off@example.com", "끔", "STUDENT", "SOLO");
        turnOnEmail("mail-on@example.com");
        createSchedule(on, "2032-01-10", "09:00", "아침 회의");
        createSchedule(off, "2032-01-10", "09:00", "아침 수업");

        reminderService.sendDueReminders(LocalDateTime.of(2032, 1, 10, 8, 50));

        // 두 사람 모두 화면 안 알림은 생긴다
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userIdOf(on))).hasSize(1);
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userIdOf(off))).hasSize(1);

        // 메일은 켠 사람에게만
        assertThat(fakeMailSender.sent).hasSize(1);
        SimpleMailMessage mail = fakeMailSender.sent.get(0);
        assertThat(mail.getTo()).containsExactly("mail-on@example.com");
        assertThat(mail.getSubject()).isEqualTo("[스마트 플래너] 일정 알림");
        assertThat(mail.getText()).startsWith("10분 뒤 일정: 1월 10일 09:00 아침 회의");
    }

    // Codex 18번: 알림 작업은 한 차례를 시작한 시각(now) 하나로 "늦었는지"를 판단했다. 앞의 메일들이 오래 걸려(한 통에 최대 5초)
    // 이 일정의 메일을 보낼 차례가 됐을 때 이미 일정이 시작했어도 메일이 갔다.
    // 이제는 메일마다 보내기 직전에 시계를 다시 본다. 여기서는 실제 시계(지금)보다 과거의 일정으로 그 순간을 흉내 낸다:
    // 작업이 시작한 09:55 에는 아직 시작 전이라 화면 알림은 생기지만, 메일을 보내려는 지금은 이미 지난 일정이다
    @Test
    void mailIsSkippedWhenTheScheduleStartedBeforeItsTurn() throws Exception {
        MockHttpSession on = TestAccounts.surveyed(mvc, "mail-late@example.com", "늦은메일", "STUDENT", "SOLO");
        turnOnEmail("mail-late@example.com");
        // 알릴 시각이 이미 지난 알림은 API 가 받지 않으므로(독립 리뷰 E3), 그 전에 만들어 둔 일정처럼 DB 에 바로 넣는다
        scheduleRepository.save(new Schedule(userIdOf(on), LocalDate.of(2020, 1, 10), LocalTime.of(10, 0), null,
                "이미 시작한 일정", 10, false));

        reminderService.sendDueReminders(LocalDateTime.of(2020, 1, 10, 9, 55));

        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userIdOf(on))).hasSize(1);
        assertThat(fakeMailSender.sent).isEmpty();
    }

    @Test
    void failedMailKeepsTheNotificationAndIsNotRetried() throws Exception {
        MockHttpSession on = TestAccounts.surveyed(mvc, "mail-fail@example.com", "실패", "STUDENT", "SOLO");
        turnOnEmail("mail-fail@example.com");
        createSchedule(on, "2032-02-10", "09:00", "병원");
        fakeMailSender.fail = true;

        reminderService.sendDueReminders(LocalDateTime.of(2032, 2, 10, 8, 50));
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userIdOf(on))).hasSize(1);

        // 메일 서버가 돌아와도 같은 알림 메일을 다시 보내지 않는다
        fakeMailSender.fail = false;
        reminderService.sendDueReminders(LocalDateTime.of(2032, 2, 10, 8, 51));
        assertThat(fakeMailSender.sent).isEmpty();
    }

}

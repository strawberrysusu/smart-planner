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

@SpringBootTest(properties = "planner.mail.enabled=true")
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
@Import(ReminderMailTests.FakeMailConfig.class)
class ReminderMailTests {

    @TestConfiguration
    static class FakeMailConfig {

        @Bean
        FakeMailSender fakeMailSender() {
            return new FakeMailSender();
        }
    }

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

        // 가입·이메일 로그인 인증번호는 HTML 메일(MimeMessage)로 보내므로, 보낸 것으로 처리해요.
        @Override
        public void send(jakarta.mail.internet.MimeMessage message) {
            if (fail) {
                throw new MailSendException("일부러 낸 오류");
            }
        }

        @Override
        public void send(jakarta.mail.internet.MimeMessage... messages) {
            for (jakarta.mail.internet.MimeMessage message : messages) send(message);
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

        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userIdOf(on))).hasSize(1);
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userIdOf(off))).hasSize(1);

        assertThat(fakeMailSender.sent).hasSize(1);
        SimpleMailMessage mail = fakeMailSender.sent.get(0);
        assertThat(mail.getTo()).containsExactly("mail-on@example.com");
        assertThat(mail.getSubject()).isEqualTo("[스마트 플래너] 일정 알림");
        assertThat(mail.getText()).startsWith("일정 알림 · 1월 10일 09:00 아침 회의");
    }

    @Test
    void mailIsSkippedWhenTheScheduleStartedBeforeItsTurn() throws Exception {
        MockHttpSession on = TestAccounts.surveyed(mvc, "mail-late@example.com", "늦은메일", "STUDENT", "SOLO");
        turnOnEmail("mail-late@example.com");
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

        fakeMailSender.fail = false;
        reminderService.sendDueReminders(LocalDateTime.of(2032, 2, 10, 8, 51));
        assertThat(fakeMailSender.sent).isEmpty();
    }

}

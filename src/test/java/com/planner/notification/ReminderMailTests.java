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
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.account.AccountDeletionService;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.support.TestAccounts;
import com.planner.task.Task;
import com.planner.task.TaskRepository;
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

    @Autowired
    private ExtraReminderRepository extras;

    @Autowired
    private AccountDeletionService accounts;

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
    void recoveryDeliversMissedPrimaryAndExtraOnceOnlyForUpcomingSchedules() {
        User user = new User("recover-reminders@example.com", "not-a-login", "복구");
        user.changeEmailNotify(true);
        Long owner = userRepository.save(user).getId();
        LocalDate day = LocalDate.of(2037, 1, 10);
        Schedule upcoming = scheduleRepository.save(new Schedule(owner, day, LocalTime.of(9, 0), null, "예정", 30, true));
        Schedule past = scheduleRepository.save(new Schedule(owner, day, LocalTime.of(8, 57), null, "시작함", 30, true));
        extras.save(new ExtraReminder(upcoming, 10));
        extras.save(new ExtraReminder(past, 10));

        accounts.requestDeletion(owner);
        reminderService.sendDueReminders(day.atTime(8, 51));
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(owner)).isEmpty();
        assertThat(fakeMailSender.sent).isEmpty();
        assertThat(scheduleRepository.findById(upcoming.getId()).orElseThrow().getRemindedAt()).isNull();

        accounts.restore(owner, userRepository.findById(owner).orElseThrow().getSessionVersion());
        reminderService.sendDueReminders(day.atTime(8, 57));
        reminderService.sendDueReminders(day.atTime(8, 58));
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(owner))
                .allMatch(n -> upcoming.getId().equals(n.getScheduleId()) && n.mailState() == Notification.MailState.SENT)
                .extracting(Notification::leadMinutes).containsExactlyInAnyOrder(30, 10);
        assertThat(fakeMailSender.sent).hasSize(2).allSatisfy(mail -> {
            assertThat(mail.getTo()).containsExactly(user.getEmail());
            assertThat(mail.getText()).contains("예정").doesNotContain("시작함");
        });
    }

    @Test
    void pendingOwnersDoNotOccupyTheFirstPageOfEitherReminderQueue() {
        Long pending = userRepository.save(new User("pending-page@example.com", "not-a-login", "대기")).getId();
        Long active = userRepository.save(new User("active-page@example.com", "not-a-login", "활성")).getId();
        LocalDate day = LocalDate.of(2037, 2, 10);
        for (Long owner : List.of(pending, active)) {
            Schedule s = scheduleRepository.save(new Schedule(owner, day, LocalTime.of(10, 0), null, "회의", 30, true));
            extras.save(new ExtraReminder(s, 10));
        }
        accounts.requestDeletion(pending);
        PageRequest first = PageRequest.of(0, 1);
        assertThat(scheduleRepository.findDueReminders(day.atTime(9, 50), first))
                .extracting(Schedule::getUserId).containsExactly(active);
        assertThat(extras.candidates(10, 0, day, LocalTime.of(9, 50), day, LocalTime.of(10, 0), first))
                .extracting(ExtraReminderRepository.Candidate::getUserId).containsExactly(active);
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
    void failedMailRetriesWithoutDuplicatingTheNotification() throws Exception {
        MockHttpSession on = TestAccounts.surveyed(mvc, "mail-fail@example.com", "실패", "STUDENT", "SOLO");
        turnOnEmail("mail-fail@example.com");
        createSchedule(on, "2032-02-10", "09:00", "병원");
        fakeMailSender.fail = true;

        reminderService.sendDueReminders(LocalDateTime.of(2032, 2, 10, 8, 50));
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userIdOf(on))).hasSize(1);

        fakeMailSender.fail = false;
        LocalDateTime retry = LocalDateTime.of(2032, 2, 10, 8, 51);
        reminderService.sendDueReminders(retry.minusSeconds(1));
        assertThat(fakeMailSender.sent).isEmpty();
        reminderService.sendDueReminders(retry);
        reminderService.sendDueReminders(retry.plusMinutes(1));
        assertThat(fakeMailSender.sent).hasSize(1);
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userIdOf(on))).singleElement()
                .satisfies(n -> {
                    assertThat(n.mailState()).isEqualTo(Notification.MailState.SENT);
                    assertThat(n.mailAttempts()).isEqualTo(2);
                });
    }

    @Autowired
    private TaskReminderService taskReminders;

    @Autowired
    private TaskRepository tasks;

    @Test
    void taskRetriesStopAfterFiveAttempts() throws Exception {
        String email = "mail-task@example.com";
        long id = userIdOf(TestAccounts.surveyed(mvc, email, "마감", "STUDENT", "SOLO"));
        turnOnEmail(email);
        LocalDateTime now = LocalDateTime.of(2032, 3, 10, 9, 0);
        tasks.save(new Task(id, "task-mail", "list-mail", "제안서", "", now.toLocalDate(),
                "focus", 1.0, false, false, 1700000000L, "[]"));
        fakeMailSender.fail = true;
        for (int minute : new int[]{0, 1, 3, 7, 15}) {
            taskReminders.sendDueTaskReminders(now.plusMinutes(minute));
        }
        fakeMailSender.fail = false;
        taskReminders.sendDueTaskReminders(now.plusHours(1));
        assertThat(fakeMailSender.sent).isEmpty();
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(id)).singleElement()
                .satisfies(n -> {
                    assertThat(n.mailState()).isEqualTo(Notification.MailState.FAILED);
                    assertThat(n.mailAttempts()).isEqualTo(5);
                });
    }

    @Test
    void optingOutCancelsRetry() throws Exception {
        String email = "mail-cancel@example.com";
        var session = TestAccounts.surveyed(mvc, email, "취소", "STUDENT", "SOLO");
        turnOnEmail(email);
        createSchedule(session, "2032-02-11", "09:00", "회의");
        LocalDateTime now = LocalDateTime.of(2032, 2, 11, 8, 50);
        fakeMailSender.fail = true;
        reminderService.sendDueReminders(now);
        fakeMailSender.fail = false;
        User user = userRepository.findByEmail(email).orElseThrow();
        user.changeEmailNotify(false);
        userRepository.save(user);
        reminderService.sendDueReminders(now.plusMinutes(1));
        assertThat(fakeMailSender.sent).isEmpty();
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(user.getId()))
                .extracting(Notification::mailState).containsExactly(Notification.MailState.CANCELLED);
    }

    @Test
    void interruptedAttemptCanBeReclaimedOnlyAfterLeaseExpires() {
        LocalDateTime now = LocalDateTime.of(2032, 2, 11, 8, 50);
        Notification item = new Notification(1L, 1L, "회의", now);
        item.queueMail(null);
        assertThat(item.claim(now)).isTrue();
        assertThat(item.claim(now.plusMinutes(4))).isFalse();
        assertThat(item.claim(now.plusMinutes(5))).isTrue();
        item.finish(1, Notification.MailState.RETRY, now.plusMinutes(5));
        assertThat(item.mailState()).isEqualTo(Notification.MailState.SENDING);
    }
}

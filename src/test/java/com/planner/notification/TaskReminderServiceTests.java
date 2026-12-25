package com.planner.notification;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.planner.account.AccountDeletionService;
import com.planner.support.TestAccounts;
import com.planner.task.Task;
import com.planner.task.TaskList;
import com.planner.task.TaskListRepository;
import com.planner.task.TaskRepository;
import com.planner.user.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class TaskReminderServiceTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TaskReminderService taskReminderService;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private TaskListRepository taskListRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private AccountDeletionService accounts;

    @Autowired
    private UserRepository users;

    @BeforeEach
    @AfterEach
    void clearTasks() {
        notificationRepository.deleteAll();
        taskRepository.deleteAll();
        taskListRepository.deleteAll();
    }

    @Test
    void remindsOncePerDeadlineStage() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-rem-a@example.com", "마감");
        long userId = userIdOf(session);
        Task task = saveTask(userId, "task-1", LocalDate.of(2026, 12, 15));

        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 10, 0))).isEqualTo(1);
        List<Notification> notifications = notificationRepository.findTop30ByUserIdOrderByIdDesc(userId);
        assertThat(notifications).hasSize(1);
        assertThat(notifications.get(0).getTaskId()).isEqualTo(task.getId());
        assertThat(notifications.get(0).getScheduleId()).isNull();
        assertThat(notifications.get(0).getMessage()).isEqualTo("3일 뒤 마감: 12월 15일 제안서 정리");

        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 11, 0))).isZero();
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 13, 10, 0))).isZero();

        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 15, 10, 0))).isEqualTo(1);
        notifications = notificationRepository.findTop30ByUserIdOrderByIdDesc(userId);
        assertThat(notifications).hasSize(2);
        assertThat(notifications.get(0).getMessage()).isEqualTo("오늘 마감: 12월 15일 제안서 정리");
    }

    @Test
    void deadlineReachedWhileDeletionIsPendingIsRemindedOnceAfterRecovery() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-rem-recover@example.com", "복구");
        long userId = userIdOf(session);
        saveTask(userId, "task-recover", LocalDate.of(2026, 12, 15));

        accounts.requestDeletion(userId);
        assertThat(taskRepository.findDueTaskReminders("Asia/Seoul", LocalDate.of(2026, 12, 15), LocalDate.of(2026, 12, 8),
                LocalDate.of(2026, 12, 18), PageRequest.of(0, 1))).isEmpty();
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 15, 10, 0))).isZero();
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userId)).isEmpty();

        accounts.restore(userId, users.findById(userId).orElseThrow().getSessionVersion());
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 15, 10, 1))).isEqualTo(1);
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userId)).singleElement()
                .extracting(Notification::getMessage).isEqualTo("오늘 마감: 12월 15일 제안서 정리");
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 15, 10, 2))).isZero();
    }

    @Test
    void doesNotRemindBeforeNineOrForCompletedTasks() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-rem-b@example.com", "아침");
        long userId = userIdOf(session);
        saveTask(userId, "task-1", LocalDate.of(2026, 12, 15));

        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 8, 59))).isZero();
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userId)).isEmpty();

        Task done = saveTask(userId, "task-done", LocalDate.of(2026, 12, 15), true);
        assertThat(done.isCompleted()).isTrue();
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 9, 0))).isEqualTo(1);
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userId)).hasSize(1);
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userId).get(0).getMessage())
                .contains("제안서 정리");
    }

    @Test
    void stopsRemindingAfterAWeekOverdue() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-rem-c@example.com", "지남");
        long userId = userIdOf(session);
        saveTask(userId, "task-old", LocalDate.of(2026, 12, 1));

        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 10, 0))).isZero();
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userId)).isEmpty();
    }

    @Test
    void changingTheDueDateRearmsTheReminder() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-rem-d@example.com", "날짜변경");
        long userId = userIdOf(session);
        Task task = saveTask(userId, "task-1", LocalDate.of(2026, 12, 15));

        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 10, 0))).isEqualTo(1);
        task = taskRepository.findById(task.getId()).orElseThrow();
        task.update("list-rem", "제안서 정리", "", LocalDate.of(2026, 12, 15), "focus", 1, false, false, "[]", null, null);
        taskRepository.save(task);
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 11, 0))).isZero();
        task.update("list-rem", "제안서 정리", "", LocalDate.of(2026, 12, 12), "focus", 1, false, false, "[]", null, null);
        taskRepository.save(task);
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 12, 0))).isEqualTo(1);
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userId).get(0).getMessage())
                .isEqualTo("오늘 마감: 12월 12일 제안서 정리");
    }

    @Test
    void archivedTasksAreNotReminded() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-rem-f@example.com", "보관");
        long userId = userIdOf(session);
        Task task = saveTask(userId, "task-1", LocalDate.of(2026, 12, 10));
        task.update("list-rem", "제안서 정리", "", LocalDate.of(2026, 12, 10), "focus", 1, false, false, "[]",
                1700000001L, "overdue");
        taskRepository.save(task);

        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 10, 0))).isZero();
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userId)).isEmpty();
    }

    @Test
    void theDeadlineShowsUpInTheNotificationBellApi() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-rem-e@example.com", "종");
        long userId = userIdOf(session);
        saveTask(userId, "task-1", LocalDate.of(2026, 12, 15));

        taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 10, 0));

        mvc.perform(get("/api/notifications").session(session).header(HEADER, "fetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1))
                .andExpect(jsonPath("$.items[0].message").value("3일 뒤 마감: 12월 15일 제안서 정리"));
    }

    private Task saveTask(long userId, String key, LocalDate dueDate) {
        return saveTask(userId, key, dueDate, false);
    }

    private Task saveTask(long userId, String key, LocalDate dueDate, boolean completed) {
        taskListRepository.findByUserIdAndClientKey(userId, "list-rem")
                .orElseGet(() -> taskListRepository.save(new TaskList(userId, "list-rem", "마감 목록", "primary")));
        return taskRepository.save(new Task(userId, key, "list-rem", "제안서 정리", "", dueDate, "focus", 1.0,
                completed, false, 1700000000L, "[]"));
    }

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get("/api/auth/me").session(session).header(HEADER, "fetch"))
                .andReturn().getResponse().getContentAsString();
        return ((Number) com.jayway.jsonpath.JsonPath.read(body, "$.id")).longValue();
    }


    @Test
    void usesLocalMorningWithVerifiedTimezone() throws Exception {
        var me = TestAccounts.surveyed(mvc, "task-zone@example.com", "마감", "STUDENT", "SOLO");
        var headers = TestAccounts.settingsHeaders(mvc, me);
        for (String zone : List.of("invalid", "America/New_York")) {
            var result = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                    .put("/api/settings/timezone").session(me).headers(headers).header(HEADER, "fetch")
                    .contentType("application/json").content("{\"timezone\":\"" + zone + "\"}"));
            if (zone.equals("invalid")) result.andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.details[0].field").value("timezone"));
            else result.andExpect(status().isOk());
        }
        mvc.perform(get("/api/auth/me").session(me)).andExpect(jsonPath("$.timezone").value("America/New_York"));
        saveTask(userIdOf(me), "task-zone", LocalDate.of(2031, 7, 1));
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2031, 7, 1, 21, 59))).isZero();
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2031, 7, 1, 22, 0))).isOne();
    }
}

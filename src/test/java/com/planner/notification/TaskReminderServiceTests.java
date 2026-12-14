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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.planner.support.TestAccounts;
import com.planner.task.Task;
import com.planner.task.TaskList;
import com.planner.task.TaskListRepository;
import com.planner.task.TaskRepository;

// 할 일 마감 알림을 정해 둔 시각으로 직접 불러서 확인한다.
// 1분마다 도는 진짜 작업은 테스트에서 꺼 두었다 (src/test/resources/config/application.properties)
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

    // 테스트끼리 DB를 같이 쓰므로 앞 테스트의 할 일이 다음 테스트의 확인에 끼어들지 않게 비운다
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

        // 12월 12일 오전 10시: 3일 뒤 마감이라 "곧 마감" 단계로 한 번 알린다
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 10, 0))).isEqualTo(1);
        List<Notification> notifications = notificationRepository.findTop30ByUserIdOrderByIdDesc(userId);
        assertThat(notifications).hasSize(1);
        assertThat(notifications.get(0).getTaskId()).isEqualTo(task.getId());
        assertThat(notifications.get(0).getScheduleId()).isNull();
        assertThat(notifications.get(0).getMessage()).isEqualTo("3일 뒤 마감: 12월 15일 제안서 정리");

        // 같은 단계에서는 다시 알리지 않는다
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 11, 0))).isZero();
        // 하루가 지나도 아직 "곧 마감"이라 다시 알리지 않는다
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 13, 10, 0))).isZero();

        // 당일이 되면 "오늘 마감" 단계로 한 번 더 알린다
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 15, 10, 0))).isEqualTo(1);
        notifications = notificationRepository.findTop30ByUserIdOrderByIdDesc(userId);
        assertThat(notifications).hasSize(2);
        assertThat(notifications.get(0).getMessage()).isEqualTo("오늘 마감: 12월 15일 제안서 정리");
    }

    @Test
    void doesNotRemindBeforeNineOrForCompletedTasks() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-rem-b@example.com", "아침");
        long userId = userIdOf(session);
        saveTask(userId, "task-1", LocalDate.of(2026, 12, 15));

        // 아침 9시 전에는 조용하다
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 8, 59))).isZero();
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userId)).isEmpty();

        // 다 한 할 일은 알리지 않는다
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

        // 12월 12일 기준 11일 지난 할 일은 알리지 않는다 (7일을 넘었다)
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 10, 0))).isZero();
        assertThat(notificationRepository.findTop30ByUserIdOrderByIdDesc(userId)).isEmpty();
    }

    @Test
    void changingTheDueDateRearmsTheReminder() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "task-rem-d@example.com", "날짜변경");
        long userId = userIdOf(session);
        Task task = saveTask(userId, "task-1", LocalDate.of(2026, 12, 15));

        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 10, 0))).isEqualTo(1);
        // 알림 작업이 남긴 표시를 다시 읽은 뒤에 고친다
        task = taskRepository.findById(task.getId()).orElseThrow();
        // 제목만 바꾸면 다시 알리지 않는다
        task.update("list-rem", "제안서 정리", "", LocalDate.of(2026, 12, 15), "focus", 1, false, false, "[]", null, null);
        taskRepository.save(task);
        assertThat(taskReminderService.sendDueTaskReminders(LocalDateTime.of(2026, 12, 12, 11, 0))).isZero();
        // 마감일을 오늘로 바꾸면 새 단계라 다시 알린다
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
        // 마감이 지나 보관함으로 옮긴 할 일은 알리지 않는다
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

}

package com.planner.notification;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.planner.calendar.CalendarService;
import com.planner.calendar.CalendarService.ScheduleInput;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.support.TestAccounts;
import com.planner.support.Together;
import com.planner.user.User;
import com.planner.user.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class ReminderServiceTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ReminderService reminderService;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private ScheduleRepository scheduleRepository;

    @Autowired
    private CalendarService calendarService;

    @Autowired
    private ReminderMailer reminderMailer;

    @Autowired
    private Clock clock;

    @Autowired
    private ApplicationContext context;

    @Autowired
    private DailySummaryService summaries;

    @Autowired
    private UserRepository users;

    @Test
    void dailySummaryIsPrivateOrderedAndSeparateFromImportantReminders() throws Exception {
        var session = TestAccounts.surveyed(mvc, "digest@example.com", "요약", "STUDENT", "SOLO");
        var other = TestAccounts.surveyed(mvc, "digest2@example.com", "다른", "STUDENT", "SOLO");
        long user = userIdOf(session);
        String day = "2032-12-24";
        var evening = at(2032, 12, 23, 21, 0);
        createSchedule(session, day, "19:00", "저녁", null);
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\":\"2032-12-24\",\"startTime\":\"10:00\",\"title\":\"면접\",\"important\":true,\"privateToMe\":true,\"remindMinutes\":60}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.important").value(true));
        summaries.deliver(evening.minusMinutes(1));
        assertThat(notificationsOf(user)).isEmpty();
        summaries.deliver(evening);
        summaries.deliver(evening.plusMinutes(1));
        assertThat(notificationsOf(user)).hasSize(1);
        assertThat(notificationsOf(userIdOf(other))).isEmpty();
        mvc.perform(get("/api/notifications").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1))
                .andExpect(jsonPath("$.items[0].entries.length()").value(2))
                .andExpect(jsonPath("$.items[0].entries[0].important").value(true))
                .andExpect(jsonPath("$.items[0].entries[0].title").value("면접"))
                .andExpect(jsonPath("$.items[0].entries[1].time").value("19:00"));
        reminderService.sendDueReminders(at(2032, 12, 24, 9, 0));
        assertThat(notificationsOf(user)).hasSize(2);
    }

    @Test
    void summarySettingsSupportOffAndSameDayAndRejectInvalidTime() throws Exception {
        var session = TestAccounts.surveyed(mvc, "digest3@example.com", "설정", "STUDENT", "SOLO");
        long user = userIdOf(session);
        createSchedule(session, "2033-12-24", "10:00", "시험", null);
        mvc.perform(post("/api/notifications/summary").session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":true,\"previousDay\":false,\"minute\":1440}"))
                .andExpect(status().isBadRequest());
        summaries.update(user, new DailySummaryService.Preferences(false, true, 1260));
        summaries.deliver(at(2033, 12, 23, 21, 0));
        assertThat(notificationsOf(user)).isEmpty();
        summaries.update(user, new DailySummaryService.Preferences(true, false, 480));
        mvc.perform(get("/api/notifications/summary").session(session))
                .andExpect(jsonPath("$.previousDay").value(false)).andExpect(jsonPath("$.minute").value(480));
        summaries.deliver(at(2033, 12, 24, 7, 59));
        assertThat(notificationsOf(user)).isEmpty();
        summaries.deliver(at(2033, 12, 24, 8, 0));
        assertThat(notificationsOf(user)).hasSize(1);
    }

    private long summaryUser() {
        return users.save(new User(UUID.randomUUID() + "@example.com", "not-a-login", "요약")).getId();
    }

    private Schedule save(long user, LocalDate from, LocalDate to, String start, String end, String title) {
        return scheduleRepository.save(new Schedule(user, from, to, LocalTime.parse(start),
                end == null ? null : LocalTime.parse(end), title, null, true, null));
    }

    // 일정 하나뿐인 회원으로 보낼 사람 찾기, 만들기 직전 확인, 종 목록, 요약 내용이 모두 같은 답을 내는지 본다
    private List<String> summaryTimes(LocalDate day, LocalDate from, LocalDate to, String start, String end) {
        long user = summaryUser();
        save(user, from, to, start, end, "일정");
        LocalDateTime evening = day.minusDays(1).atTime(21, 0);
        boolean due = notificationRepository.dueSummaries(day, true, 21 * 60, PageRequest.of(0, 500)).contains(user);
        summaries.deliver(evening);
        assertThat(notificationsOf(user)).hasSize(due ? 1 : 0);
        Notification notice = due ? notificationsOf(user).get(0)
                : notificationRepository.save(Notification.summary(user, day, evening));
        assertThat(notificationRepository.unreadForBell(user, day)).isEqualTo(due ? 1 : 0);
        assertThat(summaries.entries(notice)).hasSize(due ? 1 : 0);
        return summaries.entries(notice).stream().map(entry -> entry.time() == null ? "종일" : entry.time()).toList();
    }

    @Test
    void dailySummaryCountsEveryEventTheCalendarShowsThatDay() {
        LocalDate day = LocalDate.of(2034, 6, 15);
        assertThat(summaryTimes(day, day, day, "10:00", "11:00")).containsExactly("10:00");
        assertThat(summaryTimes(day, day, day, "00:00", "23:59")).containsExactly("종일");

        // 전에 시작한 일정은 그날을 넘겨 이어지면 종일, 그날 끝나면 0시부터로 적는다
        assertThat(summaryTimes(day, day.minusDays(2), day.plusDays(2), "14:00", "10:00")).containsExactly("종일");
        assertThat(summaryTimes(day, day.minusDays(1), day.plusDays(1), "14:00", "00:00")).containsExactly("종일");
        assertThat(summaryTimes(day, day.minusDays(Schedule.MAX_RANGE_DAYS - 1), day, "00:00", "23:59"))
                .containsExactly("종일");
        assertThat(summaryTimes(day, day.minusDays(2), day, "14:00", "10:00")).containsExactly("00:00");
        assertThat(summaryTimes(day, day.minusDays(1), null, "22:00", "07:00")).containsExactly("00:00");

        // 그날 0시에 끝난 일정과 그날에 걸치지 않는 일정은 세지 않는다
        assertThat(summaryTimes(day, day.minusDays(2), day, "14:00", "00:00")).isEmpty();
        assertThat(summaryTimes(day, day.minusDays(1), null, "22:00", "00:00")).isEmpty();
        assertThat(summaryTimes(day, day.minusDays(2), null, "22:00", "07:00")).isEmpty();
        assertThat(summaryTimes(day, day.minusDays(1), null, "21:00", null)).isEmpty();
        assertThat(summaryTimes(day, day.minusDays(3), day.minusDays(1), "09:00", "18:00")).isEmpty();
        assertThat(summaryTimes(day, day.plusDays(1), day.plusDays(2), "09:00", "18:00")).isEmpty();
    }

    @Test
    void dailySummaryPutsUntimedEntriesFirstAndLeavesTrashOut() {
        LocalDate day = LocalDate.of(2034, 7, 15);
        long user = summaryUser();
        List<Schedule> shown = List.of(save(user, day, day, "09:00", "10:00", "회의"),
                save(user, day.minusDays(1), null, "22:00", "07:00", "야간 근무"),
                save(user, day.minusDays(1), day.plusDays(1), "14:00", "10:00", "출장"),
                save(user, day, day, "00:00", "23:59", "휴가"));
        trash(save(user, day.minusDays(1), day.plusDays(1), "14:00", "10:00", "버린 여행"));
        long onlyTrash = summaryUser();
        trash(save(onlyTrash, day.minusDays(1), day.plusDays(1), "14:00", "10:00", "버린 일정"));

        summaries.deliver(day.minusDays(1).atTime(21, 0));
        assertThat(notificationsOf(onlyTrash)).isEmpty();
        Notification notice = notificationsOf(user).get(0);
        assertThat(summaries.entries(notice)).extracting(DailySummaryService.Entry::title)
                .containsExactly("출장", "휴가", "야간 근무", "회의");

        shown.forEach(this::trash);
        assertThat(summaries.entries(notice)).isEmpty();
        assertThat(notificationRepository.unreadForBell(user, day)).isZero();
    }

    private void trash(Schedule schedule) {
        schedule.moveToTrash(LocalDateTime.now(clock));
        scheduleRepository.save(schedule);
    }

    @AfterEach
    void finishLeftovers() {
        reminderService.sendDueReminders(LocalDateTime.of(2999, 12, 31, 23, 59));
    }

    private static LocalDateTime at(int year, int month, int day, int hour, int minute) {
        return LocalDateTime.of(year, month, day, hour, minute);
    }

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private long createSchedule(MockHttpSession session, String date, String start, String title, Integer remind)
            throws Exception {
        String body = mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(scheduleJson(date, start, title, remind)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private static String scheduleJson(String date, String start, String title, Integer remind) {
        return "{\"date\":\"" + date + "\",\"startTime\":\"" + start + "\",\"endTime\":\"\",\"title\":\"" + title
                + "\",\"remindMinutes\":" + remind + "}";
    }

    private static String editJson(String date, String start, String title, Integer remind, long revision) {
        return "{\"date\":\"" + date + "\",\"startTime\":\"" + start + "\",\"endTime\":\"\",\"title\":\"" + title
                + "\",\"remindMinutes\":" + remind + ",\"privateToMe\":false,\"revision\":" + revision + "}";
    }

    private List<Notification> notificationsOf(long userId) {
        return notificationRepository.findTop30ByUserIdOrderByIdDesc(userId);
    }

    @Test
    void fiveMidnightAlertsExpireFromBellButRemainInHistory() throws Exception {
        var session = TestAccounts.surveyed(mvc, "midnight5@example.com", "알림", "STUDENT", "SOLO");
        long user = userIdOf(session);
        var day = LocalDate.of(2031, 3, 10);
        for (String time : List.of("00:00", "08:00", "12:00", "16:00", "23:59")) {
            createSchedule(session, day.toString(), time, "일정 " + time, Schedule.MIDNIGHT);
        }
        reminderService.sendDueReminders(day.atStartOfDay().minusMinutes(1));
        assertThat(notificationsOf(user)).isEmpty();
        reminderService.sendDueReminders(day.atStartOfDay());
        reminderService.sendDueReminders(day.atStartOfDay().plusMinutes(1));
        assertThat(notificationsOf(user)).hasSize(5);
        assertThat(notificationRepository.unreadForBell(user, day)).isEqualTo(5);
        assertThat(notificationRepository.unreadForBell(user, day.plusDays(1))).isZero();
        assertThat(notificationRepository.findForBell(user, day.plusDays(1), PageRequest.of(0, 30))).isEmpty();
        assertThat(notificationRepository.findHistory(user, Long.MAX_VALUE, PageRequest.of(0, 30))).hasSize(5);
    }

    @Test
    void remindsOnceAtTheRightMinute() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-once@example.com", "알림", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        long scheduleId = createSchedule(session, "2031-03-10", "14:00", "치과", 10);

        reminderService.sendDueReminders(at(2031, 3, 10, 13, 49));
        assertThat(notificationsOf(userId)).isEmpty();

        reminderService.sendDueReminders(at(2031, 3, 10, 13, 50));
        List<Notification> list = notificationsOf(userId);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).getMessage()).isEqualTo("일정 알림 · 3월 10일 14:00 치과");
        assertThat(list.get(0).getScheduleId()).isEqualTo(scheduleId);
        assertThat(list.get(0).getCreatedAt()).isEqualTo(at(2031, 3, 10, 13, 50));
        assertThat(list.get(0).getReadAt()).isNull();
        assertThat(scheduleRepository.findById(scheduleId).orElseThrow().getRemindedAt()).isNotNull();

        reminderService.sendDueReminders(at(2031, 3, 10, 13, 51));
        assertThat(notificationsOf(userId)).hasSize(1);
    }

    @Test
    void noReminderWhenNotChosen() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-none@example.com", "없음", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        createSchedule(session, "2031-04-10", "14:00", "알림 없는 일정", null);

        reminderService.sendDueReminders(at(2031, 4, 10, 13, 59));
        assertThat(notificationsOf(userId)).isEmpty();
    }

    @Test
    void lateButBeforeStartStillReminds() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-late@example.com", "늦음", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        createSchedule(session, "2031-05-10", "14:00", "면접", 60);

        reminderService.sendDueReminders(at(2031, 5, 10, 13, 30));
        List<Notification> list = notificationsOf(userId);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).getMessage()).isEqualTo("일정 알림 · 5월 10일 14:00 면접");
    }

    @Test
    void tooLateAfterStartIsSkipped() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-skip@example.com", "건너뜀", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        long scheduleId = createSchedule(session, "2031-06-10", "14:00", "수업", 10);

        reminderService.sendDueReminders(at(2031, 6, 10, 14, 5));
        assertThat(notificationsOf(userId)).isEmpty();
        assertThat(scheduleRepository.findById(scheduleId).orElseThrow().getRemindedAt()).isNotNull();

        reminderService.sendDueReminders(at(2031, 6, 10, 14, 6));
        assertThat(notificationsOf(userId)).isEmpty();
    }

    @Test
    void changingTheTimeRemindsAgainButTitleOnlyDoesNot() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-edit@example.com", "고침", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        long id = createSchedule(session, "2031-07-10", "14:00", "회의", 10);

        reminderService.sendDueReminders(at(2031, 7, 10, 13, 50));
        assertThat(notificationsOf(userId)).hasSize(1);

        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(editJson("2031-07-10", "14:00", "팀 회의", 10, 0)))
                .andExpect(status().isOk());
        reminderService.sendDueReminders(at(2031, 7, 10, 13, 52));
        assertThat(notificationsOf(userId)).hasSize(1);

        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(editJson("2031-07-10", "15:00", "팀 회의", 10, 1)))
                .andExpect(status().isOk());
        reminderService.sendDueReminders(at(2031, 7, 10, 14, 49));
        assertThat(notificationsOf(userId)).hasSize(1);
        reminderService.sendDueReminders(at(2031, 7, 10, 14, 50));
        List<Notification> list = notificationsOf(userId);
        assertThat(list).hasSize(2);
        assertThat(list.get(0).getMessage()).isEqualTo("일정 알림 · 7월 10일 15:00 팀 회의");
    }

    @Test
    void twoRunsAtTheSameMomentMakeOneNotificationPerSchedule() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-race@example.com", "동시", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        for (int i = 0; i < 5; i++) {
            createSchedule(session, "2031-08-10", "14:0" + i, "일정" + i, 5);
        }

        LocalDateTime now = at(2031, 8, 10, 14, 0);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            results.add(pool.submit(() -> {
                ready.await();
                return reminderService.sendDueReminders(now);
            }));
        }
        ready.countDown();
        for (Future<Integer> result : results) {
            result.get();
        }
        pool.shutdown();

        assertThat(notificationsOf(userId)).hasSize(4);
    }

    @Test
    void editingTheTitleWhileTheJobRunsStillRemindsOnce() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-edit-race@example.com", "경합", "STUDENT", "SOLO");
        long userId = userIdOf(session);

        for (int round = 0; round < 40; round++) {
            LocalDateTime start = at(2034, 1, 1, 14, 0).plusDays(round);
            long id = createSchedule(session, start.toLocalDate().toString(), "14:00", "회의" + round, 10);
            LocalDateTime remindAt = start.minusMinutes(10);
            String newTitle = "제목만 바꿈" + round;

            Together.run(List.of(
                    () -> calendarService.updateSchedule(userId, id, 0L,
                            new ScheduleInput(start.toLocalDate(), start.toLocalTime(), null, newTitle, 10, false)),
                    () -> reminderService.sendDueReminders(remindAt)));
            reminderService.sendDueReminders(remindAt.plusMinutes(1));

            Schedule schedule = scheduleRepository.findById(id).orElseThrow();
            assertThat(schedule.getTitle()).isEqualTo(newTitle);
            assertThat(schedule.getRemindedAt()).isNotNull();
            long count = notificationRepository.findTop30ByUserIdOrderByIdDesc(userId).stream()
                    .filter(n -> n.getScheduleId().equals(id)).count();
            assertThat(count).as("round %d", round).isEqualTo(1);
        }
    }

    @Test
    void aBacklogDoesNotDelayOtherPeoplesReminders() throws Exception {
        MockHttpSession piler = TestAccounts.surveyed(mvc, "rem-backlog-a@example.com", "쌓기", "STUDENT", "SOLO");
        long pilerId = userIdOf(piler);
        List<Schedule> backlog = new ArrayList<>();
        for (int i = 0; i < 250; i++) {
            backlog.add(new Schedule(pilerId, LocalDate.of(1900, 1, 2), LocalTime.of(0, 0), null, "옛" + i, 5, false));
        }
        for (int i = 0; i < 210; i++) {
            backlog.add(new Schedule(pilerId, LocalDate.of(2033, 3, 3), LocalTime.of(15, 0), null, "늦은" + i, 1440, false));
        }
        scheduleRepository.saveAll(backlog);
        MockHttpSession other = TestAccounts.surveyed(mvc, "rem-backlog-b@example.com", "다른사람", "STUDENT", "SOLO");
        long otherId = userIdOf(other);
        createSchedule(other, "2033-03-03", "14:00", "면접", 10);

        reminderService.sendDueReminders(at(2033, 3, 3, 13, 50));

        assertThat(notificationsOf(otherId)).extracting(Notification::getMessage)
                .containsExactly("일정 알림 · 3월 3일 14:00 면접");
        assertThat(notificationRepository.countByUserIdAndReadAtIsNull(pilerId)).isEqualTo(210);
        assertThat(scheduleRepository.findDueReminders(at(2033, 3, 3, 13, 50), PageRequest.of(0, 10))).isEmpty();
    }

    @Test
    void reminderTimesThatHavePassedAreRefused() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-past@example.com", "지남", "STUDENT", "SOLO");

        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(scheduleJson("1900-01-01", "00:00", "옛날", 5)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("알림 시각(12월 31일 23:55)이 이미 지났어요. 알림을 더 짧게 고르거나 '알림 없음'으로 해 주세요."));
        String today = LocalDate.now(clock).toString();
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(scheduleJson(today, "23:59", "오늘 밤", 1440)))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(scheduleJson(today, "23:59", "오늘 밤", null)))
                .andExpect(status().isCreated());
    }

    @Test
    void aPastScheduleCanBeEditedWhenItsReminderIsNotTouched() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-past-edit@example.com", "지난일정", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        Schedule old = scheduleRepository.save(new Schedule(userId, LocalDate.of(2020, 5, 5), LocalTime.of(10, 0), null,
                "지난 회의", 10, false));

        mvc.perform(put("/api/schedules/" + old.getId()).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(editJson("2020-05-05", "10:00", "지난 회의 메모", 10, 0)))
                .andExpect(status().isOk());
        mvc.perform(put("/api/schedules/" + old.getId()).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(editJson("2020-05-05", "10:30", "지난 회의 메모", 10, 1)))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/schedules/" + old.getId()).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(editJson("2020-05-05", "10:30", "지난 회의 메모", null, 1)))
                .andExpect(status().isOk());
    }

    @Test
    void movingTheStartRemindsAgainEvenWhenTheReminderTimeStaysTheSame() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-move@example.com", "옮김", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        long id = createSchedule(session, "2031-07-11", "14:00", "회의", 10);
        reminderService.sendDueReminders(at(2031, 7, 11, 13, 50));
        assertThat(notificationsOf(userId)).hasSize(1);

        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(editJson("2031-07-11", "14:20", "회의", 30, 0)))
                .andExpect(status().isOk());
        reminderService.sendDueReminders(at(2031, 7, 11, 13, 53));

        assertThat(notificationsOf(userId)).extracting(Notification::getMessage)
                .containsExactly("일정 알림 · 7월 11일 14:20 회의", "일정 알림 · 7월 11일 14:00 회의");
    }

    private ResultActions edit(MockHttpSession session, long id, String json) throws Exception {
        return mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void midnightReminderIsNeitherRefusedNorSentAgainWhenOnlyTheTimeChanges() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-midnight-edit@example.com", "당일", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        LocalDate today = LocalDate.now(clock);
        long id = scheduleRepository.save(new Schedule(userId, today, LocalTime.of(14, 0), null, "회의",
                Schedule.MIDNIGHT, false)).getId();
        reminderService.sendDueReminders(today.atStartOfDay());
        assertThat(notificationsOf(userId)).hasSize(1);

        edit(session, id, editJson(today.toString(), "15:00", "회의", Schedule.MIDNIGHT, 0)).andExpect(status().isOk());
        edit(session, id, "{\"date\":\"" + today + "\",\"allDay\":true,\"title\":\"회의\",\"remindMinutes\":"
                + Schedule.MIDNIGHT + ",\"privateToMe\":false,\"revision\":1}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.allDay").value(true));
        assertThat(scheduleRepository.findById(id).orElseThrow().getRemindedAt()).isEqualTo(today.atStartOfDay());
        reminderService.sendDueReminders(today.atTime(0, 1));
        assertThat(notificationsOf(userId)).hasSize(1);

        // 날짜를 옮기면 지금처럼 지난 날은 거절하고, 새 날에는 0시에 다시 알린다
        LocalDate tomorrow = today.plusDays(1);
        edit(session, id, editJson(today.minusDays(1).toString(), "15:00", "회의", Schedule.MIDNIGHT, 2))
                .andExpect(status().isBadRequest());
        edit(session, id, editJson(tomorrow.toString(), "15:00", "회의", Schedule.MIDNIGHT, 2)).andExpect(status().isOk());
        reminderService.sendDueReminders(tomorrow.atStartOfDay());
        assertThat(notificationsOf(userId)).hasSize(2);

        // 알림이 없던 오늘 일정에 당일 0시 알림을 새로 고르는 것도 지금처럼 거절한다
        long late = scheduleRepository.save(new Schedule(userId, today, LocalTime.of(23, 59), null, "야근", null, false))
                .getId();
        edit(session, late, editJson(today.toString(), "23:59", "야근", Schedule.MIDNIGHT, 0))
                .andExpect(status().isBadRequest());
    }

    @Test
    void allDayReminderSaysAllDayOnItsOwnDateInAnyTimeZone() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-allday@example.com", "종일", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        User user = users.findById(userId).orElseThrow();
        user.changeTimezone("America/New_York");
        users.save(user);
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2031-03-12\",\"allDay\":true,\"title\":\"휴가\",\"remindMinutes\":60}"))
                .andExpect(status().isCreated());
        createSchedule(session, "2031-03-12", "00:00", "자정 회의", 60);

        reminderService.sendDueReminders(at(2031, 3, 11, 23, 0));
        assertThat(notificationsOf(userId)).extracting(Notification::getMessage).containsExactlyInAnyOrder(
                "일정 알림 · 3월 12일 종일 휴가", "일정 알림 · 3월 11일 11:00 자정 회의");
    }

    @Test
    void reminderUsesTheScheduledDayAcrossNewYear() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-year@example.com", "새해", "STUDENT", "SOLO");
        createSchedule(session, "2032-01-01", "00:05", "새해 인사", 60);
        reminderService.sendDueReminders(at(2031, 12, 31, 23, 5));
        assertThat(notificationsOf(userIdOf(session))).extracting(Notification::getMessage)
                .containsExactly("일정 알림 · 1월 1일 00:05 새해 인사");
    }

    @Test
    void clockIsKoreanTimeAndMailIsOffByDefault() {
        assertThat(clock.getZone()).isEqualTo(ZoneId.of("Asia/Seoul"));
        assertThat(reminderMailer.isAvailable()).isFalse();
        assertThat(context.getBeanNamesForType(ReminderJob.class)).isEmpty();
    }

}

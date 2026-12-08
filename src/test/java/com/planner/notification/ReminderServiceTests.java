package com.planner.notification;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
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
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.calendar.CalendarService;
import com.planner.calendar.CalendarService.ScheduleInput;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

// 알림 작업을 정해 둔 시각으로 직접 불러서 확인한다.
// 1분마다 도는 진짜 작업은 테스트에서 꺼 두었다 (src/test/resources/config/application.properties)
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

    // 테스트가 끝날 때마다 아직 처리하지 않은 일정을 먼 미래 시각으로 전부 처리해 둔다 (전부 "너무 늦음"이 된다).
    // 테스트끼리 DB를 같이 쓰므로, 앞 테스트의 일정이 다음 테스트의 확인에 끼어들지 않게 하려는 것이다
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

    // 일정을 API로 만들고 번호를 돌려준다. remind 가 null 이면 알림 없음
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

    // 고치기 요청 몸통: 만들 때와 같은 값 + "나만 보기" + 화면이 받은 판 번호
    private static String editJson(String date, String start, String title, Integer remind, long revision) {
        return "{\"date\":\"" + date + "\",\"startTime\":\"" + start + "\",\"endTime\":\"\",\"title\":\"" + title
                + "\",\"remindMinutes\":" + remind + ",\"privateToMe\":false,\"revision\":" + revision + "}";
    }

    private List<Notification> notificationsOf(long userId) {
        return notificationRepository.findTop30ByUserIdOrderByIdDesc(userId);
    }

    @Test
    void remindsOnceAtTheRightMinute() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-once@example.com", "알림", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        long scheduleId = createSchedule(session, "2031-03-10", "14:00", "치과", 10);

        // 알릴 시각(13:50) 1분 전에는 아무것도 생기지 않는다
        reminderService.sendDueReminders(at(2031, 3, 10, 13, 49));
        assertThat(notificationsOf(userId)).isEmpty();

        // 13:50 이 되면 알림 하나
        reminderService.sendDueReminders(at(2031, 3, 10, 13, 50));
        List<Notification> list = notificationsOf(userId);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).getMessage()).isEqualTo("10분 뒤 일정: 3월 10일 14:00 치과");
        assertThat(list.get(0).getScheduleId()).isEqualTo(scheduleId);
        assertThat(list.get(0).getCreatedAt()).isEqualTo(at(2031, 3, 10, 13, 50));
        assertThat(list.get(0).getReadAt()).isNull();
        assertThat(scheduleRepository.findById(scheduleId).orElseThrow().getRemindedAt()).isNotNull();

        // 1분 뒤에 다시 돌아도 또 만들지 않는다 (서버를 다시 켠 뒤도 같다: 처리했다는 표시가 DB에 남아 있다)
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

        // 13:00 에 알렸어야 하는데 서버가 꺼져 있다가 13:30 에 켜진 경우: 아직 시작 전이라 늦게라도 알린다
        reminderService.sendDueReminders(at(2031, 5, 10, 13, 30));
        List<Notification> list = notificationsOf(userId);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).getMessage()).isEqualTo("30분 뒤 일정: 5월 10일 14:00 면접");
    }

    @Test
    void tooLateAfterStartIsSkipped() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-skip@example.com", "건너뜀", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        long scheduleId = createSchedule(session, "2031-06-10", "14:00", "수업", 10);

        // 서버가 14:05 에야 켜졌으면 이미 시작한 일정이라 알리지 않고, 처리했다는 표시만 남긴다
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

        // 제목만 고치면 알릴 시각이 그대로라 다시 알리지 않는다
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(editJson("2031-07-10", "14:00", "팀 회의", 10, 0)))
                .andExpect(status().isOk());
        reminderService.sendDueReminders(at(2031, 7, 10, 13, 52));
        assertThat(notificationsOf(userId)).hasSize(1);

        // 시작 시각을 15:00 으로 옮기면 새 시각(14:50)에 다시 알린다
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(editJson("2031-07-10", "15:00", "팀 회의", 10, 1)))
                .andExpect(status().isOk());
        reminderService.sendDueReminders(at(2031, 7, 10, 14, 49));
        assertThat(notificationsOf(userId)).hasSize(1);
        reminderService.sendDueReminders(at(2031, 7, 10, 14, 50));
        List<Notification> list = notificationsOf(userId);
        assertThat(list).hasSize(2);
        assertThat(list.get(0).getMessage()).isEqualTo("10분 뒤 일정: 7월 10일 15:00 팀 회의");
    }

    @Test
    void twoRunsAtTheSameMomentMakeOneNotificationPerSchedule() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-race@example.com", "동시", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        for (int i = 0; i < 5; i++) {
            createSchedule(session, "2031-08-10", "14:0" + i, "일정" + i, 5);
        }

        // 알림 작업 두 개가 같은 순간에 돈다 (서버 두 대이거나, 작업이 겹친 경우)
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

        // 14:00, 14:01 ... 14:04 일정 다섯 개. 14:00 일정은 이미 시작해서 건너뛰고, 나머지 넷은 한 번씩만
        assertThat(notificationsOf(userId)).hasSize(4);
    }

    // Codex 9번: 일정 고치기가 일정을 읽은 뒤 알림 작업이 "처리했다"(reminded_at)를 남기고,
    // 고치기가 옛 값(비어 있음)으로 줄 전체를 다시 쓰면 표시가 지워져서 같은 알림이 한 번 더 갔다.
    // 고치기가 일정 줄을 잠그고 하므로, 제목만 고친 일정은 몇 번을 겹쳐도 한 번만 알린다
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
            // 1분 뒤 작업이 한 번 더 돈다. 처리 표시가 지워졌다면 여기서 두 번째 알림이 생긴다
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
    void wordingOfTimeLeft() {
        assertThat(ReminderService.leftText(5)).isEqualTo("5분 뒤");
        assertThat(ReminderService.leftText(60)).isEqualTo("1시간 뒤");
        assertThat(ReminderService.leftText(90)).isEqualTo("1시간 30분 뒤");
        assertThat(ReminderService.leftText(1440)).isEqualTo("하루 뒤");
    }

    @Test
    void clockIsKoreanTimeAndMailIsOffByDefault() {
        assertThat(clock.getZone()).isEqualTo(ZoneId.of("Asia/Seoul"));
        // 메일 서버 설정이 없으면 메일은 보내지 않는다. 그래도 서버(테스트)는 문제없이 켜진다
        assertThat(reminderMailer.isAvailable()).isFalse();
        // 1분마다 도는 작업은 테스트에서 꺼져 있다
        assertThat(context.getBeanNamesForType(ReminderJob.class)).isEmpty();
    }

}

// ====================================================================================
// 이 파일 한눈에 보기: ReminderServiceTests.java
// ====================================================================================
// [한마디로]
// "곧 시작하는 일정이 있어요"라는 알림이 약속대로 만들어지는지 확인하는 테스트 모음이에요.
// 식당으로 치면, 예약 손님이 도착하기 10분 전에 쪽지가 정확히 한 번만 돌아가는지
// 문을 열기 전에 미리 점검해 보는 것과 같아요.
//
// [왜 필요한가요]
// 알림은 사람이 보고 있지 않을 때 저절로 만들어져요. 한 번 더 가거나 빠져도 눈에 띄지 않아서,
// 규칙을 바꿀 때마다 사람이 일일이 확인하기 어려워요. 이 테스트가 그 규칙을 대신 지켜 줘요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 사람이 매번 눌러 보지 않아도 돼요.
//
// [이 파일이 확인하는 것]
// - 알릴 시각이 되기 전에는 알림이 없고, 되면 딱 한 번만 만들어져요.
// - 알림을 고르지 않은 일정은 알리지 않아요.
// - 서버가 늦게 켜졌을 때: 시작 전이면 늦게라도 알리고, 이미 시작했으면 알리지 않아요.
// - 일정의 시간을 옮기면 다시 알리고, 제목만 고치면 다시 알리지 않아요.
// - 알림 작업이 겹치거나 일정 고치기와 동시에 돌아도 알림은 한 번만 가요.
// - 밀린 알림이 많아도 다른 사람의 알림이 늦지 않아요.
// - 이미 지난 알릴 시각은 저장할 때 400(보낸 내용이 잘못됐다는 응답 번호)으로 막아요.
// - 남은 시간 문장, 한국 시간 시계, 메일 기본값
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(알림 작업을 정해 둔 시각으로 부름) → 확인(결과가 약속과
// 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 테스트 → ReminderService(알림 만들기, 이 파일이 직접 부름), CalendarService(일정 저장),
// ReminderMailer(메일 도구), ReminderJob(1분마다 도는 작업, 테스트에서는 꺼져 있어요)
//
// [이 파일에 나오는 낯선 말]
// - JUnit: 테스트를 실행해 주는 도구예요. @Test: "이 메서드는 테스트"라는 이름표예요.
// - assertThat(...): "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패(빨간색)해요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을 짝지어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.notification 폴더(패키지)의 테스트 폴더 쪽에 있어요. 알림 코드를 점검해요.
package com.planner.notification;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - static 이 붙은 줄: 이름 앞의 클래스 이름을 생략하고 get(...), status() 처럼 바로 쓰게 해 줘요.
// - Clock: 지금 시각을 알려 주는 시계, ZoneId: 시간대(예: 한국)예요. (자바 기본 도구)
// - CountDownLatch, ExecutorService: 일 여러 개를 같은 순간에 시작시킬 때 쓰는 자바 기본 도구
// - JsonPath: 응답 JSON 에서 원하는 값(예: id)만 꺼내는 도구
// - Together: 테스트용 도우미. 여러 일을 거의 같은 순간에 시작해 줘요 (src/test 의 support 폴더)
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

import com.jayway.jsonpath.JsonPath;
import com.planner.calendar.CalendarService;
import com.planner.calendar.CalendarService.ScheduleInput;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

// 알림 작업(ReminderService)을 정해 둔 시각으로 직접 불러서 확인해요.
// 1분마다 도는 진짜 작업은 테스트에서 꺼 두었어요 (src/test/resources/config/application.properties)
//
// 클래스 위의 이름표 세 개예요.
// - @SpringBootTest: 테스트할 때 스프링(서버 뼈대)을 통째로 켜 달라는 이름표예요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요. 테스트가 끝나면 사라져요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class ReminderServiceTests {

    // 아래 필드들은 스프링이 켜 둔 도구를 달라는 표시예요.
    // (문법) @Autowired 는 "이 칸에 맞는 도구를 스프링이 찾아서 넣어 달라"는 이름표예요.
    // 가짜 요청을 보내는 도구예요. 사이트의 브라우저 역할을 대신해요.
    @Autowired
    private MockMvc mvc;

    // 테스트하는 대상이에요. 알릴 때가 된 일정을 찾아 알림을 만들어요.
    @Autowired
    private ReminderService reminderService;

    // 알림 표(notifications)에서 알림을 꺼내 오는 창고 담당이에요. 알림이 생겼는지 확인할 때 써요.
    @Autowired
    private NotificationRepository notificationRepository;

    // 일정 표(schedules)를 읽고 쓰는 창고 담당이에요. "처리했다" 표시가 남았는지 볼 때 써요.
    @Autowired
    private ScheduleRepository scheduleRepository;

    // 일정을 저장하고 고치는 주방이에요. 일정 고치기와 알림 작업이 겹치는 상황을 만들 때 써요.
    @Autowired
    private CalendarService calendarService;

    // 알림 메일을 보내는 도구예요. 메일이 꺼져 있는지 볼 때만 써요.
    @Autowired
    private ReminderMailer reminderMailer;

    // 지금 시각을 알려 주는 시계예요. 서버가 쓰는 시계와 같은 것이 들어와요.
    @Autowired
    private Clock clock;

    // 스프링이 만들어 둔 도구들의 보관소예요. "이런 도구가 있는지" 물어볼 때 써요.
    @Autowired
    private ApplicationContext context;

    // 테스트가 끝날 때마다 아직 처리하지 않은 일정을 먼 미래 시각으로 전부 처리해 둔다 (전부 "너무 늦음"이 된다).
    // 테스트끼리 DB를 같이 쓰므로, 앞 테스트의 일정이 다음 테스트의 확인에 끼어들지 않게 하려는 것이다
    //
    // 풀어 쓰면 이래요. 테스트마다 일정을 여러 개 만드는데, 임시 DB는 테스트들이 함께 써요.
    // 그래서 앞 테스트가 남긴 "아직 처리 안 된 일정"이 다음 테스트의 알림 개수를 흐트러뜨릴 수 있어요.
    // 2999년이라는 아주 먼 시각으로 작업을 한 번 돌리면, 남은 일정은 모두 이미 시작한 것으로 보여서
    // 알림 없이 "처리했다" 표시만 남아요. 그러면 다음 테스트는 깨끗한 상태로 시작해요.
    //
    // (문법) @AfterEach 는 "테스트 메서드가 하나 끝날 때마다 이 메서드를 실행해 달라"는 이름표예요.
    @AfterEach
    void finishLeftovers() {
        reminderService.sendDueReminders(LocalDateTime.of(2999, 12, 31, 23, 59));
    }

    // 도우미: 연, 월, 일, 시, 분을 받아서 날짜와 시각 하나로 묶어 줘요. 테스트마다 시각을 적기 쉽게 하려는 거예요.
    // (문법) static 은 객체를 만들지 않고도 쓸 수 있다는 표시예요.
    private static LocalDateTime at(int year, int month, int day, int hour, int minute) {
        return LocalDateTime.of(year, month, day, hour, minute);
    }

    // 도우미: 로그인한 세션으로 "내 정보" 요청(/api/auth/me)을 보내서 내 회원 번호를 알아내요.
    // 알림은 회원 번호로 찾으니, 이 번호가 있어야 "이 사람의 알림"을 꺼낼 수 있어요.
    private long userIdOf(MockHttpSession session) throws Exception {
        // 가짜 GET 요청을 보내고, 돌아온 응답의 내용(JSON 글자)을 통째로 꺼내요.
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        // JSON 에서 "id" 값만 꺼내서 숫자로 돌려줘요. ("$.id" 는 "맨 위 칸의 id"라는 뜻이에요.)
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // 일정을 API로 만들고 번호를 돌려준다. remind 가 null 이면 알림 없음
    //
    // 도우미: 사이트에서 일정을 저장할 때와 같은 요청(POST /api/schedules)을 보내서 일정을 하나 만들어요.
    // 받는 것은 로그인 세션, 날짜, 시작 시각, 제목, "몇 분 전에 알릴지"예요.
    private long createSchedule(MockHttpSession session, String date, String start, String title, Integer remind)
            throws Exception {
        // 가짜 POST 요청을 보내요. 세션은 로그인 번호표이고, X-Requested-With 머리글은
        // "화면(fetch)에서 보낸 요청"이라는 표시예요. 요청 내용은 아래 scheduleJson 이 JSON 글자로 만들어요.
        // 응답은 andExpect 로 "201(새로 만들었어요)이어야 한다"고 확인해요. 다르면 테스트가 실패해요.
        String body = mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(scheduleJson(date, start, title, remind)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        // 응답 JSON 에서 새 일정의 번호(id)를 꺼내 돌려줘요.
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // 도우미: 일정 저장 요청에 실을 내용(JSON 글자)을 만들어요.
    // 예: {"date":"2031-03-10","startTime":"14:00","endTime":"","title":"치과","remindMinutes":10}
    // remind 가 null 이면 글자로 null 이 들어가서 "알림 없음"이 돼요.
    private static String scheduleJson(String date, String start, String title, Integer remind) {
        return "{\"date\":\"" + date + "\",\"startTime\":\"" + start + "\",\"endTime\":\"\",\"title\":\"" + title
                + "\",\"remindMinutes\":" + remind + "}";
    }

    // 고치기 요청 몸통: 만들 때와 같은 값 + "나만 보기" + 화면이 받은 판 번호
    //
    // 도우미: 일정을 고치는 요청(PUT)에 실을 JSON 글자를 만들어요. 만들 때의 내용에 두 칸이 더 있어요.
    // - privateToMe: "나만 보기"예요. 여기서는 늘 false(팀원에게도 보임)로 보내요.
    // - revision: 판 번호예요. 일정이 고쳐질 때마다 1씩 올라가요. 낡은 화면이 보낸 저장을 막으려고
    //   서버가 비교해요. 처음 만든 일정은 0이고, 한 번 고치면 1이에요.
    private static String editJson(String date, String start, String title, Integer remind, long revision) {
        return "{\"date\":\"" + date + "\",\"startTime\":\"" + start + "\",\"endTime\":\"\",\"title\":\"" + title
                + "\",\"remindMinutes\":" + remind + ",\"privateToMe\":false,\"revision\":" + revision + "}";
    }

    // 도우미: 이 회원의 알림을 가장 최근 것부터 최대 30개 꺼내요. 맨 앞(0번째)이 가장 새 알림이에요.
    private List<Notification> notificationsOf(long userId) {
        return notificationRepository.findTop30ByUserIdOrderByIdDesc(userId);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 알릴 시각이 되면 알림이 딱 한 번만 만들어진다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 14:00 일정에 "10분 전 알림"을 걸면, 13:49 까지는 아무것도 없다가 13:50 에
    //   알림이 하나 생기고, 그 뒤에 작업이 또 돌아도 같은 알림이 다시 생기지 않아요.
    // [왜 이 테스트가 있나요] 알림이 너무 일찍 가거나, 같은 알림이 매분 반복되는 실수를 놓치지 않으려고요.
    // [따라가 보기]
    //   1) 회원을 만들고 3월 10일 14:00 "치과" 일정(10분 전 알림)을 저장해요.
    //   2) 13:49 로 작업을 돌리면 알림이 없고, 13:50 으로 돌리면 알림이 하나 생겨요.
    //   3) 13:51 로 또 돌려도 알림은 그대로 하나예요. 일정 줄에 "처리했다" 표시가 남아 있어서예요.
    @Test
    void remindsOnceAtTheRightMinute() throws Exception {
        // 준비: 가입하고 로그인하고 설문까지 마친 회원을 만들어요. 그 회원의 번호와 일정 번호도 받아 둬요.
        // (문법) TestAccounts.surveyed 는 테스트용 도우미예요. 만들어진 로그인 세션을 돌려줘요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-once@example.com", "알림", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        long scheduleId = createSchedule(session, "2031-03-10", "14:00", "치과", 10);

        // 알릴 시각(13:50) 1분 전에는 아무것도 생기지 않는다
        // 실행: 알림 작업을 13:49 라고 치고 한 번 불러요. 확인: 이 회원의 알림 목록이 비어 있어야 해요.
        // (문법) at(...) 은 위에서 만든 도우미예요. isEmpty() 는 "비어 있다"를 확인해요.
        reminderService.sendDueReminders(at(2031, 3, 10, 13, 49));
        assertThat(notificationsOf(userId)).isEmpty();

        // 13:50 이 되면 알림 하나
        // 같은 작업을 13:50 으로 부르면 알림이 만들어져요. hasSize(1) 은 "목록 길이가 1"이라는 확인이에요.
        reminderService.sendDueReminders(at(2031, 3, 10, 13, 50));
        List<Notification> list = notificationsOf(userId);
        assertThat(list).hasSize(1);
        // 알림 문장, 어느 일정의 알림인지, 만든 시각, 아직 안 읽음(읽은 시각이 비어 있음)을 차례로 확인해요.
        // (문법) isEqualTo(값) 는 "이 값과 같다", isNull() 은 "비어 있다"는 확인이에요.
        assertThat(list.get(0).getMessage()).isEqualTo("10분 뒤 일정: 3월 10일 14:00 치과");
        assertThat(list.get(0).getScheduleId()).isEqualTo(scheduleId);
        assertThat(list.get(0).getCreatedAt()).isEqualTo(at(2031, 3, 10, 13, 50));
        assertThat(list.get(0).getReadAt()).isNull();
        // 일정 줄에 "처리했다" 표시(remindedAt)가 남았는지 DB 에서 다시 읽어 확인해요.
        assertThat(scheduleRepository.findById(scheduleId).orElseThrow().getRemindedAt()).isNotNull();

        // 1분 뒤에 다시 돌아도 또 만들지 않는다 (서버를 다시 켠 뒤도 같다: 처리했다는 표시가 DB에 남아 있다)
        reminderService.sendDueReminders(at(2031, 3, 10, 13, 51));
        assertThat(notificationsOf(userId)).hasSize(1);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 알림을 고르지 않은 일정은 알리지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 알림 시간(remind)을 비워 저장한 일정은 시작 직전이 되어도 알림이 생기지 않아요.
    // [왜 이 테스트가 있나요] "알림 없음"을 골랐는데 알림이 오는 실수를 놓치지 않으려고요.
    // [따라가 보기] 1) 알림 없는 14:00 일정을 저장해요. 2) 시작 1분 전(13:59)으로 작업을 돌려요.
    //   3) 알림이 하나도 없어요.
    @Test
    void noReminderWhenNotChosen() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-none@example.com", "없음", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        // 마지막 값 null 이 "알림 없음"이에요.
        createSchedule(session, "2031-04-10", "14:00", "알림 없는 일정", null);

        // 위의 테스트와 같은 방식으로 작업을 돌리고 알림이 없는지 확인해요.
        reminderService.sendDueReminders(at(2031, 4, 10, 13, 59));
        assertThat(notificationsOf(userId)).isEmpty();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 늦었더라도 아직 시작 전이면 알린다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 알릴 시각이 지난 뒤에 작업이 돌았어도, 일정이 아직 시작하지 않았으면 알림을 만들어요.
    //   문장의 "몇 분 뒤"는 알림을 만든 지금부터 시작까지 남은 시간이에요.
    // [왜 이 테스트가 있나요] 서버가 꺼져 있던 동안의 알림이 통째로 사라지는 실수를 놓치지 않으려고요.
    // [따라가 보기] 1) 14:00 일정에 60분 전 알림(알릴 시각 13:00)을 걸어요. 2) 13:30 에 작업이 처음 돌아요.
    //   3) 알림 하나가 생기고, 문장은 "30분 뒤"예요.
    @Test
    void lateButBeforeStartStillReminds() throws Exception {
        // 준비: 회원을 만들고 14:00 면접 일정(60분 전 알림)을 저장해요. 방법은 첫 테스트와 같아요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-late@example.com", "늦음", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        createSchedule(session, "2031-05-10", "14:00", "면접", 60);

        // 13:00 에 알렸어야 하는데 서버가 꺼져 있다가 13:30 에 켜진 경우: 아직 시작 전이라 늦게라도 알린다
        reminderService.sendDueReminders(at(2031, 5, 10, 13, 30));
        List<Notification> list = notificationsOf(userId);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).getMessage()).isEqualTo("30분 뒤 일정: 5월 10일 14:00 면접");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 이미 시작한 일정은 알리지 않고 표시만 남긴다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 작업이 돌았을 때 일정이 이미 시작했다면 알림은 만들지 않고, "처리했다" 표시만 남겨요.
    //   그 뒤에 또 돌아도 알림은 생기지 않아요.
    // [왜 이 테스트가 있나요] 서버를 다시 켰을 때 지난 일정의 알림이 한꺼번에 쏟아지는 실수를 놓치지 않으려고요.
    // [따라가 보기] 1) 14:00 일정(10분 전 알림)을 저장해요. 2) 14:05 에 작업이 처음 돌아요.
    //   3) 알림은 없고 표시는 남아요. 4) 14:06 에 또 돌아도 알림은 없어요.
    @Test
    void tooLateAfterStartIsSkipped() throws Exception {
        // 준비: 회원과 14:00 수업 일정(10분 전 알림)을 만들어요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-skip@example.com", "건너뜀", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        long scheduleId = createSchedule(session, "2031-06-10", "14:00", "수업", 10);

        // 서버가 14:05 에야 켜졌으면 이미 시작한 일정이라 알리지 않고, 처리했다는 표시만 남긴다
        reminderService.sendDueReminders(at(2031, 6, 10, 14, 5));
        assertThat(notificationsOf(userId)).isEmpty();
        assertThat(scheduleRepository.findById(scheduleId).orElseThrow().getRemindedAt()).isNotNull();

        // 표시가 남았으니 한 번 더 돌아도 여전히 알림이 없어야 해요.
        reminderService.sendDueReminders(at(2031, 6, 10, 14, 6));
        assertThat(notificationsOf(userId)).isEmpty();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 시간을 옮기면 다시 알리고, 제목만 고치면 다시 알리지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이미 알림이 간 일정이라도 시작 시각을 옮기면 새 시각에 알림이 또 가요.
    //   제목만 고쳤을 때는 알릴 시각이 그대로라서 또 가지 않아요.
    // [왜 이 테스트가 있나요] 시간을 바꿨는데 알림이 안 오거나, 오타만 고쳤는데 알림이 또 오는 실수를
    //   놓치지 않으려고요. (고칠 때 "처리했다" 표시를 지울지 말지는 Schedule 의 update 가 정해요.)
    // [따라가 보기]
    //   1) 14:00 회의(10분 전)를 저장하고 13:50 에 작업을 돌려요. 알림이 하나 생겨요.
    //   2) 제목만 "팀 회의"로 고치고 13:52 에 돌려요. 알림은 그대로 하나예요.
    //   3) 시작을 15:00 으로 옮기고 14:49 에 돌리면 아직 하나, 14:50 에 돌리면 둘이 돼요.
    @Test
    void changingTheTimeRemindsAgainButTitleOnlyDoesNot() throws Exception {
        // 준비: 회원과 14:00 회의 일정(10분 전 알림)을 만들어요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-edit@example.com", "고침", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        long id = createSchedule(session, "2031-07-10", "14:00", "회의", 10);

        // 13:50 에 작업을 돌리면 첫 알림이 하나 생겨요.
        reminderService.sendDueReminders(at(2031, 7, 10, 13, 50));
        assertThat(notificationsOf(userId)).hasSize(1);

        // 제목만 고치면 알릴 시각이 그대로라 다시 알리지 않는다
        // 가짜 PUT 요청(고쳐 주세요)을 보내요. 마지막 값 0 은 판 번호예요(처음 만든 판).
        // isOk() 는 응답이 200(잘 됐어요)이어야 한다는 확인이에요.
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(editJson("2031-07-10", "14:00", "팀 회의", 10, 0)))
                .andExpect(status().isOk());
        // 고친 뒤 13:52 에 돌려도 알림은 여전히 하나예요.
        reminderService.sendDueReminders(at(2031, 7, 10, 13, 52));
        assertThat(notificationsOf(userId)).hasSize(1);

        // 시작 시각을 15:00 으로 옮기면 새 시각(14:50)에 다시 알린다
        // 한 번 고쳤으니 판 번호가 1이 되어서, 이번에는 1을 보내요.
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(editJson("2031-07-10", "15:00", "팀 회의", 10, 1)))
                .andExpect(status().isOk());
        // 새 알릴 시각(14:50) 1분 전에는 아직 하나, 14:50 이 되면 둘이 돼요.
        reminderService.sendDueReminders(at(2031, 7, 10, 14, 49));
        assertThat(notificationsOf(userId)).hasSize(1);
        reminderService.sendDueReminders(at(2031, 7, 10, 14, 50));
        // 가장 새 알림(0번째)의 문장에는 옮긴 시각 15:00 이 들어 있어야 해요.
        List<Notification> list = notificationsOf(userId);
        assertThat(list).hasSize(2);
        assertThat(list.get(0).getMessage()).isEqualTo("10분 뒤 일정: 7월 10일 15:00 팀 회의");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 알림 작업 두 개가 같은 순간에 돌아도 일정마다 알림은 하나다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 같은 순간에 작업이 두 번 돌아도(서버가 두 대이거나 작업이 겹쳐도) 알림은 일정당 하나예요.
    // [왜 이 테스트가 있나요] 두 작업이 동시에 같은 일정을 보고 각자 알림을 만들어서 같은 알림이
    //   둘씩 생기는 실수를 놓치지 않으려고요. 일정 줄의 "처리했다" 표시를 남기는 데 성공한 쪽만
    //   알림을 만들게 해서 막아요(ReminderService 의 remindOne).
    // [따라가 보기]
    //   1) 14:00, 14:01 ... 14:04 에 시작하는 일정 다섯 개를 5분 전 알림으로 저장해요.
    //   2) 작업 두 개가 14:00 이라는 같은 시각으로 동시에 출발해요.
    //   3) 14:00 일정은 이미 시작해서 건너뛰고, 나머지 넷은 한 번씩만 알림이 생겨서 모두 4개예요.
    @Test
    void twoRunsAtTheSameMomentMakeOneNotificationPerSchedule() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-race@example.com", "동시", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        // (문법) for (int i = 0; i < 5; i++) 는 i 를 0부터 4까지 바꿔 가며 안의 줄을 다섯 번 되풀이해요.
        // "14:0" + i 는 글자 이어 붙이기라서 14:00, 14:01 ... 14:04 가 돼요.
        for (int i = 0; i < 5; i++) {
            createSchedule(session, "2031-08-10", "14:0" + i, "일정" + i, 5);
        }

        // 알림 작업 두 개가 같은 순간에 돈다 (서버 두 대이거나, 작업이 겹친 경우)
        // 일꾼(스레드) 두 명을 둔 풀(pool)을 만들어요. 스레드는 동시에 일하는 일꾼 한 명이에요.
        // ready 는 출발선이에요. 숫자가 1인 동안 두 일꾼은 await() 에서 기다려요.
        LocalDateTime now = at(2031, 8, 10, 14, 0);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        // 일꾼 두 명에게 같은 일을 맡겨요. 일은 "출발선에서 기다렸다가 알림 작업을 now 로 부르기"예요.
        // (문법) () -> { ... } 는 이름 없이 짧게 쓴 메서드(람다)예요. Future 는 나중에 받을 결과표예요.
        for (int i = 0; i < 2; i++) {
            // 출발선에서 기다렸다가(await) 작업을 부르고, 새로 만든 알림 수를 결과표에 담아요.
            results.add(pool.submit(() -> {
                ready.await();
                return reminderService.sendDueReminders(now);
            }));
        }
        // 출발선을 풀어서 두 일꾼이 거의 같은 순간에 출발하게 해요.
        ready.countDown();
        // 두 일이 모두 끝날 때까지 기다려요. 일 안에서 오류가 났다면 여기서 드러나요.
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
    //
    // ------------------------------------------------------------------------------
    // 테스트: 일정 제목을 고치는 중에 알림 작업이 돌아도 알림은 한 번이다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 제목만 고치는 일과 알림 작업이 동시에 일어나도, 그 일정의 알림은 정확히 하나예요.
    // [왜 이 테스트가 있나요] 옛 실수(위 Codex 9번)를 다시 만들지 않으려고요. 고치는 사이에 작업이 표시를
    //   남기고 고치기가 옛 값으로 덮어써서 표시가 지워지면, 1분 뒤 같은 알림이 또 갔어요.
    // [따라가 보기]
    //   1) 날짜를 하루씩 바꿔 가며 40번 되풀이해요. 한 번은 한 판이에요.
    //   2) 일정을 만들고, "제목 고치기"와 "알림 작업"을 같은 순간에 출발시켜요.
    //   3) 1분 뒤 작업을 한 번 더 돌려요.
    //   4) 제목은 바뀌어 있고, 처리 표시는 남아 있고, 이 일정의 알림은 정확히 1개여야 해요.
    @Test
    void editingTheTitleWhileTheJobRunsStillRemindsOnce() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-edit-race@example.com", "경합", "STUDENT", "SOLO");
        long userId = userIdOf(session);

        // 40번 되풀이해요. 동시에 일어나는 일은 어긋나는 순간이 매번 달라서, 여러 번 해 봐야 잡혀요.
        for (int round = 0; round < 40; round++) {
            // 판마다 날짜를 하루씩 미뤄요(plusDays). 일정끼리 섞이지 않게 하려는 거예요.
            LocalDateTime start = at(2034, 1, 1, 14, 0).plusDays(round);
            long id = createSchedule(session, start.toLocalDate().toString(), "14:00", "회의" + round, 10);
            // 알릴 시각은 시작 10분 전이에요.
            LocalDateTime remindAt = start.minusMinutes(10);
            String newTitle = "제목만 바꿈" + round;

            // Together.run 은 아래 두 일을 거의 같은 순간에 시작해 주는 테스트용 도우미예요.
            // 첫째는 서비스로 직접 제목 고치기(시간은 그대로, 판 번호 0), 둘째는 알릴 시각으로 알림 작업 부르기예요.
            Together.run(List.of(
                    () -> calendarService.updateSchedule(userId, id, 0L,
                            new ScheduleInput(start.toLocalDate(), start.toLocalTime(), null, newTitle, 10, false)),
                    () -> reminderService.sendDueReminders(remindAt)));
            // 1분 뒤 작업이 한 번 더 돈다. 처리 표시가 지워졌다면 여기서 두 번째 알림이 생긴다
            reminderService.sendDueReminders(remindAt.plusMinutes(1));

            // 확인 1) DB 에서 일정을 다시 읽어서 제목이 바뀌었고 "처리했다" 표시가 남아 있는지 봐요.
            Schedule schedule = scheduleRepository.findById(id).orElseThrow();
            assertThat(schedule.getTitle()).isEqualTo(newTitle);
            assertThat(schedule.getRemindedAt()).isNotNull();
            // 확인 2) 이 회원의 알림 중에서 이 일정의 알림만 골라 개수를 세요.
            // (문법) .stream().filter(n -> ...) 은 목록에서 조건에 맞는 것만 남기는 도구예요. count() 는 개수를 세요.
            long count = notificationRepository.findTop30ByUserIdOrderByIdDesc(userId).stream()
                    .filter(n -> n.getScheduleId().equals(id)).count();
            // as(...) 는 실패했을 때 "몇 번째 판에서 틀렸는지" 알려 주는 설명이에요. %d 자리에 round 가 들어가요.
            assertThat(count).as("round %d", round).isEqualTo(1);
        }
    }

    // 독립 리뷰 E3: 지난 시각의 알림이 쌓이면, 작업이 한 차례에 200개만(알릴 시각이 이른 것부터) 처리해서 다른 사람의 알림이 늦거나 빠졌다.
    // 이제 이미 시작한 일정의 밀린 알림은 한 문장으로 표시만 하고, 알릴 때가 된 것은 한 차례에 모두 처리한다
    //
    // ------------------------------------------------------------------------------
    // 테스트: 밀린 알림이 많아도 다른 사람의 알림이 늦지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 한 사람이 밀린 일정을 아주 많이 쌓아 두어도, 한 차례의 작업 안에서 다른 사람의
    //   알림이 제때 만들어지고, 처리 안 된 일정이 남지 않아요.
    //   (작업은 일정을 200개씩 끊어 읽어요. 밀린 것이 200개를 넘는 경우를 일부러 만들어요.)
    // [왜 이 테스트가 있나요] 옛 실수(위 독립 리뷰 E3)를 다시 만들지 않으려고요. 옛 방식은 한 차례에
    //   200개만 처리해서, 지난 알림이 쌓이면 다른 사람의 알림이 늦거나 빠졌어요.
    // [따라가 보기]
    //   1) 첫째 회원에게 이미 시작한 옛 일정 250개와, 시작 전이지만 알릴 때가 지난 일정 210개를 DB 에 넣어요.
    //   2) 둘째 회원이 3월 3일 14:00 면접(10분 전)을 저장해요.
    //   3) 13:50 으로 작업을 한 번만 돌려요.
    //   4) 둘째 회원의 알림은 제때 하나 생기고, 첫째 회원은 210개의 알림만 받고 250개는 알림 없이 처리돼요.
    @Test
    void aBacklogDoesNotDelayOtherPeoplesReminders() throws Exception {
        MockHttpSession piler = TestAccounts.surveyed(mvc, "rem-backlog-a@example.com", "쌓기", "STUDENT", "SOLO");
        long pilerId = userIdOf(piler);
        // 예전에 받아 둔(또는 서버가 꺼져 있던 동안 밀린) 알림: 이미 시작한 일정 250개, 아직 시작 전이지만 알릴 때가 지난 일정 210개
        // API 로 460번 저장하면 느리고, 지난 알릴 시각은 API 가 받아 주지도 않아서 일정 객체를 직접 만들어 DB 에 넣어요.
        // (문법) new Schedule(...) 은 일정 카드를 하나 만드는 줄이에요. 값은 회원 번호, 날짜, 시작 시각,
        // 끝 시각(null = 없음), 제목, 몇 분 전 알림, 나만 보기 순서예요.
        List<Schedule> backlog = new ArrayList<>();
        // 1900년의 일정은 이미 시작한 것이에요. 이런 일정은 알림 없이 표시만 남겨져야 해요.
        for (int i = 0; i < 250; i++) {
            backlog.add(new Schedule(pilerId, LocalDate.of(1900, 1, 2), LocalTime.of(0, 0), null, "옛" + i, 5, false));
        }
        // 2033-03-03 15:00 일정에 하루(1440분) 전 알림이에요. 알릴 시각은 전날 15:00 이라 이미 지났지만, 시작은 아직이에요.
        for (int i = 0; i < 210; i++) {
            backlog.add(new Schedule(pilerId, LocalDate.of(2033, 3, 3), LocalTime.of(15, 0), null, "늦은" + i, 1440, false));
        }
        // 460개를 DB 에 한꺼번에 저장해요.
        scheduleRepository.saveAll(backlog);
        // 다른 회원을 만들고 평범한 일정(14:00 면접, 10분 전 알림)을 하나 저장해요.
        MockHttpSession other = TestAccounts.surveyed(mvc, "rem-backlog-b@example.com", "다른사람", "STUDENT", "SOLO");
        long otherId = userIdOf(other);
        createSchedule(other, "2033-03-03", "14:00", "면접", 10);

        // 실행: 작업을 13:50 으로 단 한 번 돌려요.
        reminderService.sendDueReminders(at(2033, 3, 3, 13, 50));

        // 한 차례 만에 다른 사람의 알림이 제때 생긴다
        // (문법) extracting(Notification::getMessage) 는 알림들에서 문장만 뽑아 목록으로 만들어요.
        // containsExactly(...) 는 "딱 이 내용만, 이 순서로 들어 있다"는 확인이에요.
        assertThat(notificationsOf(otherId)).extracting(Notification::getMessage)
                .containsExactly("10분 뒤 일정: 3월 3일 14:00 면접");
        // 시작 전인 210개는 늦게라도 알림이 생기고, 이미 시작한 250개는 알림 없이 처리됐다. 처리 안 된 것이 남지 않는다
        // 첫째 회원의 안 읽은 알림이 210개이고, 아직 처리 안 된 일정(알릴 때가 지난 것)이 없어야 해요.
        assertThat(notificationRepository.countByUserIdAndReadAtIsNull(pilerId)).isEqualTo(210);
        assertThat(scheduleRepository.findDueReminders(at(2033, 3, 3, 13, 50), PageRequest.of(0, 10))).isEmpty();
    }

    // 독립 리뷰 E3: 알릴 시각이 이미 지난 알림은 저장할 때 받지 않는다 (예전에는 받아서 작업의 줄을 막았다)
    //
    // ------------------------------------------------------------------------------
    // 테스트: 알릴 시각이 이미 지났으면 저장할 때 400 으로 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 알릴 시각이 이미 지난 알림은 일정을 저장하는 요청에서 400(보낸 내용이 잘못됐어요)으로
    //   거절하고, 이유를 알려 주는 문장을 돌려줘요. 알림을 비우면 같은 일정도 저장돼요.
    //   (이 검사는 CalendarService 의 checkReminderNotPast 가 해요.)
    // [왜 이 테스트가 있나요] 지난 시각의 알림을 받아 두면 알림 작업의 줄을 막는 옛 실수(위 E3)를
    //   놓치지 않으려고요.
    // [따라가 보기]
    //   1) 1900-01-01 00:00 일정에 5분 전 알림을 걸면 알릴 시각(12월 31일 23:55)이 지났다며 400 이에요.
    //   2) 오늘 23:59 일정에 하루 전 알림을 걸면 알릴 시각이 어제라서 400 이에요.
    //   3) 같은 오늘 23:59 일정을 알림 없이 저장하면 201(새로 만들었어요)이에요.
    @Test
    void reminderTimesThatHavePassedAreRefused() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-past@example.com", "지남", "STUDENT", "SOLO");

        // 가짜 POST 요청으로 일정 저장을 시도해요. isBadRequest() 는 응답이 400 이어야 한다는 확인이고,
        // jsonPath("$.message").value(...) 는 응답 JSON 의 message 칸이 이 문장과 같아야 한다는 확인이에요.
        // 첫째 시도: 1900년 일정에 5분 전 알림이에요. 알릴 시각이 한참 지났으니 거절돼요.
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(scheduleJson("1900-01-01", "00:00", "옛날", 5)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("알림 시각(12월 31일 23:55)이 이미 지났어요. 알림을 더 짧게 고르거나 '알림 없음'으로 해 주세요."));
        // 오늘 밤 일정이어도 "하루 전"은 어제라서 이미 지났다
        // 서버 시계로 오늘 날짜를 구해요(LocalDate.now(clock)). 테스트를 어느 날 돌려도 맞게 하려는 거예요.
        String today = LocalDate.now(clock).toString();
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(scheduleJson(today, "23:59", "오늘 밤", 1440)))
                .andExpect(status().isBadRequest());
        // 알림 없이는 된다
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(scheduleJson(today, "23:59", "오늘 밤", null)))
                .andExpect(status().isCreated());
    }

    // 지난 일정의 제목만 고치는 것처럼 알림이 그대로면 검사하지 않는다. 시각을 옮겨서 알림이 새로 걸리는데 그 시각이 지났으면 400
    //
    // ------------------------------------------------------------------------------
    // 테스트: 지난 일정도 알림을 건드리지 않는 고치기는 된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이미 지난 일정이라도 알림 설정과 시각이 그대로면(제목만 고치면) 저장돼요.
    //   시각을 옮겨서 새로 걸리는 알림의 시각이 지났다면 400 이고, 알림을 비우면 저장돼요.
    // [왜 이 테스트가 있나요] 위의 "지난 알림 거절" 규칙이 너무 넓어져서, 옛 일정의 메모 한 줄도 못 고치게
    //   되는 실수를 놓치지 않으려고요. (새로 걸리는지는 Schedule 의 wouldRearm 이 판단해요.)
    // [따라가 보기]
    //   1) 2020-05-05 10:00 "지난 회의"(10분 전 알림)를 DB 에 바로 넣어요.
    //   2) 제목만 "지난 회의 메모"로 고치면 200(잘 됐어요)이에요.
    //   3) 시작을 10:30 으로 옮기면 새 알릴 시각이 지났으니 400 이에요.
    //   4) 시작을 10:30 으로 옮기되 알림을 비우면 200 이에요.
    @Test
    void aPastScheduleCanBeEditedWhenItsReminderIsNotTouched() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-past-edit@example.com", "지난일정", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        // 지난 시각의 일정은 API 로는 못 만들어서(위의 테스트 참고) 일정 객체를 직접 DB 에 저장해요.
        Schedule old = scheduleRepository.save(new Schedule(userId, LocalDate.of(2020, 5, 5), LocalTime.of(10, 0), null,
                "지난 회의", 10, false));

        // 제목만 고쳐요. 알릴 시각(09:50)과 시작 시각이 그대로라서 지났는지 검사하지 않아요.
        mvc.perform(put("/api/schedules/" + old.getId()).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(editJson("2020-05-05", "10:00", "지난 회의 메모", 10, 0)))
                .andExpect(status().isOk());
        // 시작을 10:30 으로 옮겨요. 새 알릴 시각(10:20)이 이미 지났으니 거절돼요. (판 번호는 한 번 고쳤으니 1)
        mvc.perform(put("/api/schedules/" + old.getId()).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(editJson("2020-05-05", "10:30", "지난 회의 메모", 10, 1)))
                .andExpect(status().isBadRequest());
        // 같은 이동이어도 알림을 null 로 비우면 걸릴 알림이 없어서 저장돼요. 거절된 요청은 판 번호를 올리지 않아서 여전히 1이에요.
        mvc.perform(put("/api/schedules/" + old.getId()).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(editJson("2020-05-05", "10:30", "지난 회의 메모", null, 1)))
                .andExpect(status().isOk());
    }

    // 독립 리뷰 E7: 14:00 일정의 "10분 전" 알림이 간 뒤 14:20, "30분 전"으로 바꾸면 알릴 시각은 13:50 그대로라서 다시 알리지 않았다.
    // 시작 시각이 바뀌었으면 다시 알린다 (늦었지만 시작 전이므로 바로 다음 차례에)
    //
    // ------------------------------------------------------------------------------
    // 테스트: 알릴 시각은 그대로여도 시작 시각을 옮기면 다시 알린다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 알릴 시각이 우연히 같더라도 일정의 시작 시각이 바뀌었으면 알림을 다시 만들어요.
    // [왜 이 테스트가 있나요] 위 E7 의 옛 실수를 다시 만들지 않으려고요. 알림이 간 뒤 일정을 14:20 으로
    //   옮기고 "30분 전"으로 바꾸면 알릴 시각이 13:50 그대로여서 알림이 다시 가지 않았어요.
    // [따라가 보기]
    //   1) 14:00 회의(10분 전)가 13:50 에 알림 하나를 만들어요.
    //   2) 일정을 14:20 시작, 30분 전으로 고쳐요. 알릴 시각은 여전히 13:50 이에요.
    //   3) 13:53 에 작업이 돌면 두 번째 알림이 생기고, 문장은 남은 시간 "27분 뒤"로 써요.
    @Test
    void movingTheStartRemindsAgainEvenWhenTheReminderTimeStaysTheSame() throws Exception {
        // 준비: 회원과 14:00 회의(10분 전)를 만들고, 13:50 에 작업을 돌려 첫 알림을 받아요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "rem-move@example.com", "옮김", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        long id = createSchedule(session, "2031-07-11", "14:00", "회의", 10);
        reminderService.sendDueReminders(at(2031, 7, 11, 13, 50));
        assertThat(notificationsOf(userId)).hasSize(1);

        // 시작 14:20, 30분 전으로 고쳐요(알릴 시각 14:20 - 30분 = 13:50 으로 그대로예요).
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(editJson("2031-07-11", "14:20", "회의", 30, 0)))
                .andExpect(status().isOk());
        // 13:53 에 돌리면 일정은 아직 시작 전(14:20)이라 늦게라도 알려요.
        reminderService.sendDueReminders(at(2031, 7, 11, 13, 53));

        // 가장 새 알림(0번째)의 문장은 13:53 부터 14:20 까지 남은 27분을 말해요.
        List<Notification> list = notificationsOf(userId);
        assertThat(list).hasSize(2);
        assertThat(list.get(0).getMessage()).isEqualTo("27분 뒤 일정: 7월 11일 14:20 회의");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 남은 시간을 말로 바꾸는 규칙
    // ------------------------------------------------------------------------------
    // [지키는 약속] 남은 분을 "5분 뒤", "1시간 뒤", "1시간 30분 뒤", "하루 뒤"처럼 사람이 읽는 말로
    //   바꿔요 (ReminderService 의 leftText).
    // [왜 이 테스트가 있나요] 알림 문장 맨 앞이 이상하게 바뀌는 것을 놓치지 않으려고요.
    // [따라가 보기] 60분 미만은 분만, 60분 이상은 시간과 남는 분, 1440분(24시간) 이상은 "하루 뒤"예요.
    //   서버도 가짜 요청도 쓰지 않고 메서드만 바로 불러서 확인해요.
    @Test
    void wordingOfTimeLeft() {
        // 아래 네 줄은 "넣는 분 -> 나오는 말"을 하나씩 확인해요. 60분 미만, 딱 60분, 시간과 분, 하루 이상 순서예요.
        assertThat(ReminderService.leftText(5)).isEqualTo("5분 뒤");
        assertThat(ReminderService.leftText(60)).isEqualTo("1시간 뒤");
        assertThat(ReminderService.leftText(90)).isEqualTo("1시간 30분 뒤");
        assertThat(ReminderService.leftText(1440)).isEqualTo("하루 뒤");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 시계는 한국 시간이고, 메일과 1분 작업은 테스트에서 꺼져 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 서버의 시계는 한국 시간(Asia/Seoul)이고, 메일 서버 설정이 없으면 메일을 보내지
    //   않으며, 1분마다 도는 알림 작업(ReminderJob)은 테스트에서 만들어지지 않아요.
    // [왜 이 테스트가 있나요] 시간대가 어긋나면 알림이 몇 시간씩 일찍 오거나 늦게 와요. 또 테스트 중에
    //   진짜 메일이 나가거나 진짜 작업이 몰래 돌면 다른 테스트의 알림 개수가 흐트러져요.
    // [따라가 보기] 1) 시계의 시간대를 읽어요. 2) 메일 도구가 쓸 수 없는 상태인지 물어요.
    //   3) 스프링이 ReminderJob 을 만들어 두었는지 물어요. 없어야 해요.
    @Test
    void clockIsKoreanTimeAndMailIsOffByDefault() {
        // ZoneId.of("Asia/Seoul") 은 한국 시간대예요. 시계가 그 시간대인지 확인해요.
        assertThat(clock.getZone()).isEqualTo(ZoneId.of("Asia/Seoul"));
        // 메일 서버 설정이 없으면 메일은 보내지 않는다. 그래도 서버(테스트)는 문제없이 켜진다
        assertThat(reminderMailer.isAvailable()).isFalse();
        // 1분마다 도는 작업은 테스트에서 꺼져 있다
        assertThat(context.getBeanNamesForType(ReminderJob.class)).isEmpty();
    }

}

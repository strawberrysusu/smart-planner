// ====================================================================================
// 이 파일 한눈에 보기: RangeWriteApiTests.java
// ====================================================================================
// [한마디로]
// "여행처럼 며칠에 걸친 일정(기간 일정)"을 만들고, 고치고, 지우는 기능이 약속대로 움직이는지
// 확인하는 테스트 모음이에요. 식당으로 치면, 사흘짜리 단체 예약을 받고, 늘리고, 줄이고,
// 취소하는 과정을 가짜 손님으로 미리 점검하는 거예요.
//
// [왜 필요한가요]
// 기간 일정은 규칙이 많아요. 최대 며칠인지, 끝나는 날이 시작하는 날보다 빠르면 안 되는지,
// 알림은 언제 울려야 하는지 같은 규칙이에요. 누가 코드를 고치다가 이 규칙 중 하나를 깨뜨려도
// 이 테스트가 바로 빨간색으로 알려 줘요.
//
// [사이트에서 언제 실행되나요]
// 사이트에서는 실행되지 않아요. 테스트(src/test 폴더)에서만 돌아요. 사이트에서 일정을
// 저장하거나 지울 때 서버가 하는 일(CalendarController 의 일정 만들기, 고치기, 지우기)을
// 가짜 요청으로 똑같이 따라 해 봐요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 사흘짜리 일정은 한 건으로 저장되고, 기간을 늘리고 줄이고 지울 수 있어요.
// - 같은 요청 번호(requestId)로 다시 보내도 일정이 두 개가 되거나 옛 내용으로 되돌아가지 않아요.
// - 기간은 시작일과 종료일을 포함해 366일까지예요. 잘못된 요청은 아무것도 바꾸지 않아요.
// - 종료 날짜 칸이 없던 옛 화면의 요청도 예전처럼 움직여요.
// - 로그인과 확인 표시가 없으면 막히고, 주인이 아닌 사람은 못 고쳐요. 낡은 화면은 409 로 막혀요.
// - 알림은 첫날 시작 시각을 기준으로 한 번만 울리고, 시작일을 옮길 때만 다시 걸려요.
// - 이미 진행 중인 기간 일정의 늦은 알림은 보내지 않아요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → 서버의 CalendarController(일정 만들기, 고치기, 지우기), CalendarService(규칙 검사),
// ReminderService(알림 만들기), 도우미 TestAccounts(가입과 로그인).
//
// [이 파일에 나오는 낯선 말]
// - 기간 일정: 하루가 아니라 며칠에 걸친 일정이에요. 종료 날짜(endDate) 칸에 마지막 날을 적어요.
// - 판 번호(revision): 일정을 고칠 때마다 1씩 늘어나는 번호예요. 낡은 화면이 보낸 요청을 걸러요.
// - 요청 번호(requestId): 같은 저장 요청이 두 번 도착해도 한 번만 처리하려고 붙이는 이름표예요.
// - 알림: 일정이 시작하기 전에 미리 알려 주는 기능이에요. "10분 전"처럼 고를 수 있어요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - assertThat(...): "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.calendar 폴더(패키지)에 있어요. 이 테스트가 확인하는 일정 기능의
// 서버 코드와 같은 폴더 이름이에요. 테스트 코드는 src/test 쪽에 따로 모여 있어요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - HEADER: 우리 화면이 요청마다 붙이는 확인 표시(X-Requested-With)의 이름 (TestAccounts)
// - assertThat, tuple: 결과를 확인하고, 여러 값을 한 묶음으로 비교하는 도구 (AssertJ)
// - post, put, delete, status, jsonPath: 가짜 요청을 만들고 응답을 확인하는 도구 (MockMvc)
// - Clock: 시계예요. 테스트에서는 시각을 고정해 둔 가짜 시계를 써요
// - JsonPath: 응답 JSON 글자에서 원하는 값을 꺼내는 도구
// - TestAccounts: 가입하고 로그인한 사람을 만들어 주는 도우미
// - ReminderService: 알림을 만드는 서버 쪽 코드. 테스트가 직접 불러서 "알림 시각이 됐다"고 흉내 내요
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.planner.auth.LoginSession;
import com.planner.notification.Notification;
import com.planner.notification.NotificationRepository;
import com.planner.notification.ReminderService;
import com.planner.support.TestAccounts;
import tools.jackson.databind.json.JsonMapper;

// 실제 컨트롤러, 로그인 확인, 트랜잭션(여러 DB 작업을 한 묶음으로 처리하는 것), 조회를 그대로 쓰되,
// 진짜 DB, 진짜 메일, 정해진 시각마다 도는 자동 작업은 켜지 않는다는 뜻이에요.
//
// @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// properties 안의 두 값이 위의 "켜지 않는 것"을 정해요.
// - planner.reminders.enabled=false: 알림을 알아서 보내는 자동 작업을 꺼요. 대신 테스트가
//   ReminderService 를 직접 불러서 "지금이 알림 시각이다"를 원하는 때에 흉내 내요.
// - spring.mail.host= (빈 값): 메일 서버를 비워서 실제 메일이 나가지 않게 해요.
// @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요. 테스트가 끝나면 사라져요.
@SpringBootTest(properties = {"planner.reminders.enabled=false", "spring.mail.host="})
@AutoConfigureMockMvc
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.ANY)
class RangeWriteApiTests {
    // 기본 일정 주소예요. 하루짜리와 기간 일정 모두 쓸 수 있고, 옛 화면이 쓰던 주소이기도 해요.
    private static final String OLD = "/api/schedules";
    // 기간 일정용 주소예요. 서버는 OLD 와 같은 메서드가 이 주소도 함께 맡아요.
    private static final String RANGE = OLD + "/range";
    // 테스트 전체가 쓰는 기본 기간: 12월 11일부터 13일까지, 시작일과 종료일을 포함해 3일이에요.
    private static final String FIRST = "2026-12-11";
    private static final String LAST = "2026-12-13";
    // (문법) static final 은 "객체 없이 쓸 수 있고, 한 번 정하면 바꿀 수 없다"는 뜻이에요.
    // JSON: 자바의 Map 을 JSON 글자로 바꿔 주는 도구예요. 요청에 실을 내용을 만들 때 써요.
    private static final JsonMapper JSON = JsonMapper.builder().build();

    // 이 테스트에서만 쓰는 설정이에요. 시계를 고정해서, "알림 시각이 이미 지났다"는 검사가
    // 언제 돌려도 같은 결과가 나오게 해요.
    // @TestConfiguration: 테스트할 때만 얹는 설정이라는 이름표예요.
    // @Bean: 이 메서드가 돌려주는 객체를 스프링이 만들어 보관해 달라는 이름표예요.
    // @Primary: 같은 종류가 여럿이면 이것을 먼저 쓰라는 이름표예요. 진짜 시계 대신 이 시계가 쓰여요.
    // 고정한 시각은 2026-12-09 15:00(UTC)이고, 한국 시간으로는 12월 10일 0시예요.
    @TestConfiguration(proxyBeanMethods = false)
    static class FixedStart {
        @Bean @Primary Clock rangeClock() {
            return Clock.fixed(Instant.parse("2026-12-09T15:00:00Z"), ZoneId.of("Asia/Seoul"));
        }
    }

    // 아래 네 줄은 스프링이 테스트를 켤 때 알아서 넣어 주는 도구예요.
    // @Autowired: "이 칸에 필요한 객체를 스프링이 넣어 달라"는 이름표예요.
    // - mvc: 가짜 요청을 보내는 도구
    // - schedules: 일정 표(DB)에서 줄을 읽는 창고 담당. 요청 뒤에 DB 가 실제로 바뀌었는지 볼 때 써요
    // - reminders: 알림을 만드는 서버 코드
    // - notifications: 알림 표(DB)에서 줄을 읽는 창고 담당
    @Autowired MockMvc mvc;
    @Autowired ScheduleRepository schedules;
    @Autowired ReminderService reminders;
    @Autowired NotificationRepository notifications;

    // 가입하고, 로그인하고, 설문까지 마친 가짜 손님을 만들어요. key 가 다르면 다른 손님이에요.
    // 테스트마다 이메일이 겹치지 않게 key 를 이메일에 넣어요.
    private MockHttpSession account(String key) throws Exception {
        return TestAccounts.surveyed(mvc, "range-write-" + key + "@example.com", "여행", "STUDENT", "SOLO");
    }

    // 로그인한 세션(번호표 보관함)에서 회원 번호를 꺼내요. DB 에서 이 사람의 일정을 셀 때 써요.
    private long owner(MockHttpSession session) {
        return (Long) session.getAttribute(LoginSession.USER_ID);
    }

    // 일정 저장 요청에 실을 내용을 Map(이름표와 값을 짝지은 상자)으로 만들어요.
    // 이름표는 화면이 서버에 보내는 JSON 의 이름과 같아요. 제목은 "여행", 나만 보기는 꺼 둬요.
    // LinkedHashMap 은 넣은 순서를 지키는 Map 이에요.
    private static Map<String, Object> range(String day, String last, String start, String end) {
        Map<String, Object> body = new LinkedHashMap<>();
        // 시작 날짜(date)와 종료 날짜(endDate)
        body.put("date", day);
        body.put("endDate", last);
        // 시작 시각과 끝나는 시각
        body.put("startTime", start);
        body.put("endTime", end);
        // 제목과 "나만 보기" 여부
        body.put("title", "여행");
        body.put("privateToMe", false);
        return body;
    }

    // 기본 기간 일정이에요. 12월 11일부터 13일까지 하루 종일(00:00 ~ 23:59)이에요.
    private static Map<String, Object> trip() {
        return range(FIRST, LAST, "00:00", "23:59");
    }

    // 일정 저장 요청 하나를 보내요. method 로 POST(새로 만들기)나 PUT(고치기)을 정해요.
    // 1단계. 가짜 손님의 세션을 붙여요. 이것이 없으면 서버는 로그인하지 않은 사람으로 봐요.
    // 2단계. 확인 표시(HEADER)를 붙여요. 이것이 없으면 문지기가 403 으로 막아요.
    // 3단계. 내용이 JSON 이라고 알리고, Map 을 JSON 글자로 바꿔서 실어요.
    // 응답은 돌려주기만 해요. 확인(andExpect)은 부르는 쪽 테스트가 이어서 붙여요.
    private ResultActions save(MockHttpServletRequestBuilder method, MockHttpSession session, Map<String, Object> body)
            throws Exception {
        return mvc.perform(method.session(session).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body)));
    }

    // 기간 일정을 새로 만들고, 만들어진 일정의 번호(id)를 돌려줘요.
    // 약속 두 가지도 여기서 같이 확인해요. 응답이 201(새로 만들었어요)이고, 판 번호가 0이어야 해요.
    // 응답 JSON 글자에서 "$.id" 자리의 값을 JsonPath 로 꺼내요. ($ 는 JSON 맨 위를 가리켜요)
    private long create(MockHttpSession session, Map<String, Object> body) throws Exception {
        String result = save(post(RANGE), session, body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.revision").value(0)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(result, "$.id")).longValue();
    }

    // 일정 지우기 요청을 보내요. 서버는 지울 일정의 판 번호(revision)를 함께 받아요.
    // 지금 서버에서 지우기는 영구 삭제가 아니라 휴지통으로 옮기는 일이에요(CalendarService 의 deleteSchedule).
    private ResultActions remove(MockHttpSession session, long id, int revision) throws Exception {
        return mvc.perform(delete(OLD + "/" + id).session(session).header(HEADER, "fetch")
                .param("revision", String.valueOf(revision)));
    }

    // 요청이 끝난 뒤 DB 에 실제로 어떻게 저장돼 있는지, 일정 한 줄을 번호로 직접 읽어 와요.
    // (응답 글자만 믿지 않고 장부를 직접 확인하려는 거예요.) 없으면 예외가 나서 테스트가 실패해요.
    private Schedule row(long id) {
        return schedules.findById(id).orElseThrow();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 사흘짜리 종일 일정은 한 건이고, 늘리고 줄이고 지울 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 사흘에 걸친 일정은 하루마다 한 건씩이 아니라 한 건으로 저장돼요.
    //   같은 일정의 종료일을 늘리거나 줄여도 번호는 그대로이고, 판 번호만 1씩 올라가요.
    // [왜 이 테스트가 있나요] 기간을 날마다 따로 저장하는 식으로 바뀌면, 고칠 때 일정이 여러 건으로
    //   늘어나거나 일부만 남는 실수를 이 테스트가 잡아 줘요.
    // [따라가 보기]
    //   1) 12/11 ~ 12/13 일정을 만들고, DB 에 시작일 12/11, 종료일 12/13, 일정 한 건인지 봐요.
    //   2) 종료일을 12/15 로 고치면 같은 번호, 판 번호 1, 시각은 그대로(00:00, 23:59)예요.
    //   3) 종료일을 12/11 로 줄이면 판 번호 2가 되고, 마지막에 지우면 204 이고 일정은 0건이에요.
    @Test
    void threeAllDayDatesAreOneRecordThatCanBeExtendedShortenedAndDeleted() throws Exception {
        // 준비. 가짜 손님을 만들고, 기본 기간 일정을 만들어요.
        MockHttpSession session = account("trip");
        var body = trip();
        long id = create(session, body);
        // 확인. DB 에 시작일, 종료일이 그대로 저장됐고 이 손님의 일정이 딱 한 건(isOne)이에요.
        assertThat(row(id).getScheduleDate()).isEqualTo(LocalDate.parse(FIRST));
        assertThat(row(id).getEndDate()).isEqualTo(LocalDate.parse(LAST));
        assertThat(schedules.countByUserId(owner(session))).isOne();

        // 실행. 고칠 때는 "지금 내가 본 판 번호가 0"이라고 알려요. 종료일을 12/15 로 늘려요.
        body.put("revision", 0);
        body.put("endDate", "2026-12-15");
        // 확인. put(...) 은 "고쳐 주세요" 요청이에요. 200, 같은 번호, 새 종료일, 판 번호 1, 시각 그대로예요.
        // jsonPath("$.id") 는 응답 JSON 에서 id 칸의 값을 보겠다는 뜻이에요.
        save(put(RANGE + "/" + id), session, body).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.date").value(FIRST))
                .andExpect(jsonPath("$.endDate").value("2026-12-15")).andExpect(jsonPath("$.revision").value(1))
                .andExpect(jsonPath("$.startTime").value("00:00")).andExpect(jsonPath("$.endTime").value("23:59"));
        // 실행. 이번에는 판 번호 1을 들고, 종료일을 시작일과 같은 날로 줄여요.
        body.put("revision", 1);
        body.put("endDate", FIRST);
        // 확인. 위와 같은 방식이에요. 같은 번호, 종료일 12/11, 판 번호 2예요.
        save(put(RANGE + "/" + id), session, body).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.endDate").value(FIRST))
                .andExpect(jsonPath("$.revision").value(2));
        // 확인. DB 에도 줄어든 종료일이 저장됐고, 일정은 여전히 한 건이에요.
        assertThat(row(id).getEndDate()).isEqualTo(LocalDate.parse(FIRST));
        assertThat(schedules.countByUserId(owner(session))).isOne();
        // 마지막으로 판 번호 2를 들고 지워요. 204(잘 됐고 돌려줄 내용은 없어요)가 오고, 일정 수가 0이 돼요.
        // 지워진 일정은 휴지통으로 가기 때문에, 센 결과(countByUserId)에서 빠진다는 점도 함께 확인해요.
        remove(session, id, 2).andExpect(status().isNoContent());
        assertThat(schedules.countByUserId(owner(session))).isZero();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 요청 번호로 다시 보내면 현재 일정을 돌려주고, 되돌리거나 두 개로 만들지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 요청 번호(requestId)가 같은 저장 요청이 다시 오면, 새로 만들지 않고 지금
    //   저장된 일정을 200 으로 돌려줘요. 그 사이에 고친 내용이 옛 내용으로 되돌아가지도 않아요.
    //   다른 사람이 같은 요청 번호를 쓰면 서로 다른 일정이에요.
    // [왜 이 테스트가 있나요] 네트워크가 느려서 화면이 같은 저장을 두 번 보내는 일이 있어요.
    //   이때 일정이 두 건이 되거나 방금 고친 제목이 옛 제목으로 돌아가면 안 돼요.
    // [따라가 보기]
    //   1) 요청 번호 "trip-101" 로 일정을 만들어요.
    //   2) 같은 일정을 제목 "변경", 종료일 12/14 로 고쳐요.
    //   3) 처음의 만들기 요청(옛 내용)을 한 번 더 보내도 "변경" 으로 바뀐 일정이 돌아와요.
    @Test
    void requestIdAcrossPathsReplaysCurrentRecordWithoutRevertingOrDuplicating() throws Exception {
        // 준비. 22:00 에 시작해 사흘 뒤 07:00 에 끝나는 일정을 요청 번호와 함께 만들어요.
        MockHttpSession session = account("replay");
        var original = range(FIRST, LAST, "22:00", "07:00");
        original.put("requestId", "trip-101");
        long id = create(session, original);
        // 고칠 내용은 original 을 복사해서 만들어요. 복사한 것에 판 번호와 새 제목, 종료일, 끝나는 시각을 넣어요.
        var changed = new LinkedHashMap<>(original);
        changed.put("revision", 0);
        changed.put("title", "변경");
        changed.put("endDate", "2026-12-14");
        // 다른 날짜라면 시작과 끝나는 시각이 같아도 괜찮아요. 아래 22:00 이 그 경우예요.
        changed.put("endTime", "22:00");
        // 실행. 일정을 고쳐요. (이번에는 기간 일정 전용 주소가 아니라 기본 주소 OLD 로 보내요.)
        save(put(OLD + "/" + id), session, changed).andExpect(status().isOk());
        // 실행. 처음 만들기 요청(옛 내용, 같은 요청 번호)을 다시 보내요. 이번에는 201 이 아니라 200 이고,
        // 같은 번호의 일정이 돌아와요. 제목, 종료일, 끝나는 시각, 판 번호가 모두 "고친 뒤" 그대로예요.
        save(post(OLD), session, original).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.title").value("변경"))
                .andExpect(jsonPath("$.endDate").value("2026-12-14")).andExpect(jsonPath("$.endTime").value("22:00"))
                .andExpect(jsonPath("$.revision").value(1));
        // 확인. 일정은 여전히 한 건이에요. 서버는 요청 번호를 회원별로 따로 기억해서, 다른 손님이
        // 같은 요청 번호를 보내면 새 일정이 만들어져요. 그래서 번호(id)가 달라야 해요.
        assertThat(schedules.countByUserId(owner(session))).isOne();
        assertThat(create(account("replay-other"), original)).isNotEqualTo(id);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 366일 한도는 양쪽 날짜를 다 세고, 잘못된 요청은 아무것도 바꾸지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 기간은 시작일과 종료일을 모두 세어 최대 366일이에요. 한도를 넘거나, 날짜가
    //   뒤바뀌거나, 없는 날짜이거나, 끝나는 시각이 어긋나면 400(보낸 내용이 잘못됐어요)이에요.
    //   그리고 막힌 요청은 이미 있는 일정을 조금도 바꾸지 않아요.
    // [왜 이 테스트가 있나요] 한도를 하루 틀리게 세거나, 막아야 할 날짜가 통과되거나, 막고 나서
    //   일정이 반쯤 바뀌어 남는 실수를 놓치지 않으려는 거예요.
    // [따라가 보기]
    //   1) 2028년 1월 1일 ~ 12월 31일(윤년이라 딱 366일) 일정은 만들어져요.
    //   2) 여덟 가지 잘못된 요청을 새로 만들기(POST)와 고치기(PUT)로 각각 보내요. 모두 400 이에요.
    //   3) 기존 일정의 판 번호, 시작일, 종료일이 그대로이고 일정도 한 건이에요.
    @Test
    void bothDatesCountTowards366DayLimitAndInvalidWritesAreAtomic() throws Exception {
        // 준비. 2028년은 윤년이라 1월 1일부터 12월 31일까지가 시작일과 종료일을 포함해 딱 366일이에요.
        // 한도에 걸리지 않는 가장 긴 기간이라 정상으로 만들어져야 해요.
        MockHttpSession session = account("limit");
        var leapYear = range("2028-01-01", "2028-12-31", "22:00", "00:00");
        long id = create(session, leapYear);
        // (문법) for (var invalid : 목록) { ... } 은 목록의 요소를 하나씩 invalid 에 꺼내서 안을 되풀이해요.
        // java.util.List.of(...) 는 요소 여러 개를 담은 목록을 만들어요. 아래 여덟 개는 모두 안 되는 요청이에요.
        for (var invalid : java.util.List.of(
                // 시작일과 종료일을 포함해 367일이라 한도(366일)를 하루 넘어요.
                range("2028-01-01", "2029-01-01", "22:00", "00:00"),
                // 종료일(12/10)이 시작일(12/11)보다 빨라요.
                range(FIRST, "2026-12-10", "09:00", "10:00"),
                // 2027년에는 2월 29일이 없어요.
                range(FIRST, "2027-02-29", "09:00", "10:00"),
                // 이 앱이 받는 해(1900년 ~ 2999년)의 바깥이에요. 1899년과 3000년이에요.
                range("1899-12-31", "1900-01-01", "09:00", "10:00"),
                range("2999-12-31", "3000-01-01", "09:00", "10:00"),
                // 같은 날인데 끝나는 시각이 시작보다 빠르거나(밤을 넘기는 모양), 시작과 같아요.
                range(FIRST, FIRST, "22:00", "07:00"), range(FIRST, FIRST, "09:00", "09:00"),
                // 여러 날 일정인데 끝나는 시각이 비어 있어요(null).
                range(FIRST, LAST, "09:00", null))) {
            // 새로 만들기로 보내면 400 이에요.
            save(post(RANGE), session, invalid).andExpect(status().isBadRequest());
            // 같은 내용으로 이미 있는 일정을 고치려 해도 400 이에요. 고치기는 판 번호(0)를 꼭 붙여야 해서
            // 판 번호를 넣었어요. 판 번호가 맞는데도 내용이 틀려서 막히는 것을 보려는 거예요.
            invalid.put("revision", 0);
            save(put(RANGE + "/" + id), session, invalid).andExpect(status().isBadRequest());
        }
        // 확인. 막힌 요청들이 지나간 뒤에도 기존 일정은 판 번호 0, 시작일 1/1, 종료일 12/31 그대로예요.
        // isZero() 는 값이 0이라는 확인이에요. 일정은 새로 늘지도 않았어요.
        Schedule kept = row(id);
        assertThat(kept.getRevision()).isZero();
        assertThat(kept.getScheduleDate()).isEqualTo(LocalDate.of(2028, 1, 1));
        assertThat(kept.getEndDate()).isEqualTo(LocalDate.of(2028, 12, 31));
        assertThat(schedules.countByUserId(owner(session))).isOne();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 옛 화면의 요청은 낮 일정과 밤샘 일정 모두 종료 날짜를 비워 둔다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 종료 날짜 칸이 없던 옛 화면이 보내는 요청으로 저장한 일정은 종료 날짜가 비어
    //   있는 채(null)로 남아요. 끝나는 시각이 없는 일정도, 밤을 넘기는 일정(22:00 ~ 07:00)도 같아요.
    //   그 일정을 같은 방식으로 고쳐도 종료 날짜는 계속 비어 있어요.
    // [왜 이 테스트가 있나요] 기간 일정이 생긴 뒤에도 아직 새로 고침하지 않은 옛 화면이 쓰는 방식이
    //   망가지지 않았는지 확인하려는 거예요. 종료 날짜가 엉뚱하게 채워지면 일정이 달라 보여요.
    // [따라가 보기]
    //   1) 끝나는 시각이 없는 경우와 07:00 인 경우, 두 번을 돌면서 종료 날짜 칸 없이 일정을 만들어요.
    //   2) 응답에서 종료 날짜는 비어 있고 끝나는 시각은 보낸 값 그대로예요.
    //   3) 제목만 바꿔서 고쳐도 종료 날짜는 계속 비어 있고, 끝나는 시각도 그대로예요.
    @Test
    void oldPayloadKeepsNullForDaytimeAndOvernight() throws Exception {
        MockHttpSession session = account("legacy");
        // (문법) new String[]{null, "07:00"} 는 글자 두 개의 목록이에요. 첫째는 비어 있음(null), 둘째는 "07:00" 이에요.
        for (String end : new String[]{null, "07:00"}) {
            // 옛 화면의 요청은 종료 날짜 이름표(endDate)가 아예 없어요. 만든 뒤 remove 로 그 칸을 빼요.
            var old = range(FIRST, null, "22:00", end);
            old.remove("endDate");
            // 옛 화면은 기본 주소(OLD)로 새로 만들어요. 201 이 와요.
            String result = save(post(OLD), session, old).andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            // 응답 JSON 전체를 Map 으로 읽어요. "endDate" 는 비어 있고(null), "endTime" 은 보낸 값 그대로여야 해요.
            Map<String, Object> values = JsonPath.read(result, "$");
            assertThat(values).containsEntry("endDate", null).containsEntry("endTime", end);
            long id = ((Number) values.get("id")).longValue();
            // 같은 요청에 판 번호와 새 제목을 넣어서 고쳐요. 여전히 종료 날짜 칸은 없어요.
            old.put("revision", 0);
            old.put("title", "구형 화면 수정");
            save(put(OLD + "/" + id), session, old).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
            // 확인. DB 에도 종료 날짜는 비어 있고, 끝나는 시각은 "07:00" 모양의 글자로 바꿔 보면 보낸 값과 같아요.
            // (DateTexts.formatTime 은 시각을 글자로 바꾸고, 비어 있으면 비어 있는 채로 돌려줘요.)
            assertThat(row(id).getEndDate()).isNull();
            assertThat(DateTexts.formatTime(row(id).getEndTime())).isEqualTo(end);
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 옛 방식의 고치기는 종료 날짜가 없거나 null 이어도 일정의 길이를 지킨다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 기간 일정을 옛 화면이 종료 날짜 없이 고치면, 서버는 원래 일정의 길이(며칠에
    //   걸쳤는지)를 그대로 두고 종료 날짜를 시작일에 맞춰 옮겨요. 옮기다가 쓸 수 없는 날짜가 되면
    //   400 이고, 아무것도 바뀌지 않아요.
    // [왜 이 테스트가 있나요] 옛 화면이 시작일만 바꿨는데 종료 날짜가 그대로 남거나 사라지면 일정의
    //   길이가 틀어져요. 기간이 1900년 ~ 2999년을 넘어가는 경우도 막아야 해요.
    // [따라가 보기]
    //   1) 12/11 ~ 12/13(이틀 간격)을 만들어요.
    //   2) 종료 날짜 이름표 없이 제목만 바꾸면 종료일은 12/13 그대로예요.
    //   3) 종료 날짜를 null 로 두고 시작일을 12/12 로 옮기면 종료일이 12/14 로 따라와요.
    //   4) 시작일을 2999-12-31 로 옮기면 종료일이 3001년이 되어 400 이고, 일정은 그대로예요.
    @Test
    void oldPutPreservesDurationWhenEndDateIsMissingOrNull() throws Exception {
        // 준비. 기본 기간 일정(12/11 ~ 12/13)을 만들어요.
        MockHttpSession session = account("move");
        var old = trip();
        long id = create(session, old);
        // 실행. 종료 날짜 이름표를 빼고 제목만 바꿔요. 판 번호는 0이에요.
        old.remove("endDate");
        old.put("title", "제목 변경");
        old.put("revision", 0);
        // 확인. 종료일은 그대로 12/13 이에요. LAST 가 "2026-12-13" 이에요.
        save(put(OLD + "/" + id), session, old).andExpect(status().isOk()).andExpect(jsonPath("$.endDate").value(LAST));
        // 실행. 종료 날짜 이름표는 있는데 값이 비어 있어요(null). 시작일은 하루 뒤인 12/12 로 옮겨요.
        old.put("endDate", null);
        old.put("date", "2026-12-12");
        old.put("revision", 1);
        // 확인. 길이(이틀)가 지켜져서 종료일은 12/14 가 돼요.
        save(put(OLD + "/" + id), session, old).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.endDate").value("2026-12-14"));
        // 실행. 시작일을 2999-12-31 로 옮겨요. 길이를 지키면 종료일이 3001년이 되는데, 이 앱은 2999년까지만 써요.
        old.put("date", "2999-12-31");
        old.put("revision", 2);
        // 확인. 400 이에요. 그리고 DB 의 종료일은 12/14, 판 번호는 2 그대로예요.
        save(put(OLD + "/" + id), session, old).andExpect(status().isBadRequest());
        assertThat(row(id).getEndDate()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(row(id).getRevision()).isEqualTo(2);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 두 주소 모두 로그인과 확인 표시가 있어야 하고, 현재 주인만 쓸 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 기간 일정을 만드는 주소와 고치는 주소는 로그인하지 않으면 401, 확인 표시(HEADER)가
    //   없으면 403 이에요. 다른 사람의 일정을 고치거나 지우려 하면 404 이고, 낡은 판 번호를 들고 오면
    //   409 와 "SCHEDULE_CHANGED" 라는 코드로 막혀요. 막힌 요청은 일정을 바꾸지 않아요.
    // [왜 이 테스트가 있나요] 남의 일정이 바뀌거나, 낡은 화면이 최근 수정을 덮어쓰는 사고를 막는
    //   장치가 두 주소(OLD, RANGE) 모두에서 빠짐없이 걸려 있는지 확인해요.
    // [따라가 보기]
    //   1) 주인(session)이 일정을 만들고, 로그인하지 않은 가짜 손님이 같은 주소로 보내면 401 이에요.
    //   2) 로그인은 했지만 확인 표시를 빼고 보내면 403 이에요.
    //   3) 다른 회원(outsider)이 고치거나 지우면 404 이고, 주인의 일정은 그대로예요.
    //   4) 주인이 판 번호 0 으로 고치면 성공(판 번호 1)이고, 같은 판 번호 0 으로 또 고치거나 지우면 409 예요.
    @Test
    void bothRangeAliasesRequireSessionAndCsrfAndOnlyCurrentOwnerCanWrite() throws Exception {
        // 준비. 주인(session)과 다른 회원(outsider)을 만들어요. 주인이 기본 기간 일정을 만들어요.
        MockHttpSession session = account("guards");
        MockHttpSession outsider = account("outsider");
        var body = trip();
        long id = create(session, body);
        // 이어서 쓸 요청 내용이에요. 종료일을 12/14 로, 판 번호를 0 으로 해 둬요.
        body.put("endDate", "2026-12-14");
        body.put("revision", 0);
        // 1단계. 로그인하지 않고 보내요. 세션(.session)을 붙이지 않았고 확인 표시는 붙였어요.
        // 만들기(RANGE)와 고치기(RANGE/번호) 두 주소 모두 401(로그인이 필요해요)이어야 해요.
        for (var route : java.util.List.of(post(RANGE), put(RANGE + "/" + id))) {
            String json = JSON.writeValueAsString(body);
            mvc.perform(route.contentType(MediaType.APPLICATION_JSON).content(json).header(HEADER, "fetch"))
                    .andExpect(status().isUnauthorized());
        }
        // 2단계. 로그인은 했는데 확인 표시를 붙이지 않고 보내요. 두 주소 모두 403(허용되지 않는 요청이에요)이에요.
        // 다른 사이트가 몰래 끼워 넣은 요청을 막는 문지기가 하는 일이에요.
        for (var route : java.util.List.of(post(RANGE), put(RANGE + "/" + id))) {
            mvc.perform(route.session(session).contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(body)))
                    .andExpect(status().isForbidden());
        }
        // 3단계. 다른 회원이 이 일정을 고치거나 지우려 하면 404(그런 것이 없어요)예요.
        // 서버가 "내 일정" 중에서만 찾기 때문에 남의 일정은 없는 것처럼 보여요. 일정은 그대로예요.
        save(put(RANGE + "/" + id), outsider, body).andExpect(status().isNotFound());
        remove(outsider, id, 0).andExpect(status().isNotFound());
        assertThat(row(id).getEndDate()).isEqualTo(LocalDate.parse(LAST));
        assertThat(schedules.countByUserId(owner(session))).isOne();
        // 4단계. 주인이 판 번호 0 으로 고치면 성공해요. 판 번호는 1이 돼요.
        save(put(RANGE + "/" + id), session, body).andExpect(status().isOk());
        // 낡은 화면을 흉내 내요. 아직 판 번호 0 을 들고 있는데 서버는 이미 1이에요.
        // 고치려 해도, 지우려 해도 409(이미 있는 것과 부딪혀요)와 코드 "SCHEDULE_CHANGED" 가 돌아와요.
        body.put("endDate", FIRST);
        save(put(RANGE + "/" + id), session, body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCHEDULE_CHANGED"));
        remove(session, id, 0).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SCHEDULE_CHANGED"));
        // 확인. 막힌 두 요청은 아무것도 바꾸지 않았어요. 판 번호 1, 종료일은 4단계에서 고친 12/14 예요.
        assertThat(row(id).getRevision()).isOne();
        assertThat(row(id).getEndDate()).isEqualTo(LocalDate.of(2026, 12, 14));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 알림은 첫날 시작 시각에만 울리고, 시작을 옮길 때만 다시 걸린다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 기간 일정의 알림은 "첫날 시작 시각의 N분 전" 하나뿐이에요. 종료일만 늘려서는
    //   알림이 다시 걸리지 않고, 같은 알림이 두 번 울리지도 않아요. 시작일을 옮기면 새 시각에
    //   한 번 더 울려요.
    // [왜 이 테스트가 있나요] 여러 날 일정이 날마다 알림을 울리거나, 종료일만 바꿨는데 알림이 또
    //   울리는 실수를 막으려는 거예요.
    // [따라가 보기]
    //   1) 12/11 00:05 에 시작하는 일정에 "10분 전" 알림을 걸면 알릴 시각은 12/10 23:55 예요.
    //   2) 23:54 에는 알림이 없고, 23:55 에는 생겨요. (알리고 나면 "알렸다"는 표시가 남아요.)
    //   3) 종료일을 늘려도 표시가 남아 있고, 이후 시각에 다시 불러도 알림은 한 건뿐이에요.
    //   4) 시작일을 12/13 로 옮기면 표시가 지워지고 알릴 시각이 12/12 23:55 로 바뀌어요.
    //   5) 그 시각에 다시 불러 보면 알림이 모두 두 건이 돼요.
    @Test
    void reminderFiresOnlyAtFirstStartAndIsRearmedOnlyByMovingStart() throws Exception {
        // 준비. 12/11 00:05 ~ 10:00 일정에 10분 전 알림(remindMinutes)을 걸어 만들어요.
        MockHttpSession session = account("remind");
        var body = range(FIRST, LAST, "00:05", "10:00");
        body.put("remindMinutes", 10);
        long id = create(session, body);
        // 알릴 시각은 시작 시각의 10분 전인 12/10 23:55 예요. DB 에 그렇게 저장됐는지 봐요.
        LocalDateTime due = LocalDateTime.parse("2026-12-10T23:55");
        assertThat(row(id).getRemindAt()).isEqualTo(due);
        // 실행. 알릴 시각 1분 전에 알림 작업을 돌려요. 이때는 알림이 없어야 해요(isEmpty).
        // notifications 의 findTop30... 는 이 회원의 최근 알림 30개를 새것부터 읽어요.
        reminders.sendDueReminders(due.minusMinutes(1));
        assertThat(notifications.findTop30ByUserIdOrderByIdDesc(owner(session))).isEmpty();
        // 실행. 알릴 시각에 돌리면 알림이 생기고, 일정에 "이 시각에 알렸다"는 표시(remindedAt)가 남아요.
        reminders.sendDueReminders(due);
        assertThat(row(id).getRemindedAt()).isEqualTo(due);
        // 실행. 종료일만 12/14 로 늘려요. 시작과 알림 설정은 그대로예요.
        body.put("endDate", "2026-12-14");
        body.put("revision", 0);
        save(put(RANGE + "/" + id), session, body).andExpect(status().isOk());
        // 확인. 알렸다는 표시가 지워지지 않았어요. 그래서 알림 작업을 다시 돌려도(같은 시각, 하루 뒤)
        // 같은 알림이 또 생기지 않아요. 알림은 한 건(일정 번호, 만든 시각)뿐이에요.
        // extracting(...).containsExactly(...) 는 알림들에서 두 값을 뽑아 정확히 이 목록과 같은지 봐요.
        assertThat(row(id).getRemindedAt()).isEqualTo(due);
        reminders.sendDueReminders(due);
        reminders.sendDueReminders(due.plusDays(1));
        assertThat(notifications.findTop30ByUserIdOrderByIdDesc(owner(session)))
                .extracting(Notification::getScheduleId, Notification::getCreatedAt).containsExactly(tuple(id, due));
        // 실행. 시작일을 12/13 로 옮겨요. (판 번호는 종료일을 고친 뒤라 1이에요.)
        body.put("date", LAST);
        body.put("revision", 1);
        save(put(RANGE + "/" + id), session, body).andExpect(status().isOk());
        // 확인. 시작이 바뀌어서 "알렸다" 표시가 지워졌고, 알릴 시각이 이틀 뒤 12/12 23:55 로 옮겨졌어요.
        assertThat(row(id).getRemindedAt()).isNull();
        assertThat(row(id).getRemindAt()).isEqualTo(due.plusDays(2));
        // 실행. 새 알릴 시각에 돌리면 두 번째 알림이 생겨요. 새것부터 나오니 두 번째가 맨 앞이에요.
        reminders.sendDueReminders(due.plusDays(2));
        assertThat(notifications.findTop30ByUserIdOrderByIdDesc(owner(session)))
                .extracting(Notification::getScheduleId, Notification::getCreatedAt)
                .containsExactly(tuple(id, due.plusDays(2)), tuple(id, due));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 이미 진행 중인 기간 일정의 늦은 알림은 보내지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 서버가 알림 시각을 놓쳐서 일정이 이미 시작된 뒤에 알림 작업이 돌면, 알림은
    //   만들지 않고 "처리했다"는 표시만 남겨요. 기간 일정이 며칠째 이어지는 중간이어도 같아요.
    // [왜 이 테스트가 있나요] 여행이 이미 시작된 날에 "30분 뒤 시작해요" 같은 알림이 뒤늦게 울리면
    //   틀린 알림이에요. 시작일이 지난 기간 일정을 "아직 안 시작했다"고 잘못 보는 실수를 막아 줘요.
    // [따라가 보기]
    //   1) 12/11 09:00 시작, 30분 전 알림이에요. 알릴 시각은 12/11 08:30 이에요.
    //   2) 그런데 알림 작업이 12/12 08:30(여행 둘째 날 아침)에야 돌아요.
    //   3) 알림은 생기지 않고, 일정에는 그 시각의 "처리했다" 표시만 남아요.
    @Test
    void overdueStartIsNotDeliveredInTheMiddleOfAnOngoingRange() throws Exception {
        // 준비. 12/11 09:00 ~ 12/13 17:00 일정에 30분 전 알림을 걸어요.
        MockHttpSession session = account("late");
        var body = range(FIRST, LAST, "09:00", "17:00");
        body.put("remindMinutes", 30);
        long id = create(session, body);
        // 실행. 알릴 시각보다 하루 넘게 지난 12/12 08:30 에 알림 작업을 돌려요. 일정은 이미 시작됐어요.
        LocalDateTime midRange = LocalDateTime.parse("2026-12-12T08:30");
        reminders.sendDueReminders(midRange);
        // 확인. "처리했다" 표시는 남지만, 만들어진 알림은 하나도 없어요.
        assertThat(row(id).getRemindedAt()).isEqualTo(midRange);
        assertThat(notifications.findTop30ByUserIdOrderByIdDesc(owner(session))).isEmpty();
    }

    @Test
    void guardedCreatePreservesFirstColorAndAllowsRetryCopyAndRecreation() throws Exception {
        var user = account("duplicate");
        var body = range(FIRST, FIRST, "10:00", "11:00");
        body.put("preventDuplicate", true);
        body.put("eventColor", "yellow");
        body.put("requestId", "first");
        long id = create(user, body);
        save(post(RANGE), user, body).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        body.put("requestId", "reopened");
        body.put("eventColor", "gray");
        body.put("title", "  여행  ");
        save(post(RANGE), user, body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_SCHEDULE"));
        assertThat(schedules.countByUserId(owner(user))).isOne();
        assertThat(row(id).getEventColor()).isEqualTo("yellow");
        assertThat(create(account("different-owner"), body)).isNotEqualTo(id);
        remove(user, id, 0).andExpect(status().is2xxSuccessful());
        assertThat(create(user, body)).isNotEqualTo(id);
        body.put("requestId", "copy");
        body.put("preventDuplicate", false);
        create(user, body);
        assertThat(schedules.countByUserId(owner(user))).isEqualTo(2);
    }

    @Test
    void guardDistinguishesPeriodsAndKeepsValidOverlaps() throws Exception {
        var user = account("guard-range");
        var body = trip();
        body.put("preventDuplicate", true);
        create(user, body);
        save(post(RANGE), user, body).andExpect(status().isConflict());
        body.put("title", "두 번째 일정");
        create(user, body);
        body.put("endDate", FIRST);
        create(user, body);
        body.put("startTime", "01:00");
        create(user, body);
        body.put("endTime", null);
        create(user, body);
        save(post(RANGE), user, body).andExpect(status().isConflict());
        assertThat(schedules.countByUserId(owner(user))).isEqualTo(5);
    }

    @Test
    void guardMatchesLegacyOvernightWithExplicitEndDate() throws Exception {
        var user = account("guard-night");
        var body = range(FIRST, null, "22:00", "07:00");
        create(user, body);
        body.put("preventDuplicate", true);
        body.put("endDate", "2026-12-12");
        save(post(RANGE), user, body).andExpect(status().isConflict());
        body.put("endDate", LAST);
        create(user, body);
    }
}

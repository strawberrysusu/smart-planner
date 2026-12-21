// ====================================================================================
// 이 파일 한눈에 보기: ReviewCrossFeatureTests.java
// ====================================================================================
// [한마디로]
// 반복 일정, 검색, 휴지통, 팀 초대, 추가 알림처럼 따로 만들어진 기능들이 서로 엇갈리지 않고
// 함께 움직이는지 확인하는 테스트예요. 식당으로 치면 주문, 계산, 배달이 따로 잘 되는 것을 넘어,
// 주문을 취소했다가 되살렸을 때 계산서와 배달 예약까지 함께 돌아오는지 보는 점검이에요.
//
// [왜 필요한가요]
// 기능을 하나씩만 점검하면 "지운 일정이 검색에는 계속 나온다", "나만 보기로 바꿨는데 다른
// 화면에서 메모가 새어 나간다" 같은 엇갈림을 놓쳐요. 이 파일이 그런 틈을 막아 줘요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 반복 일정의 한 회차를 지우면(휴지통으로 가요) 그 회차의 검색 결과, 추가 알림, 팀원에게
//   보낸 초대가 함께 사라지고, 휴지통에서 되살리면 함께 돌아와요.
// - "나만 보기"로 바꾼 일정은 팀 달력, 팀 검색, 반복 화면 어디에서도 팀원에게 메모, 주소,
//   회의 주소, 색이 보이지 않아요.
//
// [사이트에서 언제 실행되나요]
// 사이트에서는 실행되지 않아요. 테스트(src/test 폴더)에서만 돌아요. 가짜 요청이 부르는 주소는
// 화면의 반복 일정 패널(RepeatPanel), 일정 휴지통(TrashPanel), 알림 패널(RemindersPanel),
// 검색 창(SearchModal)이 서버에 보내는 요청과 같은 것이에요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → 서버의 CalendarController(일정), RepeatController(반복), CalendarSearchController
// (검색), TrashController(휴지통), CollabController(초대), ExtraReminderController(추가 알림),
// TeamController(팀 달력), ReminderService(알림 만들기). 가입과 로그인은 TestAccounts 가 해 줘요.
//
// [이 파일에 나오는 낯선 말]
// - 휴지통: 지운 일정을 30일 동안 보관하는 곳이에요. 그동안은 되살릴 수 있어요.
// - 추가 알림: 기본 알림 말고 더 받도록 정해 두는 알림이에요. (예: 시작 30분 전)
// - 판 번호(revision): 일정이 고쳐질 때마다 올라가는 번호예요. 다른 화면에서 바뀐 일정을
//   모르고 덮어쓰지 않도록 지우기, 고치기, 되살리기 요청에 같이 보내요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - JsonPath: JSON 안에서 "$.items[0].id" 처럼 길을 적어 원하는 값을 꺼내는 도구예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.calendar 폴더(패키지)에 있어요. 일정과 달력에 관한 코드를 모아 둔 곳이에요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요. (static 은 이름만으로 바로 쓰게 해 줘요)
// - HEADER: 문지기를 통과하려고 요청에 붙이는 표시의 이름 (TestAccounts 에 있어요)
// - assertThat: "이 값이 이래야 한다"고 확인하는 도구 (AssertJ)
// - MockMvcRequestBuilders.*: get, post, put, delete 처럼 가짜 요청을 만드는 도구들
// - status: 응답의 상태 코드를 확인하는 도구
// - MockHttpSession: 테스트용 가짜 세션(입장 번호표 보관함)
// - JsonPath, DocumentContext: JSON 에서 값을 꺼내는 도구와, 읽어 둔 JSON 한 덩어리
// - ReminderService: 알릴 때가 된 일정을 찾아 알림을 만드는 서버 쪽 코드
// - JsonMapper: 자바 값을 JSON 글자로 바꿔 주는 도구
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.planner.notification.ReminderService;
import com.planner.support.TestAccounts;
import tools.jackson.databind.json.JsonMapper;

// 이 테스트만 따로 임시 DB(H2)를 써요. 아래 테스트가 진짜 알림 확인기(ReminderService)를
// 지정한 시각으로 돌리는데, 같은 DB 를 쓰는 다른 테스트 클래스의 일정까지 처리하면 안 되기 때문이에요.
// (문법) @SpringBootTest 는 "테스트할 때 스프링을 통째로 켜 달라"는 이름표예요.
// properties 의 generate-unique-name=true 는 이 클래스 전용 이름으로 임시 DB 를 만든다는 뜻이에요.
@SpringBootTest(properties = "spring.datasource.generate-unique-name=true")
// "가짜 요청 도구(MockMvc)를 준비해 달라"는 이름표예요.
@AutoConfigureMockMvc
// "진짜 DB 대신 임시 DB(H2)를 쓰라"는 이름표예요.
@AutoConfigureTestDatabase
class ReviewCrossFeatureTests {
    // @Autowired 는 "스프링이 만들어 둔 객체를 여기에 넣어 달라"는 이름표예요.
    // mvc 는 가짜 요청을 보내는 도구, mapper 는 자바 값을 JSON 글자로 바꾸는 도구예요.
    // reminders 는 알릴 때가 된 일정을 찾아 알림을 만드는 서버 쪽 코드로, 테스트에서 직접 불러요.
    @Autowired MockMvc mvc;
    @Autowired JsonMapper mapper;
    @Autowired ReminderService reminders;

    // (문법) record 는 데이터를 담기만 하는 간단한 클래스예요.
    // 한 팀의 주최자 세션, 참석자 세션, 참석자의 회원 번호를 한 묶음으로 들고 다녀요.
    private record Team(MockHttpSession owner, MockHttpSession guest, long guestId) {}

    // ------------------------------------------------------------------------------
    // call: 가짜 요청을 보내고 상태 코드를 확인하기
    // ------------------------------------------------------------------------------
    // [하는 일] 주어진 사람(세션)으로 요청을 보내고, 응답 번호가 기대한 번호인지 확인한 뒤,
    // 응답 내용을 글자로 돌려줘요.
    // [받는 것] session = 요청을 보내는 사람, request = 보낼 요청, expected = 기대하는 상태 코드
    private String call(MockHttpSession session, MockHttpServletRequestBuilder request, int expected) throws Exception {
        // 요청에 세션(번호표)과 문지기 통과 표시(머리글 "fetch")를 붙여 보내요.
        // andExpect 는 "결과가 이래야 한다"는 줄이에요. 상태 코드가 다르면 테스트가 실패해요.
        // andReturn 은 확인이 끝난 결과를 받아 두고, 그 응답 내용을 한글이 깨지지 않게(UTF-8) 글자로 꺼내요.
        return mvc.perform(request.session(session).header(HEADER, "fetch"))
                .andExpect(status().is(expected)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------------------
    // body: 요청에 JSON 내용 싣기
    // ------------------------------------------------------------------------------
    // [하는 일] 요청에 "보내는 내용은 JSON 이에요"라고 알리고, 이름과 값을 짝지은 Map 을 JSON 으로 실어요.
    private MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder req, Map<String, ?> fields) {
        return req.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(fields));
    }

    // ------------------------------------------------------------------------------
    // read: 200 이 오는 요청을 보내고 응답을 JSON 으로 읽어 두기
    // ------------------------------------------------------------------------------
    // 위의 call 에 기대 상태 코드 200(잘 됐어요)을 넣어 보내고, 응답 글자를 JsonPath 로 읽어 둬요.
    private DocumentContext read(MockHttpSession session, MockHttpServletRequestBuilder request) throws Exception {
        return JsonPath.parse(call(session, request, 200));
    }

    // ------------------------------------------------------------------------------
    // team: 두 사람이 한 팀이 된 상태 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 주최자와 참석자를 가입시키고, 주최자가 팀을 만들고, 참석자가 초대 코드로 들어오게 해요.
    // [받는 것] key = 이메일이 겹치지 않게 테스트마다 다르게 붙이는 글자
    // [돌려주는 것] 두 사람의 세션과 참석자의 회원 번호
    private Team team(String key) throws Exception {
        // 1단계. 설문까지 마친 두 사람을 만들어요. (surveyed 는 TestAccounts 의 도우미예요)
        // 이메일 끝이 -a 는 주최자, -b 는 참석자예요. "TEAM" 은 팀으로 쓰겠다는 설문 답이에요.
        var owner = TestAccounts.surveyed(mvc, "cross-" + key + "-a@example.com", "주최자", "STUDENT", "TEAM");
        var guest = TestAccounts.surveyed(mvc, "cross-" + key + "-b@example.com", "참석자", "STUDENT", "TEAM");
        // 2단계. 주최자가 팀을 만들어요. 201(새로 만들었어요)이 와야 해요. 응답에 초대 코드가 들어 있어요.
        var created = JsonPath.parse(call(owner, body(post("/api/teams"), Map.of("name", "교차검증")), 201));
        // 3단계. 참석자가 그 초대 코드로 팀에 들어와요.
        call(guest, body(post("/api/teams/join"), Map.of("inviteCode", created.read("$.team.inviteCode", String.class))), 200);
        // 4단계. 참석자 본인의 정보(/api/auth/me)에서 회원 번호를 꺼내 함께 돌려줘요. 초대할 때 필요해요.
        return new Team(owner, guest, read(guest, get("/api/auth/me")).read("$.id", Long.class));
    }

    // ------------------------------------------------------------------------------
    // search: 검색 요청 보내기
    // ------------------------------------------------------------------------------
    // [받는 것] scope = "personal"(내 캘린더) 또는 "team"(팀 캘린더), term = 검색어
    // 검색 주소(/api/calendar/search)에 ?scope=...&q=... 를 붙여 보내요. param 이 그 값을 붙이는 도구예요.
    private DocumentContext search(MockHttpSession session, String scope, String term) throws Exception {
        return read(session, get("/api/calendar/search").param("scope", scope).param("q", term));
    }

    // ------------------------------------------------------------------------------
    // ids: 응답에서 번호들만 뽑기
    // ------------------------------------------------------------------------------
    // path 는 JSON 에서 번호들이 있는 길이에요. 숫자 종류가 제각각일 수 있어서 모두 long 으로 맞춰
    // 목록으로 돌려줘요. (문법) map(Number::longValue) 는 "하나씩 long 으로 바꿔라"는 뜻이에요.
    private static List<Long> ids(DocumentContext response, String path) {
        return response.<List<Number>>read(path).stream().map(Number::longValue).toList();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 반복 일정의 한 회차를 지우면 검색, 추가 알림, 초대가 함께 사라지고 되살리면 돌아온다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 지운 회차는 검색에도, 추가 알림에도, 팀원이 받은 초대에도 나오지 않아요.
    // 같은 반복의 다른 회차는 그대로예요. 휴지통에서 되살리면 검색, 추가 알림, 초대와 답이 돌아와요.
    // [왜 이 테스트가 있나요] 기능마다 따로 만들어져서, 하나만 지우고 나머지가 남거나(알림이 와요)
    // 되살릴 때 일부만 돌아오는 실수를 놓치지 않으려고요.
    // [따라가 보기]
    //   1) 주최자가 1년 뒤 10일 14시 일정을 만들고 매일 반복(다음 날까지)으로 바꿔 두 회차를 만들어요.
    //   2) 첫 회차에 30분 전 추가 알림을 달고 참석자를 초대하고, 참석자가 수락해요.
    //   3) 첫 회차를 지우면 둘째 회차만 남고, 알림은 0개 만들어져요.
    //   4) 되살리면 둘 다 보이고, 추가 알림 30분과 수락한 초대가 돌아와요. 알림은 딱 1개만 생겨요.
    @Test
    void archivingOneOccurrenceHidesItsSearchHitReminderAndInvitationUntilRestored() throws Exception {
        // 준비 1단계. 같은 팀에 든 두 사람을 만들어요. 이메일에 "lifecycle" 이 붙어 다른 테스트와 겹치지 않아요.
        var t = team("lifecycle");
        // 일정 날짜는 1년 뒤의 10일로 잡아요. 지난 시각이 아니어야 알림이 만들어져요.
        LocalDate day = LocalDate.now().plusYears(1).withDayOfMonth(10);
        String title = "Series review";
        // 주최자가 그 날 14:00 일정을 만들어요. 201(새로 만들었어요)이 와야 해요.
        var event = JsonPath.parse(call(t.owner, body(post("/api/schedules"), Map.of(
                "title", title, "date", day.toString(), "startTime", "14:00")), 201));
        // 일정 번호를 꺼내고, 이 번호로 만들 주소 세 개를 미리 적어 둬요.
        // repeat = 반복 설정 주소, extra = 추가 알림 주소, inbox = 팀원이 받은 초대함 주소
        long id = event.read("$.id", Long.class);
        String repeat = "/api/calendar/repeat/" + id;
        String extra = "/api/schedules/" + id + "/extra-reminders";
        String inbox = "/api/calendar/collab/inbox";
        // 준비 2단계. 반복 설정 화면을 열어 현재 상태(판 번호 version)를 받아요.
        var single = read(t.owner, get(repeat));
        // 매일 반복, 다음 날까지로 적용해요. version 은 "내가 본 상태가 그대로일 때만 적용하라"는 값이고,
        // requestId 는 같은 요청이 두 번 처리되지 않게 붙이는 한 번용 이름표(UUID)예요.
        call(t.owner, body(post(repeat), Map.of("frequency", "DAILY", "until", day.plusDays(1).toString(),
                "version", single.read("$.version", String.class), "requestId", UUID.randomUUID().toString())), 200);
        // 같은 제목으로 내 캘린더를 검색하면 두 회차가 나와야 해요.
        var hits = search(t.owner, "personal", title);
        assertThat(hits.<List<?>>read("$.items")).hasSize(2);
        // 두 번째 결과의 번호를 sibling(형제 회차)이라는 이름으로 기억해 둬요. 처음 일정과는 달라야 해요.
        long sibling = hits.read("$.items[1].id", Long.class);
        assertThat(sibling).isNotEqualTo(id);
        // 첫 회차에 30분 전 추가 알림을 달아요. 주소 끝의 30 이 분 수예요. PUT 은 "고치거나 정해 주세요"예요.
        call(t.owner, put(extra + "/30"), 200);
        // 주최자가 참석자를 이 일정에 초대해요. {id} 자리에 일정 번호가 들어가요.
        call(t.owner, body(post("/api/calendar/collab/schedules/{id}/invites", id), Map.of("memberIds", List.of(t.guestId))), 200);
        // 참석자가 초대함을 열어 첫 초대의 번호를 꺼내고, ACCEPTED(수락)로 답해요.
        long invitation = read(t.guest, get(inbox)).read("$[0].id", Long.class);
        call(t.guest, body(put(inbox + "/" + invitation), Map.of("reply", "ACCEPTED")), 200);

        // 실행. 반복 화면에서 첫 회차의 지금 판 번호를 읽고, 그 번호를 붙여 첫 회차를 지워요.
        // 지우기 성공은 204(잘 됐고 돌려줄 내용은 없어요)예요. 지운 일정은 휴지통으로 가요.
        var state = read(t.owner, get(repeat));
        call(t.owner, delete("/api/schedules/{id}", id).param("revision", state.read("$.schedule.revision").toString()), 204);
        // 확인 1. 검색에는 둘째 회차만 남아야 해요. containsExactly 는 "정확히 이것만, 이 순서로"예요.
        assertThat(ids(search(t.owner, "personal", title), "$.items[*].id")).containsExactly(sibling);
        // 확인 2. 지운 회차의 반복 화면은 404(그런 것이 없어요)예요. 둘째 회차는 이제 혼자라서 count 가 1이에요.
        call(t.owner, get(repeat), 404);
        assertThat(read(t.owner, get("/api/calendar/repeat/{id}", sibling)).read("$.count", Integer.class)).isOne();
        // 확인 3. 지운 회차의 추가 알림 주소도 404 예요.
        call(t.owner, get(extra), 404);
        // 확인 4. 참석자의 초대함은 비어 있어야 해요. isEmpty 는 "비어 있어야 한다"예요.
        assertThat(read(t.guest, get(inbox)).<List<?>>read("$")).isEmpty();
        // 확인 5. 시작 30분 전인 13:30 으로 시계를 맞춰 알림 확인기를 돌려도 만들어진 알림이 0개여야 해요.
        // isZero 는 "0이어야 한다"예요.
        assertThat(reminders.sendDueReminders(day.atTime(13, 30))).isZero();

        // 휴지통을 열어요. 방금 지운 첫 회차 하나만 있어야 해요.
        var trash = read(t.owner, get("/api/calendar/trash"));
        assertThat(ids(trash, "$.items[*].id")).containsExactly(id);
        // 되살리려면 휴지통이 알려 준 판 번호가 필요해요.
        String revision = trash.read("$.items[0].revision").toString();
        // 남의 휴지통 일정은 못 되살려요. 참석자가 같은 요청을 보내면 404 예요.
        call(t.guest, post("/api/calendar/trash/{id}/restore", id).param("revision", revision), 404);
        // 주최자가 되살리면 204 예요. 휴지통은 다시 비어요.
        call(t.owner, post("/api/calendar/trash/{id}/restore", id).param("revision", revision), 204);
        assertThat(read(t.owner, get("/api/calendar/trash")).<List<?>>read("$.items")).isEmpty();
        // 되살린 뒤 확인 1. 검색에 두 회차가 모두 돌아와요. (첫 회차가 앞, 형제가 뒤)
        assertThat(ids(search(t.owner, "personal", title), "$.items[*].id")).containsExactly(id, sibling);
        // 되살린 뒤 확인 2. 반복 화면의 회차 수가 다시 2예요.
        assertThat(read(t.owner, get(repeat)).read("$.count", Integer.class)).isEqualTo(2);
        // 되살린 뒤 확인 3. 달아 둔 추가 알림 30분이 그대로 돌아와요.
        assertThat(read(t.owner, get(extra)).<List<Integer>>read("$.extraMinutes")).containsExactly(30);
        // 되살린 뒤 확인 4. 참석자의 초대함에 같은 초대가 수락한 상태로 돌아와요.
        var restoredInbox = read(t.guest, get(inbox));
        assertThat(ids(restoredInbox, "$[*].id")).containsExactly(invitation);
        assertThat(restoredInbox.read("$[0].reply", String.class)).isEqualTo("ACCEPTED");
        // 되살린 뒤 확인 5. 13:30 에 알림 확인기를 돌리면 알림이 정확히 1개 만들어져요. isOne 은 "1이어야 한다"예요.
        // 같은 시각으로 한 번 더 돌리면 이미 알렸으니 0개예요. 두 번 알리지 않는다는 약속이에요.
        assertThat(reminders.sendDueReminders(day.atTime(13, 30))).isOne();
        assertThat(reminders.sendDueReminders(day.atTime(13, 30))).isZero();
        // 알림은 일정 주인(주최자)에게만 쌓이고 읽지 않은 알림이 1개예요. 참석자는 0개예요.
        assertThat(read(t.owner, get("/api/notifications")).read("$.unreadCount", Integer.class)).isOne();
        assertThat(read(t.guest, get("/api/notifications")).read("$.unreadCount", Integer.class)).isZero();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 나만 보기로 바꾸면 팀 달력, 검색, 반복 화면 어디서도 팀원에게 새지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 공개 일정이어도 메모는 주인만 봐요. 일정을 "나만 보기"로 바꾸면 팀원에게는
    // 제목 대신 "비공개 일정"과 시간만 보이고, 번호, 메모, 주소, 회의 주소, 색은 모두 비어 있어요.
    // 팀 검색에도 나오지 않고, 반복 화면은 404 예요. 주인에게는 모든 정보가 그대로 보여요.
    // [왜 이 테스트가 있나요] 공개일 때 번호를 본 팀원이 다른 기능을 통해 비공개 내용을 알아내는
    // 길이 남아 있으면 안 되기 때문이에요.
    // [따라가 보기]
    //   1) 주최자가 메모, 주소, 회의 주소, 색이 있는 공개 일정을 만들어요.
    //   2) 참석자의 팀 달력과 팀 검색에는 일정이 보이고 메모만 비어 있어요.
    //   3) 주최자가 "나만 보기"로 바꿔요.
    //   4) 참석자의 팀 달력에는 "비공개 일정"만 보이고, 팀 검색은 비고, 반복 화면은 404 예요.
    @Test
    void privateDetailsStayWithOwnerAcrossTeamCalendarSearchAndRepeatView() throws Exception {
        // 준비. 같은 팀에 든 두 사람을 만들어요. 이메일에 "privacy" 가 붙어요.
        var t = team("privacy");
        // 한 줄에 여러 변수를 한꺼번에 만든 줄이에요. 제목, 메모, 회의 주소예요.
        String title = "Review details", memo = "Owner note", url = "https://example.test/meeting";
        // 일정 만들 때 보낼 내용이에요. memoShared 가 false 라서 메모는 팀원과 나누지 않아요.
        var fields = Map.of("title", title, "date", "2031-08-14", "startTime", "10:00", "memo", memo,
                "memoShared", false, "address", "Room A", "meetingUrl", url, "eventColor", "teal");
        // 일정을 만들고 번호를 꺼내요.
        var event = JsonPath.parse(call(t.owner, body(post("/api/schedules"), fields), 201));
        long id = event.read("$.id", Long.class);
        // month 는 팀 달력 주소(2031년 8월 치), row 는 JSON 에서 "모든 팀원의 모든 일정"을 가리키는 길이에요.
        String month = "/api/teams/calendar?month=2031-08";
        String row = "$.members[*].schedules[*]";
        // 참석자가 팀 달력을 열면 일정이 정확히 하나 보여야 해요. (문법) satisfies 안의 -> 는 람다예요.
        // 그 일정 s 를 받아서 아래 확인들을 해요.
        var shared = read(t.guest, get(month)).<List<Map<String, Object>>>read(row);
        assertThat(shared).singleElement().satisfies(s -> {
            // 제목, 회의 주소, 색은 보이고, 메모는 비어(null) 있어야 해요. null 은 "비어 있음"이에요.
            assertThat(s).containsEntry("title", title).containsEntry("meetingUrl", url).containsEntry("eventColor", "teal");
            assertThat(s.get("memo")).isNull();
        });
        // 참석자의 팀 검색에도 이 일정이 나와요.
        assertThat(ids(search(t.guest, "team", title), "$.items[*].id")).containsExactly(id);

        // 공개일 때 이 번호를 본 팀원이, 다른 기능을 통해 비공개 내용을 알아내면 안 돼요.
        // 일정 고치기에 쓸 내용을 새로 만들어요. 기존 내용을 복사하고(HashMap), 판 번호와
        // "나만 보기"(privateToMe) 를 켜요. memoShared 도 true 로 바꿔서 메모를 나눠도 비공개가 이기는지 봐요.
        var changed = new java.util.HashMap<String, Object>(fields);
        changed.put("revision", event.read("$.revision", Long.class));
        changed.put("privateToMe", true);
        changed.put("memoShared", true);
        // PUT 으로 고쳐요. 200 이어야 해요.
        call(t.owner, body(put("/api/schedules/{id}", id), changed), 200);
        // 주인의 반복 화면에는 메모, 회의 주소, 색이 그대로 보여요.
        assertThat(read(t.owner, get("/api/calendar/repeat/{id}", id)).<Map<String, Object>>read("$.schedule"))
                .containsEntry("memo", memo).containsEntry("meetingUrl", url).containsEntry("eventColor", "teal");
        // 참석자의 팀 달력에는 일정이 여전히 하나지만 제목이 "비공개 일정"이고 privateToMe 가 true 예요.
        var hidden = read(t.guest, get(month)).<List<Map<String, Object>>>read(row);
        assertThat(hidden).singleElement().satisfies(s -> {
            assertThat(s).containsEntry("title", "비공개 일정").containsEntry("privateToMe", true);
            // 번호, 메모, 회의 주소, 주소, 색은 모두 비어 있어야 해요. as(field) 는 실패할 때 어느 칸인지
            // 알려 주는 이름표예요.
            for (String field : List.of("id", "memo", "meetingUrl", "address", "eventColor")) {
                assertThat(s.get(field)).as(field).isNull();
            }
        });
        // 주인은 팀 검색에서도 자기 일정을 찾지만, 참석자의 팀 검색 결과는 비어요.
        assertThat(ids(search(t.owner, "team", title), "$.items[*].id")).containsExactly(id);
        assertThat(search(t.guest, "team", title).<List<?>>read("$.items")).isEmpty();
        // 참석자가 번호를 알고 반복 화면 주소를 직접 불러도 404 예요.
        call(t.guest, get("/api/calendar/repeat/{id}", id), 404);
    }
}

// ====================================================================================
// 이 파일 한눈에 보기: ScheduleDetailsApiTests.java
// ====================================================================================
// [한마디로]
// 일정에 덧붙이는 내용(메모, 주소, 회의 주소, 색)이 약속대로 저장되고, 팀원에게는 허락한 것만
// 보이는지 확인하는 테스트예요. 일정이 "주문서"라면 이 네 가지는 주문서 아래쪽 "요청 사항"
// 칸이에요.
//
// [왜 필요한가요]
// 요청 사항은 개인적인 내용(메모)과 팀원에게 보여도 되는 내용(주소, 색)이 섞여 있어요.
// 이 테스트가 없으면 "비공개로 해 둔 일정의 메모가 팀원 화면에 새는" 실수를 놓쳐요.
//
// [사이트에서 언제 실행되나요]
// 사이트에서는 실행되지 않아요. 테스트(src/test 폴더)에서만 돌아요.
// 확인하는 서버 쪽 동작은 캘린더 화면에서 일정을 저장하고 고칠 때 쓰는
// /api/schedules/range 주소와, 팀 캘린더를 보는 /api/teams/calendar 주소예요.
//
// [앞뒤로 이어지는 파일]
// 이 테스트 → 서버의 CalendarController(저장, 수정), TeamController(팀 만들기, 팀 캘린더)
// → Schedule 의 Details(메모, 주소, 회의 주소, 색의 검사 규칙)
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 옛 화면처럼 부가 내용 없이 일정을 고쳐도 기존 메모, 주소, 색이 남아요.
//   빈 글자("")를 일부러 보내면 그 칸이 지워져요.
// - 팀원에게는 주소, 회의 주소, 색만 보이고, 메모는 주인이 공유를 켠 뒤에야 보여요.
// - "나만 보기"를 켠 일정은 팀원에게 "비공개 일정"이라는 글자와 시간만 보여요.
// - 안전하지 않은 회의 주소, 없는 색, 너무 긴 글자는 400 으로 거절해요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [이 파일에 나오는 낯선 말]
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을 짝지어 적어요.
// - 판 번호(revision): 일정이 고쳐질 때마다 1씩 올라가는 번호예요. 낡은 화면이 보낸 수정을 알아봐요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 201 새로 만들었어요 / 400 보낸 내용이 잘못됐어요
//   / 404 그런 것이 없어요 / 409 이미 있는 것과 부딪혀요
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.calendar 폴더(패키지)에 있어요. 일정과 캘린더에 관한 코드를 모아 둔 곳이에요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - HEADER: 가짜 요청에 붙이는 표시의 이름(TestAccounts 에 있어요)
// - assertThat: "이 값이 이래야 한다"고 확인하는 도구(AssertJ)
// - MockMvcRequestBuilders: 가짜 요청(get, post, put)을 만드는 도구 모음
// - MockMvcResultMatchers: 응답을 확인하는 도구(status, jsonPath) 모음
// - MockHttpSession: 테스트용 가짜 세션(입장 번호표 보관함)
// - JsonPath, JsonMapper: JSON 글자에서 값을 꺼내는 도구, 자바 값을 JSON 글자로 바꾸는 도구
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;
import tools.jackson.databind.json.JsonMapper;

// 아래 세 이름표는 테스트용 서버를 준비해 달라는 뜻이에요.
// @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요. 테스트가 끝나면 사라져요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class ScheduleDetailsApiTests {
    // 일정을 새로 만들거나 고칠 때 보내는 주소예요. 기간 일정을 다루는 새 화면이 쓰는 주소입니다.
    private static final String API = "/api/schedules/range";
    // 자바의 Map 을 JSON 글자로 바꿔 주는 도구예요. 아래 send 메서드가 써요.
    private static final JsonMapper JSON = JsonMapper.builder().build();
    // (문법) @Autowired 는 "이 칸은 스프링이 알아서 채워 달라"는 표시예요. 가짜 요청 도구가 들어와요.
    @Autowired MockMvc mvc;

    // 도우미: 가입하고 로그인하고 설문까지 끝낸 가짜 사용자를 만들어요.
    // key 를 이메일에 넣어서 테스트마다 다른 사람이 되게 해요. 마지막 "TEAM" 은 팀으로 쓰는 방식이에요.
    private MockHttpSession account(String key) throws Exception {
        return TestAccounts.surveyed(mvc, "details-" + key + "@example.com", "테스트", "STUDENT", "TEAM");
    }
    // 도우미: JSON 내용을 실은 가짜 요청을 user 의 번호표로 보내요.
    // (문법) Map<String, ?> 는 "이름은 글자, 값은 아무 종류나 가능한 상자"예요.
    // header 줄은 서버 문지기를 통과하는 표시이고, contentType 은 "보내는 내용은 JSON"이라는 뜻이에요.
    private ResultActions send(MockHttpServletRequestBuilder method, MockHttpSession user, Map<String, ?> body) throws Exception {
        return mvc.perform(method.session(user).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content(JSON.writeValueAsString(body)));
    }
    // 도우미: 일정 하나를 만드는 데 꼭 필요한 값(날짜, 시작 시각, 제목, 나만 보기 여부)을 담은 상자예요.
    // LinkedHashMap 은 넣은 순서를 지키는 Map 이고, 테스트가 값을 더 넣거나 바꿀 수 있어요.
    private Map<String, Object> base() {
        return new LinkedHashMap<>(Map.of("date", "2031-04-21", "startTime", "10:00", "title", "sync", "privateToMe", false));
    }
    // 도우미: base() 에 메모, 주소, 회의 주소, 색(teal)을 더한 상자예요. 이 파일의 부가 내용 예시예요.
    private Map<String, Object> details() {
        var body = base();
        body.putAll(Map.of("memo", "owner-note", "address", "room-007", "meetingUrl", "https://meet.example.org/a?x=1", "eventColor", "teal"));
        return body;
    }
    // 도우미: 부가 내용이 든 일정을 만들고, 새 일정의 번호(id)를 글자로 돌려줘요.
    // 201(새로 만들었어요)이 와야 하고, 메모는 아직 팀원에게 공유하지 않은 상태(memoShared 가 false)여야 해요.
    private String create(MockHttpSession user) throws Exception {
        // (문법) andExpect(...) 는 "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패해요.
        // jsonPath("$.memoShared") 는 응답 JSON 에서 memoShared 칸의 값을 꺼내 본다는 뜻이에요.
        String out = send(post(API), user, details()).andExpect(status().isCreated())
                .andExpect(jsonPath("$.memoShared").value(false)).andReturn().getResponse().getContentAsString();
        // 응답 글자에서 id 칸만 꺼내요.
        return JsonPath.read(out, "$.id").toString();
    }
    // 도우미: user 가 팀 캘린더(2031년 4월)를 볼 때 받는 응답 글자를 그대로 돌려줘요.
    private String teamView(MockHttpSession user) throws Exception {
        return mvc.perform(get("/api/teams/calendar").session(user).param("month", "2031-04"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 옛 방식의 저장은 부가 내용을 지키고, 빈 글자를 보내면 지운다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 부가 내용 없이 보낸 수정은 기존 메모, 주소, 회의 주소, 색을 그대로 둬요.
    //   빈 글자("")를 보내면 그 칸이 지워지고, 판 번호가 낡았으면 409 로 막혀요.
    // [왜 이 테스트가 있나요] 부가 내용을 모르는 옛 화면이 제목만 고쳤다가 메모를 통째로 날리는
    //   사고를 막아요.
    // [따라가 보기]
    //   1) 부가 내용이 든 일정을 만들어요.
    //   2) 부가 내용 없이, 제목만 바꿔서 수정해요. 네 칸이 그대로 돌아와야 해요.
    //   3) 네 칸을 "" 로 보내되 판 번호가 낡았으면 409, 맞는 판 번호면 네 칸이 비어요.
    @Test void legacyWritesPreserveDetailsAndExplicitEmptyValuesRemoveThem() throws Exception {
        // 준비. 가짜 사용자를 만들고, 그 사람의 일정을 만든 뒤 수정할 주소를 만들어요.
        var owner = account("legacy");
        String path = "/api/schedules/" + create(owner);
        // 수정 내용을 담는 상자예요. 판 번호는 0(방금 만들었을 때의 번호), 제목만 바뀌어요.
        // 메모 같은 부가 칸은 아예 넣지 않아서, 옛 화면이 보내는 모양과 같아요.
        var old = base(); old.put("revision", 0); old.put("title", "changed");
        // 실행과 확인. PUT(고쳐 주세요)으로 보내면 200 이 오고, 네 칸이 그대로여야 해요.
        send(put(path), owner, old).andExpect(status().isOk()).andExpect(jsonPath("$.memo").value("owner-note"))
                .andExpect(jsonPath("$.address").value("room-007")).andExpect(jsonPath("$.eventColor").value("teal"))
                .andExpect(jsonPath("$.meetingUrl").value("https://meet.example.org/a?x=1"));
        // 캘린더 화면이 받는 한 달 목록에서도 메모가 남아 있는지 봐요.
        mvc.perform(get("/api/calendar").session(owner).param("month", "2031-04"))
                .andExpect(jsonPath("$.schedules[0].memo").value("owner-note"));
        // 이번에는 네 칸을 빈 글자로 보내요. 그런데 판 번호는 아직 0 이에요.
        // 방금 수정으로 서버의 판 번호가 1 이 됐으니 낡은 번호예요. 서버는 409 로 막아야 해요.
        old.put("memo", ""); old.put("eventColor", ""); old.put("address", ""); old.put("meetingUrl", "");
        send(put(path), owner, old).andExpect(status().isConflict());
        // 판 번호를 1 로 맞춰 다시 보내면 통과하고, 네 칸이 모두 비어요(isEmpty 는 "값이 없다").
        old.put("revision", 1);
        send(put(path), owner, old).andExpect(status().isOk()).andExpect(jsonPath("$.memo").isEmpty())
                .andExpect(jsonPath("$.address").isEmpty()).andExpect(jsonPath("$.eventColor").isEmpty())
                .andExpect(jsonPath("$.meetingUrl").isEmpty());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 팀원에게는 메모를 따로 허락한 뒤에만 보이고, 비공개 일정의 세부는 새지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 같은 팀 사람은 주소, 회의 주소, 색은 보지만 메모는 주인이 공유를 켜기 전까지 못 봐요.
    //   남의 일정은 고칠 수 없고(404), "나만 보기"를 켜면 팀원에게는 제목도 세부 내용도 안 보여요.
    // [왜 이 테스트가 있나요] 개인 메모와 비공개 일정이 팀원 화면으로 새는 사고를 막아요.
    // [따라가 보기]
    //   1) 주인이 팀을 만들고, 팀원이 초대 코드로 들어와요.
    //   2) 주인이 일정을 만들면 팀원 화면에 메모만 빠진 내용이 보여요.
    //   3) 팀원이 주인의 일정을 고치려 하면 404, 주인이 메모 공유를 켜면 메모가 보여요.
    //   4) 주인이 "나만 보기"를 켜면 팀원 화면에는 "비공개 일정"만 남아요.
    @Test void teamUsesExplicitMemoOptInAndNeverLeaksPrivateDetails() throws Exception {
        // 준비. 서로 다른 두 사람(주인과 팀원)을 만들어요.
        var owner = account("owner"); var teammate = account("peer");
        // 주인이 "sync-team" 팀을 만들어요. 새로 만들었으니 201 이에요.
        var team = send(post("/api/teams"), owner, Map.of("name", "sync-team")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        // 응답에서 초대 코드를 꺼내, 팀원이 그 코드로 팀에 들어와요(200).
        String code = JsonPath.read(team, "$.team.inviteCode");
        send(post("/api/teams/join"), teammate, Map.of("inviteCode", code)).andExpect(status().isOk());
        // 주인이 부가 내용이 든 일정을 만들어요. 아직 메모는 공유하지 않았어요.
        String path = API + "/" + create(owner);
        // 팀원이 본 팀 캘린더에는 주소, 회의 주소, 색(teal)은 있고 메모(owner-note)는 없어야 해요.
        // (문법) contains(...) 는 "이 글자들이 모두 들어 있다", doesNotContain(...) 은 "하나도 없다"예요.
        assertThat(teamView(teammate)).contains("room-007", "https://meet.example.org/a?x=1", "teal").doesNotContain("owner-note");
        // 메모 공유를 켜는 수정 내용이에요. 판 번호는 0 이에요.
        var update = base(); update.put("revision", 0); update.put("memoShared", true);
        // 팀원이 주인의 일정을 고치려 하면 "그런 일정이 없다"(404)고 답해요. 남의 일정은 존재도 알려 주지 않아요.
        send(put(path), teammate, update).andExpect(status().isNotFound());
        // 주인이 같은 내용을 보내면 200 이고, 이제 팀원에게 메모가 보여요.
        send(put(path), owner, update).andExpect(status().isOk());
        assertThat(teamView(teammate)).contains("owner-note");
        // 이번에는 "나만 보기"를 켜요. 수정이 한 번 있었으니 판 번호는 1 이에요.
        update.put("revision", 1); update.put("privateToMe", true);
        send(put(path), owner, update).andExpect(status().isOk());
        // 팀원 화면에는 "비공개 일정"만 남고, 메모, 주소, 회의 주소, 색, 진짜 제목이 하나도 없어야 해요.
        // \" 대신 글자 그대로 "title":"sync" 가 없는지를 보는 줄이에요(자바에서는 큰따옴표 앞에 역슬래시를 붙여 써요).
        assertThat(teamView(teammate)).contains("비공개 일정").doesNotContain("owner-note", "room-007", "https://meet.example.org/a?x=1", "teal", "\"title\":\"sync\"");
        // 주인 자신은 비공개로 해 둔 일정의 메모와 주소를 그대로 봐요.
        assertThat(teamView(owner)).contains("owner-note", "room-007");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 안전하지 않은 주소, 없는 색, 너무 긴 글자는 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 회의 주소는 로그인 정보가 없는 올바른 https:// 주소만 받아요.
    //   색은 정해 둔 색만, 메모는 2000자, 주소는 300자까지만 받아요. 어기면 400 이에요.
    // [왜 이 테스트가 있나요] 팀원이 누를 수 있는 회의 주소에 위험한 링크가 들어가거나,
    //   끝없이 긴 글자로 저장 공간을 채우는 일을 막아요.
    // [따라가 보기]
    //   1) 잘못된 회의 주소 여덟 가지를 하나씩 보내요. 전부 400 이어야 해요.
    //   2) 2001자 메모, 301자 주소, 없는 색을 하나씩 보내요. 전부 400 이어야 해요.
    @Test void unsafeUrlsInvalidColorsAndOversizeFieldsAreRejected() throws Exception {
        var user = account("invalid");
        // 거절해야 하는 회의 주소 목록이에요. javascript: 와 data: 는 누르면 코드가 실행될 수 있는 주소,
        // http:// 는 암호화되지 않은 주소, https://a:b@... 는 아이디와 비밀번호가 섞인 주소,
        // 나머지는 사이트 이름이 없거나, 포트 번호가 너무 크거나, 중간에 빈칸이 있는 주소예요.
        // (문법) for (String bad : 목록) { ... } 은 목록의 값을 하나씩 bad 에 넣어 가며 안을 되풀이해요.
        for (String bad : new String[] { "javascript:void(0)", "data:text/plain,a", "//example.org", "http://example.org", "https://a:b@example.org", "https:///missing", "https://example.org:99999", "https://exa mple.org" }) {
            var body = base(); body.put("meetingUrl", bad);
            send(post(API), user, body).andExpect(status().isBadRequest());
        }
        // 글자 수 한도를 넘긴 메모(2001자), 주소(301자)와 쓸 수 없는 색 이름도 하나씩 시험해요.
        // "x".repeat(2001) 은 x 를 2001번 이어 붙인 글자예요.
        for (var entry : Map.of("memo", "x".repeat(2001), "address", "x".repeat(301), "eventColor", "invalid").entrySet()) {
            var body = base(); body.put(entry.getKey(), entry.getValue());
            send(post(API), user, body).andExpect(status().isBadRequest());
        }
    }
}

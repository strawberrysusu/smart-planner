// ====================================================================================
// 이 파일 한눈에 보기: VisibleNameTests.java
// ====================================================================================
// [한마디로]
// 팀 이름, 라벨 이름, 일정 제목에 "빈칸이나 보이지 않는 글자만" 적어 보내면 막히는지 확인하고,
// 팀 캘린더에서 남의 "나만 보기" 일정의 번호가 새지 않는지도 확인하는 테스트예요.
// 식당으로 치면, 이름 칸이 빈 주문서를 직원이 돌려보내는지 가짜 손님으로 점검하는 거예요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - Letters.hasVisible 과 Letters.clean 이 빈칸, 보이지 않는 글자를 약속대로 다뤄요.
// - 빈칸처럼 보이는 이름의 팀, 라벨, 일정은 만들어지지 않아요 (독립 리뷰 E5).
// - 보이지 않는 글자가 섞인 라벨 이름도 같은 이름으로 다뤄서 상황 바꾸기가 500 이 되지
//   않아요 (B6·E4).
// - 팀 캘린더가 남의 "나만 보기" 일정의 진짜 번호를 보내지 않아요 (D12).
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
// 첫 테스트(lettersRules)는 스프링 없이 도구만 확인하고, 나머지는 스프링을 통째로 켜서 확인해요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → Letters.java, LabelController.java, CalendarController.java, TeamController.java,
// SettingsController.java (확인 대상), TestAccounts.java (가입·로그인 도우미, support 폴더)
//
// [이 파일에 나오는 낯선 말]
// - 보이지 않는 글자: 폭 없는 빈칸(U+200B)처럼 화면에는 안 보이지만 글자로 들어 있는 것이에요.
// - 전각 빈칸: 한글 한 글자만큼 넓은 빈칸이에요. 보통 빈칸과 다른 글자예요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - MockHttpSession: 가짜 손님이 들고 있는 번호표(로그인 상태)예요.
// - status().isBadRequest() 등: 응답 번호가 400, 201, 409, 200 이어야 한다는 확인이에요.
// - jsonPath("$.message"): 응답 JSON 에서 message 칸을 꺼내 보는 표기예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 common 폴더(패키지)에 있어요.
// common 은 여러 기능이 함께 쓰는 도구를 모아 둔 곳이고, 이 파일은 그 도구를 확인해요.
package com.planner.common;

// [가져오기(import)]
// - HEADER: 가짜 요청에 붙이는 머리말 이름이에요 (TestAccounts 에 적혀 있어요)
// - get, post, put: 가짜 요청의 종류를 정해요 (GET, POST, PUT)
// - status, jsonPath: 응답 번호와 응답 JSON 안의 값을 확인하는 도구예요
// - SpringBootTest 등: 테스트에서 스프링을 켜고 가짜 요청 도구와 임시 DB 를 준비하는 이름표들
// - Autowired: 스프링이 만들어 둔 도구를 이 자리에 넣어 달라는 표시예요
// - JsonPath: JSON 글자에서 원하는 값을 꺼내는 도구예요
// - TestAccounts: 가입하고 로그인한 가짜 손님을 빠르게 만들어 주는 도우미예요
import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

// VisibleNameTests 는 "보이는 이름"에 관한 약속을 모아 확인하는 테스트 클래스예요.
// - 독립 리뷰 E5: 팀 이름, 라벨 이름, 일정 제목이 빈칸이나 보이지 않는 글자만으로도 저장되어서,
//   이름 없는 팀, 빈 이름표, 제목 없는 일정이 보였어요.
// - B6·E4: 라벨 이름에 보이지 않는 글자가 섞이면 운영 MySQL 은 같은 이름으로, 자바는 다른
//   이름으로 봐서 상황 바꾸기가 500 이 됐어요.
// - D12: 팀 캘린더가 남의 "나만 보기" 일정의 진짜 번호를 보냈어요.
// @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class VisibleNameTests {

    // 스프링이 준비해 둔 가짜 요청 도구예요. 아래 테스트들이 이것으로 가짜 요청을 보내요.
    @Autowired
    private MockMvc mvc;

    // postJson: 로그인한 손님(session)이 JSON 글자를 담아 POST 요청을 보내는 도우미예요.
    // 세 테스트가 같은 모양의 요청을 되풀이하기 때문에 한 번만 적어 두었어요.
    // header(HEADER, "fetch") 는 화면에서 온 요청이라는 표시를 붙이고, content(json) 은 요청 내용이에요.
    // 돌려주는 ResultActions 에 .andExpect(...) 를 이어 붙여서 결과를 확인해요.
    private ResultActions postJson(MockHttpSession session, String path, String json) throws Exception {
        var request = post(path).session(session).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON);
        if ("/api/labels".equals(path)) request.headers(settingsHeaders(mvc, session));
        return mvc.perform(request.content(json));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 보이는 글자 판별과 다듬기가 약속대로 움직인다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 빈칸, 보이지 않는 글자, 한글 채움 문자, 혼자 붙는 점·획만 있으면 hasVisible 은
    // false 예요. 기호(☕)나 글자(팀)가 있으면 true 예요. clean 은 보이지 않는 서식 글자와 앞뒤
    // 빈칸(전각 포함)을 떼되, 이모지를 잇는 글자(U+200D)는 남겨요.
    // [왜 이 테스트가 있나요] 이 도구가 틀리면 아래 테스트들의 "빈 이름 막기"가 모두 흔들려요.
    // [따라가 보기] 서버를 거치지 않고 Letters 를 바로 불러 봐요.
    @Test
    void lettersRules() {
        // 전각 빈칸, 줄바꿈 없는 빈칸, 폭 없는 빈칸, 한글 채움 문자, 점 없는 점자만 있으면 보이는 글자가 없어요.
        assertThat(Letters.hasVisible("　  ​ㅤ⠀")).isFalse();
        // 다른 글자 위에 얹히는 점·획 하나만 있어도 혼자서는 글자가 아니라서 false 예요.
        assertThat(Letters.hasVisible("́")).isFalse();
        // 기호 ☕ 와 글자 "팀"은 보이는 글자라서 true 예요.
        assertThat(Letters.hasVisible("☕")).isTrue();
        assertThat(Letters.hasVisible("팀")).isTrue();
        // clean: 앞뒤 전각 빈칸과, 뒤의 폭 없는 빈칸, 빈칸을 떼서 "휴가"만 남겨요.
        // 이미 깨끗한 글자는 그대로이고, 이모지 사이를 잇는 글자(U+200D)는 지우지 않아요.
        assertThat(Letters.clean("　휴가​ ")).isEqualTo("휴가");
        assertThat(Letters.clean("휴가")).isEqualTo("휴가");
        assertThat(Letters.clean("👨‍👩")).isEqualTo("👨‍👩");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 빈칸처럼 보이는 팀 이름, 라벨 이름, 일정 제목은 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 빈칸이나 보이지 않는 글자만으로 된 이름은 400(보낸 내용이 잘못됐다는 응답 번호)
    // 으로 거절하고, 라벨과 일정은 안내 문장을 돌려줘요. 이모지 하나는 보이는 글자라서 저장돼요.
    // 앞뒤 빈칸과 보이지 않는 글자는 떼고 저장해요.
    // [왜 이 테스트가 있나요] 이게 깨지면 이름 없는 팀, 빈 이름표, 제목 없는 일정이 화면에 생겨요.
    // [따라가 보기]
    // 1) 설문까지 마친 회원으로 가짜 로그인을 해요.
    // 2) 빈칸처럼 보이는 글자 다섯 가지를 팀, 라벨, 일정에 하나씩 보내 모두 400 인지 봐요.
    // 3) 이모지 라벨, 앞뒤에 빈칸이 붙은 일정 제목과 팀 이름은 201(새로 만들었다)이고, 저장된
    //    이름은 빈칸이 떼어진 "회의", "우리팀"이에요.
    @Test
    void blankLookingTeamNamesLabelsAndTitlesAreRefused() throws Exception {
        // 설문까지 마친 가짜 손님을 만들어요. (가입하고 로그인한 뒤 설문까지 끝낸 상태의 번호표를 받아요)
        MockHttpSession me = TestAccounts.surveyed(mvc, "visible-me@example.com", "보임", "STUDENT", "SOLO");
        // 빈칸처럼 보이는 글자 다섯 가지를 차례로 시험해요. (전각 빈칸, 한글 채움 문자, 폭 없는 빈칸 등)
        // (문법) for (String blank : List.of(...)) 는 "목록의 값을 하나씩 blank 에 담아 되풀이한다"예요.
        for (String blank : List.of("　", "ㅤ", "​", " ", " ​　 ")) {
            // 팀 만들기(/api/teams)에 빈 이름을 보내면 400 이어야 해요.
            // (문법) status().isBadRequest() 는 응답 번호가 400 이어야 한다는 확인이에요.
            postJson(me, "/api/teams", "{\"name\":\"" + blank + "\"}").andExpect(status().isBadRequest());
            // 라벨 만들기(/api/labels)에도 빈 이름을 보내요. 400 과 함께 안내 문장이 와야 해요.
            // jsonPath("$.message").value(...) 는 응답 JSON 의 message 칸이 이 문장과 같은지 보는 확인이에요.
            postJson(me, "/api/labels", "{\"name\":\"" + blank + "\",\"color\":\"blue\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("라벨 이름을 입력해 주세요."));
            // 일정 만들기(/api/schedules)에는 제목을 비워 보내요. 위와 같은 방식으로 400 과 안내 문장을 확인해요.
            postJson(me, "/api/schedules", "{\"date\":\"2030-05-06\",\"startTime\":\"10:00\",\"title\":\"" + blank + "\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("일정 제목을 입력해 주세요."));
        }
        // 이모지 ☕ 하나인 라벨 이름은 보이는 글자라서 201(새로 만들었다)이에요.
        postJson(me, "/api/labels", "{\"name\":\"☕\",\"color\":\"blue\"}").andExpect(status().isCreated());
        // 앞뒤에 전각 빈칸, 폭 없는 빈칸, 빈칸이 붙은 일정 제목은 떼고 저장해요. 돌아온 제목이 "회의"여야 해요.
        postJson(me, "/api/schedules", "{\"date\":\"2030-05-06\",\"startTime\":\"10:00\",\"title\":\"　회의​ \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("회의"));
        // 팀 이름도 앞뒤 빈칸을 떼고 저장해요. 돌아온 응답의 team.name 이 "우리팀"이어야 해요.
        postJson(me, "/api/teams", "{\"name\":\"　우리팀　\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.team.name").value("우리팀"));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 보이지 않는 글자가 섞여도 같은 이름은 같은 이름이다
    // ------------------------------------------------------------------------------
    // [지키는 약속] "휴가" 와 "휴가 + 보이지 않는 글자"는 저장할 때 같은 이름이 돼요.
    // 그래서 두 번째로 만들면 409(이미 있는 것과 부딪혔다는 응답 번호)이고, 상황을 바꿔 기본
    // 라벨을 더해도 "휴가" 라벨은 하나만 남아요.
    // [왜 이 테스트가 있나요] 운영 MySQL 은 두 이름을 같게, 자바는 다르게 봐서 상황 바꾸기가 500
    // (서버 안에서 고장이 났어요)이 된 적이 있어요 (독립 리뷰 B6·E4).
    // [따라가 보기]
    // 1) 대학생으로 시작해서 "휴가 + 보이지 않는 글자" 라벨을 만들어요. 201 이에요.
    // 2) 그냥 "휴가" 라벨을 또 만들면 이름이 같으니 409 예요.
    // 3) 상황을 직장인으로 바꾸고 기본 라벨을 더하면 200 이고, 설정에서 "휴가"로 시작하는
    //    라벨은 "휴가" 하나뿐이에요.
    @Test
    void anInvisibleCharacterNoLongerMakesTheSameNameLookDifferent() throws Exception {
        // 직장인 기본 라벨에는 "휴가"가 있어요. 그래서 대학생으로 시작해서 "휴가 + 보이지 않는 글자"를
        // 먼저 만들어 둬요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "visible-preset@example.com", "휴가", "STUDENT", "SOLO");
        postJson(me, "/api/labels", "{\"name\":\"휴가​\",\"color\":\"blue\"}").andExpect(status().isCreated());
        // 보이지 않는 글자를 떼고 저장했으니 같은 이름이에요. 같은 이름을 또 만들 수 없어서 409 예요.
        postJson(me, "/api/labels", "{\"name\":\"휴가\",\"color\":\"green\"}").andExpect(status().isConflict());

        // PUT /api/settings/situation 으로 상황을 직장인(OFFICE_WORKER)으로 바꾸고, 그 상황의 기본
        // 라벨을 더해 달라고(addPresetLabels) 요청해요. 200(잘 됐다)이어야 해요.
        // (문법) PUT 은 "고쳐 주세요"예요. 여기서는 설정을 고치는 요청이에요.
        mvc.perform(put("/api/settings/situation").session(me).headers(settingsHeaders(mvc, me)).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"situation\":\"OFFICE_WORKER\",\"addPresetLabels\":true}"))
                .andExpect(status().isOk());
        // 설정 화면이 받는 정보(GET /api/settings)를 읽어 와서 글자로 꺼내요.
        // (문법) andReturn().getResponse().getContentAsString() 은 응답의 내용을 글자로 꺼내는 줄이에요.
        String settings = mvc.perform(get("/api/settings").session(me).headers(settingsHeaders(mvc, me))).andReturn().getResponse().getContentAsString();
        // 응답 JSON 에서 라벨 이름들만 목록으로 뽑아요. ($.labels[*].name 은 "labels 의 모든 name")
        List<String> names = JsonPath.read(settings, "$.labels[*].name");
        // 이름이 "휴가"로 시작하는 것을 거르면, 정확히 "휴가" 하나만 남아야 해요. (containsExactly 는 "이것만")
        assertThat(names.stream().filter(n -> n.startsWith("휴가"))).containsExactly("휴가");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 팀원에게 보이는 남의 나만 보기 일정에는 번호가 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 남의 "나만 보기" 일정은 팀 캘린더에서 제목이 "비공개 일정"으로 바뀌고 일정 번호(id)도
    // 비어 있어요(null). 주인 자신에게는 진짜 제목과 번호가 보여요.
    // [왜 이 테스트가 있나요] 번호가 새면 팀원이 그 번호로 남의 일정을 건드려 볼 수 있기 때문이에요 (D12).
    // [따라가 보기]
    // 1) 두 사람(주인, 팀원)이 가입하고, 주인이 팀을 만들고, 팀원이 초대 코드로 들어와요.
    // 2) 주인이 "면접" 일정을 나만 보기(privateToMe)로 만들어요.
    // 3) 팀원이 2030년 7월 팀 캘린더를 보면 제목은 "비공개 일정", id 는 null 이에요.
    // 4) 주인이 같은 캘린더를 보면 제목은 "면접", id 는 숫자예요.
    @Test
    void aTeammatesPrivateScheduleHasNoId() throws Exception {
        // 주인과 팀원, 두 사람의 가짜 손님을 만들어요.
        MockHttpSession owner = TestAccounts.surveyed(mvc, "visible-d12-o@example.com", "주인", "STUDENT", "TEAM");
        MockHttpSession mate = TestAccounts.surveyed(mvc, "visible-d12-m@example.com", "팀원", "STUDENT", "TEAM");
        // 주인이 팀을 만들고, 돌아온 응답(JSON 글자)에서 초대 코드(inviteCode)를 꺼내요.
        String team = postJson(owner, "/api/teams", "{\"name\":\"번호 팀\"}").andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(team, "$.team.inviteCode");
        // 팀원이 그 초대 코드로 팀에 들어와요(/api/teams/join). 200 이어야 해요.
        postJson(mate, "/api/teams/join", "{\"inviteCode\":\"" + code + "\"}").andExpect(status().isOk());
        // 주인이 나만 보기 일정을 하나 만들어요. 201 이어야 해요.
        postJson(owner, "/api/schedules", "{\"date\":\"2030-07-07\",\"startTime\":\"14:00\",\"title\":\"면접\",\"privateToMe\":true}")
                .andExpect(status().isCreated());

        // 팀원이 팀 캘린더(GET /api/teams/calendar, 2030년 7월)를 봐요. 첫 번째 팀원 칸의 첫 일정이
        // 제목은 "비공개 일정"이고 id 는 비어 있어야(nullValue) 해요.
        mvc.perform(get("/api/teams/calendar").param("month", "2030-07").session(mate))
                .andExpect(jsonPath("$.members[0].schedules[0].title").value("비공개 일정"))
                .andExpect(jsonPath("$.members[0].schedules[0].id").value(org.hamcrest.Matchers.nullValue()));
        // 주인이 같은 캘린더를 보면 자기 일정이라 진짜 제목 "면접"과 숫자 id 가 보여요.
        mvc.perform(get("/api/teams/calendar").param("month", "2030-07").session(owner))
                .andExpect(jsonPath("$.members[0].schedules[0].title").value("면접"))
                .andExpect(jsonPath("$.members[0].schedules[0].id").isNumber());
    }

}

// ====================================================================================
// 이 파일 한눈에 보기: TeamApiTests.java
// ====================================================================================
// [한마디로]
// "팀" 기능(팀 만들기, 초대 코드로 들어가기, 팀 캘린더 보기, 나가기)이 약속대로 움직이는지
// 자동으로 확인하는 테스트 모음이에요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [왜 필요한가요]
// 팀 기능은 "한 사람은 한 팀만", "남의 일정은 가려서 보여 주기", "두 사람이 동시에 나가도
// 장부가 꼬이지 않기" 같은 까다로운 약속이 많아요. 코드를 고치다 약속이 깨져도 사람이 매번
// 눌러 보지 않고 바로 알 수 있게 해 줘요.
//
// [이 파일이 확인하는 것]
// - 팀을 만들고, 초대 코드로 들어가고, 팀 캘린더를 보고, 나가는 한 바퀴가 이어지는지
// - 한 사람이 팀을 둘 이상 가질 수 없는지, 팀 밖 사람에게는 팀 캘린더가 안 보이는지
// - 옛 화면에서 보낸 "나가기"가 새 팀을 건드리지 않는지
// - 마지막 팀원이 나가는 순간 누가 들어오거나, 마지막 두 명이 동시에 나가도 장부가 안 꼬이는지
// - "나만 보기" 일정과, 그달에 쓰지 않은 라벨이 팀원에게 새어 나가지 않는지
// - 잘못된 입력(빈 이름, 21자 이름, 빈 코드, 없는 코드)을 막는지
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → 팀 주소를 맡은 TeamController, 팀 규칙을 맡은 TeamService
// (둘 다 src/main/java 의 team 폴더), 계정 준비 도구 TestAccounts 와 동시 실행 도구 Together
// (src/test/java 의 support 폴더)
//
// [이 파일에 나오는 낯선 말]
// - 초대 코드: 팀마다 하나씩 붙는 6글자 코드예요. 이 코드를 알면 그 팀에 들어갈 수 있어요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
//   테스트에서는 가짜 손님 한 명이 곧 세션 하나예요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - andExpect(...), assertThat(...): "결과가 이래야 한다"고 확인하는 줄이에요.
//   다르면 테스트가 실패(빨간색)해요.
// - jsonPath(...): 응답 JSON 안에서 원하는 칸을 골라 값을 확인하는 도구예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일이 속한 폴더(패키지)예요. 팀 기능의 테스트를 모아 둔 곳이에요.
package com.planner.team;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - HEADER: 요청에 붙이는 "화면에서 보낸 요청이에요" 표시의 이름(X-Requested-With)이에요.
// - get, post, put: MockMvc 로 보낼 가짜 요청의 종류(보여 주세요, 처리해 주세요, 고쳐 주세요)예요.
// - jsonPath, status: 응답의 JSON 칸과 상태 코드를 확인하는 도구예요.
// - Matchers: "비어 있다(null)", "비어 있지 않다" 같은 조건을 말해 주는 도구예요.
// - JsonPath: 글자로 된 JSON 에서 값 하나를 꺼내는 도구예요.
// - TestAccounts: 가입, 로그인, 설문까지 마친 가짜 손님을 만들어 주는 우리 도구예요.
// - Together: 여러 일을 정말로 동시에 출발시켜 주는 우리 도구예요.
import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

// 아래 세 개의 @ 이름표(어노테이션)는 "테스트용 가게를 이렇게 차려 달라"는 주문이에요.
// - @SpringBootTest: 테스트할 때 스프링(서버 뼈대)을 통째로 켜 달라는 뜻이에요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 뜻이에요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 테스트가 끝나면 사라지는 임시 DB(H2)를 쓰라는 뜻이에요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class TeamApiTests {

    // 가짜 요청을 보내는 도구예요. @Autowired 는 "스프링이 만들어 둔 것을 여기 넣어 달라"는 표시예요.
    @Autowired
    private MockMvc mvc;

    // 팀 표(장부)에서 꺼내고 넣는 창고 담당이에요. 테스트가 장부를 직접 들여다볼 때 써요.
    @Autowired
    private TeamRepository teamRepository;

    // 누가 어느 팀에 들어가 있는지 적힌 장부의 창고 담당이에요.
    @Autowired
    private TeamMemberRepository teamMemberRepository;

    // 팀 규칙을 처리하는 주방이에요. 주소를 거치지 않고 직접 불러서 "동시에 실행"을 시험할 때 써요.
    @Autowired
    private TeamService teamService;

    // ------------------------------------------------------------------------------
    // createTeam: 팀 만들기 도우미
    // ------------------------------------------------------------------------------
    // [하는 일] 주어진 손님(세션)이 이름을 붙여 팀을 만들고, 새 팀의 초대 코드를 돌려줘요.
    // [언제 불리나요] 팀이 이미 있어야 하는 테스트의 준비 단계에서요.
    // [받는 것] session = 팀을 만들 손님, name = 팀 이름
    // [돌려주는 것] 6글자 초대 코드
    private String createTeam(MockHttpSession session, String name) throws Exception {
        // 팀 만들기 요청(POST /api/teams)을 보내요. 이 손님의 세션을 달아서 "누가 보낸 요청인지" 알려요.
        // header(HEADER, "fetch") 는 화면에서 보낸 요청이라는 표시예요. 서버가 이 표시가 없는 요청을
        // 막기 때문에 쓰기 요청마다 붙여요. 이름은 JSON 으로 적어서 보내요.
        // (문법) \" 는 "큰따옴표 글자 하나"라는 뜻이에요.
        String body = mvc.perform(post("/api/teams").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\"}"))
                // 201(새로 만들었어요)이 아니면 여기서 테스트가 실패해요.
                .andExpect(status().isCreated())
                // 응답 내용을 글자로 받아 둬요.
                .andReturn().getResponse().getContentAsString();
        // 응답 JSON 의 team 안에 있는 inviteCode 칸을 꺼내서 돌려줘요.
        return JsonPath.read(body, "$.team.inviteCode");
    }

    // ------------------------------------------------------------------------------
    // teamIdOf: 초대 코드로 팀 번호 알아내기 도우미
    // ------------------------------------------------------------------------------
    // [하는 일] 초대 코드로 DB 장부에서 팀을 찾아 그 팀의 기본 키(id, 겹치지 않는 번호)를 돌려줘요.
    // [언제 불리나요] 나가기 요청처럼 팀 번호가 필요한 테스트에서요.
    private long teamIdOf(String inviteCode) {
        // orElseThrow() 는 "찾은 팀이 없으면 테스트를 바로 실패시킨다"는 뜻이에요.
        return teamRepository.findByInviteCode(inviteCode).orElseThrow().getId();
    }

    // ------------------------------------------------------------------------------
    // userIdOf: 손님의 회원 번호 알아내기 도우미
    // ------------------------------------------------------------------------------
    // [하는 일] 이 손님이 누구인지(회원 번호)를 "내 정보 보기" 주소로 물어서 돌려줘요.
    // [언제 불리나요] TeamService 를 직접 부를 때처럼 회원 번호가 필요한 테스트에서요.
    private long userIdOf(MockHttpSession session) throws Exception {
        // GET /api/auth/me 는 지금 로그인한 사람의 정보를 알려 주는 주소예요.
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        // JSON 의 id 칸은 숫자예요. 크기가 다른 숫자 종류일 수 있어서 Number 로 받고 long 으로 바꿔요.
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // leave: 나가기 도우미
    // ------------------------------------------------------------------------------
    // [하는 일] 화면이 보고 있던 팀 번호와 함께 "팀에서 나가기" 요청(POST /api/teams/leave)을 보내요.
    // [언제 불리나요] 나가기를 시험하는 테스트에서요. 결과 상자를 그대로 돌려줘서, 부른 쪽이
    // 상태 코드를 직접 확인해요.
    // 팀 번호를 함께 보내는 이유는, 화면에 떠 있던 팀과 지금 내 팀이 다르면 서버가 막아야 하기 때문이에요.
    private org.springframework.test.web.servlet.ResultActions leave(MockHttpSession session, long teamId)
            throws Exception {
        return mvc.perform(post("/api/teams/leave").session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content("{\"teamId\":" + teamId + "}"));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 팀 만들기, 들어가기, 팀 캘린더 보기, 나가기 한 바퀴
    // ------------------------------------------------------------------------------
    // [지키는 약속] 팀장이 팀을 만들고 팀원이 초대 코드로 들어오면 서로의 일정이 팀 캘린더에 보이고,
    // 나가면 팀 캘린더가 닫히며, 마지막 사람이 나가면 팀이 사라져요.
    // [왜 이 테스트가 있나요] 팀 기능의 가장 기본 흐름이에요. 이 한 바퀴가 깨지면 팀 기능이 통째로 못 써요.
    // [따라가 보기]
    // 1) 팀장과 팀원 두 손님을 만들고, 처음엔 팀이 없는지 확인해요.
    // 2) 팀장이 팀을 만들고, 팀원이 (소문자와 빈칸이 섞인) 코드로 들어와요.
    // 3) 팀원이 날짜 라벨과 일정을 넣고, 팀장이 팀 캘린더에서 그것을 봐요.
    // 4) 팀원이 나가고, 팀장도 나가면 코드로 더는 들어갈 수 없어요.
    @Test
    void createJoinSeeCalendarAndLeave() throws Exception {
        // 준비. 가입, 로그인, 설문까지 마친 가짜 손님 두 명을 만들어요. 마지막 두 값은 설문 답이에요.
        MockHttpSession leader = TestAccounts.surveyed(mvc, "team-leader@example.com", "팀장", "SHIFT_WORKER", "TEAM");
        MockHttpSession member = TestAccounts.surveyed(mvc, "team-member@example.com", "팀원", "STUDENT", "TEAM");

        // 처음에는 팀이 없다.
        // 내 팀 보기(GET /api/teams/me)를 보내요. 200(잘 됐어요)이고, team 칸이 비어 있어야 해요.
        // nullValue() 는 "비어 있음(null)이어야 한다"는 조건이에요.
        mvc.perform(get("/api/teams/me").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.team").value(Matchers.nullValue()));

        // 팀장이 팀을 만들고 초대 코드를 받아요.
        String code = createTeam(leader, "우리 팀");
        // 코드는 헷갈리는 글자(I, O, 0, 1)를 뺀 대문자와 숫자 6글자예요. matches 는 이 모양과 맞는지 봐요.
        org.assertj.core.api.Assertions.assertThat(code).matches("[A-HJ-NP-Z2-9]{6}");

        // 소문자와 빈칸이 섞여도 같은 코드로 본다.
        // 코드를 소문자로 바꾸고 앞뒤에 빈칸을 붙여 보내요. 서버가 다듬어서 같은 코드로 읽어야 해요.
        // 들어간 뒤의 팀에는 팀 이름과 팀원 둘이 만든 순서대로(팀장, 팀원) 보여야 해요.
        mvc.perform(post("/api/teams/join").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"inviteCode\":\" " + code.toLowerCase() + " \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.team.name").value("우리 팀"))
                // 팀 이름과 팀원 수를 확인해요. 팀원은 들어온 순서대로 팀장, 팀원이에요.
                .andExpect(jsonPath("$.team.members.length()").value(2))
                .andExpect(jsonPath("$.team.members[0].nickname").value("팀장"))
                .andExpect(jsonPath("$.team.members[1].nickname").value("팀원"));

        // 팀원이 날짜 라벨을 붙이면 팀장의 팀 캘린더에 보인다.
        // 1단계. 팀원의 12월 캘린더에서 첫 번째 라벨의 번호를 알아내요.
        String memberCal = mvc.perform(get("/api/calendar").param("month", "2026-12").session(member))
                .andReturn().getResponse().getContentAsString();
        long memberLabel = ((Number) JsonPath.read(memberCal, "$.labels[0].id")).longValue();
        // 2단계. 12월 15일에 그 라벨을 붙여요. previousLabelId 0 은 "화면이 본 그 날짜엔 라벨이 없었다"는 뜻이에요.
        mvc.perform(put("/api/day-labels/2026-12-15").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"labelId\":" + memberLabel + ",\"previousLabelId\":0}"))
                .andExpect(status().isOk());
        // 3단계. 같은 날 오후 1시 일정을 하나 만들어요.
        mvc.perform(post("/api/schedules").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-15\",\"startTime\":\"13:00\",\"title\":\"조별 과제\"}"))
                .andExpect(status().isCreated());

        // 팀장이 팀 캘린더(GET /api/teams/calendar)를 12월로 열어요.
        // $.members[1] 은 "팀원 목록의 둘째 사람"이에요. 목록은 0번부터 세서 팀원이 1번이에요.
        mvc.perform(get("/api/teams/calendar").param("month", "2026-12").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.teamId").value(teamIdOf(code)))
                // 팀원이 붙인 라벨 이름, 날짜, 일정 제목이 팀장 화면에 그대로 와야 해요.
                .andExpect(jsonPath("$.teamName").value("우리 팀"))
                .andExpect(jsonPath("$.members.length()").value(2))
                .andExpect(jsonPath("$.members[1].nickname").value("팀원"))
                // 아래 두 줄은 팀장 자신의 라벨 목록과 팀원의 라벨 목록 길이를 확인해요.
                .andExpect(jsonPath("$.members[1].labels[0].name").value("수업"))
                .andExpect(jsonPath("$.members[1].dayLabels[0].date").value("2026-12-15"))
                .andExpect(jsonPath("$.members[1].schedules[0].title").value("조별 과제"))
                // 팀장은 이달 날짜에 라벨을 붙이지 않았으므로 라벨 이름이 하나도 가지 않는다 (그달에 쓴 라벨만 보낸다)
                .andExpect(jsonPath("$.members[0].labels.length()").value(0))
                .andExpect(jsonPath("$.members[1].labels.length()").value(1));

        // 팀원이 나가면 팀장만 남고, 나간 사람은 팀 캘린더를 볼 수 없다.
        // 나가기는 성공하면 204(잘 됐고 돌려줄 내용은 없어요)를 줘요.
        long teamId = teamIdOf(code);
        leave(member, teamId).andExpect(status().isNoContent());
        // 팀장이 다시 내 팀을 보면 팀원이 한 명(팀장 자신)만 남아 있어요.
        mvc.perform(get("/api/teams/me").session(leader))
                .andExpect(jsonPath("$.team.members.length()").value(1));
        // 나간 팀원이 팀 캘린더를 열면 404(그런 것이 없어요)예요. 이제 팀이 없는 사람이니까요.
        mvc.perform(get("/api/teams/calendar").param("month", "2026-12").session(member))
                .andExpect(status().isNotFound());

        // 마지막 한 명이 나가면 팀이 사라지고 코드로도 못 들어간다.
        // 팀장도 나가요. 팀원이 0명이 되면 서버가 팀 자체를 지워요.
        leave(leader, teamId).andExpect(status().isNoContent());
        // 같은 코드로 다시 들어가 보면, 팀이 없으니 404 가 나와야 해요.
        mvc.perform(post("/api/teams/join").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                .andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 한 사람은 팀 하나에만 들어갈 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이미 팀이 있는 사람이 팀을 또 만들거나 다른 팀에 들어가려 하면 409 로 막혀요.
    // [왜 이 테스트가 있나요] 이 약속이 깨지면 한 사람이 팀 여러 개에 걸쳐 장부가 꼬여요.
    // [따라가 보기] 1) 가와 나가 각자 팀을 만들어요. 2) 가가 팀을 또 만들어 봐요. 3) 가가 나의 팀
    // 코드로 들어가 봐요. 둘 다 409(이미 있는 것과 부딪혀요)여야 해요.
    @Test
    void onePersonOneTeam() throws Exception {
        MockHttpSession a = TestAccounts.surveyed(mvc, "team-one-a@example.com", "가", "STUDENT", "TEAM");
        // 가와 나가 각자 팀을 하나씩 만들어요. 나의 초대 코드는 아래에서 써요.
        MockHttpSession b = TestAccounts.surveyed(mvc, "team-one-b@example.com", "나", "STUDENT", "TEAM");
        createTeam(a, "가팀");
        String codeB = createTeam(b, "나팀");

        // 이미 팀이 있는 가가 팀을 또 만들어 봐요.
        mvc.perform(post("/api/teams").session(a).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"또\"}"))
                .andExpect(status().isConflict());
        // 가가 나의 팀 코드로 들어가 봐요. 위와 같은 이유로 막혀야 해요.
        mvc.perform(post("/api/teams/join").session(a).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + codeB + "\"}"))
                .andExpect(status().isConflict());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 팀 밖 사람은 팀을 볼 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 팀에 들어가 있지 않은 사람은 다른 팀의 캘린더를 열 수 없고(404), 내 팀 보기에서도
    // 팀이 없는 것으로 나와요.
    // [왜 이 테스트가 있나요] 이 약속이 깨지면 남의 팀 일정이 밖으로 새어요.
    // [따라가 보기] 1) 안쪽 사람이 팀을 만들어요. 2) 밖의 사람이 팀 캘린더와 내 팀을 열어 봐요.
    @Test
    void outsiderCannotSeeTeam() throws Exception {
        MockHttpSession insider = TestAccounts.surveyed(mvc, "team-in@example.com", "안", "STUDENT", "TEAM");
        MockHttpSession outsider = TestAccounts.surveyed(mvc, "team-out@example.com", "밖", "STUDENT", "SOLO");
        createTeam(insider, "비밀 팀");

        // 밖의 사람이 팀 캘린더를 열면 404 예요. 팀이 없는 사람에게는 보여 줄 캘린더가 없어요.
        mvc.perform(get("/api/teams/calendar").param("month", "2026-12").session(outsider))
                .andExpect(status().isNotFound());
        // 내 팀 보기에서도 team 칸이 비어 있어요.
        mvc.perform(get("/api/teams/me").session(outsider))
                .andExpect(jsonPath("$.team").value(Matchers.nullValue()));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 지워진 팀에 남은 팀원 줄은 "팀 없음"으로 본다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 팀은 지워졌는데 "누가 그 팀에 있다"는 줄만 장부에 남아 있어도, 그 사람은 팀이 없는
    // 사람으로 취급되고, 남은 줄은 치워져서 새 팀을 다시 만들 수 있어요.
    // [왜 이 테스트가 있나요] 이 약속이 깨지면 팀이 사라진 사람이 "이미 팀이 있다"는 오류에 갇혀요.
    // [따라가 보기] 1) 팀을 만들어요. 2) 팀만 지우고 팀원 줄은 남겨요. 3) 내 팀 보기와 팀 캘린더가
    // "팀 없음"으로 답해요. 4) 새 팀을 만들 수 있어요.
    @Test
    void membershipOfDeletedTeamCountsAsNoTeam() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "team-orphan@example.com", "고아", "STUDENT", "TEAM");
        String code = createTeam(session, "사라질 팀");

        // 마지막 팀원이 나가며 팀이 지워지는 순간에 누가 들어온 것처럼, 팀원 줄만 남기고 팀을 지운다.
        // 서버를 거치지 않고 창고 담당을 직접 불러, 팀 한 줄만 장부에서 지워요.
        teamRepository.delete(teamRepository.findByInviteCode(code).orElseThrow());

        // 팀이 없는데도 오류가 나지 않고, 200 과 "team 이 비어 있음"으로 답해야 해요.
        mvc.perform(get("/api/teams/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.team").value(Matchers.nullValue()));
        // 팀 캘린더는 404(그런 것이 없어요)예요.
        mvc.perform(get("/api/teams/calendar").param("month", "2026-12").session(session))
                .andExpect(status().isNotFound());
        // 남은 줄이 지워졌으므로 새 팀을 다시 만들 수 있다.
        createTeam(session, "새 팀");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 옛 화면에서 보낸 나가기는 새 팀을 건드리지 않는다
    // ------------------------------------------------------------------------------
    // Codex 재현 2번: 화면 1에 X팀을 열어 둔 채, 다른 화면에서 X팀을 나가고 Y팀을 새로 만든 뒤,
    // 화면 1에서 "팀에서 나가기"를 누르면 Y팀에서 나가지고(마지막 1명이라) Y팀이 지워졌다.
    // [지키는 약속] 화면이 알고 있던 팀 번호와 지금 내 팀이 다르면, 서버는 나가기를 409 로 거절하고
    // 지금 팀은 그대로 둬요. 팀 번호 없이 온 나가기는 400 으로 막아요.
    // [왜 이 테스트가 있나요] 옛 화면의 버튼 하나로 엉뚱한 팀이 지워졌던 실수가 다시 생기지 않게요.
    // [따라가 보기] 1) X팀을 만들어요. 2) X팀을 나가고 Y팀을 만들어요. 3) X팀 번호로 나가기를 또
    // 보내면 409 예요. 4) Y팀은 그대로고, 친구도 Y팀에 들어갈 수 있어요. 5) 번호 없는 나가기는 400 예요.
    @Test
    void leavingFromAnOldScreenDoesNotTouchTheNewTeam() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "team-stale@example.com", "옛화면", "STUDENT", "TEAM");
        long teamX = teamIdOf(createTeam(me, "X팀"));

        // 다른 화면: X팀을 나가고 Y팀을 만든다.
        leave(me, teamX).andExpect(status().isNoContent());
        String codeY = createTeam(me, "Y팀");

        // 화면 1(아직 X팀을 보여 줌)의 나가기 → 409, Y팀은 그대로.
        // 409(이미 있는 것과 부딪혀요)와 함께, 다시 확인해 달라는 문장이 돌아와야 해요.
        leave(me, teamX)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("팀 정보가 바뀌었습니다. 다시 확인해 주세요."));
        // 내 팀은 여전히 Y팀이에요.
        mvc.perform(get("/api/teams/me").session(me))
                .andExpect(jsonPath("$.team.name").value("Y팀"));
        // 친구가 Y팀 코드로 들어와요. Y팀이 지워지지 않았다는 증거이고, 아래에서 팀원 수 2를 확인하는 준비예요.
        MockHttpSession friend = TestAccounts.surveyed(mvc, "team-stale-friend@example.com", "친구", "STUDENT", "TEAM");
        mvc.perform(post("/api/teams/join").session(friend).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + codeY + "\"}"))
                .andExpect(status().isOk());

        // 팀 번호 없이 보낸 나가기(예전 화면)는 400, 아무것도 바뀌지 않는다.
        // 요청에 내용(body)을 아예 싣지 않고 보내요. 400(보낸 내용이 잘못됐어요)이어야 해요.
        mvc.perform(post("/api/teams/leave").session(me).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        // 그래도 Y팀에는 나와 친구, 두 사람이 그대로 남아 있어요.
        mvc.perform(get("/api/teams/me").session(me))
                .andExpect(jsonPath("$.team.members.length()").value(2));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 마지막 팀원이 나가는 순간 누가 들어와도 장부가 꼬이지 않는다
    // ------------------------------------------------------------------------------
    // Codex 10번: 마지막 팀원이 나가는 순간에 누가 들어오면, 지워진 팀에 들어간 줄이 남거나 팀원 없는
    // 팀이 남을 수 있었다.
    // 들어가기·나가기가 둘 다 팀 줄을 먼저 잠그므로 차례로 처리된다: 어느 쪽이 먼저든
    // "팀이 있으면 팀원이 있다"가 지켜진다.
    // [지키는 약속] 나가기와 들어가기가 동시에 와도, 결과는 둘 중 하나로만 끝나요. 들어가기가 먼저면
    // 팀이 남고 새 사람이 팀원 한 명이에요. 나가기가 먼저면 팀이 지워지고 새 사람의 줄도 없어요.
    // [왜 이 테스트가 있나요] 타이밍이 나쁠 때만 생기는 실수라서 한 번으로는 못 잡아요. 그래서 15번
    // 되풀이해요. 팀원 없는 팀이나 주인 없는 줄이 장부에 남는 실수를 막아요.
    // [따라가 보기] 1) 마지막 사람과 들어올 사람을 만들고 팀을 만들어요. 2) 나가기와 들어가기를
    // 동시에 출발시켜요. 3) 장부를 보고 둘 중 어느 쪽 결과와도 맞는지 확인해요.
    @Test
    void lastMemberLeavingWhileSomeoneJoinsLeavesNoBrokenRows() throws Exception {
        // (문법) for 는 같은 일을 정해진 횟수만큼 되풀이해요. round 가 0부터 14까지 15번 돌아요.
        for (int round = 0; round < 15; round++) {
            // 매번 새 계정이 필요해서 이메일과 닉네임에 round 번호를 붙여 서로 겹치지 않게 해요.
            MockHttpSession last = TestAccounts.surveyed(mvc, "team-race-l" + round + "@example.com", "마지막" + round,
                    "STUDENT", "TEAM");
            MockHttpSession joiner = TestAccounts.surveyed(mvc, "team-race-j" + round + "@example.com", "새로" + round,
                    "STUDENT", "TEAM");
            // 서비스를 직접 부르려면 회원 번호와 팀 번호가 필요해서 미리 알아 둬요.
            long lastId = userIdOf(last);
            long joinerId = userIdOf(joiner);
            String code = createTeam(last, "경합" + round);
            long teamId = teamIdOf(code);

            // 두 일을 동시에 출발시켜요. Together.run 은 일들을 같은 순간에 시작해 주는 도구예요.
            // (문법) () -> { ... } 는 이름 없이 짧게 쓴 메서드(람다)예요. 첫째는 나가기, 둘째는 들어가기예요.
            // 나가기는 돌려줄 값이 없어서 null 을 돌려주는 모양으로 맞춰요.
            Together.run(List.of(
                    () -> {
                        teamService.leave(lastId, teamId);
                        return null;
                    },
                    () -> teamService.join(joinerId, code)));

            // 장부에서 새 사람의 팀원 줄을 찾아봐요. Optional 은 "있을 수도 없을 수도 있는 상자"예요.
            Optional<TeamMember> joined = teamMemberRepository.findByUserId(joinerId);
            // 팀이 아직 장부에 있는지로 어느 쪽이 먼저였는지 알 수 있어요.
            if (teamRepository.existsById(teamId)) {
                // 들어가기가 먼저: 팀은 남고 새 사람이 팀원이다.
                assertThat(joined).isPresent();
                assertThat(joined.get().getTeamId()).isEqualTo(teamId);
                assertThat(teamMemberRepository.countByTeamId(teamId)).isEqualTo(1);
            } else {
                // 나가기가 먼저: 팀이 지워졌고, 들어가기는 "초대 코드를 찾을 수 없습니다"로 끝나서 줄이 없다.
                assertThat(joined).isEmpty();
            }
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 마지막 두 명이 동시에 나가도 팀이 지워진다
    // ------------------------------------------------------------------------------
    // Codex 10번: 마지막 두 사람이 동시에 나가면 서로 상대가 아직 남은 것으로 보고 팀을 지우지 않아,
    // 팀원 0명인 팀이 남았다.
    // [지키는 약속] 둘이 동시에 나가면 둘 다 잘 나가고, 팀은 지워지고, 팀원 줄도 0개예요.
    // [왜 이 테스트가 있나요] 팀원이 0명인 유령 팀이 장부에 쌓이는 실수를 막아요. 타이밍 문제라서
    // 15번 되풀이해요.
    // [따라가 보기] 1) 두 사람이 팀에 모여요. 2) 둘의 나가기를 동시에 출발시켜요. 3) 둘 다 "ok" 이고
    // 팀이 없으며 팀원 수가 0인지 확인해요.
    @Test
    void lastTwoMembersLeavingAtOnceDeleteTheTeam() throws Exception {
        for (int round = 0; round < 15; round++) {
            // 두 손님과 팀을 만들어요. 회원 번호와 팀 번호는 서비스를 직접 부르려고 알아 둬요.
            MockHttpSession a = TestAccounts.surveyed(mvc, "team-two-a" + round + "@example.com", "가" + round,
                    "STUDENT", "TEAM");
            MockHttpSession b = TestAccounts.surveyed(mvc, "team-two-b" + round + "@example.com", "나" + round,
                    "STUDENT", "TEAM");
            // 회원 번호와 팀 번호는 서비스를 직접 부르려고 미리 알아 둬요.
            long aId = userIdOf(a);
            long bId = userIdOf(b);
            String code = createTeam(a, "둘" + round);
            long teamId = teamIdOf(code);
            // 나도 같은 팀에 들어오게 해서 팀원을 둘로 만들어요. 이번엔 서비스를 직접 불러요.
            teamService.join(bId, code);

            // 두 사람의 나가기를 동시에 출발시켜요. 일이 잘 끝나면 "ok" 를, 문제가 생기면 예외(문제 신호)를
            // 결과 목록에 담아 돌려줘요.
            List<Object> results = Together.run(List.of(
                    () -> {
                        teamService.leave(aId, teamId);
                        return "ok";
                    },
                    () -> {
                        // 둘째 일: 나도 같은 방식으로 나가요.
                        teamService.leave(bId, teamId);
                        return "ok";
                    }));

            // 둘 다 "ok" 여야 해요. containsExactly 는 "이 값들이 이 순서로 딱 이만큼"이라는 조건이에요.
            assertThat(results).containsExactly("ok", "ok");
            // 팀은 장부에서 지워졌고, 그 팀에 속한 팀원 줄도 하나도 없어야 해요.
            assertThat(teamRepository.existsById(teamId)).isFalse();
            assertThat(teamMemberRepository.countByTeamId(teamId)).isZero();
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: "나만 보기" 일정은 팀원에게 바쁜 시간으로만 보인다
    // ------------------------------------------------------------------------------
    // 21번 (사용자에게 알린 기본값): 팀원은 내 라벨과 일정(제목·시간)을 본다. 팀에 들어가기 전에 넣은
    // 일정도 보인다.
    // "나만 보기" 일정은 팀원에게 제목 대신 "비공개 일정"과 시간만 보이고, 알림 설정은 팀 캘린더에
    // 아예 실리지 않는다.
    // [지키는 약속] 공개 일정은 제목이 보이고, 나만 보기 일정은 제목과 일정 번호가 가려진 채 시간만
    // 보여요. 알림(remindMinutes) 정보는 아예 가지 않아요. 단, 일정 주인 본인은 자기 제목을 봐요.
    // [왜 이 테스트가 있나요] 병원 진료 같은 사적인 일정이 팀원에게 새면 안 돼요. TeamScheduleResponse
    // 의 from 메서드가 이 가리기를 맡아요.
    // [따라가 보기] 1) 멤버가 팀에 들어가기 전 일정을 하나, 들어간 뒤 나만 보기 일정을 하나 넣어요.
    // 2) 리더가 팀 캘린더를 열면 첫째는 제목이, 둘째는 "비공개 일정"과 시간만 보여요.
    // 3) 멤버 본인이 열면 둘째 일정의 제목이 보여요.
    @Test
    void teammatesSeePrivateSchedulesOnlyAsBusyTime() throws Exception {
        MockHttpSession leader = TestAccounts.surveyed(mvc, "team-priv-l@example.com", "리더", "STUDENT", "TEAM");
        MockHttpSession member = TestAccounts.surveyed(mvc, "team-priv-m@example.com", "멤버", "STUDENT", "TEAM");
        String code = createTeam(leader, "공유 범위");

        // 팀에 들어가기 전에 넣은 일정 (공유).
        mvc.perform(post("/api/schedules").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-12-16\",\"startTime\":\"08:00\",\"title\":\"가입 전 일정\"}"))
                .andExpect(status().isCreated());
        // 멤버가 초대 코드로 팀에 들어와요.
        mvc.perform(post("/api/teams/join").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                .andExpect(status().isOk());
        // 들어온 뒤 "나만 보기"(privateToMe) 일정을 넣어요. 30분 전 알림(remindMinutes)도 함께 걸어요.
        // 두 줄에 걸친 JSON 글자는 + 로 이어 붙인 것이에요.
        mvc.perform(post("/api/schedules").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-12-16\",\"startTime\":\"10:00\",\"endTime\":\"11:00\","
                                + "\"title\":\"병원 진료\",\"remindMinutes\":30,\"privateToMe\":true}"))
                .andExpect(status().isCreated());

        // 리더가 보는 팀 캘린더를 받아 두고, 아래에서 응답 글자 전체도 한 번 더 살펴봐요.
        // schedules[0] 은 먼저 시작하는 일정(8시), schedules[1] 은 나만 보기 일정(10시)이에요.
        String leaderView = mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[1].nickname").value("멤버"))
                // 가려진 일정의 제목은 "비공개 일정"이에요.
                .andExpect(jsonPath("$.members[1].schedules[0].title").value("가입 전 일정"))
                .andExpect(jsonPath("$.members[1].schedules[0].privateToMe").value(false))
                .andExpect(jsonPath("$.members[1].schedules[1].title").value("비공개 일정"))
                // 가려진 일정은 일정 번호도 오지 않는다 (번호로 같은 일정을 뒤쫓을 수 없게, 독립 리뷰 D12 a)
                .andExpect(jsonPath("$.members[1].schedules[1].id").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.members[1].schedules[0].id").value(Matchers.notNullValue()))
                .andExpect(jsonPath("$.members[1].schedules[1].startTime").value("10:00"))
                // 가려진 일정에서도 시간과 나만 보기 표시는 그대로 와야 해요.
                .andExpect(jsonPath("$.members[1].schedules[1].endTime").value("11:00"))
                .andExpect(jsonPath("$.members[1].schedules[1].privateToMe").value(true))
                .andReturn().getResponse().getContentAsString();
        // 응답 글자 전체에 진짜 제목("병원 진료")과 알림 설정(remindMinutes)이 없어야 해요.
        assertThat(leaderView).doesNotContain("병원 진료").doesNotContain("remindMinutes");

        // 자기 일정은 팀 캘린더에서도 제목이 보인다.
        // 이번엔 일정 주인인 멤버가 같은 팀 캘린더를 열어요. 본인에게는 가리지 않아요.
        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(member))
                .andExpect(jsonPath("$.members[1].schedules[1].title").value("병원 진료"))
                .andExpect(jsonPath("$.members[1].schedules[1].privateToMe").value(true));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 팀원에게는 그달에 실제로 쓴 라벨만 간다
    // ------------------------------------------------------------------------------
    // 팀 캘린더에는 그달 날짜에 실제로 붙인 라벨만 실린다. 아직 아무 날짜에도 붙이지 않은 라벨
    // (예: 다음 달을 위해 만든 "정신과")이나 다른 달에만 쓴 라벨의 이름은 팀원에게 가지 않는다
    // (독립 리뷰 D12 b, Codex 3차 1번).
    // [지키는 약속] 팀 캘린더의 라벨 목록은 그 달 날짜에 붙인 라벨만 담아요. 여러 날짜에 같은 라벨을
    // 붙여도 한 번만 실리고, 아무 라벨도 안 붙인 달은 빈 목록이에요.
    // [왜 이 테스트가 있나요] 개인적인 라벨 이름이 아직 쓰지도 않았는데 팀원에게 보이면 안 돼요.
    // [따라가 보기] 1) 멤버가 새 라벨 "정신과"를 만들되 안 붙여요. 2) 기본 라벨 둘을 11월과 12월에
    // 나눠 붙여요. 3) 12월, 11월, 라벨을 안 붙인 2031년 1월의 팀 캘린더를 차례로 열어 확인해요.
    @Test
    void teammatesGetOnlyTheLabelsUsedThatMonth() throws Exception {
        MockHttpSession leader = TestAccounts.surveyed(mvc, "team-lab-l@example.com", "리더", "STUDENT", "TEAM");
        MockHttpSession member = TestAccounts.surveyed(mvc, "team-lab-m@example.com", "멤버", "STUDENT", "TEAM");
        // 팀장은 이미 팀에 있고, 멤버가 초대 코드로 들어와요.
        String code = createTeam(leader, "라벨 범위");
        mvc.perform(post("/api/teams/join").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                .andExpect(status().isOk());

        // 멤버가 새 라벨 "정신과"를 만들고 아무 날짜에도 붙이지 않는다.
        mvc.perform(post("/api/labels").session(member).headers(settingsHeaders(mvc, member)).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"정신과\",\"color\":\"blue\"}"))
                .andExpect(status().isCreated());
        // 멤버의 기본 라벨 두 개: 첫째는 11월에만, 둘째는 12월에만 붙인다.
        // 먼저 멤버의 캘린더에서 라벨 두 개의 번호와 첫째 라벨의 이름을 읽어 둬요.
        String memberCal = mvc.perform(get("/api/calendar").param("month", "2030-12").session(member))
                .andReturn().getResponse().getContentAsString();
        long november = ((Number) JsonPath.read(memberCal, "$.labels[0].id")).longValue();
        long december = ((Number) JsonPath.read(memberCal, "$.labels[1].id")).longValue();
        String novemberName = JsonPath.read(memberCal, "$.labels[0].name");
        // previousLabelId 0 = 화면이 본 그 날짜에는 라벨이 없었다.
        // 11월 20일에는 첫째 라벨(november)을 붙여요.
        mvc.perform(put("/api/day-labels/2030-11-20").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"labelId\":" + november + ",\"previousLabelId\":0}"))
                .andExpect(status().isOk());
        // 12월 5일과 6일에는 둘째 라벨(december)을 붙여요. 같은 라벨을 두 날짜에 붙이는 거예요.
        mvc.perform(put("/api/day-labels/2030-12-05").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"labelId\":" + december + ",\"previousLabelId\":0}"))
                .andExpect(status().isOk());
        // 같은 라벨을 12월 6일에도 붙여요.
        mvc.perform(put("/api/day-labels/2030-12-06").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"labelId\":" + december + ",\"previousLabelId\":0}"))
                .andExpect(status().isOk());

        // 리더가 보는 12월: 멤버의 라벨은 12월에 붙인 하나뿐 (두 날짜에 붙여도 한 번), 리더 자신은 붙인 날짜가 없어서 빈 목록.
        // dayLabels 는 날짜마다 붙인 라벨 기록이라 2개(5일, 6일), labels 는 라벨 이름표 목록이라 1개예요.
        String decemberView = mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[0].labels.length()").value(0))
                // 이 달에 붙인 날짜 기록은 두 개, 라벨은 멤버가 쓴 하나예요.
                .andExpect(jsonPath("$.members[1].labels.length()").value(1))
                .andExpect(jsonPath("$.members[1].labels[0].id").value(december))
                .andExpect(jsonPath("$.members[1].dayLabels.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        // 쓰지 않은 "정신과"와 11월에만 쓴 라벨 이름은 12월 응답 글자에 없어야 해요.
        assertThat(decemberView).doesNotContain("정신과").doesNotContain(novemberName);

        // 11월: 11월에 붙인 라벨 하나만.
        String novemberView = mvc.perform(get("/api/teams/calendar").param("month", "2030-11").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[1].labels.length()").value(1))
                // 11월에 쓴 라벨의 번호와 이름이 그대로 와야 해요.
                .andExpect(jsonPath("$.members[1].labels[0].id").value(november))
                .andExpect(jsonPath("$.members[1].labels[0].name").value(novemberName))
                .andReturn().getResponse().getContentAsString();
        assertThat(novemberView).doesNotContain("정신과");

        // 라벨을 하나도 붙이지 않은 달은 라벨 목록이 비어 있다.
        mvc.perform(get("/api/teams/calendar").param("month", "2031-01").session(leader))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.members[0].labels.length()").value(0))
                .andExpect(jsonPath("$.members[1].labels.length()").value(0));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 잘못된 입력은 막는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 빈칸뿐인 팀 이름, 20자를 넘는 팀 이름, 빈 초대 코드는 400 으로 막고, 없는 초대
    // 코드는 404 와 "초대 코드를 찾을 수 없습니다." 문장으로 알려요.
    // [왜 이 테스트가 있나요] 검증(주문서에 빠지거나 잘못 적힌 칸이 없는지 확인하기)이 빠지면 이름
    // 없는 팀이 만들어지거나 DB 에 너무 긴 글자가 들어가요. TeamController 의 create 와 join 이 맡아요.
    // [따라가 보기] 보낸 값마다 응답 상태 코드가 약속과 같은지 하나씩 봐요.
    @Test
    void rejectsBadInput() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "team-bad@example.com", "검사", "STUDENT", "TEAM");

        // 빈칸만 있는 이름은 400(보낸 내용이 잘못됐어요)이에요.
        mvc.perform(post("/api/teams").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"   \"}"))
                .andExpect(status().isBadRequest());
        // 21글자 이름도 400 이에요. "가".repeat(21) 은 "가"를 21번 이어 붙인 글자예요. 한도는 20자예요.
        mvc.perform(post("/api/teams").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + "가".repeat(21) + "\"}"))
                .andExpect(status().isBadRequest());
        // 비어 있는 초대 코드도 400 이에요.
        mvc.perform(post("/api/teams/join").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"\"}"))
                .andExpect(status().isBadRequest());
        // 모양은 맞지만 아무 팀에도 없는 코드는 404 와 안내 문장이 돌아와요.
        mvc.perform(post("/api/teams/join").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"ZZZZZZ\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("초대 코드를 찾을 수 없습니다."));
    }

}

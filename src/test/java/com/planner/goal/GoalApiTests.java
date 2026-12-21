// ====================================================================================
// 이 파일 한눈에 보기: GoalApiTests.java
// ====================================================================================
// [한마디로]
// "목표" 기능이 약속대로 움직이는지 확인하는 테스트 모음이에요. 가짜 손님이 목표를 만들고,
// 다 했다고 표시하고, 지워 보면서 서버가 규칙을 지키는지 살펴봐요.
//
// [왜 필요한가요]
// 이 파일이 없으면 목표 규칙(20개까지, 같은 이름 금지, 남의 목표는 못 건드림)을 누가 고치다
// 깨뜨려도 사이트를 직접 눌러 보기 전에는 알 수 없어요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 목표를 만들고, 다 했음으로 바꾸고, 지울 수 있다
// - 빈 목표, 너무 긴 목표, 글자 없는 목표, 이상한 날짜는 400 으로 막는다
// - 같은 이름의 목표는 409 로 막는다 (대문자와 앞뒤 빈칸은 무시)
// - 목표는 한 사람당 20개까지다
// - 남의 목표는 읽지도, 바꾸지도, 지우지도 못한다
// - 여러 요청이 같은 순간에 와도 위 규칙이 깨지지 않는다
// - 로그인하지 않았거나 확인용 머리글이 없으면 막는다
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → GoalController(목표 주문을 받는 직원), GoalService(규칙을 처리하는 주방),
// GoalRepository(목표 장부 담당). 계정은 support 폴더의 TestAccounts, 동시 실행은 Together 가 맡아요.
//
// [이 파일에 나오는 낯선 말]
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - jsonPath: 응답 JSON 안에서 원하는 칸을 찾아 읽는 표시예요. "$.goals[0].title" 은 goals 목록의
//   첫 번째 목표의 title 칸이에요.
// - 세션(MockHttpSession): 가짜 손님이 들고 다니는 로그인 번호표예요.
// - 동시 요청: 같은 순간에 여러 요청이 겹쳐 오는 일이에요. 두 탭에서 동시에 누르는 상황이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================
//
// 이 파일은 com.planner.goal 폴더(패키지)에 있어요. 목표(goal)에 관한 파일을 모아 둔 곳이에요.
package com.planner.goal;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - 위쪽 static 줄들: get, post, put, delete 는 가짜 요청의 종류를 만드는 도구, status 와
//   jsonPath 는 응답을 확인하는 도구, assertThat 은 "이 값이어야 한다"고 확인하는 도구예요.
// - HEADER: 확인용 머리글 이름(X-Requested-With)이에요. TestAccounts 에 적혀 있어요.
// - LocalDate, LocalDateTime: 날짜, 날짜와 시각을 담는 자바 기본 도구
// - JsonPath: 글자로 된 JSON 에서 값을 꺼내 오는 도구
// - RuleException: 규칙을 어겼을 때 상태 코드와 안내 문장을 담아 던지는 우리 쪽 예외
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.hamcrest.Matchers;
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
import com.planner.common.RuleException;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

// 테스트 클래스에 붙은 이름표 세 개예요.
// - @SpringBootTest: 스프링(건물과 설비가 갖춰진 본사)을 통째로 켜 달라는 이름표예요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 테스트용 임시 DB(H2)를 쓰라는 이름표예요.
//   그래서 테스트를 아무리 돌려도 진짜 데이터는 건드리지 않아요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class GoalApiTests {

    // 가짜 요청을 보내는 도구예요. 스프링이 알아서 넣어 줘요(@Autowired).
    @Autowired
    private MockMvc mvc;

    // 목표 규칙을 처리하는 주방(GoalService)이에요. 동시 요청 테스트에서 주방을 바로 불러요.
    @Autowired
    private GoalService goalService;

    // 목표 장부 담당(GoalRepository)이에요. 서버가 장부에 정말 적었는지 직접 꺼내 볼 때 써요.
    @Autowired
    private GoalRepository goalRepository;

    // send: 로그인한 손님으로 JSON 을 실어 요청을 보내는 도우미예요.
    // 요청 종류와 내용(body)을 받아서, 로그인 번호표와 확인용 머리글을 붙여 보내요.
    // 머리글이 없으면 서버가 403 으로 막기 때문에(needsLoginAndHeader 참고) 여기서 늘 붙여요.
    private ResultActions send(MockHttpServletRequestBuilder request, MockHttpSession session, String body)
            throws Exception {
        // 번호표(session)와 머리글(HEADER)을 붙이고, 내용이 JSON 이라고 알린 뒤 body 를 실어 보내요.
        return mvc.perform(request.session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // create: 목표 만들기 요청(POST /api/goals)을 보내는 도우미예요.
    // 날짜가 null 이면 날짜 칸 자체를 빼고 보내요.
    private ResultActions create(MockHttpSession session, String title, String targetDate) throws Exception {
        String date = targetDate == null ? "" : ",\"targetDate\":\"" + targetDate + "\"";
        return send(post("/api/goals"), session, "{\"title\":\"" + title + "\"" + date + "}");
    }

    // done: "다 했음/아직" 바꾸기 요청(PUT /api/goals/번호/done)을 보내는 도우미예요.
    private ResultActions done(MockHttpSession session, long id, boolean done) throws Exception {
        return send(put("/api/goals/" + id + "/done"), session, "{\"done\":" + done + "}");
    }

    // remove: 목표 지우기 요청(DELETE /api/goals/번호)을 보내는 도우미예요. 내용은 없어요.
    private ResultActions remove(MockHttpSession session, long id) throws Exception {
        return mvc.perform(delete("/api/goals/" + id).session(session).header(HEADER, "fetch"));
    }

    // userIdOf: 로그인한 손님의 회원 번호를 알아내는 도우미예요. /api/auth/me 로 "나는 누구"를
    // 물어보고, 응답 JSON 의 id 칸을 꺼내요. 장부를 직접 조회할 때 회원 번호가 필요해서 써요.
    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 목표를 만들고, 다 했음으로 바꾸고, 지울 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 목표 목록은 처음엔 비어 있고, 만들면 앞뒤 빈칸이 지워져 쌓이고, 날짜는
    // 없어도 돼요. 다 했음은 같은 값을 두 번 보내도 결과가 같고, 지운 목표는 다시 못 찾아요.
    // [왜 이 테스트가 있나요] 목표 기능의 기본 흐름이 하나라도 깨지면 가장 먼저 알아채려고요.
    // [따라가 보기]
    //   1) 새 회원으로 로그인 2) 목표 3개 만들기 3) 첫 목표를 다 했음 -> 아직 -> 지우기
    //   4) 이미 지운 목표를 또 지우거나 바꾸면 404 가 돌아와요.
    @Test
        // 준비. 가짜 손님(이메일, 닉네임, 상황, 사용 방식)을 만들고 로그인까지 해 둬요.
        // 이 줄 아래 mvc.perform(요청) 은 "가짜 요청을 보낸다"는 뜻이고, .andExpect(...) 는 "응답이
        // 이래야 한다"는 확인이에요. 다르면 테스트가 실패해요.
    void createMarkDoneAndDeleteGoals() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "goal-crud@example.com", "목표", "JOB_SEEKER", "SOLO");

        // 1단계. 목록을 열면 목표가 0개이고, 한도 20개와 제목 최대 30자를 알려 줘요.
        // status().isOk() 는 상태 코드 200, jsonPath 는 응답 JSON 의 칸을 읽어서 값과 비교해요.
        mvc.perform(get("/api/goals").session(me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.goals.length()").value(0))
                .andExpect(jsonPath("$.limit").value(20))
                .andExpect(jsonPath("$.titleMax").value(30));

        // 2단계. 앞뒤에 빈칸이 있는 제목으로 만들면 201(새로 만들었어요)이 오고, 빈칸이 지워진
        // 제목과 날짜가 담겨요. 새 목표는 아직 안 한 상태(done=false)예요.
        create(me, "  토익 900점  ", "2027-03-31")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.goals[0].title").value("토익 900점"))
                .andExpect(jsonPath("$.goals[0].targetDate").value("2027-03-31"))
                .andExpect(jsonPath("$.goals[0].done").value(false));
        // 날짜는 없어도 되고, 빈 글자("")도 "날짜 없음"으로 받아요. 아래는 두 가지를 차례로 만들어요.
        create(me, "매일 30분 걷기", null).andExpect(status().isCreated());
        // 세 번째로 날짜를 빈 글자로 만들면 목표가 모두 3개이고, 두 번째와 세 번째의 날짜가 비어(null)
        // 있어요. 응답 본문은 body 에 담아 두고, 첫 목표의 번호(id)를 꺼내요.
        String body = create(me, "자격증 따기", "")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.goals.length()").value(3))
                // 두 번째, 세 번째 목표는 날짜가 없어서 null(비어 있음)이어야 해요.
                .andExpect(jsonPath("$.goals[1].targetDate").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.goals[2].targetDate").value(Matchers.nullValue()))
                .andReturn().getResponse().getContentAsString();
        // 목록에서 가장 오래된(첫 번째) 목표의 번호를 꺼내 이후 요청에 써요.
        long id = ((Number) JsonPath.read(body, "$.goals[0].id")).longValue();

        // 3단계. 다 했음으로 바꿔요. 같은 값(true)을 두 번 보내도 둘 다 200 이고 결과가 같아요.
        // 그다음 장부를 직접 열어 "다 한 시각"이 적혔는지, 다시 아직(false)으로 바꾸면 지워졌는지
        // 확인해요. 응답 화면만 보지 않고 장부까지 보는 이유는 서버가 정말 저장했는지 알려고요.
        done(me, id, true).andExpect(status().isOk()).andExpect(jsonPath("$.goals[0].done").value(true));
        done(me, id, true).andExpect(status().isOk()).andExpect(jsonPath("$.goals[0].done").value(true));
        LocalDateTime firstDoneAt = goalRepository.findById(id).orElseThrow().getDoneAt();
        // 장부에서 이 목표를 꺼내 "다 한 시각"이 적혀 있는지 봐요. 두 번 보냈어도 값은 하나예요.
        assertThat(firstDoneAt).isNotNull();
        done(me, id, false).andExpect(status().isOk()).andExpect(jsonPath("$.goals[0].done").value(false));
        assertThat(goalRepository.findById(id).orElseThrow().getDoneAt()).isNull();

        // 4단계. 지우면 200 이고 목표는 2개가 남아요.
        remove(me, id).andExpect(status().isOk()).andExpect(jsonPath("$.goals.length()").value(2));
        // 이미 지운 목표를 다시 지우거나(다른 탭에서 지운 경우와 같아요) 바꾸려고 하면 404(그런 것이
        // 없어요)와 안내 문장이 돌아와요.
        remove(me, id).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("목표를 찾을 수 없습니다."));
        done(me, id, true).andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 잘못된 제목과 날짜는 400 으로 막는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 빈 제목, 31자 이상, 글자나 숫자가 없는 제목, 올바르지 않은 날짜, 다 했음 값이
    // 없는 요청은 400(보낸 내용이 잘못됐어요)과 정해진 안내 문장으로 돌려보내요.
    // [왜 이 테스트가 있나요] 눈에 안 보이는 글자(빈칸 모양 글자)나 존재하지 않는 날짜가 장부에
    // 들어가는 사고를 막으려고요.
    // [따라가 보기] 잘못된 요청 9가지를 하나씩 보내 400 과 문장을 확인하고, 괜찮은 요청 하나가
    // 201 로 통과하는지도 봐요.
    @Test
    void rejectsBadTitlesAndDates() throws Exception {
        // 준비. 가짜 손님을 만들고 로그인해 둬요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "goal-bad@example.com", "검사", "STUDENT", "SOLO");
        // 시험할 잘못된 요청 목록이에요. 한 칸이 { 보낼 내용, 돌아와야 할 안내 문장 } 한 쌍이에요.
        // (문법) String[][] 은 글자 묶음을 여러 개 담은 목록이에요. JSON 안의 따옴표는 앞에 표시를 붙여 적어요.
        // 순서대로 빈칸만 있는 제목, 제목 칸 없음, 31자, 점만 있는 제목, 눈에 안 보이는 한글 빈칸
        // 글자만 있는 제목, 없는 달(13월), 없는 날(2월 30일), 날짜가 아닌 글, 너무 먼 3000년이에요.
        String[][] cases = {
                { "{\"title\":\"   \"}", "목표를 입력해 주세요." },
                { "{}", "목표를 입력해 주세요." },
                // 아래 몇 줄도 같은 모양의 한 쌍이에요. 31자는 "가"를 31번 이어 붙여 만들어요.
                { "{\"title\":\"" + "가".repeat(31) + "\"}", "목표는 30자 이하여야 합니다." },
                // 점만 있는 제목, 눈에 안 보이는 글자만 있는 제목이에요. 둘 다 "글자나 숫자"가 없어요.
                { "{\"title\":\"...\"}", "목표에는 글자나 숫자가 하나 이상 있어야 합니다." },
                { "{\"title\":\"ㅤ\"}", "목표에는 글자나 숫자가 하나 이상 있어야 합니다." },
                // 아래 네 줄은 제목은 멀쩡하고 날짜만 잘못된 경우예요. 모두 같은 안내 문장이 와요.
                { "{\"title\":\"시험\",\"targetDate\":\"2026-13-01\"}", "날짜가 올바르지 않습니다." },
                { "{\"title\":\"시험\",\"targetDate\":\"2027-02-30\"}", "날짜가 올바르지 않습니다." },
                { "{\"title\":\"시험\",\"targetDate\":\"다음 주\"}", "날짜가 올바르지 않습니다." },
                { "{\"title\":\"시험\",\"targetDate\":\"3000-01-01\"}", "날짜가 올바르지 않습니다." },
        };
        // (문법) for (String[] c : cases) 는 목록의 쌍을 하나씩 꺼내 c 에 담고 아래를 되풀이해요.
        // c[0] 이 보낼 내용, c[1] 이 기대하는 안내 문장이에요. 모두 400 과 그 문장이어야 해요.
        for (String[] c : cases) {
            send(post("/api/goals"), me, c[0])
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(c[1]));
        }
        // 다 했음 요청에서 done 값을 빼고 보내면 400 과 "다 했는지 골라 주세요." 가 와요.
        // (번호 1 은 아무 값이에요. 값 검사가 목표를 찾는 일보다 먼저라서 목표가 없어도 400 이에요.)
        send(put("/api/goals/1/done"), me, "{}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("다 했는지 골라 주세요."));
        // 반대로 괜찮은 경우도 확인해요. 이모지(그림 글자)가 섞인 30자는 통과해요. 서버는 눈에 보이는
        // 글자 수로 세기 때문이에요. 지난 날짜도 통과해요. 화면에서 "3일 지남"처럼 보이게 하려는 거예요.
        create(me, "운동" + "💪".repeat(28), "2026-01-01").andExpect(status().isCreated());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 이름의 목표는 두 개 만들 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 대소문자와 앞뒤 빈칸을 무시하고 같은 제목이면 409(이미 있는 것과 부딪혀요)로
    // 막아요. 이미 다 한 목표와 겹쳐도 막아요.
    // [왜 이 테스트가 있나요] "TOEIC 900" 과 " toeic 900 " 이 따로 쌓이는 실수를 막으려고요.
    // [따라가 보기] 1) "TOEIC 900" 만들기 2) " toeic 900 " 만들기 -> 409 3) 첫 목표를 다 했음으로
    // 바꾸고 같은 제목을 또 만들기 -> 409
    @Test
    void sameTitleTwiceIsRejected() throws Exception {
        // 준비. 가짜 손님을 만들고, 첫 목표를 만들어 둬요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "goal-same@example.com", "같은", "STUDENT", "SOLO");
        create(me, "TOEIC 900", null).andExpect(status().isCreated());
        // 대소문자와 앞뒤 빈칸만 다른 제목으로 만들면 409 와 안내 문장이 돌아와요.
        create(me, " toeic 900 ", "2027-01-01")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 같은 목표가 있습니다."));
        // 다 한 목표와도 겹치면 안 돼요. 장부에서 이 손님의 첫 목표 번호를 찾아 다 했음으로 바꾼 뒤,
        // 같은 제목을 다시 만들어 보면 여전히 409 예요.
        long id = goalRepository.findByUserIdOrderByIdAsc(userIdOf(me)).get(0).getId();
        done(me, id, true).andExpect(status().isOk());
        create(me, "TOEIC 900", null).andExpect(status().isConflict());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 목표는 20개까지만 만들 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 20개째까지는 만들어지고, 21번째는 409 와 "목표는 20개까지 만들 수 있습니다."
    // [왜 이 테스트가 있나요] 한도 숫자를 잘못 고쳐서 한 개 모자라거나 넘치는 실수를 막으려고요.
    // [따라가 보기] 목표 1~20 을 만들고(모두 201), 21번째를 만들면 409 가 돌아와요.
    @Test
    void atMostTwentyGoals() throws Exception {
        // 준비. 가짜 손님을 만들어요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "goal-max@example.com", "최대", "OFFICE_WORKER", "SOLO");
        // (문법) for 는 아래 줄을 i 가 1부터 20이 될 때까지 20번 되풀이해요. 서로 다른 제목이에요.
        for (int i = 1; i <= 20; i++) {
            create(me, "목표 " + i, null).andExpect(status().isCreated());
        }
        // 21번째 목표는 한도를 넘어서 409 로 막혀요.
        create(me, "스물한 번째", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("목표는 20개까지 만들 수 있습니다."));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 남의 목표는 읽지도 바꾸지도 지우지도 못한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 다른 사람의 목표 번호로 다 했음이나 지우기를 보내면 404 가 돌아오고 목표는
    // 그대로예요. 없는 번호도 똑같이 404 라서 "있는데 남의 것"인지 알 수 없어요.
    // [왜 이 테스트가 있나요] 번호만 바꿔 넣으면 남의 목표를 건드릴 수 있는 구멍을 막으려고요.
    // [따라가 보기] 1) 주인이 목표를 만든다 2) 다른 손님이 그 번호로 바꾸기와 지우기를 시도 ->
    // 404 3) 다른 손님의 목록은 비어 있고, 주인의 목록은 그대로 1개(아직 안 함)예요.
    @Test
    void cannotTouchSomeoneElsesGoals() throws Exception {
        // 준비. 서로 다른 두 손님(주인, 남)을 만들어요. 주인이 목표를 만들고 그 번호를 꺼내 둬요.
        MockHttpSession owner = TestAccounts.surveyed(mvc, "goal-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "goal-other@example.com", "남", "STUDENT", "SOLO");
        String ownerBody = create(owner, "졸업하기", "2028-02-20").andReturn().getResponse().getContentAsString();
        // 주인의 응답에서 첫 목표의 번호를 꺼내 둬요.
        long ownersGoal = ((Number) JsonPath.read(ownerBody, "$.goals[0].id")).longValue();

        // 남이 주인의 목표 번호로 다 했음, 지우기를 시도하면 모두 404 예요. 없는 번호(99999999)도 같아요.
        done(other, ownersGoal, true).andExpect(status().isNotFound());
        remove(other, ownersGoal).andExpect(status().isNotFound());
        remove(other, 99_999_999L).andExpect(status().isNotFound());
        // 남의 목록은 여전히 0개이고, 주인의 목록은 목표 1개가 그대로(done=false)여야 해요.
        mvc.perform(get("/api/goals").session(other)).andExpect(jsonPath("$.goals.length()").value(0));

        mvc.perform(get("/api/goals").session(owner))
                .andExpect(jsonPath("$.goals.length()").value(1))
                .andExpect(jsonPath("$.goals[0].done").value(false));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 순간에 여러 요청이 와도 규칙이 지켜진다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 두 탭에서 동시에 눌러도 20개 한도, 같은 이름 금지가 깨지지 않고, 동시에
    // 다 했음과 지우기가 와도 500(서버 안 고장)은 나지 않아요. 주방(GoalService)이 목표를 만지기
    // 전에 그 회원을 잠가서(lockUser) 한 번에 한 요청만 일하게 하기 때문이에요.
    // [왜 이 테스트가 있나요] 한 명씩 차례로 할 때는 멀쩡한데 동시에 오면 21개가 되거나 같은 이름이
    // 둘 생기는 실수를 놓치지 않으려고요.
    // [따라가 보기] 1) 18개를 채운다 2) 4개를 동시에 만든다 -> 2개만 성공 3) 같은 이름 2개를
    // 동시에 만든다 -> 1개만 남음 4) 다 했음과 지우기를 동시에 10번 한다
    @Test
    void requestsAtTheSameMomentKeepTheRules() throws Exception {
        // 준비. 가짜 손님을 만들고 회원 번호를 알아 둬요. 여기서는 주방을 바로 불러 써요.
        long userId = userIdOf(TestAccounts.surveyed(mvc, "goal-race@example.com", "동시", "STUDENT", "SOLO"));
        // 18개를 먼저 채워 둬요. 20개 한도까지 두 칸만 남아요.
        for (int i = 1; i <= 18; i++) {
            goalService.create(userId, "목표 " + i, null);
        }
        // 1단계. 18개 상태에서 서로 다른 목표 4개를 같은 순간에 보내요. Together.run 은 일을 여러 개
        // 받아 동시에 출발시키고, 각 결과(성공이면 "ok", 실패면 그 예외)를 모아 돌려줘요.
        // (문법) () -> create(...) 는 이름 없이 짧게 쓴 메서드(람다)예요. "이 일을 하세요"라는 뜻이에요.
        List<Object> results = Together.run(List.of(
                () -> create(userId, "가"),
                () -> create(userId, "나"),
                // 나머지 두 개도 같은 방식이에요.
                () -> create(userId, "다"),
                () -> create(userId, "라")));
        // 확인. 장부에는 정확히 20개, 성공은 2개, 규칙 위반(RuleException)은 2개여야 해요.
        // (문법) r instanceof RuleException 은 "r 이 규칙 위반 예외인가"를 묻는 거예요.
        assertThat(goalRepository.countByUserId(userId)).isEqualTo(20);
        assertThat(results.stream().filter("ok"::equals).count()).isEqualTo(2);
        assertThat(results.stream().filter(r -> r instanceof RuleException).count()).isEqualTo(2);

        // 2단계. 하나를 지워 자리를 만든 뒤, 같은 이름을 같은 순간에 두 번 보내요. 장부에 그 이름이
        // 정확히 1개만 있어야 해요.
        Goal first = goalRepository.findByUserIdOrderByIdAsc(userId).get(0);
        goalService.delete(userId, first.getId());
        Together.run(List.of(() -> create(userId, "같은 목표"), () -> create(userId, "같은 목표")));
        // 장부에서 "같은 목표" 제목인 것의 개수를 세요. 하나여야 해요.
        long same = goalRepository.findByUserIdOrderByIdAsc(userId).stream()
                .filter(goal -> goal.getTitle().equals("같은 목표")).count();
        assertThat(same).isEqualTo(1);

        // 3단계. 한 탭은 다 했음, 다른 탭은 지우기를 같은 순간에 10번 되풀이해요. 지우기는 언제나
        // 성공해야 하고, 다 했음은 먼저 되거나 이미 지워져서 404 이면 둘 다 괜찮아요. 500 은 없어요.
        for (int round = 0; round < 10; round++) {
            long id = goalRepository.findByUserIdOrderByIdAsc(userId).get(0).getId();
            // 다 했음 일과 지우기 일을 동시에 출발시켜요. 각 일은 결과로 "done", "deleted" 를 돌려줘요.
            List<Object> both = Together.run(List.of(
                    // 첫 번째 일은 다 했음으로 바꾸기예요.
                    () -> {
                        goalService.changeDone(userId, id, true);
                        return "done";
                    },
                    // 두 번째 일은 지우기예요.
                    () -> {
                        goalService.delete(userId, id);
                        return "deleted";
                    }));
            assertThat(both.get(1)).isEqualTo("deleted");
            // satisfiesAnyOf 는 아래 둘 중 하나만 맞아도 통과예요. 성공(done)이거나 404 예요.
            assertThat(both.get(0)).satisfiesAnyOf(
                    r -> assertThat(r).isEqualTo("done"),
                    r -> assertThat(((RuleException) r).getStatus().value()).isEqualTo(404));
            // 장부에서도 사라졌는지 확인해요.
            assertThat(goalRepository.findById(id)).isEmpty();
            // 다음 바퀴에서 지울 목표가 남도록 하나를 새로 채워 둬요.
            goalService.create(userId, "다시 채움 " + round, LocalDate.of(2027, 1, 1));
        }
    }

    // create: 주방에 목표 만들기를 바로 시키는 도우미예요. 위의 같은 순간 실행에서 쓰려고,
    // 성공하면 "ok" 를 돌려줘요. (위 create(session, ...) 와는 받는 것이 달라요.)
    private Object create(long userId, String title) {
        goalService.create(userId, title, null);
        return "ok";
    }

    // ------------------------------------------------------------------------------
    // 테스트: 로그인과 확인용 머리글이 없으면 막는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 로그인하지 않으면 401(로그인이 필요해요), 바꾸는 요청에 X-Requested-With 머리글이
    // 없으면 403(허용되지 않는 요청이에요)으로 막혀요. 읽기만 하는 요청은 머리글이 없어도 돼요.
    // [왜 이 테스트가 있나요] 다른 사이트가 손님 몰래 목표를 만들게 하는 공격을 막는 문이 열려 있지
    // 않은지 확인하려고요. (머리글은 CsrfHeaderInterceptor 가 확인해요.)
    // [따라가 보기] 1) 로그인 없이 목록 요청 -> 401 2) 로그인했지만 머리글 없이 만들기 -> 403
    // 3) 목록을 보면 목표는 0개(몰래 만들어지지 않았어요).
    @Test
    void needsLoginAndHeader() throws Exception {
        // 로그인 번호표 없이 목록을 달라고 하면 401 이에요.
        mvc.perform(get("/api/goals")).andExpect(status().isUnauthorized());

        // 이제 로그인한 손님을 만들어요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "goal-guard@example.com", "문지기", "STUDENT", "SOLO");
        // 머리글(HEADER)을 일부러 빼고 만들기 요청을 보내요. 403 으로 막혀야 해요.
        mvc.perform(post("/api/goals").session(me).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"몰래\"}"))
                .andExpect(status().isForbidden());
        // 막혔으니 목록에 목표가 하나도 없어야 해요.
        mvc.perform(get("/api/goals").session(me)).andExpect(jsonPath("$.goals.length()").value(0));
    }


    @Test
    void retriesAreScopedAndErrorsAreCorrelated() throws Exception {
        var me = TestAccounts.surveyed(mvc, "goal-retry@example.com", "목표", "STUDENT", "SOLO");
        String body = "{\"title\":\"시험\",\"requestId\":\"retry-1\"}";
        var statuses = Together.run(List.of(
                () -> send(post("/api/goals"), me, body).andReturn().getResponse().getStatus(),
                () -> send(post("/api/goals"), me, body).andReturn().getResponse().getStatus()));
        assertThat(statuses).containsExactlyInAnyOrder(201, 200);
        send(post("/api/goals"), me, body).andExpect(status().isOk()).andExpect(jsonPath("$.goals.length()").value(1));
        var other = TestAccounts.surveyed(mvc, "goal-other-retry@example.com", "목표", "STUDENT", "SOLO");
        send(post("/api/goals"), other, body).andExpect(status().isCreated());
        send(post("/api/goals"), me, "{}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("title"));
        send(post("/api/goals"), me, body.replace("시험", "여행")).andExpect(status().isConflict());
        var response = send(post("/api/goals"), me, "{").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("request"))
                .andExpect(jsonPath("$.code").value("BAD_REQUEST")).andReturn().getResponse();
        assertThat(response.getHeader("X-Request-ID")).isNotBlank()
                .isEqualTo(JsonPath.<String>read(response.getContentAsString(), "$.requestId"));
        mvc.perform(post("/api/goals").session(me)).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN")).andExpect(jsonPath("$.requestId").isNotEmpty());
    }
}

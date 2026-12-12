// ====================================================================================
// 이 파일 한눈에 보기: InterviewDeleteRevisionTests.java
// ====================================================================================
// [한마디로]
// 면접 질문을 지울 때 "내 화면이 본 답의 판 번호"를 확인하는 규칙이 잘 지켜지는지 점검하는 테스트예요.
// 판 번호는 답을 저장할 때마다 1 씩 올라가는 번호예요. 책의 개정판 번호와 비슷해요.
//
// [왜 필요한가요]
// 이 규칙이 깨지면, 오래 열어 둔 화면에서 "지우기"를 눌렀을 때 그사이 다른 탭에서 저장한
// 새 답까지 말없이 사라져요. 사람이 확인하지도 못한 답이 지워지는 사고예요.
//
// [사이트에서 언제 실행되나요]
// 테스트는 사이트에서 도는 코드가 아니에요. 개발자가 직접 돌려서 약속이 지켜지는지 봐요.
// 점검하는 동작은 면접 연습 화면에서 질문의 지우기를 눌렀을 때 서버가 하는 일이에요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 옛 화면이 보낸 판 번호가 지금과 다르면 질문을 지우지 않고 409 로 거절해요.
// - 판 번호를 안 보내거나 숫자가 아닌 값을 보내면 400 으로 거절해요.
// - 답 저장과 지우기가 같은 순간에 와도, 저장된 답이 말없이 사라지지 않아요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 테스트 → InterviewController 의 deleteQuestion 과 InterviewService 의 deleteQuestion,
// saveAnswer → InterviewQuestionRepository(DB 에서 질문을 꺼내 보는 데 써요)
//
// [이 파일에 나오는 낯선 말]
// - 판 번호(revision): 답을 저장할 때마다 1 씩 올라가는 번호예요. 화면이 본 답이 아직 최신인지 가려요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - 409: 이미 있는 것과 부딪혔다는 뜻의 응답 번호예요. 여기서는 "그사이 답이 바뀌었다"는 뜻이에요.
// - 세션: 로그인할 때 받는 번호표예요. 서버가 "이 번호표는 누구"라고 기억해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 interview 폴더에 있어요. 면접 연습 기능을 점검하는 테스트를 모아 둔 곳이에요.
package com.planner.interview;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - HEADER: 바꾸는 요청에 붙여야 하는 이름표 이름(X-Requested-With)을 적어 둔 상수예요.
// - assertThat: "결과가 이래야 한다"고 확인하는 도구예요.
// - delete, get, post, put: 가짜 요청의 종류를 고르는 도구예요. jsonPath 는 응답 속 값을 가리켜요.
// - SpringBootTest 등: 테스트할 때 스프링과 임시 DB 를 준비해 달라는 이름표들이에요.
// - JsonPath: 응답 글자(JSON) 속에서 원하는 값을 꺼내는 도구예요.
// - TestAccounts, Together: 이 프로젝트의 테스트 도우미예요. 로그인한 사람을 만들고, 일을 동시에 시작해요.
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.common.RuleException;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

// Codex 3차 7번: 옛 화면(답이 비어 있던 때)에서 "이 질문 지우기"를 누르면,
// 그사이 다른 탭에서 저장한 답까지 같이 지워졌다.
// 이제 화면은 자기가 본 답의 판 번호를 같이 보내고,
// 서버는 회원 줄을 잠근 뒤 지금 번호와 다르면 아무것도 지우지 않고 409 로 답한다.
//
// 아래 세 줄은 이 클래스에 붙은 이름표(어노테이션)예요.
// @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class InterviewDeleteRevisionTests {

    // @Autowired: 필요한 객체를 스프링이 알아서 넣어 달라는 이름표예요.
    // mvc 는 가짜 손님이 요청을 보낼 때 쓰는 도구예요.
    @Autowired
    private MockMvc mvc;

    // 주방(서비스)을 직접 불러 볼 때 써요. 동시에 일어나는 일을 점검하는 세 번째 테스트에서 써요.
    @Autowired
    private InterviewService interviewService;

    // 창고 담당(리포지토리)이에요. 요청이 끝난 뒤 DB 에 질문이 남았는지, 답이 그대로인지 직접 봐요.
    @Autowired
    private InterviewQuestionRepository questionRepository;

    // 도우미: 기본 질문을 받고(POST /api/interview/start), 그중 첫 질문의 번호를 돌려줘요.
    // session 은 로그인한 사람의 번호표예요. 테스트마다 질문 번호가 달라서 이렇게 찾아요.
    private long firstQuestion(MockHttpSession session) throws Exception {
        // mvc.perform(...) 은 가짜 요청을 보내는 줄이에요. .session(...) 으로 번호표를 들려 보내고,
        // .header(...) 로 "화면에서 온 요청"이라는 이름표를 붙여요(없으면 서버가 403 으로 막아요).
        // .andExpect(...) 는 응답이 약속과 같은지 확인하고, .andReturn() 은 응답을 꺼내 와요.
        String body = mvc.perform(post("/api/interview/start").session(session).header(HEADER, "fetch"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        // JsonPath.read 는 응답 글자에서 값을 꺼내요. "$.questions[0].id" 는 첫 질문의 번호예요.
        return ((Number) JsonPath.read(body, "$.questions[0].id")).longValue();
    }

    // 도우미: 로그인한 사람의 회원 번호를 GET /api/auth/me 로 물어서 돌려줘요.
    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 옛 화면은 자기가 본 적 없는 답을 지울 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 화면이 본 판 번호가 지금 번호와 다르면 지우기는 409 로 거절돼요.
    //   질문과 답은 그대로 남고, 새 번호를 보고 다시 지우면 지워져요.
    // [왜 이 테스트가 있나요] 이 테스트가 없으면, 다른 탭에서 저장한 소중한 답이 말없이 지워져도 모르고 넘어가요.
    // [따라가 보기]
    //   1) 질문을 받는다. 답이 비어 있으니 판 번호는 0 이에요.
    //   2) 다른 탭이 답을 저장했다고 치고 저장해요. 번호가 0 에서 1 로 올라가요.
    //   3) 옛 화면은 아직 0 을 보고 있으니 0 으로 지우기를 보내요. 서버가 409 로 거절해요.
    //   4) 새 답을 본 화면은 1 로 지우기를 보내요. 이번엔 지워져요.
    @Test
    void anOldScreenCannotDeleteAnAnswerItNeverSaw() throws Exception {
        // 준비. 가입하고 설문까지 마친 가짜 손님을 만들고, 그 손님의 첫 질문 번호를 받아 둬요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "iv-del-old@example.com", "옛화면", "JOB_SEEKER", "SOLO");
        long id = firstQuestion(me);

        // 다른 탭이 답을 저장했다 (판 번호 0 → 1). 이 화면은 아직 빈 답(0)을 보고 있다
        // PUT 은 "고쳐 주세요"예요. 주소 끝의 /answer 로 답 저장 요청을 보내고, 본문에 JSON 으로 답과 판 번호를 실어요.
        // contentType 은 "본문이 JSON 양식"이라고 알리는 줄이에요. 문자열 안의 \" 는 글자로서의 큰따옴표예요.
        mvc.perform(put("/api/interview/questions/" + id + "/answer").session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"다른 탭의 소중한 답\",\"revision\":0}"))
                .andExpect(status().isOk());

        // 옛 화면이 판 번호 0 으로 지우기를 보내요. .param 은 주소 뒤에 ?revision=0 을 붙여요.
        // 기대하는 응답은 409 와, InterviewService 의 ANSWER_CHANGED 안내 문장이에요.
        // jsonPath("$.message") 는 응답 JSON 에서 message 칸의 값을 가리켜요.
        mvc.perform(delete("/api/interview/questions/" + id).param("revision", "0").session(me).header(HEADER, "fetch"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(InterviewService.ANSWER_CHANGED));
        // DB 에서 질문을 직접 꺼내 봐요. 지워지지 않았고, 다른 탭의 답이 그대로여야 해요.
        // (orElseThrow 는 "질문이 없으면 여기서 실패"라는 뜻이에요.)
        assertThat(questionRepository.findById(id).orElseThrow().getAnswer()).isEqualTo("다른 탭의 소중한 답");

        // 새 답을 보고(판 번호 1) 다시 지우면 지워진다
        // 이번에는 판 번호 1 로 지우기를 보내요. 지금 번호와 같으니 200 으로 지워져요.
        mvc.perform(delete("/api/interview/questions/" + id).param("revision", "1").session(me).header(HEADER, "fetch"))
                .andExpect(status().isOk());
        // DB 에서 그 질문이 사라졌는지 확인해요.
        assertThat(questionRepository.findById(id)).isEmpty();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 지우기는 화면이 본 판 번호를 꼭 같이 보내야 한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 판 번호가 없거나 숫자가 아니면 400 으로 거절하고 질문은 그대로 남아요.
    //   답을 저장하지 않고 연습만 한 질문은 처음 번호(0)로 지울 수 있어요.
    // [왜 이 테스트가 있나요] 번호 없이도 지워지면 위의 안전장치가 있으나 마나예요.
    //   그리고 연습 기록이 번호를 올려서 지우기가 엉뚱하게 막히는 실수도 이 테스트가 잡아요.
    // [따라가 보기]
    //   1) 번호 없이 지우기 → 400. 숫자 아닌 "x" 로 지우기 → 400. 질문은 그대로.
    //   2) 연습을 한 번 기록한다. 번호는 안 올라가요.
    //   3) 번호 0 으로 지우기 → 200, 지워져요.
    @Test
    void deletingNeedsTheRevisionTheScreenSaw() throws Exception {
        // 준비. 위와 같은 방식으로 가짜 손님과 첫 질문을 만들어요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "iv-del-norev@example.com", "번호없음", "JOB_SEEKER", "SOLO");
        long id = firstQuestion(me);

        // 판 번호를 아예 안 보내면 400(보낸 내용이 잘못됐어요)이에요.
        mvc.perform(delete("/api/interview/questions/" + id).session(me).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        // 숫자가 아닌 글자 "x" 를 보내도 마찬가지로 400 이에요.
        mvc.perform(delete("/api/interview/questions/" + id).param("revision", "x").session(me).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        // 두 번 다 거절됐으니 질문은 그대로 남아 있어야 해요. isPresent 는 "값이 있다"는 확인이에요.
        assertThat(questionRepository.findById(id)).isPresent();
        // 연습 기록은 판 번호를 올리지 않으므로, 연습만 한 질문은 처음 번호(0)로 지울 수 있다
        // POST .../practice 는 "연습을 한 번 마쳤다"고 기록하는 요청이에요.
        mvc.perform(post("/api/interview/questions/" + id + "/practice").session(me).header(HEADER, "fetch"))
                .andExpect(status().isOk());
        // 연습만 했으니 번호는 그대로 0 이에요. 0 으로 지우면 200 으로 지워져요.
        mvc.perform(delete("/api/interview/questions/" + id).param("revision", "0").session(me).header(HEADER, "fetch"))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 저장과 지우기가 같은 순간에 와도 저장된 답은 말없이 사라지지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 같은 번호(0)로 답 저장과 지우기가 동시에 오면 둘 중 하나만 성공해요.
    //   저장 성공 + 지우기 409, 또는 지우기 성공 + 저장 404 둘 중 하나예요.
    //   저장된 답이 말없이 지워지는 일은 없어요.
    // [왜 이 테스트가 있나요] 번호 비교와 지우기 사이에 다른 요청이 끼어들면 보호가 뚫려요.
    //   서버가 회원 줄을 잠가서 차례로 처리하는지 이 테스트로 확인해요.
    // [따라가 보기] (질문 하나당 한 바퀴, 모두 8 바퀴)
    //   1) 저장 일과 지우기 일을 동시에 출발시켜요.
    //   2) 저장이 먼저면 번호가 1 이 되어 지우기가 409 로 막히고, 답이 DB 에 남아요.
    //   3) 지우기가 먼저면 질문이 사라져서 저장이 404 가 되고, 질문이 DB 에 없어요.
    // 답 저장과 지우기가 같은 판 번호(0)로 같은 순간에 오면, 회원 줄 잠금으로 차례로 처리되어
    // "저장 성공 + 지우기 409" 또는 "지우기 성공 + 저장 404" 둘 중 하나다. 저장된 답이 말없이 지워지는 일은 없다
    @Test
    void saveAndDeleteAtTheSameMomentNeverLoseTheSavedAnswer() throws Exception {
        // 준비. 가짜 손님을 만들고, 서버 안의 서비스를 직접 부를 것이라 회원 번호를 알아 둬요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "iv-del-race@example.com", "동시", "JOB_SEEKER", "SOLO");
        long userId = userIdOf(me);
        // 기본 질문을 받고, 응답에서 모든 질문의 번호를 목록으로 꺼내 둬요. [*] 는 "전부"라는 뜻이에요.
        String body = mvc.perform(post("/api/interview/start").session(me).header(HEADER, "fetch"))
                .andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(body, "$.questions[*].id");

        // (문법) for 는 같은 일을 정해진 횟수만큼 되풀이해요. 질문 8개로 8 바퀴를 돌려 우연히 통과하는 일을 줄여요.
        for (int round = 0; round < 8; round++) {
            long id = ids.get(round).longValue();
            // 동시에 시작할 일 두 개를 목록에 담아요. (문법) () -> ... 는 람다예요. 이름 없이 짧게 쓴 메서드예요.
            // 첫 번째 일은 판 번호 0 으로 답을 저장하는 거예요.
            List<Callable<Object>> jobs = new ArrayList<>();
            jobs.add(() -> interviewService.saveAnswer(userId, id, "동시에 저장한 답", 0));
            // 두 번째 일은 판 번호 0 으로 질문을 지우는 거예요. 성공하면 "deleted" 라는 글자를 결과로 돌려줘요.
            jobs.add(() -> {
                interviewService.deleteQuestion(userId, id, 0);
                return "deleted";
            });
            // Together.run 이 두 일을 거의 같은 순간에 출발시켜요. 일이 던진 예외는 실패로 치지 않고 결과에 담겨요.
            List<Object> results = Together.run(jobs);
            // 저장이 성공했으면 결과가 질문 카드(InterviewQuestion)예요. 지우기가 성공했으면 "deleted" 예요.
            boolean saved = results.get(0) instanceof InterviewQuestion;
            boolean deleted = "deleted".equals(results.get(1));
            // (문법) ^ 는 "둘 중 정확히 하나만 참"이에요. 둘 다 성공하거나 둘 다 실패하면 약속이 깨진 거예요.
            // .as(...) 는 실패했을 때 보여 줄 설명이에요. 몇 바퀴째인지와 결과를 알려 줘요.
            assertThat(saved ^ deleted).as("round %d: %s", round, results).isTrue();
            if (saved) {
                // 저장이 이겼다면 지우기는 규칙 예외(RuleException)를 받았어야 하고, 그 번호는 409 예요.
                assertThat(((RuleException) results.get(1)).getStatus().value()).isEqualTo(409);
                // 저장한 답이 DB 에 그대로 남아 있어야 해요.
                assertThat(questionRepository.findById(id).orElseThrow().getAnswer()).isEqualTo("동시에 저장한 답");
            } else {
                // 지우기가 이겼다면 저장은 "그런 질문이 없어요"(404)를 받았어야 하고, 질문은 DB 에서 사라졌어야 해요.
                assertThat(((RuleException) results.get(0)).getStatus().value()).isEqualTo(404);
                assertThat(questionRepository.findById(id)).isEmpty();
            }
        }
    }

}

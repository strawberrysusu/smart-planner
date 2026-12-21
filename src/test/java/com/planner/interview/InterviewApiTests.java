// ====================================================================================
// 이 파일 한눈에 보기: InterviewApiTests.java
// ====================================================================================
// [한마디로]
// 면접 연습 기능(기본 질문 받기, 질문 더하고 지우기, 답 저장, 연습 횟수)이 약속대로 움직이는지
// 확인하는 테스트 모음이에요. 식당으로 치면 가짜 손님을 여럿 보내서 주문이 제대로 처리되는지 보는 거예요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 기본 질문이 상황(교대 근무자, 학생 등)마다 준비되어 있고, 글자 수 규칙에 맞아요.
// - 처음 쓸 때 내 상황에 맞는 기본 질문이 딱 한 번만 복사돼요.
// - 질문을 더하고 지우는 규칙(빈 글 거절, 100자, 같은 질문 거절, 최대 50개)이 지켜져요.
// - 답을 저장할 때 오래된 화면의 저장이 새 답을 덮어쓰지 못해요. (판 번호로 막아요)
// - 연습 횟수와 마지막 연습 날이 기록돼요.
// - 남의 질문은 건드릴 수 없고, 로그인이나 확인용 머리글이 없으면 막혀요.
// - 같은 순간에 여러 요청이 와도 규칙이 깨지지 않아요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → InterviewController(주문 받는 직원) → InterviewService(주방) → DB(창고의 장부).
// 가짜 회원은 support 폴더의 TestAccounts 가 만들어 줘요.
//
// [이 파일에 나오는 낯선 말]
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - 판 번호(revision): 답이 저장될 때마다 1씩 올라가는 번호예요. 화면이 오래됐는지 알아내는 데 써요.
// - 기본(견본) 질문: 처음 쓰는 회원에게 나눠 주는 질문이에요. 상황별로 DB 표에 들어 있어요.
// - 시더(seeder): 서버가 켜질 때 기본 질문 표가 비어 있으면 채워 넣는 코드예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.interview 폴더(패키지)에 있어요. 면접 연습에 쓰는 코드를 모아 둔 곳이에요.
package com.planner.interview;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// static 이 붙은 것은 클래스 이름 없이 바로 쓰겠다는 뜻이에요.
// - HEADER: 요청에 붙이는 확인용 머리글의 이름(X-Requested-With)이에요.
// - assertThat: "결과가 이래야 한다"고 확인하는 도구예요.
// - get, post, put, delete: 가짜 요청의 종류를 만드는 도구예요.
// - jsonPath, status: 응답의 JSON 내용과 상태 코드를 확인하는 도구예요.
// - ZoneId: 시간대(서울 등)를 나타내는 자바 기본 도구예요. Callable 은 "나중에 실행할 일"이에요.
// - JsonPath: JSON 글자에서 `$.questions[0].id` 같은 길로 값을 꺼내는 도구예요.
// - Together: 여러 일을 같은 순간에 동시에 실행해 주는 테스트용 도구예요.
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;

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
import com.planner.common.Letters;
import com.planner.common.PresetCopy;
import com.planner.common.PresetCopyRepository;
import com.planner.common.RuleException;
import com.planner.support.TestAccounts;
import com.planner.support.Together;
import com.planner.user.Situation;

// [클래스 위의 이름표]
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요. 테스트가 끝나면 사라져요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class InterviewApiTests {

    // 연습한 날을 정할 때 쓰는 시간대예요. 서버가 쓰는 한국 시간(서울)과 맞춰 두었어요.
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    // 가짜 요청을 보내는 도구예요. @Autowired 는 "스프링이 만들어 둔 것을 여기에 넣어 달라"는 이름표예요.
    @Autowired
    private MockMvc mvc;

    // 주방(InterviewService)이에요. 같은 순간 요청 테스트에서 요청 주소를 거치지 않고 직접 불러요.
    @Autowired
    private InterviewService interviewService;

    // 회원이 가진 질문이 들어 있는 표를 읽는 창고 담당이에요. 결과를 DB 에서 직접 확인할 때 써요.
    @Autowired
    private InterviewQuestionRepository questionRepository;

    // 모든 회원에게 나눠 줄 기본 질문 표를 읽고 쓰는 창고 담당이에요.
    @Autowired
    private PresetInterviewQuestionRepository presetRepository;

    // 서버가 켜질 때 기본 질문 표를 채우는 코드예요. 다시 돌려도 안전한지 확인하는 데 써요.
    @Autowired
    private PresetInterviewSeeder seeder;

    // "이 회원은 기본 질문을 이미 받았다"는 도장을 찍어 두는 표를 읽는 창고 담당이에요.
    @Autowired
    private PresetCopyRepository presetCopyRepository;

    // [도우미] 가짜 요청 하나를 보내요. 아래 테스트들이 같은 준비를 되풀이하지 않게 모아 둔 거예요.
    // 받는 것: 요청 종류와 주소, 로그인한 세션(번호표), JSON 본문. 돌려주는 것: 응답을 확인할 상자예요.
    private ResultActions send(MockHttpServletRequestBuilder request, MockHttpSession session, String body)
            throws Exception {
        // 번호표(세션)를 들고, 확인용 머리글(HEADER)을 붙여서, JSON 본문과 함께 요청을 보내요.
        // 머리글이 없으면 서버가 403 으로 막아요. (맨 아래 needsLoginAndHeader 테스트에서 확인해요)
        return mvc.perform(request.session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // [도우미] 처음 쓰기(기본 질문 복사)를 하고 받은 몸통(응답 글자)을 돌려줘요.
    private String start(MockHttpSession session) throws Exception {
        // 응답이 200(잘 됐어요)이어야 하고, 응답 본문을 글자로 꺼내 와요.
        return send(post("/api/interview/start"), session, "")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    // [도우미] 질문 하나를 더하는 요청을 보내요.
    private ResultActions addQuestion(MockHttpSession session, String question) throws Exception {
        return send(post("/api/interview/questions"), session, "{\"question\":\"" + question + "\"}");
    }

    // [도우미] 질문 id 의 답을 저장하는 요청을 보내요. revision 은 화면이 알고 있는 판 번호예요.
    private ResultActions saveAnswer(MockHttpSession session, long id, String answer, int revision) throws Exception {
        return send(put("/api/interview/questions/" + id + "/answer"), session,
                "{\"answer\":\"" + answer + "\",\"revision\":" + revision + "}");
    }

    // [도우미] 질문 id 를 "연습했어요"로 기록하는 요청을 보내요.
    private ResultActions practice(MockHttpSession session, long id) throws Exception {
        return send(post("/api/interview/questions/" + id + "/practice"), session, "");
    }

    // [도우미] 응답 JSON 글자에서 path(예: $.questions[0].id)의 숫자를 꺼내 long 으로 돌려줘요.
    private long idAt(String body, String path) {
        return ((Number) JsonPath.read(body, path)).longValue();
    }

    // [도우미] 이 세션으로 로그인한 회원의 번호(id)를 알아내요. 서버에 "나는 누구야"(/api/auth/me)를 물어요.
    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 상황마다 기본 질문이 준비되어 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 상황(Situation)마다 기본 질문이 8~10개 있고, 모두 화면 규칙에 맞는 글이며 같은 질문이
    // 두 번 없어요. 기본 질문 표에 이미 줄이 있으면 시더를 다시 돌려도 더 넣지 않아요.
    // [왜 이 테스트가 있나요] 새 상황을 만들고 기본 질문을 빼먹거나, 규칙을 어긴 질문을 넣는 실수를 잡아요.
    @Test
    void everySituationHasItsOwnPresetQuestions() {
        // (문법) for (A x : 목록) 은 목록의 칸을 하나씩 x 에 담아 가며 되풀이해요. enum 의 values() 는 모든 값이에요.
        for (Situation situation : Situation.values()) {
            // 1단계. 이 상황의 기본 질문을 정해진 순서(sortOrder)대로 DB 에서 꺼내요.
            List<PresetInterviewQuestion> rows = presetRepository.findBySituationOrderBySortOrderAsc(situation.name());
            // isBetween(8, 10): 값이 8 이상 10 이하인지 확인해요. 다르면 테스트가 실패해요.
            assertThat(rows.size()).isBetween(8, 10);
            // 이미 본 질문을 모아 두는 상자예요. 같은 질문이 두 번 나오는지 알아내는 데 써요.
            Set<String> seen = new HashSet<>();
            for (PresetInterviewQuestion row : rows) {
                // 화면 규칙(100자, 글자나 숫자 하나 이상)에 맞고, 같은 질문이 두 번 없다
                // Letters.count 는 사람이 보는 글자 수로 세어요. add 는 새로 넣으면 true, 이미 있으면 false 예요.
                assertThat(Letters.count(row.getQuestion())).isBetween(1, InterviewQuestion.QUESTION_MAX);
                assertThat(Letters.hasLetterOrDigit(row.getQuestion())).isTrue();
                assertThat(seen.add(row.getQuestion().toLowerCase())).isTrue();
            }
        }
        // 표에 이미 줄이 있으면 시더를 다시 돌려도 더 넣지 않는다
        // 2단계. 지금 줄 수를 적어 두고, 시더를 한 번 더 돌린 뒤에도 같은지 확인해요.
        long before = presetRepository.count();
        seeder.run(null);
        assertThat(presetRepository.count()).isEqualTo(before);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 처음 쓸 때 내 상황의 질문이 한 번만 복사된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 처음 쓰기를 누르면 내 상황의 기본 질문 10개가 내 질문으로 복사돼요. 다시 불러도 그대로이고,
    // 전부 지운 뒤 다시 불러도 기본 질문이 되살아나지 않아요. 상황이 다르면 질문도 달라요.
    // [왜 이 테스트가 있나요] 불러올 때마다 복사되어 질문이 늘어나거나, 지운 질문이 되살아나는 실수를 잡아요.
    // [따라가 보기] 1) 구직자 회원이 목록을 열면 아직 준비 전 2) 처음 쓰기를 하면 질문 10개 3) 또 해도 같음
    //   4) 전부 지우고 또 해도 0개 5) 교대 근무자는 다른 질문을 받아요.
    @Test
    void firstUseCopiesTheQuestionsOfMySituationOnce() throws Exception {
        // 설문까지 마친 가짜 회원(구직자, 혼자 쓰기)을 만들고 로그인해 둬요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-first@example.com", "면접", "JOB_SEEKER", "SOLO");

        // 1단계. 처음 쓰기 전의 목록: ready 는 false, 질문은 0개예요. 나머지 숫자는 서버가 알려 주는 제한값이에요.
        // jsonPath("$.ready") 는 응답 JSON 의 ready 칸이고, value(...) 는 그 값이 이래야 한다는 뜻이에요.
        mvc.perform(get("/api/interview").session(me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(false))
                .andExpect(jsonPath("$.questions.length()").value(0))
                // 서버가 알려 주는 한도: 질문 최대 50개, 질문 100자, 답 2000자예요.
                .andExpect(jsonPath("$.limit").value(50))
                .andExpect(jsonPath("$.questionMax").value(100))
                .andExpect(jsonPath("$.answerMax").value(2000));

        // 2단계. 처음 쓰기를 하고, 돌아온 JSON 이 약속한 모양인지 칸마다 확인해요.
        String first = start(me);
        assertThat((Boolean) JsonPath.read(first, "$.ready")).isTrue();
        assertThat((Integer) JsonPath.read(first, "$.questions.length()")).isEqualTo(10);
        assertThat((String) JsonPath.read(first, "$.questions[0].question")).isEqualTo("1분 동안 자기소개를 해 주세요.");
        // 복사한 질문은 아직 답이 없고, 판 번호와 연습 횟수는 0, 마지막 연습 날은 비어(null) 있어요.
        assertThat((String) JsonPath.read(first, "$.questions[0].answer")).isEmpty();
        assertThat((Integer) JsonPath.read(first, "$.questions[0].answerRevision")).isZero();
        assertThat((Integer) JsonPath.read(first, "$.questions[0].practiceCount")).isZero();
        assertThat((Object) JsonPath.read(first, "$.questions[0].lastPracticedOn")).isNull();

        // 한 번 더 불러도 그대로
        assertThat(start(me)).isEqualTo(first);

        // 다 지워도 처음 쓰기를 다시 불러서 기본 질문이 되살아나지 않는다
        // 3단계. 질문 id 를 전부 모아서 하나씩 지워요. 지울 때는 판 번호(revision)를 함께 보내야 해요.
        List<Number> ids = JsonPath.read(first, "$.questions[*].id");
        for (Number id : ids) {
            mvc.perform(delete("/api/interview/questions/" + id).param("revision", "0").session(me).header(HEADER, "fetch"))
                    .andExpect(status().isOk());
        }
        assertThat((Integer) JsonPath.read(start(me), "$.questions.length()")).isZero();

        // 상황이 다르면 질문도 다르다
        // 4단계. 교대 근무자 회원은 구직자와 다른 기본 질문을 받아요. (변수 이름 nurse 는 예시용이에요)
        MockHttpSession nurse = TestAccounts.surveyed(mvc, "int-first2@example.com", "교대", "SHIFT_WORKER", "SOLO");
        assertThat((String) JsonPath.read(start(nurse), "$.questions[1].question"))
                .isEqualTo("교대 근무를 하면서 생활 리듬은 어떻게 관리하나요?");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 복사할 기본 질문이 없으면 "받았다" 도장을 찍지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 견본 표를 비우고 서버를 다시 켜는 사이에 처음 연 사람: 복사할 것이 없으면
    // "받았다" 표시를 남기지 않아요. 그래서 나중에 다시 와서 처음 쓰기를 하면 기본 질문을 받아요.
    // [왜 이 테스트가 있나요] 도장만 찍히고 질문은 못 받은 회원이 영영 기본 질문을 못 받는 실수를 잡아요.
    // [따라가 보기] 1) 사무직 기본 질문을 잠깐 지워요 2) 처음 쓰기 → 준비 안 됨, 도장 0개
    //   3) 질문을 되돌려 놓아요 4) 다시 처음 쓰기 → 준비됨, 질문 9개
    @Test
    void nothingToCopyLeavesNoMarkSoALaterVisitStillGetsThePresets() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-empty@example.com", "빈견본", "OFFICE_WORKER", "SOLO");
        long userId = userIdOf(me);
        // 1단계. 사무직 기본 질문을 꺼내서, 지우기 전에 똑같은 새 객체로 복사본을 만들어 둬요.
        // (지운 뒤에 원래대로 되돌려 놓기 위해서예요. 다른 테스트가 이 질문을 쓰기 때문이에요)
        List<PresetInterviewQuestion> rows = presetRepository.findBySituationOrderBySortOrderAsc("OFFICE_WORKER");
        List<PresetInterviewQuestion> copies = new ArrayList<>();
        for (PresetInterviewQuestion row : rows) {
            copies.add(new PresetInterviewQuestion(row.getSituation(), row.getQuestion(), row.getSortOrder()));
        }
        presetRepository.deleteAll(rows);
        // (문법) try ~ finally 는 중간에 실패해도 finally 안의 코드는 꼭 실행한다는 뜻이에요.
        // 확인이 틀려서 테스트가 멈춰도 지운 질문을 꼭 되돌려 놓으려고 써요.
        try {
            // 2단계. 기본 질문이 없는 상태에서 처음 쓰기를 해요. 준비 안 됨, 질문 0개, 도장 0개여야 해요.
            String empty = start(me);
            assertThat((Boolean) JsonPath.read(empty, "$.ready")).isFalse();
            assertThat((Integer) JsonPath.read(empty, "$.questions.length()")).isZero();
            assertThat(presetCopyRepository.countByUserIdAndKind(userId, PresetCopy.INTERVIEW)).isZero();
        } finally {
            // 3단계. 지웠던 기본 질문을 원래대로 되돌려 놓아요.
            presetRepository.saveAll(copies);
        }
        // 4단계. 같은 회원이 다시 처음 쓰기를 하면 이번에는 기본 질문 9개를 받아요.
        String later = start(me);
        assertThat((Boolean) JsonPath.read(later, "$.ready")).isTrue();
        assertThat((String) JsonPath.read(later, "$.questions[0].question")).isEqualTo("지금 하고 있는 일을 1분 안에 소개해 주세요.");
        assertThat((Integer) JsonPath.read(later, "$.questions.length()")).isEqualTo(9);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 설문을 안 한 회원은 처음 쓰기를 할 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 설문(내 상황 고르기)을 마치지 않은 회원이 처음 쓰기를 하면 400(보낸 내용이
    // 잘못됐다는 뜻의 응답 번호)과 "설문을 먼저 마쳐 주세요." 문장이 돌아와요.
    // [왜 이 테스트가 있나요] 상황을 모르는 회원에게 엉뚱한 기본 질문이 가는 실수를 잡아요.
    @Test
    void startNeedsTheSurvey() throws Exception {
        // 설문 없이 가입과 로그인만 한 회원이에요.
        MockHttpSession me = TestAccounts.signUpAndLogin(mvc, "int-nosurvey@example.com", "설문전");
        send(post("/api/interview/start"), me, "")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("설문을 먼저 마쳐 주세요."));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 질문을 더하고 지울 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 질문을 더하면 201(새로 만들었어요)과 함께 목록 끝에 붙고, 앞뒤 공백은 잘려요.
    // 지우면 목록에서 빠져요. 이미 지운 질문을 또 지우거나 거기에 답 저장, 연습을 해도 404(없어요)예요.
    // [왜 이 테스트가 있나요] 다른 탭에서 먼저 지운 질문을 건드렸을 때 서버가 고장 나지 않는지 확인해요.
    // [따라가 보기] 1) 기본 질문 9개를 받아요 2) 질문을 더해 10개 3) 지워서 9개 4) 또 지우면 404
    @Test
    void addAndDeleteQuestions() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-crud@example.com", "더하기", "STUDENT", "SOLO");
        start(me);

        // 앞뒤에 공백을 붙여 보내요. 서버가 공백을 잘라서(strip) 저장해야 해요.
        String added = addQuestion(me, "  우리 학교를 고른 이유는?  ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.questions.length()").value(10))
                // 새 질문은 목록 맨 끝(열 번째 칸, 번호는 0부터라서 9)에 붙어요.
                .andExpect(jsonPath("$.questions[9].question").value("우리 학교를 고른 이유는?"))
                .andReturn().getResponse().getContentAsString();
        long id = idAt(added, "$.questions[9].id");

        // 방금 더한 질문을 지워요. 지우는 요청에는 판 번호(revision, 아직 답이 없으니 0)가 꼭 필요해요.
        mvc.perform(delete("/api/interview/questions/" + id).param("revision", "0").session(me).header(HEADER, "fetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions.length()").value(9));
        // 이미 지운 질문 (다른 탭에서 지운 경우)
        mvc.perform(delete("/api/interview/questions/" + id).param("revision", "0").session(me).header(HEADER, "fetch"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("질문을 찾을 수 없습니다."));
        // 지운 질문에 답을 저장하거나 연습 기록을 해도 같은 404 예요.
        saveAnswer(me, id, "늦은 답", 0).andExpect(status().isNotFound());
        practice(me, id).andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 잘못된 질문은 400 으로 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 공백뿐인 질문, 질문 칸이 없는 요청, 101자 질문, 글자나 숫자가 하나도 없는 질문은
    // 400 과 이유 문장으로 거절해요. 이모지가 섞인 100자는 통과해요. (사람이 보는 글자로 세요)
    // [왜 이 테스트가 있나요] 빈 질문이나 너무 긴 질문이 DB 에 들어가는 실수를 잡아요.
    @Test
    void rejectsBadQuestions() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-bad@example.com", "검사", "STUDENT", "SOLO");
        start(me);
        // 잘못된 요청 본문과, 그때 돌아와야 하는 문장의 짝이에요. (문법) String[][] 는 글자들의 목록을 담은 목록이에요.
        String[][] cases = {
                { "{\"question\":\"   \"}", "질문을 입력해 주세요." },
                { "{}", "질문을 입력해 주세요." },
                // 아래 둘은 101자 질문, 그리고 글자나 숫자 없이 기호만 있는 질문이에요.
                { "{\"question\":\"" + "가".repeat(101) + "\"}", "질문은 100자 이하여야 합니다." },
                { "{\"question\":\"???\"}", "질문에는 글자나 숫자가 하나 이상 있어야 합니다." },
                // 마지막은 눈에 안 보이는 빈 칸 문자 하나뿐인 질문이라서 같은 문장으로 거절돼요.
                { "{\"question\":\"ㅤ\"}", "질문에는 글자나 숫자가 하나 이상 있어야 합니다." },
        };
        // 짝마다 요청을 보내서 400 과 정해 둔 문장이 돌아오는지 확인해요. (c[0] 은 본문, c[1] 은 문장)
        for (String[] c : cases) {
            send(post("/api/interview/questions"), me, c[0])
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(c[1]));
        }
        // 이모지가 섞인 100자는 된다 (사람이 보는 글자로 센다)
        addQuestion(me, "질문" + "😀".repeat(98)).andExpect(status().isCreated());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 질문은 두 번 더할 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이미 있는 질문과 같은 글(영어 대소문자와 앞뒤 공백은 무시)을 더하면 409(이미 있는 것과
    // 부딪혔다는 뜻의 응답 번호)와 "이미 같은 질문이 있습니다." 문장이 돌아와요. 기본 질문과 같은 글도 마찬가지예요.
    // [왜 이 테스트가 있나요] 같은 질문이 목록에 여러 개 쌓이는 실수를 잡아요.
    @Test
    void sameQuestionTwiceIsRejected() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-same@example.com", "같은", "OFFICE_WORKER", "SOLO");
        start(me);
        addQuestion(me, "Why us?").andExpect(status().isCreated());
        // 대소문자와 앞뒤 공백만 다른 같은 질문이에요.
        addQuestion(me, " why US? ")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 같은 질문이 있습니다."));
        // 기본 질문과 같은 글
        addQuestion(me, "이직을 결심한 이유는 무엇인가요?").andExpect(status().isConflict());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 질문은 최대 50개다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 질문이 50개가 되면 더 더할 수 없고, 409 와 "질문은 50개까지 만들 수 있습니다." 가 돌아와요.
    // [왜 이 테스트가 있나요] 한 회원이 질문을 끝없이 늘려 DB 를 채우는 일을 막는 한도가 지켜지는지 봐요.
    @Test
    void atMostFiftyQuestions() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-max@example.com", "최대", "OFFICE_WORKER", "SOLO");
        start(me);
        // 기본 9개 + 41개 = 50개
        // 서로 다른 질문 41개를 더해서 정확히 50개를 채워요. 하나라도 거절되면 테스트가 실패해요.
        for (int i = 1; i <= 41; i++) {
            addQuestion(me, "내 질문 " + i).andExpect(status().isCreated());
        }
        // 51번째는 한도에 걸려서 409 로 거절돼요.
        addQuestion(me, "쉰한 번째 질문")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("질문은 50개까지 만들 수 있습니다."));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 오래된 화면의 답이 새 답을 덮어쓰지 못한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 답을 저장할 때 화면이 들고 있는 판 번호가 서버의 번호와 같아야 저장돼요. 저장될 때마다
    // 번호가 1씩 올라가요. 낡은 번호나 아직 없는 번호는 409 로 거절되고, 이미 저장된 답은 그대로예요.
    // 빈 답을 저장하면 적어 둔 답이 지워져요.
    // [왜 이 테스트가 있나요] 탭 두 개를 열어 둔 사람이 오래된 탭에서 저장하다가 새 답을 날리는 실수를 잡아요.
    // [따라가 보기] 1) 탭 A 가 번호 0 으로 저장 → 성공, 번호 1 2) 탭 B 가 낡은 번호 0 으로 저장 → 409
    //   3) 목록을 다시 보면 탭 A 의 답이 그대로 4) 번호 1 로 저장하면 성공, 번호 2
    @Test
    void anAnswerFromAStaleScreenDoesNotOverwriteANewerOne() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-answer@example.com", "답", "JOB_SEEKER", "SOLO");
        long id = idAt(start(me), "$.questions[0].id");

        // 탭 A와 탭 B가 둘 다 판 번호 0 을 받아 갔다. 탭 A가 먼저 저장한다
        // 앞뒤 공백은 서버가 잘라서 저장하고, 저장되면 판 번호가 0 에서 1 로 올라가요.
        saveAnswer(me, id, "  안녕하세요. 저는 꾸준함이 강점인 지원자입니다.  ", 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("안녕하세요. 저는 꾸준함이 강점인 지원자입니다."))
                .andExpect(jsonPath("$.answerRevision").value(1));
        // 탭 B가 낡은 번호 0 으로 저장하면 거절되고, 탭 A의 답은 그대로 남는다
        saveAnswer(me, id, "탭 B의 옛 화면에서 쓴 답", 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("다른 곳에서 이 답을 먼저 고쳤습니다. 최신 답을 불러온 뒤 다시 저장해 주세요."));
        // 목록을 새로 읽어서, 거절된 요청이 DB 의 답을 건드리지 않았는지 확인해요.
        mvc.perform(get("/api/interview").session(me))
                .andExpect(jsonPath("$.questions[0].answer").value("안녕하세요. 저는 꾸준함이 강점인 지원자입니다."))
                .andExpect(jsonPath("$.questions[0].answerRevision").value(1));
        // 다시 불러온 번호 1 로는 저장된다
        saveAnswer(me, id, "다시 불러온 뒤 고친 답", 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answerRevision").value(2));
        // 빈 답을 저장하면 적어 둔 답을 지운다
        saveAnswer(me, id, "   ", 2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value(""))
                .andExpect(jsonPath("$.answerRevision").value(3));
        // 번호가 앞서 있어도(아직 없는 번호) 거절
        saveAnswer(me, id, "미래의 번호", 9).andExpect(status().isConflict());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 답 저장의 글자 수와 빠진 칸 규칙
    // ------------------------------------------------------------------------------
    // [지키는 약속] 2001자 답은 400, 답 칸이나 판 번호 칸이 빠진 요청도 400 과 안내 문장이에요.
    // 2000자(이모지도 한 글자)는 저장되고, 줄바꿈도 그대로 남아요.
    // [왜 이 테스트가 있나요] 너무 긴 답이 DB 에 들어가거나, 판 번호 없이 저장되어 보호가 뚫리는 실수를 잡아요.
    @Test
    void answerRules() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-answer-rules@example.com", "답규칙", "STUDENT", "SOLO");
        long id = idAt(start(me), "$.questions[0].id");

        // 2001자는 한 글자 넘쳐서 거절돼요.
        saveAnswer(me, id, "가".repeat(2001), 0)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("답은 2000자 이하여야 합니다."));
        // saveAnswer 도우미는 두 칸을 다 채워 보내서, 칸이 빠진 요청은 send 로 직접 JSON 을 적어 보내요.
        // 답 칸이 없는 경우예요.
        send(put("/api/interview/questions/" + id + "/answer"), me, "{\"revision\":0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("답을 보내 주세요."));
        // 판 번호 칸이 없는 경우예요. 번호 없이 저장하게 두면 낡은 화면 보호가 뚫려서 막아요.
        send(put("/api/interview/questions/" + id + "/answer"), me, "{\"answer\":\"답\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("화면을 새로고침한 뒤 다시 저장해 주세요."));
        // 2000자는 된다. 이모지도 한 글자로 센다
        saveAnswer(me, id, "가".repeat(1000) + "😀".repeat(1000), 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answerRevision").value(1));
        // 줄바꿈도 그대로 남는다
        // 자바 글자 안의 역슬래시 두 개와 n 은 JSON 에서 "줄바꿈" 한 글자가 돼요. 돌아온 답에는 진짜 줄바꿈이 있어요.
        saveAnswer(me, id, "첫 줄\\n둘째 줄", 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("첫 줄\n둘째 줄"));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 연습하면 횟수가 늘고 그날이 기록된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 연습 요청을 보낼 때마다 그 질문의 연습 횟수가 1씩 늘고, 마지막 연습 날은 한국 날짜로
    // 기록돼요. 답의 판 번호는 바뀌지 않고, 연습하지 않은 질문은 0번에 날짜 없음이에요.
    // [왜 이 테스트가 있나요] 연습 기록이 엉뚱한 질문에 붙거나, 날짜가 외국 시간으로 적히는 실수를 잡아요.
    @Test
    void practiceCountsAndRemembersTheDay() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-practice@example.com", "연습", "JOB_SEEKER", "SOLO");
        long id = idAt(start(me), "$.questions[2].id");

        // 연습 전후의 한국 날짜를 적어 둬요. 테스트가 자정 무렵에 돌면 날짜가 바뀔 수 있어서 둘 다 받아요.
        String before = LocalDate.now(SEOUL).toString();
        // 첫 연습: 횟수 1, 판 번호는 그대로 0 이에요.
        practice(me, id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.practiceCount").value(1))
                .andExpect(jsonPath("$.answerRevision").value(0));
        // 두 번째 연습: 횟수 2. 응답 본문을 글자로 받아 두어 아래에서 날짜를 꺼내요.
        String body = practice(me, id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.practiceCount").value(2))
                .andReturn().getResponse().getContentAsString();
        String after = LocalDate.now(SEOUL).toString();
        // 마지막 연습 날은 한국 날짜 (자정을 넘는 순간에 돌면 둘 중 하나)
        // isIn(before, after): 값이 둘 중 하나와 같아야 해요.
        assertThat((String) JsonPath.read(body, "$.lastPracticedOn")).isIn(before, after);
        // 목록에서 다시 읽어도 연습한 질문은 2번, 연습 안 한 질문은 0번에 날짜 없음(null)이에요.
        mvc.perform(get("/api/interview").session(me))
                .andExpect(jsonPath("$.questions[2].practiceCount").value(2))
                .andExpect(jsonPath("$.questions[0].practiceCount").value(0))
                .andExpect(jsonPath("$.questions[0].lastPracticedOn").value(Matchers.nullValue()));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 남의 질문은 건드릴 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 다른 회원의 질문 번호로 답 저장, 연습, 지우기를 하면 404 예요. 존재하지 않는 번호도 404 이고,
    // 주인의 질문은 하나도 바뀌지 않아요.
    // [왜 이 테스트가 있나요] 번호만 바꿔 보내면 남의 질문을 고치거나 지울 수 있는 큰 구멍을 막고 있는지 확인해요.
    // [따라가 보기] 1) 주인과 남이 각자 처음 쓰기 2) 남이 주인의 질문 번호로 요청 3) 모두 404
    //   4) 주인의 목록을 다시 읽으면 처음과 똑같아요.
    @Test
    void cannotTouchSomeoneElsesQuestions() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "int-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "int-other@example.com", "남", "STUDENT", "SOLO");
        // 둘 다 처음 쓰기를 해서 질문을 받아 두고, 주인의 첫 질문 번호를 적어 둬요.
        String ownerBody = start(owner);
        start(other);
        long ownersQuestion = idAt(ownerBody, "$.questions[0].id");

        // 남(other)의 번호표로 주인의 질문 번호를 불러요. 서버는 "그런 질문은 없다"고 답해야 해요.
        saveAnswer(other, ownersQuestion, "남의 답", 0)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("질문을 찾을 수 없습니다."));
        practice(other, ownersQuestion).andExpect(status().isNotFound());
        // 지우기도 남의 질문이면 404 예요.
        mvc.perform(delete("/api/interview/questions/" + ownersQuestion).param("revision", "0").session(other).header(HEADER, "fetch"))
                .andExpect(status().isNotFound());
        // 아예 없는 번호도 똑같이 404 라서, 남의 질문이 있는지 없는지 알 수 없어요.
        practice(other, 99_999_999L).andExpect(status().isNotFound());

        // 주인의 질문은 그대로
        // 주인의 목록을 다시 읽은 글자가 처음 받은 글자와 완전히 같으면 아무것도 바뀌지 않은 거예요.
        assertThat(mvc.perform(get("/api/interview").session(owner)).andReturn().getResponse().getContentAsString())
                .isEqualTo(ownerBody);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 순간에 여러 요청이 와도 규칙이 지켜진다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 한 회원의 요청이 같은 순간에 몰려도 다섯 가지가 지켜져요.
    // 1) 처음 쓰기를 4번 동시에 해도 기본 질문은 한 번만 복사돼요. 2) 48개에서 서로 다른 질문 4개를 동시에
    // 더하면 50개에서 멈춰요. 3) 같은 질문을 동시에 두 번 더하면 하나만 들어가요. 4) 같은 판 번호로 답을
    // 동시에 저장하면 하나만 성공하고 하나는 409 예요. 5) 연습 기록 5번을 동시에 해도 5번 다 세어져요.
    // [왜 이 테스트가 있나요] 한 줄씩 차례로 보내는 테스트로는 안 보이는, 동시에 와서 생기는 실수(한도 초과,
    // 중복 저장, 덮어쓰기, 횟수 누락)를 잡아요. 주방은 회원 줄을 잠그고 일해서 이 약속을 지켜요.
    // [따라가 보기] 위 1)~5) 를 아래 주석의 번호 순서대로 해 봐요.
    @Test
    void requestsAtTheSameMomentKeepTheRules() throws Exception {
        long userId = userIdOf(TestAccounts.surveyed(mvc, "int-race@example.com", "동시", "STUDENT", "SOLO"));

        // 처음 쓰기를 같은 순간에 4번 -> 한 번만 복사된다
        // (문법) () -> { ... } 는 이름 없는 짧은 메서드(람다)예요. 여기서는 "주방의 start 를 부르는 일" 하나예요.
        // Together.run 은 그 일들을 서로 다른 일꾼(스레드)에게 맡겨서 같은 순간에 출발시키는 도구예요.
        List<Callable<Object>> starts = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            starts.add(() -> {
                interviewService.start(userId);
                return "ok";
            });
        }
        // 4개 모두 "ok" 로 끝나야 하고, 질문은 9개(중복 복사 없음), "받았다" 도장은 1개여야 해요.
        assertThat(Together.run(starts)).containsOnly("ok");
        assertThat(questionRepository.countByUserId(userId)).isEqualTo(9);
        assertThat(presetCopyRepository.countByUserIdAndKind(userId, PresetCopy.INTERVIEW)).isEqualTo(1);

        // 48개에서 서로 다른 질문 4개를 같은 순간에 -> 50개에서 멈춘다
        // 기본 9개에 39개를 차례로 더하면 48개가 돼요.
        for (int i = 1; i <= 39; i++) {
            interviewService.addQuestion(userId, "채움 질문 " + i);
        }
        // 자리가 2개뿐인데 4개가 동시에 들어오려 해요. 아래 add 도우미는 성공하면 "ok" 를 돌려줘요.
        List<Object> results = Together.run(List.of(
                () -> add(userId, "가?"),
                () -> add(userId, "나?"),
                () -> add(userId, "다?"),
                () -> add(userId, "라?")));
        // 총 50개에서 멈추고, 성공은 정확히 2개, 나머지 2개는 한도에 걸려 예외로 끝나요.
        assertThat(questionRepository.countByUserId(userId)).isEqualTo(50);
        assertThat(results.stream().filter("ok"::equals).count()).isEqualTo(2);

        // 같은 질문을 같은 순간에 두 번 (하나 지운 뒤) -> 하나만
        // 50개가 꽉 찼으니 마지막 질문을 하나 지워서 자리를 만들어요. (판 번호 0)
        long last = questionRepository.findByUserIdOrderByIdAsc(userId).get(49).getId();
        interviewService.deleteQuestion(userId, last, 0);
        Together.run(List.of(() -> add(userId, "같은 질문"), () -> add(userId, "같은 질문")));
        // 목록에서 이 글과 같은 질문이 몇 개인지 세요. 하나여야 해요.
        long same = questionRepository.findByUserIdOrderByIdAsc(userId).stream()
                .filter(q -> q.getQuestion().equals("같은 질문")).count();
        assertThat(same).isEqualTo(1);

        // 같은 판 번호로 답 저장을 같은 순간에 두 번 (탭 두 개에서 동시에 저장) -> 하나만 저장되고 하나는 409
        // 첫 번째 질문을 골라서 10번 되풀이해요. 한 번만 해서는 운 좋게 순서가 어긋나 통과할 수 있어서예요.
        long first = questionRepository.findByUserIdOrderByIdAsc(userId).get(0).getId();
        for (int round = 0; round < 10; round++) {
            // 지금 DB 에 있는 판 번호를 읽고, 탭 A 와 탭 B 가 둘 다 이 번호를 들고 저장한다고 가정해요.
            int revision = questionRepository.findById(first).orElseThrow().getAnswerRevision();
            String a = "탭 A의 답 " + round;
            String b = "탭 B의 답 " + round;
            // 두 저장을 같은 순간에 출발시키고, 각자 저장한 답(성공)이나 예외(실패)를 결과로 모아요.
            List<Object> saved = Together.run(List.of(
                    () -> interviewService.saveAnswer(userId, first, a, revision).getAnswer(),
                    () -> interviewService.saveAnswer(userId, first, b, revision).getAnswer()));
            // 한쪽은 RuleException(규칙을 어겼다는 예외, 409)으로 끝나야 하고, 판 번호는 딱 1만 올라가야 해요.
            assertThat(saved.stream().filter(r -> r instanceof RuleException).count()).isEqualTo(1);
            InterviewQuestion now = questionRepository.findById(first).orElseThrow();
            assertThat(now.getAnswerRevision()).isEqualTo(revision + 1);
            // 남은 답은 이긴 쪽의 답
            assertThat(saved).contains(now.getAnswer());
        }

        // 연습 기록을 같은 순간에 5번 -> 5번 모두 센다 (잃어버리는 횟수가 없다)
        List<Callable<Object>> practices = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            practices.add(() -> interviewService.practice(userId, first).getPracticeCount());
        }
        Together.run(practices);
        assertThat(questionRepository.findById(first).orElseThrow().getPracticeCount()).isEqualTo(5);
    }

    // [도우미] 질문 하나를 주방에 직접 더하고, 성공하면 "ok" 를 돌려줘요. 위의 동시 테스트가 써요.
    // (문법) 한도나 중복에 걸리면 예외가 나서 "ok" 에 닿지 못하고, Together 가 그 예외를 결과로 담아 줘요.
    private Object add(long userId, String question) {
        interviewService.addQuestion(userId, question);
        return "ok";
    }

    // ------------------------------------------------------------------------------
    // 테스트: 로그인과 확인용 머리글이 없으면 막힌다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 로그인하지 않고 목록을 부르면 401(로그인이 필요해요)이에요. 로그인했어도 확인용 머리글
    // (X-Requested-With)이 없는 글쓰기 요청(POST)은 403(허용되지 않는 요청)이에요. 읽기(GET)는 머리글 없이 돼요.
    // [왜 이 테스트가 있나요] 문지기(인터셉터)가 면접 연습 주소도 지키고 있는지 확인해요.
    @Test
    void needsLoginAndHeader() throws Exception {
        // 번호표(세션) 없이 부르면 401 이에요.
        mvc.perform(get("/api/interview")).andExpect(status().isUnauthorized());

        // 로그인은 했지만 머리글 없이 POST 를 보내면 403 이에요. 처음 쓰기가 실행되지 않았으니 ready 는 false 예요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-guard@example.com", "문지기", "STUDENT", "SOLO");
        mvc.perform(post("/api/interview/start").session(me)).andExpect(status().isForbidden());
        mvc.perform(get("/api/interview").session(me)).andExpect(jsonPath("$.ready").value(false));
    }


    @Test
    void retriesCreationOnce() throws Exception {
        var me = TestAccounts.surveyed(mvc, "interview-retry@example.com", "회원", "JOB_SEEKER", "SOLO");
        start(me);
        String path = "/api/interview/questions";
        String body = "{\"question\":\"재시도 예시\",\"requestId\":\"retry-1\"}";
        send(post(path), me, body).andExpect(status().isCreated());
        send(post(path), me, body).andExpect(status().isOk());
        send(post(path), me, body.replace("예시", "수정")).andExpect(status().isConflict());
    }
}

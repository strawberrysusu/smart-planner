package com.planner.interview;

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

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class InterviewApiTests {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private InterviewService interviewService;

    @Autowired
    private InterviewQuestionRepository questionRepository;

    @Autowired
    private PresetInterviewQuestionRepository presetRepository;

    @Autowired
    private PresetInterviewSeeder seeder;

    @Autowired
    private PresetCopyRepository presetCopyRepository;

    private ResultActions send(MockHttpServletRequestBuilder request, MockHttpSession session, String body)
            throws Exception {
        return mvc.perform(request.session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // 처음 쓰기(기본 질문 복사)를 하고 받은 몸통
    private String start(MockHttpSession session) throws Exception {
        return send(post("/api/interview/start"), session, "")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private ResultActions addQuestion(MockHttpSession session, String question) throws Exception {
        return send(post("/api/interview/questions"), session, "{\"question\":\"" + question + "\"}");
    }

    private ResultActions saveAnswer(MockHttpSession session, long id, String answer, int revision) throws Exception {
        return send(put("/api/interview/questions/" + id + "/answer"), session,
                "{\"answer\":\"" + answer + "\",\"revision\":" + revision + "}");
    }

    private ResultActions practice(MockHttpSession session, long id) throws Exception {
        return send(post("/api/interview/questions/" + id + "/practice"), session, "");
    }

    private long idAt(String body, String path) {
        return ((Number) JsonPath.read(body, path)).longValue();
    }

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    @Test
    void everySituationHasItsOwnPresetQuestions() {
        for (Situation situation : Situation.values()) {
            List<PresetInterviewQuestion> rows = presetRepository.findBySituationOrderBySortOrderAsc(situation.name());
            assertThat(rows.size()).isBetween(8, 10);
            Set<String> seen = new HashSet<>();
            for (PresetInterviewQuestion row : rows) {
                // 화면 규칙(100자, 글자나 숫자 하나 이상)에 맞고, 같은 질문이 두 번 없다
                assertThat(Letters.count(row.getQuestion())).isBetween(1, InterviewQuestion.QUESTION_MAX);
                assertThat(Letters.hasLetterOrDigit(row.getQuestion())).isTrue();
                assertThat(seen.add(row.getQuestion().toLowerCase())).isTrue();
            }
        }
        // 표에 이미 줄이 있으면 시더를 다시 돌려도 더 넣지 않는다
        long before = presetRepository.count();
        seeder.run(null);
        assertThat(presetRepository.count()).isEqualTo(before);
    }

    @Test
    void firstUseCopiesTheQuestionsOfMySituationOnce() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-first@example.com", "면접", "JOB_SEEKER", "SOLO");

        mvc.perform(get("/api/interview").session(me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(false))
                .andExpect(jsonPath("$.questions.length()").value(0))
                .andExpect(jsonPath("$.limit").value(50))
                .andExpect(jsonPath("$.questionMax").value(100))
                .andExpect(jsonPath("$.answerMax").value(2000));

        String first = start(me);
        assertThat((Boolean) JsonPath.read(first, "$.ready")).isTrue();
        assertThat((Integer) JsonPath.read(first, "$.questions.length()")).isEqualTo(10);
        assertThat((String) JsonPath.read(first, "$.questions[0].question")).isEqualTo("1분 동안 자기소개를 해 주세요.");
        assertThat((String) JsonPath.read(first, "$.questions[0].answer")).isEmpty();
        assertThat((Integer) JsonPath.read(first, "$.questions[0].answerRevision")).isZero();
        assertThat((Integer) JsonPath.read(first, "$.questions[0].practiceCount")).isZero();
        assertThat((Object) JsonPath.read(first, "$.questions[0].lastPracticedOn")).isNull();

        // 한 번 더 불러도 그대로
        assertThat(start(me)).isEqualTo(first);

        // 다 지워도 처음 쓰기를 다시 불러서 기본 질문이 되살아나지 않는다
        List<Number> ids = JsonPath.read(first, "$.questions[*].id");
        for (Number id : ids) {
            mvc.perform(delete("/api/interview/questions/" + id).param("revision", "0").session(me).header(HEADER, "fetch"))
                    .andExpect(status().isOk());
        }
        assertThat((Integer) JsonPath.read(start(me), "$.questions.length()")).isZero();

        // 상황이 다르면 질문도 다르다
        MockHttpSession nurse = TestAccounts.surveyed(mvc, "int-first2@example.com", "교대", "SHIFT_WORKER", "SOLO");
        assertThat((String) JsonPath.read(start(nurse), "$.questions[1].question"))
                .isEqualTo("교대 근무를 하면서 생활 리듬은 어떻게 관리하나요?");
    }

    // 견본 표를 비우고 서버를 다시 켜는 사이에 처음 연 사람: 복사할 것이 없으면 "받았다" 표시를 남기지 않는다
    @Test
    void nothingToCopyLeavesNoMarkSoALaterVisitStillGetsThePresets() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-empty@example.com", "빈견본", "OFFICE_WORKER", "SOLO");
        long userId = userIdOf(me);
        List<PresetInterviewQuestion> rows = presetRepository.findBySituationOrderBySortOrderAsc("OFFICE_WORKER");
        List<PresetInterviewQuestion> copies = new ArrayList<>();
        for (PresetInterviewQuestion row : rows) {
            copies.add(new PresetInterviewQuestion(row.getSituation(), row.getQuestion(), row.getSortOrder()));
        }
        presetRepository.deleteAll(rows);
        try {
            String empty = start(me);
            assertThat((Boolean) JsonPath.read(empty, "$.ready")).isFalse();
            assertThat((Integer) JsonPath.read(empty, "$.questions.length()")).isZero();
            assertThat(presetCopyRepository.countByUserIdAndKind(userId, PresetCopy.INTERVIEW)).isZero();
        } finally {
            presetRepository.saveAll(copies);
        }
        String later = start(me);
        assertThat((Boolean) JsonPath.read(later, "$.ready")).isTrue();
        assertThat((String) JsonPath.read(later, "$.questions[0].question")).isEqualTo("지금 하고 있는 일을 1분 안에 소개해 주세요.");
        assertThat((Integer) JsonPath.read(later, "$.questions.length()")).isEqualTo(9);
    }

    @Test
    void startNeedsTheSurvey() throws Exception {
        MockHttpSession me = TestAccounts.signUpAndLogin(mvc, "int-nosurvey@example.com", "설문전");
        send(post("/api/interview/start"), me, "")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("설문을 먼저 마쳐 주세요."));
    }

    @Test
    void addAndDeleteQuestions() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-crud@example.com", "더하기", "STUDENT", "SOLO");
        start(me);

        String added = addQuestion(me, "  우리 학교를 고른 이유는?  ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.questions.length()").value(10))
                .andExpect(jsonPath("$.questions[9].question").value("우리 학교를 고른 이유는?"))
                .andReturn().getResponse().getContentAsString();
        long id = idAt(added, "$.questions[9].id");

        mvc.perform(delete("/api/interview/questions/" + id).param("revision", "0").session(me).header(HEADER, "fetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.questions.length()").value(9));
        // 이미 지운 질문 (다른 탭에서 지운 경우)
        mvc.perform(delete("/api/interview/questions/" + id).param("revision", "0").session(me).header(HEADER, "fetch"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("질문을 찾을 수 없습니다."));
        saveAnswer(me, id, "늦은 답", 0).andExpect(status().isNotFound());
        practice(me, id).andExpect(status().isNotFound());
    }

    @Test
    void rejectsBadQuestions() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-bad@example.com", "검사", "STUDENT", "SOLO");
        start(me);
        String[][] cases = {
                { "{\"question\":\"   \"}", "질문을 입력해 주세요." },
                { "{}", "질문을 입력해 주세요." },
                { "{\"question\":\"" + "가".repeat(101) + "\"}", "질문은 100자 이하여야 합니다." },
                { "{\"question\":\"???\"}", "질문에는 글자나 숫자가 하나 이상 있어야 합니다." },
                { "{\"question\":\"ㅤ\"}", "질문에는 글자나 숫자가 하나 이상 있어야 합니다." },
        };
        for (String[] c : cases) {
            send(post("/api/interview/questions"), me, c[0])
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(c[1]));
        }
        // 이모지가 섞인 100자는 된다 (사람이 보는 글자로 센다)
        addQuestion(me, "질문" + "😀".repeat(98)).andExpect(status().isCreated());
    }

    @Test
    void sameQuestionTwiceIsRejected() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-same@example.com", "같은", "OFFICE_WORKER", "SOLO");
        start(me);
        addQuestion(me, "Why us?").andExpect(status().isCreated());
        addQuestion(me, " why US? ")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 같은 질문이 있습니다."));
        // 기본 질문과 같은 글
        addQuestion(me, "이직을 결심한 이유는 무엇인가요?").andExpect(status().isConflict());
    }

    @Test
    void atMostFiftyQuestions() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-max@example.com", "최대", "OFFICE_WORKER", "SOLO");
        start(me);
        // 기본 9개 + 41개 = 50개
        for (int i = 1; i <= 41; i++) {
            addQuestion(me, "내 질문 " + i).andExpect(status().isCreated());
        }
        addQuestion(me, "쉰한 번째 질문")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("질문은 50개까지 만들 수 있습니다."));
    }

    @Test
    void anAnswerFromAStaleScreenDoesNotOverwriteANewerOne() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-answer@example.com", "답", "JOB_SEEKER", "SOLO");
        long id = idAt(start(me), "$.questions[0].id");

        // 탭 A와 탭 B가 둘 다 판 번호 0 을 받아 갔다. 탭 A가 먼저 저장한다
        saveAnswer(me, id, "  안녕하세요. 저는 꾸준함이 강점인 지원자입니다.  ", 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("안녕하세요. 저는 꾸준함이 강점인 지원자입니다."))
                .andExpect(jsonPath("$.answerRevision").value(1));
        // 탭 B가 낡은 번호 0 으로 저장하면 거절되고, 탭 A의 답은 그대로 남는다
        saveAnswer(me, id, "탭 B의 옛 화면에서 쓴 답", 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("다른 곳에서 이 답을 먼저 고쳤습니다. 최신 답을 불러온 뒤 다시 저장해 주세요."));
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

    @Test
    void answerRules() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-answer-rules@example.com", "답규칙", "STUDENT", "SOLO");
        long id = idAt(start(me), "$.questions[0].id");

        saveAnswer(me, id, "가".repeat(2001), 0)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("답은 2000자 이하여야 합니다."));
        send(put("/api/interview/questions/" + id + "/answer"), me, "{\"revision\":0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("답을 보내 주세요."));
        send(put("/api/interview/questions/" + id + "/answer"), me, "{\"answer\":\"답\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("화면을 새로고침한 뒤 다시 저장해 주세요."));
        // 2000자는 된다. 이모지도 한 글자로 센다
        saveAnswer(me, id, "가".repeat(1000) + "😀".repeat(1000), 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answerRevision").value(1));
        // 줄바꿈도 그대로 남는다
        saveAnswer(me, id, "첫 줄\\n둘째 줄", 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("첫 줄\n둘째 줄"));
    }

    @Test
    void practiceCountsAndRemembersTheDay() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "int-practice@example.com", "연습", "JOB_SEEKER", "SOLO");
        long id = idAt(start(me), "$.questions[2].id");

        String before = LocalDate.now(SEOUL).toString();
        practice(me, id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.practiceCount").value(1))
                .andExpect(jsonPath("$.answerRevision").value(0));
        String body = practice(me, id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.practiceCount").value(2))
                .andReturn().getResponse().getContentAsString();
        String after = LocalDate.now(SEOUL).toString();
        // 마지막 연습 날은 한국 날짜 (자정을 넘는 순간에 돌면 둘 중 하나)
        assertThat((String) JsonPath.read(body, "$.lastPracticedOn")).isIn(before, after);
        mvc.perform(get("/api/interview").session(me))
                .andExpect(jsonPath("$.questions[2].practiceCount").value(2))
                .andExpect(jsonPath("$.questions[0].practiceCount").value(0))
                .andExpect(jsonPath("$.questions[0].lastPracticedOn").value(Matchers.nullValue()));
    }

    @Test
    void cannotTouchSomeoneElsesQuestions() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "int-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "int-other@example.com", "남", "STUDENT", "SOLO");
        String ownerBody = start(owner);
        start(other);
        long ownersQuestion = idAt(ownerBody, "$.questions[0].id");

        saveAnswer(other, ownersQuestion, "남의 답", 0)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("질문을 찾을 수 없습니다."));
        practice(other, ownersQuestion).andExpect(status().isNotFound());
        mvc.perform(delete("/api/interview/questions/" + ownersQuestion).param("revision", "0").session(other).header(HEADER, "fetch"))
                .andExpect(status().isNotFound());
        practice(other, 99_999_999L).andExpect(status().isNotFound());

        // 주인의 질문은 그대로
        assertThat(mvc.perform(get("/api/interview").session(owner)).andReturn().getResponse().getContentAsString())
                .isEqualTo(ownerBody);
    }

    @Test
    void requestsAtTheSameMomentKeepTheRules() throws Exception {
        long userId = userIdOf(TestAccounts.surveyed(mvc, "int-race@example.com", "동시", "STUDENT", "SOLO"));

        // 처음 쓰기를 같은 순간에 4번 -> 한 번만 복사된다
        List<Callable<Object>> starts = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            starts.add(() -> {
                interviewService.start(userId);
                return "ok";
            });
        }
        assertThat(Together.run(starts)).containsOnly("ok");
        assertThat(questionRepository.countByUserId(userId)).isEqualTo(9);
        assertThat(presetCopyRepository.countByUserIdAndKind(userId, PresetCopy.INTERVIEW)).isEqualTo(1);

        // 48개에서 서로 다른 질문 4개를 같은 순간에 -> 50개에서 멈춘다
        for (int i = 1; i <= 39; i++) {
            interviewService.addQuestion(userId, "채움 질문 " + i);
        }
        List<Object> results = Together.run(List.of(
                () -> add(userId, "가?"),
                () -> add(userId, "나?"),
                () -> add(userId, "다?"),
                () -> add(userId, "라?")));
        assertThat(questionRepository.countByUserId(userId)).isEqualTo(50);
        assertThat(results.stream().filter("ok"::equals).count()).isEqualTo(2);

        // 같은 질문을 같은 순간에 두 번 (하나 지운 뒤) -> 하나만
        long last = questionRepository.findByUserIdOrderByIdAsc(userId).get(49).getId();
        interviewService.deleteQuestion(userId, last, 0);
        Together.run(List.of(() -> add(userId, "같은 질문"), () -> add(userId, "같은 질문")));
        long same = questionRepository.findByUserIdOrderByIdAsc(userId).stream()
                .filter(q -> q.getQuestion().equals("같은 질문")).count();
        assertThat(same).isEqualTo(1);

        // 같은 판 번호로 답 저장을 같은 순간에 두 번 (탭 두 개에서 동시에 저장) -> 하나만 저장되고 하나는 409
        long first = questionRepository.findByUserIdOrderByIdAsc(userId).get(0).getId();
        for (int round = 0; round < 10; round++) {
            int revision = questionRepository.findById(first).orElseThrow().getAnswerRevision();
            String a = "탭 A의 답 " + round;
            String b = "탭 B의 답 " + round;
            List<Object> saved = Together.run(List.of(
                    () -> interviewService.saveAnswer(userId, first, a, revision).getAnswer(),
                    () -> interviewService.saveAnswer(userId, first, b, revision).getAnswer()));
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

    private Object add(long userId, String question) {
        interviewService.addQuestion(userId, question);
        return "ok";
    }

    @Test
    void needsLoginAndHeader() throws Exception {
        mvc.perform(get("/api/interview")).andExpect(status().isUnauthorized());

        MockHttpSession me = TestAccounts.surveyed(mvc, "int-guard@example.com", "문지기", "STUDENT", "SOLO");
        mvc.perform(post("/api/interview/start").session(me)).andExpect(status().isForbidden());
        mvc.perform(get("/api/interview").session(me)).andExpect(jsonPath("$.ready").value(false));
    }

}

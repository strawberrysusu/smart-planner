package com.planner.interview;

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

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class InterviewDeleteRevisionTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private InterviewService interviewService;

    @Autowired
    private InterviewQuestionRepository questionRepository;

    private long firstQuestion(MockHttpSession session) throws Exception {
        String body = mvc.perform(post("/api/interview/start").session(session).header(HEADER, "fetch"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.questions[0].id")).longValue();
    }

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    @Test
    void anOldScreenCannotDeleteAnAnswerItNeverSaw() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "iv-del-old@example.com", "옛화면", "JOB_SEEKER", "SOLO");
        long id = firstQuestion(me);

        mvc.perform(put("/api/interview/questions/" + id + "/answer").session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"다른 탭의 소중한 답\",\"revision\":0}"))
                .andExpect(status().isOk());

        mvc.perform(delete("/api/interview/questions/" + id).param("revision", "0").session(me).header(HEADER, "fetch"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(InterviewService.ANSWER_CHANGED));
        assertThat(questionRepository.findById(id).orElseThrow().getAnswer()).isEqualTo("다른 탭의 소중한 답");

        mvc.perform(delete("/api/interview/questions/" + id).param("revision", "1").session(me).header(HEADER, "fetch"))
                .andExpect(status().isOk());
        assertThat(questionRepository.findById(id)).isEmpty();
    }

    @Test
    void deletingNeedsTheRevisionTheScreenSaw() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "iv-del-norev@example.com", "번호없음", "JOB_SEEKER", "SOLO");
        long id = firstQuestion(me);

        mvc.perform(delete("/api/interview/questions/" + id).session(me).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/interview/questions/" + id).param("revision", "x").session(me).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        assertThat(questionRepository.findById(id)).isPresent();
        mvc.perform(post("/api/interview/questions/" + id + "/practice").session(me).header(HEADER, "fetch"))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/interview/questions/" + id).param("revision", "0").session(me).header(HEADER, "fetch"))
                .andExpect(status().isOk());
    }

    @Test
    void saveAndDeleteAtTheSameMomentNeverLoseTheSavedAnswer() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "iv-del-race@example.com", "동시", "JOB_SEEKER", "SOLO");
        long userId = userIdOf(me);
        String body = mvc.perform(post("/api/interview/start").session(me).header(HEADER, "fetch"))
                .andReturn().getResponse().getContentAsString();
        List<Number> ids = JsonPath.read(body, "$.questions[*].id");

        for (int round = 0; round < 8; round++) {
            long id = ids.get(round).longValue();
            List<Callable<Object>> jobs = new ArrayList<>();
            jobs.add(() -> interviewService.saveAnswer(userId, id, "동시에 저장한 답", 0));
            jobs.add(() -> {
                interviewService.deleteQuestion(userId, id, 0);
                return "deleted";
            });
            List<Object> results = Together.run(jobs);
            boolean saved = results.get(0) instanceof InterviewQuestion;
            boolean deleted = "deleted".equals(results.get(1));
            assertThat(saved ^ deleted).as("round %d: %s", round, results).isTrue();
            if (saved) {
                assertThat(((RuleException) results.get(1)).getStatus().value()).isEqualTo(409);
                assertThat(questionRepository.findById(id).orElseThrow().getAnswer()).isEqualTo("동시에 저장한 답");
            } else {
                assertThat(((RuleException) results.get(0)).getStatus().value()).isEqualTo(404);
                assertThat(questionRepository.findById(id)).isEmpty();
            }
        }
    }

}

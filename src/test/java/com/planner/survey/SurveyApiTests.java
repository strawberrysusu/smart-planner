package com.planner.survey;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.List;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.planner.label.Label;
import com.planner.label.LabelRepository;
import com.planner.support.TestAccounts;
import com.planner.user.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class SurveyApiTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private LabelRepository labelRepository;

    @Test
    void optionsListEverySituationWithItsPresetLabels() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "survey-options@example.com", "옵션");

        mvc.perform(get("/api/survey/options").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situations.length()").value(4))
                .andExpect(jsonPath("$.situations[0].code").value("SHIFT_WORKER"))
                .andExpect(jsonPath("$.situations[0].name").value("교대 근무"))
                .andExpect(jsonPath("$.situations[0].labels[0].name").value("데이"))
                .andExpect(jsonPath("$.situations[0].labels.length()").value(6))
                .andExpect(jsonPath("$.situations[1].labels[0].name").value("수업"));
    }

    @Test
    void newUserHasNoSurveyAnswerUntilSubmitted() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "survey-new@example.com", "새회원");

        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situation").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.useType").value(Matchers.nullValue()));

        mvc.perform(post("/api/survey")
                        .session(session)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"situation\":\"STUDENT\",\"useType\":\"TEAM\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situation").value("STUDENT"))
                .andExpect(jsonPath("$.useType").value("TEAM"));

        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(jsonPath("$.situation").value("STUDENT"));

        // 설문을 마치면 대학생의 기본 라벨 5개가 내 라벨로 복사된다
        List<Label> labels = labelsOf("survey-new@example.com");
        assertThat(labels).hasSize(5);
        assertThat(labels.get(0).getName()).isEqualTo("수업");
        assertThat(labels.get(0).getColor()).isEqualTo("blue");
    }

    // 그 이메일 회원의 라벨을 DB에서 바로 읽는다
    private List<Label> labelsOf(String email) {
        Long userId = userRepository.findByEmail(email).orElseThrow().getId();
        return labelRepository.findByUserIdOrderBySortOrderAsc(userId);
    }

    // 독립 리뷰 C5: 다른 탭에 남아 있던 설문 화면이 나중에 저장하면 이미 고른 상황을 덮어썼다.
    // 설문은 처음 한 번만이다. 두 번째는 409 이고 처음 답과 라벨이 그대로 남는다
    @Test
    void submittingTwiceIsRefusedAndKeepsTheFirstAnswer() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "survey-twice@example.com", "두번", "SHIFT_WORKER", "SOLO");

        mvc.perform(post("/api/survey")
                        .session(session)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"situation\":\"STUDENT\",\"useType\":\"TEAM\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 설문을 마쳤어요. 상황과 쓰는 방식은 메뉴 > 설정에서 바꿀 수 있어요."));

        assertThat(labelsOf("survey-twice@example.com")).hasSize(6);
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(jsonPath("$.situation").value("SHIFT_WORKER"))
                .andExpect(jsonPath("$.useType").value("SOLO"));
    }

    @Test
    void rejectsUnknownValues() throws Exception {
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "survey-bad@example.com", "잘못");

        mvc.perform(post("/api/survey")
                        .session(session)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"situation\":\"ASTRONAUT\",\"useType\":\"SOLO\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("상황과 쓰는 방식을 골라 주세요."));

        mvc.perform(post("/api/survey")
                        .session(session)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void anonymousCannotUseSurvey() throws Exception {
        mvc.perform(get("/api/survey/options")).andExpect(status().isUnauthorized());
    }

}

// ====================================================================================
// 이 파일 한눈에 보기: SurveyApiTests.java
// ====================================================================================
// [한마디로]
// 가입 직후 한 번 하는 설문(대학생인지, 직장인인지 등을 고르는 화면)의 서버 쪽 약속을
// 자동으로 점검하는 테스트 모음이에요. 점검하는 코드는 survey 폴더의 SurveyController 와
// SurveyService 예요.
//
// [왜 필요한가요]
// 설문 코드를 고치다가 "두 번 저장돼서 처음 답이 덮어써진다", "엉뚱한 값이 저장된다" 같은
// 실수가 생겨도 사람이 매번 눌러 보지 않으면 모르고 지나가요. 이 테스트가 그것을 대신 잡아요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 설문 선택지 목록에 네 가지 상황과 상황별 기본 라벨이 담겨 나와요.
// - 새 회원은 설문 답이 비어 있고, 설문을 내면 답과 기본 라벨이 내 것으로 저장돼요.
// - 설문은 처음 한 번만 받아요. 두 번째는 409 로 거절하고 처음 답을 그대로 둬요.
// - 모르는 값이나 빈 요청은 400 으로 거절해요.
// - 로그인하지 않은 사람은 설문 주소를 쓸 수 없어요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 테스트 → SurveyController(주문 받는 직원) → SurveyService(주방) → 기본 라벨 표와
// 내 라벨 표(DB). 가입과 로그인은 support 폴더의 TestAccounts 가 대신해 줘요.
//
// [이 파일에 나오는 낯선 말]
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - 라벨: 달력 칸에 붙이는 색깔 이름표예요. 설문에서 고른 상황에 맞는 기본 라벨이 내 것으로 복사돼요.
// - 409: 이미 있는 것과 부딪혔다는 뜻의 응답 번호예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner 아래 survey 폴더(설문 기능을 모아 둔 곳)의 테스트예요.
package com.planner.survey;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - HEADER: 테스트용 가짜 손님이 요청에 붙여 보내는 머리글 이름이에요(support 폴더 TestAccounts)
// - get / post: 가짜 요청의 종류(보여 주세요 / 처리해 주세요)를 만드는 도구
// - status / jsonPath: 응답의 상태 번호와 JSON 안의 값을 확인하는 도구
// - assertThat: "이 값이 이래야 한다"고 확인하는 도구
// - Matchers: 값이 비어 있는지(null) 같은 조건을 말해 주는 도구
// - Label, LabelRepository, UserRepository: 내 라벨 표와 회원 표를 DB 에서 읽는 도구
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.List;
// 아래 세 줄은 설문 제출용 post 요청 만들기와, 응답 확인용 jsonPath, status 도구예요.
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 아래는 테스트용 외부 도구예요. Matchers(조건 표현), @Test(테스트 표시), @Autowired(자동 주입)예요.
import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
// 아래 세 줄은 임시 DB 설정(@AutoConfigureTestDatabase), 스프링 통째 실행(@SpringBootTest),
// 가짜 요청 도구 준비(@AutoConfigureMockMvc) 이름표를 가져와요.
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
// 아래 세 줄은 보내는 내용의 종류(JSON), 가짜 로그인 번호표, 가짜 요청 도구예요.
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

// 아래는 우리 프로젝트 안의 도구예요. 라벨 한 줄(Label)과 그 창고 담당, 가입 도우미, 회원 창고 담당이에요.
import com.planner.label.Label;
import com.planner.label.LabelRepository;
import com.planner.support.TestAccounts;
import com.planner.user.UserRepository;

// 스프링을 통째로 켜고(@SpringBootTest), 가짜 요청 도구를 준비하고(@AutoConfigureMockMvc),
// 진짜 DB 대신 임시 DB(H2)를 쓰라는(@AutoConfigureTestDatabase) 이름표들이에요.
// 그래서 테스트가 끝나면 만든 회원과 라벨은 사라져요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class SurveyApiTests {

    // 가짜 요청을 보내는 도구예요. 스프링이 만들어서 넣어 줘요(@Autowired).
    @Autowired
    private MockMvc mvc;

    // 결과를 확인할 때 회원 표에서 회원 번호를 찾는 창고 담당이에요.
    @Autowired
    private UserRepository userRepository;

    // 설문 뒤에 내 라벨이 실제로 저장됐는지 DB 에서 직접 읽어 보는 창고 담당이에요.
    @Autowired
    private LabelRepository labelRepository;

    // ------------------------------------------------------------------------------
    // 테스트: 선택지 목록에 모든 상황과 상황별 기본 라벨이 담겨 나온다
    // ------------------------------------------------------------------------------
    // [지키는 약속] GET /api/survey/options 는 네 가지 상황을 정해진 순서로, 상황마다 기본 라벨
    //   목록을 붙여서 돌려준다. 첫 상황은 교대 근무(라벨 6개), 둘째는 대학생이다.
    // [왜 이 테스트가 있나요] 이 목록이 비거나 순서가 바뀌면 설문 화면에 고를 것이 없거나 엉뚱하게 보여요.
    // [따라가 보기] 1) 가입 후 로그인  2) 선택지를 요청  3) 상황 4개와 첫 라벨 이름을 확인
    @Test
    void optionsListEverySituationWithItsPresetLabels() throws Exception {
        // 준비. 가입하고 로그인한 가짜 손님을 만들어요. 이 손님의 로그인 번호표가 session 이에요.
        // (설문 주소는 로그인한 사람만 쓸 수 있어서 먼저 로그인해야 해요.)
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "survey-options@example.com", "옵션");

        // 실행. mvc.perform(...) 은 가짜 요청을 서버에 보내는 줄이에요.
        // get("/api/survey/options") 는 이 주소로 "보여 주세요" 요청을 하라는 뜻이고,
        // .session(session) 은 요청에 로그인 번호표를 들려 보낸다는 뜻이에요.
        mvc.perform(get("/api/survey/options").session(session))
                // 확인. andExpect 는 "결과가 이래야 한다"는 줄이에요. 다르면 테스트가 빨갛게 실패해요.
                // status().isOk() 는 상태 번호가 200(잘 됐어요)인지 봐요.
                .andExpect(status().isOk())
                // jsonPath 는 응답 JSON 안의 위치를 적어서 그 값을 꺼내 보는 도구예요.
                // $ 는 JSON 전체이고, situations.length() 는 상황 목록의 개수예요. 4개여야 해요.
                .andExpect(jsonPath("$.situations.length()").value(4))
                // 목록 첫 칸(번호 0)은 교대 근무여야 하고, 코드와 한글 이름이 모두 맞아야 해요.
                .andExpect(jsonPath("$.situations[0].code").value("SHIFT_WORKER"))
                .andExpect(jsonPath("$.situations[0].name").value("교대 근무"))
                // 교대 근무의 첫 기본 라벨은 "데이"이고, 기본 라벨은 모두 6개예요.
                .andExpect(jsonPath("$.situations[0].labels[0].name").value("데이"))
                .andExpect(jsonPath("$.situations[0].labels.length()").value(6))
                // 둘째 상황(대학생)의 첫 기본 라벨은 "수업"이에요.
                .andExpect(jsonPath("$.situations[1].labels[0].name").value("수업"));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 새 회원은 설문 답이 비어 있고, 설문을 내면 답과 기본 라벨이 저장된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 가입한 직후에는 상황과 쓰는 방식이 비어 있다. 설문을 내면 두 값이 저장되고
    //   (내 정보에도 보이고), 고른 상황(대학생)의 기본 라벨 5개가 내 라벨로 복사된다.
    // [왜 이 테스트가 있나요] 설문 답이 비어 있는지로 화면이 설문을 띄울지 정하고, 라벨이 복사되지
    //   않으면 설문을 마쳐도 달력에 쓸 라벨이 하나도 없어요.
    // [따라가 보기] 1) 가입 후 로그인  2) 내 정보(me)에서 비어 있음을 확인  3) 설문 제출
    //   4) 내 정보에 답이 보이는지 확인  5) DB 에서 내 라벨 5개를 읽어 확인
    @Test
    void newUserHasNoSurveyAnswerUntilSubmitted() throws Exception {
        // 준비. 위와 같은 방식으로 가입하고 로그인해요. 아직 설문은 하지 않았어요.
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "survey-new@example.com", "새회원");

        // 1단계. "지금 누구로 로그인돼 있지?"를 묻는 주소(/api/auth/me)를 불러요.
        // 설문 전이라 상황(situation)과 쓰는 방식(useType)이 null(비어 있음)이어야 해요.
        // Matchers.nullValue() 는 "비어 있다"는 조건을 말해 주는 도구예요.
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situation").value(Matchers.nullValue()))
                .andExpect(jsonPath("$.useType").value(Matchers.nullValue()));

        // 2단계. 설문을 제출해요. post 는 "처리해 주세요" 요청이에요.
        // .header(HEADER, "fetch") 는 사이트 화면이 보낸 요청처럼 보이게 하는 머리글이에요.
        // .contentType(...) 은 보내는 내용이 JSON 이라고 알리는 줄이고,
        // .content(...) 는 실제로 보내는 JSON 이에요. 대학생(STUDENT)과 팀으로 쓰기(TEAM)를 골랐어요.
        mvc.perform(post("/api/survey")
                        .session(session)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"situation\":\"STUDENT\",\"useType\":\"TEAM\"}"))
                // 잘 됐다는 200 과 함께, 저장된 내 정보가 돌아와야 해요.
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.situation").value("STUDENT"))
                .andExpect(jsonPath("$.useType").value("TEAM"));

        // 3단계. 내 정보를 다시 물어서, 서버가 정말 기억하고 있는지 확인해요.
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(jsonPath("$.situation").value("STUDENT"));

        // 4단계. 설문을 마치면 대학생의 기본 라벨 5개가 내 라벨로 복사돼요.
        // 응답이 아니라 DB 를 직접 읽어서 확인해요. 아래 labelsOf 메서드가 그 일을 해요.
        // assertThat(...).hasSize(5) 는 개수가 5개인지, isEqualTo(...) 는 값이 같은지 확인해요.
        List<Label> labels = labelsOf("survey-new@example.com");
        assertThat(labels).hasSize(5);
        assertThat(labels.get(0).getName()).isEqualTo("수업");
        assertThat(labels.get(0).getColor()).isEqualTo("blue");
    }

    // 도우미 메서드예요(테스트가 아니에요). 그 이메일 회원의 라벨을 DB에서 바로 읽어요.
    // 1) 이메일로 회원 번호를 찾고  2) 그 번호의 라벨을 표시 순서대로 꺼내 돌려줘요.
    private List<Label> labelsOf(String email) {
        Long userId = userRepository.findByEmail(email).orElseThrow().getId();
        return labelRepository.findByUserIdOrderBySortOrderAsc(userId);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 설문을 두 번 내면 거절하고 처음 답을 그대로 둔다
    // ------------------------------------------------------------------------------
    // 독립 리뷰 C5: 다른 탭에 남아 있던 설문 화면이 나중에 저장하면 이미 고른 상황을 덮어썼다.
    // [지키는 약속] 설문은 처음 한 번만이다. 두 번째 제출은 409 와 안내 문장으로 거절하고,
    //   처음 답(교대 근무, 혼자 쓰기)과 처음 복사된 라벨 6개가 그대로 남는다.
    // [왜 이 테스트가 있나요] 이 약속이 깨지면 예전에 열어 둔 화면이 나중에 저장하는 순간
    //   이미 고른 상황이 조용히 덮어써져요(SurveyService 의 complete 메서드가 이를 막아요).
    // [따라가 보기] 1) 설문까지 마친 회원 준비  2) 다른 값으로 다시 제출  3) 409 와 문장 확인
    //   4) 라벨 개수와 내 정보가 처음 그대로인지 확인
    @Test
    void submittingTwiceIsRefusedAndKeepsTheFirstAnswer() throws Exception {
        // 준비. TestAccounts.surveyed 는 가입, 로그인, 설문 제출까지 한 번에 해 주는 도우미예요.
        // 교대 근무(SHIFT_WORKER)와 혼자 쓰기(SOLO)로 첫 설문을 마친 회원이 만들어져요.
        MockHttpSession session = TestAccounts.surveyed(mvc, "survey-twice@example.com", "두번", "SHIFT_WORKER", "SOLO");

        // 실행. 같은 회원이 이번에는 다른 값(대학생, 팀)으로 설문을 한 번 더 내요.
        mvc.perform(post("/api/survey")
                        .session(session)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"situation\":\"STUDENT\",\"useType\":\"TEAM\"}"))
                // 확인. 409(이미 있는 것과 부딪혔다는 뜻)와 안내 문장이 돌아와야 해요.
                // $.message 는 응답 JSON 의 message 칸이에요.
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 설문을 마쳤어요. 상황과 쓰는 방식은 메뉴 > 설정에서 바꿀 수 있어요."));

        // 라벨은 처음 교대 근무 때 복사된 6개 그대로여야 해요. 대학생 라벨(5개)이 더해지면 안 돼요.
        assertThat(labelsOf("survey-twice@example.com")).hasSize(6);
        // 내 정보의 답도 처음 값(교대 근무, 혼자 쓰기) 그대로여야 해요.
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(jsonPath("$.situation").value("SHIFT_WORKER"))
                .andExpect(jsonPath("$.useType").value("SOLO"));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 모르는 값이나 빈 요청은 400 으로 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 목록에 없는 상황(ASTRONAUT)이나 아무 값도 없는 요청({})은 400(보낸 내용이
    //   잘못됐다는 뜻)으로 거절한다. 모르는 값에는 "상황과 쓰는 방식을 골라 주세요." 문장이 붙는다.
    // [왜 이 테스트가 있나요] 거절하지 않으면 엉뚱한 값이 회원 정보에 저장되거나, 서버 안에서
    //   고장(500)이 나서 사용자가 이유를 알 수 없어요(SurveyController 의 submit 메서드가 걸러요).
    // [따라가 보기] 1) 설문 전 회원 준비  2) 모르는 상황으로 제출  3) 400 과 문장 확인
    //   4) 빈 JSON 으로 제출  5) 400 확인
    @Test
    void rejectsUnknownValues() throws Exception {
        // 준비. 설문을 아직 하지 않은 회원이에요.
        MockHttpSession session = TestAccounts.signUpAndLogin(mvc, "survey-bad@example.com", "잘못");

        // 1단계. 우주비행사(ASTRONAUT)는 상황 목록에 없는 값이에요. 400 과 안내 문장이 와야 해요.
        mvc.perform(post("/api/survey")
                        .session(session)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"situation\":\"ASTRONAUT\",\"useType\":\"SOLO\"}"))
                // 400 은 "보낸 내용이 잘못됐어요"라는 뜻이에요. 그리고 안내 문장도 확인해요.
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("상황과 쓰는 방식을 골라 주세요."));

        // 2단계. 값이 하나도 없는 요청({})도 같은 방식으로 거절돼야 해요.
        mvc.perform(post("/api/survey")
                        .session(session)
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                // 이번에는 안내 문장은 확인하지 않고 400 인지만 봐요.
                .andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 로그인하지 않은 사람은 설문 주소를 쓸 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 로그인 번호표 없이 /api/survey/options 를 부르면 401(로그인이 필요해요)이 온다.
    // [왜 이 테스트가 있나요] 이 약속이 깨지면 문지기가 설문 주소를 통과시켜서, 누구나 로그인
    //   없이 설문 기능을 건드릴 수 있어요.
    // [따라가 보기] 1) 로그인 없이 요청  2) 상태 번호가 401 인지 확인
    @Test
    void anonymousCannotUseSurvey() throws Exception {
        // .session(...) 을 붙이지 않은 요청이라 번호표가 없어요. 한 줄로 요청과 확인을 이어 써요.
        mvc.perform(get("/api/survey/options")).andExpect(status().isUnauthorized());
    }

}

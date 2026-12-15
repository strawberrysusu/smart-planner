// ====================================================================================
// 이 파일 한눈에 보기: SessionEndTests.java
// ====================================================================================
// [한마디로]
// 로그인(번호표)이 끝나야 할 때 제대로 끝나는지 확인하는 자동 테스트예요. 문지기 2
// (LoginCheckInterceptor)가 요청마다 번호표를 살펴보는데, 그 규칙을 하나씩 시험해요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 비밀번호를 바꾸면 다른 곳에 남은 로그인은 끝나고, 바꾼 쪽은 그대로 쓸 수 있어요.
// - 30분 동안 쓰지 않으면 끝나요. 종 버튼처럼 사람이 누르지 않은 요청은 시간을 늘려 주지 않아요.
// - 사람이 누른 요청은 마지막으로 한 시각을 지금으로 바꿔요.
// - 비밀번호를 바꾸는 도중의 짧은 틈에는 그 세션을 끝내지 않아요.
// - 운영자가 지운 계정의 열린 창은 끝나요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → LoginCheckInterceptor(문지기 2), LoginSession(번호표에 적는 칸 이름들), SettingsService
//
// [이 파일에 나오는 낯선 말]
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 401(로그인이 필요하다는 응답 번호)과 SESSION_ENDED: 로그인이 끝났다는 것을 알리는 표시예요.
// - 종 버튼: 화면의 알림 종이에요. 사람이 누르지 않아도 1분마다 알림을 조회해요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.config 폴더(패키지)에 있어요. 서버의 설정과 준비 작업을 모아 둔 곳이에요.
package com.planner.config;

// [가져오기(import)]
// - static import(import static ...): 앞의 클래스 이름 없이 get(...), post(...), status() 처럼 바로 쓰게 해 줘요.
// - get, post, put: 가짜 요청의 종류를 만드는 도구예요.
// - jsonPath, status: 응답 안의 JSON 값과 상태 코드(응답 번호)를 확인하는 도구예요.
// - Clock, Duration: "지금 몇 시인지"를 알려 주는 시계와 "30분" 같은 시간의 길이
// - MockHttpSession: 테스트용 가짜 세션(번호표 보관함)이에요.
// - JsonPath: 응답 글자(JSON)에서 값을 꺼내는 도구예요.
// - TestAccounts: 테스트에서 "가입하고 로그인한 사람"을 빠르게 만들어 주는 도우미예요.
import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.auth.LoginSession;
import com.planner.settings.SettingsService;
import com.planner.support.TestAccounts;
import com.planner.user.UserRepository;

// 독립 리뷰 A4·C2·D5: 종 버튼이 1분마다 조회해서 창을 띄워 두기만 하면 로그인이 영영 풀리지 않았고,
// 비밀번호를 바꿔도 다른 브라우저·기기에 남은 로그인은 그대로였다 (학원 PC 에 로그인해 두고 집에 간 경우).
// 문지기 2(LoginCheckInterceptor)가 이제 두 가지를 본다
//
// 위의 이름표를 풀어 볼게요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class SessionEndTests {

    // 종 버튼 같은 "사람이 누르지 않은 요청"에 붙는 머리글 이름이에요. 문지기 2가 이 머리글을 보고 구분해요.
    private static final String BACKGROUND = LoginCheckInterceptor.BACKGROUND_HEADER;

    // 가짜 요청을 보내는 도구예요. @Autowired 는 "스프링이 만들어 둔 것을 여기에 넣어 달라"는 이름표예요.
    @Autowired
    private MockMvc mvc;

    // 서버가 쓰는 시계예요. 테스트도 같은 시계로 "몇 분 전"을 계산해요.
    @Autowired
    private Clock clock;

    // 회원 장부 담당이에요. 계정을 지우는 테스트에서 써요.
    @Autowired
    private UserRepository userRepository;

    // 설정(비밀번호 바꾸기 등)의 규칙을 처리하는 곳이에요. 비밀번호를 바로 바꿀 때 써요.
    @Autowired
    private SettingsService settingsService;

    // 도우미 메서드예요. 이메일과 비밀번호로 한 번 더 로그인해서, 새로 받은 세션(번호표)을 돌려줘요.
    // 같은 사람이 집과 학원 PC 에서 따로 로그인한 상황을 만들 때 써요.
    private MockHttpSession login(String email, String password) throws Exception {
        return (MockHttpSession) mvc.perform(post("/api/auth/login").header(HEADER, "fetch")
                        // 요청의 모양: 주소 /api/auth/login 에 POST 로 이메일과 비밀번호(JSON)를 실어 보내요.
                        // 이어서 .andExpect(status().isOk()) 는 응답 번호가 200 이 아니면 테스트를 실패시켜요.
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getRequest().getSession(false);
    }

    // 도우미 메서드예요. 이 세션의 주인이 몇 번 회원인지 /api/auth/me 로 물어봐서 돌려줘요.
    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // 도우미 메서드예요. "지금보다 몇 분 전"의 시각(밀리초)을 계산해요. 마지막으로 한 시각을 꾸밀 때 써요.
    private long minutesAgo(long minutes) {
        return clock.millis() - Duration.ofMinutes(minutes).toMillis();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 비밀번호를 바꾸면 다른 로그인은 끝나고 바꾼 쪽은 남는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 한 곳에서 비밀번호를 바꾸면 다른 브라우저·기기의 로그인은 다음 요청에서
    // 401 과 SESSION_ENDED 로 끝나고, 바꾼 쪽의 로그인은 그대로 쓸 수 있다.
    // [왜 이 테스트가 있나요] 학원 PC 에 로그인해 두고 집에 간 사람이 비밀번호를 바꿔도 PC 의 로그인이
    // 남아 있으면, 비밀번호를 바꾼 의미가 없어요.
    // [따라가 보기] 1) 집과 학원에서 같은 계정으로 로그인 2) 집에서 비밀번호 변경
    // 3) 집은 계속 되고 학원은 끊김 4) 새 비밀번호로 다시 로그인하면 됨
    @Test
    void passwordChangeEndsTheOtherSessionsButNotThisOne() throws Exception {
        // 준비. 집에서 가입하고 설문까지 마친 세션과, 같은 계정으로 학원에서 로그인한 세션을 만들어요.
        MockHttpSession home = TestAccounts.surveyed(mvc, "sess-pw@example.com", "집", "STUDENT", "SOLO");
        MockHttpSession classroom = login("sess-pw@example.com", "plan-test-77");
        // .session(classroom) 은 "이 번호표를 들고 온 요청"으로 보내라는 뜻이고, isOk() 는 응답 번호 200(잘 됐어요)이에요.
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(classroom)).andExpect(status().isOk());

        // 집에서 비밀번호를 바꾼다
        // 실행. PUT(고쳐 주세요) 요청에 JSON 으로 현재 비밀번호와 새 비밀번호를 실어요. 204 는 "잘 됐고 돌려줄 내용은 없어요"예요.
        mvc.perform(put("/api/settings/password").session(home).headers(settingsHeaders(mvc, home)).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"plan-test-88\"}"))
                .andExpect(status().isNoContent());

        // 바꾼 쪽은 그대로 쓴다
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(home)).andExpect(status().isOk());
        // 학원 PC 에 남아 있던 로그인은 다음 요청(종 버튼의 조회여도)에서 끝난다
        mvc.perform(get("/api/notifications").session(classroom).header(BACKGROUND, "1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_ENDED"))
                .andExpect(jsonPath("$.message").value("비밀번호가 변경되었거나 아이디 연동이 해제되어 로그아웃되었습니다. 다시 로그인해 주세요."));
        // 확인. 학원 세션이 서버에서 실제로 무효(번호표가 폐기됨)가 되었어요.
        assertThat(classroom.isInvalid()).isTrue();
        // 새 비밀번호로 다시 로그인하면 된다
        MockHttpSession again = login("sess-pw@example.com", "plan-test-88");
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(again)).andExpect(status().isOk());
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(home)).andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 종 버튼의 조회는 로그인을 늘려 주지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 사람이 누르지 않은 요청(BACKGROUND 머리글이 붙은 것)은 30분 안에는 통과하되
    // 마지막으로 한 시각을 바꾸지 않고, 30분이 지나면 401 로 세션을 끝낸다.
    // [왜 이 테스트가 있나요] 창을 띄워 두기만 해도 종 버튼이 1분마다 조회해서 로그인이 영영 풀리지
    // 않던 문제(독립 리뷰 A4)를 다시 겪지 않기 위해서예요.
    // [따라가 보기] 1) 29분 전에 마지막으로 했다고 꾸밈 2) 조회는 통과, 시각은 그대로
    // 3) 31분 전으로 바꾸면 401 과 안내 문장
    @Test
    void backgroundPollsDoNotKeepTheSessionAlive() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "sess-idle@example.com", "자리비움", "STUDENT", "SOLO");

        // 29분 전에 마지막으로 무언가를 했다. 종 버튼의 조회(사람이 누르지 않은 요청)는 통과하지만 시각을 바꾸지 않는다
        // 번호표(세션)에 "마지막으로 한 시각"을 직접 적어서 시간이 흐른 것처럼 꾸며요. 진짜로 기다릴 수는 없으니까요.
        long before = minutesAgo(29);
        session.setAttribute(LoginSession.LAST_ACTIVE, before);
        mvc.perform(get("/api/notifications").session(session).header(BACKGROUND, "1")).andExpect(status().isOk());
        // 확인. 마지막으로 한 시각이 조금도 바뀌지 않았어요.
        assertThat(session.getAttribute(LoginSession.LAST_ACTIVE)).isEqualTo(before);

        // 31분이 지나면 종 버튼의 조회가 401 을 받고 세션이 끝난다
        session.setAttribute(LoginSession.LAST_ACTIVE, minutesAgo(31));
        mvc.perform(get("/api/notifications").session(session).header(BACKGROUND, "1"))
                // 응답이 401, 코드 SESSION_ENDED, 안내 문장이 아래와 같은지 차례로 확인해요.
                // jsonPath("$.code") 는 응답 JSON 에서 code 칸의 값을 꺼내 보는 표시예요.
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_ENDED"))
                .andExpect(jsonPath("$.message").value("30분 동안 쓰지 않아서 로그아웃되었습니다. 다시 로그인해 주세요."));
        assertThat(session.isInvalid()).isTrue();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 사람이 누른 요청은 로그인을 늘려 주고, 30분이 지나면 그래도 끝난다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 사람이 누른 요청이 통과하면 마지막으로 한 시각이 지금으로 바뀐다.
    // 그래도 30분 넘게 쉬었다면 끝낸다.
    // [왜 이 테스트가 있나요] 쓰고 있는 중에 로그인이 풀리는 것도, 오래 쉰 로그인이 남는 것도 막기 위해서예요.
    // [따라가 보기] 1) 29분 전으로 꾸밈 2) 일정 조회가 통과하고 시각이 갱신됨
    // 3) 31분 전으로 꾸미면 같은 요청이 401
    @Test
    void requestsThePersonMadeKeepTheSessionAlive() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "sess-active@example.com", "쓰는중", "STUDENT", "SOLO");

        session.setAttribute(LoginSession.LAST_ACTIVE, minutesAgo(29));
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(session)).andExpect(status().isOk());
        // 사람이 누른 요청이라 "마지막으로 한 시각"이 지금으로 바뀌었다
        // (문법) (Long) 은 "꺼낸 값을 큰 숫자로 본다"는 표시예요. isGreaterThan 은 "이것보다 크다"는 확인이에요.
        assertThat((Long) session.getAttribute(LoginSession.LAST_ACTIVE)).isGreaterThan(minutesAgo(1));
        mvc.perform(get("/api/notifications").session(session).header(BACKGROUND, "1")).andExpect(status().isOk());

        // 사람이 누른 요청이어도 30분이 지났으면 끝낸다
        session.setAttribute(LoginSession.LAST_ACTIVE, minutesAgo(31));
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(session))
                .andExpect(status().isUnauthorized());
    }

    // 비밀번호를 바꾸는 세션은 DB 에 저장된 뒤 세션에 새 번호를 적기 전의 짧은 틈에도 끝나지 않는다 (같은 브라우저의 다른 탭 요청)
    //
    // [지키는 약속] DB 의 로그인 판 번호는 올랐지만 세션의 번호는 아직 옛것인 짧은 틈에,
    // "곧 바뀔 번호(PENDING_VERSION)"가 DB 번호와 같으면 끝내지 않는다. 그 표시가 없으면 끝낸다.
    // [왜 이 테스트가 있나요] 비밀번호를 바꾸는 사람의 다른 탭 요청이 그 틈에 걸려서 자기 로그인이
    // 끊기는 실수를 막아요.
    // [따라가 보기] 1) 곧 바뀔 번호 1 을 적고 비밀번호 변경 2) 틈의 요청이 통과 3) 표시를 지우면 401
    @Test
    void theChangingSessionSurvivesTheGapBeforeItGetsTheNewVersion() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "sess-gap@example.com", "틈", "STUDENT", "SOLO");
        // 비밀번호를 서비스에 바로 바꾸라고 시키려면 회원 번호가 필요해서 먼저 알아 둬요.
        long id = userIdOf(session);

        // 바꾸기를 시작하며 "곧 바뀔 번호"(1)를 적어 두고, DB 에는 저장됐지만 세션의 번호(0)는 아직 그대로인 순간
        session.setAttribute(LoginSession.PENDING_VERSION, 1);
        // 서비스가 DB 에 새 비밀번호를 저장하면 true 를 돌려줘요. 이때 DB 번호는 오르지만 세션 번호는 그대로예요.
        assertThat(settingsService.changePassword(id, "plan-test-77", "plan-test-88")).isTrue();
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(session)).andExpect(status().isOk());

        // "곧 바뀔 번호"가 없는데 번호가 다르면 끝낸다
        session.removeAttribute(LoginSession.PENDING_VERSION);
        mvc.perform(get("/api/calendar").param("month", "2030-12").session(session))
                .andExpect(status().isUnauthorized());
    }

    // 운영자가 계정을 지운 뒤 그 계정의 열린 창이 계속 일정을 넣던 일도 막는다 (독립 리뷰 B1 의 작은 경우)
    //
    // [지키는 약속] DB 에서 회원이 사라진 뒤에는 그 회원의 세션으로 온 요청이 401 로 끝난다.
    // [왜 이 테스트가 있나요] 지워진 계정의 열린 창이 계속 일정을 저장하는 일을 막아요.
    // [따라가 보기] 1) 가입하고 로그인 2) 회원을 DB 에서 지움 3) 일정 저장을 시도하면 401 4) 세션이 폐기됨
    @Test
    void aDeletedAccountsSessionEnds() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "sess-gone@example.com", "지워짐", "STUDENT", "SOLO");
        long id = userIdOf(session);
        // 운영자가 계정을 지운 것처럼 회원 장부에서 이 회원의 줄을 지워요.
        userRepository.deleteById(id);

        // 실행. 지워진 계정의 번호표로 새 일정을 저장하려고 해요. POST 는 "새로 만들어 주세요" 요청이에요.
        mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-12-01\",\"startTime\":\"10:00\",\"title\":\"남은 창\"}"))
                .andExpect(status().isUnauthorized());
        assertThat(session.isInvalid()).isTrue();
    }

}

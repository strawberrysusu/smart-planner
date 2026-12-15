// ====================================================================================
// 이 파일 한눈에 보기: WeakPasswordApiTests.java
// ====================================================================================
// [한마디로]
// "12345678" 처럼 너무 쉬운 비밀번호가 가입 때도, 설정에서 비밀번호를 바꿀 때도 서버에서
// 막히는지 가짜 요청을 보내 확인하는 테스트예요. 식당으로 치면 가짜 손님이 "쉬운 비밀번호로
// 회원 등록해 주세요"라고 주문했을 때 직원이 정중히 거절하는지 보는 점검이에요.
//
// [왜 필요한가요]
// 예전에는 길이(8자 이상)만 봐서 쉬운 비밀번호도 가입할 수 있었어요. 규칙을 고친 뒤에
// 가입과 비밀번호 바꾸기, 두 창구 모두에서 규칙이 지켜지는지 계속 확인해 두려는 거예요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 가입할 때 쉬운 비밀번호는 400(보낸 내용이 잘못됐어요)과 까닭 문장으로 거절돼요.
// - 거절된 동안에는 계정이 만들어지지 않아요.
// - 설정에서 비밀번호를 바꿀 때 쉬운 새 비밀번호도 400 으로 거절돼요.
// - 그렇게 거절된 시도는 "지금 비밀번호를 틀린 횟수"로 세지 않아요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → AuthController 의 가입 창구, SettingsController 의 password 메서드
// (둘 다 SignupValidator 의 passwordError 로 비밀번호를 검사해요).
// 거절 문장은 WeakPasswordTests 에 적어 둔 것을 가져다 써요.
//
// [이 파일에 나오는 낯선 말]
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - andExpect(...): "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패(빨간색)해요.
// - 세션: 로그인할 때 받는 번호표예요. 서버가 "이 번호표는 누구"라고 기억해요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 400 은 보낸 내용이 잘못됐다는 뜻이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입, 로그인처럼 회원 확인과 관련된
// 코드와 그 테스트를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - HEADER: 우리 화면이 요청에 붙이는 머리글 이름(X-Requested-With). 없으면 문지기 1이 403 으로 막아요
// - post, put: 가짜 POST 요청, PUT 요청을 만드는 도구
// - jsonPath, status: 응답 안의 JSON 값과 상태 코드를 확인하는 도구
// - @Test: "이 메서드는 테스트"라는 이름표
// - @SpringBootTest 등: 테스트할 때 스프링을 켜고, 가짜 요청 도구와 임시 DB 를 준비하라는 이름표
// - MockHttpSession: 로그인한 사람이 들고 있는 번호표(세션)를 흉내 낸 것
// - TestAccounts: "가입하고 로그인한 사람"을 빨리 만들어 주는 테스트용 도우미
import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.planner.support.TestAccounts;

// 너무 쉬운 비밀번호는 가입에서도, 설정의 비밀번호 바꾸기에서도 400 과 까닭 문장으로 막힌다 (독립 리뷰 D9)
//
// 아래 세 줄은 모두 어노테이션(@ 로 시작하는 이름표)이에요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요. 진짜 서버와 거의 같게 움직여요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요. 테스트가 끝나면 사라져요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class WeakPasswordApiTests {

    // 가짜 요청을 보내는 도구예요. 직접 만들지 않고 스프링이 넣어 주게(@Autowired) 해요.
    @Autowired
    private MockMvc mvc;

    // 가입 요청을 한 번 보내는 도우미예요. 이메일과 비밀번호만 바꿔 가며 여러 번 쓰려고 따로 뺐어요.
    // 닉네임은 늘 "쉬움"으로 같아요. 돌려주는 ResultActions 는 응답이에요. 호출한 쪽이 이어서 확인해요.
    // (문법) throws Exception 은 "문제가 생기면 예외(문제가 생겼다는 신호)를 밖으로 던진다"는 표시예요.
    private org.springframework.test.web.servlet.ResultActions signup(String email, String password) throws Exception {
        // 가짜 POST 요청을 /api/auth/signup 주소로 보내요. 머리글 HEADER 를 붙이는 까닭은,
        // 안 붙이면 문지기 1이 403 으로 돌려보내기 때문이에요.
        // 내용(JSON)은 글자를 이어 붙여 만들어요.
        return mvc.perform(post("/api/auth/signup").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"nickname\":\"쉬움\"}"));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 가입할 때 쉬운 비밀번호는 거절되고 계정도 만들어지지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 같은 글자 되풀이, 차례대로 이어지는 글자, 흔한 비밀번호로는 가입할 수 없어요.
    //   거절될 때마다 400 과, 어느 규칙에 걸렸는지 알려 주는 문장이 돌아와요.
    // [왜 이 테스트가 있나요] 거절은 했는데 계정이 몰래 만들어져 버리는 실수를 놓치지 않으려고요.
    // [따라가 보기]
    //   1) 같은 이메일로 쉬운 비밀번호 세 가지를 차례로 보내요.
    //   2) 매번 400 과 각각 맞는 문장(SEQUENCE, COMMON, REPEATED)이 돌아와야 해요.
    //   3) 마지막에 괜찮은 비밀번호로 보내면 201(새로 만들었어요)이 돌아와야 해요.
    @Test
    void signupRejectsWeakPasswordsAndCreatesNothing() throws Exception {
        // 실행과 확인. signup 으로 요청을 보내고, 이어서 andExpect 로 결과를 확인해요.
        // status().isBadRequest() 는 상태 코드가 400 인지 보는 거예요.
        // jsonPath("$.message") 는 응답 JSON 에서 message 칸의 값을 가리키고, value(...) 는 그 값이
        // 괄호 안의 글자와 같은지 봐요. 문장은 WeakPasswordTests 에 적어 둔 것과 맞춰요.
        signup("weak-signup@example.com", "12345678").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(WeakPasswordTests.SEQUENCE));
        // 위와 같은 방식으로 흔한 비밀번호를 확인해요.
        signup("weak-signup@example.com", "Password1!").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(WeakPasswordTests.COMMON));
        // 같은 글자를 되풀이한 비밀번호도 같은 방식으로 확인해요.
        signup("weak-signup@example.com", "aaaaaaaa").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(WeakPasswordTests.REPEATED));
        // 막힌 동안 계정은 만들어지지 않았으므로, 같은 이메일로 괜찮은 비밀번호를 쓰면 가입된다 (409 가 아니다)
        // 409 는 "이미 있는 것과 부딪혀요"라는 뜻이에요. 계정이 이미 있었다면 이 번호가 돌아왔을 거예요.
        signup("weak-signup@example.com", "plan-test-77").andExpect(status().isCreated());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 비밀번호 바꾸기에서도 쉬운 새 비밀번호는 거절되고, 틀린 시도로 세지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 설정에서 새 비밀번호를 쉬운 것으로 적으면 400 과 "비밀번호가 너무 쉽습니다."로
    //   시작하는 문장이 돌아와요. 이 거절은 "지금 비밀번호를 틀린 횟수"에 들어가지 않아요.
    // [왜 이 테스트가 있나요] SettingsController 의 password 메서드는 새 비밀번호 규칙을 먼저 보고,
    //   그다음에 "15분에 5번" 횟수를 세요. 순서가 뒤바뀌면 쉬운 비밀번호를 몇 번 적었다는
    //   이유만으로 429(너무 자주 시도했어요)에 걸려 버려요. 그런 실수를 잡아 줘요.
    // [따라가 보기]
    //   1) 가입하고 로그인한 사람을 만들어요.
    //   2) 쉬운 새 비밀번호를 6번 보내요. 횟수 제한(5번)보다 많아요. 매번 400 이어야 해요.
    //   3) 7번째로 괜찮은 새 비밀번호를 보내면 429 가 아니라 성공(2xx)이어야 해요.
    @Test
    void passwordChangeRejectsWeakNewPasswordsWithoutCountingAWrongTry() throws Exception {
        // 준비. 가입하고 로그인한 사람의 세션(번호표)을 받아 와요.
        MockHttpSession me = TestAccounts.signUpAndLogin(mvc, "weak-change@example.com", "바꾸기");
        // 지금 비밀번호 확인은 15분에 5번까지인데, 그보다 많은 6번을 보낸다
        // (문법) { ... } 로 글자 여러 개를 묶은 것이 글자들의 목록(배열)이에요.
        String[] weak = { "qwer1234", "87654321", "zzzzzzzz", "iloveyou!", "11111111", "abcdefgh" };
        // (문법) for (A : B) 는 B 안의 값을 하나씩 꺼내 A 에 담으면서 안의 코드를 되풀이해요.
        for (String password : weak) {
            // 실행. PUT 요청(고쳐 주세요)을 /api/settings/password 로 보내요.
            // .session(me) 는 로그인한 사람의 번호표를 들고 간다는 뜻이에요.
            // 내용에는 지금 비밀번호(맞는 값)와 새 비밀번호(쉬운 값)를 담아요.
            mvc.perform(put("/api/settings/password").session(me).headers(settingsHeaders(mvc, me)).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"currentPassword\":\"" + TestAccounts.PASSWORD + "\",\"newPassword\":\"" + password + "\"}"))
                    // 확인. 매번 400 이고, 문장이 "비밀번호가 너무 쉽습니다."로 시작해야 해요.
                    // startsWith 는 "이 글자로 시작하는지" 보는 도구예요. 쉬운 이유마다 뒷문장이 달라서
                    // 앞부분만 봐요.
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.startsWith("비밀번호가 너무 쉽습니다.")));
        }
        // 쉬운 새 비밀번호는 지금 비밀번호를 비교하기 전에 막히므로 "틀린 시도"로 세지 않는다. 7번째인 괜찮은 바꾸기가 그대로 된다 (429 아님)
        // 같은 요청을 이번에는 괜찮은 새 비밀번호로 보내요. is2xxSuccessful() 은 상태 코드가
        // 200번대(잘 됐어요 계열)인지 보는 거예요. 실제로는 204(돌려줄 내용 없음)가 돌아와요.
        mvc.perform(put("/api/settings/password").session(me).headers(settingsHeaders(mvc, me)).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + TestAccounts.PASSWORD + "\",\"newPassword\":\"plan-test-99\"}"))
                .andExpect(status().is2xxSuccessful());
    }

}

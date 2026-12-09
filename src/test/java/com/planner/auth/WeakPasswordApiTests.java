package com.planner.auth;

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
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class WeakPasswordApiTests {

    @Autowired
    private MockMvc mvc;

    private org.springframework.test.web.servlet.ResultActions signup(String email, String password) throws Exception {
        return mvc.perform(post("/api/auth/signup").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"nickname\":\"쉬움\"}"));
    }

    @Test
    void signupRejectsWeakPasswordsAndCreatesNothing() throws Exception {
        signup("weak-signup@example.com", "12345678").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(WeakPasswordTests.SEQUENCE));
        signup("weak-signup@example.com", "Password1!").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(WeakPasswordTests.COMMON));
        signup("weak-signup@example.com", "aaaaaaaa").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(WeakPasswordTests.REPEATED));
        // 막힌 동안 계정은 만들어지지 않았으므로, 같은 이메일로 괜찮은 비밀번호를 쓰면 가입된다 (409 가 아니다)
        signup("weak-signup@example.com", "plan-test-77").andExpect(status().isCreated());
    }

    @Test
    void passwordChangeRejectsWeakNewPasswordsWithoutCountingAWrongTry() throws Exception {
        MockHttpSession me = TestAccounts.signUpAndLogin(mvc, "weak-change@example.com", "바꾸기");
        // 지금 비밀번호 확인은 15분에 5번까지인데, 그보다 많은 6번을 보낸다
        String[] weak = { "qwer1234", "87654321", "zzzzzzzz", "iloveyou!", "11111111", "abcdefgh" };
        for (String password : weak) {
            mvc.perform(put("/api/settings/password").session(me).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"currentPassword\":\"" + TestAccounts.PASSWORD + "\",\"newPassword\":\"" + password + "\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.startsWith("비밀번호가 너무 쉽습니다.")));
        }
        // 쉬운 새 비밀번호는 지금 비밀번호를 비교하기 전에 막히므로 "틀린 시도"로 세지 않는다. 7번째인 괜찮은 바꾸기가 그대로 된다 (429 아님)
        mvc.perform(put("/api/settings/password").session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + TestAccounts.PASSWORD + "\",\"newPassword\":\"plan-test-99\"}"))
                .andExpect(status().is2xxSuccessful());
    }

}

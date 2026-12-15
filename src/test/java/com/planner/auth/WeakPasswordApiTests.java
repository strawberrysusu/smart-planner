package com.planner.auth;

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
        signup("weak-signup@example.com", "plan-test-77").andExpect(status().isCreated());
    }

    @Test
    void passwordChangeRejectsWeakNewPasswordsWithoutCountingAWrongTry() throws Exception {
        MockHttpSession me = TestAccounts.signUpAndLogin(mvc, "weak-change@example.com", "바꾸기");
        String[] weak = { "qwer1234", "87654321", "zzzzzzzz", "iloveyou!", "11111111", "abcdefgh" };
        for (String password : weak) {
            mvc.perform(put("/api/settings/password").session(me).headers(settingsHeaders(mvc, me)).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"currentPassword\":\"" + TestAccounts.PASSWORD + "\",\"newPassword\":\"" + password + "\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.startsWith("비밀번호가 너무 쉽습니다.")));
        }
        mvc.perform(put("/api/settings/password").session(me).headers(settingsHeaders(mvc, me)).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + TestAccounts.PASSWORD + "\",\"newPassword\":\"plan-test-99\"}"))
                .andExpect(status().is2xxSuccessful());
    }

}

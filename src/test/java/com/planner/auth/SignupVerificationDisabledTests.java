package com.planner.auth;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.planner.user.UserRepository;

@SpringBootTest(properties = {"planner.mail.enabled=false", "planner.mail.outbox.enabled=false"})
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class SignupVerificationDisabledTests {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;

    @Test
    void signupAndOutboxAreUnavailableWithoutMail() throws Exception {
        mvc.perform(get("/api/auth/mail-outbox")).andExpect(status().isNotFound());
        for (String path : new String[]{"/api/auth/signup", "/api/auth/signup/verify"}) {
            mvc.perform(post(path)).andExpect(status().isForbidden());
            mvc.perform(post(path).header(HEADER, "fetch")).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.message").value("메일 발송이 설정되지 않아 회원가입을 사용할 수 없습니다."));
        }
        mvc.perform(post("/api/auth/signup").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"disabled-signup@example.com\",\"password\":\"plan-test-77\",\"nickname\":\"꺼짐\"}"))
                .andExpect(status().isServiceUnavailable());
        assertThat(users.findByEmail("disabled-signup@example.com")).isEmpty();
    }
}

package com.planner.auth;

import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.planner.notification.ReminderMailer;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class SignupEmailDomainApiTests {

    @Autowired MockMvc mvc;
    @Autowired ReminderMailer mailer;
    @MockitoBean EmailDomainVerifier emailDomains;

    private static String request(String email) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\",\"nickname\":\"가입\"}";
    }

    @Test
    void rejectsUnreachableDomainBeforeSendingSignupCode() throws Exception {
        when(emailDomains.accepts("a@a.com")).thenReturn(false);
        int before = mailer.outboxMessages().size();
        mvc.perform(post("/api/auth/signup").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content(request("a@a.com")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("이메일 도메인을 확인할 수 없습니다. 주소를 다시 확인해 주세요."));
        assertThat(mailer.outboxMessages()).hasSize(before);
    }

    @Test
    void sendsSignupCodeForReachableDomain() throws Exception {
        when(emailDomains.accepts("new@example.test")).thenReturn(true);
        mvc.perform(post("/api/auth/signup").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content(request("new@example.test")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("인증번호를 보내드렸어요. 10분 안에 입력해 주세요."));
    }
}

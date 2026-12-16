package com.planner.auth;

import static com.planner.support.TestAccounts.HEADER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {"planner.mail.enabled=false", "planner.mail.outbox.enabled=false"})
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class EmailLoginDisabledTests {
    @Autowired MockMvc mvc;

    @Test
    void disabledAndCsrfProtected() throws Exception {
        String base = "/api/auth/email-login/";
        mvc.perform(get(base + "config")).andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.message").value("메일 발송이 설정되지 않아 이메일 로그인을 사용할 수 없습니다."));
        for (String path : new String[]{"request", "verify"}) {
            mvc.perform(post(base + path)).andExpect(status().isForbidden());
            mvc.perform(post(base + path).header(HEADER, "fetch")).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
    }
}

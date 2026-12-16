package com.planner.auth;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mail.javamail.JavaMailSender;

import com.planner.notification.ReminderMailer;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {"planner.mail.enabled=false", "planner.mail.outbox.enabled=false"})
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class PasswordResetDisabledTests {
    @Autowired MockMvc mvc;

    @Test
    void enablingMailWithoutSenderIsStillUnavailable() {
        var providers = new DefaultListableBeanFactory();
        var mailer = new ReminderMailer(providers.getBeanProvider(JavaMailSender.class), true, "", false);
        assertThat(mailer.isAvailable()).isFalse();
    }

    @Test
    void disabledAndCsrfProtected() throws Exception {
        String base = "/api/auth/password-reset/";
        mvc.perform(get(base + "config")).andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false)).andExpect(jsonPath("$.message").isNotEmpty());
        for (String path : new String[]{"request", "confirm"}) {
            mvc.perform(post(base + path)).andExpect(status().isForbidden());
            mvc.perform(post(base + path).header(HEADER, "fetch")).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
    }
}

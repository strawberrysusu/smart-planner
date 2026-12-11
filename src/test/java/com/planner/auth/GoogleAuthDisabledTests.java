package com.planner.auth;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class GoogleAuthDisabledTests {
    @TestConfiguration(proxyBeanMethods = false)
    static class NoClient {
        @Bean @Primary GoogleLoginConfig fixtureConfig() { return new GoogleLoginConfig(""); }
    }

    @Autowired private MockMvc mvc;
    @MockitoBean private GoogleCredentialVerifier verifier;

    @Test
    void disabledConfigIsPublicAndNoGoogleAuthenticationCanStart() throws Exception {
        var config = mvc.perform(get("/api/auth/google/config")).andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false)).andExpect(jsonPath("$.clientId").value("")).andReturn();
        assertThat(config.getRequest().getSession(false)).isNull();
        var nonce = mvc.perform(post("/api/auth/google/nonce").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content("{\"purpose\":\"login\"}")).andExpect(status().isServiceUnavailable()).andReturn();
        assertThat(nonce.getRequest().getSession(false)).isNull();
        var login = mvc.perform(post("/api/auth/google/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content("{\"credential\":\"test-only\",\"rememberMe\":true}")).andExpect(status().isServiceUnavailable()).andReturn();
        assertThat(login.getRequest().getSession(false)).isNull();
        assertThat(login.getResponse().getCookie("PLANNER_REMEMBER")).isNull();
        verifyNoInteractions(verifier);
    }
}

package com.planner.auth;

import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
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

import com.planner.support.TestAccounts;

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

        var signup = mvc.perform(post("/api/auth/google/signup").header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"signupTicket":"test-only","rememberMe":true}
                                """))
                .andExpect(status().isServiceUnavailable()).andReturn();
        assertThat(signup.getRequest().getSession(false)).isNull();
        assertThat(signup.getResponse().getCookie("PLANNER_REMEMBER")).isNull();

        var confirm = mvc.perform(post("/api/auth/google/confirm").header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"linkTicket":"test-only","password":"%s","rememberMe":true}
                                """.formatted(PASSWORD)))
                .andExpect(status().isServiceUnavailable()).andReturn();
        assertThat(confirm.getRequest().getSession(false)).isNull();
        assertThat(confirm.getResponse().getCookie("PLANNER_REMEMBER")).isNull();

        var connect = mvc.perform(post("/api/auth/google/connect").header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"signupTicket":"test-only","email":"disabled@naver.com","password":"%s","rememberMe":true}
                                """.formatted(PASSWORD)))
                .andExpect(status().isServiceUnavailable()).andReturn();
        assertThat(connect.getRequest().getSession(false)).isNull();
        assertThat(connect.getResponse().getCookie("PLANNER_REMEMBER")).isNull();

        var choose = mvc.perform(post("/api/auth/google/choose").header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"choiceTicket":"test-only","account":"alternate","rememberMe":true}
                                """))
                .andExpect(status().isServiceUnavailable()).andReturn();
        assertThat(choose.getRequest().getSession(false)).isNull();
        assertThat(choose.getResponse().getCookie("PLANNER_REMEMBER")).isNull();
        verifyNoInteractions(verifier);
    }

    @Test
    void disabledGoogleCannotStartPairingOrReplaceTheLocalSession() throws Exception {
        String email = "disabled-pair@example.com";
        var local = TestAccounts.signUpAndLogin(mvc, email, "테스트");
        Object id = local.getAttribute(LoginSession.USER_ID);
        mvc.perform(post("/api/auth/google/nonce").session(local).header(HEADER, "fetch").header("X-Planner-User", id)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"purpose\":\"pair\"}"))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(post("/api/auth/google/nonce").session(local).header(HEADER, "fetch").header("X-Planner-User", id)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"purpose\":\"reauth\"}"))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(post("/api/reauth").session(local).header(HEADER, "fetch").header("X-Planner-User", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"credential\":\"test-only\",\"preparedNonce\":\"test-only\"}"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.token").doesNotExist());
        var link = mvc.perform(post("/api/auth/google/link/confirm").session(local).header(HEADER, "fetch")
                        .headers(settingsHeaders(mvc, local)).contentType(MediaType.APPLICATION_JSON).content("""
                                {"linkTicket":"test-only","password":"%s"}
                                """.formatted(PASSWORD)))
                .andExpect(status().isServiceUnavailable()).andReturn();
        assertThat(link.getResponse().getCookie("PLANNER_REMEMBER")).isNull();
        var pair = mvc.perform(post("/api/auth/google/pair").session(local).header(HEADER, "fetch")
                        .headers(settingsHeaders(mvc, local))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"credential":"test-only","email":"%s","password":"%s","rememberMe":true}
                                """.formatted(email, PASSWORD)))
                .andExpect(status().isServiceUnavailable()).andReturn();
        assertThat(pair.getResponse().getCookie("PLANNER_REMEMBER")).isNull();
        mvc.perform(get("/api/auth/me").session(local)).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        verifyNoInteractions(verifier);
    }
}

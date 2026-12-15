package com.planner.config;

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
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class AccountMatchApiTests {

    private static final String SCREEN_USER = AccountMatchInterceptor.HEADER;

    @Autowired
    private MockMvc mvc;

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private String schedule(String title) {
        return "{\"date\":\"2026-12-09\",\"startTime\":\"09:00\",\"title\":\"" + title + "\"}";
    }

    @Test
    void writeFromTheOldAccountsScreenIsRejectedAndNothingIsSaved() throws Exception {
        MockHttpSession alpha = TestAccounts.surveyed(mvc, "match-alpha@example.com", "알파", "STUDENT", "SOLO");
        long alphaId = userIdOf(alpha);
        MockHttpSession beta = TestAccounts.surveyed(mvc, "match-beta@example.com", "베타", "STUDENT", "SOLO");
        long betaId = userIdOf(beta);

        mvc.perform(post("/api/schedules").session(beta).header(HEADER, "fetch").header(SCREEN_USER, alphaId)
                        .contentType(MediaType.APPLICATION_JSON).content(schedule("탭 A 에서 넣음")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"))
                .andExpect(jsonPath("$.message").value("다른 탭에서 계정이 바뀌었습니다. 화면을 다시 불러옵니다."));
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(beta))
                .andExpect(jsonPath("$.schedules.length()").value(0));

        mvc.perform(get("/api/calendar").param("month", "2026-12").session(beta).header(SCREEN_USER, alphaId))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/schedules").session(beta).header(HEADER, "fetch").header(SCREEN_USER, betaId)
                        .contentType(MediaType.APPLICATION_JSON).content(schedule("탭 B 에서 넣음")))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/schedules").session(beta).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(schedule("머리글 없이")))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/calendar").param("month", "2026-12").session(beta).header(SCREEN_USER, "abc"))
                .andExpect(status().isConflict());
    }

    @Test
    void meAnswersWhoIsLoggedInNowAndLogoutFromTheOldScreenKeepsTheNewSession() throws Exception {
        MockHttpSession alpha = TestAccounts.surveyed(mvc, "match-me-a@example.com", "알파2", "STUDENT", "SOLO");
        long alphaId = userIdOf(alpha);
        MockHttpSession beta = TestAccounts.surveyed(mvc, "match-me-b@example.com", "베타2", "STUDENT", "SOLO");

        mvc.perform(get("/api/auth/me").session(beta).header(SCREEN_USER, alphaId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("베타2"));

        mvc.perform(post("/api/auth/logout").session(beta).header(HEADER, "fetch").header(SCREEN_USER, alphaId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(get("/api/auth/me").session(beta))
                .andExpect(status().isOk());
    }

    @Test
    void loginCheckComesFirst() throws Exception {
        mvc.perform(get("/api/calendar").param("month", "2026-12").header(SCREEN_USER, "1"))
                .andExpect(status().isUnauthorized());
    }

}

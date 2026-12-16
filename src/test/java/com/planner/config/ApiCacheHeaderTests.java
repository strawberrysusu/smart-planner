package com.planner.config;

import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
class ApiCacheHeaderTests {

    @Autowired
    private MockMvc mvc;

    @Test
    void everyApiAnswerSaysNoStore() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "cache-me@example.com", "캐시", "STUDENT", "SOLO");

        mvc.perform(get("/api/calendar").param("month", "2030-12").session(session))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get("/api/settings").session(session).headers(settingsHeaders(mvc, session)))
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(session))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get("/api/notifications"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cache-me@example.com\",\"password\":\"plan-test-77\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));
    }

}

package com.planner.config;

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

// 독립 리뷰 A8·D14: 내 일정(나만 보기 제목까지), 이메일, 팀원 일정 같은 API 의 답에 Cache-Control 이 없어서,
// 여럿이 쓰는 PC 에서 브라우저가 디스크 캐시에 남겨 둘 수 있었다. 모든 /api 답에 no-store 를 붙인다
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
        mvc.perform(get("/api/settings").session(session))
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get("/api/teams/calendar").param("month", "2030-12").session(session))
                .andExpect(status().isNotFound())
                .andExpect(header().string("Cache-Control", "no-store"));
        // 문지기가 돌려보낸 답과 로그인 답에도
        mvc.perform(get("/api/notifications"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"cache-me@example.com\",\"password\":\"plan-test-77\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"));
    }

}

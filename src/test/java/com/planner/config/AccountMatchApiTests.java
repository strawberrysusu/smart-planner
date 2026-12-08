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

// Codex 재현 1번: 탭 A 는 Alpha 의 화면인데, 같은 브라우저의 탭 B 에서 로그아웃하고 Beta 로 로그인한 경우.
// 쿠키(세션)는 Beta 것이고, 탭 A 의 화면은 "나는 Alpha(번호)의 화면"이라는 머리글을 붙여 보낸다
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
        // 같은 브라우저에서 Beta 로 다시 로그인했다 (쿠키가 Beta 의 세션으로 바뀜)
        MockHttpSession beta = TestAccounts.surveyed(mvc, "match-beta@example.com", "베타", "STUDENT", "SOLO");
        long betaId = userIdOf(beta);

        // 탭 A(Alpha 화면)에서 일정 추가 → 409, Beta 에게 저장되지 않는다
        mvc.perform(post("/api/schedules").session(beta).header(HEADER, "fetch").header(SCREEN_USER, alphaId)
                        .contentType(MediaType.APPLICATION_JSON).content(schedule("탭 A 에서 넣음")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"))
                .andExpect(jsonPath("$.message").value("다른 탭에서 계정이 바뀌었습니다. 화면을 다시 불러옵니다."));
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(beta))
                .andExpect(jsonPath("$.schedules.length()").value(0));

        // 읽기도 막는다. 탭 A 가 Alpha 라고 적힌 화면에 Beta 의 달력을 그리지 않게
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(beta).header(SCREEN_USER, alphaId))
                .andExpect(status().isConflict());

        // 번호가 맞으면(탭 B) 그대로 된다. 머리글이 없는 요청(테스트, curl)도 그대로 된다
        mvc.perform(post("/api/schedules").session(beta).header(HEADER, "fetch").header(SCREEN_USER, betaId)
                        .contentType(MediaType.APPLICATION_JSON).content(schedule("탭 B 에서 넣음")))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/schedules").session(beta).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content(schedule("머리글 없이")))
                .andExpect(status().isCreated());

        // 이상한 값도 "다른 계정"으로 본다
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(beta).header(SCREEN_USER, "abc"))
                .andExpect(status().isConflict());
    }

    @Test
    void meAnswersWhoIsLoggedInNowAndLogoutFromTheOldScreenKeepsTheNewSession() throws Exception {
        MockHttpSession alpha = TestAccounts.surveyed(mvc, "match-me-a@example.com", "알파2", "STUDENT", "SOLO");
        long alphaId = userIdOf(alpha);
        MockHttpSession beta = TestAccounts.surveyed(mvc, "match-me-b@example.com", "베타2", "STUDENT", "SOLO");

        // 화면이 다시 맞출 때 부르는 주소는 머리글과 상관없이 지금 회원을 알려 준다
        mvc.perform(get("/api/auth/me").session(beta).header(SCREEN_USER, alphaId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("베타2"));

        // 탭 A(Alpha 화면)의 로그아웃이 Beta 를 로그아웃시키지 않는다
        mvc.perform(post("/api/auth/logout").session(beta).header(HEADER, "fetch").header(SCREEN_USER, alphaId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(get("/api/auth/me").session(beta))
                .andExpect(status().isOk());
    }

    @Test
    void loginCheckComesFirst() throws Exception {
        // 로그인하지 않았으면 머리글이 있어도 401 (로그인 화면으로 가야 하므로)
        mvc.perform(get("/api/calendar").param("month", "2026-12").header(SCREEN_USER, "1"))
                .andExpect(status().isUnauthorized());
    }

}

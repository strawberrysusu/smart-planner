package com.planner.config;

import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.settingsHeaders;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.planner.account.AccountDeletionService;
import com.planner.auth.GoogleLoginConfig;
import com.planner.auth.LoginSession;
import com.planner.calendar.CalendarRuleException;
import com.planner.calendar.repeat.RepeatService;
import com.planner.calendar.trash.TrashService;
import com.planner.common.RuleException;
import com.planner.support.TestAccounts;

@SpringBootTest(properties = "VOCA_SSO_SECRET=")
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class ApiErrorContractTests {
    @Autowired MockMvc mvc;
    @MockitoBean GoogleLoginConfig google;
    @MockitoBean RepeatService repeat;
    @MockitoBean TrashService trash;
    @MockitoBean AccountDeletionService deletion;

    private MockHttpSession user(String tag) throws Exception {
        return TestAccounts.surveyed(mvc, "errors-" + tag + "@example.com", "테스트", "STUDENT", "SOLO");
    }

    private void error(MockHttpServletRequestBuilder request, int http, String code, String message) throws Exception {
        var result = mvc.perform(request.header(HEADER, "fetch"))
                .andExpect(status().is(http))
                .andExpect(content().contentType("application/json;charset=UTF-8"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().doesNotExist("Retry-After"))
                .andExpect(header().doesNotExist("Set-Cookie"));
        String id = result.andReturn().getResponse().getHeader("X-Request-ID");
        assertThat(id).isNotBlank();
        String details = http == 400 ? """
                [{"field":"request","message":"%s"}]
                """.formatted(message) : "[]";
        result.andExpect(content().json("""
                {"status":%d,"code":"%s","message":"%s","requestId":"%s","details":%s}
                """.formatted(http, code, message, id, details), JsonCompareMode.STRICT));
    }

    @Test
    void messageOnlyErrorsUseHttpCodes() throws Exception {
        var session = user("rules");
        error(get("/api/activity?before=0").session(session), 400, "BAD_REQUEST", "목록 위치가 올바르지 않아요.");
        error(get("/api/calendar/collab/meetings?month=x").session(session), 400, "BAD_REQUEST", "날짜를 확인해 주세요.");
        error(post("/api/tasks/lists").session(session), 400, "BAD_REQUEST", "목록 내용을 다시 보내 주세요.");
        error(get("/api/schedules/42/extra-reminders").session(session), 404, "NOT_FOUND", "이 일정을 찾을 수 없어요.");
        error(get("/api/calendar/ical?scheduleId=42").session(session), 404, "NOT_FOUND", "내 일정을 찾을 수 없습니다.");
        error(delete("/api/goals/42").session(session), 404, "NOT_FOUND", "목표를 찾을 수 없습니다.");
        error(delete("/api/interview/questions/42?revision=0").session(session), 404, "NOT_FOUND", "질문을 찾을 수 없습니다.");
        error(delete("/api/recommend/items/42").session(session), 404, "NOT_FOUND", "추천 항목을 찾을 수 없습니다.");
        error(post("/api/spoons/target").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"target\":1}"), 400, "BAD_REQUEST", "계획을 선택해 주세요.");
        error(post("/api/spoons/shop").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"item\":\"RIBBON\",\"requestId\":\"water\"}"), 409, "CONFLICT", "이슬이 30개 모자라요.");
    }

    @Test
    void onlyRestoreExposesTheDuplicateCodeForTheSameException() throws Exception {
        var session = user("calendar");
        long userId = (Long) session.getAttribute(LoginSession.USER_ID);
        var duplicate = new CalendarRuleException(HttpStatus.CONFLICT, "일정 중복", "DUPLICATE_SCHEDULE");
        when(repeat.view(userId, 42L)).thenThrow(duplicate);
        doThrow(duplicate).when(trash).restore(userId, 42, 0, false);
        error(get("/api/calendar/repeat/42").session(session), 409, "CONFLICT", "일정 중복");
        error(post("/api/calendar/trash/42/restore?revision=0").session(session), 409, "DUPLICATE_SCHEDULE", "일정 중복");
    }

    @Test
    void failedDeletionKeepsTheSession() throws Exception {
        var session = user("account");
        long userId = (Long) session.getAttribute(LoginSession.USER_ID);
        when(deletion.requestDeletion(userId, LoginSession.getSessionVersion(session)))
                .thenThrow(new RuleException(HttpStatus.CONFLICT, "이미 삭제된 계정입니다."));
        error(delete("/api/account").session(session).headers(settingsHeaders(mvc, session)),
                409, "CONFLICT", "이미 삭제된 계정입니다.");
        assertThat(session.getAttribute(LoginSession.USER_ID)).isEqualTo(userId);
    }

    @Test
    void authKeepsProviderSpecificReasonsAndParseErrors() throws Exception {
        String googleNonce = "/api/auth/google/nonce";
        String vocaExchange = "/api/auth/voca/exchange";
        error(post(googleNonce).contentType(MediaType.APPLICATION_JSON).content("{}"),
                503, "SERVICE_UNAVAILABLE", "Google 로그인이 설정되지 않았습니다.");
        error(post(vocaExchange).contentType(MediaType.APPLICATION_JSON).content("{}"),
                503, "SERVICE_UNAVAILABLE", "단어 학습 연동이 설정되지 않았습니다.");
        error(post(googleNonce).contentType(MediaType.APPLICATION_JSON).content("{"),
                400, "BAD_REQUEST", "Google 인증 요청 형식이 올바르지 않습니다.");
        error(post(vocaExchange).contentType(MediaType.APPLICATION_JSON).content("{"),
                400, "BAD_REQUEST", "연동 요청 형식이 올바르지 않습니다.");
    }

    @Test
    void limitedExportsStillTellTheClientWhenToRetry() throws Exception {
        var session = user("limit");
        for (int i = 0; i < 10; i++) {
            mvc.perform(get("/api/calendar/ical").session(session)).andExpect(status().isOk());
        }
        var response = mvc.perform(get("/api/calendar/ical").session(session))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("""
                        {"code":"TOO_MANY_REQUESTS","message":"내보내기 요청이 너무 많습니다. 1분 뒤에 다시 시도해 주세요."}
                        """)).andReturn().getResponse();
        assertThat(Integer.parseInt(response.getHeader("Retry-After"))).isBetween(1, 60);
    }
}

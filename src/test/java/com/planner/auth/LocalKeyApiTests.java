package com.planner.auth;

import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Base64;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;
import com.planner.config.AccountMatchInterceptor;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class LocalKeyApiTests {
    private static final String PATH = "/api/auth/local-key";
    private static final String SCREEN_USER = AccountMatchInterceptor.HEADER;

    @Autowired private MockMvc mvc;
    @Autowired private JdbcTemplate jdbc;

    private long id(MockHttpSession session) {
        return (Long) session.getAttribute(LoginSession.USER_ID);
    }

    private MockHttpSession login(String email) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login").header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.key").doesNotExist())
                .andExpect(jsonPath("$.localKey").doesNotExist())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private String readKey(MockHttpSession session) throws Exception {
        String body = mvc.perform(get(PATH).session(session).header(SCREEN_USER, id(session)))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andReturn().getResponse().getContentAsString();
        Map<String, Object> response = JsonPath.read(body, "$");
        assertThat(response).containsOnlyKeys("userId", "key");
        assertThat(((Number) response.get("userId")).longValue()).isEqualTo(id(session));
        return (String) response.get("key");
    }

    private String storedKey(long userId) {
        return jdbc.queryForObject("select local_key from users where id = ?", String.class, userId);
    }

    @Test
    void anonymousOrWrongScreenCannotReadOrIssueKeys() throws Exception {
        MockHttpSession first = TestAccounts.signUpAndLogin(mvc, "key-first@example.com", "첫째");
        MockHttpSession second = TestAccounts.signUpAndLogin(mvc, "key-second@example.com", "둘째");
        long firstId = id(first);

        mvc.perform(get(PATH).header(SCREEN_USER, firstId))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.key").doesNotExist());
        mvc.perform(get(PATH).session(first))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(get(PATH).session(second).header(SCREEN_USER, firstId))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.key").doesNotExist());
        assertThat(storedKey(firstId)).isNull();
        assertThat(storedKey(id(second))).isNull();

        String firstKey = readKey(first);
        String secondKey = readKey(second);
        assertThat(secondKey).isNotEqualTo(firstKey);
        mvc.perform(get(PATH).session(second).header(SCREEN_USER, id(second)).param("userId", Long.toString(firstId)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.key").value(secondKey));
    }

    @Test
    void existingAccountWithEmptyColumnKeepsItsProfileAndKeyAcrossLogins() throws Exception {
        String email = "key-existing@example.com";
        MockHttpSession session = TestAccounts.surveyed(mvc, email, "기존회원", "STUDENT", "SOLO");
        long userId = id(session);
        assertThat(storedKey(userId)).isNull();
        String key = readKey(session);
        assertThat(key).hasSize(44);
        byte[] bytes = Base64.getDecoder().decode(key);
        assertThat(bytes).hasSize(32);
        assertThat(Base64.getEncoder().encodeToString(bytes)).isEqualTo(key);
        assertThat(storedKey(userId)).isEqualTo(key);
        assertThat(readKey(session)).isEqualTo(key);

        mvc.perform(post("/api/auth/logout").session(session).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        mvc.perform(get(PATH).session(session).header(SCREEN_USER, userId))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.key").doesNotExist());
        MockHttpSession again = login(email);
        assertThat(readKey(again)).isEqualTo(key);
        String me = mvc.perform(get("/api/auth/me").session(again))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nickname").value("기존회원"))
                .andExpect(jsonPath("$.situation").value("STUDENT")).andExpect(jsonPath("$.useType").value("SOLO"))
                .andReturn().getResponse().getContentAsString();
        assertThat(me).doesNotContain(key, "\"localKey\"", "\"key\"");
    }

    @Test
    void concurrentFirstRequestsFromTwoSessionsUseTheSameStoredKey() throws Exception {
        String email = "key-two-tabs@example.com";
        MockHttpSession first = TestAccounts.signUpAndLogin(mvc, email, "동시요청");
        MockHttpSession second = login(email);
        assertThat(storedKey(id(first))).isNull();
        List<Object> replies = Together.run(List.of(() -> readKey(first), () -> readKey(second)));
        String stored = storedKey(id(first));
        assertThat(stored).isNotBlank();
        assertThat(replies).containsExactly(stored, stored);
    }

    @Test
    void passwordChangeRejectsOldSessionsButDoesNotReplaceTheKey() throws Exception {
        String email = "key-password@example.com";
        MockHttpSession current = TestAccounts.signUpAndLogin(mvc, email, "변경");
        MockHttpSession old = login(email);
        String key = readKey(current);
        mvc.perform(put("/api/settings/password").session(current).headers(settingsHeaders(mvc, current)).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"new-password-1\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(get(PATH).session(old).header(SCREEN_USER, id(old)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.key").doesNotExist());
        assertThat(readKey(current)).isEqualTo(key);
    }
}

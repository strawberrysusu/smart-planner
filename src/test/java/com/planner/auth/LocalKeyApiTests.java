// 이 파일 한눈에 보기: LocalKeyApiTests.java
// 브라우저가 할 일과 고정 메모를 암호화할 때 쓸 키를 서버가 누구에게 내주는지 확인해요.
// MockMvc로 요청을 보내 실제 로그인 검사와 컨트롤러를 거쳐요. DB는 테스트용 H2예요.
// 브라우저에 암호화한 내용이 저장되는지는 화면 쪽 테스트에서 따로 확인해요.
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

    // 로그인 응답에는 키가 없어야 해요. 키를 이미 받은 사람이 다시 로그인할 때도 똑같아요.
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

    // 사용자가 받는 응답과 실제 DB 값을 각각 읽어요. 응답만 맞고 저장을 빠뜨리면 다음 요청이 실패해요.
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

        // 회원 번호만 알아도 키를 받을 수 있다면 실패예요. 세션이 있어도 화면의 번호를 확인해야 해요.
        mvc.perform(get(PATH).header(SCREEN_USER, firstId))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.key").doesNotExist());
        mvc.perform(get(PATH).session(first))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ACCOUNT_CHANGED"));
        mvc.perform(get(PATH).session(second).header(SCREEN_USER, firstId))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.key").doesNotExist());
        assertThat(storedKey(firstId)).isNull();
        assertThat(storedKey(id(second))).isNull();

        // 두 사람이 서로 다른 키를 받아요. 두 번째 사람이 주소에 첫 번째 번호를 넣어도 본인 키만 받아요.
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
        // 새 열이 생기기 전에 쓰던 회원과 같은 상태예요. 다른 칸은 이미 채웠고 키 칸만 비어 있어요.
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
        // 세션 두 개가 동시에 출발해요. 요청 하나만 성공하거나, 둘이 서로 다른 답을 받으면 실패예요.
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
        // 비밀번호를 바꿔도 이 기기의 기존 글을 읽을 수 있어야 해요. 다른 기기의 옛 로그인은 막아요.
        mvc.perform(put("/api/settings/password").session(current).headers(settingsHeaders(mvc, current)).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"new-password-1\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(get(PATH).session(old).header(SCREEN_USER, id(old)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.key").doesNotExist());
        assertThat(readKey(current)).isEqualTo(key);
    }
}

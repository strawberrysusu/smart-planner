package com.planner.settings;

import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;
import com.planner.support.Together;
import com.planner.user.User;
import com.planner.user.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class SettingsApiTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SettingsService settingsService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private org.springframework.test.web.servlet.ResultActions putJson(MockHttpSession session, String path,
            String body) throws Exception {
        return putJson(session, path, body, settingsHeaders(mvc, session));
    }

    private org.springframework.test.web.servlet.ResultActions putJson(MockHttpSession session, String path,
            String body, org.springframework.http.HttpHeaders headers) throws Exception {
        return mvc.perform(put(path).session(session).headers(headers).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void settingsScreenGetsEverythingAtOnce() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "set-get@example.com", "설정", "STUDENT", "SOLO");

        mvc.perform(get("/api/settings").session(session).headers(settingsHeaders(mvc, session)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.nickname").value("설정"))
                .andExpect(jsonPath("$.user.situation").value("STUDENT"))
                .andExpect(jsonPath("$.emailNotify").value(false))
                .andExpect(jsonPath("$.mailAvailable").value(false))
                .andExpect(jsonPath("$.situations.length()").value(4))
                .andExpect(jsonPath("$.labels.length()").value(5))
                .andExpect(jsonPath("$.labels[0].name").value("수업"))
                .andExpect(jsonPath("$.labels[0].dayCount").value(0))
                .andExpect(jsonPath("$.labelLimit").value(20))
                .andExpect(jsonPath("$.labelNameMax").value(10))
                .andExpect(jsonPath("$.teamName").value(org.hamcrest.Matchers.nullValue()));

        mvc.perform(post("/api/teams").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"설정 팀\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/settings").session(session).headers(settingsHeaders(mvc, session)))
                .andExpect(jsonPath("$.teamName").value("설정 팀"));
    }

    @Test
    void changeNicknameWithSignupRules() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-nick@example.com", "처음", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "set-nick2@example.com", "다른사람", "STUDENT", "SOLO");

        String[][] bad = {
                { "{\"nickname\":\"   \"}", "닉네임을 입력해 주세요." },
                { "{}", "닉네임을 입력해 주세요." },
                { "{\"nickname\":\"" + "가".repeat(21) + "\"}", "닉네임은 1~20자로 입력해 주세요." },
                { "{\"nickname\":\"!!!\"}", "닉네임에는 글자나 숫자가 하나 이상 있어야 합니다." },
        };
        for (String[] c : bad) {
            putJson(me, "/api/settings/nickname", c[0])
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(c[1]));
        }

        putJson(me, "/api/settings/nickname", "{\"nickname\":\"  새이름  \"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("새이름"));
        mvc.perform(get("/api/auth/me").session(me))
                .andExpect(jsonPath("$.nickname").value("새이름"));
        mvc.perform(get("/api/auth/me").session(other))
                .andExpect(jsonPath("$.nickname").value("다른사람"));
    }

    @Test
    void signupAndRenamePreserveComposedNicknamesAtTwentyCharacters() throws Exception {
        String email = "set-nick-ime@example.com";
        String japanese = "東京さくら".repeat(4);
        mvc.perform(post("/api/auth/signup").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + TestAccounts.PASSWORD
                                + "\",\"nickname\":\"" + japanese + "花\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("닉네임은 1~20자로 입력해 주세요."));

        MockHttpSession me = TestAccounts.signUpAndLogin(mvc, email, japanese);
        assertThat(userRepository.findByEmail(email).orElseThrow().getNickname()).isEqualTo(japanese);

        String mixed = "한글東京駅".repeat(4);
        putJson(me, "/api/settings/nickname", "{\"nickname\":\"" + mixed + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value(mixed));
        putJson(me, "/api/settings/nickname", "{\"nickname\":\"" + mixed + "봄\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("닉네임은 1~20자로 입력해 주세요."));
        assertThat(userRepository.findByEmail(email).orElseThrow().getNickname()).isEqualTo(mixed);
    }

    @Test
    void changePasswordNeedsTheCurrentOne() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-pw@example.com", "비번", "STUDENT", "SOLO");

        putJson(me, "/api/settings/password", "{\"currentPassword\":\"wrong-password\",\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("현재 비밀번호가 맞지 않습니다."));
        putJson(me, "/api/settings/password", "{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"short\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("비밀번호는 8자 이상이어야 합니다."));
        putJson(me, "/api/settings/password", "{\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("현재 비밀번호를 입력해 주세요."));
        putJson(me, "/api/settings/password",
                "{\"currentPassword\":\"" + "a".repeat(100) + "\",\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isBadRequest());

        putJson(me, "/api/settings/password", "{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isNoContent())
                .andExpect(header().string("X-Planner-Session-Ended", "false"));

        mvc.perform(get("/api/auth/me").session(me)).andExpect(status().isOk());
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"set-pw@example.com\",\"password\":\"plan-test-77\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"set-pw@example.com\",\"password\":\"new-password-1\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void changeSituationAndAddItsPresetLabels() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-sit@example.com", "상황", "STUDENT", "SOLO");

        putJson(me, "/api/settings/situation", "{\"situation\":\"JOB_SEEKER\",\"addPresetLabels\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.situation").value("JOB_SEEKER"))
                .andExpect(jsonPath("$.addedLabels").value(3))
                .andExpect(jsonPath("$.skippedForLimit").value(0));
        mvc.perform(get("/api/settings").session(me).headers(settingsHeaders(mvc, me)))
                .andExpect(jsonPath("$.labels.length()").value(8))
                .andExpect(jsonPath("$.labels[5].name").value("면접"))
                .andExpect(jsonPath("$.labels[7].name").value("스터디"));

        putJson(me, "/api/settings/situation", "{\"situation\":\"JOB_SEEKER\",\"addPresetLabels\":true}")
                .andExpect(jsonPath("$.addedLabels").value(0));

        putJson(me, "/api/settings/situation", "{\"situation\":\"OFFICE_WORKER\",\"addPresetLabels\":false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.addedLabels").value(0));
        mvc.perform(get("/api/settings").session(me).headers(settingsHeaders(mvc, me)))
                .andExpect(jsonPath("$.user.situation").value("OFFICE_WORKER"))
                .andExpect(jsonPath("$.labels.length()").value(8));

        putJson(me, "/api/settings/situation", "{\"situation\":\"ASTRONAUT\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("상황을 골라 주세요."));
    }

    @Test
    void presetLabelsStopAtTheLimit() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-limit@example.com", "제한", "STUDENT", "SOLO");
        for (int i = 1; i <= 14; i++) {
            mvc.perform(post("/api/labels").session(me).headers(settingsHeaders(mvc, me)).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"내 라벨 " + i + "\",\"color\":\"gray\"}"))
                    .andExpect(status().isCreated());
        }
        putJson(me, "/api/settings/situation", "{\"situation\":\"SHIFT_WORKER\",\"addPresetLabels\":true}")
                .andExpect(jsonPath("$.addedLabels").value(1))
                .andExpect(jsonPath("$.skippedForLimit").value(5));
    }

    @Test
    void changeEmailNotify() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-use@example.com", "방식", "STUDENT", "SOLO");

        putJson(me, "/api/settings/email-notify", "{\"on\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailNotify").value(true))
                .andExpect(jsonPath("$.mailAvailable").value(false));
        mvc.perform(get("/api/settings").session(me).headers(settingsHeaders(mvc, me)))
                .andExpect(jsonPath("$.emailNotify").value(true));
        putJson(me, "/api/settings/email-notify", "{\"on\":false}")
                .andExpect(jsonPath("$.emailNotify").value(false));
        putJson(me, "/api/settings/email-notify", "{}")
                .andExpect(status().isBadRequest());
    }

    @Test
    void samePasswordChangeSentTwiceAtOnceSucceedsOnlyOnce() throws Exception {
        for (int round = 0; round < 10; round++) {
            long id = userIdOf(TestAccounts.surveyed(mvc, "set-pw-race" + round + "@example.com", "동시" + round,
                    "STUDENT", "SOLO"));

            List<Object> results = Together.run(List.of(
                    () -> settingsService.changePassword(id, "plan-test-77", "new-pass-a"),
                    () -> settingsService.changePassword(id, "plan-test-77", "new-pass-b")));

            assertThat(results).containsExactlyInAnyOrder(true, false);
            String hash = userRepository.findById(id).orElseThrow().getPasswordHash();
            String winner = Boolean.TRUE.equals(results.get(0)) ? "new-pass-a" : "new-pass-b";
            String loser = winner.equals("new-pass-a") ? "new-pass-b" : "new-pass-a";
            assertThat(passwordEncoder.matches(winner, hash)).isTrue();
            assertThat(passwordEncoder.matches(loser, hash)).isFalse();
        }
    }

    @Test
    void passwordAndNicknameChangedAtOnceBothStay() throws Exception {
        for (int round = 0; round < 10; round++) {
            long id = userIdOf(TestAccounts.surveyed(mvc, "set-lost" + round + "@example.com", "처음" + round,
                    "STUDENT", "SOLO"));
            String nickname = "바뀐이름" + round;

            List<Object> results = Together.run(List.of(
                    () -> settingsService.changePassword(id, "plan-test-77", "new-pass-c"),
                    () -> settingsService.changeNickname(id, nickname),
                    () -> settingsService.changeEmailNotify(id, true)));

            assertThat(results.get(0)).isEqualTo(true);
            User user = userRepository.findById(id).orElseThrow();
            assertThat(user.getNickname()).isEqualTo(nickname);
            assertThat(passwordEncoder.matches("new-pass-c", user.getPasswordHash())).isTrue();
            assertThat(user.isEmailNotify()).isTrue();
        }
    }

    @Test
    void wrongCurrentPasswordsBeforeAResetAreNotCountedAfterwards() throws Exception {
        String email = "set-pw-reset@example.com";
        String change = "{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"new-password-1\"}";
        MockHttpSession me = TestAccounts.surveyed(mvc, email, "재설정", "STUDENT", "SOLO");
        for (int i = 0; i < SettingsController.PASSWORD_CHECK_LIMIT; i++) {
            putJson(me, "/api/settings/password", "{\"currentPassword\":\"guess" + i + "\",\"newPassword\":\"new-password-1\"}")
                    .andExpect(status().isBadRequest());
        }
        putJson(me, "/api/settings/password", change).andExpect(status().isTooManyRequests());

        var user = userRepository.findByEmail(email).orElseThrow();
        user.changePasswordHash(user.getPasswordHash()); // 재설정처럼 세션 버전만 올린다
        userRepository.save(user);
        MockHttpSession again = (MockHttpSession) mvc.perform(post("/api/auth/login").header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"plan-test-77\"}"))
                .andExpect(status().isOk()).andReturn().getRequest().getSession(false);
        putJson(again, "/api/settings/password", change).andExpect(status().isNoContent());
    }

    @Test
    void wrongCurrentPasswordIsLimitedPerAccount() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-pw-limit@example.com", "제한", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "set-pw-limit2@example.com", "다른사람", "STUDENT", "SOLO");

        for (int i = 0; i < SettingsController.PASSWORD_CHECK_LIMIT; i++) {
            putJson(me, "/api/settings/password", "{\"currentPassword\":\"guess" + i + "\",\"newPassword\":\"new-password-1\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("현재 비밀번호가 맞지 않습니다."));
        }
        String retryAfter = putJson(me, "/api/settings/password",
                        "{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value("현재 비밀번호를 너무 여러 번 틀렸습니다. 15분 뒤에 다시 시도해 주세요."))
                .andReturn().getResponse().getHeader("Retry-After");
        assertThat(Integer.parseInt(retryAfter)).isBetween(890, 900);
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"set-pw-limit@example.com\",\"password\":\"plan-test-77\"}"))
                .andExpect(status().isOk());

        for (int i = 0; i < SettingsController.PASSWORD_CHECK_LIMIT - 1; i++) {
            putJson(other, "/api/settings/password", "{\"currentPassword\":\"guess" + i + "\",\"newPassword\":\"new-password-1\"}")
                    .andExpect(status().isBadRequest());
        }
        putJson(other, "/api/settings/password", "{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isNoContent());
        var renewed = settingsHeaders(mvc, other, java.util.Map.of("password", "new-password-1"));
        for (int i = 0; i < SettingsController.PASSWORD_CHECK_LIMIT; i++) {
            putJson(other, "/api/settings/password", "{\"currentPassword\":\"again" + i + "\",\"newPassword\":\"new-password-2\"}", renewed)
                    .andExpect(status().isBadRequest());
        }
        putJson(other, "/api/settings/password", "{\"currentPassword\":\"new-password-1\",\"newPassword\":\"new-password-2\"}", renewed)
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void needsLoginAndHeader() throws Exception {
        mvc.perform(get("/api/settings")).andExpect(status().isUnauthorized());

        MockHttpSession me = TestAccounts.surveyed(mvc, "set-guard@example.com", "문지기", "STUDENT", "SOLO");
        mvc.perform(put("/api/settings/nickname").session(me).headers(settingsHeaders(mvc, me))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"몰래\"}"))
                .andExpect(status().isForbidden());
    }

}

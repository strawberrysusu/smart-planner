package com.planner.settings;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
        return mvc.perform(put(path).session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void settingsScreenGetsEverythingAtOnce() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "set-get@example.com", "설정", "STUDENT", "SOLO");

        mvc.perform(get("/api/settings").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.nickname").value("설정"))
                .andExpect(jsonPath("$.user.situation").value("STUDENT"))
                .andExpect(jsonPath("$.emailNotify").value(false))
                // 테스트에는 메일 서버 설정이 없다
                .andExpect(jsonPath("$.mailAvailable").value(false))
                .andExpect(jsonPath("$.situations.length()").value(4))
                .andExpect(jsonPath("$.useTypes.length()").value(2))
                .andExpect(jsonPath("$.labels.length()").value(5))
                .andExpect(jsonPath("$.labels[0].name").value("수업"))
                .andExpect(jsonPath("$.labels[0].dayCount").value(0))
                .andExpect(jsonPath("$.labelLimit").value(20))
                .andExpect(jsonPath("$.labelNameMax").value(10))
                // 팀에 들어가 있지 않다
                .andExpect(jsonPath("$.teamName").value(org.hamcrest.Matchers.nullValue()));

        // 22번: 팀에 들어가 있으면 설정 화면이 "지금 이 팀과 공유 중"을 보여 줄 수 있게 팀 이름을 같이 보낸다
        mvc.perform(post("/api/teams").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"설정 팀\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/settings").session(session))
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
        // 다른 사람은 그대로
        mvc.perform(get("/api/auth/me").session(other))
                .andExpect(jsonPath("$.nickname").value("다른사람"));
    }

    @Test
    void changePasswordNeedsTheCurrentOne() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-pw@example.com", "비번", "STUDENT", "SOLO");

        putJson(me, "/api/settings/password", "{\"currentPassword\":\"wrong-password\",\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("지금 비밀번호가 맞지 않습니다."));
        putJson(me, "/api/settings/password", "{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"short\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("비밀번호는 8자 이상이어야 합니다."));
        putJson(me, "/api/settings/password", "{\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("지금 비밀번호를 입력해 주세요."));
        // 72바이트를 넘는 "지금 비밀번호"도 500 이 아니라 틀린 비밀번호로 답한다
        putJson(me, "/api/settings/password",
                "{\"currentPassword\":\"" + "a".repeat(100) + "\",\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isBadRequest());

        putJson(me, "/api/settings/password", "{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isNoContent());

        // 바꾼 뒤에도 이 창의 로그인은 그대로
        mvc.perform(get("/api/auth/me").session(me)).andExpect(status().isOk());
        // 예전 비밀번호로는 로그인이 안 되고, 새 비밀번호로는 된다
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"set-pw@example.com\",\"password\":\"plan-test-77\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"set-pw@example.com\",\"password\":\"new-password-1\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void changeSituationAndAddItsPresetLabels() throws Exception {
        // 대학생 기본 라벨: 수업, 과제, 시험, 알바, 휴일
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-sit@example.com", "상황", "STUDENT", "SOLO");

        // 취업 준비 중 기본 라벨: 면접, 서류, 스터디, 시험, 휴일 -> 시험, 휴일은 이미 있어서 건너뛰고 3개만 더한다
        putJson(me, "/api/settings/situation", "{\"situation\":\"JOB_SEEKER\",\"addPresetLabels\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.situation").value("JOB_SEEKER"))
                .andExpect(jsonPath("$.addedLabels").value(3))
                .andExpect(jsonPath("$.skippedForLimit").value(0));
        mvc.perform(get("/api/settings").session(me))
                .andExpect(jsonPath("$.labels.length()").value(8))
                .andExpect(jsonPath("$.labels[5].name").value("면접"))
                .andExpect(jsonPath("$.labels[7].name").value("스터디"));

        // 같은 상황으로 한 번 더 해도 더 늘지 않는다
        putJson(me, "/api/settings/situation", "{\"situation\":\"JOB_SEEKER\",\"addPresetLabels\":true}")
                .andExpect(jsonPath("$.addedLabels").value(0));

        // 라벨을 더하지 않고 상황만 바꾸기
        putJson(me, "/api/settings/situation", "{\"situation\":\"OFFICE_WORKER\",\"addPresetLabels\":false}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.addedLabels").value(0));
        mvc.perform(get("/api/settings").session(me))
                .andExpect(jsonPath("$.user.situation").value("OFFICE_WORKER"))
                .andExpect(jsonPath("$.labels.length()").value(8));

        putJson(me, "/api/settings/situation", "{\"situation\":\"ASTRONAUT\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("상황을 골라 주세요."));
    }

    @Test
    void presetLabelsStopAtTheLimit() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-limit@example.com", "제한", "STUDENT", "SOLO");
        // 5개 + 14개 = 19개
        for (int i = 1; i <= 14; i++) {
            mvc.perform(post("/api/labels").session(me).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"내 라벨 " + i + "\",\"color\":\"gray\"}"))
                    .andExpect(status().isCreated());
        }
        // 교대 근무 기본 라벨 6개(겹치는 이름 없음) 중 1개만 들어가고 5개는 못 들어간다
        putJson(me, "/api/settings/situation", "{\"situation\":\"SHIFT_WORKER\",\"addPresetLabels\":true}")
                .andExpect(jsonPath("$.addedLabels").value(1))
                .andExpect(jsonPath("$.skippedForLimit").value(5));
    }

    @Test
    void changeUseTypeAndEmailNotify() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-use@example.com", "방식", "STUDENT", "SOLO");

        putJson(me, "/api/settings/use-type", "{\"useType\":\"TEAM\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.useType").value("TEAM"));
        putJson(me, "/api/settings/use-type", "{\"useType\":\"BOTH\"}")
                .andExpect(status().isBadRequest());

        putJson(me, "/api/settings/email-notify", "{\"on\":true}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailNotify").value(true))
                .andExpect(jsonPath("$.mailAvailable").value(false));
        mvc.perform(get("/api/settings").session(me))
                .andExpect(jsonPath("$.emailNotify").value(true));
        putJson(me, "/api/settings/email-notify", "{\"on\":false}")
                .andExpect(jsonPath("$.emailNotify").value(false));
        putJson(me, "/api/settings/email-notify", "{}")
                .andExpect(status().isBadRequest());
    }

    // Codex 재현 5번: 같은 "지금 비밀번호"로 바꾸기를 동시에 두 번 보내면 둘 다 성공했다.
    // 회원 줄을 잠그고 차례로 처리하므로, 뒤에 처리된 쪽은 이미 바뀐 비밀번호와 비교되어 실패해야 한다
    @Test
    void samePasswordChangeSentTwiceAtOnceSucceedsOnlyOnce() throws Exception {
        for (int round = 0; round < 10; round++) {
            long id = userIdOf(TestAccounts.surveyed(mvc, "set-pw-race" + round + "@example.com", "동시" + round,
                    "STUDENT", "SOLO"));

            List<Object> results = Together.run(List.of(
                    () -> settingsService.changePassword(id, "plan-test-77", "new-pass-a"),
                    () -> settingsService.changePassword(id, "plan-test-77", "new-pass-b")));

            assertThat(results).containsExactlyInAnyOrder(true, false);
            // 이긴 쪽의 새 비밀번호만 맞는다
            String hash = userRepository.findById(id).orElseThrow().getPasswordHash();
            String winner = Boolean.TRUE.equals(results.get(0)) ? "new-pass-a" : "new-pass-b";
            String loser = winner.equals("new-pass-a") ? "new-pass-b" : "new-pass-a";
            assertThat(passwordEncoder.matches(winner, hash)).isTrue();
            assertThat(passwordEncoder.matches(loser, hash)).isFalse();
        }
    }

    // Codex 재현 4번: 비밀번호 바꾸기(BCrypt 계산 중)와 닉네임 바꾸기가 겹치면 둘 다 성공했다고 답했는데 닉네임이 사라졌다.
    // 차례로 처리되므로 두 가지 바뀐 값이 모두 남아야 한다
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

    // 독립 리뷰 D11: 지금 비밀번호를 끝없이 넣어 볼 수 있었다. 한 회원당 15분에 5번까지 (맞히면 처음부터)
    @Test
    void wrongCurrentPasswordIsLimitedPerAccount() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "set-pw-limit@example.com", "제한", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "set-pw-limit2@example.com", "다른사람", "STUDENT", "SOLO");

        for (int i = 0; i < SettingsController.PASSWORD_CHECK_LIMIT; i++) {
            putJson(me, "/api/settings/password", "{\"currentPassword\":\"guess" + i + "\",\"newPassword\":\"new-password-1\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("지금 비밀번호가 맞지 않습니다."));
        }
        // 6번째는 맞는 비밀번호여도 비교하지 않고 429
        String retryAfter = putJson(me, "/api/settings/password",
                        "{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value("지금 비밀번호를 너무 여러 번 틀렸습니다. 15분 뒤에 다시 시도해 주세요."))
                .andReturn().getResponse().getHeader("Retry-After");
        // 첫 시도부터 15분(900초)이고, 다섯 번 BCrypt 로 비교하는 동안 지난 시간만큼 줄어든다 (바쁜 컴퓨터에서는 899 이하)
        assertThat(Integer.parseInt(retryAfter)).isBetween(890, 900);
        // 비밀번호는 그대로다
        mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"set-pw-limit@example.com\",\"password\":\"plan-test-77\"}"))
                .andExpect(status().isOk());

        // 다른 회원은 막히지 않는다. 4번 틀린 뒤 맞히면 횟수가 지워져서 다시 5번까지 틀릴 수 있다
        for (int i = 0; i < SettingsController.PASSWORD_CHECK_LIMIT - 1; i++) {
            putJson(other, "/api/settings/password", "{\"currentPassword\":\"guess" + i + "\",\"newPassword\":\"new-password-1\"}")
                    .andExpect(status().isBadRequest());
        }
        putJson(other, "/api/settings/password", "{\"currentPassword\":\"plan-test-77\",\"newPassword\":\"new-password-1\"}")
                .andExpect(status().isNoContent());
        for (int i = 0; i < SettingsController.PASSWORD_CHECK_LIMIT; i++) {
            putJson(other, "/api/settings/password", "{\"currentPassword\":\"again" + i + "\",\"newPassword\":\"new-password-2\"}")
                    .andExpect(status().isBadRequest());
        }
        putJson(other, "/api/settings/password", "{\"currentPassword\":\"new-password-1\",\"newPassword\":\"new-password-2\"}")
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void needsLoginAndHeader() throws Exception {
        mvc.perform(get("/api/settings")).andExpect(status().isUnauthorized());

        MockHttpSession me = TestAccounts.surveyed(mvc, "set-guard@example.com", "문지기", "STUDENT", "SOLO");
        mvc.perform(put("/api/settings/nickname").session(me).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"몰래\"}"))
                .andExpect(status().isForbidden());
    }

}

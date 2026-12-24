package com.planner.team;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class TeamJoinLimitTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private String createTeam(MockHttpSession session, String name) throws Exception {
        String body = mvc.perform(post("/api/teams").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.team.inviteCode");
    }

    private ResultActions join(MockHttpSession session, String code, String ip) throws Exception {
        return mvc.perform(post("/api/teams/join").session(session).header(HEADER, "fetch")
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"));
    }

    private static String wrongCode(int i) {
        return "W" + String.format("%05d", i).replace('0', 'Q').replace('1', 'R');
    }

    @Test
    void wrongCodesAreLimitedPerUser() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "join-lim-owner@example.com", "주인", "STUDENT", "TEAM");
        String code = createTeam(owner, "막힘 팀");
        MockHttpSession guesser = TestAccounts.surveyed(mvc, "join-lim-guess@example.com", "추측", "STUDENT", "TEAM");

        for (int i = 0; i < TeamController.CODE_TRIES_PER_USER; i++) {
            join(guesser, wrongCode(i), "10.60.0.1").andExpect(status().isNotFound());
        }
        join(guesser, code, "10.60.0.2")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "900"))
                .andExpect(jsonPath("$.message").value("초대 코드를 너무 여러 번 틀렸습니다. 15분 뒤에 다시 시도해 주세요."));
        mvc.perform(get("/api/teams/me").session(guesser)).andExpect(jsonPath("$.team").value(org.hamcrest.Matchers.nullValue()));

        MockHttpSession friend = TestAccounts.surveyed(mvc, "join-lim-friend@example.com", "친구", "STUDENT", "TEAM");
        join(friend, code, "10.60.0.3").andExpect(status().isOk());
    }

    @Test
    void wrongCodesAreLimitedPerIp() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "join-ip-owner@example.com", "주인", "STUDENT", "TEAM");
        String code = createTeam(owner, "IP 팀");
        int users = TeamController.CODE_TRIES_PER_IP / TeamController.CODE_TRIES_PER_USER;
        for (int u = 0; u < users; u++) {
            MockHttpSession guesser = TestAccounts.surveyed(mvc, "join-ip-g" + u + "@example.com", "추측" + u, "STUDENT",
                    "TEAM");
            for (int i = 0; i < TeamController.CODE_TRIES_PER_USER; i++) {
                join(guesser, wrongCode(u * 100 + i), "10.61.0.1").andExpect(status().isNotFound());
            }
        }
        MockHttpSession fresh = TestAccounts.surveyed(mvc, "join-ip-fresh@example.com", "새사람", "STUDENT", "TEAM");
        join(fresh, code, "10.61.0.1").andExpect(status().isTooManyRequests());
        join(fresh, code, "10.61.0.2").andExpect(status().isOk());
    }

    @Test
    void aRightCodeIsNotCountedAsAWrongTry() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "join-ok-owner@example.com", "주인", "STUDENT", "TEAM");
        String code = createTeam(owner, "맞힘 팀");
        long teamId = teamRepository.findByInviteCode(code).orElseThrow().getId();
        MockHttpSession me = TestAccounts.surveyed(mvc, "join-ok-me@example.com", "나", "STUDENT", "TEAM");

        for (int i = 0; i < TeamController.CODE_TRIES_PER_USER - 1; i++) {
            join(me, wrongCode(i), "10.62.0.1").andExpect(status().isNotFound());
        }
        join(me, code, "10.62.0.1").andExpect(status().isOk());
        mvc.perform(post("/api/teams/leave").session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"teamId\":" + teamId + "}"))
                .andExpect(status().isNoContent());
        join(me, wrongCode(50), "10.62.0.1").andExpect(status().isNotFound());
        join(me, wrongCode(51), "10.62.0.1").andExpect(status().isTooManyRequests());
    }

    @Test
    void aPersonAtTheTeamLimitGetsTheSameAnswerForRealAndFakeCodes() throws Exception {
        MockHttpSession other = TestAccounts.surveyed(mvc, "join-oracle-o@example.com", "다른팀", "STUDENT", "TEAM");
        String realCode = createTeam(other, "진짜 코드 팀");
        MockHttpSession member = TestAccounts.surveyed(mvc, "join-oracle-m@example.com", "팀원", "STUDENT", "TEAM");
        for (int i = 0; i < TeamService.MAX_TEAMS; i++) {
            createTeam(member, "내 팀" + i);
        }

        String real = join(member, realCode, "10.63.0.1").andExpect(status().isForbidden())
                .andReturn().getResponse().getContentAsString();
        String fake = join(member, "QQQQQQ", "10.63.0.1").andExpect(status().isForbidden())
                .andReturn().getResponse().getContentAsString();
        var fakeBody = JsonPath.parse(fake);
        var realBody = JsonPath.parse(real);
        assertThat(fakeBody.<String>read("$.requestId")).isNotBlank().isNotEqualTo(realBody.<String>read("$.requestId"));
        assertThat(fakeBody.delete("$.requestId").jsonString()).isEqualTo(realBody.delete("$.requestId").jsonString());
        for (int i = 0; i < TeamController.CODE_TRIES_PER_USER + 2; i++) {
            join(member, "QQQQQQ", "10.63.0.1").andExpect(status().isForbidden());
        }
    }

    @Test
    void aTeamMemberCannotGuessCodesForeverEither() throws Exception {
        MockHttpSession member = TestAccounts.surveyed(mvc, "join-guess-m@example.com", "팀원", "STUDENT", "TEAM");
        createTeam(member, "내 팀");
        for (int i = 0; i < TeamController.CODE_TRIES_PER_USER; i++) {
            join(member, wrongCode(i), "10.64.0.1").andExpect(status().isNotFound());
        }
        join(member, wrongCode(90), "10.64.0.1").andExpect(status().isTooManyRequests());
    }

    @Test
    void aLockFailureIsAnsweredWith409() throws Exception {
        MockHttpSession member = TestAccounts.surveyed(mvc, "join-lock@example.com", "잠금", "STUDENT", "TEAM");
        String code = createTeam(member, "잠긴 팀");
        long teamId = teamRepository.findByInviteCode(code).orElseThrow().getId();

        CountDownLatch locked = new CountDownLatch(1);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<?> holder = pool.submit(() -> transactionTemplate.executeWithoutResult(status -> {
                teamRepository.findByIdForUpdate(teamId).orElseThrow();
                locked.countDown();
                try {
                    Thread.sleep(6000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
            assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();

            mvc.perform(post("/api/teams/leave").session(member).header(HEADER, "fetch")
                            .contentType(MediaType.APPLICATION_JSON).content("{\"teamId\":" + teamId + "}"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("다른 요청과 겹쳐서 처리하지 못했습니다. 잠시 후 다시 해 주세요."));
            holder.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        mvc.perform(get("/api/teams/me").session(member)).andExpect(jsonPath("$.team.name").value("잠긴 팀"));
    }

}

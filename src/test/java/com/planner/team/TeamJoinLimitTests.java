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

// 독립 리뷰 A9·D3: 초대 코드(6자리)를 끝없이 넣어 볼 수 있었고, 팀에 있는 사람은 "있는 코드 409, 없는 코드 404"로
// 코드가 맞는지 몰래 알아볼 수 있었다. B3: 들어가기·나가기가 잠금에서 엇갈리면 500 이 났다.
// 시도 기록은 서버 메모리에 있고 테스트끼리 같이 쓰므로, 테스트마다 다른 IP 로 보낸다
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
        // 11번째는 맞는 코드여도 찾아보지 않고 429
        join(guesser, code, "10.60.0.2")
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "900"))
                .andExpect(jsonPath("$.message").value("초대 코드를 너무 여러 번 틀렸습니다. 15분 뒤에 다시 시도해 주세요."));
        mvc.perform(get("/api/teams/me").session(guesser)).andExpect(jsonPath("$.team").value(org.hamcrest.Matchers.nullValue()));

        // 다른 사람은 그 코드로 들어갈 수 있다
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
        // 같은 IP 의 새 사람도 막힌다 (계정을 새로 만들어 가며 넣어 보는 경우)
        MockHttpSession fresh = TestAccounts.surveyed(mvc, "join-ip-fresh@example.com", "새사람", "STUDENT", "TEAM");
        join(fresh, code, "10.61.0.1").andExpect(status().isTooManyRequests());
        // 다른 IP 에서는 된다. IP 에 막혀서 센 것을 되돌렸으므로 이 사람의 횟수도 그대로다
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
        // 틀린 것 9번 + 맞힌 것(세지 않음) → 한 번 더 틀릴 수 있고, 그다음은 막힌다
        join(me, wrongCode(50), "10.62.0.1").andExpect(status().isNotFound());
        join(me, wrongCode(51), "10.62.0.1").andExpect(status().isTooManyRequests());
    }

    // 팀에 있는 사람이 보내면 코드가 있든 없든 같은 409 다 (코드가 맞는지 알아볼 수 없다)
    @Test
    void aMemberGetsTheSameAnswerForRealAndFakeCodes() throws Exception {
        MockHttpSession other = TestAccounts.surveyed(mvc, "join-oracle-o@example.com", "다른팀", "STUDENT", "TEAM");
        String realCode = createTeam(other, "진짜 코드 팀");
        MockHttpSession member = TestAccounts.surveyed(mvc, "join-oracle-m@example.com", "팀원", "STUDENT", "TEAM");
        createTeam(member, "내 팀");

        String real = join(member, realCode, "10.63.0.1").andExpect(status().isConflict())
                .andReturn().getResponse().getContentAsString();
        String fake = join(member, "QQQQQQ", "10.63.0.1").andExpect(status().isConflict())
                .andReturn().getResponse().getContentAsString();
        assertThat(fake).isEqualTo(real);
        // 이미 팀에 있음(409)은 틀린 코드로 세지 않는다
        for (int i = 0; i < TeamController.CODE_TRIES_PER_USER + 2; i++) {
            join(member, "QQQQQQ", "10.63.0.1").andExpect(status().isConflict());
        }
    }

    // 잠금이 겹쳐서 DB 가 요청 하나를 실패시키면(교착, 잠금 대기 시간 초과) 500 이 아니라 409 "잠시 후 다시"다.
    // 테스트용 H2 에서 다른 일이 팀 줄을 오래 잠가 두게 해서, 나가기가 잠금을 기다리다 시간 초과로 실패하게 만든다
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
        // 아무것도 바뀌지 않았다 (팀과 팀원 그대로)
        mvc.perform(get("/api/teams/me").session(member)).andExpect(jsonPath("$.team.name").value("잠긴 팀"));
    }

}

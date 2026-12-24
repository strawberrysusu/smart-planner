package com.planner.team;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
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
import com.planner.account.AccountDeletionService;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class TeamManageTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private TeamRepository teamRepository;

    @Autowired
    private TeamMemberRepository teamMemberRepository;

    @Autowired
    private TeamService teamService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private AccountDeletionService accountDeletionService;

    private record Person(MockHttpSession session, long id) {
    }

    private Person person(String key) throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "manage-" + key + "@example.com", "사람", "STUDENT", "TEAM");
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return new Person(session, ((Number) JsonPath.read(body, "$.id")).longValue());
    }

    private ResultActions send(Person who, String path, String json) throws Exception {
        return mvc.perform(post(path).session(who.session()).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private Team createTeam(Person owner) throws Exception {
        send(owner, "/api/teams", "{\"name\":\"관리 팀\"}").andExpect(status().isCreated());
        long teamId = teamMemberRepository.findFirstByUserIdOrderByJoinedAtAscIdAsc(owner.id()).orElseThrow().getTeamId();
        return teamRepository.findById(teamId).orElseThrow();
    }

    private ResultActions join(Person who, String code) throws Exception {
        return send(who, "/api/teams/join", "{\"inviteCode\":\"" + code + "\"}");
    }

    private ResultActions remove(Person who, long teamId, long userId) throws Exception {
        return send(who, "/api/teams/members/remove", "{\"teamId\":" + teamId + ",\"userId\":" + userId + "}");
    }

    private ResultActions renew(Person who, long teamId) throws Exception {
        return send(who, "/api/teams/invite-code", "{\"teamId\":" + teamId + "}");
    }

    @Test
    void onlyTheOwnerRemovesMembersAndTheRemovedPersonLosesAccess() throws Exception {
        Person owner = person("rm-owner");
        Person second = person("rm-second");
        Person third = person("rm-third");
        Team team = createTeam(owner);
        join(second, team.getInviteCode()).andExpect(status().isOk());
        join(third, team.getInviteCode()).andExpect(status().isOk());

        remove(second, team.getId(), third.id()).andExpect(status().isForbidden());
        remove(second, team.getId(), owner.id()).andExpect(status().isForbidden());
        remove(owner, team.getId(), owner.id()).andExpect(status().isBadRequest());
        assertThat(teamMemberRepository.countByTeamId(team.getId())).isEqualTo(3);

        remove(owner, team.getId(), third.id())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.team.members.length()").value(2));
        mvc.perform(get("/api/teams/me").session(third.session()))
                .andExpect(jsonPath("$.team").value(org.hamcrest.Matchers.nullValue()));
        mvc.perform(get("/api/teams/calendar").param("month", "2026-12").session(third.session()))
                .andExpect(status().isNotFound());
        remove(owner, team.getId(), third.id()).andExpect(status().isConflict());
    }

    @Test
    void anotherTeamsOwnerOrAnOldScreenCannotTouchTheTeam() throws Exception {
        Person owner = person("x-owner");
        Person member = person("x-member");
        Person stranger = person("x-stranger");
        Team team = createTeam(owner);
        join(member, team.getInviteCode()).andExpect(status().isOk());
        Team other = createTeam(stranger);

        remove(stranger, team.getId(), member.id()).andExpect(status().isConflict());
        renew(stranger, team.getId()).andExpect(status().isConflict());
        remove(stranger, other.getId(), member.id()).andExpect(status().isConflict());
        send(owner, "/api/teams/members/remove", "{}").andExpect(status().isBadRequest());
        send(owner, "/api/teams/invite-code", "{}").andExpect(status().isBadRequest());
        assertThat(teamMemberRepository.countByTeamId(team.getId())).isEqualTo(2);
        assertThat(teamRepository.findById(team.getId()).orElseThrow().getInviteCode()).isEqualTo(team.getInviteCode());
    }

    @Test
    void renewingTheCodeStopsTheOldOne() throws Exception {
        Person owner = person("code-owner");
        Person member = person("code-member");
        Person late = person("code-late");
        Team team = createTeam(owner);
        join(member, team.getInviteCode()).andExpect(status().isOk());

        renew(member, team.getId()).andExpect(status().isForbidden());
        String body = renew(owner, team.getId()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(body, "$.team.inviteCode");

        assertThat(code).matches("[A-HJ-NP-Z2-9]{6}").isNotEqualTo(team.getInviteCode());
        join(late, team.getInviteCode()).andExpect(status().isNotFound());
        join(late, code).andExpect(status().isOk());
    }

    @Test
    void theNextPersonBecomesOwnerWhenTheOwnerLeaves() throws Exception {
        Person owner = person("next-owner");
        Person second = person("next-second");
        Person third = person("next-third");
        Team team = createTeam(owner);
        join(second, team.getInviteCode()).andExpect(status().isOk());
        join(third, team.getInviteCode()).andExpect(status().isOk());

        send(owner, "/api/teams/leave", "{\"teamId\":" + team.getId() + "}").andExpect(status().isNoContent());

        remove(third, team.getId(), second.id()).andExpect(status().isForbidden());
        remove(second, team.getId(), third.id()).andExpect(status().isOk());
    }

    private Team teamOf(String key, int size) throws Exception {
        Person owner = person(key + "-0");
        Team team = createTeam(owner);
        for (int i = 1; i < size; i++) {
            teamService.join(person(key + "-" + i).id(), team.getInviteCode());
        }
        return team;
    }

    @Test
    void aTeamHoldsAtMostTwelve() throws Exception {
        Team team = teamOf("full", 12);
        Person extra = person("full-extra");

        join(extra, team.getInviteCode())
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("팀 인원이 가득 찼어요. 한 팀은 최대 12명이에요."));
        assertThat(teamMemberRepository.findFirstByUserIdOrderByJoinedAtAscIdAsc(extra.id())).isEmpty();
    }

    @Test
    void twoPeopleCannotBothTakeTheLastSeat() throws Exception {
        for (int round = 0; round < 3; round++) {
            Team team = teamOf("seat" + round, 11);
            Person a = person("seat-a" + round);
            Person b = person("seat-b" + round);

            List<Object> results = Together.run(List.of(
                    () -> teamService.join(a.id(), team.getInviteCode()),
                    () -> teamService.join(b.id(), team.getInviteCode())));

            assertThat(results).filteredOn(r -> r instanceof TeamRuleException).hasSize(1);
            assertThat(teamMemberRepository.countByTeamId(team.getId())).isEqualTo(12);
        }
    }

    @Test
    void anOldCodeWaitingOnTheTeamLockIsRefused() throws Exception {
        Person owner = person("wait-owner");
        Person late = person("wait-late");
        Team team = createTeam(owner);
        CountDownLatch renewed = new CountDownLatch(1);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<?> holder = pool.submit(() -> transactionTemplate.executeWithoutResult(tx -> {
                teamService.renewInviteCode(owner.id(), team.getId());
                renewed.countDown();
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
            assertThat(renewed.await(5, TimeUnit.SECONDS)).isTrue();

            org.assertj.core.api.Assertions.assertThatThrownBy(() -> teamService.join(late.id(), team.getInviteCode()))
                    .isInstanceOf(TeamRuleException.class);
            holder.get(5, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        assertThat(teamMemberRepository.findFirstByUserIdOrderByJoinedAtAscIdAsc(late.id())).isEmpty();
    }

    // 팀 행을 잠근 채 first 를 처리하는 동안 탈퇴 요청이 들어온다
    private void deleteAccountWhile(Runnable first, long userId) throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<?> holder = pool.submit(() -> transactionTemplate.executeWithoutResult(tx -> {
                first.run();
                teamMemberRepository.flush();
                done.countDown();
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }));
            assertThat(done.await(5, TimeUnit.SECONDS)).isTrue();
            accountDeletionService.requestDeletion(userId);
            holder.get(5, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void accountDeletionSucceedsWhileTheOwnerRemovesThatPerson() throws Exception {
        Person owner = person("del-owner");
        Person member = person("del-member");
        Team team = createTeam(owner);
        teamService.join(member.id(), team.getInviteCode());

        deleteAccountWhile(() -> teamService.removeMember(owner.id(), team.getId(), member.id()), member.id());

        assertThat(teamMemberRepository.findFirstByUserIdOrderByJoinedAtAscIdAsc(member.id())).isEmpty();
        assertThat(teamRepository.existsById(team.getId())).isTrue();
    }

    @Test
    void accountDeletionKeepsATeamSomeoneIsJoining() throws Exception {
        Person last = person("keep-last");
        Person joiner = person("keep-joiner");
        Team team = createTeam(last);

        deleteAccountWhile(() -> teamService.join(joiner.id(), team.getInviteCode()), last.id());

        assertThat(teamRepository.existsById(team.getId())).isTrue();
        assertThat(teamMemberRepository.countByTeamId(team.getId())).isEqualTo(1);
    }


    private ResultActions writeMemo(Person who, String url, String text, int revision) throws Exception {
        return mvc.perform(put(url).session(who.session()).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":\"" + text + "\",\"revision\":" + revision + "}"));
    }

    @Test
    void teamMemoIsSharedOnlyWithCurrentMembersAndRejectsStaleChanges() throws Exception {
        Person owner = person("memo-owner");
        Person editor = person("memo-editor");
        Person other = person("memo-other");
        Team team = createTeam(owner);
        String url = "/api/teams/" + team.getId() + "/memo";
        String otherUrl = "/api/teams/" + createTeam(other).getId() + "/memo";
        join(editor, team.getInviteCode()).andExpect(status().isOk());
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).session(owner.session())).andExpect(jsonPath("$.text").value(""));
        writeMemo(editor, url, "회의 준비", 0).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(1));
        mvc.perform(get(url).session(owner.session())).andExpect(jsonPath("$.text").value("회의 준비"));
        writeMemo(owner, url, "중복 수정", 0).andExpect(status().isConflict());
        writeMemo(owner, url, "x".repeat(4001), 1).andExpect(status().isBadRequest());
        mvc.perform(get(otherUrl).session(other.session())).andExpect(jsonPath("$.text").value(""));
        mvc.perform(get(url).session(other.session())).andExpect(status().isForbidden());
        writeMemo(other, url, "다른 팀", 1).andExpect(status().isForbidden());
        remove(owner, team.getId(), editor.id()).andExpect(status().isOk());
        mvc.perform(get(url).session(editor.session())).andExpect(status().isForbidden());
        writeMemo(editor, url, "삭제 시도", 1).andExpect(status().isForbidden());
        mvc.perform(get(url).session(owner.session())).andExpect(jsonPath("$.text").value("회의 준비"));
        writeMemo(owner, url, "", 1).andExpect(status().isOk()).andExpect(jsonPath("$.revision").value(2));
    }
}

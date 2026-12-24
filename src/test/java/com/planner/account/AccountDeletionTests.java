package com.planner.account;

import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.settingsHeaders;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.auth.LoginSession;
import com.planner.common.RuleException;
import com.planner.spoon.KokedamaColor;
import com.planner.spoon.KokedamaService;
import com.planner.spoon.SpoonService;
import com.planner.spoon.SpoonShopItem;
import com.planner.spoon.SpoonShopService;
import com.planner.support.TestAccounts;
import com.planner.support.Together;
import com.planner.team.TeamMemberRepository;
import com.planner.team.TeamRepository;
import com.planner.user.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class AccountDeletionTests {

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired TeamRepository teams;
    @Autowired TeamMemberRepository teamMembers;
    @Autowired AccountDeletionRepository deletions;
    @Autowired AccountDeletionService service;
    @Autowired JdbcTemplate db;
    @Autowired Clock clock;
    @Autowired SpoonService spoons;
    @Autowired SpoonShopService shop;
    @Autowired KokedamaService kokedamas;

    private long userId(MockHttpSession session) throws Exception {
        return ((Number) session.getAttribute(LoginSession.USER_ID)).longValue();
    }

    @Test
    void deletionImmediatelyRevokesAccessAndLeavesTeamThenCleanupRemovesAssociatedRecords() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "delete-owner@example.com", "주인", "STUDENT", "TEAM");
        MockHttpSession member = TestAccounts.surveyed(mvc, "delete-member@example.com", "팀원", "STUDENT", "TEAM");
        long ownerId = userId(owner);
        db.update("insert into google_identities (user_id, google_subject) values (?, ?)", ownerId, new byte[]{1, 4, 8, 3});
        db.update("insert into notifications (user_id, message, created_at, mail_state, mail_next_at)"
                + " values (?, '예약 알림', current_timestamp, 'RETRY', current_timestamp)", ownerId);
        for (int day = 7; day > 0; day--) {
            var date = java.time.LocalDate.now(com.planner.config.TimeConfig.ZONE).minusDays(day);
            db.update("insert into spoon_entries (user_id, amount, requested_amount, kind, source_key, created_at, month_key, week_start) values (?,0,10,'ACTIVITY',?,?,?,?)",
                    ownerId, "schedule:" + day, date.atStartOfDay(), java.time.YearMonth.from(date).toString(), date);
        }
        shop.buy(ownerId, SpoonShopItem.NUTRIENT, "color");
        kokedamas.changeColor(ownerId, KokedamaColor.PINK);
        spoons.recordActivity(userId(member), 10, "schedule:1");
        String teamBody = mvc.perform(post("/api/teams").session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"삭제 팀\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long teamId = ((Number) JsonPath.read(teamBody, "$.team.id")).longValue();
        String code = JsonPath.read(teamBody, "$.team.inviteCode");
        mvc.perform(post("/api/teams/join").session(member).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"inviteCode\":\"" + code + "\"}"))
                .andExpect(status().isOk());

        mvc.perform(post("/api/schedules").session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-12-03\",\"startTime\":\"09:00\",\"title\":\"삭제할 일정\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/tasks/lists").session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"delete-list\",\"title\":\"삭제 목록\",\"color\":\"primary\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/tasks").session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"delete-task\",\"listId\":\"delete-list\",\"title\":\"삭제 할 일\","
                                + "\"notes\":\"\",\"dueDate\":null,\"layer\":\"focus\",\"spoons\":1,"
                                + "\"completed\":false,\"starred\":false,\"createdAt\":1,\"subtasks\":[]}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/goals").session(owner).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"삭제 목표\",\"requestId\":\"delete-goal-request\"}"))
                .andExpect(status().isCreated());

        mvc.perform(delete("/api/account").session(owner).headers(settingsHeaders(mvc, owner))
                        .header(HEADER, "fetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_DELETION"))
                .andExpect(jsonPath("$.graceDays").value(15))
                .andExpect(jsonPath("$.scheduledFor").isString());
        assertThat(owner.isInvalid()).isTrue();
        assertThat(db.queryForObject("select count(*) from google_identities where user_id = ?", Integer.class, ownerId)).isOne();
        assertThat(db.queryForObject("select count(*) from notifications where user_id = ? and mail_state = 'CANCELLED'"
                + " and mail_next_at is null", Integer.class, ownerId)).isOne();
        assertThat(users.findById(ownerId).orElseThrow().isDeletionPending()).isTrue();
        assertThat(teamMembers.findFirstByUserIdOrderByJoinedAtAscIdAsc(ownerId)).isEmpty();
        assertThat(teams.existsById(teamId)).isTrue();
        assertThat(teamMembers.countByTeamId(teamId)).isOne();
        // 유예 기간에는 개인 자료가 남아 있지만 로그인과 요청은 막힌다.
        assertThat(db.queryForObject("select count(*) from schedules where user_id = ?", Integer.class, ownerId))
                .isEqualTo(1);
        assertThat(deletions.findByUserId(ownerId).orElseThrow().isCompleted()).isFalse();
        var prompt = mvc.perform(post("/api/auth/login").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"delete-owner@example.com\",\"password\":\"plan-test-77\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_RECOVERY_REQUIRED"))
                .andReturn().getRequest().getSession(false);
        assertThat(prompt.getAttribute(LoginSession.USER_ID)).isNull();
        mvc.perform(get("/api/teams/me").session(member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.team.members.length()").value(1));

        assertThat(kokedamas.view(ownerId).color()).isEqualTo(KokedamaColor.PINK);
        var deletion = deletions.findByUserId(ownerId).orElseThrow();
        assertThat(deletion.getScheduledFor()).isEqualTo(deletion.getRequestedAt().plusDays(15));
        service.purgeDue(deletion.getScheduledFor().minusSeconds(1), 100);
        assertThat(users.existsById(ownerId)).isTrue();
        int purged = service.purgeDue(deletion.getScheduledFor(), 100);
        assertThat(purged).isGreaterThanOrEqualTo(1);
        assertThat(users.findById(ownerId)).isEmpty();
        assertThat(deletions.findByUserId(ownerId).orElseThrow().isCompleted()).isTrue();
        for (String table : new String[] { "schedules:user_id", "tasks:user_id", "task_lists:user_id", "goals:user_id",
                "creation_receipts:owner_id", "activity_logs:user_id", "day_labels:user_id", "labels:user_id",
                "notifications:user_id", "spoon_entries:user_id", "spoon_items:user_id", "kokedamas:user_id",
                "google_identities:user_id" }) {
            String[] parts = table.split(":");
            assertThat(db.queryForObject("select count(*) from " + parts[0] + " where " + parts[1] + " = ?",
                    Integer.class, ownerId)).as(table).isZero();
        }
        assertThat(teams.existsById(teamId)).isTrue();
        assertThat(teamMembers.findFirstByUserIdOrderByJoinedAtAscIdAsc(userId(member))).isPresent();
        assertThat(spoons.status(userId(member)).growth().activity()).isEqualTo(10);
    }

    @Test
    void onlyOneConcurrentRestoreSucceedsAndStaleDeletionCannotDeleteTheRecoveredAccount() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "restore-once@example.com", "복구", "STUDENT", "SOLO");
        long id = userId(session);
        int before = LoginSession.getSessionVersion(session);
        var pending = service.requestDeletion(id, before);
        int version = users.findById(id).orElseThrow().getSessionVersion();
        var outcomes = Together.run(List.of(() -> service.restore(id, version), () -> service.restore(id, version)));
        assertThat(outcomes.stream().filter(RuleException.class::isInstance)).hasSize(1);
        assertThat(outcomes.stream().filter(com.planner.user.User.class::isInstance)).hasSize(1);
        assertThat(deletions.findByUserId(id)).isEmpty();
        assertThatThrownBy(() -> service.requestDeletion(id, before)).isInstanceOf(RuleException.class);
        service.purgeDue(pending.scheduledFor().plusDays(1), 100);
        assertThat(users.findById(id).orElseThrow().isDeletionPending()).isFalse();
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isUnauthorized());
    }

    @Test
    void lastMemberDeletionRemovesTheTeamAndRequiresReauth() throws Exception {
        MockHttpSession solo = TestAccounts.surveyed(mvc, "delete-solo@example.com", "혼자", "STUDENT", "TEAM");
        long id = userId(solo);
        String teamBody = mvc.perform(post("/api/teams").session(solo).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"혼자 팀\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long teamId = ((Number) JsonPath.read(teamBody, "$.team.id")).longValue();

        mvc.perform(delete("/api/account").session(solo).header("X-Planner-User", String.valueOf(id))
                        .header(HEADER, "fetch"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REAUTH_REQUIRED"));
        assertThat(teams.existsById(teamId)).isTrue();

        mvc.perform(delete("/api/account").session(solo).headers(settingsHeaders(mvc, solo))
                        .header(HEADER, "fetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING_DELETION"));
        assertThat(teams.existsById(teamId)).isFalse();
    }

    @Test
    void requestRevokesPersistentDeviceTokens() throws Exception {
        TestAccounts.signUp(mvc, "delete-device@example.com", "기기");
        var login = mvc.perform(post("/api/auth/login").session(new MockHttpSession()).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"delete-device@example.com\",\"password\":\"plan-test-77\","
                                + "\"rememberMe\":true}"))
                .andExpect(status().isOk()).andReturn();
        MockHttpSession session = (MockHttpSession) login.getRequest().getSession(false);
        long id = userId(session);
        assertThat(db.queryForObject("select count(*) from persistent_logins where user_id = ?", Integer.class, id))
                .isPositive();

        mvc.perform(delete("/api/account").session(session).headers(settingsHeaders(mvc, session))
                        .header(HEADER, "fetch"))
                .andExpect(status().isOk());
        assertThat(db.queryForObject("select count(*) from persistent_logins where user_id = ?", Integer.class, id))
                .isZero();
    }

}

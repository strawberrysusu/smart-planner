package com.planner.account;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.planner.common.RuleException;
import com.planner.notification.NotificationRepository;
import com.planner.team.TeamMember;
import com.planner.team.TeamMemberRepository;
import com.planner.team.TeamRepository;
import com.planner.team.TeamShares;
import com.planner.user.User;
import com.planner.user.UserRepository;

@Service
public class AccountDeletionService {

    public static final int DEFAULT_GRACE_DAYS = 15;
    public static final int BATCH_SIZE = 100;

    private final UserRepository users;
    private final TeamRepository teams;
    private final TeamMemberRepository teamMembers;
    private final AccountDeletionRepository deletions;
    private final NotificationRepository notifications;
    private final TeamShares shares;
    private final JdbcTemplate db;
    private final Clock clock;
    private final int graceDays;
    private final ApplicationEventPublisher events;

    public AccountDeletionService(UserRepository users, TeamRepository teams, TeamMemberRepository teamMembers,
            AccountDeletionRepository deletions, NotificationRepository notifications, TeamShares shares, JdbcTemplate db, Clock clock,
            @Value("${planner.account.deletion-grace-days:" + DEFAULT_GRACE_DAYS + "}") int graceDays,
            ApplicationEventPublisher events) {
        if (graceDays < 0) {
            throw new IllegalArgumentException("planner.account.deletion-grace-days must not be negative");
        }
        this.users = users;
        this.teams = teams;
        this.teamMembers = teamMembers;
        this.deletions = deletions;
        this.notifications = notifications;
        this.shares = shares;
        this.db = db;
        this.clock = clock;
        this.graceDays = graceDays;
        this.events = events;
    }

    public record DeletionResult(String status, LocalDateTime requestedAt, LocalDateTime scheduledFor,
            int graceDays) {
    }

    // 팀 잠금을 기다린 뒤 팀원 수와 소속을 새로 읽어야 해서 READ_COMMITTED를 쓴다
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DeletionResult requestDeletion(Long userId) {
        return requestDeletion(userId, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public DeletionResult requestDeletion(Long userId, Integer expectedVersion) {
        User user = users.findByIdForUpdate(userId)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."));
        if (expectedVersion != null && user.getSessionVersion() != expectedVersion) {
            throw new RuleException(HttpStatus.CONFLICT, "로그인 상태가 바뀌었어요. 다시 로그인해 주세요.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        AccountDeletion record = deletions.lockByUserId(userId).orElse(null);
        if (record != null && record.isCompleted()) {
            throw new RuleException(HttpStatus.CONFLICT, "이미 삭제된 계정입니다.");
        }
        if (record == null) {
            record = deletions.save(new AccountDeletion(userId, now, now.plusDays(graceDays)));
        }
        user.requestDeletion(now, record.getScheduledFor());
        revokeAccessNow(userId);
        leaveTeams(userId);
        clearSharing(user);
        return new DeletionResult("PENDING_DELETION", record.getRequestedAt(), record.getScheduledFor(), graceDays);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public User restore(Long userId, int expectedVersion) {
        User user = users.findByIdForUpdate(userId).orElseThrow(RecoveryError::expired);
        if (!user.isDeletionPending() || user.getSessionVersion() != expectedVersion) {
            throw RecoveryError.expired();
        }
        AccountDeletion record = deletions.lockByUserId(userId)
                .filter(row -> !row.isCompleted()).orElseThrow(RecoveryError::expired);
        LocalDateTime now = LocalDateTime.now(clock);
        if (user.getDeletionScheduledFor() == null || !now.isBefore(user.getDeletionScheduledFor())
                || !now.isBefore(record.getScheduledFor())) {
            throw new RecoveryError("ACCOUNT_RECOVERY_CLOSED", "탈퇴 취소 기한이 지났어요.");
        }
        clearSharing(user);
        deletions.delete(record);
        user.cancelDeletion();
        return user;
    }

    private static final class RecoveryError extends RuleException {
        private RecoveryError(String code, String message) {
            super(HttpStatus.CONFLICT, message, code);
        }

        static RecoveryError expired() {
            return new RecoveryError("ACCOUNT_RECOVERY_EXPIRED", "계정 복구 확인이 만료되었어요. 다시 로그인해 주세요.");
        }
    }

    // 직접 연결된 Google 식별자는 복구 때 본인 확인에 필요하므로 영구 삭제할 때 지운다.
    private void revokeAccessNow(Long userId) {
        db.update("delete from persistent_logins where user_id = ?", userId);
        db.update("delete from google_account_pairs where primary_user_id = ? or alternate_user_id = ?", userId, userId);
        db.update("update notifications set mail_state = 'CANCELLED', mail_next_at = null"
                + " where user_id = ? and mail_state in ('PENDING', 'RETRY', 'SENDING')", userId);
        db.update("delete from creation_receipts where owner_id = ?", userId);
    }

    // 일반 팀 탈퇴와 달리, 복구 후 처음 가입하는 팀에 이전 자료가 자동으로 공유되면 안 된다.
    private void clearSharing(User user) {
        user.changeGoalsShared(false);
        db.update("update schedules set private_to_me = true, memo_shared = false, revision = coalesce(revision, 0) + 1"
                + " where user_id = ? and (private_to_me is null or private_to_me = false or memo_shared = true)", user.getId());
        db.update("update task_lists set shared = false where user_id = ? and shared = true", user.getId());
    }

    // 두 사람이 같은 팀들에서 동시에 나가도 서로 기다리다 멈추지 않게 팀 번호 순서로 잠근다
    private void leaveTeams(Long userId) {
        teamMembers.findByUserIdOrderByJoinedAtAscIdAsc(userId).stream().map(TeamMember::getTeamId).sorted()
                .forEach(teamId -> leaveTeam(userId, teamId));
    }

    private void leaveTeam(Long userId, Long teamId) {
        var team = teams.findByIdForUpdate(teamId);
        // 잠금을 기다리는 동안 방장이 내보냈을 수 있다
        var current = teamMembers.findByTeamIdAndUserId(teamId, userId);
        if (current.isEmpty()) {
            return;
        }
        TeamMember member = current.get();
        notifications.clearInviteNotices(member.getId());
        db.update("delete from meeting_invites where host_id = ? or guest_id = ?", member.getId(), member.getId());
        teamMembers.delete(member);
        shares.closeTo(userId, teamId);
        if (team.isPresent() && teamMembers.countByTeamId(teamId) == 0) {
            teams.delete(team.get());
        }
    }

    @Transactional
    public int purgeDue() {
        return purgeDue(LocalDateTime.now(clock), BATCH_SIZE);
    }

    @Transactional
    public int purgeDue(LocalDateTime now, int limit) {
        List<Long> due = deletions.findDueUserIds(now, PageRequest.of(0, Math.max(1, Math.min(limit, BATCH_SIZE))));
        int purged = 0;
        for (Long userId : due) {
            // 목록 조회 직후 복구되거나 새 탈퇴를 신청할 수 있어 회원 → 예약 순서로 잠근 뒤 다시 확인한다.
            User user = users.findByIdForUpdate(userId).orElse(null);
            AccountDeletion record = deletions.lockByUserId(userId).orElse(null);
            if (record == null || record.isCompleted() || record.getScheduledFor().isAfter(now)) continue;
            if (user != null) {
                if (!user.isDeletionPending() || user.getDeletionScheduledFor() == null
                        || user.getDeletionScheduledFor().isAfter(now)) continue;
                leaveTeams(userId);
                deletePersonalData(userId);
                db.queryForList("select provider_subject from social_identities where provider = 'kakao' and user_id = ?",
                        byte[].class, userId).forEach(id -> events.publishEvent(new KakaoUnlink.Target(id)));
                db.update("delete from users where id = ?", userId);
            }
            record.complete(now);
            purged++;
        }
        return purged;
    }

    private void deletePersonalData(Long userId) {
        // 외래 키 때문에 자식 행부터 지운다. leaveTeams 뒤에도 예전 초대가 남을 수 있어 한 번 더 지운다.
        db.update("delete from meeting_invites where schedule_id in (select id from schedules where user_id = ?)", userId);
        db.update("delete from schedule_away_markers where schedule_id in (select id from schedules where user_id = ?)",
                userId);
        db.update("delete from repeat_slots where schedule_id in (select id from schedules where user_id = ?)", userId);
        db.update("delete from schedule_extra_reminders where schedule_id in (select id from schedules where user_id = ?)",
                userId);
        db.update("delete from notifications where user_id = ? or schedule_id in"
                + " (select id from schedules where user_id = ?)", userId, userId);
        db.update("delete from schedules where user_id = ?", userId);
        db.update("delete from day_labels where user_id = ?", userId);
        db.update("delete from labels where user_id = ?", userId);
        db.update("delete from spoon_items where user_id = ?", userId);
        db.update("delete from spoon_entries where user_id = ?", userId);
        db.update("delete from kokedamas where user_id = ?", userId);
        db.update("delete from goals where user_id = ?", userId);
        db.update("delete from tasks where user_id = ?", userId);
        db.update("delete from task_lists where user_id = ?", userId);
        db.update("delete from interview_questions where user_id = ?", userId);
        db.update("delete from recommend_items where user_id = ?", userId);
        db.update("delete from recommend_categories where user_id = ?", userId);
        db.update("delete from preset_copies where user_id = ?", userId);
        db.update("delete from activity_logs where user_id = ?", userId);
        db.update("delete from repeat_receipts where owner_id = ?", userId);
        db.update("delete from creation_receipts where owner_id = ?", userId);
        db.update("delete from persistent_logins where user_id = ?", userId);
        db.update("delete from google_identities where user_id = ?", userId);
        db.update("delete from google_account_pairs where primary_user_id = ? or alternate_user_id = ?", userId, userId);
        db.update("delete from meeting_invites where host_id in (select id from team_members where user_id = ?)"
                + " or guest_id in (select id from team_members where user_id = ?)", userId, userId);
        db.update("delete from team_members where user_id = ?", userId);
    }

}

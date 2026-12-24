package com.planner.team;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.planner.common.RuleException;
import com.planner.user.UserRepository;

// 일정·할 일 목록·목표를 어느 팀에 보여 줄지 정한다. 호출하는 쪽이 회원 행을 먼저 잠가야
// 자료를 저장하는 사이에 팀에서 나가 다른 팀 번호가 남는 일이 없다.
@Component
public class TeamShares {

    static final String PICK_AGAIN = "팀 정보가 바뀌었어요. 보여 줄 팀을 다시 골라 주세요.";

    private final TeamMemberRepository members;
    private final UserRepository users;
    private final JdbcTemplate db;

    public TeamShares(TeamMemberRepository members, UserRepository users, JdbcTemplate db) {
        this.members = members;
        this.users = users;
        this.db = db;
    }

    public record Choice(boolean shared, Set<Long> teamIds) {
        public static final Choice NONE = new Choice(false, Set.of());
    }

    // wanted가 null이면 팀을 고르는 칸이 없는 예전 화면이다. 팀이 하나면 그 팀이고, 여럿이면 정할 수 없어 null을 돌려준다.
    // 팀이 없는 회원의 공유 표시는 그대로 두었다가 첫 팀에 들어갈 때 그 팀에 보여 준다.
    public Choice choose(Long userId, boolean shared, Collection<Long> wanted, Collection<Long> current) {
        if (!shared) {
            return Choice.NONE;
        }
        List<Long> mine = members.findByUserIdOrderByJoinedAtAscIdAsc(userId).stream().map(TeamMember::getTeamId).toList();
        if (wanted != null) {
            Set<Long> chosen = new HashSet<>(wanted);
            if (!new HashSet<>(mine).containsAll(chosen)) {
                throw new RuleException(HttpStatus.BAD_REQUEST, PICK_AGAIN);
            }
            return new Choice(mine.isEmpty() || !chosen.isEmpty(), chosen);
        }
        if (!current.isEmpty()) {
            return new Choice(true, new HashSet<>(current));
        }
        return mine.size() > 1 ? null : new Choice(true, new HashSet<>(mine));
    }

    // 팀이 없을 때 공유로 표시해 둔 자료를 첫 팀에 보여 준다. 두 번째 팀부터는 아무것도 자동으로 보여 주지 않는다.
    void openToFirstTeam(Long userId, Long teamId) {
        members.flush();
        db.update("insert into schedule_teams (schedule_id, team_id) select s.id, ? from schedules s"
                + " where s.user_id = ? and (s.private_to_me is null or s.private_to_me = false)", teamId, userId);
        // 열어 둔 수정 창이 예전 팀 선택으로 덮어쓰지 못하게 한다
        db.update("update schedules set revision = coalesce(revision, 0) + 1"
                + " where user_id = ? and deleted_at is null and (private_to_me is null or private_to_me = false)", userId);
        db.update("insert into task_list_teams (task_list_id, team_id) select l.id, ? from task_lists l"
                + " where l.user_id = ? and l.shared = true", teamId, userId);
    }

    // 팀원 행을 지운 뒤 부른다. 다른 팀이 남아 있으면 이 팀에만 보이던 자료를 나만 보기로 돌려
    // 남은 팀에 드러나지 않게 한다. 마지막 팀이었다면 공유 표시를 유지한다.
    public void closeTo(Long userId, Long teamId) {
        members.flush();
        List<TeamMember> left = members.findByUserIdOrderByJoinedAtAscIdAsc(userId);
        db.update("update schedules set revision = coalesce(revision, 0) + 1 where user_id = ?"
                + " and id in (select schedule_id from schedule_teams where team_id = ?)", userId, teamId);
        if (!left.isEmpty()) {
            // 메모 공유도 함께 꺼서, 나중에 다른 팀을 고르기만 해도 예전 팀에 보여 주던 메모가 열리는 일을 막는다
            db.update("update schedules set private_to_me = true, memo_shared = false where user_id = ?"
                    + " and id in (select schedule_id from schedule_teams where team_id = ?)"
                    + " and not exists (select 1 from schedule_teams o where o.schedule_id = schedules.id and o.team_id <> ?)", userId, teamId, teamId);
            db.update("update task_lists set shared = false where user_id = ?"
                    + " and id in (select task_list_id from task_list_teams where team_id = ?)"
                    + " and not exists (select 1 from task_list_teams o where o.task_list_id = task_lists.id and o.team_id <> ?)", userId, teamId, teamId);
            boolean goalsShared = left.stream().anyMatch(TeamMember::isGoalsShared);
            users.findById(userId).filter(user -> user.isGoalsShared() != goalsShared).ifPresent(user -> {
                user.changeGoalsShared(goalsShared);
                users.saveAndFlush(user);
            });
        }
        db.update("delete from schedule_teams where team_id = ?"
                + " and schedule_id in (select id from schedules where user_id = ?)", teamId, userId);
        db.update("delete from task_list_teams where team_id = ?"
                + " and task_list_id in (select id from task_lists where user_id = ?)", teamId, userId);
    }
}

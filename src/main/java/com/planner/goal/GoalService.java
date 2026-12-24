package com.planner.goal;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.common.RuleException;
import com.planner.goal.GoalResponses.GoalListResponse;
import com.planner.goal.GoalResponses.GoalResponse;
import com.planner.team.TeamMember;
import com.planner.team.TeamMemberRepository;
import com.planner.team.TeamShares;
import com.planner.user.User;
import com.planner.user.UserRepository;

@Service
public class GoalService {

    static final String SAME_TITLE = "이미 같은 목표가 있습니다.";

    private final GoalRepository goalRepository;
    private final UserRepository userRepository;
    private final TeamMemberRepository members;
    private final TeamShares shares;
    private final Clock clock;

    public GoalService(GoalRepository goalRepository, UserRepository userRepository, TeamMemberRepository members,
            TeamShares shares, Clock clock) {
        this.members = members;
        this.shares = shares;
        this.goalRepository = goalRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    public GoalListResponse list(Long userId) {
        var user = userRepository.findById(userId)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."));
        List<GoalResponse> goals = new ArrayList<>();
        for (Goal goal : goalRepository.findByUserIdOrderByIdAsc(userId)) {
            goals.add(GoalResponse.from(goal));
        }
        return new GoalListResponse(goals, Goal.MAX_PER_USER, Goal.TITLE_MAX, user.isGoalsShared(),
                sharedTeamIds(members.findByUserIdOrderByJoinedAtAscIdAsc(userId)));
    }

    @Transactional
    public GoalListResponse changeShared(Long userId, boolean shared, List<Long> teamIds) {
        User user = lockUser(userId);
        List<TeamMember> mine = members.findByUserIdOrderByJoinedAtAscIdAsc(userId);
        TeamShares.Choice choice = shares.choose(userId, shared, teamIds, sharedTeamIds(mine));
        if (choice == null) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "공유할 팀을 골라 주세요.");
        }
        user.changeGoalsShared(choice.shared());
        for (TeamMember member : mine) {
            member.changeGoalsShared(choice.teamIds().contains(member.getTeamId()));
        }
        return list(userId);
    }

    @Transactional
    public void create(Long userId, String title, LocalDate targetDate) {
        lockUser(userId);
        List<Goal> goals = goalRepository.findByUserIdOrderByIdAsc(userId);
        if (goals.size() >= Goal.MAX_PER_USER) {
            throw new RuleException(HttpStatus.CONFLICT, "목표는 " + Goal.MAX_PER_USER + "개까지 만들 수 있습니다.");
        }
        for (Goal goal : goals) {
            if (goal.getTitle().equalsIgnoreCase(title)) {
                throw new RuleException(HttpStatus.CONFLICT, SAME_TITLE);
            }
        }
        goalRepository.save(new Goal(userId, title, targetDate, LocalDateTime.now(clock)));
    }

    @Transactional
    public void changeDone(Long userId, Long goalId, boolean done) {
        lockUser(userId);
        findMine(userId, goalId).changeDone(done, LocalDateTime.now(clock));
    }

    @Transactional
    public void delete(Long userId, Long goalId) {
        lockUser(userId);
        goalRepository.delete(findMine(userId, goalId));
    }

    private static List<Long> sharedTeamIds(List<TeamMember> mine) {
        return mine.stream().filter(TeamMember::isGoalsShared).map(TeamMember::getTeamId).sorted().toList();
    }

    private Goal findMine(Long userId, Long goalId) {
        return goalRepository.findByIdAndUserId(goalId, userId)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "목표를 찾을 수 없습니다."));
    }

    private User lockUser(Long userId) {
        return userRepository.findByIdForUpdate(userId).orElseThrow();
    }

}

package com.planner.team;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.planner.activity.ActivityAction;
import com.planner.activity.ActivityCategory;
import com.planner.activity.ActivityService;
import com.planner.calendar.CalendarResponses.TeamScheduleResponse;
import com.planner.calendar.DayLabel;
import com.planner.calendar.DayLabelRepository;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.goal.Goal;
import com.planner.goal.GoalRepository;
import com.planner.label.Label;
import com.planner.label.LabelRepository;
import com.planner.label.LabelResponse;
import com.planner.notification.NotificationRepository;
import com.planner.spoon.SpoonService;
import com.planner.task.Task;
import com.planner.task.TaskList;
import com.planner.task.TaskListRepository;
import com.planner.task.TaskRepository;
import com.planner.team.TeamResponses.MemberMonth;
import com.planner.team.TeamResponses.MemberResponse;
import com.planner.team.TeamResponses.MyTeamResponse;
import com.planner.team.TeamResponses.TeamBrief;
import com.planner.team.TeamResponses.TeamDayLabelResponse;
import com.planner.team.TeamResponses.TeamGoalResponse;
import com.planner.team.TeamResponses.TeamMonthResponse;
import com.planner.team.TeamResponses.TeamResponse;
import com.planner.team.TeamResponses.TeamTaskListResponse;
import com.planner.team.TeamResponses.TeamTaskResponse;
import com.planner.user.User;
import com.planner.user.UserRepository;

@Service
public class TeamService {

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 6;
    static final int MAX_MEMBERS = 12;

    static final String ALREADY_IN_TEAM = "이미 들어가 있는 팀이에요.";
    static final int MAX_TEAMS = 10;
    static final String TEAM_LIMIT = "팀은 최대 " + MAX_TEAMS + "개까지 들어갈 수 있어요. 안 쓰는 팀에서 나간 뒤 다시 해 주세요.";
    static final String TEAM_CHANGED = "팀 정보가 바뀌었습니다. 다시 확인해 주세요.";
    static final String TEAM_FULL = "팀 인원이 가득 찼어요. 한 팀은 최대 " + MAX_MEMBERS + "명이에요.";
    static final String OWNER_ONLY = "방장만 할 수 있어요.";

    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final UserRepository userRepository;
    private final LabelRepository labelRepository;
    private final DayLabelRepository dayLabelRepository;
    private final ScheduleRepository scheduleRepository;
    private final TaskListRepository taskListRepository;
    private final TaskRepository taskRepository;
    private final GoalRepository goalRepository;
    private final ActivityService activity;
    private final SpoonService spoons;
    private final NotificationRepository notifications;
    private final TeamShares shares;
    private final SecureRandom random = new SecureRandom();

    public TeamService(TeamRepository teamRepository, TeamMemberRepository teamMemberRepository,
            UserRepository userRepository, LabelRepository labelRepository, DayLabelRepository dayLabelRepository,
            ScheduleRepository scheduleRepository, TaskListRepository taskListRepository,
            TaskRepository taskRepository, GoalRepository goalRepository, ActivityService activity, SpoonService spoons,
            NotificationRepository notifications, TeamShares shares) {
        this.shares = shares;
        this.notifications = notifications;
        this.spoons = spoons;
        this.teamRepository = teamRepository;
        this.teamMemberRepository = teamMemberRepository;
        this.userRepository = userRepository;
        this.labelRepository = labelRepository;
        this.dayLabelRepository = dayLabelRepository;
        this.scheduleRepository = scheduleRepository;
        this.taskListRepository = taskListRepository;
        this.taskRepository = taskRepository;
        this.goalRepository = goalRepository;
        this.activity = activity;
    }

    public static String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    @Transactional
    public Team create(Long userId, String name) {
        User user = userRepository.findByIdForUpdate(userId).orElseThrow();
        checkTeamLimit(userId);
        Team team = teamRepository.save(new Team(name.trim(), newInviteCode()));
        addMember(team, user);
        spoons.recordFirst(userId, SpoonService.First.TEAM);
        activity.record(userId, ActivityCategory.TEAM, ActivityAction.CREATED, team.getId(),
                "팀 '" + team.getName() + "' 만들었어요.");
        return team;
    }

    // MySQL 기본 격리 수준에서는 잠금을 기다리기 전의 스냅샷으로 인원을 세게 되므로 READ_COMMITTED가 필요하다
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Team join(Long userId, String inviteCode) {
        User user = userRepository.findByIdForUpdate(userId).orElseThrow();
        // 코드를 찾기 전에 확인한다. 뒤에서 확인하면 더 들어갈 수 없는 사람이 답을 보고 진짜 코드를 가려낼 수 있다
        checkTeamLimit(userId);
        String code = normalizeCode(inviteCode);
        // 번호만 읽는다. 팀을 먼저 읽어 두면 잠근 뒤에도 바뀌기 전 코드가 보인다
        Long teamId = teamRepository.findIdByInviteCode(code).orElseThrow(TeamService::codeNotFound);
        Team team = teamRepository.findByIdForUpdate(teamId)
                .filter(found -> found.getInviteCode().equals(code))
                .orElseThrow(TeamService::codeNotFound);
        if (teamMemberRepository.findByTeamIdAndUserId(teamId, userId).isPresent()) {
            throw new TeamRuleException(HttpStatus.CONFLICT, ALREADY_IN_TEAM);
        }
        if (teamMemberRepository.countByTeamId(teamId) >= MAX_MEMBERS) {
            throw new TeamRuleException(HttpStatus.FORBIDDEN, TEAM_FULL);
        }
        addMember(team, user);
        spoons.recordFirst(userId, SpoonService.First.TEAM);
        activity.record(userId, ActivityCategory.TEAM, ActivityAction.JOINED, team.getId(),
                "팀 '" + team.getName() + "'에 들어갔어요.");
        return team;
    }

    private void checkTeamLimit(Long userId) {
        if (teamMemberRepository.countByUserId(userId) >= MAX_TEAMS) {
            throw new TeamRuleException(HttpStatus.FORBIDDEN, TEAM_LIMIT);
        }
    }

    private void addMember(Team team, User user) {
        boolean first = !teamMemberRepository.existsByUserId(user.getId());
        TeamMember member = new TeamMember(team.getId(), user.getId());
        member.changeGoalsShared(first && user.isGoalsShared());
        teamMemberRepository.save(member);
        if (first) {
            shares.openToFirstTeam(user.getId(), team.getId());
        }
    }

    private static TeamRuleException codeNotFound() {
        return new TeamRuleException(HttpStatus.NOT_FOUND, "초대 코드를 찾을 수 없습니다.");
    }

    // 들어가기와 같이 회원, 팀 순서로 잠근다
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void leave(Long userId, Long teamId) {
        userRepository.findByIdForUpdate(userId).orElseThrow();
        Optional<Team> team = teamRepository.findByIdForUpdate(teamId);
        Optional<TeamMember> me = teamMemberRepository.findByTeamIdAndUserId(teamId, userId);
        if (team.isEmpty() || me.isEmpty()) {
            throw new TeamRuleException(HttpStatus.CONFLICT, TEAM_CHANGED);
        }
        removeWithInviteNotices(me.get());
        if (teamMemberRepository.countByTeamId(teamId) == 0) {
            teamRepository.delete(team.get());
        }
        activity.record(userId, ActivityCategory.TEAM, ActivityAction.LEFT, teamId,
                "팀 '" + team.get().getName() + "'에서 나왔어요.");
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void removeMember(Long userId, Long teamId, Long targetUserId) {
        userRepository.findByIdForUpdate(targetUserId).orElseThrow(TeamService::teamChanged);
        Team team = lockAsOwner(userId, teamId);
        if (userId.equals(targetUserId)) {
            throw new TeamRuleException(HttpStatus.BAD_REQUEST, "나는 내보낼 수 없어요. 팀에서 나가기를 이용해 주세요.");
        }
        TeamMember target = teamMemberRepository.findByTeamIdAndUserId(teamId, targetUserId)
                .orElseThrow(TeamService::teamChanged);
        removeWithInviteNotices(target);
        activity.record(targetUserId, ActivityCategory.TEAM, ActivityAction.LEFT, teamId,
                "팀 '" + team.getName() + "'에서 내보내졌어요.");
    }

    // 초대는 팀원과 함께 지워지므로 답할 수 없게 된 초대 알림도 같이 지운다.
    private void removeWithInviteNotices(TeamMember member) {
        for (Object[] notice : notifications.inviteNoticesOf(member.getId())) {
            notifications.deleteByUserIdAndScheduleId((Long) notice[0], (Long) notice[1]);
        }
        teamMemberRepository.delete(member);
        shares.closeTo(member.getUserId(), member.getTeamId());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void renewInviteCode(Long userId, Long teamId) {
        Team team = lockAsOwner(userId, teamId);
        team.changeInviteCode(newInviteCode());
        activity.record(userId, ActivityCategory.TEAM, ActivityAction.UPDATED, teamId,
                "팀 '" + team.getName() + "' 초대 코드를 새로 만들었어요.");
    }

    public record Memo(String text, long revision) {}

    private Team memoTeam(Long userId, Long teamId, boolean writing) {
        Team team = (writing ? teamRepository.findByIdForUpdate(teamId) : teamRepository.findById(teamId))
                .orElseThrow(TeamService::memoForbidden);
        teamMemberRepository.findByTeamIdAndUserId(teamId, userId).orElseThrow(TeamService::memoForbidden);
        return team;
    }

    private static TeamRuleException memoForbidden() {
        return new TeamRuleException(HttpStatus.FORBIDDEN, "팀원만 메모를 볼 수 있어요.");
    }

    @Transactional(readOnly = true)
    public Memo readMemo(Long userId, Long teamId) {
        return memoTeam(userId, teamId, false).memo();
    }

    @Transactional
    public Memo saveMemo(Long userId, Long teamId, String text, long revision) {
        Team team = memoTeam(userId, teamId, true);
        Memo current = team.memo();
        if (current.text().equals(text)) return current;
        if (current.revision() != revision) {
            throw new TeamRuleException(HttpStatus.CONFLICT, "팀 메모가 변경됐어요.");
        }
        team.updateMemo(text);
        return team.memo();
    }

    // 방장은 따로 저장하지 않는다. 남아 있는 사람 중 가장 먼저 들어온 사람이며 화면의 팀원 목록 첫 번째와 같다
    private Team lockAsOwner(Long userId, Long teamId) {
        Team team = teamRepository.findByIdForUpdate(teamId).orElseThrow(TeamService::teamChanged);
        if (teamMemberRepository.findByTeamIdAndUserId(teamId, userId).isEmpty()) {
            throw teamChanged();
        }
        if (!membersOf(teamId).get(0).getId().equals(userId)) {
            throw new TeamRuleException(HttpStatus.FORBIDDEN, OWNER_ONLY);
        }
        return team;
    }

    private static TeamRuleException teamChanged() {
        return new TeamRuleException(HttpStatus.CONFLICT, TEAM_CHANGED);
    }

    // 고른 팀에서 이미 나왔다면 남은 팀 중 가장 먼저 들어간 팀을 보여 준다
    public MyTeamResponse myTeam(Long userId, Long wantedId) {
        List<TeamMember> mine = teamMemberRepository.findByUserIdOrderByJoinedAtAscIdAsc(userId);
        Map<Long, Team> byId = new HashMap<>();
        for (Team team : teamRepository.findAllById(mine.stream().map(TeamMember::getTeamId).toList())) {
            byId.put(team.getId(), team);
        }
        Map<Long, Integer> sizes = new HashMap<>();
        for (TeamMember member : teamMemberRepository.findByTeamIdIn(byId.keySet())) {
            sizes.merge(member.getTeamId(), 1, Integer::sum);
        }
        List<TeamBrief> teams = new ArrayList<>();
        for (TeamMember member : mine) {
            Team team = byId.get(member.getTeamId());
            if (team == null) {
                teamMemberRepository.delete(member);
            } else {
                teams.add(new TeamBrief(team.getId(), team.getName(), sizes.getOrDefault(team.getId(), 0)));
            }
        }
        if (teams.isEmpty()) {
            return new MyTeamResponse(null, List.of());
        }
        Team team = byId.getOrDefault(wantedId, byId.get(teams.get(0).id()));
        List<MemberResponse> members = new ArrayList<>();
        for (User user : membersOf(team.getId())) {
            members.add(new MemberResponse(user.getId(), user.getNickname()));
        }
        return new MyTeamResponse(new TeamResponse(team.getId(), team.getName(), team.getInviteCode(), members), teams);
    }

    // 만들기를 다시 보냈을 때 앞서 만든 팀을 돌려주려고 쓴다
    public Long newestTeamId(Long userId) {
        List<TeamMember> mine = teamMemberRepository.findByUserIdOrderByJoinedAtAscIdAsc(userId);
        return mine.isEmpty() ? null : mine.get(mine.size() - 1).getTeamId();
    }

    @Transactional(readOnly = true)
    public TeamMonthResponse teamMonth(Long userId, Long teamId, YearMonth month) {
        Optional<TeamMember> me = teamId == null
                ? teamMemberRepository.findFirstByUserIdOrderByJoinedAtAscIdAsc(userId)
                : teamMemberRepository.findByTeamIdAndUserId(teamId, userId);
        Optional<Team> team = me.isEmpty() ? Optional.empty() : teamRepository.findById(me.get().getTeamId());
        if (team.isEmpty()) {
            return null;
        }
        Long shownTeam = team.get().getId();
        List<User> users = membersOf(shownTeam);
        Set<Long> goalSharers = new HashSet<>();
        for (TeamMember member : teamMemberRepository.findByTeamIdOrderByJoinedAtAscIdAsc(shownTeam)) {
            if (member.isGoalsShared()) {
                goalSharers.add(member.getUserId());
            }
        }
        List<Long> userIds = new ArrayList<>();
        for (User user : users) {
            userIds.add(user.getId());
        }
        LocalDate start = month.atDay(1);
        LocalDate end = month.atEndOfMonth();

        Map<Long, List<LabelResponse>> labels = new HashMap<>();
        Map<Long, List<TeamDayLabelResponse>> dayLabels = new HashMap<>();
        Map<Long, List<TeamScheduleResponse>> schedules = new HashMap<>();
        Map<Long, Set<Long>> usedLabelIds = new HashMap<>();
        for (Long id : userIds) {
            labels.put(id, new ArrayList<>());
            dayLabels.put(id, new ArrayList<>());
            schedules.put(id, new ArrayList<>());
            usedLabelIds.put(id, new HashSet<>());
        }
        Set<Long> allUsed = new HashSet<>();
        // 이 팀에 보여 주기로 고른 일정만 담는다. 나만 보기나 다른 팀에만 보이는 일정은 주인에게도 숨긴다.
        List<Schedule> rows = scheduleRepository.findForMonth(userIds, start, end).stream()
                .filter(schedule -> schedule.isSharedWith(shownTeam))
                .toList();
        List<DayLabel> monthLabels = new ArrayList<>(
                dayLabelRepository.findByUserIdInAndLabelDateBetween(userIds, start, end));
        monthLabels.addAll(scheduleRepository.originLabelsForMonth(rows, userId, start));
        for (DayLabel dayLabel : monthLabels) {
            Long owner = dayLabel.getUserId();
            Long labelId = dayLabel.getLabelId();
            dayLabels.get(owner).add(new TeamDayLabelResponse(dayLabel.getLabelDate().toString(), labelId));
            if (usedLabelIds.get(owner).add(labelId)) {
                if (labelId == DayLabel.CUSTOM_ID) {
                    labels.get(owner).add(new LabelResponse(DayLabel.CUSTOM_ID, "기타", "gray"));
                } else {
                    allUsed.add(labelId);
                }
            }
        }
        for (Schedule schedule : rows) {
            schedules.get(schedule.getUserId()).add(TeamScheduleResponse.from(schedule));
        }
        List<Label> used = new ArrayList<>(labelRepository.findAllById(allUsed));
        used.sort(Comparator.comparingInt(Label::getSortOrder).thenComparing(Label::getId));
        for (Label label : used) {
            Set<Long> ownerUsed = usedLabelIds.get(label.getUserId());
            if (ownerUsed != null && ownerUsed.contains(label.getId())) {
                labels.get(label.getUserId()).add(LabelResponse.from(label));
            }
        }
        Map<Long, List<TeamTaskListResponse>> sharedTaskLists = new HashMap<>();
        Map<Long, List<TeamGoalResponse>> sharedGoals = new HashMap<>();
        for (User user : users) {
            Long id = user.getId();
            Map<String, List<TeamTaskResponse>> tasksByList = new HashMap<>();
            for (Task task : taskRepository.findByUserIdOrderByIdAsc(id)) {
                // 팀 화면에는 보관 기능이 없으므로 보관한 할 일은 공유 목록에서도 뺀다.
                if (task.getArchivedAt() != null) {
                    continue;
                }
                tasksByList.computeIfAbsent(task.getListKey(), key -> new ArrayList<>())
                        .add(new TeamTaskResponse(task.getTitle(), task.isCompleted(),
                                task.getDueDate() == null ? null : task.getDueDate().toString()));
            }
            List<TeamTaskListResponse> memberLists = new ArrayList<>();
            for (TaskList list : taskListRepository.findByUserIdOrderByIdAsc(id)) {
                if (!list.isSharedWith(shownTeam)) {
                    continue;
                }
                memberLists.add(new TeamTaskListResponse(list.getClientKey(), list.getTitle(), list.getColor(),
                        tasksByList.getOrDefault(list.getClientKey(), List.of())));
            }
            sharedTaskLists.put(id, memberLists);

            List<TeamGoalResponse> memberGoals = new ArrayList<>();
            if (goalSharers.contains(id)) {
                for (Goal goal : goalRepository.findByUserIdOrderByIdAsc(id)) {
                    memberGoals.add(new TeamGoalResponse(goal.getId(), goal.getTitle(),
                            goal.getTargetDate() == null ? null : goal.getTargetDate().toString(), goal.isDone()));
                }
            }
            sharedGoals.put(id, memberGoals);
        }
        List<MemberMonth> members = new ArrayList<>();
        for (User user : users) {
            members.add(new MemberMonth(user.getId(), user.getNickname(), labels.get(user.getId()),
                    dayLabels.get(user.getId()), schedules.get(user.getId()),
                    sharedTaskLists.get(user.getId()), sharedGoals.get(user.getId())));
        }
        return new TeamMonthResponse(month.toString(), team.get().getId(), team.get().getName(), members);
    }

    // 설정 화면에는 들어가 있는 팀 이름을 모두 보여 준다
    public String teamNameOf(Long userId) {
        List<String> names = new ArrayList<>();
        for (TeamMember member : teamMemberRepository.findByUserIdOrderByJoinedAtAscIdAsc(userId)) {
            teamRepository.findById(member.getTeamId()).map(Team::getName).ifPresent(names::add);
        }
        return names.isEmpty() ? null : String.join(", ", names);
    }

    private List<User> membersOf(Long teamId) {
        List<TeamMember> rows = teamMemberRepository.findByTeamIdOrderByJoinedAtAscIdAsc(teamId);
        List<Long> ids = new ArrayList<>();
        for (TeamMember row : rows) {
            ids.add(row.getUserId());
        }
        Map<Long, User> byId = new HashMap<>();
        for (User user : userRepository.findAllById(ids)) {
            byId.put(user.getId(), user);
        }
        List<User> users = new ArrayList<>();
        for (Long id : ids) {
            if (byId.containsKey(id)) {
                users.add(byId.get(id));
            }
        }
        return users;
    }

    private String newInviteCode() {
        while (true) {
            StringBuilder code = new StringBuilder();
            for (int i = 0; i < CODE_LENGTH; i++) {
                code.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
            }
            if (!teamRepository.existsByInviteCode(code.toString())) {
                return code.toString();
            }
        }
    }

}

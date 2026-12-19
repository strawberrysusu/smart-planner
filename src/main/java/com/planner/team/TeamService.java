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
import com.planner.label.Label;
import com.planner.label.LabelRepository;
import com.planner.label.LabelResponse;
import com.planner.team.TeamResponses.MemberMonth;
import com.planner.team.TeamResponses.MemberResponse;
import com.planner.team.TeamResponses.TeamDayLabelResponse;
import com.planner.team.TeamResponses.TeamMonthResponse;
import com.planner.team.TeamResponses.TeamResponse;
import com.planner.user.User;
import com.planner.user.UserRepository;

@Service
public class TeamService {

    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 6;
    static final int MAX_MEMBERS = 12;

    static final String ALREADY_IN_TEAM = "이미 팀에 들어가 있습니다. 지금은 팀 하나에만 들어갈 수 있습니다.";
    static final String TEAM_CHANGED = "팀 정보가 바뀌었습니다. 다시 확인해 주세요.";
    static final String TEAM_FULL = "팀 인원이 가득 찼어요. 한 팀은 최대 " + MAX_MEMBERS + "명이에요.";
    static final String OWNER_ONLY = "방장만 할 수 있어요.";

    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final UserRepository userRepository;
    private final LabelRepository labelRepository;
    private final DayLabelRepository dayLabelRepository;
    private final ScheduleRepository scheduleRepository;
    private final ActivityService activity;
    private final SecureRandom random = new SecureRandom();

    public TeamService(TeamRepository teamRepository, TeamMemberRepository teamMemberRepository,
            UserRepository userRepository, LabelRepository labelRepository, DayLabelRepository dayLabelRepository,
            ScheduleRepository scheduleRepository, ActivityService activity) {
        this.teamRepository = teamRepository;
        this.teamMemberRepository = teamMemberRepository;
        this.userRepository = userRepository;
        this.labelRepository = labelRepository;
        this.dayLabelRepository = dayLabelRepository;
        this.scheduleRepository = scheduleRepository;
        this.activity = activity;
    }

    public static String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    public boolean isInTeam(Long userId) {
        return teamMemberRepository.findByUserId(userId).isPresent();
    }

    @Transactional
    public Team create(Long userId, String name) {
        Team team = teamRepository.save(new Team(name.trim(), newInviteCode()));
        teamMemberRepository.save(new TeamMember(team.getId(), userId));
        activity.record(userId, ActivityCategory.TEAM, ActivityAction.CREATED, team.getId(),
                "팀 '" + team.getName() + "' 만들었어요.");
        return team;
    }

    // MySQL 기본 격리 수준에서는 잠금을 기다리기 전의 스냅샷으로 인원을 세게 되므로 READ_COMMITTED가 필요하다
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Team join(Long userId, String inviteCode) {
        if (teamMemberRepository.findByUserId(userId).isPresent()) {
            throw new TeamRuleException(HttpStatus.CONFLICT, ALREADY_IN_TEAM);
        }
        String code = normalizeCode(inviteCode);
        // 번호만 읽는다. 팀을 먼저 읽어 두면 잠근 뒤에도 바뀌기 전 코드가 보인다
        Long teamId = teamRepository.findIdByInviteCode(code).orElseThrow(TeamService::codeNotFound);
        Team team = teamRepository.findByIdForUpdate(teamId)
                .filter(found -> found.getInviteCode().equals(code))
                .orElseThrow(TeamService::codeNotFound);
        if (teamMemberRepository.countByTeamId(teamId) >= MAX_MEMBERS) {
            throw new TeamRuleException(HttpStatus.FORBIDDEN, TEAM_FULL);
        }
        teamMemberRepository.save(new TeamMember(team.getId(), userId));
        activity.record(userId, ActivityCategory.TEAM, ActivityAction.JOINED, team.getId(),
                "팀 '" + team.getName() + "'에 들어갔어요.");
        return team;
    }

    private static TeamRuleException codeNotFound() {
        return new TeamRuleException(HttpStatus.NOT_FOUND, "초대 코드를 찾을 수 없습니다.");
    }

    @Transactional
    public void leave(Long userId, Long teamId) {
        Optional<Team> team = teamRepository.findByIdForUpdate(teamId);
        Optional<TeamMember> me = teamMemberRepository.findByUserId(userId);
        if (team.isEmpty() || me.isEmpty() || !me.get().getTeamId().equals(teamId)) {
            throw new TeamRuleException(HttpStatus.CONFLICT, TEAM_CHANGED);
        }
        teamMemberRepository.delete(me.get());
        if (teamMemberRepository.countByTeamId(teamId) == 0) {
            teamRepository.delete(team.get());
        }
        activity.record(userId, ActivityCategory.TEAM, ActivityAction.LEFT, teamId,
                "팀 '" + team.get().getName() + "'에서 나왔어요.");
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void removeMember(Long userId, Long teamId, Long targetUserId) {
        Team team = lockAsOwner(userId, teamId);
        if (userId.equals(targetUserId)) {
            throw new TeamRuleException(HttpStatus.BAD_REQUEST, "나는 내보낼 수 없어요. 팀에서 나가기를 이용해 주세요.");
        }
        TeamMember target = teamMemberRepository.findByUserId(targetUserId)
                .filter(member -> member.getTeamId().equals(teamId))
                .orElseThrow(TeamService::teamChanged);
        teamMemberRepository.delete(target);
        activity.record(targetUserId, ActivityCategory.TEAM, ActivityAction.LEFT, teamId,
                "팀 '" + team.getName() + "'에서 내보내졌어요.");
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void renewInviteCode(Long userId, Long teamId) {
        Team team = lockAsOwner(userId, teamId);
        team.changeInviteCode(newInviteCode());
        activity.record(userId, ActivityCategory.TEAM, ActivityAction.UPDATED, teamId,
                "팀 '" + team.getName() + "' 초대 코드를 새로 만들었어요.");
    }

    // 방장은 따로 저장하지 않는다. 남아 있는 사람 중 가장 먼저 들어온 사람이며 화면의 팀원 목록 첫 번째와 같다
    private Team lockAsOwner(Long userId, Long teamId) {
        Team team = teamRepository.findByIdForUpdate(teamId).orElseThrow(TeamService::teamChanged);
        if (teamMemberRepository.findByUserId(userId).filter(me -> me.getTeamId().equals(teamId)).isEmpty()) {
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

    public TeamResponse myTeam(Long userId) {
        Optional<TeamMember> me = teamMemberRepository.findByUserId(userId);
        if (me.isEmpty()) {
            return null;
        }
        Optional<Team> found = teamRepository.findById(me.get().getTeamId());
        if (found.isEmpty()) {
            teamMemberRepository.delete(me.get());
            return null;
        }
        Team team = found.get();

        List<MemberResponse> members = new ArrayList<>();
        for (User user : membersOf(team.getId())) {
            members.add(new MemberResponse(user.getId(), user.getNickname()));
        }
        return new TeamResponse(team.getId(), team.getName(), team.getInviteCode(), members);
    }

    @Transactional(readOnly = true)
    public TeamMonthResponse teamMonth(Long userId, YearMonth month) {
        Optional<TeamMember> me = teamMemberRepository.findByUserId(userId);
        Optional<Team> team = me.isEmpty() ? Optional.empty() : teamRepository.findById(me.get().getTeamId());
        if (team.isEmpty()) {
            return null;
        }
        List<User> users = membersOf(team.get().getId());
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
        List<Schedule> rows = scheduleRepository.findForMonth(userIds, start, end);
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
            schedules.get(schedule.getUserId()).add(TeamScheduleResponse.from(schedule, userId));
        }
        List<Label> used = new ArrayList<>(labelRepository.findAllById(allUsed));
        used.sort(Comparator.comparingInt(Label::getSortOrder).thenComparing(Label::getId));
        for (Label label : used) {
            Set<Long> ownerUsed = usedLabelIds.get(label.getUserId());
            if (ownerUsed != null && ownerUsed.contains(label.getId())) {
                labels.get(label.getUserId()).add(LabelResponse.from(label));
            }
        }
        List<MemberMonth> members = new ArrayList<>();
        for (User user : users) {
            members.add(new MemberMonth(user.getId(), user.getNickname(), labels.get(user.getId()),
                    dayLabels.get(user.getId()), schedules.get(user.getId())));
        }
        return new TeamMonthResponse(month.toString(), team.get().getId(), team.get().getName(), members);
    }

    public String teamNameOf(Long userId) {
        Optional<TeamMember> me = teamMemberRepository.findByUserId(userId);
        if (me.isEmpty()) {
            return null;
        }
        return teamRepository.findById(me.get().getTeamId()).map(Team::getName).orElse(null);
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

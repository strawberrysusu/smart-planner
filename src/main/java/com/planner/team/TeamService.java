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
import org.springframework.transaction.annotation.Transactional;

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

    static final String ALREADY_IN_TEAM = "이미 팀에 들어가 있습니다. 지금은 팀 하나에만 들어갈 수 있습니다.";
    static final String TEAM_CHANGED = "팀 정보가 바뀌었습니다. 다시 확인해 주세요.";

    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final UserRepository userRepository;
    private final LabelRepository labelRepository;
    private final DayLabelRepository dayLabelRepository;
    private final ScheduleRepository scheduleRepository;
    private final SecureRandom random = new SecureRandom();

    public TeamService(TeamRepository teamRepository, TeamMemberRepository teamMemberRepository,
            UserRepository userRepository, LabelRepository labelRepository, DayLabelRepository dayLabelRepository,
            ScheduleRepository scheduleRepository) {
        this.teamRepository = teamRepository;
        this.teamMemberRepository = teamMemberRepository;
        this.userRepository = userRepository;
        this.labelRepository = labelRepository;
        this.dayLabelRepository = dayLabelRepository;
        this.scheduleRepository = scheduleRepository;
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
        return team;
    }

    @Transactional
    public Team join(Long userId, String inviteCode) {
        if (teamMemberRepository.findByUserId(userId).isPresent()) {
            throw new TeamRuleException(HttpStatus.CONFLICT, ALREADY_IN_TEAM);
        }
        Long teamId = teamRepository.findByInviteCode(normalizeCode(inviteCode)).map(Team::getId)
                .orElseThrow(TeamService::codeNotFound);
        Team team = teamRepository.findByIdForUpdate(teamId).orElseThrow(TeamService::codeNotFound);
        teamMemberRepository.save(new TeamMember(team.getId(), userId));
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
        // 일정에 따로 정한 라벨도 이름과 색을 찾을 수 있게 번호를 모아요. 반복 회차의 라벨은 팀에 보내지 않아요.
        Set<Long> recurring = rows.isEmpty() ? Set.of()
                : Set.copyOf(scheduleRepository.findRecurringScheduleIds(rows.stream().map(Schedule::getId).toList()));
        for (Schedule schedule : rows) {
            // 내가 보는 내 일정과 다른 사람이 보는 내 일정은 보내도 되는 내용이 달라요.
            // TeamScheduleResponse.from은 남의 '나만 보기' 일정이면 날짜와 시간은 남기고
            // 제목을 '비공개 일정'으로 바꾸며 번호·메모·장소·회의 링크·색·라벨을 숨겨요. 공개 일정도
            // 메모는 공유를 켰을 때만 다른 사람에게 보여요. 이 양식에 알림 설정은 담지 않아요.
            Long owner = schedule.getUserId();
            TeamScheduleResponse shown = TeamScheduleResponse.from(schedule, userId, recurring.contains(schedule.getId()));
            schedules.get(owner).add(shown);
            Long labelId = shown.labelId();
            if (labelId != null && usedLabelIds.get(owner).add(labelId)) {
                if (labelId == DayLabel.CUSTOM_ID) {
                    labels.get(owner).add(new LabelResponse(DayLabel.CUSTOM_ID, "기타", "gray"));
                } else {
                    allUsed.add(labelId);
                }
            }
        }
        List<Label> used = new ArrayList<>(labelRepository.findAllById(allUsed));
        used.sort(Comparator.comparingInt(Label::getSortOrder).thenComparing(Label::getId));
        for (Label label : used) {
            Set<Long> ownerUsed = usedLabelIds.get(label.getUserId());
            if (ownerUsed != null && ownerUsed.contains(label.getId())) {
                labels.get(label.getUserId()).add(LabelResponse.from(label));
            }
        }
        // 5단계. 팀원 한 명마다 "그 사람의 라벨, 날짜 라벨, 일정"을 묶어서 목록으로 만들어요.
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

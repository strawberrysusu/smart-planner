package com.planner.team;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.calendar.CalendarResponses.DayLabelResponse;
import com.planner.calendar.CalendarResponses.ScheduleResponse;
import com.planner.calendar.DayLabel;
import com.planner.calendar.DayLabelRepository;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.label.Label;
import com.planner.label.LabelRepository;
import com.planner.label.LabelResponse;
import com.planner.team.TeamResponses.MemberMonth;
import com.planner.team.TeamResponses.MemberResponse;
import com.planner.team.TeamResponses.TeamMonthResponse;
import com.planner.team.TeamResponses.TeamResponse;
import com.planner.user.User;
import com.planner.user.UserRepository;

// 팀의 실제 일을 하는 곳
@Service
public class TeamService {

    // 초대 코드에 쓰는 글자. 헷갈리는 0, O, 1, I 는 뺐다
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int CODE_LENGTH = 6;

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

    // 초대 코드를 한 모양으로 맞춘다. 앞뒤 빈칸을 떼고 대문자로
    public static String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    // 이 회원이 이미 팀에 있는지
    public boolean isInTeam(Long userId) {
        return teamMemberRepository.findByUserId(userId).isPresent();
    }

    // 팀을 만들고, 만든 사람을 첫 팀원으로 넣는다
    @Transactional
    public Team create(Long userId, String name) {
        Team team = teamRepository.save(new Team(name.trim(), newInviteCode()));
        teamMemberRepository.save(new TeamMember(team.getId(), userId));
        return team;
    }

    // 초대 코드로 팀을 찾는다. 없으면 null
    public Team findByCode(String inviteCode) {
        return teamRepository.findByInviteCode(normalizeCode(inviteCode)).orElse(null);
    }

    // 팀에 들어간다
    @Transactional
    public void join(Long userId, Team team) {
        teamMemberRepository.save(new TeamMember(team.getId(), userId));
    }

    // 팀에서 나간다. 마지막 한 명이 나가면 팀도 지운다
    @Transactional
    public void leave(Long userId) {
        Optional<TeamMember> found = teamMemberRepository.findByUserId(userId);
        if (found.isEmpty()) {
            return;
        }
        Long teamId = found.get().getTeamId();
        teamMemberRepository.delete(found.get());
        if (teamMemberRepository.countByTeamId(teamId) == 0) {
            teamRepository.deleteById(teamId);
        }
    }

    // 이 회원의 팀과 팀원 목록. 팀이 없으면 null
    public TeamResponse myTeam(Long userId) {
        Optional<TeamMember> me = teamMemberRepository.findByUserId(userId);
        if (me.isEmpty()) {
            return null;
        }
        Optional<Team> found = teamRepository.findById(me.get().getTeamId());
        if (found.isEmpty()) {
            // 마지막 팀원이 나가 팀이 지워지는 순간에 들어온 경우: 남은 팀원 줄을 지우고 "팀 없음"으로 본다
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

    // 팀 캘린더 한 달 치. 요청한 회원이 들어가 있는 팀의 것만 돌려준다.
    // 팀 번호를 화면에서 받지 않고 세션의 회원 번호로 팀을 찾기 때문에, 남의 팀 캘린더는 볼 수 없다.
    // 팀이 없으면 null
    public TeamMonthResponse teamMonth(Long userId, YearMonth month) {
        Optional<TeamMember> me = teamMemberRepository.findByUserId(userId);
        if (me.isEmpty() || !teamRepository.existsById(me.get().getTeamId())) {
            return null;
        }
        List<User> users = membersOf(me.get().getTeamId());
        List<Long> userIds = new ArrayList<>();
        for (User user : users) {
            userIds.add(user.getId());
        }
        LocalDate start = month.atDay(1);
        LocalDate end = month.atEndOfMonth();

        // 팀원 모두의 라벨, 날짜 라벨, 일정을 한 번씩만 읽고, 회원 번호별로 나눠 담는다
        Map<Long, List<LabelResponse>> labels = new HashMap<>();
        Map<Long, List<DayLabelResponse>> dayLabels = new HashMap<>();
        Map<Long, List<ScheduleResponse>> schedules = new HashMap<>();
        for (Long id : userIds) {
            labels.put(id, new ArrayList<>());
            dayLabels.put(id, new ArrayList<>());
            schedules.put(id, new ArrayList<>());
        }
        for (Label label : labelRepository.findByUserIdInOrderBySortOrderAsc(userIds)) {
            labels.get(label.getUserId()).add(LabelResponse.from(label));
        }
        for (DayLabel dayLabel : dayLabelRepository.findByUserIdInAndLabelDateBetween(userIds, start, end)) {
            dayLabels.get(dayLabel.getUserId()).add(DayLabelResponse.from(dayLabel));
        }
        for (Schedule schedule : scheduleRepository
                .findByUserIdInAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(userIds, start, end)) {
            schedules.get(schedule.getUserId()).add(ScheduleResponse.from(schedule));
        }

        List<MemberMonth> members = new ArrayList<>();
        for (User user : users) {
            members.add(new MemberMonth(user.getId(), user.getNickname(), labels.get(user.getId()),
                    dayLabels.get(user.getId()), schedules.get(user.getId())));
        }
        return new TeamMonthResponse(month.toString(), members);
    }

    // 한 팀의 팀원들을 들어온 순서대로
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

    // 아직 아무 팀도 쓰지 않은 초대 코드를 만든다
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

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

import com.planner.calendar.CalendarResponses.DayLabelResponse;
import com.planner.calendar.CalendarResponses.TeamScheduleResponse;
import com.planner.calendar.CalendarService;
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

    // 초대 코드로 팀에 들어간다. 들어간 팀을 돌려준다.
    // 1. 이미 팀에 있으면 코드가 맞든 틀리든 같은 409 다. 예전에는 코드부터 찾아서, 팀에 있는 사람이 "있는 코드는 409,
    //    없는 코드는 404"로 코드가 맞는지 몰래 알아볼 수 있었다 (독립 리뷰 A9·D3)
    // 2. 코드로 팀 번호만 찾고(잠그지 않음), 그 팀 줄을 번호로 잠근다. 나가기도 팀 줄을 번호로 잠그므로 두 일이 같은 순서로 잠근다.
    //    예전에는 코드로 찾으면서 잠가서(초대 코드 색인 → 팀 줄 순서) 나가기(팀 줄 → 팀을 지울 때 초대 코드 색인)와 순서가 엇갈려,
    //    MySQL 에서 마지막 팀원 나가기와 들어가기가 겹치면 서로 기다리다 한쪽이 오류(500)로 끝났다 (독립 리뷰 B3)
    // 팀 들어가기와 나가기는 둘 다 그 팀 줄을 잠그므로 같은 팀에 대한 일은 하나씩 차례로 처리된다.
    // 예: 마지막 팀원이 나가면서 팀을 지우는 중에 누가 코드로 들어오면, 나가기가 끝날 때까지 기다렸다가
    //     팀이 사라진 것을 보고 "초대 코드를 찾을 수 없습니다"가 된다 (지워진 팀에 들어간 줄이 남지 않는다)
    @Transactional
    public Team join(Long userId, String inviteCode) {
        if (teamMemberRepository.findByUserId(userId).isPresent()) {
            throw new TeamRuleException(HttpStatus.CONFLICT, ALREADY_IN_TEAM);
        }
        Long teamId = teamRepository.findByInviteCode(normalizeCode(inviteCode)).map(Team::getId)
                .orElseThrow(TeamService::codeNotFound);
        // 찾은 뒤 잠그기 전에 그 팀이 지워졌으면(마지막 팀원이 나감) 잠그는 읽기가 비어서 404 가 된다
        Team team = teamRepository.findByIdForUpdate(teamId).orElseThrow(TeamService::codeNotFound);
        // 같은 사람이 다른 탭에서 거의 같은 순간에 다른 팀에 들어가면, 팀원 줄의 "한 사람 한 줄" 약속(DB)이 마지막으로 막는다 (409)
        teamMemberRepository.save(new TeamMember(team.getId(), userId));
        return team;
    }

    private static TeamRuleException codeNotFound() {
        return new TeamRuleException(HttpStatus.NOT_FOUND, "초대 코드를 찾을 수 없습니다.");
    }

    // 팀에서 나간다. teamId = 화면이 보여 주고 있던 팀. 마지막 한 명이 나가면 팀도 지운다.
    // 1. 그 팀 줄을 먼저 잠근다. 마지막 두 사람이 동시에 나가도 차례로 처리되어, 뒤에 나간 사람이 "남은 사람 0명"을 보고 팀을 지운다
    // 2. 내가 지금 들어가 있는 팀이 화면의 팀과 같은지 본다. 화면을 연 뒤 다른 탭에서 그 팀을 나가고 새 팀에 들어갔다면
    //    여기서 409 로 막힌다 (예전 화면의 "나가기"가 새 팀을 나가 버리고 지우는 일을 막는다)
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

    // 이 회원의 팀과 팀원 목록. 팀이 없으면 null
    public TeamResponse myTeam(Long userId) {
        Optional<TeamMember> me = teamMemberRepository.findByUserId(userId);
        if (me.isEmpty()) {
            return null;
        }
        Optional<Team> found = teamRepository.findById(me.get().getTeamId());
        if (found.isEmpty()) {
            // 지워진 팀을 가리키는 팀원 줄 (들어가기·나가기가 팀 줄 잠금으로 차례로 처리되므로 이제는 생기지 않는다.
            // 그래도 예전 데이터에 남아 있을 수 있어서 안전장치로 둔다): 그 줄을 지우고 "팀 없음"으로 본다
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
    // 팀원의 라벨과 일정(제목·시간)이 보인다. 팀에 들어오기 전에 넣은 일정도 보인다 (화면이 들어가기 전에 이렇게 안내한다).
    // 남의 "나만 보기" 일정은 제목 대신 "비공개 일정"과 시간만, 알림 설정은 아무에게도 보내지 않는다.
    // 라벨은 그달 날짜에 실제로 붙인 것만 보낸다. 예전에는 팀원이 가진 라벨을 전부 보내서, 아직 아무 날짜에도 붙이지 않은
    // 라벨(예: 다음 달을 위해 만들어 둔 "정신과")의 이름까지 팀원이 개발자 도구로 볼 수 있었다 (독립 리뷰 D12 b)
    // 팀이 없으면 null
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

        // 팀원 모두의 날짜 라벨, 라벨, 일정을 한 번씩만 읽고, 회원 번호별로 나눠 담는다
        Map<Long, List<LabelResponse>> labels = new HashMap<>();
        Map<Long, List<DayLabelResponse>> dayLabels = new HashMap<>();
        Map<Long, List<TeamScheduleResponse>> schedules = new HashMap<>();
        // 회원 번호 → 그 사람이 그달 날짜에 붙인 라벨 번호들
        Map<Long, Set<Long>> usedLabelIds = new HashMap<>();
        for (Long id : userIds) {
            labels.put(id, new ArrayList<>());
            dayLabels.put(id, new ArrayList<>());
            schedules.put(id, new ArrayList<>());
            usedLabelIds.put(id, new HashSet<>());
        }
        Set<Long> allUsed = new HashSet<>();
        for (DayLabel dayLabel : dayLabelRepository.findByUserIdInAndLabelDateBetween(userIds, start, end)) {
            dayLabels.get(dayLabel.getUserId()).add(DayLabelResponse.from(dayLabel));
            usedLabelIds.get(dayLabel.getUserId()).add(dayLabel.getLabelId());
            allUsed.add(dayLabel.getLabelId());
        }
        // 그달에 쓴 라벨만 번호로 읽고, 라벨 관리에서 정한 순서(같으면 번호 순)로 늘어놓는다
        List<Label> used = new ArrayList<>(labelRepository.findAllById(allUsed));
        used.sort(Comparator.comparingInt(Label::getSortOrder).thenComparing(Label::getId));
        for (Label label : used) {
            // 그 라벨을 붙인 사람이 라벨의 주인일 때만 담는다 (남의 라벨 번호가 섞여도 그 이름이 다른 사람 칸에 실리지 않게)
            Set<Long> ownerUsed = usedLabelIds.get(label.getUserId());
            if (ownerUsed != null && ownerUsed.contains(label.getId())) {
                labels.get(label.getUserId()).add(LabelResponse.from(label));
            }
        }
        // 일정은 지난달 마지막 날 밤에 시작해서 이달 1일 새벽까지 이어지는 것도 같이 보낸다 (독립 리뷰 E6).
        // 개인 캘린더(CalendarService.month)와 같은 규칙이다. 화면은 그 일정을 1일에 "(전날부터) ~ 07:00"으로 보여 준다
        for (Schedule schedule : scheduleRepository
                .findByUserIdInAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(userIds, start.minusDays(1), end)) {
            if (schedule.getScheduleDate().isBefore(start) && !CalendarService.endsNextDay(schedule)) {
                continue;
            }
            schedules.get(schedule.getUserId()).add(TeamScheduleResponse.from(schedule, userId));
        }

        List<MemberMonth> members = new ArrayList<>();
        for (User user : users) {
            members.add(new MemberMonth(user.getId(), user.getNickname(), labels.get(user.getId()),
                    dayLabels.get(user.getId()), schedules.get(user.getId())));
        }
        // 어느 팀의 달력인지도 같이 보낸다. 화면은 자기가 보여 주던 팀과 다르면(다른 탭에서 팀이 바뀜) 내 팀을 다시 불러온다
        return new TeamMonthResponse(month.toString(), team.get().getId(), team.get().getName(), members);
    }

    // 이 회원이 들어가 있는 팀의 이름. 팀이 없으면 null (설정 화면이 "지금 OO 팀과 공유 중"을 보여 줄 때 쓴다. 읽기만 한다)
    public String teamNameOf(Long userId) {
        Optional<TeamMember> me = teamMemberRepository.findByUserId(userId);
        if (me.isEmpty()) {
            return null;
        }
        return teamRepository.findById(me.get().getTeamId()).map(Team::getName).orElse(null);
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

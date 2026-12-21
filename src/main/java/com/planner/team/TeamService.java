// ====================================================================================
// 이 파일 한눈에 보기: TeamService.java
// ====================================================================================
// [한마디로]
// 팀에 관한 실제 규칙을 처리하는 곳이에요. 팀 만들기, 초대 코드로 들어가기, 나가기,
// 내 팀 보기, 팀 캘린더 한 달 치 만들기를 여기서 해요.
// 서비스(Service)는 식당의 주방 같은 거예요. 주문 받는 직원(TeamController)이 넘긴 주문서를
// 규칙대로 처리하고, 창고 담당(리포지토리)에게 장부를 꺼내 오거나 적어 넣게 시켜요.
//
// [왜 필요한가요]
// "한 사람은 팀 하나에만", "마지막 한 명이 나가면 팀도 지운다", "남의 팀 캘린더는 볼 수 없다"
// 같은 약속이 이 파일에 모여 있어요. 이 파일이 없으면 팀 기능의 규칙을 지킬 곳이 없어요.
//
// [사이트에서 언제 실행되나요]
// 팀 화면에서 팀을 만들 때, 초대 코드로 들어갈 때, 나갈 때, 팀 캘린더를 열 때 돌아요.
// 설정 화면이 "지금 OO 팀과 공유 중"을 보여 줄 때도 이 파일의 teamNameOf 를 불러요.
//
// [앞뒤로 이어지는 파일]
// TeamController, SettingsController → 이 파일 → TeamRepository, TeamMemberRepository,
// UserRepository, LabelRepository, DayLabelRepository, ScheduleRepository(모두 창고 담당)
// 규칙에 어긋나면 TeamRuleException 을 던지고, TeamController 가 그것을 받아 응답으로 바꿔요.
//
// [이 파일에 나오는 낯선 말]
// - 서비스(@Service): "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면
//   전부 없던 일이 돼요.
// - 잠금: DB 의 한 줄을 내가 쓰는 동안 다른 사람이 건드리지 못하게 잡아 두는 것이에요.
//   먼저 잡은 쪽이 끝낼 때까지 다음 사람은 기다려요.
// - 409: 이미 있는 것과 부딪혔다는 뜻의 상태 코드(응답 번호)예요. 404 는 "그런 것이 없어요"예요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 team 폴더(패키지)에 있어요. 팀, 팀원, 초대 코드에 관한 코드를 모아 둔 곳이에요.
package com.planner.team;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - SecureRandom: 예측하기 어려운 무작위 값을 만드는 자바 기본 도구 (초대 코드에 써요)
// - YearMonth: "2026-12" 처럼 연도와 달만 담는 자바 기본 도구
// - HttpStatus: 200, 409 같은 응답 번호에 이름을 붙여 둔 목록
// - com.planner 로 시작하는 줄들은 우리 프로젝트의 다른 파일이에요. 창고 담당(Repository)과
//   화면에 돌려줄 양식(Response)을 가져와요.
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

// @Service: "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요. 스프링이 켜질 때 이 클래스의
// 객체를 하나 만들어 보관해 두고, TeamController 같은 곳에 넣어 줘요.
@Service
public class TeamService {

    // 초대 코드를 옮겨 적을 때 헷갈리는 0, O, 1, I는 뺐어요.
    // (문법) static final 은 객체마다 따로 만들지 않고, 한 번 정하면 바꿀 수 없는 공용 값이에요.
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    // 초대 코드의 길이예요. 위의 글자들 중에서 6개를 뽑아 코드를 만들어요. (예: AB2CD3)
    private static final int CODE_LENGTH = 6;
    static final int MAX_MEMBERS = 12;

    // 아래 두 문장은 화면에 그대로 보여 줄 안내예요. 409 응답에 실려 가요.
    // TeamController 도 같은 문장을 쓸 수 있게 이름을 붙여 두었어요.
    static final String ALREADY_IN_TEAM = "이미 팀에 들어가 있습니다. 지금은 팀 하나에만 들어갈 수 있습니다.";
    static final String TEAM_CHANGED = "팀 정보가 바뀌었습니다. 다시 확인해 주세요.";
    static final String TEAM_FULL = "팀 인원이 가득 찼어요. 한 팀은 최대 " + MAX_MEMBERS + "명이에요.";
    static final String OWNER_ONLY = "방장만 할 수 있어요.";

    // 아래 여섯 개는 창고 담당(리포지토리)들이에요. 이름 그대로 팀, 팀원, 회원, 라벨,
    // 날짜 라벨, 일정을 DB 에서 꺼내고 적어 넣어요. 스프링이 아래 생성자로 넣어 줘요.
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final UserRepository userRepository;
    // 라벨(날짜에 붙이는 이름표)과 날짜에 붙인 라벨, 일정을 맡는 창고 담당이에요.
    private final LabelRepository labelRepository;
    private final DayLabelRepository dayLabelRepository;
    private final ScheduleRepository scheduleRepository;
    private final ActivityService activity;
    // 초대 코드를 뽑을 때 쓰는 무작위 도구예요. 코드를 짐작해서 남의 팀에 들어오지 못하게
    // 예측하기 어려운 SecureRandom 을 써요.
    private final SecureRandom random = new SecureRandom();

    // 생성자: 객체를 만들 때 한 번 실행되는 코드예요. 스프링이 창고 담당들을 넣어서 불러 줘요.
    // 받은 것을 위의 칸(필드)에 그대로 옮겨 담아 두면, 아래 메서드들이 꺼내 써요.
    public TeamService(TeamRepository teamRepository, TeamMemberRepository teamMemberRepository,
            UserRepository userRepository, LabelRepository labelRepository, DayLabelRepository dayLabelRepository,
            ScheduleRepository scheduleRepository, ActivityService activity) {
        // 받은 창고 담당을 하나씩 같은 이름의 칸에 넣어요. (문법) this.칸 = 값 은 "이 객체의 칸에 넣는다"예요.
        this.teamRepository = teamRepository;
        this.teamMemberRepository = teamMemberRepository;
        this.userRepository = userRepository;
        // 나머지 셋도 같은 방식으로 넣어요.
        this.labelRepository = labelRepository;
        this.dayLabelRepository = dayLabelRepository;
        this.scheduleRepository = scheduleRepository;
        this.activity = activity;
    }

    // 초대 코드의 앞뒤 빈칸을 떼고 대문자로 맞춰요.
    // 그래서 " ab2cd3 " 이라고 적어도 "AB2CD3" 코드와 같은 것으로 봐요.
    // (문법) Locale.ROOT 는 나라마다 다른 대문자 규칙을 쓰지 않고 늘 같게 바꾸라는 표시예요.
    public static String normalizeCode(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }

    // 이 회원이 이미 팀에 있는지
    // 팀원 표에서 이 회원 번호의 줄을 찾아서, 있으면 true 예요. 읽기만 해요.
    public boolean isInTeam(Long userId) {
        return teamMemberRepository.findByUserId(userId).isPresent();
    }

    // ------------------------------------------------------------------------------
    // create: 팀 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 팀을 만들고 만든 사람을 첫 팀원으로 넣어요.
    // [언제 불리나요] 팀 화면에서 "새 팀 만들기"를 눌렀을 때 TeamController 의 create 가 불러요.
    // [받는 것] userId = 만드는 회원 번호, name = 팀 이름
    // [돌려주는 것] 저장된 팀
    //
    // @Transactional: 이 메서드 안의 저장들을 한 묶음으로 만들어요. 팀은 저장됐는데 팀원 저장이
    // 실패하면 둘 다 없던 일이 돼요. 그래서 "팀원이 없는 팀"이 남지 않아요.
    @Transactional
    public Team create(Long userId, String name) {
        // 이름 앞뒤 빈칸을 떼고 새 초대 코드를 붙여서 팀을 저장해요.
        // 저장하면 DB 가 팀 번호(id)를 붙여서 돌려줘요.
        Team team = teamRepository.save(new Team(name.trim(), newInviteCode()));
        // 방금 만든 팀의 첫 팀원으로, 만든 사람을 적어 넣어요.
        teamMemberRepository.save(new TeamMember(team.getId(), userId));
        activity.record(userId, ActivityCategory.TEAM, ActivityAction.CREATED, team.getId(),
                "팀 '" + team.getName() + "' 만들었어요.");
        return team;
    }

    // MySQL 기본 격리 수준에서는 잠금을 기다리기 전의 스냅샷으로 인원을 세게 되므로 READ_COMMITTED가 필요하다
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Team join(Long userId, String inviteCode) {
        // 1단계. 이미 팀에 있으면 코드는 보지도 않고 409 로 끝내요.
        // (문법) throw 는 "문제가 생겼다"는 신호(예외)를 던지고 메서드를 여기서 끝내요.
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

    // 없는 초대 코드일 때 던질 예외(404)를 만들어 돌려줘요. join 에서 두 번 쓰려고 따로 뺐어요.
    private static TeamRuleException codeNotFound() {
        return new TeamRuleException(HttpStatus.NOT_FOUND, "초대 코드를 찾을 수 없습니다.");
    }

    // ------------------------------------------------------------------------------
    // leave: 팀에서 나가기
    // ------------------------------------------------------------------------------
    // [하는 일] 팀에서 나가요. 마지막 한 명이 나가면 팀도 지워요.
    // [언제 불리나요] 팀 화면에서 "나가기"를 눌렀을 때 TeamController 의 leave 가 불러요.
    // [받는 것] userId = 나가는 회원 번호, teamId = 화면이 보여 주고 있던 팀
    // [돌려주는 것] 없어요. 화면의 팀과 내 팀이 다르면 409 를 던져요.
    //
    // 1. 마지막 두 사람이 동시에 나가면 어떻게 될까요? 팀 줄을 먼저 잠그니 한 사람씩 처리해요.
    //    앞사람은 1명이 남은 걸 보고, 뒷사람은 0명이 남은 걸 보고 팀을 지워요.
    // 2. 다른 탭에서 A팀을 나간 뒤 B팀에 들어갔다면 A팀 화면의 '나가기'는 409가 돼요.
    //    탭에 남은 팀 번호와 현재 가입한 팀 번호를 비교하므로 실수로 B팀을 나가지 않아요.
    @Transactional
    public void leave(Long userId, Long teamId) {
        // 화면의 팀 줄을 잠그면서 읽고, 내 팀원 줄도 읽어요. 둘 다 "있을 수도 없을 수도" 있어서 Optional 이에요.
        Optional<Team> team = teamRepository.findByIdForUpdate(teamId);
        Optional<TeamMember> me = teamMemberRepository.findByUserId(userId);
        // 팀이 이미 없거나, 내가 팀에 없거나, 내 팀이 화면의 팀과 다르면 "정보가 바뀌었다"며 409 로 막아요.
        // (문법) ! 는 "아니다", || 는 "또는"이에요. 하나라도 맞으면 안쪽으로 들어가요.
        if (team.isEmpty() || me.isEmpty() || !me.get().getTeamId().equals(teamId)) {
            throw new TeamRuleException(HttpStatus.CONFLICT, TEAM_CHANGED);
        }
        // 내 팀원 줄을 지워서 팀에서 빠져요.
        teamMemberRepository.delete(me.get());
        // 남은 팀원이 0명이면 마지막 사람이 나간 것이니 팀도 지워요.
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

    // ------------------------------------------------------------------------------
    // myTeam: 내 팀과 팀원 목록
    // ------------------------------------------------------------------------------
    // [하는 일] 이 회원의 팀과 팀원 목록. 팀이 없으면 null
    // [언제 불리나요] 팀 화면을 열 때, 그리고 팀을 만들거나 들어간 직후에 TeamController 가 불러요.
    // [받는 것] userId = 로그인한 회원 번호
    // [돌려주는 것] 팀 번호, 이름, 초대 코드, 팀원들을 담은 TeamResponse(답 양식). 팀이 없으면 null
    public TeamResponse myTeam(Long userId) {
        // 내 팀원 줄이 없으면 아직 어느 팀에도 안 들어간 거예요. null 을 돌려줘요.
        Optional<TeamMember> me = teamMemberRepository.findByUserId(userId);
        if (me.isEmpty()) {
            return null;
        }
        // 팀원 줄에 적힌 팀 번호로 팀을 읽어요.
        Optional<Team> found = teamRepository.findById(me.get().getTeamId());
        if (found.isEmpty()) {
            // 지워진 팀을 가리키는 팀원 줄이 예전 데이터에 남았을 때를 대비해요.
            // 그 줄을 지우고 '팀 없음'으로 봐요. 지금은 들어가기와 나가기가 같은 팀 줄을 잠가요.
            teamMemberRepository.delete(me.get());
            return null;
        }
        Team team = found.get();

        // 팀원을 한 명씩 "번호와 닉네임" 양식(MemberResponse)으로 바꿔서 목록에 담아요.
        // (문법) for (User user : 목록) 은 목록의 사람을 하나씩 user 로 꺼내며 반복해요.
        List<MemberResponse> members = new ArrayList<>();
        for (User user : membersOf(team.getId())) {
            members.add(new MemberResponse(user.getId(), user.getNickname()));
        }
        return new TeamResponse(team.getId(), team.getName(), team.getInviteCode(), members);
    }

    // ------------------------------------------------------------------------------
    // teamMonth: 팀 캘린더 한 달 치
    // ------------------------------------------------------------------------------
    // [하는 일] 요청한 회원이 속한 팀의 달력을 한 달 단위로 만들어요.
    // [언제 불리나요] 팀 캘린더 화면을 열거나 달을 넘길 때 TeamController 가 불러요.
    // [받는 것] userId = 로그인한 회원 번호, month = 어느 달인지 (예: 2026-12)
    // [돌려주는 것] 팀원별 라벨, 날짜 라벨, 일정을 담은 TeamMonthResponse. 팀이 없으면 null
    //
    // 예를 들어 /api/teams/calendar?month=2026-12에는 팀 번호가 없어요. 로그인한 회원으로
    // 직접 팀을 찾기 때문에 다른 팀의 번호를 적어 보낸다고 해서 그 팀의 일정이 보이지 않아요.
    // 팀에 들어오기 전에 만든 일정도 조회해요. 다만 '나만 보기' 내용과 알림 설정은 보호해요.
    // 이전에는 팀원이 아직 쓰지 않은 라벨까지 전부 보냈어요(독립 리뷰 D12 b). 이제는 12월에
    // 붙인 라벨과, 12월까지 이어지는 공개 기간 일정에 필요한 시작일 라벨만 추가로 보내요.
    // 자기가 보는 자기 일정이라면 '나만 보기' 기간 일정의 시작일 라벨도 볼 수 있어요.
    //
    // @Transactional(readOnly = true)는 여기서 DB 내용을 읽는 일을 한 묶음으로 처리한다는 뜻이에요.
    // 아래에서 새로 만드는 목록은 화면에 보낼 답이에요. 팀원의 일정을 다시 저장하지 않아요.
    @Transactional(readOnly = true)
    public TeamMonthResponse teamMonth(Long userId, YearMonth month) {
        // 1단계. 내 팀을 찾아요. 내 팀원 줄이 없으면 팀도 없는 것으로 보고, 있으면 그 팀을 읽어요.
        // (문법) 조건 ? A : B 는 "조건이 맞으면 A, 아니면 B"예요.
        Optional<TeamMember> me = teamMemberRepository.findByUserId(userId);
        Optional<Team> team = me.isEmpty() ? Optional.empty() : teamRepository.findById(me.get().getTeamId());
        if (team.isEmpty()) {
            return null;
        }
        // 2단계. 팀원들과 그 회원 번호 목록을 만들어요. 아래에서 번호들로 한꺼번에 읽는 데 써요.
        List<User> users = membersOf(team.get().getId());
        List<Long> userIds = new ArrayList<>();
        for (User user : users) {
            userIds.add(user.getId());
        }
        // 그 달의 첫날과 마지막 날이에요. 읽을 범위를 정하는 데 써요.
        LocalDate start = month.atDay(1);
        LocalDate end = month.atEndOfMonth();

        // 3단계. 팀원별로 라벨, 날짜에 붙인 라벨, 일정을 나눠 담을 자리를 준비해요.
        // (문법) Map<Long, List<...>> 는 "회원 번호 → 그 사람의 목록"을 짝지어 담는 상자예요.
        // 한 사람씩 따로 읽으면 DB 에 가는 횟수가 팀원 수만큼 늘어나서, 한꺼번에 읽고 나눠 담아요.
        Map<Long, List<LabelResponse>> labels = new HashMap<>();
        Map<Long, List<TeamDayLabelResponse>> dayLabels = new HashMap<>();
        Map<Long, List<TeamScheduleResponse>> schedules = new HashMap<>();
        // 회원 번호마다 그 사람의 달력에 필요한 라벨 번호를 모을 칸이에요.
        Map<Long, Set<Long>> usedLabelIds = new HashMap<>();
        // 팀원마다 빈 목록을 하나씩 만들어 둬요. 아래에서 읽은 것을 알맞은 사람 칸에 넣을 거예요.
        for (Long id : userIds) {
            labels.put(id, new ArrayList<>());
            dayLabels.put(id, new ArrayList<>());
            schedules.put(id, new ArrayList<>());
            usedLabelIds.put(id, new HashSet<>());
        }
        // allUsed에는 팀 전체가 사용할 라벨 번호를 모아요. Set은 같은 값이 여러 번 들어와도
        // 한 번만 담아요. '수업'을 열흘 동안 붙여도 이름과 색은 한 번만 가져오면 돼요.
        Set<Long> allUsed = new HashSet<>();
        // 개인 달력과 같은 기준으로 이 달에 걸치는 모든 팀원의 일정을 한 번에 가져와요.
        // 11월 30일 밤에 시작해 12월 1일 새벽까지 이어진 일정(독립 리뷰 E6)도 여기에 들어가요.
        // 기간 일정은 더 일찍 시작할 수 있어요. 정확한 범위는 ScheduleRepository.findForMonth가 정해요.
        List<Schedule> rows = scheduleRepository.findForMonth(userIds, start, end);
        // 먼저 12월에 붙인 날짜 라벨들을 담아요. new ArrayList로 만들면 아래에서 더 넣을 수 있어요.
        List<DayLabel> monthLabels = new ArrayList<>(
                dayLabelRepository.findByUserIdInAndLabelDateBetween(userIds, start, end));
        // 11월 29일~12월 2일 여행의 라벨은 시작일인 11월 29일에 있을 수 있어요.
        // originLabelsForMonth는 이달 전에 시작한 기간 일정 중 내가 볼 수 있는 것의 시작일 라벨을
        // 찾아요. 남의 비공개 일정만을 이유로 그 날짜의 라벨을 가져오지는 않아요. addAll로 합쳐요.
        monthLabels.addAll(scheduleRepository.originLabelsForMonth(rows, userId, start));
        // 각 날짜 라벨을 화면에 보낼 모양으로 바꿔 주인 칸에 담고, 라벨 번호를 두 곳에 모아요.
        // 회원별 번호는 주인 확인에 쓰고 전체 번호는 다음 단계에서 한 번에 조회할 때 써요.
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
        // 4단계. 필요한 라벨만 읽고 관리 화면의 순서대로 정렬해요.
        // Label::getSortOrder는 각 라벨의 정렬 순서를 꺼내는 방법이에요.
        // 순서가 같을 때는 thenComparing으로 라벨 번호를 한 번 더 비교해요.
        List<Label> used = new ArrayList<>(labelRepository.findAllById(allUsed));
        used.sort(Comparator.comparingInt(Label::getSortOrder).thenComparing(Label::getId));
        for (Label label : used) {
            // 그 라벨의 주인이 실제로 사용했는지 확인한 뒤 담아요. 다른 사람의 라벨 번호가
            // 잘못 섞여 있어도 이름이 엉뚱한 사람의 목록에 담기지 않아요.
            Set<Long> ownerUsed = usedLabelIds.get(label.getUserId());
            if (ownerUsed != null && ownerUsed.contains(label.getId())) {
                labels.get(label.getUserId()).add(LabelResponse.from(label));
            }
        }
        // 6단계. 팀원 한 명마다 "그 사람의 라벨, 날짜 라벨, 일정"을 묶어서 목록으로 만들어요.
        List<MemberMonth> members = new ArrayList<>();
        for (User user : users) {
            members.add(new MemberMonth(user.getId(), user.getNickname(), labels.get(user.getId()),
                    dayLabels.get(user.getId()), schedules.get(user.getId())));
        }
        // 팀 번호도 같이 돌려줘요. 다른 탭에서 팀을 바꿨다면 화면이 팀 번호를 대조해서
        // 이전 팀의 달력을 새 팀의 달력으로 착각하지 않도록 해요.
        return new TeamMonthResponse(month.toString(), team.get().getId(), team.get().getName(), members);
    }

    // ------------------------------------------------------------------------------
    // teamNameOf: 내 팀 이름
    // ------------------------------------------------------------------------------
    // [하는 일] 이 회원이 들어가 있는 팀의 이름. 팀이 없으면 null
    // [언제 불리나요] 설정 화면이 "지금 OO 팀과 공유 중"을 보여 줄 때 SettingsController 가 불러요.
    public String teamNameOf(Long userId) {
        Optional<TeamMember> me = teamMemberRepository.findByUserId(userId);
        if (me.isEmpty()) {
            return null;
        }
        // 팀을 읽어서 이름만 꺼내요. 팀이 없으면 null 이에요. (문법) Team::getName 은 "팀의 이름을 꺼내라"는 표기예요.
        return teamRepository.findById(me.get().getTeamId()).map(Team::getName).orElse(null);
    }

    // 한 팀의 팀원들을 들어온 순서대로
    // 팀원 표(번호만 있음)에서 회원 번호들을 읽고, 그 번호로 회원 정보(닉네임 등)를 가져와요.
    private List<User> membersOf(Long teamId) {
        // 1단계. 이 팀의 팀원 줄들을 들어온 순서대로 읽고, 회원 번호만 뽑아요.
        List<TeamMember> rows = teamMemberRepository.findByTeamIdOrderByJoinedAtAscIdAsc(teamId);
        List<Long> ids = new ArrayList<>();
        for (TeamMember row : rows) {
            ids.add(row.getUserId());
        }
        // 2단계. 그 번호들의 회원을 한 번에 읽어서 "번호 → 회원" 상자에 담아요.
        Map<Long, User> byId = new HashMap<>();
        for (User user : userRepository.findAllById(ids)) {
            byId.put(user.getId(), user);
        }
        // 3단계. 읽어 둔 회원을 들어온 순서대로 다시 늘어놓아요. 회원이 없어진 번호는 건너뛰어요.
        List<User> users = new ArrayList<>();
        for (Long id : ids) {
            if (byId.containsKey(id)) {
                users.add(byId.get(id));
            }
        }
        return users;
    }

    // 아직 어느 팀도 쓰지 않는 초대 코드를 만들어요.
    // 만든 코드가 다른 팀과 겹치면 겹치지 않을 때까지 처음부터 다시 만들어요.
    private String newInviteCode() {
        // (문법) while (true) 는 안에서 return 으로 빠져나올 때까지 계속 반복해요.
        while (true) {
            // 위의 글자들 중에서 무작위로 6개를 골라 이어 붙여요.
            // random.nextInt(n) 은 0 이상 n 미만의 무작위 숫자예요. 그 자리의 글자를 꺼내 써요.
            // StringBuilder는 글자를 차례로 붙이는 도구예요. i는 0부터 시작하고 i++로 한 번에 1씩
            // 커져요. 6보다 작은 동안(0~5) 여섯 번 반복해요. charAt은 지정한 위치의 글자를 꺼내고
            // append는 방금 꺼낸 글자를 맨 뒤에 붙여요. 마지막에 toString으로 문자열을 얻어요.
            StringBuilder code = new StringBuilder();
            for (int i = 0; i < CODE_LENGTH; i++) {
                code.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
            }
            // 이 코드를 쓰는 팀이 아직 없으면 이 코드로 정해요.
            if (!teamRepository.existsByInviteCode(code.toString())) {
                return code.toString();
            }
        }
    }

}

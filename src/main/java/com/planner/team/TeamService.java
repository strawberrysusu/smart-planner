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
//
// @Service: "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요. 스프링이 켜질 때 이 클래스의
// 객체를 하나 만들어 보관해 두고, TeamController 같은 곳에 넣어 줘요.
@Service
public class TeamService {

    // 초대 코드에 쓰는 글자. 헷갈리는 0, O, 1, I 는 뺐다
    // (문법) static final 은 객체마다 따로 만들지 않고, 한 번 정하면 바꿀 수 없는 공용 값이에요.
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    // 초대 코드의 길이예요. 위의 글자들 중에서 6개를 뽑아 코드를 만들어요. (예: AB2CD3)
    private static final int CODE_LENGTH = 6;

    // 아래 두 문장은 화면에 그대로 보여 줄 안내예요. 409 응답에 실려 가요.
    // TeamController 도 같은 문장을 쓸 수 있게 이름을 붙여 두었어요.
    static final String ALREADY_IN_TEAM = "이미 팀에 들어가 있습니다. 지금은 팀 하나에만 들어갈 수 있습니다.";
    static final String TEAM_CHANGED = "팀 정보가 바뀌었습니다. 다시 확인해 주세요.";

    // 아래 여섯 개는 창고 담당(리포지토리)들이에요. 이름 그대로 팀, 팀원, 회원, 라벨,
    // 날짜 라벨, 일정을 DB 에서 꺼내고 적어 넣어요. 스프링이 아래 생성자로 넣어 줘요.
    private final TeamRepository teamRepository;
    private final TeamMemberRepository teamMemberRepository;
    private final UserRepository userRepository;
    // 라벨(날짜에 붙이는 이름표)과 날짜에 붙인 라벨, 일정을 맡는 창고 담당이에요.
    private final LabelRepository labelRepository;
    private final DayLabelRepository dayLabelRepository;
    private final ScheduleRepository scheduleRepository;
    // 초대 코드를 뽑을 때 쓰는 무작위 도구예요. 코드를 짐작해서 남의 팀에 들어오지 못하게
    // 예측하기 어려운 SecureRandom 을 써요.
    private final SecureRandom random = new SecureRandom();

    // 생성자: 객체를 만들 때 한 번 실행되는 코드예요. 스프링이 창고 담당들을 넣어서 불러 줘요.
    // 받은 것을 위의 칸(필드)에 그대로 옮겨 담아 두면, 아래 메서드들이 꺼내 써요.
    public TeamService(TeamRepository teamRepository, TeamMemberRepository teamMemberRepository,
            UserRepository userRepository, LabelRepository labelRepository, DayLabelRepository dayLabelRepository,
            ScheduleRepository scheduleRepository) {
        // 받은 창고 담당을 하나씩 같은 이름의 칸에 넣어요. (문법) this.칸 = 값 은 "이 객체의 칸에 넣는다"예요.
        this.teamRepository = teamRepository;
        this.teamMemberRepository = teamMemberRepository;
        this.userRepository = userRepository;
        // 나머지 셋도 같은 방식으로 넣어요.
        this.labelRepository = labelRepository;
        this.dayLabelRepository = dayLabelRepository;
        this.scheduleRepository = scheduleRepository;
    }

    // 초대 코드를 한 모양으로 맞춘다. 앞뒤 빈칸을 떼고 대문자로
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
    // [하는 일] 팀을 만들고, 만든 사람을 첫 팀원으로 넣는다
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
        return team;
    }

    // ------------------------------------------------------------------------------
    // join: 초대 코드로 팀에 들어가기
    // ------------------------------------------------------------------------------
    // [하는 일] 초대 코드로 팀에 들어간다. 들어간 팀을 돌려준다.
    // [언제 불리나요] 팀 화면에서 초대 코드를 적고 "들어가기"를 눌렀을 때 TeamController 의
    //   join 이 불러요.
    // [받는 것] userId = 들어가려는 회원 번호, inviteCode = 화면에서 적은 초대 코드
    // [돌려주는 것] 들어간 팀. 이미 팀이 있으면 409, 없는 코드면 404 를 TeamRuleException 으로 던져요.
    // [예로 따라가 보기]
    //   팀이 없는 회원이 "ab2cd3" 을 적었다면
    //   1) 이미 팀에 있는지 먼저 보는데, 없어서 통과해요.
    //   2) "AB2CD3" 으로 맞춰서 팀 번호를 찾아요.
    //   3) 그 팀 줄을 잠그고, 이 회원을 팀원으로 적어 넣어요.
    //
    // 1. 이미 팀에 있으면 코드가 맞든 틀리든 같은 409 다. 예전에는 코드부터 찾아서, 팀에 있는 사람이
    //    "있는 코드는 409, 없는 코드는 404"로 코드가 맞는지 몰래 알아볼 수 있었다 (독립 리뷰 A9·D3)
    // 2. 코드로 팀 번호만 찾고(잠그지 않음), 그 팀 줄을 번호로 잠근다. 나가기도 팀 줄을 번호로
    //    잠그므로 두 일이 같은 순서로 잠근다.
    //    예전에는 코드로 찾으면서 잠가서(초대 코드 색인 → 팀 줄 순서) 나가기(팀 줄 → 팀을 지울 때
    //    초대 코드 색인)와 순서가 엇갈려, MySQL 에서 마지막 팀원 나가기와 들어가기가 겹치면
    //    서로 기다리다 한쪽이 오류(500)로 끝났다 (독립 리뷰 B3)
    // 팀 들어가기와 나가기는 둘 다 그 팀 줄을 잠그므로 같은 팀에 대한 일은 하나씩 차례로 처리된다.
    // 예: 마지막 팀원이 나가면서 팀을 지우는 중에 누가 코드로 들어오면, 나가기가 끝날 때까지
    //     기다렸다가 팀이 사라진 것을 보고 "초대 코드를 찾을 수 없습니다"가 된다
    //     (지워진 팀에 들어간 줄이 남지 않는다)
    @Transactional
    public Team join(Long userId, String inviteCode) {
        // 1단계. 이미 팀에 있으면 코드는 보지도 않고 409 로 끝내요.
        // (문법) throw 는 "문제가 생겼다"는 신호(예외)를 던지고 메서드를 여기서 끝내요.
        if (teamMemberRepository.findByUserId(userId).isPresent()) {
            throw new TeamRuleException(HttpStatus.CONFLICT, ALREADY_IN_TEAM);
        }
        // 2단계. 코드를 맞춰서(대문자 등) 그 코드를 쓰는 팀의 번호만 찾아요. 아직 잠그지 않아요.
        // 팀이 없으면 orElseThrow 가 아래 codeNotFound 의 예외(404)를 던져요.
        // (문법) TeamService::codeNotFound 는 "이 이름의 메서드를 필요할 때 불러라"라는 짧은 표기예요.
        Long teamId = teamRepository.findByInviteCode(normalizeCode(inviteCode)).map(Team::getId)
                .orElseThrow(TeamService::codeNotFound);
        // 찾은 뒤 잠그기 전에 그 팀이 지워졌으면(마지막 팀원이 나감) 잠그는 읽기가 비어서 404 가 된다
        // 3단계. 번호로 그 팀 줄을 잠그면서 읽어요.
        Team team = teamRepository.findByIdForUpdate(teamId).orElseThrow(TeamService::codeNotFound);
        // 같은 사람이 다른 탭에서 거의 같은 순간에 다른 팀에 들어가면, 팀원 줄의 "한 사람 한 줄" 약속(DB)이
        // 마지막으로 막는다 (409)
        // 4단계. 이 회원을 팀원으로 적어 넣어요.
        teamMemberRepository.save(new TeamMember(team.getId(), userId));
        return team;
    }

    // 없는 초대 코드일 때 던질 예외(404)를 만들어 돌려줘요. join 에서 두 번 쓰려고 따로 뺐어요.
    private static TeamRuleException codeNotFound() {
        return new TeamRuleException(HttpStatus.NOT_FOUND, "초대 코드를 찾을 수 없습니다.");
    }

    // ------------------------------------------------------------------------------
    // leave: 팀에서 나가기
    // ------------------------------------------------------------------------------
    // [하는 일] 팀에서 나간다. 마지막 한 명이 나가면 팀도 지운다.
    // [언제 불리나요] 팀 화면에서 "나가기"를 눌렀을 때 TeamController 의 leave 가 불러요.
    // [받는 것] userId = 나가는 회원 번호, teamId = 화면이 보여 주고 있던 팀
    // [돌려주는 것] 없어요. 화면의 팀과 내 팀이 다르면 409 를 던져요.
    //
    // 1. 그 팀 줄을 먼저 잠근다. 마지막 두 사람이 동시에 나가도 차례로 처리되어, 뒤에 나간 사람이
    //    "남은 사람 0명"을 보고 팀을 지운다
    // 2. 내가 지금 들어가 있는 팀이 화면의 팀과 같은지 본다. 화면을 연 뒤 다른 탭에서 그 팀을 나가고
    //    새 팀에 들어갔다면 여기서 409 로 막힌다
    //    (예전 화면의 "나가기"가 새 팀을 나가 버리고 지우는 일을 막는다)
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
            // 지워진 팀을 가리키는 팀원 줄 (들어가기·나가기가 팀 줄 잠금으로 차례로 처리되므로
            // 이제는 생기지 않는다. 그래도 예전 데이터에 남아 있을 수 있어서 안전장치로 둔다):
            // 그 줄을 지우고 "팀 없음"으로 본다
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
    // [하는 일] 팀 캘린더 한 달 치. 요청한 회원이 들어가 있는 팀의 것만 돌려준다.
    // [언제 불리나요] 팀 캘린더 화면을 열거나 달을 넘길 때 TeamController 가 불러요.
    // [받는 것] userId = 로그인한 회원 번호, month = 어느 달인지 (예: 2026-12)
    // [돌려주는 것] 팀원별 라벨, 날짜 라벨, 일정을 담은 TeamMonthResponse. 팀이 없으면 null
    //
    // 팀 번호를 화면에서 받지 않고 세션의 회원 번호로 팀을 찾기 때문에, 남의 팀 캘린더는 볼 수 없다.
    // 팀원의 라벨과 일정(제목·시간)이 보인다. 팀에 들어오기 전에 넣은 일정도 보인다
    // (화면이 들어가기 전에 이렇게 안내한다).
    // 남의 "나만 보기" 일정은 제목 대신 "비공개 일정"과 시간만, 알림 설정은 아무에게도 보내지 않는다.
    // 라벨은 그달 날짜에 실제로 붙인 것만 보낸다. 예전에는 팀원이 가진 라벨을 전부 보내서, 아직 아무
    // 날짜에도 붙이지 않은 라벨(예: 다음 달을 위해 만들어 둔 "정신과")의 이름까지 팀원이 개발자 도구로
    // 볼 수 있었다 (독립 리뷰 D12 b)
    // 팀이 없으면 null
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

        // 3단계. 팀원 모두의 날짜 라벨, 라벨, 일정을 한 번씩만 읽고, 회원 번호별로 나눠 담는다
        // (문법) Map<Long, List<...>> 는 "회원 번호 → 그 사람의 목록"을 짝지어 담는 상자예요.
        // 한 사람씩 따로 읽으면 DB 에 가는 횟수가 팀원 수만큼 늘어나서, 한꺼번에 읽고 나눠 담아요.
        Map<Long, List<LabelResponse>> labels = new HashMap<>();
        Map<Long, List<DayLabelResponse>> dayLabels = new HashMap<>();
        Map<Long, List<TeamScheduleResponse>> schedules = new HashMap<>();
        // 회원 번호 → 그 사람이 그달 날짜에 붙인 라벨 번호들
        Map<Long, Set<Long>> usedLabelIds = new HashMap<>();
        // 팀원마다 빈 목록을 하나씩 만들어 둬요. 아래에서 읽은 것을 알맞은 사람 칸에 넣을 거예요.
        for (Long id : userIds) {
            labels.put(id, new ArrayList<>());
            dayLabels.put(id, new ArrayList<>());
            schedules.put(id, new ArrayList<>());
            usedLabelIds.put(id, new HashSet<>());
        }
        // 팀원 모두의 그달 날짜 라벨을 한 번에 읽어서, 주인 칸에 담아요.
        // allUsed 에는 팀 전체가 그달에 붙인 라벨 번호를 모아요. (Set 은 같은 값이 두 번 들어가지 않는 상자예요.)
        Set<Long> allUsed = new HashSet<>();
        for (DayLabel dayLabel : dayLabelRepository.findByUserIdInAndLabelDateBetween(userIds, start, end)) {
            dayLabels.get(dayLabel.getUserId()).add(DayLabelResponse.from(dayLabel));
            usedLabelIds.get(dayLabel.getUserId()).add(dayLabel.getLabelId());
            allUsed.add(dayLabel.getLabelId());
        }
        // 4단계. 그달에 쓴 라벨만 번호로 읽고, 라벨 관리에서 정한 순서(같으면 번호 순)로 늘어놓는다
        List<Label> used = new ArrayList<>(labelRepository.findAllById(allUsed));
        used.sort(Comparator.comparingInt(Label::getSortOrder).thenComparing(Label::getId));
        for (Label label : used) {
            // 그 라벨을 붙인 사람이 라벨의 주인일 때만 담는다
            // (남의 라벨 번호가 섞여도 그 이름이 다른 사람 칸에 실리지 않게)
            Set<Long> ownerUsed = usedLabelIds.get(label.getUserId());
            if (ownerUsed != null && ownerUsed.contains(label.getId())) {
                labels.get(label.getUserId()).add(LabelResponse.from(label));
            }
        }
        // 5단계. 일정은 지난달 마지막 날 밤에 시작해서 이달 1일 새벽까지 이어지는 것도 같이 보낸다
        // (독립 리뷰 E6). 개인 캘린더(CalendarService.month)와 같은 규칙이다.
        // 화면은 그 일정을 1일에 "(전날부터) ~ 07:00"으로 보여 준다
        // 읽는 범위를 하루 일찍(start.minusDays(1)) 잡아서 지난달 마지막 날 일정까지 가져와요.
        for (Schedule schedule : scheduleRepository
                .findByUserIdInAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(userIds, start.minusDays(1), end)) {
            // 지난달 날짜인데 다음 날 새벽까지 이어지지도 않으면 이 달과 상관없으니 건너뛰어요.
            // (문법) continue 는 "이번 차례는 여기서 끝내고 다음 차례로 간다"예요.
            if (schedule.getScheduleDate().isBefore(start) && !CalendarService.endsNextDay(schedule)) {
                continue;
            }
            // 일정을 팀 캘린더용 양식으로 바꿔서 주인 칸에 담아요. 마지막 자리의 userId 는 지금 보는 사람이에요.
            // 남의 "나만 보기" 일정이면 이 양식을 만들면서 제목과 번호를 가려요 (TeamScheduleResponse 의 from).
            schedules.get(schedule.getUserId()).add(TeamScheduleResponse.from(schedule, userId));
        }

        // 6단계. 팀원 한 명마다 "그 사람의 라벨, 날짜 라벨, 일정"을 묶어서 목록으로 만들어요.
        List<MemberMonth> members = new ArrayList<>();
        for (User user : users) {
            members.add(new MemberMonth(user.getId(), user.getNickname(), labels.get(user.getId()),
                    dayLabels.get(user.getId()), schedules.get(user.getId())));
        }
        // 어느 팀의 달력인지도 같이 보낸다. 화면은 자기가 보여 주던 팀과 다르면(다른 탭에서 팀이 바뀜)
        // 내 팀을 다시 불러온다
        return new TeamMonthResponse(month.toString(), team.get().getId(), team.get().getName(), members);
    }

    // ------------------------------------------------------------------------------
    // teamNameOf: 내 팀 이름
    // ------------------------------------------------------------------------------
    // [하는 일] 이 회원이 들어가 있는 팀의 이름. 팀이 없으면 null
    // [언제 불리나요] 설정 화면이 "지금 OO 팀과 공유 중"을 보여 줄 때 SettingsController 가 불러요.
    //   읽기만 한다.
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

    // 아직 아무 팀도 쓰지 않은 초대 코드를 만든다
    // 만든 코드가 다른 팀과 겹치면 겹치지 않을 때까지 처음부터 다시 만들어요.
    private String newInviteCode() {
        // (문법) while (true) 는 안에서 return 으로 빠져나올 때까지 계속 반복해요.
        while (true) {
            // 위의 글자들 중에서 무작위로 6개를 골라 이어 붙여요.
            // random.nextInt(n) 은 0 이상 n 미만의 무작위 숫자예요. 그 자리의 글자를 꺼내 써요.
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

// ====================================================================================
// 이 파일 한눈에 보기: TeamController.java
// ====================================================================================
// [한마디로]
// 팀에 관한 요청(request)을 받는 창구예요. 식당으로 치면 "팀 창구"에서 주문 받는 직원이에요.
// 손님(브라우저)이 낸 주문서(요청)를 받아서 빠진 칸이 없는지 먼저 보고, 주방(TeamService)에
// 넘긴 다음, 나온 결과를 손님에게 전해요. 실제 규칙대로 일하는 것은 주방이고, 이 파일은
// 받고 확인하고 전하는 일만 해요.
//
// [왜 필요한가요]
// 이 파일이 없으면 화면이 "/api/teams" 로 시작하는 주소로 요청을 보내도 받아 줄 곳이 없어요.
// 그러면 내 팀 보기, 팀 만들기, 초대 코드로 들어가기, 팀에서 나가기, 팀 캘린더 보기가
// 전부 되지 않아요.
//
// [사이트에서 언제 실행되나요]
// 화면 쪽 파일 TeamPage.tsx (팀 화면)가 아래처럼 부를 때 실행돼요.
// - 팀 화면을 처음 열 때: 내 팀을 물어봐요 (GET /api/teams/me → myTeam 메서드)
// - "새 팀 만들기"에서 "만들기"를 누를 때 (POST /api/teams → create 메서드)
// - "초대 코드로 들어가기"에서 "들어가기"를 누를 때 (POST /api/teams/join → join 메서드)
// - "팀에서 나가기"를 누르고 확인 창에서 확인할 때 (POST /api/teams/leave → leave 메서드)
// - 팀 캘린더가 한 달 치를 받아 올 때. 달을 넘기거나 다른 탭을 보다가 돌아올 때도 다시
//   받아 와요 (GET /api/teams/calendar?month=2026-12 → calendar 메서드)
//
// [앞뒤로 이어지는 파일]
// 화면(frontend/src/TeamPage.tsx)
//   → 문지기들(config 폴더의 WebConfig 가 세워 둔 인터셉터. 로그인했는지 먼저 확인해요)
//   → 이 파일(TeamController)
//   → TeamService (주방. 팀을 만들고, 들어가고, 나가고, 팀 캘린더를 모아요)
// 이 파일이 쓰는 도구:
// - LoginSession: 요청을 보낸 사람이 몇 번 회원인지 세션에서 꺼내요
// - TeamResponses: 화면과 주고받는 값의 양식(주문서 양식, 영수증 양식)을 모아 둔 곳이에요
// - AttemptLimiter, TooManyAttempts: 틀린 초대 코드를 너무 여러 번 넣지 못하게 세고 막아요
// - Letters: 팀 이름을 다듬고 글자 수를 세요
// - DateTexts: "2026-12" 같은 글자를 자바의 "달" 값으로 바꿔요
// - TeamRuleException: 팀 규칙에 어긋났을 때 TeamService 가 보내는 신호예요
//
// [이 파일의 큰 약속]
// - 로그인한 사람만 여기까지 들어와요. 문지기가 먼저 확인해요.
// - 어느 팀인지는 화면이 보낸 값을 믿지 않아요. 세션의 회원 번호로 매번 다시 찾아요.
//   화면이 보낸 팀 번호를 믿으면, 번호만 바꿔 보내서 남의 팀을 볼 수 있기 때문이에요.
// - 나가기만은 화면이 보고 있던 팀 번호를 같이 받아요. 지금 팀과 같은지 확인하는 데만 쓰고,
//   다르면 409(이미 있는 것과 부딪혀요)로 막아요.
//
// [이 파일에 나오는 낯선 말]
// - 서버: 요청을 받아서 답을 돌려주는 프로그램이에요. 우리 서버는 이 자바 프로그램이에요.
// - 브라우저: 크롬처럼 사이트 화면을 보여 주는 프로그램이에요. 서버에 요청을 보내는 쪽이에요.
// - 요청(request): 브라우저가 서버에 보내는 "이거 해 주세요"예요.
// - 응답(response): 서버가 브라우저에 돌려주는 답이에요.
// - 주소(경로): `/api/auth/login` 처럼 "어디로 보내는 요청인지" 적은 글자예요.
// - GET / POST: 요청의 종류예요. GET 은 "보여 주세요", POST 는 "새로 만들거나 처리해
//   주세요"예요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 잘 됐는지 안 됐는지를 번호로 알려 줘요.
//   - 200 잘 됐어요 / 201 새로 만들었어요 / 204 잘 됐고 돌려줄 내용은 없어요
//   - 400 보낸 내용이 잘못됐어요 / 404 그런 것이 없어요
//   - 409 이미 있는 것과 부딪혀요 / 429 너무 자주 시도했어요
// - JSON: 데이터를 글자로 적는 양식이에요. `{"email":"a@example.com"}` 처럼 이름과 값을
//   짝지어 적어요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - IP: 인터넷에서 접속한 곳을 나타내는 번호예요.
// - 어노테이션: `@` 로 시작하는 이름표예요. 클래스나 메서드에 붙이면 스프링이 그것을 보고
//   알아서 처리해 줘요.
// - 주입(생성자 주입): 필요한 객체를 우리가 `new` 로 만들지 않고, 스프링이 생성자에 넣어
//   주는 것이에요.
// - ResponseEntity: 상태 코드와 내용을 함께 담아 돌려주는 응답 상자예요.
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가
//   만들어 줘요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - 예외(exception): "문제가 생겼다"는 신호예요. `throw` 로 보내고 `try` ~ `catch` 로 받아요.
// - 초대 코드: 팀마다 하나씩 있는 6자리 글자예요. 이것을 아는 사람만 그 팀에 들어올 수 있어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/team 폴더(패키지)에 들어 있어요.
// team 폴더는 팀 만들기, 들어가기, 나가기, 팀 캘린더에 관한 코드를 모아 둔 곳이에요.
package com.planner.team;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock: "지금 몇 시인지" 알려 주는 시계예요. 15분이 지났는지 잴 때 써요
// - Duration: "3분", "15분" 같은 시간의 길이를 담는 자바 기본 도구예요
// - YearMonth: "2026년 12월"처럼 해와 달만 담는 자바 기본 도구예요
// - DataIntegrityViolationException: DB(창고의 장부)에 정해 둔 약속을 어기는 저장을 하려고
//   했을 때 나는 예외예요. 여기서는 "한 사람은 팀 하나에만" 약속에 걸렸을 때 받아요
// - HttpStatus: 200, 400 같은 응답 번호에 이름을 붙여 둔 목록이에요
// - ResponseEntity: 상태 코드와 내용을 함께 담아 돌려주는 응답 상자예요
// - GetMapping, PostMapping, RequestMapping: "이 주소로 온 이 종류의 요청은 이 메서드가
//   맡는다"는 이름표예요
// - RequestBody: 요청에 실려 온 JSON 을 자바 객체로 바꿔서 이 자리에 넣어 달라는 표시예요
// - RequestParam: 주소 뒤의 `?이름=값` 을 꺼내 달라는 표시예요
// - RestController: "이 클래스는 요청을 받아서 JSON 으로 답하는 창구"라는 이름표예요
// - LoginSession: 요청을 보낸 사람의 회원 번호를 세션에서 꺼내 주는 우리 도구예요 (auth 폴더)
// - MessageResponse: 안내 문장 하나를 담는 응답 양식이에요. {"message":"..."} 모양으로 나가요
// - DateTexts: 날짜 글자를 자바 값으로 바꾸는 우리 도구예요 (calendar 폴더)
// - AttemptLimiter: "정한 시간 안에 정한 횟수까지"를 세는 우리 도구예요 (common 폴더)
// - Letters: 글자를 다듬고 글자 수를 세는 우리 도구예요 (common 폴더)
// - TooManyAttempts: 429(너무 자주 시도했어요) 응답을 만들어 주는 우리 도구예요 (common 폴더)
// - CreateTeamRequest, JoinTeamRequest, LeaveTeamRequest: 팀 만들기, 들어가기, 나가기 때
//   화면이 보내는 값의 양식이에요 (주문서 양식). TeamResponses 파일 안에 있어요
// - MyTeamResponse, TeamMonthResponse: 내 팀, 팀 캘린더 한 달 치를 돌려줄 때 쓰는 양식이에요
//   (영수증 양식). 이것도 TeamResponses 파일 안에 있어요
// - HttpServletRequest: 들어온 요청 하나를 통째로 담은 객체예요. 누가 보냈는지(세션),
//   어디서 보냈는지(IP)를 여기서 꺼내요
import java.time.Clock;
import java.time.Duration;
import java.time.YearMonth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.DateTexts;
import com.planner.common.AttemptLimiter;
import com.planner.common.Letters;
import com.planner.common.TooManyAttempts;
import com.planner.team.TeamResponses.CreateTeamRequest;
import com.planner.team.TeamResponses.JoinTeamRequest;
import com.planner.team.TeamResponses.LeaveTeamRequest;
import com.planner.team.TeamResponses.MyTeamResponse;
import com.planner.team.TeamResponses.RemoveMemberRequest;
import com.planner.team.TeamResponses.RenewInviteCodeRequest;
import com.planner.team.TeamResponses.TeamMonthResponse;

import jakarta.servlet.http.HttpServletRequest;

// 팀 요청을 받는 곳이에요. 식당의 주문 받는 직원(컨트롤러) 가운데 팀 창구를 맡은 직원이에요.
// 로그인한 사람만 들어와요. 가게 입구의 문지기(인터셉터)가 먼저 확인하기 때문이에요.
// 어느 팀인지는 화면이 보낸 값이 아니라, 세션의 회원 번호로 매번 다시 찾아요.
// (나가기만은 화면이 보고 있던 팀 번호를 같이 받아요. 지금 팀과 같은지 확인하는 데만 쓰고,
// 다르면 409 로 막아요)
//
// @RestController: "이 클래스는 요청을 받아서 JSON 으로 답하는 창구"라는 이름표예요.
//   스프링(프랜차이즈 본사)이 이 표시를 보면, 프로그램을 켤 때 이 클래스의 객체를 하나 만들어
//   두고, 메서드가 돌려준 값을 JSON 글자로 바꿔서 브라우저에 보내 줘요.
// @RequestMapping("/api/teams"): 이 클래스의 모든 메서드가 맡는 주소가 "/api/teams" 로
//   시작한다는 이름표예요. 아래 메서드에 "/me" 라고 적혀 있으면 합쳐서 "/api/teams/me" 예요.
@RestController
@RequestMapping("/api/teams")
public class TeamController {

    // 틀린 초대 코드를 넣어 볼 수 있는 횟수예요.
    // 한 회원당 15분에 10번, 한 IP(접속한 곳의 번호) 당 15분에 50번까지예요.
    // IP 쪽이 50번으로 넉넉한 까닭: 학원처럼 여럿이 같은 IP 를 쓰는 곳에서, 여러 사람의 오타가
    // 모여도 잘 닿지 않게 하려는 거예요.
    // (문법) static 은 객체를 만들지 않고도 쓸 수 있다는 표시, final 은 한 번 정하면 바꿀 수
    // 없다는 표시예요. 둘을 같이 쓰면 "프로그램 내내 변하지 않는 값(상수)"이 돼요.
    static final int CODE_TRIES_PER_USER = 10;
    static final int CODE_TRIES_PER_IP = 50;

    // 주방(TeamService)이에요. 팀에 관한 실제 일은 전부 이 객체에 맡겨요.
    // (문법) private 은 이 클래스 안에서만 쓸 수 있다는 표시예요.
    private final TeamService teamService;
    // 틀린 초대 코드 횟수를 "회원 번호별로" 세는 계수기예요. 예: 3번 회원이 15분 동안 몇 번
    // 넣어 봤는지.
    private final AttemptLimiter codeTriesByUser;
    // 틀린 초대 코드 횟수를 "IP 별로" 세는 계수기예요. 한 사람이 계정을 여러 개 만들어서
    // 돌려 가며 넣어 보는 것까지 막으려고 따로 세요.
    private final AttemptLimiter codeTriesByIp;

    // 생성자예요. 객체를 만들 때 한 번 실행돼요.
    // 우리가 직접 부르지 않아요. 스프링이 프로그램을 켤 때 부르면서, 미리 만들어 둔
    // TeamService 와 Clock(시계. config 폴더의 TimeConfig 가 한국 시간 시계로 만들어 둬요)을
    // 넣어 줘요. 이것이 "주입(생성자 주입)"이에요.
    public TeamController(TeamService teamService, Clock clock) {
        // 받은 주방(TeamService)을 위의 필드에 넣어 둬요. 그래야 아래 메서드들이 쓸 수 있어요.
        this.teamService = teamService;
        // 계수기 두 개를 여기서 직접 만들어요. 넣는 값은 (시계, 허용 횟수, 시간의 길이)예요.
        // Duration.ofMinutes(15) 는 "15분"이라는 시간의 길이예요.
        // 회원별 계수기: 15분에 10번까지.
        this.codeTriesByUser = new AttemptLimiter(clock, CODE_TRIES_PER_USER, Duration.ofMinutes(15));
        // IP 별 계수기: 15분에 50번까지.
        this.codeTriesByIp = new AttemptLimiter(clock, CODE_TRIES_PER_IP, Duration.ofMinutes(15));
    }

    // ------------------------------------------------------------------------------
    // myTeam: 내 팀 보기
    // ------------------------------------------------------------------------------
    // [하는 일] 요청을 보낸 사람이 들어가 있는 팀(이름, 초대 코드, 팀원 목록)을 돌려줘요.
    // [언제 불리나요] 팀 화면(TeamPage.tsx)을 처음 열 때 화면이 GET /api/teams/me 로 물어봐요.
    //   다른 화면에서 팀이 바뀐 것을 알았을 때, "다시 시도"를 누를 때도 다시 물어봐요.
    // [받는 것] httpRequest = 들어온 요청 하나. 여기서 세션의 회원 번호를 꺼내요.
    // [돌려주는 것] 팀이 있으면 {"team":{...}}, 팀이 없으면 {"team":null} 이에요.
    //   둘 다 200(잘 됐어요)이에요. 팀이 없는 것은 잘못이 아니기 때문이에요.
    // [예로 따라가 보기]
    //   3번 회원이 팀 화면을 열었다면
    //   1) 세션에서 회원 번호 3을 꺼내요.
    //   2) TeamService 의 myTeam 메서드에 3을 넘겨서 팀을 찾아요.
    //   3) 찾은 팀을 MyTeamResponse 양식에 담아 돌려줘요. 스프링이 JSON 으로 바꿔 보내요.
    //
    // @GetMapping("/me"): "/api/teams/me" 로 온 GET(보여 주세요) 요청은 이 메서드가 맡는다는
    // 이름표예요.
    @GetMapping("/me")
    public MyTeamResponse myTeam(HttpServletRequest httpRequest) {
        // 안쪽부터 읽어요.
        // 1) LoginSession.getUserId(httpRequest): 세션에서 이 사람의 회원 번호를 꺼내요.
        // 2) teamService.myTeam(...): 그 회원의 팀과 팀원 목록을 찾아요. 팀이 없으면 null 이에요.
        // 3) new MyTeamResponse(...): 결과를 영수증 양식에 담아 돌려줘요.
        return new MyTeamResponse(teamService.myTeam(LoginSession.getUserId(httpRequest)));
    }

    // ------------------------------------------------------------------------------
    // create: 팀 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 새 팀을 만들고, 만든 사람을 첫 팀원으로 넣어요.
    // [언제 불리나요] 팀 화면의 "새 팀 만들기"에 이름을 적고 "만들기"를 누를 때예요.
    //   화면이 POST /api/teams 로 {"name":"스터디"} 같은 JSON 을 보내요.
    // [받는 것]
    //   request = 화면이 보낸 값 (예: name 이 "스터디")
    //   httpRequest = 들어온 요청 하나. 세션의 회원 번호를 꺼내는 데 써요.
    // [돌려주는 것]
    //   잘 됐을 때: 201(새로 만들었어요)과 방금 만든 내 팀
    //   이름이 비었거나 20자를 넘을 때: 400 과 "팀 이름은 1~20자로 입력해 주세요."
    //   이미 팀에 있을 때: 409 와 "이미 팀에 들어가 있습니다. ..." 문장
    // [예로 따라가 보기]
    //   이미 팀에 들어가 있는 3번 회원이 "새 팀"이라는 이름으로 만들기를 눌렀다면
    //   1) 이름 "새 팀"은 1~20자라서 통과해요.
    //   2) 세션에서 회원 번호 3을 꺼내요.
    //   3) 3번 회원은 이미 팀이 있어요. 그래서 팀을 만들지 않고 409 와 안내 문장이 돌아가요.
    //
    // @PostMapping: 주소를 더 적지 않았으니 "/api/teams" 그대로예요. 이 주소로 온 POST(새로
    // 만들거나 처리해 주세요) 요청은 이 메서드가 맡아요.
    // (문법) ResponseEntity<?> 의 <?> 는 "상자에 무엇이 담길지 정해 두지 않음"이라는 뜻이에요.
    // 잘 되면 팀을, 안 되면 안내 문장을 담아야 해서 한 가지로 못 박지 않았어요.
    // @RequestBody: 요청에 실려 온 JSON 을 CreateTeamRequest 객체로 바꿔서 넣어 달라는
    // 표시예요.
    @PostMapping
    public ResponseEntity<?> create(@RequestBody CreateTeamRequest request, HttpServletRequest httpRequest) {
        // 1단계. 팀 이름을 꺼내서 다듬어요.
        // 보이지 않는 글자를 빼고 앞뒤 빈칸(전각 빈칸 포함)을 뗀 이름이에요. 이렇게 다듬고 아래에서
        // 확인하기 때문에, 빈칸·보이지 않는 글자로만 된 이름은 받지 않아요 (독립 리뷰 E5)
        // (문법) "조건 ? 값1 : 값2" 는 조건이 맞으면 값1, 아니면 값2 를 고르는 짧은 if 예요.
        // (문법) || 는 "또는"이에요. 왼쪽이나 오른쪽 중 하나라도 맞으면 전체가 맞아요.
        // 풀어 읽으면: 보낸 값이 통째로 없거나 이름 칸이 비어 있으면(null) 빈 글자 "" 로 하고,
        // 아니면 Letters 의 clean 메서드로 다듬은 이름을 써요.
        String name = request == null || request.name() == null ? "" : Letters.clean(request.name());
        // 2단계. 이름이 규칙에 맞는지 확인해요 (주문서에 잘못 적힌 칸이 없는지 보는 일).
        // 아래 셋 중 하나라도 걸리면 받지 않아요.
        // - name.isEmpty(): 다듬고 나니 아무 글자도 남지 않았어요
        // - !Letters.hasVisible(name): 화면에 보이는 글자가 하나도 없어요.
        //   (문법) 맨 앞의 ! 는 "아니다"예요. 맞음과 틀림을 뒤집어요.
        // - Letters.count(name) > 20: 20자를 넘어요. 글자 수는 사람이 보는 글자로 세요.
        //   이모지도 한 글자로 쳐요 (Letters 참고)
        if (name.isEmpty() || !Letters.hasVisible(name) || Letters.count(name) > 20) {
            // 400(보낸 내용이 잘못됐어요)과 안내 문장을 돌려주고 여기서 끝내요.
            // status(...) 는 이 파일 맨 아래에 있는 작은 도우미 메서드예요.
            return status(HttpStatus.BAD_REQUEST, "팀 이름은 1~20자로 입력해 주세요.");
        }
        // 3단계. 세션에서 이 사람의 회원 번호를 꺼내요. (예: 3)
        Long userId = LoginSession.getUserId(httpRequest);
        // 4단계. 이미 팀에 들어가 있는지 주방(TeamService)에 물어봐요.
        // 지금은 한 사람이 팀 하나에만 들어갈 수 있어요.
        if (teamService.isInTeam(userId)) {
            // 이미 팀이 있으면 409(이미 있는 것과 부딪혀요)와 안내 문장을 돌려줘요.
            // TeamService.ALREADY_IN_TEAM 은 TeamService 에 적어 둔 안내 문장이에요.
            return status(HttpStatus.CONFLICT, TeamService.ALREADY_IN_TEAM);
        }
        // 5단계. 팀을 만들어요.
        // (문법) try { ... } catch (...) { ... } 는 "일단 해 보고, 문제가 생기면(예외) 여기서
        // 받는다"예요. try 안에서 예외가 나면 바로 catch 안으로 넘어가요.
        try {
            // 주방에 "이 회원이 이 이름으로 팀을 만들어 주세요"라고 넘겨요.
            // TeamService 의 create 메서드가 팀을 저장하고, 만든 사람을 첫 팀원으로 넣어요.
            teamService.create(userId, name);
        } catch (DataIntegrityViolationException e) {
            // 거의 같은 순간에 팀을 두 번 만들거나 다른 팀에 들어가려 한 경우예요.
            // 4단계의 확인은 둘 다 통과했지만, DB(창고의 장부)에 걸어 둔 "한 사람 한 팀" 약속에
            // 걸려서 뒤쪽 저장이 거절된 거예요. 이때도 똑같이 409 와 안내 문장을 돌려줘요.
            return status(HttpStatus.CONFLICT, TeamService.ALREADY_IN_TEAM);
        }
        // 6단계. 잘 만들어졌어요. 201(새로 만들었어요)과 함께 방금 만든 내 팀을 돌려줘요.
        // teamService.myTeam(userId) 로 팀을 다시 읽어서(초대 코드와 팀원 목록 포함)
        // MyTeamResponse 양식에 담아요. 화면은 이것을 받아 바로 팀 화면을 보여 줘요.
        return ResponseEntity.status(HttpStatus.CREATED).body(new MyTeamResponse(teamService.myTeam(userId)));
    }

    // ------------------------------------------------------------------------------
    // join: 초대 코드로 팀에 들어가기
    // ------------------------------------------------------------------------------
    // [하는 일] 초대 코드가 맞으면 그 팀의 팀원으로 넣어요. 틀린 코드를 너무 여러 번 넣으면
    //   한동안 막아요.
    // [언제 불리나요] 팀 화면의 "초대 코드로 들어가기"에 코드를 적고 "들어가기"를 누를 때예요.
    //   화면이 POST /api/teams/join 으로 {"inviteCode":"AB2CD3"} 같은 JSON 을 보내요.
    // [받는 것]
    //   request = 화면이 보낸 값 (예: inviteCode 가 "AB2CD3")
    //   httpRequest = 들어온 요청 하나. 세션의 회원 번호와 IP 를 꺼내는 데 써요.
    // [돌려주는 것]
    //   잘 됐을 때: 200(잘 됐어요)과 들어간 내 팀
    //   코드를 안 적었을 때: 400 과 "초대 코드를 입력해 주세요."
    //   없는 코드일 때: 404(그런 것이 없어요)와 "초대 코드를 찾을 수 없습니다."
    //   이미 팀에 있을 때: 409 와 "이미 팀에 들어가 있습니다. ..." 문장
    //   너무 여러 번 틀렸을 때: 429(너무 자주 시도했어요)와 몇 분 뒤에 다시 하라는 문장
    // [왜 횟수를 세나요]
    //   틀린 코드는 한 회원당 15분에 10번, 한 IP 당 15분에 50번까지만 넣어 볼 수 있어요.
    //   넘으면 코드를 찾아보지도 않고 429 로 답해요.
    //   코드는 6자리라서, 막지 않으면 끝없이 넣어 보다가 남의 팀에 들어가 팀원들의 일정을
    //   볼 수 있기 때문이에요 (독립 리뷰 A9·D3)
    // [예로 따라가 보기]
    //   팀이 없는 3번 회원이 없는 코드 "ZZZZZZ" 를 넣었다면
    //   1) 코드 칸이 비어 있지 않으니 통과해요.
    //   2) 회원 계수기와 IP 계수기에 한 번씩 세요. 아직 한도 안쪽이라 계속 가요.
    //   3) TeamService 의 join 이 코드를 찾지 못해서 404 예외를 보내요.
    //   4) 없는 코드였으니 센 것을 그대로 두고, 404 와 "초대 코드를 찾을 수 없습니다."가
    //      돌아가요. 이렇게 10번 틀리면 11번째부터는 429 가 돌아가요.
    //
    // @PostMapping("/join"): "/api/teams/join" 으로 온 POST 요청은 이 메서드가 맡아요.
    @PostMapping("/join")
    public ResponseEntity<?> join(@RequestBody JoinTeamRequest request, HttpServletRequest httpRequest) {
        // 1단계. 초대 코드를 적어 보냈는지 확인해요.
        // 보낸 값이 통째로 없거나, 코드 칸이 없거나(null), 빈칸뿐이면(isBlank) 받지 않아요.
        if (request == null || request.inviteCode() == null || request.inviteCode().isBlank()) {
            // 400(보낸 내용이 잘못됐어요)과 안내 문장을 돌려주고 끝내요.
            return status(HttpStatus.BAD_REQUEST, "초대 코드를 입력해 주세요.");
        }
        // 2단계. 누가, 어디서 보냈는지 꺼내 둬요. 횟수를 셀 때 이름표(열쇠)로 써요.
        // 세션에서 회원 번호를 꺼내요. (예: 3)
        Long userId = LoginSession.getUserId(httpRequest);
        // 계수기는 글자를 열쇠로 받아요. 그래서 숫자 3을 글자 "3"으로 바꿔 둬요.
        String userKey = String.valueOf(userId);
        // 이 요청을 보낸 곳의 IP(인터넷에서 접속한 곳을 나타내는 번호)를 꺼내요.
        String ip = httpRequest.getRemoteAddr();
        // 3단계. 코드를 찾기 "전에" 먼저 세요.
        // 먼저 세기 때문에, 같은 순간에 많이 보내도 정한 횟수를 넘겨서 찾아보지 못해요.
        // checkAndCount 는 AttemptLimiter 의 메서드예요. 이미 막혀 있으면 "풀릴 때까지 남은
        // 시간"을 돌려주고, 아니면 이번 한 번을 세고 null(비어 있음)을 돌려줘요.
        // 먼저 회원 쪽 계수기부터 봐요.
        Duration wait = codeTriesByUser.checkAndCount(userKey);
        // wait 가 null 이면 회원 쪽은 막혀 있지 않다는 뜻이에요. 그때만 IP 쪽도 봐요.
        // (문법) == 는 "같다", != 는 "다르다"예요.
        if (wait == null) {
            // IP 쪽 계수기에도 똑같이 물어보고 세요.
            wait = codeTriesByIp.checkAndCount(ip);
            // IP 가 막혀 있으면 이번 시도는 코드를 찾아보지도 못하고 끝나요.
            // 그러니 방금 회원 쪽에 센 한 번은 되돌려요(undo). 해 보지도 못한 시도로 회원의
            // 횟수가 깎이면 억울하기 때문이에요.
            if (wait != null) {
                codeTriesByUser.undo(userKey);
            }
        }
        // 4단계. 회원 쪽이든 IP 쪽이든 막혀 있으면(남은 시간이 있으면) 여기서 끝내요.
        if (wait != null) {
            // TooManyAttempts 의 answer 메서드가 429(너무 자주 시도했어요) 응답을 만들어 줘요.
            // 앞 문장 뒤에 "N분 뒤에 다시 시도해 주세요."를 붙여서 돌려줘요.
            return TooManyAttempts.answer(wait, "초대 코드를 너무 여러 번 틀렸습니다.");
        }
        // 5단계. 이제 실제로 팀에 들어가 봐요.
        try {
            // 주방에 "이 회원을 이 코드의 팀에 넣어 주세요"라고 넘겨요.
            // TeamService 의 join 메서드가 코드로 팀을 찾고 팀원으로 저장해요.
            // 규칙에 어긋나면 TeamRuleException 이라는 예외를 보내요.
            teamService.join(userId, request.inviteCode());
        } catch (TeamRuleException e) {
            // 팀 규칙에 어긋난 경우예요. 예외 안에 상태 코드와 안내 문장이 들어 있어요.
            // 없는 코드(404)만 틀린 시도로 남겨요. 이미 팀에 있음(409)은 코드를 넣어 본 것이
            // 아니므로, 3단계에서 센 한 번을 되돌려요.
            // e.getStatus() 는 예외에 담긴 상태 코드를 꺼내요. NOT_FOUND 가 404 예요.
            if (e.getStatus() != HttpStatus.NOT_FOUND) {
                undoCodeTry(userKey, ip);
            }
            // 예외에 담긴 상태 코드와 문장(e.getMessage())을 그대로 화면에 돌려줘요.
            return status(e.getStatus(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            // 거의 같은 순간에 다른 팀에도 들어가려 한 경우예요 (DB 의 "한 사람 한 팀" 약속에 걸림).
            // 코드가 틀린 것이 아니므로 센 한 번을 되돌려요.
            undoCodeTry(userKey, ip);
            // 409(이미 있는 것과 부딪혀요)와 "이미 팀에 들어가 있습니다. ..." 문장을 돌려줘요.
            return status(HttpStatus.CONFLICT, TeamService.ALREADY_IN_TEAM);
        }
        // 6단계. 예외 없이 여기까지 왔으면 팀에 들어간 거예요.
        // 맞는 코드였으므로 틀린 시도로 세지 않아요. 3단계에서 센 한 번을 되돌려요.
        undoCodeTry(userKey, ip);
        // 200(잘 됐어요)과 함께 들어간 내 팀을 돌려줘요. ResponseEntity.ok(...) 가 200 이에요.
        return ResponseEntity.ok(new MyTeamResponse(teamService.myTeam(userId)));
    }

    // ------------------------------------------------------------------------------
    // undoCodeTry: 방금 센 "초대 코드 시도 한 번"을 되돌리기
    // ------------------------------------------------------------------------------
    // [하는 일] 회원 쪽 계수기와 IP 쪽 계수기에서 한 번씩 빼요.
    // [언제 불리나요] 위의 join 메서드에서만 불러요. 센 시도가 "틀린 코드"가 아니었을 때예요
    //   (맞는 코드로 들어감, 이미 팀에 있음, 같은 순간에 다른 팀에도 들어가려 함).
    // [받는 것] userKey = 글자로 바꾼 회원 번호 (예: "3"), ip = 요청을 보낸 곳의 IP
    // [돌려주는 것] 없어요. (문법) void 는 "돌려주는 값이 없다"는 뜻이에요.
    // 같은 두 줄이 join 안에서 세 번 필요해서, 한 곳에 모아 이름을 붙여 둔 거예요.
    private void undoCodeTry(String userKey, String ip) {
        // 회원 쪽 계수기에서 한 번 빼요.
        codeTriesByUser.undo(userKey);
        // IP 쪽 계수기에서 한 번 빼요.
        codeTriesByIp.undo(ip);
    }

    // ------------------------------------------------------------------------------
    // leave: 팀에서 나가기
    // ------------------------------------------------------------------------------
    // [하는 일] 요청을 보낸 사람을 팀에서 빼요. 마지막 한 명이 나가면 팀도 지워져요
    //   (TeamService 의 leave 메서드가 해요).
    // [언제 불리나요] 팀 화면에서 "팀에서 나가기"를 누르고, 확인 창에서 확인을 누를 때예요.
    //   화면이 보고 있던 팀 번호를 같이 보내요. 예: POST /api/teams/leave 로 {"teamId":3}
    // [받는 것]
    //   request = 화면이 보낸 값 (예: teamId 가 3)
    //   httpRequest = 들어온 요청 하나. 세션의 회원 번호를 꺼내는 데 써요.
    // [돌려주는 것]
    //   잘 됐을 때: 204(잘 됐고 돌려줄 내용은 없어요)
    //   팀 번호가 없을 때: 400 과 "나갈 팀을 알 수 없습니다. 새로고침한 뒤 다시 해 주세요."
    //   화면의 팀과 지금 내 팀이 다를 때: 409 와 "팀 정보가 바뀌었습니다. 다시 확인해 주세요."
    // [왜 팀 번호를 받나요]
    //   팀 화면을 연 뒤에 다른 탭에서 그 팀을 나가고 새 팀에 들어갔을 수 있어요. 그때 예전
    //   화면의 "나가기"가 새 팀을 나가 버리면 안 되니, 화면이 보던 팀과 지금 팀이 같은지 봐요.
    // [예로 따라가 보기]
    //   3번 팀 화면을 보던 사람이 다른 탭에서 이미 5번 팀으로 옮겼는데, 예전 탭에서 나가기를
    //   눌렀다면
    //   1) 화면이 {"teamId":3} 을 보내요. 팀 번호가 있으니 통과해요.
    //   2) TeamService 의 leave 가 "지금 내 팀은 5번인데 화면은 3번"임을 보고 예외를 보내요.
    //   3) 그래서 아무것도 지우지 않고 409 와 안내 문장이 돌아가요.
    //
    // @PostMapping("/leave"): "/api/teams/leave" 로 온 POST 요청은 이 메서드가 맡아요.
    // @RequestBody(required = false): JSON 이 아예 실려 오지 않아도 스프링이 먼저 거절하지
    // 말고, request 에 null 을 넣어서 이 메서드를 불러 달라는 뜻이에요. 그래야 아래에서 우리가
    // 쓴 안내 문장으로 답할 수 있어요.
    @PostMapping("/leave")
    public ResponseEntity<?> leave(@RequestBody(required = false) LeaveTeamRequest request,
            HttpServletRequest httpRequest) {
        // 1단계. 나갈 팀 번호를 보냈는지 확인해요. 보낸 값이 없거나 팀 번호 칸이 비었으면 막아요.
        if (request == null || request.teamId() == null) {
            // 400(보낸 내용이 잘못됐어요)과 안내 문장을 돌려주고 끝내요.
            return status(HttpStatus.BAD_REQUEST, "나갈 팀을 알 수 없습니다. 새로고침한 뒤 다시 해 주세요.");
        }
        // 2단계. 주방에 나가기를 맡겨요.
        try {
            // 넘기는 값은 (세션에서 꺼낸 회원 번호, 화면이 보고 있던 팀 번호)예요.
            teamService.leave(LoginSession.getUserId(httpRequest), request.teamId());
        } catch (TeamRuleException e) {
            // 화면의 팀과 지금 팀이 다른 경우(409)예요.
            // 예외에 담긴 상태 코드와 문장을 그대로 화면에 돌려줘요.
            return status(e.getStatus(), e.getMessage());
        }
        // 3단계. 잘 나갔어요. 204(잘 됐고 돌려줄 내용은 없어요)를 돌려줘요.
        // noContent() 가 204 이고, build() 는 내용 없이 응답 상자를 완성한다는 뜻이에요.
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/members/remove")
    public ResponseEntity<?> removeMember(@RequestBody RemoveMemberRequest request, HttpServletRequest httpRequest) {
        if (request == null || request.teamId() == null || request.userId() == null) {
            return status(HttpStatus.BAD_REQUEST, "내보낼 팀원을 알 수 없습니다. 새로고침한 뒤 다시 해 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            teamService.removeMember(userId, request.teamId(), request.userId());
        } catch (TeamRuleException e) {
            return status(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.ok(new MyTeamResponse(teamService.myTeam(userId)));
    }

    @PostMapping("/invite-code")
    public ResponseEntity<?> renewInviteCode(@RequestBody RenewInviteCodeRequest request,
            HttpServletRequest httpRequest) {
        if (request == null || request.teamId() == null) {
            return status(HttpStatus.BAD_REQUEST, "팀을 알 수 없습니다. 새로고침한 뒤 다시 해 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            teamService.renewInviteCode(userId, request.teamId());
        } catch (TeamRuleException e) {
            return status(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.ok(new MyTeamResponse(teamService.myTeam(userId)));
    }

    // ------------------------------------------------------------------------------
    // calendar: 팀 캘린더 한 달 치 보기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 팀 팀원들의 한 달 치 라벨과 일정을 돌려줘요.
    // [언제 불리나요] 팀이 있는 사람이 팀 화면을 열면 팀 캘린더가 이번 달을 받아 와요.
    //   달을 넘길 때, 다른 탭을 보다가 돌아올 때, "다시 시도"를 누를 때도 다시 받아 와요.
    //   예: GET /api/teams/calendar?month=2026-12
    // [받는 것]
    //   month = 보고 싶은 달을 적은 글자 (예: "2026-12")
    //   httpRequest = 들어온 요청 하나. 세션의 회원 번호를 꺼내는 데 써요.
    //   팀 번호는 받지 않아요. 세션의 회원 번호로 팀을 찾기 때문에 남의 팀 캘린더는 볼 수 없어요.
    // [돌려주는 것]
    //   잘 됐을 때: 200 과 한 달 치 (어느 달인지, 어느 팀인지, 팀원마다 라벨과 일정)
    //   month 가 없거나 모양이 틀릴 때: 400 과 "month 는 2026-12 같은 모양이어야 합니다."
    //   팀이 없을 때: 404(그런 것이 없어요)와 "아직 팀이 없습니다."
    // [예로 따라가 보기]
    //   팀이 있는 3번 회원이 주소 뒤에 ?month=2026-13 을 붙여 보냈다면
    //   1) "2026-13" 은 13월이라 달로 바꿀 수 없어요. DateTexts 의 parseMonth 가 null 을 줘요.
    //   2) 그래서 주방까지 가지 않고 400 과 안내 문장이 돌아가요.
    //
    // @GetMapping("/calendar"): "/api/teams/calendar" 로 온 GET 요청은 이 메서드가 맡아요.
    // @RequestParam(required = false): 주소 뒤의 ?month=값 을 꺼내서 month 에 넣어 달라는
    // 표시예요. required = false 는 "없어도 스프링이 먼저 거절하지 말고 null 을 넣어 달라"는
    // 뜻이에요. 없을 때의 안내는 아래에서 우리가 직접 해요.
    @GetMapping("/calendar")
    public ResponseEntity<?> calendar(@RequestParam(required = false) String month, HttpServletRequest httpRequest) {
        // 1단계. 글자 "2026-12" 를 자바의 "달" 값(YearMonth)으로 바꿔요.
        // DateTexts 의 parseMonth 는 글자가 없거나 모양이 틀리면 null 을 돌려줘요.
        YearMonth yearMonth = DateTexts.parseMonth(month);
        // 바꾸지 못했으면(null) 400(보낸 내용이 잘못됐어요)과 안내 문장을 돌려주고 끝내요.
        if (yearMonth == null) {
            return status(HttpStatus.BAD_REQUEST, "month 는 2026-12 같은 모양이어야 합니다.");
        }
        // 2단계. 주방에 "이 회원의 팀, 이 달 치를 모아 주세요"라고 넘겨요.
        // TeamService 의 teamMonth 메서드가 팀원들의 라벨과 일정을 모아 줘요. 팀이 없으면 null 을
        // 돌려줘요.
        TeamMonthResponse response = teamService.teamMonth(LoginSession.getUserId(httpRequest), yearMonth);
        // 팀이 없으면 404(그런 것이 없어요)와 안내 문장을 돌려줘요.
        // 화면은 이 404 를 받으면 "다른 화면에서 팀을 나갔구나" 하고 내 팀을 다시 물어봐요.
        if (response == null) {
            return status(HttpStatus.NOT_FOUND, "아직 팀이 없습니다.");
        }
        // 3단계. 200(잘 됐어요)과 함께 한 달 치를 돌려줘요.
        return ResponseEntity.ok(response);
    }

    // ------------------------------------------------------------------------------
    // status: 상태 코드와 안내 문장으로 응답 만들기 (이 파일 안에서만 쓰는 도우미)
    // ------------------------------------------------------------------------------
    // [하는 일] 상태 코드와 문장 하나를 응답 상자(ResponseEntity)에 담아 줘요.
    // [언제 불리나요] 위의 create, join, leave, calendar 가 "안 됐어요"를 알릴 때 불러요.
    // [받는 것] status = 상태 코드 (예: HttpStatus.BAD_REQUEST 는 400), message = 안내 문장
    // [돌려주는 것] 그 상태 코드에 {"message":"..."} 모양의 내용이 담긴 응답이에요.
    //   화면은 이 message 를 그대로 사용자에게 보여 줘요.
    // 같은 모양의 긴 줄을 여러 번 쓰지 않으려고 따로 빼 둔 거예요.
    private ResponseEntity<MessageResponse> status(HttpStatus status, String message) {
        // 상태 코드를 정하고(status), 문장을 MessageResponse 양식에 담아 내용으로 넣어요(body).
        return ResponseEntity.status(status).body(new MessageResponse(message));
    }

}

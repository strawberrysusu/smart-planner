// ====================================================================================
// 이 파일 한눈에 보기: SettingsController.java
// ====================================================================================
// [한마디로]
// 설정 화면에서 보낸 요청을 받는 곳이에요. 컨트롤러(Controller)는 식당의 주문 받는 직원 같은 거예요.
// 손님(브라우저)이 낸 주문서(요청)를 받아서 모자란 칸이 없는지 먼저 살피고, 주방(SettingsService)에
// 일을 넘긴 다음, 결과를 영수증(응답)으로 만들어 손님에게 내줘요.
//
// [왜 필요한가요]
// 이 파일이 없으면 설정 화면의 저장 버튼이 눌려도 받아 주는 주소가 없어요. 닉네임, 비밀번호, 상황,
// 쓰는 방식, 이메일 알림을 바꾸는 요청이 모두 서버에 닿지 못해요.
// 문지기가 로그인을 확인하고 요청에 회원 번호를 적어 둬요. 이 번호로만 설정을 바꿔요.
// 예를 들어 7번 회원이 닉네임을 저장할 때 요청 본문에 9번이라고 적어도 9번 회원의 정보는 바뀌지 않아요.
//
// [사이트에서 언제 실행되나요]
// 메뉴 > 설정 화면(frontend/src/SettingsPage.tsx)에서 실행돼요.
// - 화면을 처음 열 때: GET /api/settings 로 필요한 값을 한 번에 받아 가요. (settings 메서드)
// - 닉네임, 비밀번호, 상황을 저장할 때와 쓰는 방식, 이메일 알림을 고를 때: 각각 PUT 요청이 와요.
// 라벨(달력에 붙이는 이름표) 관리는 이 파일이 아니라 label 폴더의 LabelController 가 따로 받아요.
//
// [앞뒤로 이어지는 파일]
// SettingsPage.tsx(화면) → 문지기 → 이 파일(주문 받는 직원)
//   → SettingsService(주방, 실제로 DB 를 고쳐요)
//   → LabelService, SurveyService, TeamService, ReminderMailer(화면에 보낼 값을 모을 때 물어봐요)
//   → AttemptLimiter(비밀번호를 너무 여러 번 틀리는 것을 세는 메모장)
//   → PersistentLoginService(로그인을 유지하던 기기에서 비밀번호를 바꾼 뒤 쿠키를 지워요)
// 받는 요청과 돌려주는 응답의 모양은 같은 폴더의 SettingsResponses.java 에 있어요.
//
// [이 파일에 나오는 낯선 말]
// - 요청(request) / 응답(response): 브라우저가 서버에 보내는 "이거 해 주세요"와 서버가 돌려주는 답이에요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 400 은 보낸 내용이 잘못됐다는 뜻이고,
//   409 는 이미 있는 것과 부딪혀요, 429 는 너무 자주 시도했어요, 204 는 잘 됐고 돌려줄 내용은 없어요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - BCrypt: 비밀번호를 해시(원래 값으로 되돌릴 수 없게 바꾼 값)로 바꾸고 비교하는 방법이에요.
//   일부러 느리게 만들어져 있어요.
// - 라벨: 달력의 날짜에 붙이는 이름표예요. (예: 수업, 시험, 휴일)
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/settings 폴더(패키지)에 속해요.
// 설정 화면과 관련된 서버 코드(주문 받는 직원, 주방, 양식)를 모아 둔 폴더예요.
package com.planner.settings;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock, Duration: "지금 몇 시인지" 알려 주는 시계와, "15분" 같은 시간의 길이 (자바 기본 도구)
// - DataIntegrityViolationException: DB 가 "저장하는 약속에 어긋난다"고 거절했을 때 던지는 예외
// - ResponseEntity, HttpStatus: 상태 코드와 내용을 함께 담는 응답 상자와, 번호에 이름을 붙여 둔 목록
// - @GetMapping, @PutMapping, @RequestBody 등: 스프링의 이름표들 (아래 클래스와 메서드에서 풀어요)
// - SettingsResponses.*: 요청과 응답의 양식(record)들. 같은 폴더의 SettingsResponses.java 에 있어요
// - SettingsService.*: 주방이 일의 결과를 알려 줄 때 쓰는 결과 양식과 종류(enum)들이에요
// - LoginSession, SignupValidator: 요청에서 회원 번호 꺼내기, 닉네임과 비밀번호 규칙 검사
// - AttemptLimiter, TooManyAttempts: 시도 횟수 세기와, 너무 많을 때 돌려줄 429 응답 만들기
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
// 아래 스프링 이름표(@GetMapping 등)는 모두 "요청을 어떻게 받을지" 알려 주는 표시예요.
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.PersistentLoginService;
import com.planner.auth.MessageResponse;
import com.planner.auth.SignupValidator;
import com.planner.auth.UserResponse;
import com.planner.common.AttemptLimiter;
import com.planner.common.TooManyAttempts;
import com.planner.label.Label;
import com.planner.label.LabelService;
import com.planner.notification.ReminderMailer;
// 같은 폴더의 양식과 결과 상자들이에요.
import com.planner.settings.SettingsResponses.EmailNotifyRequest;
import com.planner.settings.SettingsResponses.EmailNotifyResponse;
import com.planner.settings.SettingsResponses.NicknameRequest;
import com.planner.settings.SettingsResponses.Option;
import com.planner.settings.SettingsResponses.PasswordRequest;
import com.planner.settings.SettingsResponses.SettingsResponse;
import com.planner.settings.SettingsResponses.SituationRequest;
import com.planner.settings.SettingsResponses.SituationResponse;
import com.planner.settings.SettingsResponses.UseTypeRequest;
import com.planner.settings.SettingsService.PasswordChange;
import com.planner.settings.SettingsService.PasswordResult;
import com.planner.settings.SettingsService.SituationChange;
import com.planner.survey.SurveyService;
import com.planner.team.TeamService;
import com.planner.user.Situation;
import com.planner.user.UseType;
import com.planner.user.User;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletResponse;

// @RestController: "이 클래스는 요청을 받아서 JSON(데이터를 글자로 적는 양식) 으로 답하는 창구"라는
// 이름표예요. 스프링이 켜질 때 이 클래스의 객체를 하나 만들어 창구로 등록해 둬요.
// @RequestMapping("/api/settings"): 이 클래스의 모든 주소가 /api/settings 로 시작한다는 뜻이에요.
// 아래 메서드의 /nickname, /password 같은 주소는 이 뒤에 붙어서 /api/settings/nickname 이 돼요.
@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    // 지금 비밀번호 확인: 한 회원당 15분에 5번까지 (서버 메모리에만 기록, AttemptLimiter 참고)
    // (문법) static final 은 "객체 없이 쓰는, 바뀌지 않는 값"이에요. 테스트도 이 숫자를 가져다 써요.
    static final int PASSWORD_CHECK_LIMIT = 5;

    // 아래 필드들은 이 직원이 일하는 데 필요한 도구들이에요. 스프링이 생성자를 통해 넣어 줘요.
    // 주방: 닉네임, 비밀번호, 상황 같은 것을 실제로 고쳐요.
    private final SettingsService settingsService;
    // 로그인 유지용 쿠키(브라우저에 저장한 작은 쪽지)를 지우는 답을 만들 때 써요.
    private final PersistentLoginService devices;
    // 라벨 목록을 가져올 때 써요. (설정 화면에 내 라벨이 같이 보여요.)
    private final LabelService labelService;
    // 고를 수 있는 상황의 목록을 가져올 때 써요. (설문 화면과 같은 목록이에요.)
    private final SurveyService surveyService;
    // 서버가 지금 메일을 보낼 수 있는 상태인지 물어볼 때 써요.
    private final ReminderMailer reminderMailer;
    // 내가 들어가 있는 팀의 이름을 물어볼 때 써요.
    private final TeamService teamService;
    // 지금 비밀번호 확인을 몇 번 시도했는지 세는 메모장이에요. 아래 생성자에서 직접 만들어요.
    private final AttemptLimiter passwordChecks;

    // 생성자: 스프링이 서버를 켤 때 한 번 불러요. 필요한 도구를 받아서 위의 칸에 넣어 둬요.
    // 이것이 스프링의 "주입(생성자 주입)"이에요. 우리가 new 로 만들지 않아도 스프링이 넣어 줘요.
    // 시계(Clock)는 메모장이 "15분이 지났는지" 잴 때 쓰려고 받아요.
    public SettingsController(SettingsService settingsService, LabelService labelService, SurveyService surveyService,
            ReminderMailer reminderMailer, TeamService teamService, Clock clock, PersistentLoginService devices) {
        // (문법) this.settingsService 는 "이 객체의 settingsService 칸", 오른쪽은 방금 받은 값이에요.
        this.settingsService = settingsService;
        this.devices = devices;
        this.labelService = labelService;
        this.surveyService = surveyService;
        // 아래 두 줄도 같은 방식으로 받은 도구를 칸에 넣어 둬요.
        this.reminderMailer = reminderMailer;
        this.teamService = teamService;
        // 비밀번호용 메모장을 새로 만들어요. "5번까지, 15분 안에"라는 규칙을 넣어요.
        this.passwordChecks = new AttemptLimiter(clock, PASSWORD_CHECK_LIMIT, Duration.ofMinutes(15));
    }

    // ------------------------------------------------------------------------------
    // settings: 설정 화면에 필요한 값을 한 번에 돌려주기
    // ------------------------------------------------------------------------------
    // [하는 일] 설정 화면을 그리는 데 필요한 값(내 정보, 알림 상태, 상황 목록, 라벨 등)을 모아서 줘요.
    // [언제 불리나요] 설정 화면이 열릴 때 GET /api/settings 요청이 오면 실행돼요.
    // [받는 것] httpRequest = 문지기가 로그인한 회원을 확인해 둔 요청이에요.
    // [돌려주는 것] 화면이 한 번에 쓸 값을 담은 SettingsResponse 하나 (200)
    //
    // 설정 화면에 필요한 것을 한 번에
    // @GetMapping: 주소 뒤에 아무것도 없는 GET 요청(/api/settings)을 이 메서드가 맡는다는 이름표예요.
    @GetMapping
    public SettingsResponse settings(HttpServletRequest httpRequest) {
        // 요청에 붙은 로그인 정보에서 회원 번호를 꺼내고, 그 회원의 줄(정보)을 DB에서 읽어요.
        Long userId = LoginSession.getUserId(httpRequest);
        User user = settingsService.findUser(userId);

        // 고를 수 있는 "쓰는 방식"(혼자 / 팀) 목록을 만들어요.
        // (문법) for (UseType useType : UseType.values()) 는 enum 에 있는 값을 하나씩 꺼내며 반복해요.
        // 각 값을 영어 이름(저장할 때 보내는 값)과 한국어 이름(화면에 보이는 값) 한 쌍으로 담아요.
        List<Option> useTypes = new ArrayList<>();
        for (UseType useType : UseType.values()) {
            useTypes.add(new Option(useType.name(), useType.getKoreanName()));
        }
        return new SettingsResponse(UserResponse.from(user), user.zone().getId(), user.isEmailNotify(),
                reminderMailer.isAvailable(), surveyService.situationOptions(), useTypes, labelService.list(userId),
                labelService.other(userId), Label.MAX_PER_USER, Label.NAME_MAX, teamService.teamNameOf(userId));
    }

    // ------------------------------------------------------------------------------
    // nickname: 닉네임 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 새 닉네임이 규칙에 맞는지 보고, 맞으면 주방에 바꿔 달라고 해요.
    // [언제 불리나요] 설정 화면에서 닉네임 저장을 누르면 PUT /api/settings/nickname 요청이 와요.
    // [받는 것] request = 새 닉네임이 든 주문서, httpRequest = 로그인한 사람을 확인한 요청
    // [돌려주는 것] 잘 됐을 때 바뀐 회원 정보(200) / 규칙에 안 맞으면 400 과 이유 문장
    //
    // 닉네임 바꾸기. 규칙은 가입할 때와 같다
    // @PutMapping("/nickname"): 주소가 /api/settings/nickname 인 PUT("고쳐 주세요") 요청을 맡아요.
    // @RequestBody: 요청에 실려 온 JSON 을 NicknameRequest 라는 자바 객체로 바꿔서 넣어 달라는 표시예요.
    // ResponseEntity<?>에서 ?는 답의 내용이 달라질 수 있다는 뜻이에요. 성공하면 회원 정보,
    // 실패하면 안내 문장이 들어요. 예를 들어 "  나비  "는 앞뒤 빈칸을 뗀 "나비"로 저장돼요.
    @PutMapping("/nickname")
    public ResponseEntity<?> nickname(@RequestBody NicknameRequest request, HttpServletRequest httpRequest) {
        // 가입할 때 쓰는 규칙 검사기(SignupValidator)에게 닉네임이 괜찮은지 물어봐요.
        // 괜찮으면 null, 문제가 있으면 이유 문장이 돌아와요. 요청이 비어 있으면 null 을 넘겨요.
        // (문법) 조건 ? 값1 : 값2 는 "조건이 맞으면 값1, 아니면 값2"예요.
        String error = SignupValidator.nicknameError(request == null ? null : request.nickname());
        // 이유 문장이 있으면 400(보낸 내용이 잘못됐다는 응답 번호)으로 돌려보내고 여기서 끝내요.
        if (error != null) {
            return message(HttpStatus.BAD_REQUEST, error);
        }
        // 규칙을 통과했으니 주방에 바꿔 달라고 해요. 앞뒤 빈칸은 trim() 으로 잘라서 넘겨요.
        User user = settingsService.changeNickname(LoginSession.getUserId(httpRequest), request.nickname().trim());
        // 바뀐 회원 정보를 200(잘 됐어요)과 함께 돌려줘요.
        return ResponseEntity.ok(UserResponse.from(user));
    }

    // ------------------------------------------------------------------------------
    // password: 비밀번호 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 지금 비밀번호가 맞는지 확인한 뒤 새 비밀번호로 바꿔요.
    //   확인은 한 회원당 15분에 5번까지만 해 줘요.
    // [언제 불리나요] 설정 화면에서 비밀번호 바꾸기를 누르면 PUT /api/settings/password 요청이 와요.
    // [받는 것] request = 지금 비밀번호와 새 비밀번호가 든 주문서, httpRequest = 지금 온 요청
    //   response = 브라우저로 돌아갈 응답이에요. 필요한 경우 로그인 유지 쿠키를 지우라고 적어요.
    // [돌려주는 것]
    //   잘 됐을 때 204(돌려줄 내용 없음) / 빈칸이나 규칙 위반, 지금 비밀번호 틀림은 400
    //   그사이 다른 곳에서 바뀌었으면 409 / 너무 여러 번 틀렸으면 429
    // [예로 따라가 보기] 지금 비밀번호를 잘못 넣고 6번째 시도를 했다면
    //   1) 1~5번째까지는 센 다음 비교하고 400 "맞지 않습니다"를 받아요.
    //   2) 6번째는 비밀번호를 비교하기도 전에 429 와 "N분 뒤에 다시 시도해 주세요"를 받아요.
    //
    // 지금 비밀번호를 한 번 더 확인해요. 자리를 비운 사이에 누군가 바꾸는 걸 막으려는 거예요.
    // (독립 리뷰 D11에서는 로그인한 PC에서 지금 비밀번호를 끝없이 시도할 수 있었어요.)
    @PutMapping("/password")
    public ResponseEntity<?> password(@RequestBody PasswordRequest request, HttpServletRequest httpRequest,
            HttpServletResponse response) {
        // 1단계. 지금 비밀번호 칸이 비어 있으면 바로 400 으로 돌려보내요.
        // (문법) || 는 "또는"이에요. 셋 중 하나라도 맞으면 전체가 맞아요. 앞에서부터 차례로 보다가
        // 맞는 것이 나오면 멈추기 때문에, request 가 null 이어도 뒤의 줄에서 고장 나지 않아요.
        if (request == null || request.currentPassword() == null || request.currentPassword().isEmpty()) {
            return message(HttpStatus.BAD_REQUEST, "지금 비밀번호를 입력해 주세요.");
        }
        // 2단계. 새 비밀번호가 가입 때와 같은 규칙을 지키는지 봐요. 문제가 있으면 이유와 함께 400.
        String error = SignupValidator.passwordError(request.newPassword());
        if (error != null) {
            return message(HttpStatus.BAD_REQUEST, error);
        }
        // 3단계. 확인된 회원 번호를 문자열로 바꿔요. 같은 사람의 시도 횟수를 같이 세는 기준이에요.
        Long userId = LoginSession.getUserId(httpRequest);
        String key = String.valueOf(userId);
        // 시간이 걸리는 BCrypt 비교 전에 세요. 같은 순간에 들어온 요청들도 먼저 횟수 제한을 거쳐요.
        // checkAndCount 는 막혀 있으면 남은 시간을, 아니면 이번 시도를 세고 null 을 돌려줘요.
        Duration wait = passwordChecks.checkAndCount(key);
        if (wait != null) {
            // 막혀 있어요. 비밀번호는 비교하지 않고 429 와 기다릴 시간을 알려 주는 응답을 돌려줘요.
            return TooManyAttempts.answer(wait, "지금 비밀번호를 너무 여러 번 틀렸습니다.");
        }
        // 4단계. 이 요청이 '이 기기에서 로그인 유지'를 켠 로그인인지 구분해요.
        // getSession(false)는 세션이 없어도 새로 만들지 않아요. 기기 인증으로 들어오면 세션이 없을 수도 있어요.
        // principal은 문지기가 확인한 로그인 정보예요. 기기 열쇠를 변환한 값(deviceHash)이 있으면
        // remembered가 true예요. 비밀번호를 바꾸면 DB의 로그인 판 번호가 1 올라가서 예전 판 번호로는
        // 다음 요청의 로그인 검사를 통과할 수 없어요. 지금 바꾸는 기기를 어떻게 할지는 아래에서 나뉘어요.
        HttpSession session = httpRequest.getSession(false);
        boolean remembered = LoginSession.principal(httpRequest).deviceHash() != null;
        PasswordResult result;
        if (remembered) {
            // 5단계 A. 로그인을 유지하던 기기라면 성공할 때 이 기기에서도 다시 로그인하게 해요.
            // 다른 탭에서 이미 로그아웃하거나 계정을 바꿨을 수 있어요. 옛 인증을 새 번호로 살려 두지 않아요.
            // DB 저장 후에는 세션에 새 값을 적지 않아요. 그사이에 다른 요청이 세션을 끝냈을 수도 있어요.
            result = settingsService.tryChangePassword(userId, request.currentPassword(), request.newPassword());
            if (result.outcome() == PasswordChange.CHANGED) {
                // 세션이 있으면 끝내고 null을 건네 브라우저에도 기기 쿠키를 지우라고 알려요.
                LoginSession.end(session);
                devices.writeCookie(httpRequest, response, null);
            }
        } else {
            // 5단계 B. 일반 로그인이라면 지금 쓰는 세션은 유지해요. 예를 들어 현재 판이 3이면
            // '곧 4로 바뀔 수 있다'고 먼저 적어요. DB가 4가 된 직후 세션이 아직 3일 때 다른 탭에서
            // 요청해도 LoginCheckInterceptor가 이 임시 번호까지 확인하므로 로그인 상태가 이어져요.
            session.setAttribute(LoginSession.PENDING_VERSION, LoginSession.getSessionVersion(session) + 1);
            try {
                result = settingsService.tryChangePassword(userId, request.currentPassword(), request.newPassword());
                if (result.outcome() == PasswordChange.CHANGED) {
                    // 실제로 성공했을 때만 DB가 돌려준 새 판 번호를 확정해요.
                    session.setAttribute(LoginSession.SESSION_VERSION, result.sessionVersion());
                }
            } finally {
                // finally 안의 코드는 성공·실패와 관계없이 실행돼요. 임시 번호를 남겨 두면
                // 나중에 다른 기기에서 바꾼 비밀번호까지 여기서 바꾼 것처럼 보일 수 있어요.
                session.removeAttribute(LoginSession.PENDING_VERSION);
            }
        }
        // 6단계. 결과에 따라 답해요. 먼저 지금 비밀번호가 틀렸을 때예요.
        if (result.outcome() == PasswordChange.WRONG_PASSWORD) {
            // 화면은 401을 '로그인이 풀렸다'로 이해해요. 지금 비밀번호를 잘못 입력한 경우는 400이에요.
            return message(HttpStatus.BAD_REQUEST, "지금 비밀번호가 맞지 않습니다.");
        }
        // 지금 비밀번호가 맞았으므로 이 회원의 확인 횟수를 지워요.
        passwordChecks.forget(key);
        // 확인한 뒤 바꾸기 전에 다른 곳에서 먼저 바꿨으면 409(이미 있는 것과 부딪힘)로 알려요.
        if (result.outcome() == PasswordChange.CHANGED_ELSEWHERE) {
            return message(HttpStatus.CONFLICT, "그사이 다른 곳에서 비밀번호가 바뀌어서 바꾸지 않았습니다. 바뀐 비밀번호로 다시 해 주세요.");
        }
        // 일반 로그인에서만 세션 번호표를 새것으로 바꿔요. 위의 로그인 판 번호는 계정 기준이고,
        // 여기서 바꾸는 ID는 브라우저가 이 세션을 찾아올 때 쓰는 번호예요.
        if (!remembered) httpRequest.changeSessionId();
        // 잘 됐어요. 돌려줄 내용이 없으니 204 로 끝내요.
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------------------
    // situation: 내 상황 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 고른 상황(예: 대학생)으로 바꾸고, 원하면 그 상황의 기본 라벨도 내 라벨에 더해요.
    // [언제 불리나요] 설정 화면에서 상황 저장을 누르면 PUT /api/settings/situation 요청이 와요.
    // [받는 것] request = 고른 상황과 "기본 라벨도 더할지" 여부가 든 주문서
    // [돌려주는 것] 바뀐 회원 정보와 더한 라벨 수 등(200) / 상황을 안 골랐으면 400 /
    //   DB가 기본 라벨을 추가할 때 이름 중복으로 거절하면 409예요.
    //
    // 상황 바꾸기
    @PutMapping("/situation")
    public ResponseEntity<?> situation(@RequestBody SituationRequest request, HttpServletRequest httpRequest) {
        // 받은 글자(예: "STUDENT")를 상황 종류(enum)로 바꿔요. 맞는 것이 없으면 null 이에요.
        Situation situation = request == null ? null : Situation.find(request.situation());
        if (situation == null) {
            return message(HttpStatus.BAD_REQUEST, "상황을 골라 주세요.");
        }
        // "기본 라벨도 더하기" 칸이 true 일 때만 더해요. 비었거나 false 면 더하지 않아요.
        boolean addPresets = Boolean.TRUE.equals(request.addPresetLabels());
        SituationChange change;
        // 주방에 상황을 바꿔 달라고 해요. DB 가 약속 위반으로 거절하면 아래 catch 에서 받아요.
        try {
            change = settingsService.changeSituation(LoginSession.getUserId(httpRequest), situation, addPresets);
        } catch (DataIntegrityViolationException e) {
            // DB가 두 이름을 같다고 판단하면 상황 변경도 함께 취소돼요. 예전에는 서버 오류(500)로
            // 보이던 경우예요(독립 리뷰 B6·E4). 이제 기본 라벨 추가를 끄고 다시 시도하는 방법을 알려 줘요.
            return message(HttpStatus.CONFLICT,
                    "기본 라벨 중에 이미 있는 라벨과 같은 이름이 있어서 바꾸지 못했습니다. '기본 라벨도 더하기'를 끄고 다시 해 주세요.");
        }
        // 바뀐 회원 정보, 새로 더한 라벨 수, 개수 제한 때문에 못 더한 수를 담아서 돌려줘요.
        return ResponseEntity.ok(new SituationResponse(UserResponse.from(change.user()), change.addedLabels(),
                change.skippedForLimit()));
    }

    // ------------------------------------------------------------------------------
    // useType: 쓰는 방식(혼자 / 팀) 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 혼자 쓰기와 팀으로 쓰기 중 고른 것으로 바꿔요.
    // [언제 불리나요] 설정 화면에서 쓰는 방식을 고르면 PUT /api/settings/use-type 요청이 와요.
    // [받는 것] request = 고른 쓰는 방식의 영어 이름이 든 주문서
    // [돌려주는 것] 바뀐 회원 정보(200) / 못 알아듣는 값이면 400
    //
    // 쓰는 방식(혼자 / 팀) 바꾸기
    @PutMapping("/use-type")
    public ResponseEntity<?> useType(@RequestBody UseTypeRequest request, HttpServletRequest httpRequest) {
        // 위의 situation 과 같은 방식으로, 받은 글자를 쓰는 방식 종류(enum)로 바꿔요. 없으면 400.
        UseType useType = request == null ? null : UseType.find(request.useType());
        if (useType == null) {
            return message(HttpStatus.BAD_REQUEST, "쓰는 방식을 골라 주세요.");
        }
        User user = settingsService.changeUseType(LoginSession.getUserId(httpRequest), useType);
        return ResponseEntity.ok(UserResponse.from(user));
    }

    public record Timezone(String timezone) {}

    @PutMapping("/timezone")
    public ResponseEntity<?> timezone(@RequestBody Timezone request, HttpServletRequest httpRequest) {
        String zone = request.timezone();
        if (zone == null || zone.length() > 64 || !java.util.Set.of("Asia/Seoul", "Asia/Tokyo",
                "America/New_York", "America/Los_Angeles", "Europe/London").contains(zone)) {
            throw new com.planner.common.InvalidField("timezone", "올바른 시간대를 선택해 주세요.");
        }
        settingsService.changeTimezone(LoginSession.getUserId(httpRequest), zone);
        return ResponseEntity.ok(request);
    }

    // ------------------------------------------------------------------------------
    // emailNotify: 이메일 알림 켜기 / 끄기
    // ------------------------------------------------------------------------------
    // [하는 일] 이메일 알림을 켜거나 꺼요.
    // [언제 불리나요] 설정 화면에서 이메일 알림을 누르면 PUT /api/settings/email-notify 요청이 와요.
    // [받는 것] request = 켜기(true) 또는 끄기(false)가 든 주문서
    // [돌려주는 것] 바뀐 알림 상태와 "서버가 지금 메일을 보낼 수 있는지"(200) / 값이 없으면 400
    //
    // 이메일을 받고 싶은지와 서버가 보낼 수 있는지는 달라요. 서버에 메일 설정이 없어도
    // 회원이 켜 둔 값은 저장돼요. 나중에 메일 설정이 갖춰지면 새 알림부터 보낼 수 있어요.
    @PutMapping("/email-notify")
    public ResponseEntity<?> emailNotify(@RequestBody EmailNotifyRequest request, HttpServletRequest httpRequest) {
        // 켜기도 끄기도 아닌 빈 값이 오면 400 으로 돌려보내요.
        if (request == null || request.on() == null) {
            return message(HttpStatus.BAD_REQUEST, "켜기 또는 끄기를 골라 주세요.");
        }
        User user = settingsService.changeEmailNotify(LoginSession.getUserId(httpRequest), request.on());
        // 화면이 "메일을 보낼 수 없는 상태" 안내를 띄울 수 있게 mailAvailable 도 함께 돌려줘요.
        return ResponseEntity.ok(new EmailNotifyResponse(user.isEmailNotify(), reminderMailer.isAvailable()));
    }

    // 위 메서드들이 400, 409 같은 응답을 만들 때 같이 쓰는 도우미예요.
    // 상태 번호와 안내 문장을 받아서 {"message":"안내 문장"} 모양의 응답 상자로 만들어 줘요.
    // (문법) private 은 "이 클래스 안에서만 쓴다"는 표시예요.
    private ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}

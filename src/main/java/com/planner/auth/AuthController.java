// ====================================================================================
// 이 파일 한눈에 보기: AuthController.java
// ====================================================================================
// [한마디로]
// 가입, 로그인, 내 정보, 로그아웃, "아직 쓰고 있어요" 알리기 요청을 받는 곳이에요.
// 컨트롤러(Controller)는 식당의 주문 받는 직원 같은 거예요. 손님(브라우저)의 주문서(요청)를
// 받아서 주방(AuthService)에 넘기고, 결과를 보고 손님에게 줄 답(응답)을 정해요.
//
// [왜 필요한가요]
// 이 파일이 없으면 사이트에 가입도 로그인도 할 수 없어요. 로그인하면 서버가 "이 번호표를 든
// 사람은 몇 번 회원"이라고 기억해 두는데(세션), 그 번호표를 내주고 거두는 곳이 여기예요.
// "이 기기에서 로그인 유지"를 고르면 브라우저를 닫아도 로그인이 남게 하는 쪽지(쿠키)도 여기서
// 내주고 거둬요.
//
// [사이트에서 언제 실행되나요]
// 주소는 전부 /api/auth 로 시작해요. 화면 코드(frontend/src)에서 확인했어요.
// - 가입 화면에서 가입을 요청할 때: POST /api/auth/signup (SignupForm.tsx)
// - 로그인 화면에서 로그인할 때: POST /api/auth/login (LoginForm.tsx, api.ts 의 login)
//   로그인 화면의 "로그인 유지" 체크 값이 rememberMe 로 같이 와요.
// - 화면이 열릴 때 "지금 누구로 로그인돼 있지?" 하고 물을 때: GET /api/auth/me (api.ts)
// - 이 기기의 할 일과 고정 메모를 읽고 쓸 키를 받을 때: GET /api/auth/local-key
// - 로그아웃할 때: POST /api/auth/logout (App.tsx)
// - 글을 쓰는 동안 몇 분에 한 번: GET /api/auth/alive (api.ts 의 noteUserActivity)
// Google 로 로그인하는 길은 GoogleAuthController.java 가 따로 맡아요.
//
// [앞뒤로 이어지는 파일]
// 브라우저 → 문지기들(config 폴더) → 이 파일 → AuthService(실제 일) / SignupValidator(가입 값 검사)
// / LoginAttemptLimiter(로그인 시도 횟수 세기) / SessionIssuer(로그인 번호표 내주기)
// / PersistentLoginService(로그인 유지 쪽지) / LoginSession(번호표에 적는 칸 이름)
//
// [이 파일에 나오는 낯선 말]
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 200 잘 됐어요 / 201 새로 만들었어요 /
//   204 잘 됐고 돌려줄 내용은 없어요 / 400 보낸 내용이 잘못됐어요 / 401 로그인이 필요해요 /
//   409 이미 있는 것과 부딪혀요 / 429 너무 자주 시도했어요 / 500 서버 안에서 고장이 났어요
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
// - 로그인 유지(기기 쪽지): 브라우저를 닫거나 30분이 지나도 로그인이 남게 하려고, 기기에 따로
//   남겨 두는 쪽지예요. 서버는 쪽지 내용을 해시로 바꿔 장부(DB)에 적어 두고 비교해요.
// - 해시(hash): 원래 값으로 되돌릴 수 없게 바꾼 값이에요. 비밀번호를 이렇게 바꿔서 저장해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입, 로그인, 로그아웃에 관한 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock, Duration: 지금 시각을 알려 주는 시계, "30분" 같은 시간의 길이를 담는 자바 기본 도구
// - Value: 설정 파일의 값을 이 자리에 넣어 달라는 이름표(@Value)
// - DataIntegrityViolationException: DB 의 "겹칠 수 없음" 같은 약속에 걸렸을 때 나는 예외
// - HttpStatus, ResponseEntity: 200, 400 같은 번호에 이름을 붙인 목록 / 상태 코드와 내용을 함께 담는 응답 상자
// - TooManyAttempts: 429(너무 자주 시도함) 답을 만들어 주는 도구 (common 폴더)
// - User: 회원 한 명(장부의 한 줄)
// - HttpServletRequest, HttpServletResponse: 요청 하나, 그리고 그 요청에 돌려줄 답
// 자바에 들어 있는 기본 도구예요.
import java.time.Clock;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Autowired;
// 스프링이 만들어 둔 도구예요. 설정 값 넣기, DB 예외, 응답 번호와 응답 상자예요.
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
// 주소와 요청을 이어 주는 이름표들이에요.
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// 아래부터는 우리 프로젝트 안의 파일이에요.
import com.planner.common.TooManyAttempts;
import com.planner.user.User;

// 요청과 응답을 다루는 서블릿 도구예요.
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 가입, 로그인, 내 정보, 로그아웃 요청을 받는 곳이에요. 주소는 전부 /api/auth 로 시작해요.
//
// @RestController: "이 클래스는 요청을 받아서 JSON 으로 답하는 창구"라는 이름표예요.
// 스프링이 서버를 켤 때 이 클래스의 객체를 하나 만들어 창구로 등록해 둬요.
// @RequestMapping("/api/auth"): 이 클래스 안의 모든 주소 앞에 /api/auth 가 붙는다는 뜻이에요.
// 아래 @PostMapping("/signup") 의 진짜 주소는 /api/auth/signup 이에요.
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    // 가입과 로그인의 실제 일을 하는 주방이에요.
    private final AuthService authService;
    // 로그인을 몇 번 시도했는지 세는 곳이에요. 너무 많이 시도하면 막아요.
    private final LoginAttemptLimiter loginAttemptLimiter;
    // 지금 시각을 알려 주는 시계예요.
    private final Clock clock;
    // "이 기기에서 로그인 유지" 쪽지를 만들고, 확인하고, 거두는 곳이에요.
    private final PersistentLoginService devices;
    // 사람이 아무것도 하지 않아도 로그인이 남아 있는 시간이에요. (server.servlet.session.timeout 설정, 30분)
    private final Duration idleLimit;
    private final SignupVerificationService signupVerifications;
    private final EmailDomainVerifier emailDomains;

    public AuthController(AuthService authService, LoginAttemptLimiter loginAttemptLimiter, Clock clock,
            @Value("${server.servlet.session.timeout:30m}") Duration idleLimit, PersistentLoginService devices,
            SignupVerificationService signupVerifications) {
        this(authService, loginAttemptLimiter, clock, idleLimit, devices, signupVerifications, EmailDomainVerifier.disabled());
    }

    @Autowired
    public AuthController(AuthService authService, LoginAttemptLimiter loginAttemptLimiter, Clock clock,
            @Value("${server.servlet.session.timeout:30m}") Duration idleLimit, PersistentLoginService devices,
            SignupVerificationService signupVerifications, EmailDomainVerifier emailDomains) {
        // 받은 것들을 위의 칸에 하나씩 넣어 둬요. (문법) this.x 는 "이 객체의 x 칸"이에요.
        this.authService = authService;
        this.loginAttemptLimiter = loginAttemptLimiter;
        // 시계, 로그인 유지 도구, 30분이라는 값도 나중에 쓰려고 칸에 넣어 둬요.
        this.clock = clock;
        this.devices = devices;
        this.idleLimit = idleLimit;
        this.signupVerifications = signupVerifications;
        this.emailDomains = emailDomains;
    }

    // ------------------------------------------------------------------------------
    // alive: "아직 쓰고 있어요" 알리기
    // ------------------------------------------------------------------------------
    // [하는 일] 하는 일은 없고, 30분이 몇 초인지만 알려 줘요.
    // [언제 불리나요] 화면은 사람이 글을 쓰는 동안 몇 분에 한 번 GET /api/auth/alive 를 불러요
    //   (frontend/src/api.ts 의 noteUserActivity).
    //   면접 답처럼 긴 글은 쓰는 동안 서버에 요청이 하나도 가지 않아서, 30분 로그아웃이
    //   쓰는 도중에 와 버렸어요 (Codex 3차 1번).
    // [받는 것] 없어요.
    // [돌려주는 것] 30분을 초로 바꾼 값. 화면은 이 값의 3분의 1(최대 5분)마다 한 번만 불러요.
    //
    // 이 메서드가 하는 일은 없어요. 문지기 2가 다른 요청과 똑같이 로그인과 30분을 검사하고,
    // 사람이 한 요청이라 "마지막으로 한 시각"을 지금으로 바꿔요(문지기 4, LoginActivityInterceptor).
    // 그래서 이 요청만 보내도 30분 시계가 다시 처음부터 세어져요.
    //
    // @GetMapping("/alive"): GET 요청(보여 주세요) 중 주소가 /api/auth/alive 인 것을 맡는다는 이름표예요.
    @GetMapping("/alive")
    public AliveResponse alive() {
        // idleLimit 은 Duration(시간의 길이)이에요. toSeconds() 로 초 단위 숫자로 바꿔서 답에 담아요.
        return new AliveResponse(idleLimit.toSeconds());
    }

    // alive 의 답 양식이에요. 사람이 아무것도 하지 않아도 되는 시간(초)이 한 칸 들어 있어요.
    // (문법) record 는 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
    public record AliveResponse(long idleSeconds) {
    }

    private static final String SIGNUP_DISABLED = "메일 발송이 설정되지 않아 회원가입을 사용할 수 없습니다.";
    private static final String SIGNUP_REQUESTED = "인증번호를 보내드렸어요. 10분 안에 입력해 주세요.";
    private static final String INVALID_EMAIL_DOMAIN = "이메일 도메인을 확인할 수 없습니다. 주소를 다시 확인해 주세요.";
    private static final String INVALID_CODE = "인증번호가 올바르지 않거나 만료되었습니다. 5회 실패하면 다시 요청해 주세요.";
    private static final String TOO_MANY = "요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.";

    @PostMapping("/signup")
    public ResponseEntity<?> signup(@RequestBody(required = false) SignupRequest request) {
        if (!signupVerifications.enabled()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new MessageResponse(SIGNUP_DISABLED));
        }
        // 1단계. 입력값 검사. 문제가 있으면 400 과 안내 문장을 돌려줘요.
        // 검사는 SignupValidator 가 하고, 문제가 없으면 null, 있으면 화면에 보여 줄 문장을 돌려줘요.
        String error = SignupValidator.validate(request);
        if (error != null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse(error));
        }
        String email = AuthService.normalizeEmail(request.email());
        if (!emailDomains.accepts(email)) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse(INVALID_EMAIL_DOMAIN));
        }
        if (authService.emailExists(email)) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(new MessageResponse("이미 가입된 이메일입니다."));
        }
        if (!signupVerifications.request(email, request.password(), request.nickname().trim())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(new MessageResponse(TOO_MANY));
        }
        return ResponseEntity.ok(new MessageResponse(SIGNUP_REQUESTED));
    }

    @PostMapping("/signup/verify")
    public ResponseEntity<?> verifySignup(@RequestBody(required = false) SignupVerification body) {
        if (!signupVerifications.enabled()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new MessageResponse(SIGNUP_DISABLED));
        }
        String rawEmail = body == null ? null : body.email();
        if (rawEmail == null || rawEmail.trim().length() > 100 || !SignupValidator.looksLikeEmail(rawEmail.trim())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse("이메일 형식을 확인해 주세요."));
        }
        String email = AuthService.normalizeEmail(rawEmail);
        if (body.code() == null || !body.code().matches("[0-9]{6}")) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse(INVALID_CODE));
        }
        SignupVerificationService.Pending pending = signupVerifications.verify(email, body.code());
        if (pending == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse(INVALID_CODE));
        }
        // 3단계. 저장해요. 두 사람이 같은 이메일로 동시에 가입하면 DB 의 "중복 금지" 약속에 걸리므로
        // 그때도 409 예요.
        // DB 약속에 걸린 까닭이 이메일이 아닐 수도 있으므로(예: 열 길이), 그 이메일이 정말 있는지
        // 다시 보고 있을 때만 409 로 답해요.
        // 아니면 예외를 그대로 던져요. 그러면 500 이 되고 서버 로그에 진짜 원인이 남아요.
        //
        // (문법) try { ... } catch (...) { ... } 는 "시도해 보고, 문제(예외)가 생기면 catch 쪽을 실행한다"예요.
        User user;
        try {
            user = authService.createUserWithPasswordHash(pending.email(), pending.passwordHash(), pending.nickname());
        } catch (DataIntegrityViolationException e) {
            if (authService.emailExists(email)) {
                return ResponseEntity.status(HttpStatus.CONFLICT).body(new MessageResponse("이미 가입된 이메일입니다."));
            }
            // 이메일 때문이 아니면 숨기지 않고 예외를 다시 던져요.
            throw e;
        }
        // 4단계. 성공하면 201 과 회원 정보를 돌려줘요. UserResponse 는 비밀번호를 뺀 회원 정보 양식이에요.
        return ResponseEntity.status(HttpStatus.CREATED).body(UserResponse.from(user));
    }

    record SignupVerification(String email, String code) {
        @Override public String toString() { return "SignupVerification"; }
    }

    // ------------------------------------------------------------------------------
    // login: 로그인
    // ------------------------------------------------------------------------------
    // [하는 일] 이메일과 비밀번호가 맞으면 로그인 번호표(세션)를 내줘요.
    //   "로그인 유지"를 골랐으면 기기에 남는 쪽지(쿠키)도 같이 내줘요.
    // [언제 불리나요] 주소가 /api/auth/login 인 POST 요청이 오면 실행돼요.
    // [받는 것] request = 이메일, 비밀번호, 로그인 유지 체크 값(LoginRequest)
    //   httpRequest = 요청 자체(세션과 접속 주소를 알아내는 데 써요)
    //   response = 돌려줄 답 자체(쪽지를 실어 보낼 때 써요)
    // [돌려주는 것] 잘 됐을 때 200 과 회원 정보. 안 됐을 때 400, 401(로그인이 필요해요), 429 와 안내 문장.
    // [예로 따라가 보기]
    //   이메일 "a@example.com", 비밀번호를 틀리게 넣었다면
    //   1) 빈칸은 없어서 통과해요. 2) 시도 횟수를 세어 봤더니 아직 한도 안이에요.
    //   3) AuthService 의 login 이 null 을 돌려줘요.
    //   4) 그래서 401 과 "이메일 또는 비밀번호가 올바르지 않습니다." 문장이 돌아가요.
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request, HttpServletRequest httpRequest,
            HttpServletResponse response) {
        // 이메일이나 비밀번호가 비어 있으면 400 으로 돌려보내요.
        // (문법) || 는 "또는"이에요. 하나라도 비어 있으면 전체가 맞아요. isBlank() 는 공백뿐인 글자도 빈 것으로 봐요.
        if (request == null || request.email() == null || request.email().isBlank()
                || request.password() == null || request.password().isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse("이메일과 비밀번호를 입력해 주세요."));
        }

        // 같은 이메일이나 같은 곳(IP)에서 짧은 시간에 너무 여러 번 시도했으면,
        // 비밀번호를 비교하지 않고 429 로 돌려보내요.
        // IP 는 인터넷에서 접속한 곳을 나타내는 번호예요. 운영 서버에서는 nginx 가 알려 준
        // 실제 접속 주소예요 (application-prod.properties 참고).
        String email = AuthService.normalizeEmail(request.email());
        String ip = httpRequest.getRemoteAddr();
        // checkAndCount 는 시도를 한 번 세고, 막혀 있으면 "얼마 기다려야 하는지"를, 아니면 null 을 돌려줘요.
        Duration wait = loginAttemptLimiter.checkAndCount(email, ip);
        if (wait != null) {
            return TooManyAttempts.answer(wait, "로그인 시도가 너무 많습니다.");
        }

        // 없는 이메일이든 틀린 비밀번호든 똑같은 문장으로 답해요. 어느 쪽이 틀렸는지 알려 주지 않아요.
        // 알려 주면 남이 "이 이메일은 가입돼 있구나" 하고 알아낼 수 있어서예요.
        User user = authService.login(request.email(), request.password());
        // 이메일이 없거나 비밀번호가 틀려서 null 이 돌아왔으면 401 이에요.
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(new MessageResponse("이메일 또는 비밀번호가 올바르지 않습니다."));
        }

        // 로그인에 성공했어요. 이 이메일의 실패 횟수를 지우고, 번호표(세션)를 새로 내줘요.
        loginAttemptLimiter.loginSucceeded(email, ip);
        // SessionIssuer 가 예전 세션을 버리고 새 세션을 만들어요. 남이 미리 쥐여 준 번호표로 로그인되는 일을 막아요.
        // 로그인 유지를 골랐으면(Boolean.TRUE.equals 는 값이 비어 있어도 안전하게 true/false 로 읽어요)
        // 기기 쪽지를 새로 만들고, 예전에 쓰던 쪽지는 거둬요. Google 로그인도 같은 SessionIssuer 를 써요.
        SessionIssuer.start(user, Boolean.TRUE.equals(request.rememberMe()), httpRequest, response, devices, clock);
        return ResponseEntity.ok(UserResponse.from(user));
    }

    // ------------------------------------------------------------------------------
    // me: 지금 로그인한 사람이 누구인지
    // ------------------------------------------------------------------------------
    // [하는 일] 지금 요청이 누구 것인지 알아내서, 그 회원을 장부(DB)에서 찾아 돌려줘요.
    // [언제 불리나요] 주소가 /api/auth/me 인 GET 요청이 오면 실행돼요. 화면이 열릴 때 로그인 상태를 알려고 불러요.
    //   다른 탭에서 계정이 바뀌었다는 409 를 받았을 때도 화면이 다시 맞추려고 불러요.
    // [받는 것] httpRequest = 요청 자체 (로그인 확인 문지기가 알아낸 회원 번호가 여기에 딸려 있어요)
    // [돌려주는 것] 로그인했으면 200 과 회원 정보, 아니면 401 과 "로그인이 필요합니다."
    @GetMapping("/me")
    public ResponseEntity<?> me(HttpServletRequest httpRequest) {
        // 문지기(로그인 확인)가 요청에 적어 둔 회원 번호를 꺼내요. 로그인 전이면 null 이에요.
        Long userId = LoginSession.getUserId(httpRequest);
        // 번호를 찾지 못했을 때를 대비해 user 는 먼저 비워 둬요. (문법) null 은 "비어 있음"이에요.
        User user = null;
        if (userId != null) {
            // 번호가 있으면 장부(DB)에서 그 회원을 찾아요. 없으면 null 이 돌아와요.
            user = authService.findUser(userId);
        }

        if (user == null || user.isDeletionPending()) {
            // getSession(false) 는 "세션이 없으면 새로 만들지 말고 null 을 달라"는 뜻이에요. end 가 null 도 알아서 넘겨요.
            LoginSession.end(httpRequest.getSession(false));
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new MessageResponse("로그인이 필요합니다."));
        }

        // 회원을 찾았으니 200 과 회원 정보를 돌려줘요.
        return ResponseEntity.ok(UserResponse.from(user));
    }

    // 같은 PC의 다른 탭에서 로그인한 사람이 바뀌면 WebConfig의 계정 검사에서 409로 막아요.
    // 회원 번호는 서버가 확인한 로그인 정보(principal)에서만 꺼내요. 주소에 ?userId=...를
    // 붙이거나 머리글에 남의 번호를 적어도 다른 사람의 키를 골라서 받을 수 없어요.
    @GetMapping("/local-key")
    public ResponseEntity<?> localKey(HttpServletRequest request) {
        LoginSession.Principal principal = LoginSession.principal(request);
        String key = principal == null ? null : authService.localKey(principal.userId(), principal.version());
        if (key == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new MessageResponse("로그인이 필요합니다."));
        }
        // no-store는 HTTP 캐시에 이 응답을 저장하지 말라는 뜻이에요. 공용 PC에서는 로그아웃도 꼭 해야 해요.
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new LocalKeyResponse(principal.userId(), key));
    }

    // 가입·로그인·내 정보에 쓰는 UserResponse와 분리해요. 객체를 로그에 찍어도 키 본문은 빼요.
    public record LocalKeyResponse(Long userId, String key) {
        @Override
        public String toString() {
            return "LocalKeyResponse[userId=" + userId + "]";
        }
    }

    // ------------------------------------------------------------------------------
    // logout: 로그아웃
    // ------------------------------------------------------------------------------
    // [하는 일] 세션(번호표)을 없애고, 이 기기의 "로그인 유지" 쪽지가 있으면 그것도 거둬요.
    // [언제 불리나요] 주소가 /api/auth/logout 인 POST 요청이 오면 실행돼요. 화면 App.tsx 의 로그아웃에서 불러요.
    // [받는 것] httpRequest = 요청 자체, response = 돌려줄 답 자체(쪽지를 지우라고 알릴 때 써요)
    // [돌려주는 것] 204(잘 됐고 돌려줄 내용은 없어요). 그래서 ResponseEntity<Void> 예요.
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest httpRequest, HttpServletResponse response) {
        // 이 요청의 로그인을 확인해 준 쪽지(기기)가 무엇인지 알아내요. 로그인 확인 문지기가 요청에 적어 둔 것이에요.
        // 쪽지로 로그인한 요청이 아니라 번호표만 쓴 경우에는 hash 가 null 이에요.
        // 이 쪽지는 CSRF 확인과 계정 일치 확인을 마친 뒤의 요청에서만 꺼내서 써요.
        String hash = LoginSession.principal(httpRequest).deviceHash();
        // 쪽지가 있으면 장부에서 그 쪽지를 못 쓰게 하고(revoke), 브라우저에는 쪽지를 지우라고 알려요.
        if (hash != null) {
            devices.revoke(hash);
            // 값을 null 로 주면 쪽지를 지우라는 답이 나가요. (문법) null 은 "비어 있음"이에요.
            devices.writeCookie(httpRequest, response, null);
        }
        // 세션이 있으면 없애요. 서버가 기억하던 "이 번호표는 몇 번 회원"이 지워져요.
        LoginSession.end(httpRequest.getSession(false));
        // 204 로 답해요. 돌려줄 내용은 없어요.
        return ResponseEntity.noContent().build();
    }
}

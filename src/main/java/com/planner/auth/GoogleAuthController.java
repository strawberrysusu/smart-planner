// ====================================================================================
// 이 파일 한눈에 보기: GoogleAuthController.java
// ====================================================================================
// [한마디로]
// "Google 계정으로 로그인하기"와 "내 플래너 계정에 Google 계정 연결하기" 요청을 받는 곳이에요.
// 컨트롤러(Controller)는 식당의 주문 받는 직원 같은 거예요. 손님(브라우저)의 주문서(요청)를
// 받아서 확인하고, 결과를 손님에게 줄 답(응답)으로 정해요. 이 직원은 Google 이 내준
// 신분증(credential)이 진짜인지 확인하는 일을 주로 해요.
//
// [왜 필요한가요]
// 이 파일이 없으면 사이트에서 Google 로그인 버튼이 동작하지 않아요. 이메일과 비밀번호를
// 따로 만들지 않고도 들어올 수 있게 해 주는 창구가 여기예요.
//
// [사이트에서 언제 실행되나요]
// 주소는 전부 /api/auth/google 로 시작해요. 화면 코드(frontend/src/GoogleAuth.tsx, api.ts)에서 확인했어요.
// - 로그인 화면이 열릴 때: GET /config 로 Google 로그인을 쓸 수 있는지 물어요.
// - Google 버튼을 준비할 때: POST /nonce 로 일회용 확인 글자를 받고, Google 팝업에서 계정을 고르면
//   POST /login 으로 신분증을 보내요. (로그인 화면의 로그인 유지 체크 값도 같이 가요.)
// - 설정 화면에서 Google 계정 연결하기를 누르면: GET /status 로 이미 연결됐는지 보고,
//   POST /nonce 와 POST /link 가 차례로 불려요.
//
// [앞뒤로 이어지는 파일]
// 브라우저 → 문지기들(config 폴더의 WebConfig) → 이 파일 → GoogleLoginConfig(설정 확인)
// / GoogleNonceStore(일회용 글자 보관) / GoogleCredentialVerifier(신분증 진위 확인)
// / GoogleAccountService(회원 찾기, 만들기, 연결) / SessionIssuer(로그인 번호표 내주기)
//
// [이 파일에 나오는 낯선 말]
// - 신분증(credential): Google 이 "이 사람은 이 Google 계정이에요"라고 서명해서 내준 긴 글자예요.
// - nonce: 한 번만 쓰는 확인용 무작위 글자예요. 신분증에 이 글자가 들어 있어야 통과해서,
//   예전에 쓴 신분증을 몰래 다시 내는 일을 막아요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 409 는 부딪혔다는 뜻, 503 은 서버가 지금은
//   이 일을 할 수 없다는 뜻이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입, 로그인, 로그아웃에 관한 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock, Duration: 지금 시각을 알려 주는 시계, "1분" 같은 시간의 길이를 담는 자바 기본 도구
// - HttpStatus, ResponseEntity: 200, 400 같은 번호에 이름을 붙인 목록 / 상태 코드와 내용을 담는 응답 상자
// - ExceptionHandler: "이 종류의 문제가 나면 이 메서드가 대신 답한다"는 이름표
// - HttpMessageNotReadableException: 요청에 실려 온 JSON 을 읽지 못했을 때 나는 예외
// - ResponseStatusException: 상태 코드와 안내 문장을 함께 실어 던지는 예외
// - Challenge, Purpose: GoogleNonceStore 안의 것. 일회용 확인 글자 한 건 / 로그인용인지 연결용인지
// - AttemptLimiter, TooManyAttempts: 시도 횟수를 세는 도구 / 429(너무 자주 시도함) 응답을 만드는 도구
// - AccountMatchInterceptor: 문지기 3. 화면이 믿는 회원 번호와 세션의 회원 번호를 견줘 봐요
// - User: 회원 한 명(장부의 한 줄)
// - HttpServletRequest, HttpServletResponse, HttpSession: 요청 하나, 그 답, 요청에 딸린 세션
// 자바에 들어 있는 기본 도구예요.
import java.time.Clock;
import java.time.Duration;

// 스프링이 만들어 둔 도구예요. 아래 둘은 응답 번호와 응답 상자예요.
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
// 아래는 주소와 요청을 이어 주는 이름표들과 예외 처리에 쓰는 도구예요.
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
// 상태 코드와 안내 문장을 함께 실어 던지는 예외예요.
import org.springframework.web.server.ResponseStatusException;

// 아래부터는 우리 프로젝트 안의 파일이에요.
import com.planner.auth.GoogleNonceStore.Challenge;
import com.planner.auth.GoogleNonceStore.Purpose;
import com.planner.common.AttemptLimiter;
import com.planner.common.TooManyAttempts;
import com.planner.config.AccountMatchInterceptor;
import com.planner.user.User;

// 요청과 응답, 세션을 다루는 서블릿 도구예요.
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

// "Google 로 로그인"과 "Google 계정 연결" 요청을 받는 곳이에요. 주소는 전부 /api/auth/google 로 시작해요.
//
// @RestController: "이 클래스는 요청을 받아서 JSON 으로 답하는 창구"라는 이름표예요.
// 스프링이 서버를 켤 때 이 클래스의 객체를 하나 만들어 창구로 등록해 둬요.
// @RequestMapping("/api/auth/google"): 이 클래스 안의 모든 주소 앞에 이 글자가 붙는다는 뜻이에요.
@RestController
@RequestMapping("/api/auth/google")
public class GoogleAuthController {
    // Google 로그인을 쓸 수 있게 설정돼 있는지, 그리고 Google 에 알려 줄 우리 앱의 공개 번호(clientId)예요.
    private final GoogleLoginConfig config;
    // Google 이 내준 신분증(credential)이 진짜인지 확인하는 곳이에요. 서명과 내용을 살펴봐요.
    private final GoogleCredentialVerifier verifier;
    // 일회용 확인 글자(nonce)를 만들어 세션에 맡겨 두고, 돌아왔을 때 꺼내 맞춰 보는 곳이에요.
    private final GoogleNonceStore nonces;
    // Google 계정으로 회원을 찾고, 없으면 만들고, 이미 있는 회원과 이어 붙이는 일을 하는 주방이에요.
    private final GoogleAccountService accounts;
    private final GooglePairService pairs;
    // 연결용 nonce 를 줄 때, 로그인한 사람만 통과시키는 문지기 묶음이에요. WebConfig 가 만들어 줘요.
    private final GoogleLinkGuard linkGuard;
    // 로그인 유지(이 기기에서 로그인 유지) 쪽지를 만들고 확인하는 곳이에요. 쪽지는 쿠키에 적혀요.
    private final PersistentLoginService devices;
    // 지금 시각을 알려 주는 시계예요.
    private final Clock clock;
    // nonce 발급과 연동 상태 조회는 같은 IP에서 합쳐서 1분에 60번까지예요.
    private final AttemptLimiter issueLimit;
    // Google 인증 제출과 계정 연동 변경은 같은 IP에서 합쳐서 1분에 30번까지예요.
    private final AttemptLimiter submitLimit;
    private final LoginAttemptLimiter loginAttempts;

    // 생성자예요. 스프링이 서버를 켤 때 필요한 것들을 찾아서 넣어 줘요(생성자 주입).
    // 위의 칸에 하나씩 담아 두고, 마지막 두 줄에서 횟수 제한 도구를 직접 만들어요.
    // (문법) new AttemptLimiter(시계, 60, 1분) 은 "1분 안에 60번까지"라는 뜻의 메모장을 새로 만들어요.
    public GoogleAuthController(GoogleLoginConfig config, GoogleCredentialVerifier verifier, GoogleNonceStore nonces,
            GoogleAccountService accounts, GoogleLinkGuard linkGuard, PersistentLoginService devices, Clock clock,
            LoginAttemptLimiter loginAttempts, GooglePairService pairs) {
        this.pairs = pairs;
        // 받은 것들을 위의 칸에 하나씩 넣어 둬요. (문법) this.config 는 "이 객체의 config 칸"이에요.
        this.config = config;
        this.verifier = verifier;
        this.nonces = nonces;
        // 회원을 다루는 주방, 문지기 묶음, 로그인 유지 도구, 시계도 같은 방식으로 담아 둬요.
        this.accounts = accounts;
        this.linkGuard = linkGuard;
        this.devices = devices;
        this.loginAttempts = loginAttempts;
        this.clock = clock;
        // 발급·조회와 제출 요청은 따로 세요.
        this.issueLimit = new AttemptLimiter(clock, 60, Duration.ofMinutes(1));
        this.submitLimit = new AttemptLimiter(clock, 30, Duration.ofMinutes(1));
    }

    // 아래 다섯 줄은 요청과 응답에 쓰는 작은 양식(record)이에요.
    // (문법) record 는 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
    //
    // config 의 답 양식: enabled = Google 로그인을 쓸 수 있는지, clientId = 우리 앱의 공개 번호
    record PairRequest(String credential, String email, String password, Boolean rememberMe) {
        @Override public String toString() { return "Google pair [redacted]"; }
    }
    record UnpairRequest(Long pairId) {}
    record ChoiceRequest(String choiceTicket, String account, Boolean rememberMe) {
        @Override public String toString() { return "Google choice [redacted]"; }
    }
    record ChoicePrompt(String code, String message, String choiceTicket, String email, String alternateEmail) {
        @Override public String toString() { return "Google choice prompt [redacted]"; }
    }
    record ConnectRequest(String signupTicket, String email, String password, Boolean rememberMe) {
        @Override public String toString() { return "Google connect [redacted]"; }
    }
    record SignupConfirmation(String signupTicket, Boolean rememberMe) {
        @Override public String toString() { return "Google signup [redacted]"; }
    }
    record SignupPrompt(String code, String message, String signupTicket, String email) {
        @Override public String toString() { return "Google signup prompt [redacted]"; }
    }
    record Confirmation(String linkTicket, String password, Boolean rememberMe) {
        @Override public String toString() { return "Google confirmation [redacted]"; }
    }
    record LinkPrompt(String code, String message, String linkTicket, String email) {
        @Override public String toString() { return "Google link prompt [redacted]"; }
    }
    record Config(boolean enabled, String clientId) {}
    // status 의 답 양식: linked = 지금 로그인한 회원에게 Google 계정이 이미 연결돼 있는지
    record LinkStatus(boolean linked) {}
    // nonce 요청 양식: purpose 는 "login"(로그인), "link"(같은 이메일 연결), "pair"(두 아이디 연동)예요.
    record NonceRequest(String purpose, Boolean prepare) {}
    // nonce 의 답 양식: 서버가 만든 일회용 확인 글자 하나예요.
    record NonceResponse(String nonce) {}
    // login 과 link 가 받는 양식: credential = Google 신분증, rememberMe = "이 기기에서 로그인 유지" 체크 값
    // (체크 안 한 채 값이 비어 올 수도 있어서 true/false 가 아닌 Boolean 이에요)
    record Submission(String credential, Boolean rememberMe, String preparedNonce) {
        Submission(String credential, Boolean rememberMe) { this(credential, rememberMe, null); }
        // 이 양식을 로그에 찍어도 신분증이 글자로 새지 않도록, 늘 같은 문장으로 바꿔 둬요.
        @Override public String toString() { return "Google submission [redacted]"; }
    }

    // ------------------------------------------------------------------------------
    // config: Google 로그인을 쓸 수 있나요
    // ------------------------------------------------------------------------------
    // [하는 일] 서버에 Google 로그인 설정이 돼 있는지, 돼 있다면 우리 앱의 공개 번호를 알려 줘요.
    // [언제 불리나요] 로그인 화면이나 설정 화면이 열릴 때 GET /api/auth/google/config 로 불려요.
    //   로그인하지 않은 사람도 부를 수 있는 주소예요(WebConfig 의 공개 주소 목록에 들어 있어요).
    // [돌려주는 것] enabled(true/false)와 clientId. 설정이 없으면 enabled 가 false 예요.
    //
    // @GetMapping("/config"): GET 요청(보여 주세요) 중 주소가 /api/auth/google/config 인 것을 맡아요.
    @GetMapping("/config")
    public Config config() { return new Config(config.enabled(), config.clientId()); }

    // ------------------------------------------------------------------------------
    // status: 이 회원에게 Google 계정이 연결돼 있나요
    // ------------------------------------------------------------------------------
    // [하는 일] 지금 로그인한 회원에게 Google 계정이 이미 연결돼 있는지만 알려 줘요.
    // [언제 불리나요] 설정 화면의 Google 연결 칸이 열릴 때 GET /api/auth/google/status 로 불려요.
    // [돌려주는 것] 연결돼 있으면 linked 가 true. 로그인하지 않았으면 401 이에요.
    @GetMapping("/status")
    public LinkStatus status(HttpServletRequest req) {
        // 로그인 문지기가 요청에 적어 둔 "지금 이 요청을 보낸 회원 번호"를 꺼내요. 로그인 전이면 null 이에요.
        Long owner = LoginSession.getUserId(req);
        // 회원 번호가 없으면 401(로그인이 필요해요)로 돌려보내요. invalid() 는 Google 인증용 401 오류를 만들어요.
        if (owner == null) throw GoogleCredentialVerifier.invalid();
        // 그 회원에게 연결된 Google 계정이 있는지 장부(DB)에서 확인해서 답해요.
        return new LinkStatus(accounts.isLinked(owner));
    }

    // ------------------------------------------------------------------------------
    // nonce: 일회용 확인 글자 받기
    // ------------------------------------------------------------------------------
    // [하는 일] 일회용 확인 글자(nonce)를 만들어서 이 세션에 맡겨 두고, 그 글자를 화면에 알려 줘요.
    //   화면은 이 글자를 Google 팝업에 넘기고, Google 은 그 글자를 신분증 안에 넣어서 돌려줘요.
    //   그래서 login 이나 link 가 올 때 "내가 방금 준 글자가 신분증 안에 들어 있나"를 볼 수 있어요.
    // [언제 불리나요] Google 버튼을 준비할 때 POST /api/auth/google/nonce 로 불려요.
    //   로그인하지 않은 사람도 부를 수 있어요. 단, 연결용("link", "pair")은 로그인한 사람만 받을 수 있어요.
    // [받는 것] body = 용도(purpose). "login", "link" 또는 "pair"
    // [돌려주는 것] 잘 됐을 때 200 과 nonce. 너무 자주 불렀으면 429, 로그인 상태가 용도와 안 맞으면 409,
    //   용도가 이상하면 400, 설정이 없으면 503 이에요.
    //
    // (문법) throws Exception 은 "이 메서드 안에서 예외가 날 수 있어요"라는 표시예요.
    // @RequestBody 는 요청에 실려 온 JSON 글자를 NonceRequest 로 바꿔서 이 자리에 넣어 달라는 표시예요.
    @PostMapping("/nonce")
    public ResponseEntity<?> nonce(@RequestBody NonceRequest body, HttpServletRequest req, HttpServletResponse res) throws Exception {
        // 1단계. Google 로그인 설정이 없는 서버면 여기서 503 으로 끝내요.
        requireEnabled();
        // 2단계. 같은 IP 에서 너무 자주 불렀는지 세어 봐요. 세션을 만들기 전에 막는 것이 중요해요.
        // 세션도 서버 메모리를 쓰니까, 로그인하지 않은 사람이 마구 불러서 세션을 잔뜩 만들지 못하게 하려는 거예요.
        Duration wait = issueLimit.checkAndCount(req.getRemoteAddr()); // limit before allocating an anonymous session
        // 막혀 있으면 429 와 기다릴 시간을 돌려줘요.
        if (wait != null) return limited(wait);
        // 3단계. 로그인하려는 사람이면(purpose 가 "login"). "login".equals(...) 로 쓰면 값이 비어 있어도 안전해요.
        if (body != null && "login".equals(body.purpose())) {
            // 이미 로그인한 사람이 로그인용 글자를 달라고 하면 409 로 돌려보내요. 다른 탭에서 계정이 바뀐 경우예요.
            if (!anonymous(req)) return accountChanged();
            // 로그인용 nonce 를 만들어 세션에 맡기고 답해요. getSession() 은 세션이 없으면 새로 만들어요.
            return ResponseEntity.ok(new NonceResponse(Boolean.TRUE.equals(body.prepare())
                    ? nonces.prepareLogin(req.getSession()) : nonces.issue(req.getSession(), Purpose.LOGIN, null)));
        }
        // 4단계. 로그인용도 연결용도 아니면 400 으로 돌려보내요. (문법) ! 는 "아니다"예요.
        boolean pair = body != null && "pair".equals(body.purpose());
        if (!pair && (body == null || !"link".equals(body.purpose())))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Google 인증 용도가 올바르지 않습니다.");
        // 5단계. 여기부터는 연결용이에요. 연결은 로그인한 사람만 할 수 있어서, 보통 API 와 같은 문지기 셋
        // (로그인 확인, 회원 번호 일치, 활동 시각 갱신)을 직접 지나가게 해요. 이 주소는 로그인 전에도
        // 불러야 해서 문지기 자동 적용에서 빠져 있기 때문이에요.
        // 문지기가 막았으면 이미 오류 응답을 써 두었으니, 여기서는 아무것도 더 쓰지 않고 끝내요.
        if (!linkGuard.authorize(req, res)) return null; // the same protected interceptors have written the API error
        // 문지기를 통과했으니 회원 번호와 세션이 있어야 해요. 없으면 401 이에요.
        Long owner = LoginSession.getUserId(req);
        HttpSession session = req.getSession(false);
        if (session == null || owner == null) throw GoogleCredentialVerifier.invalid();
        // 연결용 nonce 를 만들어 이 회원의 세션에 맡기고 답해요.
        return ResponseEntity.ok(new NonceResponse(nonces.issue(session, pair ? Purpose.PAIR : Purpose.LINK, owner)));
    }

    // ------------------------------------------------------------------------------
    // login: Google 로 로그인
    // ------------------------------------------------------------------------------
    // [하는 일] Google 신분증이 진짜이고 아까 준 nonce 가 들어 있으면, 그 Google 계정의 회원으로 로그인시켜요.
    //   미연결 계정은 409로 기존 비밀번호 확인 또는 새 계정 만들기를 안내해요.
    // [언제 불리나요] Google 팝업에서 계정을 고른 뒤 POST /api/auth/google/login 으로 불려요.
    // [받는 것] body = 신분증과 로그인 유지 체크 값(Submission)
    // [돌려주는 것] 잘 됐을 때 200 과 회원 정보(비밀번호 없이). 안 됐을 때 401, 409, 429, 503 과 안내 문장.
    // [예로 따라가 보기]
    //   처음 오는 Google 계정으로 로그인하려고 한다면
    //   1) 설정과 횟수와 "아직 로그인 전인지"를 차례로 확인해요.
    //   2) 아까 세션에 맡긴 nonce 를 꺼내 신분증과 맞춰 봐요.
    //   3) 회원이 없으면 가입을 확인하기 전까지 계정을 만들지 않아요.
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Submission body, HttpServletRequest req, HttpServletResponse res) {
        // 설정이 없으면 503, 같은 IP 에서 너무 자주 보냈으면 429 예요. 위의 nonce 와 같은 방식이에요.
        // 여기는 신분증을 확인하는 무거운 일을 하기 전에 막으려고 별도 횟수 제한(submitLimit)을 써요.
        requireEnabled();
        Duration wait = submitLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        // 이미 로그인한 사람이면 409 로 돌려보내요.
        if (!anonymous(req)) return accountChanged();
        // nonce 를 맡겨 둔 세션을 꺼내요. getSession(false) 는 "없으면 새로 만들지 말고 null 을 달라"는 뜻이에요.
        // 아래 verify 가 신분증과 nonce 를 확인해요. 문제가 있으면 여기서 예외가 나서 끝나요.
        HttpSession session = req.getSession(false);
        VerifiedGoogleIdentity identity = verify(body, session, Purpose.LOGIN, null);
        // (문법) synchronized (session) { ... } 는 "같은 세션으로 동시에 온 요청은 한 줄로 서서 차례대로"라는 뜻이에요.
        // Google 에 서명 열쇠를 물어보는 동안 사용자가 로그아웃하거나 다른 계정으로 바꿨을 수도 있어서,
        // 번호표를 내주기 직전에 상태를 다시 확인해야 해요.
        // 아래 한 줄: 세션이 아직 살아 있는지 확인해요(ensureSession).
        synchronized (session) {
            ensureSession(session, null);
            // 확인하는 사이에 다른 탭에서 로그인이 끝났다면 409 로 돌려보내요.
            if (!anonymous(req)) return accountChanged();
            User user;
            try {
                user = accounts.login(identity.subject(), identity.verifiedEmail());
                var pair = pairs.choice(user.getId());
                if (pair != null) {
                    var pending = nonces.begin(session, user.getId(), pair.id(), identity);
                    return ResponseEntity.status(HttpStatus.CONFLICT).cacheControl(CacheControl.noStore())
                            .body(new ChoicePrompt("GOOGLE_ACCOUNT_CHOICE", "사용할 아이디를 선택해 주세요.",
                                    pending.ticket(), user.getEmail(), pair.alternate().getEmail()));
                }
            } catch (GoogleAccountService.LinkRequired required) {
                var link = nonces.begin(session, required.userId, identity);
                return ResponseEntity.status(HttpStatus.CONFLICT).cacheControl(CacheControl.noStore())
                        .body(new LinkPrompt(required.getCode(), required.getMessage(), link.ticket(), link.email()));
            } catch (GoogleAccountService.SignupRequired required) {
                var signup = nonces.begin(session, null, identity);
                return ResponseEntity.status(HttpStatus.CONFLICT).cacheControl(CacheControl.noStore())
                        .body(new SignupPrompt(required.getCode(), required.getMessage(), signup.ticket(), signup.email()));
            }
            // 로그인 번호표를 내줘요. rememberMe 가 true 일 때만 "이 기기에서 로그인 유지" 쪽지(쿠키)도 만들어요.
            // Boolean.TRUE.equals(...) 는 값이 비어 있거나 false 면 false 로 쳐서 안전해요.
            // 이메일 로그인(AuthController 의 login)과 같은 SessionIssuer 를 써서 번호표를 똑같이 내줘요.
            SessionIssuer.start(user, Boolean.TRUE.equals(body.rememberMe()), req, res, devices, clock);
            // 200 과 회원 정보를 돌려줘요. UserResponse 는 비밀번호를 뺀 회원 정보 양식이에요.
            return ResponseEntity.ok(UserResponse.from(user));
        }
    }

    @PostMapping("/choose")
    public ResponseEntity<?> choose(@RequestBody ChoiceRequest body, HttpServletRequest req, HttpServletResponse res) {
        requireEnabled();
        Duration wait = submitLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        if (!anonymous(req)) return accountChanged();
        HttpSession session = req.getSession(false);
        if (session == null || body == null) throw GooglePairService.expired();
        synchronized (session) {
            ensureSession(session, null);
            if (!anonymous(req)) return accountChanged();
            var pending = nonces.pending(session, body.choiceTicket());
            if (pending == null || pending.pairId() == null || pending.userId() == null) throw GooglePairService.expired();
            nonces.finish(session);
            User user = pairs.choose(pending, body.account());
            SessionIssuer.start(user, Boolean.TRUE.equals(body.rememberMe()), req, res, devices, clock);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(UserResponse.from(user));
        }
    }

    @GetMapping("/pair")
    public ResponseEntity<?> pairStatus(HttpServletRequest req) {
        Duration wait = issueLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(pairs.status(LoginSession.getUserId(req)));
    }

    @PostMapping("/pair")
    public ResponseEntity<?> pair(@RequestBody PairRequest body, HttpServletRequest req, HttpServletResponse res) {
        requireEnabled();
        String ip = req.getRemoteAddr();
        Duration wait = submitLimit.checkAndCount(ip);
        if (wait != null) return limited(wait);
        var actor = LoginSession.principal(req);
        HttpSession session = req.getSession(false);
        var identity = verify(new Submission(body.credential(), body.rememberMe()), session, Purpose.PAIR, actor.userId());
        String email = AuthService.normalizeEmail(body.email() == null ? "" : body.email());
        synchronized (session) {
            ensureSession(session, actor.userId());
            wait = loginAttempts.checkAndCount(email, ip);
            if (wait != null) return TooManyAttempts.answer(wait, "로그인 시도가 너무 많습니다.");
            User user = pairs.pair(actor, identity.subject(), email, body.password());
            loginAttempts.loginSucceeded(email, ip);
            SessionIssuer.start(user, Boolean.TRUE.equals(body.rememberMe()), req, res, devices, clock);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(UserResponse.from(user));
        }
    }

    @PostMapping("/unpair")
    public ResponseEntity<?> unpair(@RequestBody UnpairRequest body, HttpServletRequest req, HttpServletResponse res) {
        Duration wait = submitLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        var actor = LoginSession.principal(req);
        HttpSession session = req.getSession(false);
        if (session == null) throw GoogleCredentialVerifier.invalid();
        synchronized (session) {
            ensureSession(session, actor.userId());
            if (pairs.unpair(actor, body.pairId())) {
                LoginSession.end(session);
                devices.writeCookie(req, res, null);
            }
            return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
        }
    }

    @PostMapping("/connect")
    public ResponseEntity<?> connect(@RequestBody ConnectRequest body, HttpServletRequest req, HttpServletResponse res) {
        requireEnabled();
        Duration wait = submitLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        if (!anonymous(req)) return accountChanged();
        HttpSession session = req.getSession(false);
        if (session == null || body == null) return linkExpired();
        synchronized (session) {
            ensureSession(session, null);
            if (!anonymous(req)) return accountChanged();
            var pending = nonces.pending(session, body.signupTicket());
            if (pending == null || pending.userId() != null || pending.pairId() != null) return linkExpired();
            String email = AuthService.normalizeEmail(body.email() == null ? "" : body.email());
            return connectVerified(pending, email, body.password(), Boolean.TRUE.equals(body.rememberMe()), null, req, res);
        }
    }

    @PostMapping("/link/confirm")
    public ResponseEntity<?> confirmSettingsLink(@RequestBody Confirmation body, HttpServletRequest req, HttpServletResponse res) {
        requireEnabled();
        Duration wait = submitLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        HttpSession session = req.getSession(false);
        if (session == null || body == null) return linkExpired();
        var actor = LoginSession.principal(req);
        synchronized (session) {
            ensureSession(session, actor.userId());
            var pending = nonces.pending(session, body.linkTicket(), Purpose.LINK);
            if (pending == null || !actor.userId().equals(pending.userId())) return linkExpired();
            return connectVerified(pending, accounts.accountEmail(actor.userId()), body.password(), false, actor, req, res);
        }
    }

    private ResponseEntity<?> connectVerified(GoogleNonceStore.PendingLogin pending, String email, String password,
            boolean remember, LoginSession.Principal actor, HttpServletRequest req, HttpServletResponse res) {
        String ip = req.getRemoteAddr();
        Duration wait = loginAttempts.checkAndCount(email, ip);
        if (wait != null) return TooManyAttempts.answer(wait, "로그인 시도가 너무 많습니다.");
        User user = accounts.connect(pending, email, password, actor);
        nonces.finish(req.getSession(false));
        loginAttempts.loginSucceeded(email, ip);
        if (actor != null) return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
        SessionIssuer.start(user, remember, req, res, devices, clock);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(UserResponse.from(user));
    }

    @PostMapping("/signup")
    public ResponseEntity<?> signup(@RequestBody SignupConfirmation body, HttpServletRequest req, HttpServletResponse res) {
        requireEnabled();
        Duration wait = submitLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        if (!anonymous(req)) return accountChanged();
        HttpSession session = req.getSession(false);
        if (session == null || body == null) return signupExpired();
        synchronized (session) {
            if (!anonymous(req)) return accountChanged();
            var signup = nonces.pending(session, body.signupTicket());
            if (signup == null || signup.userId() != null || signup.pairId() != null) return signupExpired();
            nonces.finish(session);
            User user = accounts.signup(signup.subject(), signup.email());
            SessionIssuer.start(user, Boolean.TRUE.equals(body.rememberMe()), req, res, devices, clock);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(UserResponse.from(user));
        }
    }

    private static ResponseEntity<CodeMessageResponse> signupExpired() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new CodeMessageResponse(
                "가입 확인이 만료되었습니다. Google 로그인을 다시 시작해 주세요.", "GOOGLE_SIGNUP_EXPIRED"));
    }

    @PostMapping("/confirm")
    public ResponseEntity<?> confirm(@RequestBody Confirmation body, HttpServletRequest req, HttpServletResponse res) {
        requireEnabled();
        String ip = req.getRemoteAddr();
        Duration wait = submitLimit.checkAndCount(ip);
        if (wait != null) return limited(wait);
        if (!anonymous(req)) return accountChanged();
        HttpSession session = req.getSession(false);
        if (session == null || body == null) return linkExpired();
        synchronized (session) {
            if (!anonymous(req)) return accountChanged();
            var link = nonces.pending(session, body.linkTicket());
            if (link == null || link.userId() == null || link.pairId() != null) return linkExpired();
            wait = loginAttempts.checkAndCount(link.email(), ip);
            if (wait != null) return TooManyAttempts.answer(wait, "로그인 시도가 너무 많습니다.");
            User user = accounts.confirmLogin(link, body.password());
            nonces.finish(session);
            loginAttempts.loginSucceeded(link.email(), ip);
            SessionIssuer.start(user, Boolean.TRUE.equals(body.rememberMe()), req, res, devices, clock);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(UserResponse.from(user));
        }
    }

    private static ResponseEntity<CodeMessageResponse> linkExpired() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new CodeMessageResponse(
                "연결 확인이 만료되었습니다. Google 로그인을 다시 시작해 주세요.", "GOOGLE_LINK_EXPIRED"));
    }

    // ------------------------------------------------------------------------------
    // link: 내 계정에 Google 계정 연결하기
    // ------------------------------------------------------------------------------
    // [하는 일] 지금 로그인한 회원과 Google 계정을 이어 붙여요. 이어 두면 다음부터 Google 로도 로그인해요.
    //   두 이메일이 같아야만 연결돼요(GoogleAccountService 의 link 메서드가 확인해요).
    // [언제 불리나요] 설정 화면에서 Google 계정을 고른 뒤 POST /api/auth/google/link 로 불려요.
    // [받는 것] body = 신분증(Submission). 로그인한 회원은 요청의 로그인 정보에서 알아내요.
    // [돌려주는 것] 잘 됐을 때 204(잘 됐고 돌려줄 내용은 없어요). 안 됐을 때 401, 409, 429, 503 과 안내 문장.
    @PostMapping("/link")
    public ResponseEntity<?> link(@RequestBody Submission body, HttpServletRequest req) {
        // 설정이 없으면 503 이에요.
        requireEnabled();
        // 로그인한 회원 번호를 꺼내요. 이 주소는 보통 문지기들(로그인, 회원 번호 일치, 활동 시각)이 먼저 지켜 줘요.
        Long owner = LoginSession.getUserId(req); // protected by the normal login, match and activity interceptors
        // 로그인 전이면 401 이에요.
        if (owner == null) throw GoogleCredentialVerifier.invalid();
        // 화면이 "나는 이 번호 회원의 화면이에요"라고 적어 보낸 머리글(X-Planner-User)이 세션의 회원 번호와 다르면
        // 409 로 돌려보내요. 다른 탭에서 계정이 바뀐 경우, 엉뚱한 계정에 연결되지 않게 하려는 거예요.
        if (!owner.toString().equals(req.getHeader(AccountMatchInterceptor.HEADER)))
            return accountChanged();
        // 같은 IP 에서 너무 자주 보냈으면 429 예요.
        Duration wait = submitLimit.checkAndCount(req.getRemoteAddr());
        if (wait != null) return limited(wait);
        // 세션을 꺼내서 신분증과 nonce 를 확인해요. 연결용 nonce 라서 회원 번호도 같이 맞춰 봐요.
        HttpSession session = req.getSession(false);
        VerifiedGoogleIdentity identity = verify(body, session, Purpose.LINK, owner);
        // 위 login 과 같이, 세션을 한 줄로 세워 놓고 상태를 다시 확인한 뒤 연결해요.
        synchronized (session) {
            // 확인하는 사이에 로그아웃하거나 계정이 바뀌었다면 여기서 401 로 끝나고 연결하지 않아요.
            ensureSession(session, owner); // a concurrent logout/account switch while Google keys were being fetched loses
            // 장부에 "이 회원과 이 Google 계정은 이어져 있다"고 적어요. 이메일이 다르거나 이미 다른 곳에 연결돼 있으면 409 예요.
            if (!accounts.linkOrRequestPassword(owner, identity)) {
                var pending = nonces.beginLink(session, owner, identity);
                return ResponseEntity.status(HttpStatus.CONFLICT).cacheControl(CacheControl.noStore())
                        .body(new LinkPrompt("GOOGLE_DIFFERENT_EMAIL", "현재 펜타스크 비밀번호로 연결을 확인해 주세요.",
                                pending.ticket(), pending.email()));
            }
        }
        // 204 로 답해요. 돌려줄 내용은 없어요.
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------------------
    // verify: 신분증 확인하기 (login 과 link 가 함께 써요)
    // ------------------------------------------------------------------------------
    // [하는 일] 세션에 맡겨 둔 nonce 를 꺼내고, 신분증이 진짜인지 확인하고, 신분증 안의 nonce 와 맞춰 봐요.
    // [받는 것] body = 신분증, session = nonce 를 맡겨 둔 세션, purpose = 로그인용인지 연결용인지,
    //   owner = 연결용일 때 로그인한 회원 번호(로그인용은 null)
    // [돌려주는 것] 확인을 마친 Google 신원(번호와 확인된 이메일). 하나라도 어긋나면 401 예외가 나요.
    private VerifiedGoogleIdentity verify(Submission body, HttpSession session, Purpose purpose, Long owner) {
        // 오래된 연동 탭이 최신 탭의 인증까지 지우지 않도록 연동은 서명과 nonce가 일치할 때만 소모해요.
        Challenge expected = null;
        if (purpose == Purpose.LOGIN && body != null && body.preparedNonce() != null) {
            expected = nonces.takePrepared(session, body.preparedNonce());
        } else if (purpose != Purpose.PAIR) {
            expected = nonces.take(session, purpose, owner);
        }
        // 2단계. 신분증이 없거나 비었거나 너무 길면(GoogleCredentialVerifier.MAX_LENGTH) 401 이에요.
        // (문법) || 는 "또는"이에요. 하나라도 맞으면 전체가 맞아요.
        if (body == null || body.credential() == null || body.credential().isBlank()
                || body.credential().length() > GoogleCredentialVerifier.MAX_LENGTH) throw GoogleCredentialVerifier.invalid();
        // 3단계. 신분증의 서명과 내용(발급자, 우리 앱 번호, 만료 시각, 이메일 확인 여부 등)을 확인해요.
        VerifiedGoogleIdentity identity = verifier.verify(body.credential());
        // 4단계. 신분증 안의 nonce 가 아까 준 것과 같은지 맞춰 봐요. 다르면 401 이에요.
        if (purpose == Purpose.PAIR) nonces.consumePair(session, owner, identity.nonce());
        else nonces.match(expected, identity.nonce());
        return identity;
    }

    // ensureSession: 세션이 아직 살아 있고, 연결이라면 같은 회원 것인지 확인해요. 아니면 401 예외가 나요.
    // [왜 있나요] 신분증을 확인하는 동안 사용자가 로그아웃하거나 다른 계정으로 바꿨을 수 있어서예요.
    // [받는 것] session = 확인할 세션, owner = 연결용일 때 회원 번호(로그인용은 null)
    // (문법) static 은 "객체를 만들지 않고도 쓸 수 있다"는 표시예요.
    private static void ensureSession(HttpSession session, Long owner) {
        try {
            // 세션에서 회원 번호를 읽어 봐요. 이미 없어진 세션이면 읽다가 예외(IllegalStateException)가 나요.
            Object current = session.getAttribute(LoginSession.USER_ID); // also fails on invalidated sessions
            // 연결용인데 세션의 회원 번호가 owner 와 다르면 계정이 바뀐 거예요. 401 로 끝내요.
            if (owner != null && !owner.equals(current)) throw GoogleCredentialVerifier.invalid();
        // 없어진 세션에서 난 예외도 같은 401 로 바꿔서 던져요.
        } catch (IllegalStateException expired) { throw GoogleCredentialVerifier.invalid(); }
    }

    // anonymous: 아직 로그인 전인 사람인가요
    // [하는 일] 세션에도, "이 기기에서 로그인 유지" 쪽지(쿠키)에도 로그인한 흔적이 없으면 true 예요.
    // [왜 있나요] 로그인용 nonce 와 login 은 로그인 전인 사람에게만 해 주려는 거예요.
    //   이미 로그인한 탭이 있는데 다른 탭에서 다른 계정으로 로그인하면 계정이 뒤섞여서예요.
    // [돌려주는 것] 로그인 전이면 true, 이미 로그인했으면 false
    private boolean anonymous(HttpServletRequest req) {
        // 요청에 딸린 세션을 꺼내요. 없으면 null 이에요.
        HttpSession session = req.getSession(false);
        // 세션이 있으면 거기에 회원 번호가 적혀 있는지 봐요. 같은 세션을 동시에 만지지 않도록 한 줄로 세워요.
        if (session != null) {
            synchronized (session) {
                // 회원 번호가 있으면 이미 로그인한 거예요. 없어진 세션(예외)도 로그인 전이라고 보지 않고 false 로 둬요.
                try { if (session.getAttribute(LoginSession.USER_ID) != null) return false; }
                catch (IllegalStateException expired) { return false; }
            }
        }
        // 세션에 흔적이 없어도, 기기에 남은 "로그인 유지" 쪽지로 이미 로그인한 사람일 수 있어요.
        // presented 는 요청의 쪽지(쿠키) 값을 꺼내고, 쪽지가 없거나 모양이 이상하면 null 이에요.
        String presented = PersistentLoginService.presented(req);
        // 쪽지가 없거나, 쪽지를 해시(되돌릴 수 없게 바꾼 값)로 바꿔 장부에서 찾아도 유효하지 않으면 로그인 전이에요.
        return presented == null || devices.valid(PersistentLoginService.hash(presented)) == null;
    }

    // accountChanged: "다른 탭에서 계정이 바뀌었어요" 409 응답을 만들어요.
    // 화면은 이 응답의 code(ACCOUNT_CHANGED)를 보고 화면을 다시 불러와요.
    private static ResponseEntity<CodeMessageResponse> accountChanged() {
        // 409(이미 있는 것과 부딪혀요) 번호와, 안내 문장 + 화면용 이름표(code)를 함께 담아요.
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new CodeMessageResponse(
                "다른 탭에서 계정이 바뀌었습니다. 화면을 다시 불러옵니다.", "ACCOUNT_CHANGED"));
    }

    // requireEnabled: Google 로그인 설정이 없으면 503(서버가 지금은 이 일을 할 수 없어요)으로 끝내요.
    private void requireEnabled() {
        // 설정에 올바른 clientId 가 없으면 enabled 가 false 예요. (문법) ! 는 "아니다"예요.
        if (!config.enabled()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google 로그인이 설정되지 않았습니다.");
    }

    // limited: 너무 자주 시도했을 때의 429 응답을 만들어요. wait 는 앞으로 기다려야 하는 시간이에요.
    private ResponseEntity<MessageResponse> limited(Duration wait) {
        // TooManyAttempts 가 "Google 인증 시도가 너무 많습니다. N분 뒤에 다시 시도해 주세요."라는 답을 만들어요.
        return TooManyAttempts.answer(wait, "Google 인증 시도가 너무 많습니다.");
    }

    // 아래 세 메서드는 이 컨트롤러의 메서드에서 예외가 났을 때 대신 답을 만드는 곳이에요.
    // (문법) @ExceptionHandler(예외 종류) 는 "이 종류의 예외가 나면 이 메서드가 답한다"는 이름표예요.
    //
    // 회원 만들기와 연결 단계에서 규칙에 어긋났을 때(예: 이미 가입된 이메일)는 예외가 날아와요.
    // 그 예외에 실린 상태 코드, 안내 문장, 화면용 이름표(code)를 그대로 응답에 담아 줘요.
    @ExceptionHandler(GoogleAccountService.AccountException.class)
    ResponseEntity<CodeMessageResponse> conflict(GoogleAccountService.AccountException ex) {
        return ResponseEntity.status(ex.getStatus()).body(new CodeMessageResponse(ex.getMessage(), ex.getCode()));
    }

    // 요청에 실려 온 글자를 JSON 으로 읽지 못했을 때의 답이에요.
    // 이 예외에는 사용자가 보낸 글자가 그대로 들어 있을 수 있어서, 스프링의 기본 오류 로그에 찍히지 않도록
    // 여기서 먼저 잡아 400 과 고정된 문장으로만 답해요.
    // Do not let a binding/parse exception containing untrusted input reach the default error logger.
    // (문법) @ExceptionHandler 가 붙은 메서드는 아래처럼 "무슨 일이 났는지"를 받을 수도, 안 받을 수도 있어요.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<MessageResponse> malformedBody() {
        return ResponseEntity.badRequest().body(new MessageResponse("Google 인증 요청 형식이 올바르지 않습니다."));
    }

    // 이 파일 안에서 던진 ResponseStatusException(상태 코드와 문장이 실린 예외, 예: 401, 503)을
    // 그 상태 코드와 문장 그대로 응답에 담아 줘요.
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<MessageResponse> error(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode()).body(new MessageResponse(ex.getReason()));
    }
}

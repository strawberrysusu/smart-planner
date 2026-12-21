// ====================================================================================
// 이 파일 한눈에 보기: GoogleAccountService.java
// ====================================================================================
// [한마디로]
// 구글 계정과 플래너 회원을 이어 주는 일을 하는 서비스예요. 서비스(Service)는 식당의 주방 같은
// 곳이에요. 구글이 "이 사람이 맞다"고 확인해 준 정보를 받아서, 그 사람의 플래너 회원을 찾거나
// 새로 만들거나, 이미 있는 회원에 구글 계정을 묶어 줘요.
//
// [왜 필요한가요]
// 구글로 로그인하는 사람도 플래너 안에서는 결국 "회원 한 명"이에요. 이 파일이 없으면 구글로
// 들어온 사람이 어느 회원인지 정할 곳이 없어요.
// 이 파일의 입력은 구글이 보낸 증명서의 검증이 이미 끝난 값만이에요.
// 그 검증은 GoogleCredentialVerifier 가 해요.
//
// [사이트에서 언제 실행되나요]
// - 로그인 화면의 구글 로그인 버튼을 누르면 login 이 돌아요. (GoogleAuthController 의 login)
// - 설정 화면에서 구글 계정을 연결하면 link 가 돌아요. (SettingsPage 의 GoogleAuth)
// - 설정 화면이 열릴 때 "이미 연결했는지" 보여 주려고 isLinked 가 돌아요.
//   (GoogleAuthController 의 status)
//
// [앞뒤로 이어지는 파일]
// GoogleAuthController → 이 파일 → UserRepository(회원 장부), GoogleIdentityRepository(구글 연결
// 장부), AuthService 의 normalizeEmail, SignupValidator 의 looksLikeEmail
//
// [이 파일에 나오는 낯선 말]
// - subject(sub): 구글이 계정마다 붙여 주는, 바뀌지 않는 고유 번호예요. 이메일은 바뀔 수 있지만
//   이 번호는 안 바뀌어서 "같은 사람인지"를 가릴 때 이걸 써요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면 전부 없던 일이 돼요.
// - 해시(hash): 원래 값으로 되돌릴 수 없게 바꾼 값이에요. 비밀번호를 이렇게 바꿔서 저장해요.
// - 409: 이미 있는 것과 부딪혀요. 401: 로그인이 필요해요. 400: 보낸 내용이 잘못됐어요.
// - 람다(->): 이름 없이 짧게 쓴 메서드예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 로그인과 가입, 구글 로그인 같은 "누구인지
// 확인하는 일"을 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - SecureRandom: 예측할 수 없는 무작위 값을 만드는 자바 기본 도구
// - Base64: 바이트 덩어리를 읽을 수 있는 글자로 바꾸는 자바 기본 도구
// - Supplier: "값을 하나 만들어 주는 일"을 통째로 넘길 때 쓰는 자바 기본 도구
// - PasswordEncoder: 비밀번호를 해시로 바꿔 주는 도구
// - TransactionTemplate: 트랜잭션(한 묶음)을 코드에서 직접 열고 닫게 해 주는 도구
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.function.Supplier;

import com.planner.common.RuleException;
import com.planner.user.User;
import com.planner.user.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

// 입력은 구글 응답의 검증을 마친 호출자에게서만 받아요. 여기서는 검증을 다시 하지 않아요.
// subject 는 이메일과 따로 정해진 구글의 고유 번호라서, 이메일이 바뀌어도 같은 사람으로 알아봐요.
//
// @Service: "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요. 스프링이 켜질 때 객체를
// 하나 만들어 보관해 두고, 필요한 곳(GoogleAuthController)에 넣어 줘요.
@Service
public class GoogleAccountService {
    // 회원 장부(users 표)에서 꺼내고 적는 창고 담당이에요.
    private final UserRepository users;
    // 구글 연결 장부(google_identities 표)를 맡는 창고 담당이에요. "이 구글 번호는 누구 것"이 적혀 있어요.
    private final GoogleIdentityRepository identities;
    private final GoogleAccountPairRepository pairs;
    private final AuthService auth;
    // 비밀번호를 해시로 바꿔 주는 도구예요. 아래 login 에서 쓰는 이유가 거기 적혀 있어요.
    private final PasswordEncoder passwords;
    // DB 작업을 한 묶음으로 열고 닫는 도구예요. 생성자에서 설정해요.
    private final TransactionTemplate transaction;
    // 예측할 수 없는 무작위 값을 만드는 도구예요.
    private final SecureRandom random = new SecureRandom();

    // 스프링이 이 클래스의 객체를 만들 때 부르는 생성자예요. 필요한 도구를 스프링이 넣어 줘요.
    // (생성자 주입)
    public GoogleAccountService(UserRepository users, GoogleIdentityRepository identities, PasswordEncoder passwords,
            GoogleAccountPairRepository pairs, AuthService auth, PlatformTransactionManager transactionManager) {
        this.auth = auth;
        this.pairs = pairs;
        this.users = users;
        this.identities = identities;
        this.passwords = passwords;
        // 트랜잭션 도구를 만들어요. 아래 withConstraintRetry 에서 일을 이 안에서 돌려요.
        transaction = new TransactionTemplate(transactionManager);
        // REQUIRES_NEW: 밖에 열린 묶음이 있어도 따라가지 않고, 늘 새 묶음에서 시작하라는 뜻이에요.
        // 그래야 실패했을 때 이 묶음만 깨끗이 없던 일로 하고 다시 시도할 수 있어요.
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    // ------------------------------------------------------------------------------
    // login: 구글로 로그인
    // ------------------------------------------------------------------------------
    public User login(String subject, String verifiedEmail) {
        byte[] key = subjectKey(subject);
        User owner = identities.findOwner(key).orElse(null);
        if (owner != null) {
            if (owner.isDeletionPending()) throw loginRequired();
            return owner;
        }
        String email = requireEmail(verifiedEmail);
        User existing = users.findByEmail(email).orElse(null);
        if (existing != null && existing.isDeletionPending()) throw loginRequired();
        if (existing != null) throw new LinkRequired(existing.getId());
        throw new SignupRequired();
    }

    User signup(String subject, String verifiedEmail) {
        byte[] key = subjectKey(subject);
        String email = requireEmail(verifiedEmail);
        return withConstraintRetry(() -> {
            if (identities.findOwner(key).isPresent() || users.existsByEmail(email)) {
                throw new AccountException(HttpStatus.CONFLICT, "GOOGLE_SIGNUP_CONFLICT",
                        "이미 가입되었거나 연결 상태가 바뀌었습니다. Google로 다시 로그인해 주세요.");
            }
            byte[] secret = new byte[32];
            random.nextBytes(secret);
            String hash = passwords.encode(Base64.getUrlEncoder().withoutPadding().encodeToString(secret));
            // 회원을 저장해요. 이름은 "플래너 회원"으로 시작해요.
            User created = users.save(new User(email, hash, "플래너 회원"));
            // 구글 번호와 방금 만든 회원을 묶어서 저장해요. saveAndFlush 는 바로 DB 에 반영해요.
            // 동시에 같은 번호가 들어왔다면 여기서 DB 가 한쪽을 막아요. (아래 withConstraintRetry 참고)
            identities.saveAndFlush(new GoogleIdentity(key, created));
            return created;
        });
    }

    // 설정 화면에서 지금 로그인한 회원이 구글을 연결했는지만 알려 줘요.
    // 구글 번호 같은 식별 정보는 밖으로 내보내지 않아요.
    // (existsByUser_Id 는 "이 회원 번호로 된 연결이 장부에 있나요?"를 묻는 메서드예요.)
    public boolean isLinked(long userId) {
        return hasOwnIdentity(userId) || pairs.existsByAlternateUser_Id(userId);
    }

    boolean hasOwnIdentity(long userId) {
        return identities.existsByUser_Id(userId);
    }

    // ------------------------------------------------------------------------------
    // link: 이미 있는 회원에 구글 계정 연결
    // ------------------------------------------------------------------------------
    // [하는 일] 지금 로그인한 회원에게 구글 계정을 묶어요. 한 회원에 구글 하나, 한 구글에 회원 하나만 돼요.
    // [언제 불리나요] 설정 화면에서 구글 계정 연결을 마쳤을 때, GoogleAuthController 의 link 가 불러요.
    // [받는 것] userId = 지금 로그인한 회원 번호, subject = 구글 고유 번호, verifiedEmail = 구글 이메일
    // [돌려주는 것] 없어요. 안 되면 409 같은 AccountException 을 던져요.
    // [예로 따라가 보기]
    //   회원의 이메일과 구글 이메일이 같고, 아직 아무 연결도 없다면 1) 장부에 연결을 저장해요.
    //   이메일이 다르면 409 와 "이메일이 일치해야 연결할 수 있습니다"를 받아요.
    public void link(long userId, String subject, String verifiedEmail) {
        linkVerified(userId, subject, verifiedEmail, null);
    }

    boolean linkOrRequestPassword(long userId, VerifiedGoogleIdentity identity) {
        String email = requireEmail(identity.verifiedEmail());
        if (email.equals(accountEmail(userId))) {
            link(userId, identity.subject(), email);
            return true;
        }
        requireAvailable(userId, subjectKey(identity.subject()), email);
        return false;
    }

    String accountEmail(long userId) {
        User user = users.findById(userId).orElseThrow(GoogleCredentialVerifier::invalid);
        return AuthService.normalizeEmail(user.getEmail());
    }

    User connect(GoogleNonceStore.PendingLogin pending, String email, String password, LoginSession.Principal actor) {
        User verified = password == null || password.isEmpty() ? null : auth.login(email, password);
        if (verified == null) throw new AccountException(HttpStatus.UNAUTHORIZED, "GOOGLE_PASSWORD_INVALID",
                "기존 펜타스크 이메일과 비밀번호를 확인해 주세요.");
        byte[] key = subjectKey(pending.subject());
        String googleEmail = requireEmail(pending.email());
        return withConstraintRetry(() -> {
            User user = users.findByIdForUpdate(verified.getId()).orElseThrow(GoogleCredentialVerifier::invalid);
            if (user.isDeletionPending()) throw loginRequired();
            if (!user.getPasswordHash().equals(verified.getPasswordHash())) throw wrongPassword();
            if (actor != null && (!user.getId().equals(actor.userId()) || actor.version() != user.getSessionVersion()))
                throw GoogleCredentialVerifier.invalid();
            requireAvailable(user.getId(), key, googleEmail);
            identities.saveAndFlush(new GoogleIdentity(key, user));
            return user;
        });
    }

    private void requireAvailable(long userId, byte[] subject, String googleEmail) {
        if (identities.findOwner(subject).isPresent() || users.existsByEmail(googleEmail))
            throw conflict("이미 사용 중인 Google 계정입니다. 따로 가입한 경우 프로필에서 다른 아이디와 연동하기를 이용해 주세요.");
        if (isLinked(userId)) throw conflict("이미 Google 로그인이 연결된 회원입니다. 기존 연결을 확인해 주세요.");
    }

    User confirmLogin(GoogleNonceStore.PendingLogin link, String password) {
        if (password == null || password.isEmpty() || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw wrongPassword();
        }
        return linkVerified(link.userId(), link.subject(), link.email(), password);
    }

    private User linkVerified(long userId, String subject, String verifiedEmail, String password) {
        byte[] key = subjectKey(subject);
        String email = requireEmail(verifiedEmail);
        return withConstraintRetry(() -> {
            // 회원 줄을 잠그고(ForUpdate) 읽어요. 같은 회원에 대한 연결 요청이 동시에 둘 오면
            // 하나씩 차례로 처리하려는 거예요. 회원이 없으면 401 이에요.
            User user = users.findByIdForUpdate(userId).orElseThrow(() -> new AccountException(
                    HttpStatus.UNAUTHORIZED, "LOGIN_REQUIRED", "플래너 계정으로 다시 로그인해 주세요."));
            if (user.isDeletionPending()) throw loginRequired();
            // 회원의 이메일과 구글 이메일이 같아야 연결할 수 있어요. 다르면 409 예요.
            if (!email.equals(AuthService.normalizeEmail(user.getEmail()))) {
                throw conflict("플래너 계정과 Google 계정의 이메일이 일치해야 연결할 수 있습니다.");
            }
            if (password != null && !passwords.matches(password, user.getPasswordHash())) throw wrongPassword();
            // 이 구글 번호가 이미 누군가에게 묶여 있는지 봐요.
            User owner = identities.findOwner(key).orElse(null);
            if (owner != null) {
                // 같은 회원이 같은 구글 번호로 다시 보낸 것(재시도)은 이미 된 일이라 그냥 넘어가요.
                if (owner.getId() == userId) return user;
                throw conflict("이미 다른 플래너 계정에 연결된 Google 계정입니다.");
            }
            // 이 회원이 이미 다른 구글 계정을 연결해 뒀다면 막아요.
            if (identities.existsByUser_Id(userId)) throw conflict("이미 다른 Google 계정이 연결되어 있습니다.");
            // 모두 통과했어요. 연결을 장부에 저장해요.
            identities.saveAndFlush(new GoogleIdentity(key, user));
            return user;
        });
    }

    // 두 서버의 동시 INSERT는 DB 유일 제약으로 한쪽만 성공한다. 진 쪽은 롤백 후 새 트랜잭션에서 다시 판단한다.
    // 다른 DB 오류는 이메일 충돌로 바꾸지 않는다.
    // 두 서버에서 동시에 INSERT(새 줄 넣기)해도 DB 의 제약(겹치면 안 된다는 규칙)이 한쪽만 허용해요.
    // 진 쪽은 회원 생성까지 모두 없던 일로 돌린(롤백) 뒤, 새 트랜잭션에서 이미 확정된
    // 소유권을 보고 다시 판단해요. 다른 종류의 DB 오류를 이메일 충돌로 바꾸지 않아요.
    //
    // (문법) <T> T 는 "일이 돌려주는 값의 종류는 그때그때 달라요"라는 표시예요.
    // Supplier<T> work 는 "돌려줄 값을 만드는 일"을 통째로 받는 자리예요.
    // 겹침 오류(DataIntegrityViolationException)가 나면 딱 한 번만 다시 해 봐요.
    private <T> T withConstraintRetry(Supplier<T> work) {
        try {
            return transaction.execute(status -> work.get());
        } catch (DataIntegrityViolationException race) {
            return transaction.execute(status -> work.get());
        }
    }

    // 구글 번호(글자)를 DB 에 저장하는 모양(바이트 덩어리)으로 바꿔요.
    // 느낌표(!)부터 물결(~)까지의 보이는 영어 글자와 숫자와 기호로 1~255자일 때만 받아요.
    // 아니면 400 과 "식별 정보를 확인할 수 없습니다" 문장으로 멈춰요.
    // (문법) static 은 객체를 만들지 않고도 쓸 수 있다는 표시예요.
    static byte[] subjectKey(String subject) {
        if (subject == null || !subject.matches("[!-~]{1,255}")) {
            throw new AccountException(HttpStatus.BAD_REQUEST, "GOOGLE_IDENTITY_INVALID", "Google 계정 식별 정보를 확인할 수 없습니다.");
        }
        return subject.getBytes(StandardCharsets.US_ASCII);
    }

    // 구글 이메일이 쓸 수 있는지 확인하고, 앞뒤 빈칸과 대소문자를 정리해서 돌려줘요.
    // 비었거나, 100자를 넘거나, 이메일 모양이 아니면 400 으로 멈춰요.
    private static String requireEmail(String verifiedEmail) {
        String raw = verifiedEmail == null ? "" : verifiedEmail.trim();
        if (raw.length() > 100 || !SignupValidator.looksLikeEmail(raw)) {
            throw new AccountException(HttpStatus.BAD_REQUEST, "GOOGLE_EMAIL_REQUIRED", "플래너에서 사용할 수 있는 검증된 Google 이메일이 필요합니다.");
        }
        return AuthService.normalizeEmail(raw);
    }

    private static AccountException wrongPassword() {
        return new AccountException(HttpStatus.UNAUTHORIZED, "GOOGLE_PASSWORD_INVALID", "기존 펜타스크 비밀번호가 올바르지 않습니다.");
    }

    private static AccountException loginRequired() {
        return new AccountException(HttpStatus.UNAUTHORIZED, "LOGIN_REQUIRED", "로그인이 필요합니다.");
    }

    static final class SignupRequired extends AccountException {
        SignupRequired() {
            super(HttpStatus.CONFLICT, "GOOGLE_SIGNUP_REQUIRED", "이 이메일로 가입된 계정이 없습니다. 새 계정을 만들지 확인해 주세요.");
        }
    }

    static final class LinkRequired extends AccountException {
        final long userId;

        LinkRequired(long userId) {
            super(HttpStatus.CONFLICT, "GOOGLE_LINK_REQUIRED", "기존 펜타스크 비밀번호를 확인하면 Google 계정이 연결됩니다.");
            this.userId = userId;
        }
    }

    // 409(부딪혀요) 응답용 예외를 짧게 만들어 주는 도우미예요. 코드 이름은 늘 GOOGLE_LINK_CONFLICT 예요.
    private static AccountException conflict(String message) {
        return new AccountException(HttpStatus.CONFLICT, "GOOGLE_LINK_CONFLICT", message);
    }

    // 구글 계정 일에서 "안 돼요"를 알리는 예외예요. RuleException(번호와 문장을 싣는 예외)에
    // 영어 이름표 code 를 하나 더 실어요. 예: GOOGLE_LINK_REQUIRED.
    // 화면은 이 code 를 보고 어떤 안내를 보일지 가려요.
    // GoogleAuthController 의 conflict 가 받아서 번호, 문장, code 를 응답에 담아 줘요.
    public static class AccountException extends RuleException {
        AccountException(HttpStatus status, String code, String message) {
            super(status, message, code);
        }
    }
}

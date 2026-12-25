package com.planner.auth;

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

@Service
public class GoogleAccountService {
    private final UserRepository users;
    private final GoogleIdentityRepository identities;
    private final GoogleAccountPairRepository pairs;
    private final AuthService auth;
    private final PasswordEncoder passwords;
    private final TransactionTemplate transaction;
    private final SecureRandom random = new SecureRandom();

    public GoogleAccountService(UserRepository users, GoogleIdentityRepository identities, PasswordEncoder passwords,
            GoogleAccountPairRepository pairs, AuthService auth, PlatformTransactionManager transactionManager) {
        this.auth = auth;
        this.pairs = pairs;
        this.users = users;
        this.identities = identities;
        this.passwords = passwords;
        transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public User login(String subject, String verifiedEmail) {
        User owner = identifyForLogin(subject, verifiedEmail);
        if (owner.isDeletionPending()) throw loginRequired();
        return owner;
    }

    User identifyForLogin(String subject, String verifiedEmail) {
        byte[] key = subjectKey(subject);
        User owner = identities.findOwner(key).orElse(null);
        if (owner != null) return owner;
        String email = requireEmail(verifiedEmail);
        User existing = users.findByEmail(email).orElse(null);
        if (existing != null && existing.isDeletionPending()) {
            throw new AccountException(HttpStatus.UNAUTHORIZED, "LOGIN_REQUIRED",
                    "탈퇴를 신청한 계정이에요. 비밀번호나 이메일 인증번호로 로그인해 주세요.");
        }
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
            User created = users.save(new User(email, hash, User.temporaryNickname()));
            identities.saveAndFlush(new GoogleIdentity(key, created));
            return created;
        });
    }

    public boolean isLinked(long userId) {
        return hasOwnIdentity(userId) || pairs.existsByAlternateUser_Id(userId);
    }

    boolean hasOwnIdentity(long userId) {
        return identities.existsByUser_Id(userId);
    }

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
            User user = users.findByIdForUpdate(userId).orElseThrow(() -> new AccountException(
                    HttpStatus.UNAUTHORIZED, "LOGIN_REQUIRED", "플래너 계정으로 다시 로그인해 주세요."));
            if (user.isDeletionPending()) throw loginRequired();
            if (!email.equals(AuthService.normalizeEmail(user.getEmail()))) {
                throw conflict("플래너 계정과 Google 계정의 이메일이 일치해야 연결할 수 있습니다.");
            }
            if (password != null && !passwords.matches(password, user.getPasswordHash())) throw wrongPassword();
            User owner = identities.findOwner(key).orElse(null);
            if (owner != null) {
                if (owner.getId() == userId) return user;
                throw conflict("이미 다른 플래너 계정에 연결된 Google 계정입니다.");
            }
            if (identities.existsByUser_Id(userId)) throw conflict("이미 다른 Google 계정이 연결되어 있습니다.");
            identities.saveAndFlush(new GoogleIdentity(key, user));
            return user;
        });
    }

    // 두 서버의 동시 INSERT는 DB 유일 제약으로 한쪽만 성공한다. 진 쪽은 롤백 후 새 트랜잭션에서 다시 판단한다.
    // 다른 DB 오류는 이메일 충돌로 바꾸지 않는다.
    private <T> T withConstraintRetry(Supplier<T> work) {
        try {
            return transaction.execute(status -> work.get());
        } catch (DataIntegrityViolationException race) {
            return transaction.execute(status -> work.get());
        }
    }

    static byte[] subjectKey(String subject) {
        if (subject == null || !subject.matches("[!-~]{1,255}")) {
            throw new AccountException(HttpStatus.BAD_REQUEST, "GOOGLE_IDENTITY_INVALID", "Google 계정 식별 정보를 확인할 수 없습니다.");
        }
        return subject.getBytes(StandardCharsets.US_ASCII);
    }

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

    private static AccountException conflict(String message) {
        return new AccountException(HttpStatus.CONFLICT, "GOOGLE_LINK_CONFLICT", message);
    }

    public static class AccountException extends RuleException {
        AccountException(HttpStatus status, String code, String message) {
            super(status, message, code);
        }
    }
}

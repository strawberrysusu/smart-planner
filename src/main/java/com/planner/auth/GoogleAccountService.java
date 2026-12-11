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

/** 입력은 Google 응답의 검증을 마친 호출자에게서만 받는다. subject는 이메일과 독립적인 신원이다. */
@Service
public class GoogleAccountService {
    private final UserRepository users;
    private final GoogleIdentityRepository identities;
    private final PasswordEncoder passwords;
    private final TransactionTemplate transaction;
    private final SecureRandom random = new SecureRandom();

    public GoogleAccountService(UserRepository users, GoogleIdentityRepository identities, PasswordEncoder passwords,
            PlatformTransactionManager transactionManager) {
        this.users = users;
        this.identities = identities;
        this.passwords = passwords;
        transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public User login(String subject, String verifiedEmail) {
        byte[] key = subjectKey(subject);
        return withConstraintRetry(() -> {
            User owner = identities.findOwner(key).orElse(null);
            if (owner != null) return owner; // Google 메일이 바뀌어도 로컬 이메일이나 회원은 바꾸지 않는다.

            String email = requireEmail(verifiedEmail);
            if (users.existsByEmail(email)) {
                // READ COMMITTED에서는 위 두 조회 사이에 같은 sub의 가입이 끝날 수 있다.
                return identities.findOwner(key).orElseThrow(() -> new AccountException(HttpStatus.CONFLICT,
                        "GOOGLE_LINK_REQUIRED", "이미 가입된 이메일입니다. 기존 플래너 계정으로 로그인한 뒤 설정에서 Google 계정을 연결해 주세요."));
            }
            byte[] secret = new byte[32];
            random.nextBytes(secret);
            String hash = passwords.encode(Base64.getUrlEncoder().withoutPadding().encodeToString(secret));
            User created = users.save(new User(email, hash, "플래너 회원"));
            identities.saveAndFlush(new GoogleIdentity(key, created));
            return created;
        });
    }

    /** 설정에서 현재 세션 회원의 연결 유무만 조회한다. Google 식별자는 노출하지 않는다. */
    public boolean isLinked(long userId) {
        return identities.existsByUser_Id(userId);
    }

    public void link(long userId, String subject, String verifiedEmail) {
        byte[] key = subjectKey(subject);
        String email = requireEmail(verifiedEmail);
        withConstraintRetry(() -> {
            User user = users.findByIdForUpdate(userId).orElseThrow(() -> new AccountException(
                    HttpStatus.UNAUTHORIZED, "LOGIN_REQUIRED", "플래너 계정으로 다시 로그인해 주세요."));
            if (!email.equals(AuthService.normalizeEmail(user.getEmail()))) {
                throw conflict("플래너 계정과 Google 계정의 이메일이 일치해야 연결할 수 있습니다.");
            }
            User owner = identities.findOwner(key).orElse(null);
            if (owner != null) {
                if (owner.getId() == userId) return null; // 같은 회원·같은 sub의 재시도만 허용한다.
                throw conflict("이미 다른 플래너 계정에 연결된 Google 계정입니다.");
            }
            if (identities.existsByUser_Id(userId)) throw conflict("이미 다른 Google 계정이 연결되어 있습니다.");
            identities.saveAndFlush(new GoogleIdentity(key, user));
            return null;
        });
    }

    // 두 서버에서 동시에 INSERT해도 DB 제약이 한 쪽만 허용한다. 패자는 회원 생성까지 모두 롤백한 뒤
    // 새 트랜잭션에서 확정된 소유권으로 다시 판단한다. 다른 종류의 DB 오류를 이메일 충돌로 바꾸지 않는다.
    private <T> T withConstraintRetry(Supplier<T> work) {
        try {
            return transaction.execute(status -> work.get());
        } catch (DataIntegrityViolationException race) {
            return transaction.execute(status -> work.get());
        }
    }

    private static byte[] subjectKey(String subject) {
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

    private static AccountException conflict(String message) {
        return new AccountException(HttpStatus.CONFLICT, "GOOGLE_LINK_CONFLICT", message);
    }

    public static final class AccountException extends RuleException {
        private final String code;

        private AccountException(HttpStatus status, String code, String message) {
            super(status, message);
            this.code = code;
        }

        public String getCode() { return code; }
    }
}

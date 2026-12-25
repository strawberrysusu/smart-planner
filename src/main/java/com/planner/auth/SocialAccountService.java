package com.planner.auth;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

import com.planner.common.RuleException;
import com.planner.user.User;
import com.planner.user.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SocialAccountService {
    private final UserRepository users;
    private final SocialIdentityRepository identities;
    private final PasswordEncoder passwords;
    private final TransactionTemplate transaction;
    private final SecureRandom random = new SecureRandom();

    SocialAccountService(UserRepository users, SocialIdentityRepository identities, PasswordEncoder passwords,
            PlatformTransactionManager transactions) {
        this.users = users;
        this.identities = identities;
        this.passwords = passwords;
        this.transaction = new TransactionTemplate(transactions);
    }

    User findOwner(String provider, String subject) {
        return identities.findOwner(provider, key(provider, subject)).orElse(null);
    }

    record Recipient(Long id, int version, boolean eligible) {}

    Recipient recipient(String email) {
        return users.findByEmail(email)
                .map(user -> new Recipient(user.getId(), user.getSessionVersion(), eligible(user, email)))
                .orElse(new Recipient(null, 0, true));
    }

    // 번호를 보낸 뒤 같은 주소로 가입한 회원이나 바뀐 계정에는 연결하지 않는다.
    User enroll(String provider, String subject, String email, Recipient recipient) {
        byte[] key = key(provider, subject);
        if (!recipient.eligible()) throw conflict();
        try {
            return transaction.execute(status -> {
                User owner;
                if (recipient.id() == null) {
                    if (users.existsByEmail(email)) throw conflict();
                    byte[] secret = new byte[32];
                    random.nextBytes(secret);
                    String hash = passwords.encode(Base64.getUrlEncoder().withoutPadding().encodeToString(secret));
                    owner = users.save(new User(email, hash, User.temporaryNickname()));
                } else {
                    owner = users.findByIdForUpdate(recipient.id()).orElseThrow(SocialAccountService::conflict);
                    if (!eligible(owner, email) || owner.getSessionVersion() != recipient.version()
                            || identities.existsByUser_IdAndProvider(owner.getId(), provider)) throw conflict();
                }
                if (identities.findOwner(provider, key).isPresent()) throw conflict();
                identities.saveAndFlush(new SocialIdentity(provider, key, owner));
                return owner;
            });
        } catch (DataIntegrityViolationException raced) {
            throw conflict();
        }
    }

    private static boolean eligible(User user, String email) {
        return user.isEmailVerified() && !user.isDeletionPending() && user.getEmail().equals(email);
    }

    static byte[] key(String provider, String subject) {
        if (!("naver".equals(provider) || "kakao".equals(provider)) || subject == null || subject.isBlank()
                || subject.length() > 255 || !StandardCharsets.UTF_8.newEncoder().canEncode(subject)) throw conflict();
        byte[] key = subject.getBytes(StandardCharsets.UTF_8);
        if (key.length > 255) throw conflict();
        return key;
    }

    private static RuleException conflict() {
        return new RuleException(HttpStatus.CONFLICT, "이 계정에 연결할 수 없어요. 기존 로그인 방법으로 다시 시도해 주세요.");
    }
}

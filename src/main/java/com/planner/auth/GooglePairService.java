package com.planner.auth;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.planner.auth.GoogleAccountService.AccountException;
import com.planner.user.User;
import com.planner.user.UserRepository;

@Service
class GooglePairService {
    private final UserRepository users;
    private final GoogleIdentityRepository identities;
    private final GoogleAccountPairRepository pairs;
    private final AuthService auth;
    private final TransactionTemplate transaction;

    GooglePairService(UserRepository users, GoogleIdentityRepository identities, GoogleAccountPairRepository pairs,
            AuthService auth, PlatformTransactionManager manager) {
        this.users = users;
        this.identities = identities;
        this.pairs = pairs;
        this.auth = auth;
        this.transaction = new TransactionTemplate(manager);
    }

    record Status(boolean linked, String role, String otherEmail, Long pairId) {}

    Status status(long owner) {
        var pair = pairs.forMember(owner).orElse(null);
        if (pair == null) return new Status(false, null, null, null);
        boolean primary = pair.primary().getId() == owner;
        return new Status(true, primary ? "primary" : "alternate",
                (primary ? pair.alternate() : pair.primary()).getEmail(), pair.id());
    }

    GoogleAccountPair choice(long primaryId) {
        return pairs.forMember(primaryId).filter(p -> p.primary().getId() == primaryId
                && !p.primary().isDeletionPending() && !p.alternate().isDeletionPending()).orElse(null);
    }

    User choose(GoogleNonceStore.PendingLogin pending, String account) {
        var pair = choice(pending.userId());
        if (pair == null || !pair.id().equals(pending.pairId())) throw expired();
        if ("primary".equals(account)) return pair.primary();
        if ("alternate".equals(account)) return pair.alternate();
        throw expired();
    }

    User pair(LoginSession.Principal actor, String subject, String email, String password) {
        User google = identities.findOwner(GoogleAccountService.subjectKey(subject)).orElseThrow(() -> conflict(
                "이미 가입한 Google 계정으로 다시 확인해 주세요."));
        if (AuthService.normalizeEmail(google.getEmail()).equals(email))
            throw conflict("다른 아이디의 이메일을 입력해 주세요.");
        if (!actor.userId().equals(google.getId())) {
            User current = users.findById(actor.userId()).orElseThrow(GooglePairService::changed);
            if (!email.equals(AuthService.normalizeEmail(current.getEmail()))) throw changed();
        }
        User verified = password == null || password.isEmpty() ? null : auth.login(email, password);
        if (verified == null) throw wrongPassword();
        return transaction.execute(tx -> {
            Members members = lock(google.getId(), verified.getId(), actor);
            if (!members.alternate().getPasswordHash().equals(verified.getPasswordHash())) throw wrongPassword();
            if (pairs.forMember(google.getId()).isPresent() || pairs.forMember(verified.getId()).isPresent())
                throw conflict("이미 연동된 아이디가 있습니다. 기존 연동 상태를 확인해 주세요.");
            pairs.saveAndFlush(new GoogleAccountPair(members.primary(), members.alternate()));
            return members.alternate();
        });
    }

    boolean unpair(LoginSession.Principal actor, Long pairId) {
        GoogleAccountPair before = currentPair(actor.userId(), pairId);
        return transaction.execute(tx -> {
            Members members = lock(before.primary().getId(), before.alternate().getId(), actor);
            pairs.delete(currentPair(actor.userId(), pairId));
            members.alternate().invalidateSessions();
            return actor.userId().equals(members.alternate().getId());
        });
    }

    private GoogleAccountPair currentPair(long owner, Long pairId) {
        return pairs.forMember(owner).filter(p -> p.id().equals(pairId)).orElseThrow(GooglePairService::changed);
    }

    private record Members(User primary, User alternate) {}

    private Members lock(long primary, long alternate, LoginSession.Principal actor) {
        if (primary == alternate || (actor.userId() != primary && actor.userId() != alternate)) throw changed();
        User first = users.findByIdForUpdate(Math.min(primary, alternate)).orElseThrow(GooglePairService::changed);
        User last = users.findByIdForUpdate(Math.max(primary, alternate)).orElseThrow(GooglePairService::changed);
        if (first.isDeletionPending() || last.isDeletionPending()) throw changed();
        User current = actor.userId().equals(first.getId()) ? first : last;
        if (actor.version() != current.getSessionVersion()) throw changed();
        return primary < alternate ? new Members(first, last) : new Members(last, first);
    }

    private static AccountException wrongPassword() {
        return new AccountException(HttpStatus.UNAUTHORIZED, "GOOGLE_PASSWORD_INVALID", "기존 펜타스크 이메일과 비밀번호를 확인해 주세요.");
    }

    private static AccountException changed() {
        return conflict("계정이나 연동 상태가 변경되었습니다. 다시 확인해 주세요.");
    }

    private static AccountException conflict(String message) {
        return new AccountException(HttpStatus.CONFLICT, "GOOGLE_PAIR_CONFLICT", message);
    }

    static AccountException expired() {
        return new AccountException(HttpStatus.CONFLICT, "GOOGLE_CHOICE_EXPIRED", "아이디 선택이 만료되었습니다. Google 로그인을 다시 시작해 주세요.");
    }
}

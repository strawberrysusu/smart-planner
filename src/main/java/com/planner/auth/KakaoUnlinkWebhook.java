package com.planner.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;

import com.planner.common.RuleException;
import com.planner.user.User;
import com.planner.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class KakaoUnlinkWebhook {
    private static final Logger log = LoggerFactory.getLogger(KakaoUnlinkWebhook.class);
    private static final Set<String> REASONS = Set.of("ACCOUNT_DELETE", "FORCED_ACCOUNT_DELETE",
            "UNLINK_FROM_ADMIN", "UNLINK_FROM_APPS", "INCOMPLETE_SIGN_UP");

    private final String appId;
    private final byte[] authorization;
    private final UserRepository users;
    private final JdbcTemplate db;
    private final TransactionTemplate transaction;

    KakaoUnlinkWebhook(@Value("${KAKAO_APP_ID:}") String appId, @Value("${KAKAO_ADMIN_KEY:}") String adminKey,
            UserRepository users, JdbcTemplate db, PlatformTransactionManager transactions) {
        this.appId = appId;
        this.authorization = adminKey.isBlank() ? null : ("KakaoAK " + adminKey).getBytes(StandardCharsets.UTF_8);
        this.users = users;
        this.db = db;
        transaction = new TransactionTemplate(transactions);
        transaction.setTimeout(2);
    }

    @PostMapping(path = "/oauth/kakao/unlink", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    ResponseEntity<Void> receive(HttpServletRequest request) {
        if (!authorized(request)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        String reason = single(request, "referrer_type");
        if (reason == null || !REASONS.contains(reason)) return ResponseEntity.ok().build();
        try {
            byte[] subject = SocialAccountService.key("kakao", single(request, "user_id"));
            transaction.executeWithoutResult(status -> unlink(subject));
        } catch (RuleException invalidSubject) {
            return ResponseEntity.ok().build();
        } catch (RuntimeException failure) {
            // 카카오는 내부 오류에도 3초 내 200 응답을 요구한다. 요청과 예외에 포함된 개인정보는 남기지 않는다.
            log.warn("카카오 연결 해제 웹훅 처리 실패");
        }
        return ResponseEntity.ok().build();
    }

    private boolean authorized(HttpServletRequest request) {
        if (!request.isSecure() || !"pentask.duckdns.org".equalsIgnoreCase(request.getServerName())
                || request.getQueryString() != null || authorization == null || appId.isBlank()) return false;
        var headers = request.getHeaders(HttpHeaders.AUTHORIZATION);
        if (!headers.hasMoreElements()) return false;
        byte[] supplied = headers.nextElement().getBytes(StandardCharsets.UTF_8);
        return !headers.hasMoreElements() && MessageDigest.isEqual(authorization, supplied)
                && appId.equals(single(request, "app_id"));
    }

    private static String single(HttpServletRequest request, String name) {
        String[] values = request.getParameterValues(name);
        return values != null && values.length == 1 ? values[0] : null;
    }

    private record Link(long id, long userId) {}

    private void unlink(byte[] subject) {
        var links = db.query("select id, user_id from social_identities where provider = 'kakao' and provider_subject = ?",
                (rs, row) -> new Link(rs.getLong(1), rs.getLong(2)), subject);
        if (links.isEmpty()) return;
        Link link = links.get(0);
        User user = users.findByIdForUpdate(link.userId()).orElse(null);
        if (user == null) return;
        // 회원 잠금을 기다리는 사이 같은 계정으로 다시 연결된 경우 새 연결은 유지한다.
        int removed = db.update("""
                delete from social_identities
                where id = ? and user_id = ? and provider = 'kakao' and provider_subject = ?
                """, link.id(), link.userId(), subject);
        if (removed == 1) {
            user.invalidateSessions();
            db.update("delete from persistent_logins where user_id = ?", link.userId());
        }
    }
}

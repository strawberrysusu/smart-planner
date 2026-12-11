package com.planner.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.user.User;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Service
public class PersistentLoginService {
    private static final String COOKIE = "PLANNER_REMEMBER";
    // Use the same rolling deadline for the browser cookie and its server credential.
    // Existing rows keep their issued deadline until a valid foreground renewal; expired rows stay invalid.
    private static final Duration LIFETIME = Duration.ofDays(400);
    // Batch rolling writes: a busy page should not rewrite its device row/cookie for every API call.
    private static final Duration RENEW_INTERVAL = Duration.ofHours(1);
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
    private final SecureRandom random = new SecureRandom();
    private final PersistentLoginRepository tokens;
    private final Clock clock;
    private final boolean secure;

    public PersistentLoginService(PersistentLoginRepository tokens, Clock clock,
            @Value("${server.servlet.session.cookie.secure:false}") boolean secure) {
        this.tokens = tokens;
        this.clock = clock;
        this.secure = secure;
    }

    public static String presented(HttpServletRequest request) {
        String value = null;
        Cookie[] cookies = request.getCookies();
        if (cookies != null) for (Cookie cookie : cookies) {
            if (!COOKIE.equals(cookie.getName())) continue;
            // Ambiguous (e.g. same name at two paths) is not a credential.
            if (value != null || cookie.getValue() == null || !TOKEN.matcher(cookie.getValue()).matches()) return null;
            value = cookie.getValue();
        }
        return value;
    }

    public static String hash(String value) {
        if (value == null) return null;
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public PersistentLogin valid(String hash) {
        return hash == null ? null : tokens.valid(hash, clock.instant()).orElse(null);
    }

    public boolean renewalDue(PersistentLogin login) {
        return !login.expiresAt().isAfter(clock.instant().plus(LIFETIME).minus(RENEW_INTERVAL));
    }

    @Transactional
    public String replace(User user, boolean remember, String boundHash, String presentedHash) {
        if (boundHash != null) tokens.revoke(boundHash);
        if (presentedHash != null && !presentedHash.equals(boundHash)) tokens.revoke(presentedHash);
        if (!remember) return null;
        byte[] secret = new byte[32];
        random.nextBytes(secret);
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
        tokens.save(new PersistentLogin(hash(value), user.getId(), user.getSessionVersion(), clock.instant().plus(LIFETIME)));
        return value;
    }

    @Transactional
    public void revoke(String hash) {
        if (hash != null) tokens.revoke(hash);
    }

    @Transactional
    public boolean renew(String hash) {
        Instant now = clock.instant();
        return tokens.renew(hash, now, now.plus(LIFETIME), now.plus(LIFETIME).minus(RENEW_INTERVAL)) > 0;
    }

    @Scheduled(cron = "0 23 3 * * *", zone = "Asia/Seoul")
    @Transactional
    public void purgeExpired() { tokens.purge(clock.instant()); }

    public void writeCookie(HttpServletRequest request, HttpServletResponse response, String value) {
        Cookie cookie = new Cookie(COOKIE, value == null ? "" : value);
        cookie.setPath(request.getContextPath() + "/api");
        cookie.setHttpOnly(true);
        cookie.setSecure(secure || request.isSecure());
        cookie.setAttribute("SameSite", "Lax");
        cookie.setMaxAge(value == null ? 0 : Math.toIntExact(LIFETIME.toSeconds()));
        response.addCookie(cookie);
    }
}

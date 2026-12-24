package com.planner.auth;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.common.RuleException;
import com.planner.user.UserRepository;

@Service
public class SocialConnections {
    private final UserRepository users;
    private final SocialIdentityRepository social;
    private final GoogleIdentityRepository google;
    private final GoogleLoginConfig googleConfig;
    private final PersistentLoginRepository devices;
    private final SocialProviderClient client;
    private final SocialEnrollmentService enrollment;
    private final boolean naverPublic;

    SocialConnections(UserRepository users, SocialIdentityRepository social, GoogleIdentityRepository google,
            GoogleLoginConfig googleConfig, PersistentLoginRepository devices, SocialProviderClient client,
            SocialEnrollmentService enrollment, @Value("${NAVER_LOGIN_PUBLIC:false}") boolean naverPublic) {
        this.users = users;
        this.social = social;
        this.google = google;
        this.googleConfig = googleConfig;
        this.devices = devices;
        this.client = client;
        this.enrollment = enrollment;
        this.naverPublic = naverPublic;
    }

    public record Links(List<String> providers, boolean passwordRequired) {}

    public Links links(long userId, boolean passwordVerified) {
        var providers = social.providers(userId);
        // 소셜 가입자의 초기 비밀번호는 무작위이므로 해시의 존재만으로 로그인 가능 여부를 알 수 없다.
        boolean needsPassword = !providers.isEmpty() && !passwordVerified
                && !(googleConfig.enabled() && google.existsByUser_Id(userId))
                && !(providers.size() == 2 && naverPublic && client.enabled("naver")
                     && client.enabled("kakao") && enrollment.enabled());
        return new Links(providers, needsPassword);
    }

    @Transactional
    public void unlink(LoginSession.Principal actor, String provider, boolean passwordVerified) {
        var user = users.findByIdForUpdate(actor.userId()).orElse(null);
        if (user == null || user.isDeletionPending() || user.getSessionVersion() != actor.version()) {
            throw new RuleException(HttpStatus.UNAUTHORIZED, "다시 로그인해 주세요.");
        }
        var links = links(user.getId(), passwordVerified);
        if (!links.providers().contains(provider)) {
            throw new RuleException(HttpStatus.CONFLICT, "연결 상태가 바뀌었어요. 설정을 다시 열어 주세요.");
        }
        if (links.passwordRequired()) {
            throw new RuleException(HttpStatus.FORBIDDEN, "펜타스크 비밀번호로 본인 확인을 해 주세요.");
        }
        if (social.deleteByUser_IdAndProvider(user.getId(), provider) != 1) {
            throw new RuleException(HttpStatus.CONFLICT, "연결 상태가 바뀌었어요. 설정을 다시 열어 주세요.");
        }
        user.logoutAllDevices();
        devices.revokeAll(user.getId());
    }
}

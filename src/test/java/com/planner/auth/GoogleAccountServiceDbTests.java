package com.planner.auth;

import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.assertj.core.api.Assertions.*;

import java.util.List;
import java.util.concurrent.Callable;

import com.planner.auth.GoogleAccountService.AccountException;
import com.planner.config.PasswordConfig;
import com.planner.settings.SettingsService;
import com.planner.support.Together;
import com.planner.user.User;
import com.planner.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// 실제 계정이나 외부 DB 없이 H2에 커밋까지 수행해 서로 다른 연결의 경합도 확인한다.
@DataJpaTest
@Import({GoogleAccountService.class, AuthService.class, SettingsService.class, PasswordConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class GoogleAccountServiceDbTests {
    @Autowired GoogleAccountService google;
    @Autowired GoogleIdentityRepository identities;
    @Autowired UserRepository users;
    @Autowired AuthService local;
    @Autowired SettingsService settings;

    @Test void newGoogleUserStartsOnboardingWithoutALocalPassword() {
        User user = google.login("new-sub", "New@Example.com");
        assertThat(user.getEmail()).isEqualTo("new@example.com");
        assertThat(SignupValidator.nicknameError(user.getNickname())).isNull();
        assertThat(user.getSituation()).isNull();
        assertThat(user.getUseType()).isNull();
        assertThat(user.isEmailNotify()).isFalse();
        assertThat(user.getPasswordHash()).startsWith("$2");
        assertThat(local.login(user.getEmail(), "new-sub")).isNull();
        assertThat(settings.changePassword(user.getId(), "new-sub", "planner-new-password")).isFalse();
    }

    @Test void anExistingEmailCannotLogInUntilItsOwnerLinksIt() {
        User old = local.createUser("owned@example.com", "private-test-pass", "원래이름");
        assertThat(google.isLinked(old.getId())).isFalse();
        error(409, "GOOGLE_LINK_REQUIRED", () -> google.login("owned-sub", "OWNED@example.com"));
        assertThat(identities.findOwner(key("owned-sub"))).isEmpty();
        google.link(old.getId(), "owned-sub", "OWNED@example.com");
        assertThat(google.isLinked(old.getId())).isTrue();
        google.link(old.getId(), "owned-sub", "owned@example.com");
        User linked = google.login("owned-sub", null);
        assertThat(linked.getId()).isEqualTo(old.getId());
        assertThat(linked.getNickname()).isEqualTo(old.getNickname());
        assertThat(local.login(old.getEmail(), "private-test-pass").getId()).isEqualTo(old.getId());
    }

    @Test void changedEmailCannotRetargetTheSameSubjectAndAbsentEmailCannotCreateAnAccount() {
        User first = google.login("stable-sub", "first@example.com");
        User second = local.createUser("next@example.com", "private-test-pass", "두번째");
        User result = google.login("stable-sub", second.getEmail());
        assertThat(result.getId()).isEqualTo(first.getId());
        assertThat(result.getEmail()).isEqualTo("first@example.com");
        assertThat(identities.existsByUser_Id(second.getId())).isFalse();
        error(400, "GOOGLE_EMAIL_REQUIRED", () -> google.login("missing-email", null));
        error(400, "GOOGLE_EMAIL_REQUIRED", () -> google.link(second.getId(), "missing-email", null));
        error(400, "GOOGLE_IDENTITY_INVALID", () -> google.login(" ", first.getEmail()));
        assertThat(identities.findOwner(key("missing-email"))).isEmpty();
    }

    @Test void linkingRequiresExactAddressAndNeitherSideCanBeReassigned() {
        User first = local.createUser("two.parts+tag@gmail.com", "private-test-pass", "첫번째");
        User other = local.createUser("other@example.com", "private-test-pass", "다른회원");
        for (String alias : List.of("twoparts+tag@gmail.com", "two.parts@gmail.com", "two.parts+other@gmail.com")) {
            error(409, "GOOGLE_LINK_CONFLICT", () -> google.link(first.getId(), "link-sub", alias));
        }
        google.link(first.getId(), "link-sub", first.getEmail());
        error(409, "GOOGLE_LINK_CONFLICT", () -> google.link(first.getId(), "other-sub", first.getEmail()));
        error(409, "GOOGLE_LINK_CONFLICT", () -> google.link(other.getId(), "link-sub", other.getEmail()));
        assertThat(google.login("link-sub", other.getEmail()).getId()).isEqualTo(first.getId());
        assertThat(identities.findOwner(key("other-sub"))).isEmpty();
    }

    @Test void databaseRejectsDuplicateSubjectAndDuplicateUserIndependently() {
        User first = google.login("caseSensitive", "mixed1@example.com");
        User second = google.login("CaseSensitive", "mixed2@example.com");
        User third = local.createUser("mixed3@example.com", "private-test-pass", "세번째");
        assertThat(second.getId()).isNotEqualTo(first.getId());
        assertThatThrownBy(() -> identities.saveAndFlush(new GoogleIdentity(key("caseSensitive"), third)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> identities.saveAndFlush(new GoogleIdentity(key("unused-sub"), first)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test void concurrentLoginsShareOneUserAndRollBackEveryLosingInsert() throws Exception {
        long before = users.count();
        List<Object> results = Together.run(List.of(
                () -> google.login("signup-race", "race1@example.com").getId(),
                () -> google.login("signup-race", "race2@example.com").getId(),
                () -> google.login("signup-race", "race1@example.com").getId()));
        assertThat(results).containsOnly(google.login("signup-race", null).getId());
        assertThat(users.count()).isEqualTo(before + 1);
    }

    @Test void twoSubjectsWithTheSameEmailDoNotShareAUser() throws Exception {
        List<Object> results = Together.run(List.of(
                () -> google.login("race-sub-a", "shared@example.com").getId(),
                () -> google.login("race-sub-b", "shared@example.com").getId()));
        assertThat(results.stream().filter(Long.class::isInstance).count()).isEqualTo(1);
        assertThat(results.stream().filter(AccountException.class::isInstance).map(AccountException.class::cast)
                .map(AccountException::getCode)).containsExactly("GOOGLE_LINK_REQUIRED");
    }

    @Test void concurrentLinksToOneSubjectCannotClaimItTwice() throws Exception {
        User a = local.createUser("link-a@example.com", "private-test-pass", "에이");
        User b = local.createUser("link-b@example.com", "private-test-pass", "비");
        List<Object> results = Together.run(List.of(linkJob(a, "link-race"), linkJob(b, "link-race")));
        checkLinkRace(results, google.login("link-race", null).getId());
    }

    @Test void concurrentLinksToOneUserCannotOverwriteEachOther() throws Exception {
        User user = local.createUser("lock-one@example.com", "private-test-pass", "회원");
        List<Object> results = Together.run(List.of(linkJob(user, "user-race-a"), linkJob(user, "user-race-b")));
        checkLinkRace(results, user.getId());
        assertThat(List.of("user-race-a", "user-race-b").stream().filter(s -> identities.findOwner(key(s)).isPresent()))
                .hasSize(1);
    }

    private Callable<Object> linkJob(User user, String sub) {
        return () -> { google.link(user.getId(), sub, user.getEmail()); return user.getId(); };
    }

    private void checkLinkRace(List<Object> results, long winner) {
        assertThat(results).containsOnlyOnce(winner);
        assertThat(results.stream().filter(AccountException.class::isInstance).map(AccountException.class::cast)
                .map(AccountException::getCode)).containsExactly("GOOGLE_LINK_CONFLICT");
    }

    private static byte[] key(String sub) { return sub.getBytes(US_ASCII); }

    private static void error(int status, String code, Runnable action) {
        assertThatExceptionOfType(AccountException.class).isThrownBy(action::run).satisfies(e -> {
            assertThat(e.getStatus().value()).isEqualTo(status);
            assertThat(e.getCode()).isEqualTo(code);
        });
    }
}

package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.time.LocalDateTime;
import java.util.List;

import com.planner.common.RuleException;
import com.planner.config.PasswordConfig;
import com.planner.support.Together;
import com.planner.user.User;
import com.planner.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@DataJpaTest
@Import({SocialAccountService.class, PasswordConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SocialAccountServiceDbTests {
    @Autowired SocialAccountService accounts;
    @Autowired UserRepository users;

    @Test void verifiedNewUserGetsPrivateAccountAndIdentifiersStayCaseAndProviderSensitive() {
        String email = "new-social@example.com";
        User created = accounts.enroll("naver", "Case", email, accounts.recipient(email));
        assertThat(created.getEmail()).isEqualTo(email);
        assertThat(created.getNickname()).matches("플래너 회원 [1-9][0-9]{3}");
        assertThat(created.getPasswordHash()).startsWith("$2");
        assertThat(created.isEmailVerified()).isTrue();
        assertThat(created.isEmailNotify()).isFalse();
        assertThat(created.getSituation()).isNull();
        assertThat(accounts.findOwner("naver", "case")).isNull();
        assertThat(accounts.findOwner("kakao", "Case")).isNull();
        assertThat(accounts.findOwner("naver", "Case").getId()).isEqualTo(created.getId());
        User linked = accounts.enroll("kakao", "Case", email, accounts.recipient(email));
        assertThat(linked.getId()).isEqualTo(created.getId());
        conflict(() -> accounts.enroll("naver", "other", email, accounts.recipient(email)));
        assertThat(accounts.findOwner("naver", "other")).isNull();
        users.deleteById(created.getId());
        assertThat(accounts.findOwner("naver", "Case")).isNull();
        assertThat(accounts.findOwner("kakao", "Case")).isNull();
        assertThat(accounts.enroll("naver", "Case", email, accounts.recipient(email)).getId())
                .isNotEqualTo(created.getId());
    }

    @Test void existingMemberKeepsPasswordAndDataAndPendingMemberCannotCreateAnotherLink() {
        String email = "old-social@example.com";
        User user = users.save(new User(email, "test-hash", "기존회원"));
        User owner = accounts.enroll("kakao", "subject-a", email, accounts.recipient(email));
        assertThat(owner.getId()).isEqualTo(user.getId());
        assertThat(owner.getNickname()).isEqualTo(user.getNickname());
        assertThat(owner.getPasswordHash()).isEqualTo(user.getPasswordHash());
        var before = accounts.recipient(email);
        LocalDateTime now = LocalDateTime.of(2026, 12, 1, 0, 0);
        owner.requestDeletion(now, now.plusDays(15));
        users.save(owner);
        assertThat(accounts.findOwner("kakao", "subject-a").isDeletionPending()).isTrue();
        var pending = accounts.recipient(email);
        conflict(() -> accounts.enroll("naver", "subject-b", email, before));
        conflict(() -> accounts.enroll("naver", "subject-b", email, pending));
        owner.cancelDeletion();
        users.save(owner);
        conflict(() -> accounts.enroll("naver", "subject-b", email, pending));
        assertThat(accounts.findOwner("naver", "subject-b")).isNull();
    }

    @Test void changedSessionOrReusedEmailDoesNotInheritOldCode() {
        String email = "changed-social@example.com";
        var beforeSignup = accounts.recipient(email);
        User user = users.save(new User(email, "test-hash", "기존회원"));
        conflict(() -> accounts.enroll("naver", "subject-c", email, beforeSignup));
        var beforeLogout = accounts.recipient(email);
        user.logoutAllDevices();
        users.save(user);
        conflict(() -> accounts.enroll("naver", "subject-c", email, beforeLogout));
        var beforeReplacement = accounts.recipient(email);
        users.deleteById(user.getId());
        users.save(new User(email, "new-test-hash", "다른회원"));
        conflict(() -> accounts.enroll("naver", "subject-c", email, beforeReplacement));
        assertThat(accounts.findOwner("naver", "subject-c")).isNull();
    }

    @Test void concurrentClaimsCannotAttachOneSubjectTwiceOrLeaveOrphanMembers() throws Exception {
        String first = "first-social@example.com";
        String second = "second-social@example.com";
        var a = accounts.recipient(first);
        var b = accounts.recipient(second);
        long before = users.count();
        var results = Together.run(List.of(
                () -> accounts.enroll("naver", "same-id", first, a),
                () -> accounts.enroll("naver", "same-id", second, b)));
        assertThat(results.stream().filter(User.class::isInstance)).hasSize(1);
        assertThat(results.stream().filter(RuleException.class::isInstance)).hasSize(1);
        assertThat(users.count()).isEqualTo(before + 1);
        User winner = accounts.findOwner("naver", "same-id");
        assertThat(winner.getEmail()).isIn(first, second);
        assertThat(users.existsByEmail(first.equals(winner.getEmail()) ? second : first)).isFalse();
    }

    private static void conflict(Runnable action) {
        assertThatExceptionOfType(RuleException.class).isThrownBy(action::run)
                .satisfies(e -> assertThat(e.getStatus().value()).isEqualTo(409));
    }
}

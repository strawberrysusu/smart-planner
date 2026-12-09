package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.planner.user.User;

// 가입과 로그인의 실제 동작을 확인한다. MySQL 대신 메모리 속 DB(H2)를 쓴다.
// 테스트끼리 DB를 같이 쓰므로 테스트마다 다른 이메일을 쓴다
@SpringBootTest
@AutoConfigureTestDatabase
class AuthServiceTests {

    @Autowired
    private AuthService authService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void storesHashInsteadOfPassword() {
        User user = authService.createUser("hash@example.com", "plan-test-77", "해시");

        assertThat(user.getPasswordHash()).isNotEqualTo("plan-test-77");
        assertThat(user.getPasswordHash()).startsWith("$2");
        assertThat(user.getPasswordHash()).hasSize(60);
        assertThat(passwordEncoder.matches("plan-test-77", user.getPasswordHash())).isTrue();
    }

    @Test
    void samePasswordGivesDifferentHashes() {
        User first = authService.createUser("salt1@example.com", "plan-test-77", "하나");
        User second = authService.createUser("salt2@example.com", "plan-test-77", "둘");

        assertThat(first.getPasswordHash()).isNotEqualTo(second.getPasswordHash());
    }

    @Test
    void storesEmailInLowerCaseAndTreatsUpperCaseAsSame() {
        User user = authService.createUser("  Mixed@Example.COM ", "plan-test-77", "  섞임  ");

        assertThat(user.getEmail()).isEqualTo("mixed@example.com");
        assertThat(user.getNickname()).isEqualTo("섞임");
        assertThat(authService.emailExists("MIXED@example.com")).isTrue();
        assertThat(authService.emailExists("other@example.com")).isFalse();
    }

    @Test
    void sameEmailCannotBeSavedTwice() {
        authService.createUser("dup@example.com", "plan-test-77", "하나");

        // DB의 "중복 금지" 약속에 걸려서 저장이 실패해야 한다. 컨트롤러는 이 실패를 409 로 바꿔 답한다
        assertThatThrownBy(() -> authService.createUser("DUP@example.com", "plan-test-77", "둘"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void loginReturnsUserOnlyWhenPasswordMatches() {
        User created = authService.createUser("login@example.com", "plan-test-77", "로그인");

        assertThat(authService.login("login@example.com", "plan-test-77").getId()).isEqualTo(created.getId());
        assertThat(authService.login("LOGIN@Example.com ", "plan-test-77").getId()).isEqualTo(created.getId());
        assertThat(authService.login("login@example.com", "wrong-password")).isNull();
        assertThat(authService.login("nobody@example.com", "plan-test-77")).isNull();
        assertThat(authService.login("login@example.com", "a".repeat(100))).isNull();
    }

    @Test
    void findUserReturnsNullForUnknownId() {
        User created = authService.createUser("find@example.com", "plan-test-77", "찾기");

        assertThat(authService.findUser(created.getId()).getEmail()).isEqualTo("find@example.com");
        assertThat(authService.findUser(-1L)).isNull();
    }

}

package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.planner.support.Together;
import com.planner.user.User;
import com.planner.user.UserRepository;

// Codex 13번: 가입 저장이 DB 약속에 걸리면 까닭과 상관없이 전부 "이미 가입된 이메일입니다."(409)로 답했다.
// 이메일이 정말 있을 때만 409 이고, 다른 까닭이면 예외가 그대로 나가서(500) 서버 로그에 원인이 남아야 한다
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class SignupConflictTests {

    @Autowired
    private AuthController authController;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void otherDatabaseProblemsAreNotCalledADuplicateEmail() {
        // 저장할 때 이메일과 상관없는 DB 약속(예: 열 길이)에 걸리는 상황을 흉내 낸다
        AuthService failing = new AuthService(userRepository, passwordEncoder) {
            @Override
            public User createUser(String email, String rawPassword, String nickname) {
                throw new DataIntegrityViolationException("이메일과 상관없는 DB 약속");
            }
        };
        AuthController controller = new AuthController(failing, null, java.time.Clock.systemUTC(),
                java.time.Duration.ofMinutes(30), null);

        assertThatThrownBy(() -> controller.signup(new SignupRequest("conflict-none@example.com", "plan-test-77", "제약")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void sameEmailAtTheSameMomentMakesOneAccount() throws Exception {
        List<Callable<Object>> jobs = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            String nickname = "동시가입" + i;
            jobs.add(() -> authController.signup(new SignupRequest("conflict-race@example.com", "plan-test-77", nickname)));
        }

        List<Object> results = Together.run(jobs);

        List<Integer> statuses = new ArrayList<>();
        for (Object result : results) {
            statuses.add(((ResponseEntity<?>) result).getStatusCode().value());
        }
        assertThat(statuses).containsExactlyInAnyOrder(201, 409, 409, 409);
        assertThat(userRepository.findByEmail("conflict-race@example.com")).isPresent();
    }

}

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

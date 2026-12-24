package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.planner.notification.ReminderMailer;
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

    private static String waitForCode(ReminderMailer mailer) throws Exception {
        for (int i = 0; i < 1000; i++) {
            if (!mailer.outboxMessages().isEmpty()) return mailer.outboxMessages().get(0).code();
            Thread.sleep(10);
        }
        throw new AssertionError("가입 인증번호가 로컬 발송함에 나타나지 않았습니다.");
    }

    @Test
    void otherDatabaseProblemsAreNotCalledADuplicateEmail() throws Exception {
        AuthService failing = new AuthService(userRepository, passwordEncoder) {
            @Override
            User createUserWithPasswordHash(String email, String passwordHash, String nickname) {
                throw new DataIntegrityViolationException("이메일과 상관없는 DB 약속");
            }
        };
        var providers = new DefaultListableBeanFactory();
        ReminderMailer mailer = new ReminderMailer(providers.getBeanProvider(JavaMailSender.class), false, "", true);
        SignupVerificationService verifications = new SignupVerificationService(mailer, passwordEncoder, Clock.systemUTC(),
                40, 150);
        AuthController controller = new AuthController(failing, null, Clock.systemUTC(), Duration.ofMinutes(30), null,
                verifications);
        try {
            var response = controller.signup(new SignupRequest("conflict-none@example.com", "plan-test-77", "제약"),
                    new MockHttpServletRequest());
            assertThat(response.getStatusCode().value()).isEqualTo(200);
            String code = waitForCode(mailer);
            assertThatThrownBy(() -> controller.verifySignup(
                    new AuthController.SignupVerification("conflict-none@example.com", code)))
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            verifications.close();
        }
    }

    @Test
    void sameEmailAtTheSameMomentMakesOneAccount() throws Exception {
        String email = "conflict-race@example.com";
        AuthService auth = new AuthService(userRepository, passwordEncoder);
        List<SignupVerificationService> services = new ArrayList<>();
        List<Callable<Object>> jobs = new ArrayList<>();
        try {
            for (int i = 0; i < 4; i++) {
                var providers = new DefaultListableBeanFactory();
                ReminderMailer mailer = new ReminderMailer(providers.getBeanProvider(JavaMailSender.class), false, "", true);
                SignupVerificationService service = new SignupVerificationService(mailer, passwordEncoder, Clock.systemUTC(),
                        40, 150);
                services.add(service);
                AuthController controller = new AuthController(auth, null, Clock.systemUTC(),
                        Duration.ofMinutes(30), null, service);
                controller.signup(new SignupRequest(email, "plan-test-77", "동시가입" + i), new MockHttpServletRequest());
                String code = waitForCode(mailer);
                jobs.add(() -> controller.verifySignup(new AuthController.SignupVerification(email, code)));
            }
            List<Object> results = Together.run(jobs);
            List<Integer> statuses = new ArrayList<>();
            for (Object result : results) {
                if (result instanceof Throwable) {
                    statuses.add(500);
                } else {
                    statuses.add(((ResponseEntity<?>) result).getStatusCode().value());
                }
            }
            assertThat(statuses).containsExactlyInAnyOrder(201, 409, 409, 409);
            assertThat(userRepository.findByEmail(email)).isPresent();
        } finally {
            for (SignupVerificationService service : services) service.close();
        }
    }

}

// ====================================================================================
// 이 파일 한눈에 보기: SignupConflictTests.java
// ====================================================================================
// [한마디로]
// 회원가입이 "이미 가입된 이메일입니다."(409)로 답해야 할 때와, 그러면 안 될 때를 가려서
// 답하는지 확인하는 테스트예요. 식당으로 치면, "이 자리는 이미 예약됐어요"라고 말해도 되는
// 경우와 그렇게 말하면 거짓말이 되는 경우를 가짜 손님으로 점검하는 거예요.
//
// [왜 필요한가요]
// 가입이 실패한 까닭이 이메일 중복이 아닌데도 늘 "이미 가입된 이메일"이라고 답하면, 사용자는
// 엉뚱한 안내에 속고 개발자는 진짜 원인을 못 찾아요. 또 두 사람이 같은 순간에 같은 이메일로
// 가입해도 계정이 하나만 만들어져야 해요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 이메일과 상관없는 DB 문제로 저장이 실패하면 409 로 덮지 않고 예외를 그대로 던져요.
//   (그러면 서버가 500 으로 답하고 로그에 원인이 남아요.)
// - 같은 이메일로 4명이 동시에 가입하면 한 명만 201(새로 만들었어요), 나머지는 409 예요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → AuthController 의 signup(가입 창구) → AuthService(회원 저장) → UserRepository(DB)
// 동시에 보내는 도구는 test 폴더의 support/Together.java 예요.
//
// [이 파일에 나오는 낯선 말]
// - 409: 이미 있는 것과 부딪혔다는 뜻의 상태 코드예요. 500 은 서버 안에서 고장이 났다는 뜻이에요.
// - DataIntegrityViolationException: DB 의 "겹칠 수 없음" 같은 약속에 걸렸을 때 나는 예외예요.
// - 동시 가입: 같은 순간에 여러 요청이 오는 상황이에요. 먼저 확인하고 나중에 저장하는 사이에
//   다른 요청이 끼어들 수 있어서 따로 점검해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입과 로그인에 관한 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - assertThat, assertThatThrownBy: "결과가 이래야 한다", "이 예외가 나야 한다"고 확인하는 도구
// - Callable: 나중에 실행할 일 하나를 담는 자바 기본 도구. 결과를 돌려줄 수 있어요.
// - Together: 여러 일을 같은 순간에 시작시키는 테스트용 도우미 (support 폴더)
// - PasswordEncoder: 비밀번호를 해시(되돌릴 수 없는 값)로 바꿔 주는 도구
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.planner.notification.ReminderMailer;
import com.planner.support.Together;
import com.planner.user.User;
import com.planner.user.UserRepository;

// Codex 13번: 가입 저장이 DB 약속에 걸리면 까닭과 상관없이 전부 "이미 가입된 이메일입니다."(409)로 답했다.
// 이메일이 정말 있을 때만 409 이고, 다른 까닭이면 예외가 그대로 나가서(500) 서버 로그에 원인이 남아야 한다
//
// 풀어서 쓰면 이래요. 예전에는 가입을 저장하다 DB 약속에 걸리기만 하면 무조건 "이미 가입된
// 이메일"이라고 답했어요. 지금은 이메일이 정말 있을 때만 그렇게 답하고, 다른 까닭이면 예외를
// 숨기지 않고 던져요. 그래서 서버가 500 으로 답하고 로그에 진짜 원인이 남아요.
//
// @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요. 진짜 서버와 같은 부품이 다 떠요.
// @AutoConfigureMockMvc: 가짜 요청을 보내 보는 도구(MockMvc)를 준비해 달라는 이름표예요.
// @AutoConfigureTestDatabase: 진짜 DB 대신 테스트가 끝나면 사라지는 임시 DB(H2)를 쓰라는 이름표예요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class SignupConflictTests {

    // 가입 창구예요. 스프링이 진짜 부품들로 만들어 둔 것을 넣어 줘요(@Autowired).
    // 이 테스트는 가짜 요청 대신 이 창구의 signup 메서드를 직접 불러요.
    @Autowired
    private AuthController authController;

    // 회원 장부(DB)를 읽고 쓰는 창고 담당이에요. 가입이 실제로 저장됐는지 볼 때 써요.
    @Autowired
    private UserRepository userRepository;

    // 비밀번호를 해시로 바꿔 주는 도구예요. 아래에서 가짜 AuthService 를 만들 때 필요해서 받아 둬요.
    @Autowired
    private PasswordEncoder passwordEncoder;

    // ------------------------------------------------------------------------------
    // 테스트: 이메일과 상관없는 DB 문제를 "이미 가입된 이메일"이라고 하지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 저장이 이메일과 상관없는 DB 약속에 걸려 실패하면, 가입 창구는 409 로 답하지
    //   않고 그 예외를 그대로 던져요.
    // [왜 이 테스트가 있나요] 이 약속이 깨지면 열 길이 초과 같은 진짜 문제가 "이미 가입된 이메일"로
    //   가려져서 사용자도 개발자도 원인을 알 수 없어요.
    // [따라가 보기]
    //   1) 저장하는 순간 늘 DB 예외를 던지는 가짜 AuthService 를 만들어요.
    //   2) 그 가짜로 AuthController 를 만들고, 아직 없는 이메일로 signup 을 불러요.
    //   3) 이메일이 이미 있는 게 아니므로 409 가 아니라 예외가 그대로 나와야 해요.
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
        SignupVerificationService verifications = new SignupVerificationService(mailer, passwordEncoder, Clock.systemUTC());
        AuthController controller = new AuthController(failing, null, Clock.systemUTC(), Duration.ofMinutes(30), null,
                verifications);
        try {
            var response = controller.signup(new SignupRequest("conflict-none@example.com", "plan-test-77", "제약"),
                    new MockHttpServletRequest());
            assertThat(response.getStatusCode().value()).isEqualTo(200);
            String code = null;
            for (int i = 0; i < 1000 && code == null; i++) {
                if (!mailer.outboxMessages().isEmpty()) {
                    code = mailer.outboxMessages().get(0).code();
                } else {
                    Thread.sleep(10);
                }
            }
            assertThat(code).isNotNull();
            String verifiedCode = code;
            assertThatThrownBy(() -> controller.verifySignup(
                    new AuthController.SignupVerification("conflict-none@example.com", verifiedCode)))
                    .isInstanceOf(DataIntegrityViolationException.class);
        } finally {
            verifications.close();
        }
    }
    // ------------------------------------------------------------------------------
    // 테스트: 같은 이메일로 같은 순간에 가입해도 계정은 하나만 만들어진다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 같은 이메일로 4명이 동시에 가입하면 201(새로 만들었어요)이 하나, 409 가 셋이고,
    //   장부에는 그 이메일의 회원이 있어요.
    // [왜 이 테스트가 있나요] 먼저 "있나?" 확인하고 나중에 저장하는 사이에 다른 요청이 끼어들면
    //   같은 이메일이 두 번 저장될 수 있어요. DB 의 "겹칠 수 없음" 약속이 이것을 막는지 점검해요.
    // [따라가 보기]
    //   1) 닉네임만 다른 가입 4개를 준비해요. 2) 4개를 같은 순간에 출발시켜요.
    //   3) 상태 코드를 모아 201 하나와 409 셋인지 봐요. 4) 장부에 그 이메일이 있는지 봐요.
    @Test
    void sameEmailAtTheSameMomentMakesOneAccount() throws Exception {
        String email = "conflict-race@example.com";
        AuthService auth = new AuthService(userRepository, passwordEncoder);
        List<SignupVerificationService> services = new ArrayList<>();
        List<AuthController> controllers = new ArrayList<>();
        List<Callable<Object>> jobs = new ArrayList<>();
        try {
            for (int i = 0; i < 4; i++) {
                var providers = new DefaultListableBeanFactory();
                ReminderMailer mailer = new ReminderMailer(providers.getBeanProvider(JavaMailSender.class), false, "", true);
                SignupVerificationService service = new SignupVerificationService(mailer, passwordEncoder, Clock.systemUTC());
                services.add(service);
                AuthController controller = new AuthController(auth, null, Clock.systemUTC(),
                        Duration.ofMinutes(30), null, service);
                controllers.add(controller);
                controller.signup(new SignupRequest(email, "plan-test-77", "동시가입" + i), new MockHttpServletRequest());
                String code = null;
                for (int wait = 0; wait < 1000 && code == null; wait++) {
                    if (!mailer.outboxMessages().isEmpty()) code = mailer.outboxMessages().get(0).code();
                    else Thread.sleep(10);
                }
                assertThat(code).isNotNull();
                String verifiedCode = code;
                jobs.add(() -> controller.verifySignup(new AuthController.SignupVerification(email, verifiedCode)));
            }
            List<Object> results = Together.run(jobs);
            List<Integer> statuses = new ArrayList<>();
            for (Object result : results) {
                if (result instanceof Throwable failure) {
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

package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.planner.user.User;
import com.planner.user.UserRepository;

// 독립 리뷰 A2·D4·E2: 운영 MySQL 의 이메일 칸은 utf8mb4_0900_ai_ci 로 비교해서, 'kím@…'(악센트), 'ｋim@…'(전각),
// 'k​im@…'(보이지 않는 글자)를 모두 'kim@…' 과 같은 이메일로 본다. 로그인 시도 제한은 보낸 글자 그대로를 세므로,
// 이렇게 바꿔 쓴 이메일마다 5번씩 새로 넣어 볼 수 있었다 (내 PC 의 MySQL 에서 확인: 세 가지 모두 그 계정으로 로그인됨).
// 테스트용 H2 는 글자를 그대로 비교해서 이 일이 생기지 않는다. 그래서 MySQL 처럼 비교하는 가짜 회원 창구를 끼워 확인한다.
// 가입은 영문·숫자로 된 이메일만 받으므로, 로그인도 그 모양이 아니면 DB 를 찾아보지 않고 "틀림"(401)으로 답해야 한다
class LoginLookAlikeEmailTests {

    // MySQL utf8mb4_0900_ai_ci 처럼 비교한다: 전각 → 반각, 악센트 떼기, 보이지 않는 글자 지우기, 대소문자 무시
    private static String likeMySql(String email) {
        String folded = Normalizer.normalize(email, Normalizer.Form.NFKD);
        return folded.replaceAll("\\p{M}", "").replaceAll("\\p{Cf}", "").toLowerCase(Locale.ROOT);
    }

    private final PasswordEncoder realEncoder = new BCryptPasswordEncoder(4);
    private final AtomicInteger bcryptChecks = new AtomicInteger();
    private final List<String> lookups = new ArrayList<>();
    private final User kim = new User("kim@example.com", realEncoder.encode("plan-test-77"), "김");

    // 회원 창구 흉내: 이메일 찾기만 MySQL 처럼 하고, 나머지는 쓰지 않는다
    private final UserRepository mySqlLike = (UserRepository) Proxy.newProxyInstance(
            UserRepository.class.getClassLoader(), new Class<?>[] { UserRepository.class }, (proxy, method, args) -> {
                if (method.getName().equals("findByEmail")) {
                    lookups.add((String) args[0]);
                    return likeMySql((String) args[0]).equals(kim.getEmail()) ? Optional.of(kim) : Optional.empty();
                }
                throw new UnsupportedOperationException(method.getName());
            });

    // BCrypt 비교를 몇 번 했는지 센다 (없는 이메일에도 한 번 비교해서 걸리는 시간을 맞추는지 보려고)
    private final PasswordEncoder countingEncoder = new PasswordEncoder() {
        @Override
        public String encode(CharSequence rawPassword) {
            return realEncoder.encode(rawPassword);
        }

        @Override
        public boolean matches(CharSequence rawPassword, String encodedPassword) {
            bcryptChecks.incrementAndGet();
            return realEncoder.matches(rawPassword, encodedPassword);
        }
    };

    private final AuthService authService = new AuthService(mySqlLike, countingEncoder);

    @Test
    void lookAlikeEmailsDoNotReachTheAccount() {
        String[] lookAlikes = { "kím@example.com", "ｋim@example.com", "k​im@example.com", "kim@exämple.com" };
        for (String email : lookAlikes) {
            // 가짜 창구가 MySQL 처럼 김의 줄을 찾아 주는 이메일이다 (예전 코드는 여기서 김으로 로그인됐다)
            assertThat(likeMySql(email)).isEqualTo("kim@example.com");

            lookups.clear();
            bcryptChecks.set(0);
            assertThat(authService.login(email, "plan-test-77")).as(email).isNull();
            // DB 를 찾아보지 않고, 없는 이메일과 똑같이 가짜 값으로 BCrypt 비교를 한 번 한다 (걸리는 시간이 같도록)
            assertThat(lookups).as(email).isEmpty();
            assertThat(bcryptChecks.get()).as(email).isEqualTo(1);
        }
    }

    @Test
    void theRealEmailStillWorks() {
        assertThat(authService.login("kim@example.com", "plan-test-77")).isSameAs(kim);
        assertThat(authService.login("  KIM@Example.com ", "plan-test-77")).isSameAs(kim);
        assertThat(authService.login("kim@example.com", "wrong-pass")).isNull();
        assertThat(lookups).containsExactly("kim@example.com", "kim@example.com", "kim@example.com");
    }

    @Test
    void tooLongOrBrokenEmailsAreAnsweredLikeUnknownOnes() {
        for (String email : new String[] { "a".repeat(95) + "@x.com", "not-an-email", "a@b..com" }) {
            lookups.clear();
            bcryptChecks.set(0);
            assertThat(authService.login(email, "plan-test-77")).isNull();
            assertThat(lookups).isEmpty();
            assertThat(bcryptChecks.get()).isEqualTo(1);
        }
    }

}

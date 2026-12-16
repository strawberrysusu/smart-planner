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

class LoginLookAlikeEmailTests {

    private static String likeMySql(String email) {
        String folded = Normalizer.normalize(email, Normalizer.Form.NFKD);
        return folded.replaceAll("\\p{M}", "").replaceAll("\\p{Cf}", "").toLowerCase(Locale.ROOT);
    }

    private final PasswordEncoder realEncoder = new BCryptPasswordEncoder(4);
    private final AtomicInteger bcryptChecks = new AtomicInteger();
    private final List<String> lookups = new ArrayList<>();
    private final User kim = new User("kim@example.com", realEncoder.encode("plan-test-77"), "김");

    private final UserRepository mySqlLike = (UserRepository) Proxy.newProxyInstance(
            UserRepository.class.getClassLoader(), new Class<?>[] { UserRepository.class }, (proxy, method, args) -> {
                if (method.getName().equals("findByEmail")) {
                    lookups.add((String) args[0]);
                    return likeMySql((String) args[0]).equals(kim.getEmail()) ? Optional.of(kim) : Optional.empty();
                }
                throw new UnsupportedOperationException(method.getName());
            });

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
            assertThat(likeMySql(email)).isEqualTo("kim@example.com");

            lookups.clear();
            bcryptChecks.set(0);
            assertThat(authService.login(email, "plan-test-77")).as(email).isNull();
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

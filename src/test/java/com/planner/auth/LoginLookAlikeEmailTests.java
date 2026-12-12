// ====================================================================================
// 이 파일 한눈에 보기: LoginLookAlikeEmailTests.java
// ====================================================================================
// [한마디로]
// 로그인할 때 "kim@example.com 과 똑같아 보이게 바꿔 쓴 이메일"이 들어와도, 그 회원의 계정으로
// 들어가지 못하는지 확인하는 테스트 파일이에요. 식당으로 치면 "김 손님"의 이름표를 살짝 비튼
// 가짜 이름표를 들고 온 사람이 입장하지 못하는지 점검하는 거예요.
//
// [왜 필요한가요]
// 실제 서버의 DB(MySQL)는 이메일을 비교할 때 악센트(kím), 전각 글자(ｋim), 눈에 보이지 않는 글자를
// 같은 글자로 쳐 줘요. 그런데 로그인 시도 횟수 제한은 보낸 글자 그대로 세요. 그래서 바꿔 쓴
// 이메일마다 5번씩 새로 비밀번호를 넣어 볼 수 있었어요 (독립 리뷰 A2·D4·E2).
// 내 PC 의 MySQL 에서 확인했더니 세 가지 모두 그 계정으로 로그인됐어요.
// 이 테스트가 없으면 같은 틈이 다시 생겨도 아무도 모르고 지나가요.
//
// [사이트에서 언제 실행되나요]
// 이 파일은 사이트에서 실행되지 않아요. 개발자가 테스트를 돌릴 때만 실행돼요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → AuthService(auth 폴더, 로그인 확인) → UserRepository(user 폴더, 회원 장부 창고 담당)
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 바꿔 쓴 이메일은 DB 를 찾아보지 않고 "틀림"(null)으로 답해요.
// - 진짜 이메일은 대소문자나 앞뒤 빈칸이 달라도 정상으로 로그인돼요.
// - 너무 길거나 이메일 모양이 아닌 글자도 없는 이메일과 똑같이 답해요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [이 파일에 나오는 낯선 말]
// - H2: 테스트할 때만 잠깐 쓰는 가벼운 DB 예요. 글자를 그대로 비교해서 이 문제가 안 생겨요.
//   그래서 이 파일은 MySQL 처럼 비교하는 가짜 회원 창구를 직접 만들어 써요.
// - BCrypt: 비밀번호를 되돌릴 수 없는 값(해시)으로 바꾸고 비교하는 도구예요. 일부러 느려요.
// - assertThat(...): "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입과 로그인에 관한 코드와 그 테스트를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// - assertThat: 값이 기대와 같은지 확인하는 줄을 쓰게 해 주는 도구 (AssertJ)
// - Proxy: 인터페이스(약속 목록)만 보고 가짜 구현을 즉석에서 만드는 자바 기본 도구
// - Normalizer: 악센트나 전각 같은 글자를 기본 글자로 풀어 주는 자바 기본 도구
// - AtomicInteger: 몇 번 불렸는지 세는 숫자 상자예요.
// - BCryptPasswordEncoder, PasswordEncoder: 비밀번호를 해시로 바꾸고 비교하는 도구
// - User, UserRepository: 회원 한 명(장부의 한 줄)과, 회원 장부를 다루는 창고 담당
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

// 바꿔 쓴 이메일로 로그인이 안 되는지 확인하는 테스트 모음이에요.
// 스프링을 켜지 않고 필요한 것을 직접 new 로 만들어 써서 빨리 끝나요.
class LoginLookAlikeEmailTests {

    // MySQL(utf8mb4_0900_ai_ci)이 이메일을 비교할 때처럼 글자를 풀어 주는 도우미예요.
    // 전각을 반각으로, 악센트 떼기, 보이지 않는 글자 지우기, 대소문자 무시를 해요.
    // 이 도우미로 풀면 "kím", "ｋim" 이 모두 "kim" 이 돼요. 진짜 DB 가 하는 일을 흉내 낸 거예요.
    // (문법) static 은 객체를 만들지 않고도 쓸 수 있다는 표시, private 은 이 클래스 안에서만 쓴다는 뜻이에요.
    private static String likeMySql(String email) {
        // 글자를 기본 글자와 덧붙은 표시(악센트 등)로 갈라 놔요.
        String folded = Normalizer.normalize(email, Normalizer.Form.NFKD);
        // 덧붙은 표시와 보이지 않는 글자를 지우고 소문자로 바꿔 돌려줘요.
        return folded.replaceAll("\\p{M}", "").replaceAll("\\p{Cf}", "").toLowerCase(Locale.ROOT);
    }

    // 진짜 비밀번호 도구예요. 숫자 4는 계산을 덜 하게 하는 값이라 테스트가 빨리 끝나요.
    // (문법) final 은 한 번 정하면 바꿀 수 없다는 표시예요.
    private final PasswordEncoder realEncoder = new BCryptPasswordEncoder(4);
    // BCrypt 비교를 몇 번 했는지 세는 상자예요.
    private final AtomicInteger bcryptChecks = new AtomicInteger();
    // 가짜 회원 창구가 어떤 이메일로 찾아 달라는 부탁을 받았는지 적어 두는 목록이에요.
    private final List<String> lookups = new ArrayList<>();
    // 장부에 있는 회원 한 명이에요. 이메일은 kim@example.com 이고 비밀번호는 plan-test-77 이에요.
    private final User kim = new User("kim@example.com", realEncoder.encode("plan-test-77"), "김");

    // 가짜 회원 창구예요. 진짜 UserRepository 대신 쓰는데, 이메일 찾기(findByEmail)만 MySQL 처럼
    // 하고 나머지 부탁은 받으면 오류를 내요. 이 테스트에서는 다른 부탁이 올 일이 없어서예요.
    // (문법) -> 는 이름 없이 짧게 쓴 메서드(람다)예요. 창구에 부탁이 올 때마다 이 안이 실행돼요.
    // 1) 부탁을 받은 이메일을 lookups 목록에 적어 둬요.
    // 2) 풀어 쓴 이메일이 김의 이메일과 같으면 김을 돌려주고, 아니면 "없음"을 돌려줘요.
    private final UserRepository mySqlLike = (UserRepository) Proxy.newProxyInstance(
            // Proxy.newProxyInstance 는 UserRepository 모양의 가짜 객체를 만들어요. 부탁(메서드 호출)이 올 때마다 아래 ->  뒤가 실행돼요.
            UserRepository.class.getClassLoader(), new Class<?>[] { UserRepository.class }, (proxy, method, args) -> {
                // 부탁의 이름이 findByEmail(이메일로 찾기)일 때만 일해요. args[0] 이 찾아 달라는 이메일이에요.
                if (method.getName().equals("findByEmail")) {
                    // 어떤 이메일로 찾아 달라는 부탁이 왔는지 적어 둬요.
                    lookups.add((String) args[0]);
                    // 풀어 쓴 이메일이 김의 이메일과 같으면 김을, 아니면 빈 상자(Optional.empty)를 돌려줘요.
                    return likeMySql((String) args[0]).equals(kim.getEmail()) ? Optional.of(kim) : Optional.empty();
                }
                // 다른 부탁은 이 테스트에서 올 일이 없어서, 오면 오류를 내서 알아채게 해요.
                throw new UnsupportedOperationException(method.getName());
            });

    // 비밀번호 도구를 감싼 것이에요. 비교(matches)가 몇 번 불렸는지 세고 실제 일은 진짜 도구에 맡겨요.
    // 없는 이메일에도 가짜 값과 한 번 비교해서 걸리는 시간을 맞추는지 보려고 세는 거예요.
    // (문법) new PasswordEncoder() { ... } 는 이름 없는 즉석 클래스예요. 필요한 두 메서드를 바로 채워 써요.
    private final PasswordEncoder countingEncoder = new PasswordEncoder() {
        // 비밀번호를 해시로 바꾸는 일은 진짜 도구에 그대로 맡겨요.
        @Override
        public String encode(CharSequence rawPassword) {
            return realEncoder.encode(rawPassword);
        }

        @Override
        public boolean matches(CharSequence rawPassword, String encodedPassword) {
            // 비교가 불릴 때마다 센 숫자를 1 올려요.
            bcryptChecks.incrementAndGet();
            // 비교 자체는 진짜 도구가 해요.
            return realEncoder.matches(rawPassword, encodedPassword);
        }
    };

    // 테스트할 대상이에요. 진짜 AuthService 에 가짜 창구와 세는 도구를 끼워서 만들어요.
    // 서버가 켜질 때는 스프링이 해 주는 일을 여기서는 직접 해요.
    private final AuthService authService = new AuthService(mySqlLike, countingEncoder);

    // ------------------------------------------------------------------------------
    // 테스트: 바꿔 쓴 이메일로는 그 계정에 들어가지 못한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 악센트, 전각, 보이지 않는 글자를 섞은 이메일로 로그인하면 DB 를 찾아보지 않고
    // 틀림(null)으로 답해요. 걸리는 시간을 맞추려고 BCrypt 비교는 딱 한 번 해요.
    // [왜 이 테스트가 있나요] 없으면 이메일을 바꿔 쓰는 방법으로 로그인 시도 제한을 피하는 틈이
    // 다시 생겨도 놓쳐요 (예전 코드는 여기서 김으로 로그인됐어요).
    // [따라가 보기]
    //   1) 바꿔 쓴 이메일 네 개를 차례로 로그인에 넣어 봐요.
    //   2) 가짜 창구가 찾은 이메일 목록과 BCrypt 비교 횟수가 비어 있는지 확인해요.
    //   3) 결과가 null 이고, 창구는 한 번도 불리지 않았고, BCrypt 비교는 1번이면 통과예요.
    // (문법) @Test 는 "이 메서드는 테스트"라는 이름표예요. JUnit 이라는 도구가 이 이름표를 찾아 실행해요.
    @Test
    void lookAlikeEmailsDoNotReachTheAccount() {
        // 바꿔 쓴 이메일 네 개예요. 악센트(kím), 전각(ｋim), 보이지 않는 글자가 낀 것, 도메인에 악센트가 낀 것이에요.
        // (문법) String[] 는 글자들을 줄줄이 담는 배열이에요. { } 안에 쉼표로 이어서 적어요.
        String[] lookAlikes = { "kím@example.com", "ｋim@example.com", "k​im@example.com", "kim@exämple.com" };
        // (문법) for (A : B) 는 B 의 항목을 하나씩 꺼내 A 라는 이름으로 부르며 아래를 되풀이해요.
        for (String email : lookAlikes) {
            // 준비 확인: 가짜 창구가 MySQL 처럼 김의 줄을 찾아 주는 이메일이어야 해요.
            // (예전 코드는 여기서 김으로 로그인됐어요.)
            assertThat(likeMySql(email)).isEqualTo("kim@example.com");

        // 앞 차례의 기록을 지워서 이번 차례만 세요.
            lookups.clear();
            bcryptChecks.set(0);
        // 실행: 바꿔 쓴 이메일로 로그인을 해 봐요. 기대하는 답은 null(틀림)이에요.
        // as(email) 은 실패했을 때 어느 이메일 때문인지 알려 주는 표시예요.
            assertThat(authService.login(email, "plan-test-77")).as(email).isNull();
            assertThat(lookups).as(email).isEmpty();
            assertThat(bcryptChecks.get()).as(email).isEqualTo(1);
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 진짜 이메일은 그대로 로그인된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 막는 규칙을 더해도 진짜 이메일은 대소문자와 앞뒤 빈칸이 달라도 로그인되고,
    // 비밀번호가 틀리면 막혀요.
    // [왜 이 테스트가 있나요] 너무 세게 막아서 진짜 회원까지 못 들어오는 실수를 놓치지 않으려고요.
    @Test
    void theRealEmailStillWorks() {
        // 맞는 이메일과 비밀번호는 김(kim)을 그대로 돌려줘요. isSameAs 는 "바로 그 객체"인지 봐요.
        assertThat(authService.login("kim@example.com", "plan-test-77")).isSameAs(kim);
        // 대문자가 섞이고 앞뒤에 빈칸이 있어도 같은 이메일로 보고 김을 돌려줘요.
        assertThat(authService.login("  KIM@Example.com ", "plan-test-77")).isSameAs(kim);
        // 비밀번호가 틀리면 null 이에요.
        assertThat(authService.login("kim@example.com", "wrong-pass")).isNull();
        // 창구가 받은 부탁은 세 번 모두 소문자에 빈칸 없는 kim@example.com 이에요.
        // 로그인 쪽에서 이메일 모양을 맞춘 뒤에 창구로 보낸다는 뜻이에요.
        assertThat(lookups).containsExactly("kim@example.com", "kim@example.com", "kim@example.com");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 너무 길거나 모양이 틀린 이메일은 없는 이메일처럼 답한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 100자를 넘거나 이메일 모양이 아닌 글자는 DB 를 찾아보지 않고 null 로 답하고,
    // BCrypt 비교는 한 번 해요.
    // [왜 이 테스트가 있나요] 가입에서 받지 않는 모양을 로그인에서는 DB 까지 보내면 같은 틈이 열려서요.
    @Test
    void tooLongOrBrokenEmailsAreAnsweredLikeUnknownOnes() {
        // 101자짜리 이메일, @ 가 없는 글자, 점이 두 개 붙은 도메인(a@b..com)이에요.
        // (문법) new String[] { ... } 는 글자 배열을 그 자리에서 만들어요. "a".repeat(95) 는 a 를 95번 이어 붙여요.
        for (String email : new String[] { "a".repeat(95) + "@x.com", "not-an-email", "a@b..com" }) {
            lookups.clear();
            bcryptChecks.set(0);
        // 셋 다 null 로 답해야 해요.
            assertThat(authService.login(email, "plan-test-77")).isNull();
        // 창구는 한 번도 불리지 않아야 해요.
            assertThat(lookups).isEmpty();
        // 가짜 값과의 BCrypt 비교는 한 번이에요.
            assertThat(bcryptChecks.get()).isEqualTo(1);
        }
    }

}

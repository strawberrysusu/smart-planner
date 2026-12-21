// ====================================================================================
// 이 파일 한눈에 보기: LoginAttemptLimiterTests.java
// ====================================================================================
// [한마디로]
// 로그인을 너무 많이 시도하는 사람을 잠시 막는 장치(LoginAttemptLimiter)가 약속대로
// 움직이는지 확인하는 테스트 모음이에요. 가게 입구에서 "같은 번호를 계속 틀리게 대는 손님은
// 잠깐 기다리게 하는" 직원을 점검하는 것과 같아요.
//
// [왜 필요한가요]
// 이 장치가 없으면 남의 비밀번호를 무작정 대입해 보는 사람을 막을 수 없어요. 반대로 너무
// 세게 막으면 정상적인 사람(같은 학원에서 접속한 다른 사람)까지 못 들어와요. 그 균형이
// 깨지지 않았는지 이 테스트가 지켜봐요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 같은 이메일로 5번 시도하면, 첫 시도에서 15분이 지날 때까지 막혀요(IP 가 달라도).
// - 같은 IP 에서 100번 시도하면, 처음 보는 이메일도 막혀요(다른 IP 는 괜찮아요).
// - 한 IP 에서 여러 사람이 한 번씩 틀린 것이 20번쯤 쌓여도 다른 사람은 막히지 않아요.
// - 로그인에 성공하면 그 이메일의 횟수가 지워지고, 성공은 IP 횟수에 쌓이지 않아요.
// - 아주 긴 이메일은 앞 100자가 같으면 같은 이메일로 세요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → LoginAttemptLimiter(시도 횟수를 세는 장치) / TimeConfig(시계 설정의 시간대 값)
// 실제 서비스에서는 AuthController 의 login 메서드가 LoginAttemptLimiter 를 불러요.
//
// [이 파일에 나오는 낯선 말]
// - 시도 제한: 로그인을 너무 자주 시도하는 것을 잠시 막는 규칙이에요.
// - IP: 인터넷에서 접속한 곳을 나타내는 번호예요.
// - Duration: "3분", "15분" 같은 시간의 길이를 담는 자바 기본 도구예요.
// - Clock: 지금 몇 시인지 알려 주는 자바 기본 도구(시계)예요.
// - null: "비어 있음"이에요. 이 파일에서는 "막히지 않았다"는 뜻으로 쓰여요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입, 로그인, 로그아웃에 관한 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - assertThat: "결과가 이래야 한다"고 확인하는 도구
// - Clock, Instant, ZoneId: 시계, 어느 한 순간, 시간대(예: 한국 시간)를 나타내는 자바 기본 도구
// - Test: "이 메서드는 테스트"라는 이름표
// - TimeConfig: 이 프로그램의 시계 설정이 들어 있는 파일이에요. 여기서는 한국 시간대 값만 빌려 써요.
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

import com.planner.config.TimeConfig;

// 로그인 시도 제한의 규칙만 따로 확인한다. 스프링 없이, 손으로 시각을 움직이는 시계를 쓴다
//
// 위에 @SpringBootTest 가 없어요. 스프링을 켜지 않고 장치 하나만 직접 만들어서 점검하니까
// 빠르고, 시계도 마음대로 돌릴 수 있어요. "15분 기다리기"를 진짜로 기다리면 테스트가 안 끝나요.
class LoginAttemptLimiterTests {

    // 테스트에서 시각을 마음대로 앞으로 돌릴 수 있는 시계
    //
    // (문법) class 안에 class 를 또 만든 거예요. 이 테스트 안에서만 쓰는 가짜 시계예요.
    // extends Clock 은 "자바의 시계(Clock)와 같은 일을 할 수 있다"는 뜻이라서, 진짜 시계 자리에
    // 이 가짜 시계를 끼울 수 있어요.
    private static final class MovingClock extends Clock {
        // 가짜 시계가 가리키는 지금 시각이에요. 2026년 12월 9일 0시에서 시작해요.
        private Instant now = Instant.parse("2026-12-09T00:00:00Z");

        // 시계를 주어진 시간만큼 앞으로 돌려요. 예: advance(Duration.ofMinutes(1)) 은 1분 뒤로 가요.
        void advance(Duration duration) {
            now = now.plus(duration);
        }

        // 지금 몇 시냐고 물으면 위의 now 를 알려줘요. 장치는 이 값으로 "얼마나 지났나"를 계산해요.
        @Override
        public Instant instant() {
            return now;
        }

        // 시계가 따르는 시간대예요. 실제 서비스와 같은 한국 시간대(TimeConfig.ZONE)를 써요.
        @Override
        public ZoneId getZone() {
            return TimeConfig.ZONE;
        }

        // Clock 이 반드시 갖춰야 하는 메서드라서 적었어요. 이 테스트에서는 시간대를 바꿀 일이 없어
        // 자기 자신을 그대로 돌려줘요.
        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    // 가짜 시계를 하나 만들어 둬요. 테스트 안에서 clock.advance(...) 로 시각을 돌려요.
    private final MovingClock clock = new MovingClock();
    // 점검할 장치예요. 진짜 시계 대신 위의 가짜 시계를 끼워서 만들어요.
    // 테스트 메서드가 하나 실행될 때마다 이 클래스가 새로 만들어지므로, 테스트마다 깨끗한 상태로
    // 시작해요.
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(clock);

    // ------------------------------------------------------------------------------
    // 테스트: 같은 이메일은 5번 시도하면 첫 시도 후 15분이 지날 때까지 막힌다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 같은 이메일로 5번 시도하면 6번째부터는 IP 가 달라도 막혀요. 막혀 있는 동안의
    //   시도는 세지 않아서, 첫 시도에서 15분이 지나면 바로 풀려요. 다른 이메일은 영향이 없어요.
    // [왜 이 테스트가 있나요] 남의 계정에 비밀번호를 계속 대입해 보는 일을 막되, 막힌 사람이
    //   시간이 지나면 되돌아올 수 있는지 확인해요.
    // [따라가 보기] 1) 1분마다 한 번씩 5번 시도한다(모두 통과) 2) 6번째는 막히고 남은 시간이
    //   10분이다 3) 다른 이메일은 통과한다 4) 9분 59초 뒤엔 1초가 남고, 1초 더 지나면 풀린다
    @Test
    void sameEmailIsBlockedAfterFiveAttemptsUntilWindowEnds() {
        // 1단계. 시도를 5번(EMAIL_LIMIT) 보내요. IP 는 매번 다르게 해서 "IP 가 달라도 센다"를 보여 줘요.
        // (문법) for (int i = 0; i < 5; i++) 은 i 가 0, 1, 2, 3, 4 일 때 안의 줄을 되풀이해요.
        for (int i = 0; i < LoginAttemptLimiter.EMAIL_LIMIT; i++) {
            // checkAndCount 는 "시도를 세고, 막아야 하면 기다릴 시간을 알려 주는" 메서드예요.
            // null 이면 막히지 않았다는 뜻이에요. isNull 은 그것을 확인해요.
            assertThat(limiter.checkAndCount("a@example.com", "1.1.1." + i)).isNull();
            // 가짜 시계를 1분 앞으로 돌려요.
            clock.advance(Duration.ofMinutes(1));
        }

        // 다른 IP 에서 와도 같은 이메일이면 막힌다. 첫 시도에서 15분이 지날 때까지(지금은 5분 지남 → 10분 남음)
        // 2단계. 6번째 시도예요. 막혔다면 "앞으로 얼마나 기다려야 하는지"가 돌아와요.
        Duration wait = limiter.checkAndCount("a@example.com", "9.9.9.9");
        assertThat(wait).isEqualTo(Duration.ofMinutes(10));

        // 다른 이메일은 막히지 않는다
        // 3단계. 이름만 다른 이메일은 따로 세기 때문에 통과해요.
        assertThat(limiter.checkAndCount("b@example.com", "9.9.9.9")).isNull();

        // 막혀 있는 동안의 시도는 세지 않으므로, 첫 시도에서 15분이 지나면 바로 풀린다
        // 4단계. 9분 59초를 더 보내면 15분까지 1초가 남아요.
        clock.advance(Duration.ofMinutes(9).plusSeconds(59));
        assertThat(limiter.checkAndCount("a@example.com", "9.9.9.9")).isEqualTo(Duration.ofSeconds(1));
        // 1초를 더 보내면 정확히 15분이 되어서 막힘이 풀려요.
        clock.advance(Duration.ofSeconds(1));
        assertThat(limiter.checkAndCount("a@example.com", "9.9.9.9")).isNull();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 IP 에서 정해진 횟수를 넘기면, 이메일이 달라도 그 IP 가 막힌다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 한 IP 에서 IP_LIMIT(100)번 시도하면 그다음부터는 처음 보는 이메일도 막혀요.
    //   다른 IP 는 영향이 없어요.
    // [왜 이 테스트가 있나요] 이메일을 계속 바꿔 가며 대입하는 사람은 이메일별 제한(5번)에 안
    //   걸려요. 그런 사람을 IP 기준으로 한 번 더 막는 장치가 필요해요.
    // [따라가 보기] 1) 같은 IP 에서 이메일을 매번 바꿔 100번 시도한다(모두 통과)
    //   2) 101번째는 새 이메일이어도 15분(WINDOW) 기다리라고 나온다 3) 다른 IP 는 통과한다
    @Test
    void sameIpIsBlockedAfterTheIpLimitWithDifferentEmails() {
        // 같은 IP "2.2.2.2" 에서 이메일만 user0, user1, ... 로 바꿔서 100번 시도해요.
        for (int i = 0; i < LoginAttemptLimiter.IP_LIMIT; i++) {
            assertThat(limiter.checkAndCount("user" + i + "@example.com", "2.2.2.2")).isNull();
        }

        // 같은 IP 에서는 처음 보는 이메일도 막힌다
        // 시계를 돌리지 않았으므로, 기다려야 할 시간이 15분(WINDOW) 그대로예요.
        assertThat(limiter.checkAndCount("new@example.com", "2.2.2.2")).isEqualTo(LoginAttemptLimiter.WINDOW);
        // 다른 IP 는 그대로 된다
        assertThat(limiter.checkAndCount("new@example.com", "3.3.3.3")).isNull();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 학원 전체의 오타가 쌓여도 다른 사람은 막히지 않는다
    // ------------------------------------------------------------------------------
    // 독립 리뷰 A3·D7: 한 IP 에서 여러 사람이 한 번씩 틀린 것(반 전체의 오타)이 20번 쌓여도 다른 사람은 막히지 않는다
    //
    // [지키는 약속] 한 IP 에서 서로 다른 20명이 한 번씩 틀려도, 21번째 사람은 막히지 않아요.
    //   IP 한도는 100번이에요.
    // [왜 이 테스트가 있나요] 학원처럼 여러 명이 같은 IP 로 나가면 오타가 한데 쌓여요. 한도가
    //   너무 작으면(예전엔 20번) 아무 잘못 없는 사람이 막혀요. 그 실수가 되돌아오는 것을 막아요.
    // [따라가 보기] 1) 같은 IP 에서 다른 이메일로 20번 시도한다 2) 21번째 다른 사람도 통과한다
    //   3) 한도가 100번으로 정해져 있는지 확인한다
    @Test
    void classroomTyposBelowTheIpLimitDoNotBlockOthers() {
        for (int i = 0; i < 20; i++) {
            assertThat(limiter.checkAndCount("typo" + i + "@example.com", "8.8.8.8")).isNull();
        }
        assertThat(limiter.checkAndCount("innocent@example.com", "8.8.8.8")).isNull();
        // 한도 값(IP_LIMIT)이 몰래 줄어들지 못하게 100 으로 못 박아 둔 확인이에요.
        assertThat(LoginAttemptLimiter.IP_LIMIT).isEqualTo(100);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 로그인에 성공하면 이메일 횟수가 지워지고, IP 횟수에는 쌓이지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 성공하면 그 이메일의 시도 횟수가 지워져요. 또 성공한 시도는 IP 횟수에서도
    //   빠져서, 한 IP 에서 여러 사람이 몇 번이든 성공해도 그 IP 가 막히지 않아요.
    // [왜 이 테스트가 있나요] 4번 틀리고 5번째에 맞힌 사람이 곧바로 막히거나, 학원에서 로그인에
    //   성공한 사람이 많다는 이유로 모두가 막히면 안 돼요.
    // [따라가 보기] 1) 4번 틀리고 5번째 성공을 알린다 2) 그 이메일로 다시 5번 시도해도 모두
    //   통과한다 3) 한 IP 에서 300명이 시도하고 성공해도 계속 통과한다
    @Test
    void successClearsEmailAndDoesNotCountTowardIp() {
        // 4번 틀리고 5번째에 성공 → 이메일 횟수가 지워진다
        for (int i = 0; i < LoginAttemptLimiter.EMAIL_LIMIT - 1; i++) {
            limiter.checkAndCount("c@example.com", "4.4.4.4");
        }
        // 5번째 시도를 세고, "이 시도는 로그인에 성공했다"고 장치에 알려요. loginSucceeded 가 그 메서드예요.
        limiter.checkAndCount("c@example.com", "4.4.4.4");
        limiter.loginSucceeded("c@example.com", "4.4.4.4");
        // 횟수가 지워졌으니 다시 5번까지는 막히지 않아야 해요.
        for (int i = 0; i < LoginAttemptLimiter.EMAIL_LIMIT; i++) {
            assertThat(limiter.checkAndCount("c@example.com", "4.4.4.4")).isNull();
        }

        // 학원처럼 한 IP 에서 여러 사람이 로그인에 성공하는 것은 몇 번이든 막히지 않는다
        // IP 한도의 3배(300명)가 같은 IP 에서 시도하고, 매번 성공을 알려요.
        for (int i = 0; i < LoginAttemptLimiter.IP_LIMIT * 3; i++) {
            String email = "member" + i + "@example.com";
            assertThat(limiter.checkAndCount(email, "5.5.5.5")).isNull();
            limiter.loginSucceeded(email, "5.5.5.5");
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 아주 긴 이메일은 앞 100자가 같으면 같은 이메일로 센다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 100자가 넘는 이메일은 앞 100자만 보고 센다. 뒤만 바꿔서 제한을 피할 수 없어요.
    // [왜 이 테스트가 있나요] 이메일 뒤에 글자를 계속 바꿔 붙이면 매번 "처음 보는 이메일"이 되어
    //   5번 제한을 피할 수 있어요. 또 긴 글자를 무한정 기억하면 메모리가 낭비돼요.
    // [따라가 보기] 1) 앞 100자가 같고 뒤만 다른 이메일로 5번 시도한다(IP 도 매번 다름)
    //   2) 또 다른 뒷부분으로 시도하면 막혀서 null 이 아닌 값(기다릴 시간)이 돌아온다
    @Test
    void veryLongEmailsShareOneRecord() {
        // "x" 를 100번 이은 글자예요. 이메일 앞부분으로 써요.
        String base = "x".repeat(100);
        for (int i = 0; i < LoginAttemptLimiter.EMAIL_LIMIT; i++) {
            // 앞 100자가 같으면 같은 이메일로 센다 (100자가 넘는 이메일은 가입할 수 없다)
            limiter.checkAndCount(base + i + "@example.com", "6.6.6." + i);
        }
        // 5번 채웠으니, 앞 100자가 같은 이메일은 뒷부분이 달라도 막혀요. isNotNull 은 "비어 있지
        // 않다 = 기다려야 한다"는 확인이에요.
        assertThat(limiter.checkAndCount(base + "zzz@example.com", "7.7.7.7")).isNotNull();
    }

}

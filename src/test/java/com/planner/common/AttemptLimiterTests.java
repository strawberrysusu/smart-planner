// ====================================================================================
// 이 파일 한눈에 보기: AttemptLimiterTests.java
// ====================================================================================
// [한마디로]
// AttemptLimiter(시도 횟수를 세는 메모장)가 "정한 시간 안에 정한 횟수까지만"이라는 규칙을
// 지키는지 확인하는 테스트예요. 식당으로 치면, 계산대 옆 메모장이 "5번을 채운 손님은 15분
// 쉬게 한다"는 대로 움직이는지 문을 열기 전에 점검하는 거예요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 정한 횟수(5번)를 채우면 막히고, 막힌 동안은 시도를 세지 않으며, 시간이 지나면 풀려요.
// - 다른 열쇠(다른 사람)의 시도는 따로 세요.
// - forget(기록 지우기)과 undo(한 번 빼기)가 횟수를 제대로 되돌려요.
// - 같은 순간에 50번이 몰려도 세는 것은 5번까지예요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(해 보게 함) → 확인(결과가 약속과 같은지 봄) 순서예요.
// 이 파일은 스프링(서버 전체)을 켜지 않고, 메모장 하나만 만들어서 빠르게 확인해요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → AttemptLimiter.java (확인 대상), Together.java (support 폴더의 테스트 도우미)
//
// [이 파일에 나오는 낯선 말]
// - 열쇠(key): 누구의 시도인지 구별하는 글자예요. 여기서는 "7", "8" 같은 글자를 써요.
// - assertThat(...).isEqualTo(...): "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패(빨간색)해요.
// - isNull(): "비어 있어야 한다"는 확인이에요. 여기서 null 은 "막히지 않았다"는 뜻이에요.
// - Duration: "3분", "15분" 같은 시간의 길이를 담는 자바 기본 도구예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 common 폴더(패키지)에 있어요.
// common 은 여러 기능이 함께 쓰는 도구를 모아 둔 곳이고, 이 파일은 그 도구를 확인해요.
package com.planner.common;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - assertThat: "결과가 이래야 한다"고 확인할 때 쓰는 도구예요 (AssertJ 라는 도구 모음)
// - Clock, Instant, ZoneId: 시계, "한 순간", 시간대를 나타내는 자바 기본 도구
// - Callable: "해야 할 일 하나"를 담아 두는 자바 기본 도구. 결과를 돌려줄 수 있어요
// - Test: "이 메서드는 테스트"라는 이름표 @Test 를 가져와요 (JUnit)
// - TimeConfig: 우리 서버의 한국 시간대 값을 가진 파일이에요 (config 폴더)
// - Together: 여러 일을 거의 같은 순간에 시작시켜 주는 테스트 도우미예요 (support 폴더)
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;

import com.planner.config.TimeConfig;
import com.planner.support.Together;

// AttemptLimiterTests 는 AttemptLimiter 의 규칙만 따로 확인하는 테스트 클래스예요.
// 스프링도 DB 도 켜지 않아요. 대신 손으로 시각을 움직이는 가짜 시계를 넣어서,
// "15분 뒤"를 진짜로 기다리지 않고 바로 확인해요.
class AttemptLimiterTests {

    // MovingClock: 손으로 시각을 움직이는 가짜 시계예요.
    // 진짜 시계는 기다려야만 시간이 가지만, 이 시계는 advance 를 부르면 바로 그만큼 지나요.
    // (문법) class 안에 class 를 또 만든 거예요. 이 테스트 파일 안에서만 쓰려고 안에 뒀어요.
    // (문법) extends Clock 은 "자바의 시계(Clock)와 같은 모양으로 만든다"는 뜻이에요.
    // AttemptLimiter 는 시계가 진짜인지 가짜인지 모르고 똑같이 물어봐요.
    private static final class MovingClock extends Clock {
        // 지금 시각이에요. 처음에는 2026년 12월 9일 0시(세계 표준시)로 정해 둬요.
        // (문법) Instant.parse(...) 는 글자로 적은 시각을 "한 순간" 값으로 바꿔요.
        private Instant now = Instant.parse("2026-12-09T00:00:00Z");

        // 시계를 정한 길이만큼 앞으로 보내요. (예: 1분을 주면 지금 시각이 1분 늦어져요)
        void advance(Duration duration) {
            now = now.plus(duration);
        }

        // 아래 세 메서드는 자바의 Clock 이 "꼭 만들어 두라"고 정해 둔 것들이에요.
        // 이 중 AttemptLimiter 가 시각을 물을 때 쓰는 것은 instant 예요. (지금 시각을 돌려줘요)
        // (문법) @Override 는 "물려받은 설계도의 메서드를 내 방식으로 다시 쓴다"는 표시예요.
        @Override
        public Instant instant() {
            return now;
        }

        // 시계가 쓰는 시간대예요. 우리 서버가 쓰는 한국 시간대(TimeConfig.ZONE)를 그대로 돌려줘요.
        @Override
        public ZoneId getZone() {
            return TimeConfig.ZONE;
        }

        // 시간대만 바꾼 시계를 달라는 요청이 와도, 이 가짜 시계는 자기 자신을 그대로 돌려줘요.
        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    // 가짜 시계 하나와, 그 시계를 쓰는 메모장 하나예요. 테스트마다 새로 만들어져요.
    // "15분에 5번까지"라는 규칙이에요. (Duration.ofMinutes(15) 는 15분이에요)
    private final MovingClock clock = new MovingClock();
    private final AttemptLimiter limiter = new AttemptLimiter(clock, 5, Duration.ofMinutes(15));

    // ------------------------------------------------------------------------------
    // 테스트: 정한 횟수를 채우면 막히고, 정한 시간이 지나야 풀린다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 15분에 5번까지만 되고, 6번째는 막혀요. 막힌 동안은 시도를 세지 않아서
    // 첫 시도에서 15분이 지나면 바로 풀려요. 다른 열쇠는 따로 세요.
    // [왜 이 테스트가 있나요] 이게 깨지면 비밀번호를 끝없이 넣어 볼 수 있거나, 반대로 한 번 막힌
    // 사람이 계속 풀리지 않을 수 있어요.
    // [따라가 보기] 열쇠 "7" 로
    // 1) 1분 간격으로 5번 시도해요. 모두 통과(null)예요. 5분이 흘러 있어요.
    // 2) 6번째는 막혀요. 첫 시도부터 15분 중 5분이 지났으니 10분이 남았다고 돌려줘요.
    // 3) 열쇠 "8" 은 7 과 따로 세므로 첫 시도가 통과해요.
    // 4) 10분을 더 보내면 첫 시도에서 15분이 지나서 7 도 다시 통과해요.
    @Test
    void blocksAfterTheLimitUntilTheWindowEnds() {
        // 처음 5번은 해 볼 수 있어요. 한 번 할 때마다 시계를 1분씩 보내요.
        // (문법) for (int i = 0; i < 5; i++) 은 "i 를 0부터 시작해서 5보다 작은 동안, 한 번 돌 때마다
        // 1씩 올리며 안의 내용을 되풀이한다"예요. 모두 5번 돌아요.
        for (int i = 0; i < 5; i++) {
            // 확인: "7" 의 시도를 세 달라고 했더니(checkAndCount) 비어 있음(null)이 돌아와야 해요.
            // null 은 "막히지 않았고, 이번 시도를 셌다"는 뜻이에요.
            assertThat(limiter.checkAndCount("7")).isNull();
            clock.advance(Duration.ofMinutes(1));
        }
        // 6번째 시도예요. 첫 시도에서 5분이 지났고 15분에 풀리므로 남은 시간은 10분이에요.
        // 막혀 있는 동안은 시도를 세지 않아요.
        assertThat(limiter.checkAndCount("7")).isEqualTo(Duration.ofMinutes(10));
        // waitTime 은 세지 않고 "막혔는지만" 물어보는 메서드예요. 같은 10분이 나와야 해요.
        assertThat(limiter.waitTime("7")).isEqualTo(Duration.ofMinutes(10));
        // 다른 열쇠("8")는 따로 세요. 7 이 막혀 있어도 8 은 첫 시도로 통과해요.
        assertThat(limiter.checkAndCount("8")).isNull();
        // 시계를 10분 보내서 첫 시도부터 15분이 지나게 해요.
        // 그러면 7 의 옛 기록은 시간이 다 된 것이라 다시 통과하고, 막혔는지 물어도 null 이에요.
        clock.advance(Duration.ofMinutes(10));
        assertThat(limiter.checkAndCount("7")).isNull();
        assertThat(limiter.waitTime("7")).isNull();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 기록을 지우면 처음부터 다시 세고, 한 번 빼면 한 번 더 할 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] forget 은 그 열쇠의 기록을 통째로 지우고, undo 는 딱 한 번만 빼요.
    // [왜 이 테스트가 있나요] 비밀번호를 맞힌 사람이 계속 불이익을 받거나(forget), 맞는 초대 코드를
    // 넣은 사람의 횟수가 줄지 않으면(undo) 정상인 사람이 막히기 때문이에요.
    // [따라가 보기]
    // 1) 열쇠 "a" 로 4번 센 뒤 forget 하면 기록이 없어져서 5번이 또 통과하고 6번째에 막혀요.
    // 2) 열쇠 "b" 로 5번을 채운 뒤 undo 하면 4번이 되어서 한 번 더 통과하고, 그다음은 막혀요.
    @Test
    void forgetAndUndo() {
        // 4번 센 뒤에 막히지 않은 상태에서 기록을 지워요.
        for (int i = 0; i < 4; i++) {
            limiter.checkAndCount("a");
        }
        // forget 으로 "a" 의 기록을 지워요.
        limiter.forget("a");
        // 지웠으니 처음부터 다시 세요. 5번이 모두 통과하고, 6번째는 막혀야(isNotNull) 해요.
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.checkAndCount("a")).isNull();
        }
        assertThat(limiter.checkAndCount("a")).isNotNull();

        // 열쇠 "b" 는 5번을 채워서 다음 시도가 막히는 상태로 만들어요.
        for (int i = 0; i < 5; i++) {
            limiter.checkAndCount("b");
        }
        // undo 로 한 번을 빼면 4번이 돼요. 그래서 한 번 더 통과하고, 그다음에는 다시 막혀요.
        limiter.undo("b");
        assertThat(limiter.checkAndCount("b")).isNull();
        assertThat(limiter.checkAndCount("b")).isNotNull();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 순간에 50번 몰려도 세는 것은 5번까지다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 한꺼번에 50번이 와도 통과(센 것)는 정확히 5번, 막힌 것은 45번이에요.
    // 무거운 확인(BCrypt 로 비밀번호 비교하기)을 5번 넘게 하지 않는다는 뜻이에요.
    // [왜 이 테스트가 있나요] 먼저 세지 않으면, 동시에 온 요청이 모두 "아직 횟수가 남았다"고 보고
    // 무거운 확인을 5번 넘게 해 버릴 수 있어요.
    // [따라가 보기]
    // 1) 같은 열쇠 "same" 으로 시도하는 일 50개를 만들어요.
    // 2) Together.run 이 50개를 거의 같은 순간에 출발시켜요.
    // 3) 통과 5개, 막힘 45개가 나와야 해요.
    @Test
    void manyAtTheSameMomentStillStopAtTheLimit() throws Exception {
        // 해야 할 일 50개를 담을 목록이에요. 일 하나는 "시도를 세 보고, 통과면 counted, 막히면 blocked"예요.
        // (문법) throws Exception 은 "안에서 문제가 생길 수 있고, 처리는 부른 쪽에 맡긴다"예요.
        // (문법) () -> ... 는 람다(이름 없이 짧게 쓴 메서드)예요. A ? B : C 는 "A 가 맞으면 B, 아니면 C"예요.
        List<Callable<Object>> jobs = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            jobs.add(() -> limiter.checkAndCount("same") == null ? "counted" : "blocked");
        }
        // 50개를 거의 같은 순간에 출발시키고, 결과를 모아요.
        List<Object> results = Together.run(jobs);
        // counted 만 세면 5, blocked 만 세면 45 여야 해요.
        // (문법) stream().filter(...).count() 는 목록을 하나씩 흘려보내며 조건에 맞는 것만 세는 방법이에요.
        assertThat(results.stream().filter("counted"::equals).count()).isEqualTo(5);
        assertThat(results.stream().filter("blocked"::equals).count()).isEqualTo(45);
    }

}

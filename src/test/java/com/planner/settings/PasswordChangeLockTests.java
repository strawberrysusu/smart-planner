// ====================================================================================
// 이 파일 한눈에 보기: PasswordChangeLockTests.java
// ====================================================================================
// [한마디로]
// 비밀번호를 바꾸는 동안 같은 회원의 다른 일(닉네임 바꾸기 등)이 멈춰 서지 않는지, 그리고
// 동시에 두 곳에서 바꿔도 먼저 바꾼 비밀번호가 덮어써지지 않는지 확인하는 테스트 파일이에요.
// 식당으로 치면, 주방에서 오래 걸리는 손질을 하는 동안 장부 담당이 장부를 쥐고 있지 않은지
// 가짜 손님을 보내서 미리 점검하는 거예요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [왜 필요한가요]
// 예전에는 비밀번호 바꾸기가 회원 줄을 잠근 채로 오래 걸리는 계산(BCrypt)을 했어요.
// 그래서 한 계정이 동시에 몇 번만 보내도 DB 연결이 모두 묶여 다른 사람들의 요청까지 멈췄어요.
// 이 테스트가 없으면 나중에 누가 코드를 고치다가 그 문제를 되살려도 아무도 모르고 지나가요.
//
// [이 파일이 확인하는 것]
// - 비밀번호 확인 계산이 도는 동안에도 같은 회원의 닉네임 바꾸기가 기다리지 않고 끝난다
// - 확인하는 사이 다른 곳에서 비밀번호가 먼저 바뀌면, 늦은 쪽은 아무것도 덮어쓰지 않는다
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → settings 폴더의 SettingsService(tryChangePassword, changePassword, changeNickname 메서드)
// 가짜 회원은 support 폴더의 TestAccounts 로 만들어요.
//
// [이 파일에 나오는 낯선 말]
// - BCrypt: 비밀번호를 해시로 바꾸고 비교하는 방식이에요. 일부러 0.1초쯤 느리게 만들어져 있어요.
// - 해시(hash): 원래 값으로 되돌릴 수 없게 바꾼 값이에요. 비밀번호를 이렇게 바꿔서 저장해요.
// - 회원 줄 잠금: 장부의 그 회원 줄에 "지금 고치는 중" 팻말을 걸어 다른 요청을 기다리게 하는 거예요.
// - 스레드: 한 프로그램 안에서 동시에 일하는 일꾼이에요. 이 파일은 일꾼 둘을 따로 움직여요.
// - CountDownLatch: 신호를 받을 때까지 기다리게 하는 출입문 같은 도구예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 src/test/java 아래 com/planner/settings 폴더에 있어요.
// 설정 화면(닉네임, 비밀번호 등)과 관련된 코드를 모아 둔 폴더예요.
package com.planner.settings;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - assertThat: "결과가 이래야 한다"고 확인하는 도구예요. 다르면 테스트가 실패해요.
// - get: MockMvc 로 보낼 GET("보여 주세요") 요청을 만드는 도구예요.
// - CountDownLatch, ExecutorService, Future: 일꾼(스레드)을 따로 돌리고 기다리는 자바 기본 도구예요.
// - PasswordEncoder: 비밀번호를 해시로 바꾸고 맞는지 비교하는 도구예요.
// - TransactionTemplate: DB 작업을 한 묶음으로 실행해 주는 도구예요.
// - JsonPath: JSON 글자에서 원하는 값만 꺼내는 도구예요.
// - TestAccounts: 테스트용 가짜 회원을 만들고 로그인시켜 주는 우리 도우미예요.
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.planner.label.LabelRepository;
import com.planner.label.PresetLabelRepository;
import com.planner.settings.SettingsService.PasswordChange;
import com.planner.support.TestAccounts;
import com.planner.user.User;
import com.planner.user.UserRepository;

// 독립 리뷰 B5·D11: 비밀번호 바꾸기가 회원 줄을 잠그고 DB 연결을 쥔 채로 BCrypt 를 계산해서,
// 한 계정이 동시에 몇 번만 보내도 DB 연결 5개가 모두 묶여 다른 사람들의 요청까지 멈췄다.
// 이제 BCrypt 는 잠그기 전에 한다. 그래서 BCrypt 가 도는 동안에도 같은 회원 줄을 잠그는 다른 일이 기다리지 않아야 한다.
// BCrypt 가 언제 도는지 정확히 맞추려고, 비교(matches)에 들어가면 알리고 풀어 줄 때까지 기다리는 암호 도구를 끼운다
//
// 쉽게 풀어 쓰면, 위 내용은 이런 뜻이에요.
// - 예전: 장부에 "고치는 중" 팻말을 건 채로 오래 걸리는 손질(BCrypt)을 해서, 다른 주문이 줄줄이 막혔어요.
// - 지금: 손질을 먼저 끝내고 장부는 마지막에 잠깐만 잠가요. 이 파일이 그 약속을 지켜 줘요.
// - 손질이 도는 순간을 정확히 붙잡으려고, 아래의 PausingEncoder 라는 "일부러 멈추는 암호 도구"를 써요.
//
// 아래 세 줄은 스프링이 읽는 이름표(어노테이션)예요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class PasswordChangeLockTests {

    // 아래 @Autowired 필드들은 스프링이 미리 만들어 둔 도구를 이 자리에 넣어 달라는 표시예요.
    // 테스트에서는 우리가 new 로 만들지 않고 스프링이 넣어 줘요.
    // 가짜 요청을 보내는 도구예요. 서버를 실제로 켜지 않고도 요청을 보내 볼 수 있어요.
    @Autowired
    private MockMvc mvc;

    // 회원 표(users)에서 꺼내고 넣는 창고 담당이에요. 테스트 결과를 장부에서 직접 확인할 때 써요.
    @Autowired
    private UserRepository userRepository;

    // 아래 두 개(라벨 창고 담당)는 테스트가 직접 쓰지 않아요.
    // 아래에서 SettingsService 를 직접 만들 때 생성자에 넣어 주려고 받아 둬요.
    @Autowired
    private LabelRepository labelRepository;

    @Autowired
    private PresetLabelRepository presetLabelRepository;

    // 진짜 비밀번호 도구(BCrypt)예요. 느린 도구가 이것을 감싸고, 결과 확인에도 이것을 써요.
    @Autowired
    private PasswordEncoder passwordEncoder;

    // DB 작업을 한 묶음(트랜잭션)으로 실행해 주는 도구예요. 위와 같이 SettingsService 생성자에 넣어 줘요.
    @Autowired
    private TransactionTemplate transactionTemplate;

    // 진짜 설정 담당(주방)이에요. 두 번째 일꾼이 닉네임을 바꿀 때, 그리고 "다른 탭"역을 할 때 써요.
    @Autowired
    private SettingsService settingsService;

    // ------------------------------------------------------------------------------
    // PausingEncoder: 일부러 멈추는 암호 도구
    // ------------------------------------------------------------------------------
    // [하는 일] 진짜 BCrypt 도구를 감싸서, 비밀번호 비교(matches)에 들어가면 "들어왔어요"하고 알린 뒤
    //   풀어 줄 때까지 기다려요. 풀어 주면 진짜 BCrypt 로 비교해요. 테스트가 "BCrypt 가 도는 바로 그 순간"에
    //   다른 일을 시켜 볼 수 있게 해 줘요.
    // [어디서 쓰이나요] 아래 두 테스트가 SettingsService 를 직접 만들 때 진짜 도구 대신 끼워 넣어요.
    // (문법) implements PasswordEncoder 는 "PasswordEncoder 가 할 수 있어야 하는 일(encode, matches)을
    //   이 클래스도 하겠다"는 약속이에요. private static final class 는 이 파일 안에서만 쓰는 작은 클래스예요.
    // 비교(matches)에 들어가면 entered 를 알리고, release 될 때까지 기다린 뒤 진짜 BCrypt 로 비교한다
    private static final class PausingEncoder implements PasswordEncoder {
        // 감싸 둔 진짜 도구예요. 실제 계산은 전부 이것이 해요.
        private final PasswordEncoder real;
        // "비교에 들어왔어요" 신호예요. 숫자 1 짜리 출입문이고, matches 가 시작하면 문을 열어요(countDown).
        private final CountDownLatch entered = new CountDownLatch(1);
        // "이제 계속 가도 돼요" 신호예요. 테스트가 문을 열어 줄 때까지 matches 는 여기서 기다려요.
        private final CountDownLatch release = new CountDownLatch(1);

        // 진짜 도구를 받아서 칸에 넣어 둬요. 아래 테스트들이 new PausingEncoder(passwordEncoder) 로 불러요.
        PausingEncoder(PasswordEncoder real) {
            this.real = real;
        }

        // 새 비밀번호를 해시로 바꾸는 일은 멈추지 않고 진짜 도구에 그대로 맡겨요.
        @Override
        public String encode(CharSequence rawPassword) {
            return real.encode(rawPassword);
        }

        // 비교하는 일에서만 멈춰요. SettingsService 의 tryChangePassword 가 "지금 비밀번호가 맞나"를
        // 확인할 때 이 메서드를 불러요.
        @Override
        public boolean matches(CharSequence rawPassword, String encodedPassword) {
            // 1단계. "비교에 들어왔어요"를 알려요. 테스트가 이 신호를 기다리고 있어요.
            entered.countDown();
            try {
                // 2단계. 테스트가 풀어 줄 때까지 기다려요. 최대 20초만 기다려서, 테스트가 잘못돼도 영원히 멈추지 않아요.
                release.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                // 기다리다 중단 신호를 받으면, 그 신호를 지우지 않고 다시 켜 둔 채로 계속 가요.
                Thread.currentThread().interrupt();
            }
            // 3단계. 풀려나면 진짜 BCrypt 로 비교한 결과를 그대로 돌려줘요.
            return real.matches(rawPassword, encodedPassword);
        }
    }

    // ------------------------------------------------------------------------------
    // userIdOf: 로그인한 회원의 번호 알아내기
    // ------------------------------------------------------------------------------
    // [하는 일] 로그인한 세션(번호표)으로 "내 정보 보기" 요청을 보내고, 응답의 id(회원 번호)를 꺼내요.
    // [받는 것] session = 로그인한 가짜 손님의 번호표 [돌려주는 것] 회원 번호 (예: 7)
    private long userIdOf(MockHttpSession session) throws Exception {
        // mvc.perform(...) 은 가짜 요청을 보내는 줄이에요. get("/api/auth/me") 는 "이 주소로 GET 요청"이고,
        // .session(session) 은 그 요청에 번호표를 들려 보내요. andReturn().getResponse() 는 돌아온 응답이고,
        // getContentAsString() 은 그 내용을 JSON 글자로 읽어요.
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        // JsonPath.read(body, "$.id") 는 JSON 글자에서 id 칸의 값을 꺼내요. "$" 는 JSON 맨 위를 뜻해요.
        // 숫자로 바꿔서(Number) long 으로 돌려줘요.
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 계정의 다른 일은 BCrypt 가 도는 동안 막히지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 비밀번호 바꾸기가 BCrypt 로 비밀번호를 비교하는 동안에는 회원 줄이 잠겨 있지 않아요.
    //   그래서 같은 회원의 닉네임 바꾸기가 기다리지 않고 바로 끝나요. 그리고 두 바꾸기가 모두 장부에 남아요.
    //   (SettingsService 의 tryChangePassword 가 잠금을 마지막에만 잠깐 쓰는 약속이에요.)
    // [왜 이 테스트가 있나요] 잠근 채로 계산하던 옛 방식으로 돌아가면, 닉네임 바꾸기가 3초 안에 못 끝나서
    //   여기서 바로 실패하기 때문이에요.
    // [따라가 보기]
    //   1) 가짜 회원을 만들고 일꾼 둘을 준비해요. 한 일꾼은 일부러 멈추는 도구로 비밀번호 바꾸기를 시작해요.
    //   2) 비교에 들어가서 멈추면, 다른 일꾼이 닉네임을 바꿔요. 3초 안에 끝나야 해요.
    //   3) 멈춘 쪽을 풀어 주면 비밀번호도 바뀌어요. 닉네임과 새 비밀번호가 둘 다 남았는지 장부에서 봐요.
    @Test
    void sameAccountIsNotBlockedWhileBCryptRuns() throws Exception {
        // 준비 1단계. 가짜 회원을 가입, 로그인, 설문까지 마친 상태로 만들고 회원 번호를 알아내요.
        // 비밀번호는 TestAccounts 가 정해 둔 값(아래에서 "지금 비밀번호"로 쓰는 plan-test-77)이에요.
        long id = userIdOf(TestAccounts.surveyed(mvc, "pw-lock-a@example.com", "처음", "STUDENT", "SOLO"));
        // 일부러 멈추는 암호 도구를 만들고, 그것을 끼운 SettingsService 를 직접 만들어요(slow).
        // 진짜 SettingsService(settingsService)와 같은 장부를 보지만, 비밀번호 비교에서만 멈춰요.
        PausingEncoder pausing = new PausingEncoder(passwordEncoder);
        SettingsService slow = new SettingsService(userRepository, labelRepository, presetLabelRepository, pausing,
                transactionTemplate);
        // 일꾼 두 명이 들어 있는 일꾼 풀을 만들어요. 한 일꾼은 비밀번호 바꾸기, 다른 일꾼은 닉네임 바꾸기예요.
        ExecutorService pool = Executors.newFixedThreadPool(2);
        // (문법) try ~ finally 는 중간에 실패해도 finally 안의 정리 코드가 꼭 실행되게 해요.
        try {
            // 실행 1단계. 첫 번째 일꾼에게 비밀번호 바꾸기를 시켜요. 바로 돌아오고, 결과는 change 에 나중에 담겨요.
            // (문법) () -> ... 는 람다예요. "이 일을 해 줘"라고 통째로 건네는 거예요.
            // (문법) Future 는 "나중에 나올 결과를 받을 영수증"이에요. outcome() 은 결과 상자에서 결과 값만 꺼내요.
            Future<PasswordChange> change = pool.submit(() -> slow.tryChangePassword(id, "plan-test-77", "new-pass-x").outcome());
            // 비교에 들어왔다는 신호를 최대 10초 기다려요. 신호가 왔는지(true)를 확인해요.
            assertThat(pausing.entered.await(10, TimeUnit.SECONDS)).isTrue();

            // 비밀번호 바꾸기가 BCrypt 비교 중인데, 같은 회원 줄을 잠그는 닉네임 바꾸기가 기다리지 않고 바로 끝난다.
            // (예전처럼 잠근 채로 계산했다면 여기서 멈췄다가 잠금 대기 시간이 지나 실패한다)
            // 실행 2단계. 두 번째 일꾼에게 닉네임 바꾸기를 시켜요. 진짜 settingsService 를 써요.
            Future<User> rename = pool.submit(() -> settingsService.changeNickname(id, "기다리지않음"));
            // 확인 1단계. 3초 안에 결과가 나와야 해요(넘으면 시간 초과로 실패). 바뀐 닉네임이 맞는지 봐요.
            assertThat(rename.get(3, TimeUnit.SECONDS).getNickname()).isEqualTo("기다리지않음");

            // 멈춰 있던 비교를 풀어 줘요. 이제 비밀번호 바꾸기가 끝까지 가요.
            pausing.release.countDown();
            // 닉네임만 바뀌었고 비밀번호 해시는 그대로이므로 비밀번호 바꾸기도 된다. 두 바뀐 값이 모두 남는다
            // 확인 2단계. 비밀번호 바꾸기 결과가 CHANGED(바꿨어요)인지 봐요.
            assertThat(change.get(20, TimeUnit.SECONDS)).isEqualTo(PasswordChange.CHANGED);
            // 확인 3단계. 장부에서 회원을 다시 꺼내 닉네임과 새 비밀번호가 모두 남았는지 봐요.
            User user = userRepository.findById(id).orElseThrow();
            assertThat(user.getNickname()).isEqualTo("기다리지않음");
            // 새 비밀번호는 해시로 저장되므로, 비교 도구로 맞는지 물어봐요.
            assertThat(passwordEncoder.matches("new-pass-x", user.getPasswordHash())).isTrue();
        } finally {
            // 정리. 테스트가 중간에 실패해도 멈춘 일꾼이 남지 않게 문을 열고 일꾼들을 멈춰요.
            pausing.release.countDown();
            pool.shutdownNow();
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 확인하는 사이 다른 곳에서 바뀐 비밀번호는 덮어쓰지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 비밀번호를 확인하는 사이에 다른 탭이 먼저 비밀번호를 바꿨다면, 늦은 쪽은
    //   CHANGED_ELSEWHERE(그사이 다른 곳에서 바뀌었어요)를 돌려주고 아무것도 바꾸지 않아요.
    //   먼저 바뀐 비밀번호가 그대로 남아요. (컨트롤러는 이 결과를 409 로 답해요.)
    // [왜 이 테스트가 있나요] 잠금 없이 계산하는 대신 "확인한 해시가 그대로인지" 봐야 한다는 규칙이
    //   빠지면, 늦은 쪽이 먼저 바뀐 비밀번호를 조용히 덮어써 버리는 실수를 놓치기 때문이에요.
    // [따라가 보기]
    //   1) 느린 쪽이 비밀번호 비교에 들어가 멈춰요.
    //   2) 그 사이 "다른 탭"이 같은 지금 비밀번호로 new-pass-fast 로 먼저 바꿔요.
    //   3) 느린 쪽을 풀어 주면 해시가 이미 바뀐 것을 보고 CHANGED_ELSEWHERE 로 끝나요.
    //   4) 장부에는 new-pass-fast 만 맞고 new-pass-slow 는 맞지 않아요.
    @Test
    void passwordChangedElsewhereDuringTheCheckIsNotOverwritten() throws Exception {
        // 준비. 위 테스트와 같은 방식으로 가짜 회원과 느린 SettingsService 를 만들어요. (이메일만 달라요)
        long id = userIdOf(TestAccounts.surveyed(mvc, "pw-lock-b@example.com", "둘", "STUDENT", "SOLO"));
        PausingEncoder pausing = new PausingEncoder(passwordEncoder);
        SettingsService slow = new SettingsService(userRepository, labelRepository, presetLabelRepository, pausing,
                transactionTemplate);
        // 이번에는 일꾼이 한 명이면 돼요. "다른 탭" 역할은 이 테스트 본체가 직접 하기 때문이에요.
        ExecutorService pool = Executors.newFixedThreadPool(1);
        try {
            // 실행 1단계. 일꾼에게 느린 비밀번호 바꾸기(new-pass-slow)를 시키고, 비교에 들어가 멈출 때까지 기다려요.
            Future<PasswordChange> change = pool.submit(() -> slow.tryChangePassword(id, "plan-test-77", "new-pass-slow").outcome());
            assertThat(pausing.entered.await(10, TimeUnit.SECONDS)).isTrue();

            // 느린 쪽이 지금 비밀번호를 확인하는 사이, 다른 탭이 같은 지금 비밀번호로 먼저 바꾼다
            // 실행 2단계. 진짜 settingsService 로 먼저 바꿔요. 바뀌면 true 가 돌아와요.
            assertThat(settingsService.changePassword(id, "plan-test-77", "new-pass-fast")).isTrue();

            // 멈춰 있던 느린 쪽을 풀어 줘요.
            pausing.release.countDown();
            // 느린 쪽은 확인한 해시가 이미 바뀐 것을 보고 아무것도 바꾸지 않는다 (먼저 바꾼 비밀번호가 남는다)
            // 확인 1단계. 느린 쪽의 결과가 CHANGED_ELSEWHERE 인지 봐요.
            assertThat(change.get(20, TimeUnit.SECONDS)).isEqualTo(PasswordChange.CHANGED_ELSEWHERE);
            // 확인 2단계. 장부의 해시를 꺼내서, 먼저 바꾼 비밀번호만 맞고 늦은 쪽 비밀번호는 맞지 않는지 봐요.
            String hash = userRepository.findById(id).orElseThrow().getPasswordHash();
            assertThat(passwordEncoder.matches("new-pass-fast", hash)).isTrue();
            assertThat(passwordEncoder.matches("new-pass-slow", hash)).isFalse();
        } finally {
            // 정리. 위 테스트와 같아요.
            pausing.release.countDown();
            pool.shutdownNow();
        }
    }

}

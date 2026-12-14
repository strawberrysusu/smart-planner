// ====================================================================================
// 이 파일 한눈에 보기: GoogleAccountServiceDbTests.java
// ====================================================================================
// [한마디로]
// "Google 계정으로 로그인하기"와 "내 플래너 계정에 Google 계정 연결하기"를 맡은 주방
// (GoogleAccountService)이 DB 와 함께 약속대로 일하는지 확인하는 테스트예요. 식당으로 치면,
// 같은 손님이 이름만 바꿔 와도 같은 회원으로 알아보는지, 남의 자리를 가로채지 못하게 막는지,
// 가짜 손님 여럿이 동시에 몰려와도 장부가 꼬이지 않는지를 점검하는 거예요.
//
// [왜 필요한가요]
// 계정이 엉키면 남의 플래너에 들어가거나, 한 사람이 회원이 둘이 되는 큰 사고가 나요.
// 이 규칙들은 DB 에 실제로 저장하고 동시에 부딪혀 봐야만 확인되는 것이라 따로 점검해 둬요.
//
// [사이트에서 언제 실행되나요]
// 사이트에서는 실행되지 않고 테스트에서만 돌아요. 테스트가 부르는 login 과 link 는 실제로
// 로그인 화면의 "Google로 로그인"과 설정 화면의 Google 계정 연결에서 쓰여요. (GoogleAuthController 가
// 부르고, 화면 쪽은 frontend/src 의 GoogleAuth.tsx 가 맡아요.)
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - Google 로 처음 온 사람은 가입을 확인해야 새 회원이 되고, 이메일은 소문자로 저장돼요. 아직 상황과 용도를
//   고르지 않았고(처음 설문 전), 이메일 알림은 꺼져 있어요. 그 회원은 로그인 비밀번호가 없어서
//   비밀번호로는 못 들어와요.
// - 이미 플래너에 가입한 이메일이면, 그 주인이 직접 로그인해서 연결하기 전에는 Google 로
//   들어올 수 없어요. 연결하면 같은 회원으로 들어와요.
// - Google 쪽 이메일이 바뀌어도 같은 사람(sub 번호)이면 같은 회원이고, 이메일이 없거나 sub 가
//   비어 있으면 400 으로 거절해요.
// - 연결은 이메일이 글자 하나까지 같아야 되고, 이미 맺어진 연결은 어느 쪽도 다른 곳으로 옮길 수 없어요.
// - DB 는 같은 sub 가 두 번, 같은 회원이 두 번 연결되는 것을 스스로 막아요.
// - 동시에 몰려와도 회원은 한 명만 생기고, 진 쪽은 깔끔하게 되돌려져요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(주방의 메서드를 부름) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → auth 폴더의 GoogleAccountService(주방) → GoogleIdentityRepository(연결 장부 창고 담당)
// → 임시 DB(H2). 일반 가입과 로그인은 AuthService, 동시에 출발시키는 도구는 support/Together.java 예요.
//
// [이 파일에 나오는 낯선 말]
// - sub(subject): Google 이 사람마다 붙이는 번호예요. 이메일이 바뀌어도 그대로라서 "같은 사람"의 기준이에요.
// - 연결(link): 이미 있는 플래너 계정에 Google 계정을 이어 붙여서, 앞으로 Google 로도 들어오게 하는 일이에요.
// - 커밋(commit): 트랜잭션(여러 DB 작업의 한 묶음)을 끝까지 마쳐서 장부에 확정하는 일이에요.
// - 동시 요청(경합): 같은 순간에 여러 요청이 같은 것을 차지하려고 부딪히는 상황이에요.
// - 롤백(rollback): 묶음 안의 작업을 전부 없던 일로 되돌리는 일이에요.
// - 409: 이미 있는 것과 부딪혔다는 뜻의 상태 코드예요. 400 은 보낸 내용이 잘못됐다는 뜻이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입과 로그인에 관한 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - US_ASCII: 영어 글자와 숫자만 쓰는 글자 번호표예요. sub 글자를 바이트(컴퓨터가 저장하는 숫자)로 바꿀 때 써요.
// - Assertions.*: assertThat 같은 "결과가 이래야 한다"고 확인하는 도구 모음
// - Callable: 나중에 실행할 일 하나를 담는 자바 기본 도구. 결과를 돌려줄 수 있어요.
// - AccountException: Google 계정 일에서 규칙에 걸릴 때 던지는 예외 (GoogleAccountService 안)
// - PasswordConfig: 비밀번호를 해시로 바꾸는 도구(BCrypt)를 만들어 두는 설정이에요.
// - SettingsService: 설정 화면의 일(닉네임·비밀번호 바꾸기 등)을 맡은 주방이에요.
// - Together: 여러 일을 같은 순간에 시작시키는 테스트용 도우미 (support 폴더)
// - DataJpaTest: DB 와 관련된 부품만 가볍게 켜는 테스트 이름표예요.
import static java.nio.charset.StandardCharsets.US_ASCII;
import static org.assertj.core.api.Assertions.*;

import java.util.List;
import java.util.concurrent.Callable;

import com.planner.auth.GoogleAccountService.AccountException;
import com.planner.config.PasswordConfig;
import com.planner.settings.SettingsService;
import com.planner.support.Together;
import com.planner.user.User;
import com.planner.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

// 실제 계정이나 외부 DB 없이 H2에 커밋까지 수행해 서로 다른 연결의 경합도 확인한다.
//
// 풀어서 쓰면 이래요. 진짜 Google 계정도, 진짜 DB 도 쓰지 않고 임시 DB(H2)만 써요. 그리고 작업을
// 되돌리지 않고 커밋(확정)까지 해요. 그래야 동시에 달려드는 서로 다른 DB 연결끼리의 다툼도
// 실제처럼 확인할 수 있어요.
//
// @DataJpaTest: 스프링 전체 대신 DB 와 관련된 부분(리포지토리 등)만 켜고 임시 DB(H2)를 쓰는 테스트라는
// 이름표예요. 그래서 서비스들은 따로 불러와야 해요.
// @Import: 그 서비스들을 이 테스트에 가져오라는 이름표예요. 여기서는 Google 계정 주방, 일반 가입과
// 로그인 주방(AuthService), 설정 주방, 비밀번호 해시 설정을 가져와요.
// @Transactional(propagation = Propagation.NOT_SUPPORTED): 보통 DataJpaTest 는 테스트 하나가 끝나면
// 저장한 것을 전부 되돌려요. 이 이름표는 "그렇게 감싸지 말고 진짜로 저장하라"는 뜻이에요.
// 저장한 내용은 같은 임시 DB 에 남아요. 그래서 아래 테스트들은 서로 겹치지 않게 이메일과 sub 를
// 테스트마다 다르게 써요.
@DataJpaTest
@Import({GoogleAccountService.class, GooglePairService.class, AuthService.class, SettingsService.class, PasswordConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class GoogleAccountServiceDbTests {
    // 점검 대상인 Google 계정 주방이에요. 스프링이 만들어 둔 것을 넣어 줘요(@Autowired).
    @Autowired GoogleAccountService google;
    @Autowired GooglePairService pairing;
    // Google 연결 장부(sub 번호와 회원의 짝)를 읽고 쓰는 창고 담당이에요.
    @Autowired GoogleIdentityRepository identities;
    // 회원 장부를 읽고 쓰는 창고 담당이에요. 회원 수를 셀 때 써요.
    @Autowired UserRepository users;
    // 이메일과 비밀번호로 가입하고 로그인하는 일반 주방이에요. "원래 있던 회원"을 만들 때 써요.
    @Autowired AuthService local;
    // 설정 화면의 일을 맡은 주방이에요. 비밀번호 바꾸기를 시험할 때 써요.
    @Autowired SettingsService settings;

    // ------------------------------------------------------------------------------
    // 테스트: 처음 온 Google 사용자는 새 회원이 되고, 비밀번호로는 들어올 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 처음 온 Google 사용자가 가입을 확인하면 소문자 이메일의 새 회원이 만들어져요.
    //   그 회원은 닉네임 규칙을 지키고, 상황과 용도는 아직 비어 있고(첫 설문 전), 이메일 알림은 꺼져 있어요.
    //   저장된 비밀번호 칸은 해시 모양이지만, 그 비밀번호를 아는 사람이 없어서 비밀번호 로그인과
    //   비밀번호 바꾸기는 모두 안 돼요.
    // [왜 이 테스트가 있나요] 비밀번호 칸을 비워 두거나 sub 를 비밀번호로 쓰면, Google 로 가입한
    //   회원 계정에 비밀번호로 들어올 수 있는 구멍이 생겨요.
    // [따라가 보기]
    //   1) "New@Example.com" 으로 처음 login 해요. 2) 이메일이 소문자인지, 첫 설문 전 상태인지 봐요.
    //   3) 비밀번호 칸이 BCrypt 해시("$2" 로 시작)인지 봐요.
    //   4) sub 를 비밀번호로 한 로그인과 비밀번호 바꾸기가 둘 다 실패하는지 봐요.
    @Test void newGoogleUserStartsOnboardingWithoutALocalPassword() {
        // 준비와 실행. sub "new-sub", 이메일 "New@Example.com" 의 Google 사용자로 로그인과 가입을 구별해요.
        long before = users.count();
        error(409, "GOOGLE_SIGNUP_REQUIRED", () -> google.login("new-sub", "New@Example.com"));
        assertThat(users.count()).isEqualTo(before);
        User user = google.signup("new-sub", "New@Example.com");
        // (문법) assertThat(값).isEqualTo(기대값) 은 "값이 기대값과 같아야 한다"는 확인이에요. 다르면 실패해요.
        // 이메일은 소문자로 바뀌어 저장돼요.
        assertThat(user.getEmail()).isEqualTo("new@example.com");
        // 닉네임 규칙을 검사하는 SignupValidator.nicknameError 가 null(문제 없음)을 돌려줘야 해요.
        assertThat(SignupValidator.nicknameError(user.getNickname())).isNull();
        // 상황과 용도는 비어 있어요(null). 첫 설문을 아직 하지 않았다는 뜻이에요.
        assertThat(user.getSituation()).isNull();
        assertThat(user.getUseType()).isNull();
        // 이메일 알림은 꺼져 있어요(false).
        assertThat(user.isEmailNotify()).isFalse();
        // 비밀번호 칸에는 해시가 들어 있어요. BCrypt 해시는 "$2" 로 시작해요. 칸이 비어 있지 않다는 확인이에요.
        assertThat(user.getPasswordHash()).startsWith("$2");
        // 비밀번호 칸은 아무도 모르는 무작위 값이에요. sub 를 비밀번호처럼 써도 일반 로그인은 null(실패)이에요.
        assertThat(local.login(user.getEmail(), "new-sub")).isNull();
        // 같은 이유로, 현재 비밀번호가 "new-sub" 라고 우겨서 비밀번호를 바꾸려 해도 false(안 바뀜)예요.
        assertThat(settings.changePassword(user.getId(), "new-sub", "planner-new-password")).isFalse();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 이미 있는 이메일은 주인이 직접 연결하기 전에는 Google 로 들어올 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 플래너에 이미 가입한 이메일로 Google 로그인하면 409 GOOGLE_LINK_REQUIRED 로 막혀요.
    //   그 회원이 자기 계정에서 link 로 연결한 뒤에는 같은 회원으로 들어오고, 연결해도 닉네임과 기존
    //   비밀번호 로그인은 그대로예요. 같은 연결을 한 번 더 해도 오류가 나지 않아요.
    // [왜 이 테스트가 있나요] 이메일만 같다고 바로 들여보내면, 남이 내 이메일로 만든 Google 계정으로
    //   내 플래너에 들어올 수 있어요. 주인이 먼저 로그인해서 연결하는 단계가 그것을 막아요.
    // [따라가 보기]
    //   1) 일반 가입으로 회원을 만들어요. 아직 연결되지 않았는지 봐요.
    //   2) 같은 이메일(대문자 섞음)로 Google login 하면 409 GOOGLE_LINK_REQUIRED, 연결 장부는 비어 있어요.
    //   3) 그 회원 번호로 link 하면 연결이 생겨요. 같은 link 를 한 번 더 해도 괜찮아요.
    //   4) 이제 sub 만으로 login 하면 같은 회원이 오고, 기존 비밀번호 로그인도 여전히 돼요.
    @Test void anExistingEmailCannotLogInUntilItsOwnerLinksIt() {
        // 준비. 일반 방식으로 가입한 "원래 회원"을 만들어요. 비밀번호는 시험용 값이에요.
        User old = local.createUser("owned@example.com", "private-test-pass", "원래이름");
        // 아직 Google 연결이 없어요.
        assertThat(google.isLinked(old.getId())).isFalse();
        // 실행과 확인. 같은 이메일(대소문자만 다름)로 Google 로그인하면 409 와 GOOGLE_LINK_REQUIRED 여야 해요.
        // error 는 아래쪽 도우미 메서드예요. 이 줄이 막혔다는 것은 새 회원이나 연결이 생기지 않았다는 뜻이기도 해요.
        // (문법) () -> ... 는 람다예요. error 가 안의 일을 실행해서 어떤 예외가 나는지 봐요.
        error(409, "GOOGLE_LINK_REQUIRED", () -> google.login("owned-sub", "OWNED@example.com"));
        // 막힌 뒤에도 연결 장부에 "owned-sub" 는 없어요. isEmpty 는 "비어 있다"는 확인이에요.
        // key 는 아래 도우미 메서드로, 글자를 바이트로 바꿔 줘요.
        assertThat(identities.findOwner(key("owned-sub"))).isEmpty();
        // 주인이 로그인한 상태라고 치고 연결해요. 이메일은 대소문자만 달라도 같은 것으로 봐요.
        google.link(old.getId(), "owned-sub", "OWNED@example.com");
        assertThat(google.isLinked(old.getId())).isTrue();
        // 같은 회원이 같은 sub 로 한 번 더 연결해도 오류가 나지 않아요. 같은 회원·같은 sub 의 재시도만 허용하기 때문이에요.
        google.link(old.getId(), "owned-sub", "owned@example.com");
        // 이제 Google 로그인은 이메일 없이 sub 만으로 되고, 원래 회원이 와요.
        User linked = google.login("owned-sub", null);
        assertThat(linked.getId()).isEqualTo(old.getId());
        assertThat(linked.getNickname()).isEqualTo(old.getNickname());
        // 연결해도 기존 비밀번호 로그인은 그대로 돼요.
        assertThat(local.login(old.getEmail(), "private-test-pass").getId()).isEqualTo(old.getId());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 바뀐 이메일로 같은 sub 를 옮길 수 없고, 이메일이 없으면 계정을 만들 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이미 연결된 sub 는 Google 이메일이 다른 회원의 이메일로 바뀌어 와도 처음 그 회원으로만
    //   로그인돼요. 이메일이 없으면(null) 새 계정도 연결도 만들 수 없어요(400 GOOGLE_EMAIL_REQUIRED).
    //   sub 가 비어 있으면 400 GOOGLE_IDENTITY_INVALID 예요.
    // [왜 이 테스트가 있나요] 이메일은 바뀌거나 겹칠 수 있어요. 이메일로 사람을 알아보면, Google 이메일을
    //   남의 플래너 이메일로 바꾸는 것만으로 그 회원이 될 수 있어요.
    // [따라가 보기]
    //   1) sub "stable-sub" 로 처음 가입해요(회원 first). 다른 회원(second)도 일반 가입으로 만들어요.
    //   2) 같은 sub 로 second 의 이메일을 들고 login 해도 first 가 와요. 이메일도 first 의 것 그대로예요.
    //   3) second 에게는 연결이 생기지 않아요.
    //   4) 이메일이 null 이면 login 도 link 도 400 이에요. sub 가 공백이면 다른 400 이에요.
    @Test void changedEmailCannotRetargetTheSameSubjectAndAbsentEmailCannotCreateAnAccount() {
        // 준비. Google 로 가입한 회원 first 와, 일반 가입한 회원 second 를 만들어요.
        User first = google.signup("stable-sub", "first@example.com");
        User second = local.createUser("next@example.com", "private-test-pass", "두번째");
        // 실행. 같은 sub 인데 Google 이 알려 준 이메일이 second 의 것으로 바뀌었다고 해 봐요.
        User result = google.login("stable-sub", second.getEmail());
        // 확인. 사람은 sub 로 알아보므로 first 가 그대로 와요. first 의 이메일도 바뀌지 않아요.
        assertThat(result.getId()).isEqualTo(first.getId());
        assertThat(result.getEmail()).isEqualTo("first@example.com");
        // second 에게는 Google 연결이 생기지 않았어요.
        assertThat(identities.existsByUser_Id(second.getId())).isFalse();
        // 이메일이 없으면(null) 처음 오는 사람의 로그인도, 연결도 400 GOOGLE_EMAIL_REQUIRED 로 막혀요.
        error(400, "GOOGLE_EMAIL_REQUIRED", () -> google.login("missing-email", null));
        error(400, "GOOGLE_EMAIL_REQUIRED", () -> google.link(second.getId(), "missing-email", null));
        // sub 가 공백뿐이면 신원 정보가 올바르지 않다는 400 GOOGLE_IDENTITY_INVALID 예요.
        error(400, "GOOGLE_IDENTITY_INVALID", () -> google.login(" ", first.getEmail()));
        // 막힌 요청들이 연결 장부에 아무것도 남기지 않았는지 봐요.
        assertThat(identities.findOwner(key("missing-email"))).isEmpty();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 연결은 이메일이 정확히 같아야 하고, 맺어진 연결은 어느 쪽도 옮길 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이메일이 비슷하기만 해서는(점 위치, + 뒤의 꼬리표가 다름) 연결되지 않아요(409
    //   GOOGLE_LINK_CONFLICT). 정확히 같은 이메일이면 연결돼요. 이미 연결된 회원은 다른 sub 를 더 붙일
    //   수 없고, 이미 쓰인 sub 는 다른 회원에게 붙일 수 없어요.
    // [왜 이 테스트가 있나요] Gmail 은 점이나 + 꼬리표가 달라도 같은 편지함으로 가요. 그런 "비슷한" 이메일까지
    //   인정하면 다른 사람이 만든 Google 계정이 내 계정에 붙을 틈이 생겨요. 또 연결이 한 번 맺어진 뒤에
    //   다른 곳으로 옮겨지면 계정을 빼앗을 수 있어요.
    // [따라가 보기]
    //   1) 이메일 "two.parts+tag@gmail.com" 의 회원과 다른 회원을 만들어요.
    //   2) 점을 없애거나, 꼬리표를 없애거나, 꼬리표를 바꾼 이메일로 link 하면 모두 409 예요.
    //   3) 정확히 같은 이메일로 link 하면 돼요.
    //   4) 같은 회원이 다른 sub 를 붙이려 하면 409, 다른 회원이 이미 쓰인 sub 를 붙이려 해도 409 예요.
    //   5) 그 sub 로 login 하면 계속 처음 회원이 오고, 막힌 sub 는 장부에 남지 않아요.
    @Test void linkingRequiresExactAddressAndNeitherSideCanBeReassigned() {
        // 준비. 연결 시험용 회원 둘을 일반 방식으로 만들어요.
        User first = local.createUser("two.parts+tag@gmail.com", "private-test-pass", "첫번째");
        User other = local.createUser("other@example.com", "private-test-pass", "다른회원");
        // 실행과 확인. 세 가지 비슷한 이메일을 차례로 link 해 보고, 모두 409 GOOGLE_LINK_CONFLICT 인지 봐요.
        // (문법) for (String alias : 목록) { ... } 는 목록의 값을 하나씩 alias 에 넣어 가며 안을 되풀이해요.
        // List.of(...) 는 값을 묶은 목록을 만드는 자바 기본 도구예요.
        for (String alias : List.of("twoparts+tag@gmail.com", "two.parts@gmail.com", "two.parts+other@gmail.com")) {
            error(409, "GOOGLE_LINK_CONFLICT", () -> google.link(first.getId(), "link-sub", alias));
        }
        // 정확히 같은 이메일이면 연결돼요.
        google.link(first.getId(), "link-sub", first.getEmail());
        // 이미 Google 이 연결된 회원에게 다른 sub 를 붙이려 하면 막혀요.
        error(409, "GOOGLE_LINK_CONFLICT", () -> google.link(first.getId(), "other-sub", first.getEmail()));
        // 다른 회원이 이미 first 에게 연결된 sub 를 자기 것으로 가져가려 해도 막혀요(이메일은 자기 것이라 맞아도).
        error(409, "GOOGLE_LINK_CONFLICT", () -> google.link(other.getId(), "link-sub", other.getEmail()));
        // 이후에도 이 sub 는 first 의 것이에요. other 의 이메일을 들고 와도 first 가 와요.
        assertThat(google.login("link-sub", other.getEmail()).getId()).isEqualTo(first.getId());
        // 막힌 "other-sub" 는 연결 장부에 남지 않았어요.
        assertThat(identities.findOwner(key("other-sub"))).isEmpty();
    }

    // ------------------------------------------------------------------------------
    // 테스트: DB 가 같은 sub 와 같은 회원의 중복 연결을 스스로 막는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] sub 는 대소문자까지 구분해서 서로 다른 번호로 다뤄요. 그리고 DB 는 연결 장부에 같은
    //   sub 를 두 번 넣는 것과 같은 회원을 두 번 넣는 것을 각각 따로 거절해요.
    // [왜 이 테스트가 있나요] 주방(서비스)이 "이미 있나?" 확인하고 나서 저장하는 사이에 다른 요청이 끼어들 수
    //   있어요. 그때 마지막 방어선은 DB 의 "겹칠 수 없음" 약속이에요. 그 약속이 실제로 걸려 있는지 점검해요.
    // [따라가 보기]
    //   1) sub "caseSensitive" 와 "CaseSensitive" 로 각각 login 하면 서로 다른 회원이 생겨요.
    //   2) 일반 가입 회원에게 이미 쓰인 sub "caseSensitive" 를 장부에 직접 넣으면 DB 가 거절해요.
    //   3) 이미 연결된 회원(first)에게 새 sub 를 장부에 직접 넣어도 DB 가 거절해요.
    @Test void databaseRejectsDuplicateSubjectAndDuplicateUserIndependently() {
        // 준비. 글자 크기만 다른 두 sub 로 각각 Google 가입을 하고, 연결 없는 일반 회원도 하나 만들어요.
        User first = google.signup("caseSensitive", "mixed1@example.com");
        User second = google.signup("CaseSensitive", "mixed2@example.com");
        User third = local.createUser("mixed3@example.com", "private-test-pass", "세번째");
        // 두 sub 는 다른 번호로 취급돼서 회원도 따로 생겨요.
        assertThat(second.getId()).isNotEqualTo(first.getId());
        // 서비스를 거치지 않고 장부에 직접 한 줄을 넣어 봐요. saveAndFlush 는 "저장하고 지금 바로 DB 에
        // 반영하라"는 뜻이라, DB 약속에 걸리면 이 자리에서 예외가 나요.
        // (문법) assertThatThrownBy(() -> ...) 는 안의 코드를 실행했을 때 예외가 나와야 통과한다는 확인이에요.
        // 이미 쓰인 sub 를 third 에게 붙이면 "sub 겹침"으로 거절돼요.
        assertThatThrownBy(() -> identities.saveAndFlush(new GoogleIdentity(key("caseSensitive"), third)))
                .isInstanceOf(DataIntegrityViolationException.class);
        // 이미 연결된 first 에게 새 sub 를 붙이면 "회원 겹침"으로 거절돼요.
        assertThatThrownBy(() -> identities.saveAndFlush(new GoogleIdentity(key("unused-sub"), first)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ------------------------------------------------------------------------------
    @Test void concurrentSignupsCreateOneUserAndRejectStaleConfirmations() throws Exception {
        long before = users.count();
        List<Object> results = Together.run(List.of(
                () -> google.signup("signup-race", "race1@example.com").getId(),
                () -> google.signup("signup-race", "race2@example.com").getId(),
                () -> google.signup("signup-race", "race1@example.com").getId()));
        assertThat(results.stream().filter(Long.class::isInstance)).containsExactly(google.login("signup-race", null).getId());
        assertThat(results.stream().filter(AccountException.class::isInstance).map(AccountException.class::cast)
                .map(AccountException::getCode)).containsExactly("GOOGLE_SIGNUP_CONFLICT", "GOOGLE_SIGNUP_CONFLICT");
        assertThat(users.count()).isEqualTo(before + 1);
    }

    @Test void twoSubjectsWithTheSameEmailDoNotShareAUser() throws Exception {
        List<Object> results = Together.run(List.of(
                () -> google.signup("race-sub-a", "shared@example.com").getId(),
                () -> google.signup("race-sub-b", "shared@example.com").getId()));
        assertThat(results.stream().filter(Long.class::isInstance).count()).isEqualTo(1);
        assertThat(results.stream().filter(AccountException.class::isInstance).map(AccountException.class::cast)
                .map(AccountException::getCode)).containsExactly("GOOGLE_SIGNUP_CONFLICT");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 한 sub 를 두 회원이 동시에 연결하려 해도 한 명만 차지한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 서로 다른 두 회원이 같은 sub 를 동시에 link 하면, 한 명은 성공하고 다른 한 명은
    //   409 GOOGLE_LINK_CONFLICT 를 받아요. 그 sub 의 주인은 성공한 회원이에요.
    // [왜 이 테스트가 있나요] sub 하나가 두 계정에 붙으면 한 Google 계정으로 두 사람의 플래너에 들어가요.
    // [따라가 보기]
    //   1) 회원 a, b 를 만들어요. 2) 둘이 같은 sub "link-race" 를 동시에 link 해요.
    //   3) 그 sub 의 주인을 login 으로 알아내고, 결과가 "이긴 사람 한 명 + 충돌 하나"인지 checkLinkRace 로 봐요.
    @Test void concurrentLinksToOneSubjectCannotClaimItTwice() throws Exception {
        // 준비. 연결을 시도할 두 회원을 만들어요.
        User a = local.createUser("link-a@example.com", "private-test-pass", "에이");
        User b = local.createUser("link-b@example.com", "private-test-pass", "비");
        // 실행. 두 회원이 같은 sub 를 같은 순간에 연결해요. linkJob 은 아래 도우미 메서드예요.
        List<Object> results = Together.run(List.of(linkJob(a, "link-race"), linkJob(b, "link-race")));
        // 확인. 이 sub 의 진짜 주인(login 으로 확인)이 한 번만 성공했고, 나머지는 충돌인지 봐요.
        checkLinkRace(results, google.login("link-race", null).getId());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 한 회원이 서로 다른 sub 두 개를 동시에 연결하려 해도 하나만 남는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 한 회원이 sub 두 개를 동시에 link 하면, 하나는 성공하고 하나는 409
    //   GOOGLE_LINK_CONFLICT 를 받아요. 연결 장부에는 둘 중 하나만 남아요(서로를 덮어쓰지 않아요).
    // [왜 이 테스트가 있나요] 두 요청이 "이 회원에게 연결이 없다"를 동시에 확인하고 둘 다 넣으려 하면
    //   한 회원에게 연결이 둘 생길 수 있어요. 회원 줄을 잠그는 방식이 그것을 막는지 점검해요.
    // [따라가 보기]
    //   1) 회원 한 명을 만들어요. 2) 같은 회원이 sub "user-race-a" 와 "user-race-b" 를 동시에 연결해요.
    //   3) 성공한 것 하나와 충돌 하나인지 봐요. 4) 장부에서 두 sub 중 주인이 있는 것이 정확히 하나인지 봐요.
    @Test void concurrentLinksToOneUserCannotOverwriteEachOther() throws Exception {
        // 준비. 연결할 회원 한 명을 만들어요.
        User user = local.createUser("lock-one@example.com", "private-test-pass", "회원");
        // 실행. 같은 회원이 서로 다른 sub 두 개를 동시에 연결해요.
        List<Object> results = Together.run(List.of(linkJob(user, "user-race-a"), linkJob(user, "user-race-b")));
        // 확인 1. 이긴 쪽은 이 회원 한 번이고, 나머지는 충돌이에요.
        checkLinkRace(results, user.getId());
        // 확인 2. 두 sub 중 장부에 주인이 있는 것은 정확히 하나(hasSize(1))예요.
        assertThat(List.of("user-race-a", "user-race-b").stream().filter(s -> identities.findOwner(key(s)).isPresent()))
                .hasSize(1);
    }

    // 테스트가 아니에요. "이 회원이 이 sub 를 자기 이메일로 연결하고, 성공하면 회원 번호를 돌려주는 일"을
    // 하나 만들어 주는 도우미예요. Together.run 에 넘길 일감(Callable)이에요.
    private GoogleNonceStore.PendingLogin differentEmail(String subject) {
        return new GoogleNonceStore.PendingLogin("test", GoogleNonceStore.Purpose.LOGIN, null, null,
                subject, subject + "@example.com", Long.MAX_VALUE);
    }

    @Test void twoGoogleAccountsCannotBothClaimOnePasswordMember() throws Exception {
        var original = local.createUser("direct-race@naver.com", "private-test-pass", "회원");
        long before = users.count();
        List<Object> results = Together.run(List.of(
                () -> google.connect(differentEmail("direct-race-a"), original.getEmail(), "private-test-pass", null).getId(),
                () -> google.connect(differentEmail("direct-race-b"), original.getEmail(), "private-test-pass", null).getId()));
        checkLinkRace(results, original.getId());
        assertThat(List.of("direct-race-a", "direct-race-b").stream().filter(s -> identities.findOwner(key(s)).isPresent()))
                .hasSize(1);
        assertThat(users.count()).isEqualTo(before);
    }

    @Test void simultaneousSignupAndConnectingToExistingMemberHaveOneWinner() throws Exception {
        var existing = local.createUser("original-race@naver.com", "private-test-pass", "회원");
        var pending = differentEmail("direct-signup-race");
        long before = users.count();
        List<Object> results = Together.run(List.of(
                () -> google.connect(pending, existing.getEmail(), "private-test-pass", null).getId(),
                () -> google.signup(pending.subject(), pending.email()).getId()));
        Long winner = google.login(pending.subject(), pending.email()).getId();
        assertThat(results.stream().filter(Long.class::isInstance)).containsExactly(winner);
        assertThat(results.stream().filter(AccountException.class::isInstance).map(AccountException.class::cast)
                .map(AccountException::getCode)).containsExactly(winner.equals(existing.getId())
                        ? "GOOGLE_SIGNUP_CONFLICT" : "GOOGLE_LINK_CONFLICT");
        assertThat(users.count()).isEqualTo(winner.equals(existing.getId()) ? before : before + 1);
        assertThat(local.login(existing.getEmail(), "private-test-pass").getId()).isEqualTo(existing.getId());
    }

    @Test void concurrentPairingCannotReuseAnAccountInEitherRole() throws Exception {
        User first = local.createUser("pair-a@example.com", "private-test-pass", "회원A");
        User second = local.createUser("pair-b@example.com", "private-test-pass", "회원B");
        User third = local.createUser("pair-c@example.com", "private-test-pass", "회원C");
        google.link(first.getId(), "pair-a", first.getEmail());
        google.link(second.getId(), "pair-b", second.getEmail());
        var actor = new LoginSession.Principal(second.getId(), 0, null, null, false);
        List<Object> results = Together.run(List.of(
                () -> pairing.pair(actor, "pair-a", second.getEmail(), "private-test-pass").getId(),
                () -> pairing.pair(actor, "pair-b", third.getEmail(), "private-test-pass").getId()));
        assertThat(results.stream().filter(Long.class::isInstance)).hasSize(1);
        assertThat(results.stream().filter(AccountException.class::isInstance).map(AccountException.class::cast)
                .map(AccountException::getCode)).containsExactly("GOOGLE_PAIR_CONFLICT");
        assertThat(pairing.status(second.getId()).linked()).isTrue();
        assertThat(pairing.status(first.getId()).linked()).isNotEqualTo(pairing.status(third.getId()).linked());
    }

    @Test void rePairDoesNotReviveOldChoicesOrAllowStaleUnpair() {
        User primary = google.signup("pair-again", "pair-again@example.com");
        User alternate = local.createUser("original-pair@example.com", "private-test-pass", "기존회원");
        var actor = new LoginSession.Principal(primary.getId(), 0, null, null, false);
        pairing.pair(actor, "pair-again", alternate.getEmail(), "private-test-pass");
        Long firstId = pairing.status(primary.getId()).pairId();
        var old = new GoogleNonceStore.PendingLogin("test", GoogleNonceStore.Purpose.LOGIN, primary.getId(), firstId, "pair-again", primary.getEmail(), 0);
        assertThat(google.isLinked(alternate.getId())).isTrue();
        pairing.unpair(actor, firstId);
        assertThat(google.isLinked(alternate.getId())).isFalse();
        pairing.pair(actor, "pair-again", alternate.getEmail(), "private-test-pass");
        error(409, "GOOGLE_CHOICE_EXPIRED", () -> pairing.choose(old, "alternate"));
        error(409, "GOOGLE_PAIR_CONFLICT", () -> pairing.unpair(actor, firstId));
        assertThat(pairing.status(primary.getId()).pairId()).isNotNull().isNotEqualTo(firstId);
        assertThat(local.login(alternate.getEmail(), "private-test-pass").getId()).isEqualTo(alternate.getId());
    }

    private Callable<Object> linkJob(User user, String sub) {
        return () -> { google.link(user.getId(), sub, user.getEmail()); return user.getId(); };
    }

    // 테스트가 아니에요. 동시 연결의 결과 목록이 "이긴 한 명 + 충돌 하나"의 모양인지 확인해요.
    // - winner 가 결과 목록에 정확히 한 번 나와야 해요(성공해서 번호를 돌려받은 경우).
    // - 오류 결과를 골라 코드만 모으면 정확히 ["GOOGLE_LINK_CONFLICT"] 하나여야 해요.
    private void checkLinkRace(List<Object> results, long winner) {
        assertThat(results).containsOnlyOnce(winner);
        assertThat(results.stream().filter(AccountException.class::isInstance).map(AccountException.class::cast)
                .map(AccountException::getCode)).containsExactly("GOOGLE_LINK_CONFLICT");
    }

    // 테스트가 아니에요. sub 글자를 영어·숫자용 글자 번호표(US_ASCII)로 바이트로 바꿔요.
    // 연결 장부는 sub 를 이 바이트 모양으로 저장하고, 그래서 대소문자까지 구분돼요.
    private static byte[] key(String sub) { return sub.getBytes(US_ASCII); }

    // 테스트가 아니에요. 주어진 일을 실행했을 때 AccountException 이 나고, 그 상태 번호와 오류 코드가
    // 기대한 것과 같은지 확인해요. (예: 409 와 "GOOGLE_LINK_REQUIRED")
    // (문법) assertThatExceptionOfType(X).isThrownBy(...) 는 "이 일을 하면 X 종류의 예외가 나야 한다"는
    // 확인이고, .satisfies(e -> ...) 는 나온 예외 e 에 대해 이어서 확인할 것들을 적는 자리예요.
    // e.getStatus().value() 는 예외에 담긴 상태 코드 숫자예요.
    private static void error(int status, String code, Runnable action) {
        assertThatExceptionOfType(AccountException.class).isThrownBy(action::run).satisfies(e -> {
            assertThat(e.getStatus().value()).isEqualTo(status);
            assertThat(e.getCode()).isEqualTo(code);
        });
    }
}

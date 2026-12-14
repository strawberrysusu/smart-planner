// ====================================================================================
// 이 파일 한눈에 보기: AuthServiceTests.java
// ====================================================================================
// [한마디로]
// 가입과 로그인을 맡은 주방(AuthService)이 약속대로 일하는지 확인하는 테스트 모음이에요.
// 식당으로 치면, 문을 열기 전에 가짜 손님을 보내서 주방이 제대로 일하는지 미리 점검하는 거예요.
//
// [왜 필요한가요]
// 가입과 로그인 규칙이 조용히 어긋나면(비밀번호가 그대로 저장되거나, 대문자로 적은 이메일로
// 로그인이 안 되는 식으로) 사람이 직접 눌러 보기 전에는 알아채기 어려워요. 이 테스트가
// 코드를 고칠 때마다 자동으로 알려 줘요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 비밀번호는 원래 글자가 아니라 해시(되돌릴 수 없게 바꾼 값)로 저장돼요.
// - 같은 비밀번호여도 사람마다 저장된 해시가 달라요.
// - 이메일은 앞뒤 공백을 떼고 소문자로 바꿔 저장해요. 대문자로 적어도 같은 이메일이에요.
// - 같은 이메일로 두 번 저장할 수 없어요.
// - 로그인은 비밀번호가 맞을 때만 회원을 돌려주고, 아니면 null(비어 있음)을 돌려줘요.
// - 없는 번호로 회원을 찾으면 null 을 돌려줘요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → AuthService(가입·로그인 규칙을 처리하는 주방) → UserRepository(회원 장부 창고 담당)
//
// [이 파일에 나오는 낯선 말]
// - 해시(hash): 원래 값으로 되돌릴 수 없게 바꾼 값이에요. 비밀번호를 이렇게 바꿔서 저장해요.
// - PasswordEncoder: 비밀번호를 해시로 바꾸고, 입력한 것과 저장된 것이 같은지 비교해 주는 도구예요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - H2: 테스트할 때만 잠깐 쓰는 가벼운 DB 예요. 테스트가 끝나면 사라져요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입, 로그인, 로그아웃에 관한 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - assertThat, assertThatThrownBy: "결과가 이래야 한다", "이 일은 실패해야 한다"고 확인하는 도구
// - Test: "이 메서드는 테스트"라는 이름표
// - Autowired: 필요한 객체를 스프링이 넣어 달라는 표시
// - AutoConfigureTestDatabase, SpringBootTest: 아래 클래스 위에서 풀어 써요
// - DataIntegrityViolationException: DB 의 "겹칠 수 없음" 같은 약속을 어겼을 때 나는 예외
// - PasswordEncoder: 위의 [낯선 말]에 풀어 둔 비밀번호 변환·비교 도구
// - User: 회원 한 명(장부의 한 줄)
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.planner.user.User;

// 가입과 로그인의 실제 동작을 확인한다. MySQL 대신 메모리 속 DB(H2)를 쓴다.
// 테스트끼리 DB를 같이 쓰므로 테스트마다 다른 이메일을 쓴다
//
// 풀어 쓰면 이래요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요. 그래서 실제 가게와 거의
//   같은 상태에서 점검해요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
// - 테스트끼리 DB 를 같이 쓰니까, 같은 이메일로 가입하면 서로 부딪혀요. 그래서 테스트마다
//   "hash@example.com", "dup@example.com" 처럼 다른 이메일을 써요.
@SpringBootTest
@AutoConfigureTestDatabase
class AuthServiceTests {

    // 점검할 주방(AuthService)이에요. 직접 만들지 않고 스프링이 만들어 둔 것을 넣어 받아요.
    @Autowired
    private AuthService authService;

    // 저장된 해시가 정말 그 비밀번호의 해시인지 되짚어 볼 때 쓰는 비교 도구예요.
    @Autowired
    private PasswordEncoder passwordEncoder;

    // ------------------------------------------------------------------------------
    // 테스트: 비밀번호는 원래 글자가 아니라 해시로 저장된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 가입하면 DB 에는 비밀번호 원문이 아니라, 되돌릴 수 없게 바꾼 값(해시)이 들어가요.
    // [왜 이 테스트가 있나요] 원문이 그대로 저장되면 DB 가 새어 나갔을 때 모두의 비밀번호가 드러나요.
    // [따라가 보기] 1) 회원을 하나 만든다 2) 저장된 값이 원문과 다른지, 해시 모양인지 본다
    //   3) 원문과 해시를 비교 도구에 넣으면 "같다"고 나오는지 본다
    @Test
    void storesHashInsteadOfPassword() {
        // 준비 겸 실행. 이메일, 비밀번호, 닉네임을 주고 회원을 만들어요. 결과로 저장된 회원이 돌아와요.
        User user = authService.createUser("hash@example.com", "plan-test-77", "해시");

        // 확인. (문법) assertThat(값).isNotEqualTo(기대) 는 "이 값은 기대와 달라야 한다"는 줄이에요.
        // 다르지 않으면 테스트가 실패(빨간색)해요. 여기서는 저장된 값이 원문이 아니어야 해요.
        assertThat(user.getPasswordHash()).isNotEqualTo("plan-test-77");
        // 해시는 "$2" 로 시작하는 약속된 모양이에요. startsWith 는 "이 글자로 시작한다"예요.
        assertThat(user.getPasswordHash()).startsWith("$2");
        // 이 방식의 해시는 늘 60글자예요. hasSize(60) 은 "길이가 60"이라는 확인이에요.
        assertThat(user.getPasswordHash()).hasSize(60);
        // 원문과 저장된 해시를 비교 도구에 넣으면 "같은 비밀번호"라고 나와야 해요.
        assertThat(passwordEncoder.matches("plan-test-77", user.getPasswordHash())).isTrue();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 비밀번호여도 저장된 해시는 사람마다 다르다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 두 사람이 같은 비밀번호를 써도 DB 에 저장된 해시는 서로 달라요.
    // [왜 이 테스트가 있나요] 해시가 같으면 한 명의 비밀번호가 알려질 때 같은 비밀번호를 쓰는
    //   사람을 전부 알 수 있게 돼요.
    // [따라가 보기] 1) 같은 비밀번호로 두 명을 가입시킨다 2) 두 해시가 다른지 본다
    @Test
    void samePasswordGivesDifferentHashes() {
        // 이메일과 닉네임만 다르고 비밀번호는 같은 두 회원이에요.
        User first = authService.createUser("salt1@example.com", "plan-test-77", "하나");
        User second = authService.createUser("salt2@example.com", "plan-test-77", "둘");

        // 두 해시가 달라야 해요.
        assertThat(first.getPasswordHash()).isNotEqualTo(second.getPasswordHash());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 이메일은 소문자로 저장하고, 대문자로 적어도 같은 이메일로 본다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이메일 앞뒤 공백은 떼고 소문자로 바꿔 저장해요. 닉네임도 앞뒤 공백을 떼요.
    //   emailExists(이메일 있는지 묻기)도 대소문자를 가리지 않아요.
    // [왜 이 테스트가 있나요] 이게 깨지면 "Abc@x.com" 과 "abc@x.com" 이 서로 다른 회원으로
    //   가입되거나, 대문자로 적은 사람이 로그인하지 못해요.
    // [따라가 보기] 1) 공백과 대문자가 섞인 값으로 가입한다 2) 저장된 이메일·닉네임이 깔끔한지 본다
    //   3) 대문자로 물어도 "있다", 다른 이메일은 "없다"가 나오는지 본다
    @Test
    void storesEmailInLowerCaseAndTreatsUpperCaseAsSame() {
        // 일부러 앞뒤에 공백을 넣고 대소문자를 섞어서 가입해요.
        User user = authService.createUser("  Mixed@Example.COM ", "plan-test-77", "  섞임  ");

        // 저장된 이메일은 공백이 없는 소문자, 닉네임은 공백이 없는 글자여야 해요.
        assertThat(user.getEmail()).isEqualTo("mixed@example.com");
        assertThat(user.getNickname()).isEqualTo("섞임");
        // 대문자로 물어도 "이미 있다(true)"가 나오고, 가입한 적 없는 이메일은 "없다(false)"여야 해요.
        assertThat(authService.emailExists("MIXED@example.com")).isTrue();
        assertThat(authService.emailExists("other@example.com")).isFalse();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 이메일은 두 번 저장할 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이미 있는 이메일(대문자로 적어도 같은 이메일)로 다시 저장하면 DB 가 거부해요.
    // [왜 이 테스트가 있나요] 서로 동시에 가입을 눌러서 "있는지 확인"을 둘 다 통과하더라도,
    //   마지막 보호선인 DB 가 중복을 막아 주는지 확인해요.
    // [따라가 보기] 1) "dup@example.com" 으로 가입한다 2) "DUP@example.com" 으로 또 가입해 본다
    //   3) DB 가 거부하는 예외가 나는지 본다
    @Test
    void sameEmailCannotBeSavedTwice() {
        authService.createUser("dup@example.com", "plan-test-77", "하나");

        // DB의 "중복 금지" 약속에 걸려서 저장이 실패해야 한다. 컨트롤러는 이 실패를 409 로 바꿔 답한다
        //
        // (문법) () -> ... 는 람다예요. "이 일을 해 보라"는 짧은 메서드를 넘기는 거예요.
        // assertThatThrownBy 는 그 일을 해 보고, 예외(문제가 생겼다는 신호)가 나야 통과시켜요.
        // isInstanceOf 는 나온 예외의 종류가 맞는지 확인해요.
        // 409 는 이미 있는 것과 부딪혔다는 뜻의 응답 번호예요.
        assertThatThrownBy(() -> authService.createUser("DUP@example.com", "plan-test-77", "둘"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 로그인은 비밀번호가 맞을 때만 회원을 돌려준다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이메일과 비밀번호가 맞으면 그 회원을, 아니면 null 을 돌려줘요.
    //   이메일의 대소문자·앞뒤 공백은 가리지 않아요. 너무 긴 비밀번호는 비교하지 않고 거절해요.
    // [왜 이 테스트가 있나요] 틀린 비밀번호로 들어가지는 일, 또는 맞게 쳤는데 못 들어가는 일을
    //   막아요.
    // [따라가 보기] 1) 가입한다 2) 맞는 정보로 로그인하면 같은 회원 번호가 오는지 본다
    //   3) 비밀번호 틀림, 없는 이메일, 100글자 비밀번호는 모두 null 인지 본다
    @Test
    void loginReturnsUserOnlyWhenPasswordMatches() {
        User created = authService.createUser("login@example.com", "plan-test-77", "로그인");

        // 맞는 이메일과 비밀번호면 방금 만든 회원의 번호(id)가 돌아와야 해요.
        assertThat(authService.login("login@example.com", "plan-test-77").getId()).isEqualTo(created.getId());
        // 이메일을 대문자로 적고 끝에 공백을 붙여도 같은 회원이어야 해요.
        assertThat(authService.login("LOGIN@Example.com ", "plan-test-77").getId()).isEqualTo(created.getId());
        // 비밀번호가 틀리면 null(로그인 실패)이에요. isNull 은 "비어 있어야 한다"는 확인이에요.
        assertThat(authService.login("login@example.com", "wrong-password")).isNull();
        // 가입한 적 없는 이메일도 null 이에요.
        assertThat(authService.login("nobody@example.com", "plan-test-77")).isNull();
        // 100글자짜리 비밀번호처럼 너무 긴 것은 비교하지 않고 바로 null 이에요.
        assertThat(authService.login("login@example.com", "a".repeat(100))).isNull();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 없는 회원 번호로 찾으면 null 이 돌아온다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 있는 회원 번호면 그 회원을, 없는 번호면 null 을 돌려줘요.
    // [왜 이 테스트가 있나요] 지워진 회원의 번호표(세션)를 들고 온 사람을 "없는 회원"으로
    //   다루려면, 못 찾았을 때 오류가 아니라 null 이 와야 해요.
    // [따라가 보기] 1) 가입한다 2) 그 번호로 찾으면 이메일이 같은지 본다 3) -1 번은 null 인지 본다
    @Test
    void findUserReturnsNullForUnknownId() {
        User created = authService.createUser("find@example.com", "plan-test-77", "찾기");

        // 있는 번호로 찾으면 방금 만든 회원이 나와야 해요.
        assertThat(authService.findUser(created.getId()).getEmail()).isEqualTo("find@example.com");
        // -1 번 회원은 없어요. 그래서 null 이 와야 해요.
        // (뒤의 L 은 "큰 정수(Long)"라는 표시예요.)
        assertThat(authService.findUser(-1L)).isNull();
    }

}

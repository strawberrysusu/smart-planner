// ====================================================================================
// 이 파일 한눈에 보기: UserRepositoryTests.java
// ====================================================================================
// [한마디로]
// 회원을 DB 의 users 표에 넣고 다시 찾는 창구(UserRepository)가 약속대로 움직이는지 확인하는
// 테스트예요. 식당으로 치면 창고 담당이 장부에 적고 찾아오는 일을 제대로 하는지 점검하는 거예요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 저장한 회원은 이메일로 찾아지고, 저장하지 않은 이메일은 찾아지지 않는다
// - 그 이메일로 가입한 회원이 있는지 true / false 로 알려 준다
// - 저장하면 회원 번호(id)와 가입한 때(createdAt)가 채워진다
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(찾기를 시켜 봄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [이 파일에 나오는 낯선 말]
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요.
// - H2: 테스트할 때만 잠깐 쓰는 가벼운 DB 예요. 테스트가 끝나면 사라져요.
// - 어노테이션: @ 로 시작하는 이름표예요. 붙이면 스프링이 알아서 처리해 줘요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.user 폴더(패키지)에 있어요. 확인 대상인 UserRepository 와 같은 폴더예요.
package com.planner.user;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - assertThat: "결과가 이래야 한다"를 적는 확인 도구 (static import 라서 이름만 쓰면 돼요)
// - Test: "이 메서드는 테스트"라는 이름표(@Test)
// - Autowired: "필요한 객체를 스프링이 넣어 달라"는 이름표(@Autowired)
// - DataJpaTest: DB 와 관련된 부분만 켜서 시험하는 이름표(@DataJpaTest)
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

// users 표에 넣고 찾는 것만 확인한다. 메모리 속 DB(H2)를 쓰고, 테스트가 끝나면 넣은 것은 사라진다
//
// @DataJpaTest: "DB 와 리포지토리 부분만 켜서 시험한다"는 이름표예요. 서버 전체를 켜지 않아서 빨라요.
// 진짜 MySQL 대신 임시 DB(H2)를 쓰고, 테스트 하나가 끝나면 넣은 회원을 되돌려요.
// 그래서 테스트끼리 서로 영향을 주지 않고, 진짜 회원 명단도 건드리지 않아요.
@DataJpaTest
class UserRepositoryTests {

    // 확인 대상인 창고 담당(UserRepository)이에요. 우리가 new 로 만들지 않고 스프링이 넣어 줘요.
    // @Autowired 는 "여기에 알맞은 객체를 스프링이 넣어 달라"는 이름표예요.
    @Autowired
    private UserRepository userRepository;

    // ------------------------------------------------------------------------------
    // 테스트: 저장한 회원은 이메일로 찾아진다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 저장한 이메일로 찾으면 회원이 나오고, 저장한 적 없는 이메일로 찾으면 빈 상자가 나와요.
    // [왜 이 테스트가 있나요] 이게 깨지면 로그인할 때 가입한 회원을 못 찾거나, 없는 사람을 찾았다고 해요.
    // [따라가 보기] 1) 회원 한 명 저장 2) 그 이메일로 찾기: 있음 3) 다른 이메일로 찾기: 없음
    //
    // @Test: "이 메서드는 테스트"라는 이름표예요. 이 이름표가 있어야 IntelliJ 가 돌려 줘요.
    @Test
    void findsSavedUserByEmail() {
        // 준비: 이메일, 비밀번호를 바꾼 값(해시), 닉네임으로 회원 카드를 만들어 users 표에 저장해요.
        // 해시는 원래 값으로 되돌릴 수 없게 바꾼 값인데, 여기서는 아무 글자나 넣은 가짜예요.
        userRepository.save(new User("repo@example.com", "hash-value", "저장소"));

        // 확인 1: 저장한 이메일로 찾으면 값이 들어 있어야 해요.
        // assertThat(결과).isPresent() 는 "결과가 이래야 한다"는 줄이에요. 다르면 테스트가 실패해요.
        // isPresent 는 Optional 상자 안에 값이 있다는 뜻이에요.
        assertThat(userRepository.findByEmail("repo@example.com")).isPresent();
        // 확인 2: 저장한 적 없는 이메일로 찾으면 상자가 비어 있어야 해요. isEmpty 는 "비어 있음"이에요.
        assertThat(userRepository.findByEmail("nobody@example.com")).isEmpty();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 그 이메일로 가입한 회원이 있는지 알려 준다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 저장한 이메일은 true, 저장하지 않은 이메일은 false 로 알려 줘요.
    // [왜 이 테스트가 있나요] 가입할 때 이미 쓰는 이메일인지 막는 데 쓰는 확인이라, 틀리면 중복 가입이 생겨요.
    // [따라가 보기] 1) 회원 한 명 저장 2) 그 이메일: true 3) 다른 이메일: false
    @Test
    void tellsWhetherEmailExists() {
        // 준비: 위와 같은 방식으로 회원 한 명을 저장해요.
        userRepository.save(new User("exists@example.com", "hash-value", "있음"));

        // 확인: 저장한 이메일은 있다(true), 저장하지 않은 이메일은 없다(false)고 해야 해요.
        assertThat(userRepository.existsByEmail("exists@example.com")).isTrue();
        assertThat(userRepository.existsByEmail("nobody@example.com")).isFalse();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 저장하면 회원 번호와 가입한 때가 채워진다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 막 만든 회원은 번호가 없는데, 저장하고 나면 번호(id)와 가입 시각(createdAt)이 있어요.
    // [왜 이 테스트가 있나요] 번호는 DB 가 붙여 주고 가입 시각은 User 가 만들 때 채워요.
    //   이 둘이 비어 있으면 회원을 번호로 찾는 다른 기능들이 모두 틀어져요.
    // [따라가 보기] 1) 회원 저장, 돌아온 카드를 받아 둠 2) 번호가 비어 있지 않은지 3) 가입 시각도 같은지
    @Test
    void fillsIdAndCreatedAt() {
        // 준비와 실행: 저장하면 DB 가 번호를 붙인 카드가 돌아와요. 그 카드를 saved 에 담아 둬요.
        User saved = userRepository.save(new User("id@example.com", "hash-value", "번호"));

        // 확인: 번호와 가입 시각 모두 null(비어 있음)이 아니어야 해요. isNotNull 은 "비어 있지 않음"이에요.
        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getCreatedAt()).isNotNull();
    }

}

// ====================================================================================
// 이 파일 한눈에 보기: UserRepository.java
// ====================================================================================
// [한마디로]
// DB의 users 표(회원 명단)에서 회원을 찾고 저장하는 창구예요.
// 리포지토리(Repository)는 식당의 창고 담당 같은 거예요. 주방(서비스)이 "이 이메일 가진
// 회원 꺼내 줘"라고 하면 장부(DB)에서 찾아 와요.
//
// [왜 필요한가요]
// 이 파일이 없으면 로그인, 가입, 설정 같은 곳에서 회원을 DB에서 꺼낼 방법이 없어요.
// 게다가 여기에는 SQL(DB에 말하는 언어)을 거의 쓰지 않아요. 메서드 이름만 적어 두면 스프링이
// 실제 조회 코드를 만들어 줘서, 적은 줄로 많은 일을 해요.
//
// [사이트에서 언제 실행되나요]
// - 로그인과 가입 때: AuthService 가 이메일로 회원을 찾거나 이미 있는지 확인해요.
// - 설문, 설정, 일정, 목표 같은 곳: 회원 한 줄을 잠그면서 꺼내요 (findByIdForUpdate).
// - 로그인한 사람이 어떤 요청을 보낼 때마다: 문지기(LoginCheckInterceptor)가
//   로그인 판 번호를 확인해요 (findSessionVersion).
//
// [앞뒤로 이어지는 파일]
// AuthService, SettingsService, SurveyService 등(주방) → 이 파일 → DB의 users 표
// 꺼낸 결과는 User.java 카드 한 장으로 돌아와요.
//
// [이 파일에 나오는 낯선 말]
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 다른 곳에 있어요.
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요. 메서드 이름을 규칙대로
//   지으면 스프링이 SQL 을 대신 만들어 줘요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
// - 잠금(락): 한 줄을 쓰는 동안 다른 요청이 같은 줄을 건드리지 못하게 막는 거예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.user 폴더(패키지)에 있어요. 회원 한 명에 대한 것들을 모아 둔 곳이에요.
package com.planner.user;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자 (자바 기본 도구)
// - JpaRepository: 저장, 조회, 삭제 같은 기본 일을 미리 갖춰 둔 스프링의 리포지토리 약속
// - Lock, LockModeType: "찾으면서 그 줄을 잠가 달라"는 부탁에 쓰는 도구
// - Query, Param: 직접 적은 조회문과, 그 안에 끼워 넣을 값에 이름을 붙이는 도구
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

// users 표에서 읽고 쓰는 창구. 메서드 이름만 적으면 실제 조회 코드는 스프링이 만들어 준다
//
// (문법) public interface UserRepository extends JpaRepository<User, Long> 을 읽으면
// - interface: 코드 없이 "할 수 있는 일의 목록"만 적는 약속이에요.
// - extends JpaRepository: 저장, 번호로 찾기, 지우기 같은 기본 기능을 물려받아요.
// - <User, Long>: 다루는 카드는 User 이고, 그 카드의 번호(id)는 Long(큰 정수)이라는 뜻이에요.
// 스프링이 서버를 켤 때 이 약속을 읽고 실제로 일하는 객체를 알아서 만들어 줘요.
public interface UserRepository extends JpaRepository<User, Long> {

    // 이메일로 회원 한 명을 찾는다. 없을 수도 있어서 Optional 로 감싸서 준다
    //
    // 메서드 이름이 findBy + Email 이라서 스프링이 "email 칸이 같은 줄을 찾는다"로 읽어요.
    // 예: findByEmail("a@example.com") 은 그 이메일의 회원이 있으면 그 카드가 든 상자를,
    // 없으면 빈 상자를 돌려줘요.
    Optional<User> findByEmail(String email);

    // 그 이메일로 가입한 회원이 이미 있는지 알려 준다
    // existsBy + Email 이라서 "있으면 true, 없으면 false"를 돌려줘요. 가입할 때 중복 확인에 써요.
    boolean existsByEmail(String email);

    // 회원 한 명을 찾으면서 그 줄을 잠근다. 잠근 동안 같은 줄을 잠그려는 다른 요청은 끝날 때까지 기다린다.
    // 같은 회원의 설문이 거의 동시에 두 번 들어와도 하나씩 차례로 처리되게 하려고 쓴다
    //
    // @Lock(LockModeType.PESSIMISTIC_WRITE): "찾으면서 그 줄을 잠가 달라"는 이름표예요.
    // 다른 요청이 같은 줄을 쓰려면 이 요청이 끝날 때까지 기다려야 해요.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    // @Query: 이름 규칙에 맡기지 않고 조회문을 직접 적는 이름표예요. "User 중에서 id 가 :id 인 것"이라는
    // 뜻이에요. :id 자리에는 아래 괄호 안의 id 값이 들어가요.
    @Query("select u from User u where u.id = :id")
    // @Param("id"): 위 조회문의 :id 자리에 이 값을 넣으라는 표시예요.
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    // 이 회원의 로그인 판 번호만 읽는다 (비어 있으면 0). 회원이 없으면 비어 있다.
    // 문지기 2(LoginCheckInterceptor)가 요청마다 세션에 적힌 번호와 비교할 때 쓴다 (회원 번호로 바로 찾는 가벼운 읽기)
    //
    // coalesce(값, 0) 은 "값이 비어 있으면 0 으로 바꿔 줘"라는 뜻이에요. 카드 전체가 아니라 번호
    // 하나만 읽어서 가벼워요. 로그인 판 번호가 무엇인지는 User.java 의 sessionVersion 에 적어 뒀어요.
    @Query("select coalesce(u.sessionVersion, 0) from User u where u.id = :id")
    Optional<Integer> findSessionVersion(@Param("id") Long id);

}

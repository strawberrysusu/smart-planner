package com.planner.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

// users 표에서 읽고 쓰는 창구. 메서드 이름만 적으면 실제 조회 코드는 스프링이 만들어 준다
public interface UserRepository extends JpaRepository<User, Long> {

    // 이메일로 회원 한 명을 찾는다. 없을 수도 있어서 Optional 로 감싸서 준다
    Optional<User> findByEmail(String email);

    // 그 이메일로 가입한 회원이 이미 있는지 알려 준다
    boolean existsByEmail(String email);

    // 회원 한 명을 찾으면서 그 줄을 잠근다. 잠근 동안 같은 줄을 잠그려는 다른 요청은 끝날 때까지 기다린다.
    // 같은 회원의 설문이 거의 동시에 두 번 들어와도 하나씩 차례로 처리되게 하려고 쓴다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") Long id);

    // 이 회원의 로그인 판 번호만 읽는다 (비어 있으면 0). 회원이 없으면 비어 있다.
    // 문지기 2(LoginCheckInterceptor)가 요청마다 세션에 적힌 번호와 비교할 때 쓴다 (회원 번호로 바로 찾는 가벼운 읽기)
    @Query("select coalesce(u.sessionVersion, 0) from User u where u.id = :id")
    Optional<Integer> findSessionVersion(@Param("id") Long id);

}

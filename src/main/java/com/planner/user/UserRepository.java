package com.planner.user;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

// users 표에서 읽고 쓰는 창구. 메서드 이름만 적으면 실제 조회 코드는 스프링이 만들어 준다
public interface UserRepository extends JpaRepository<User, Long> {

    // 이메일로 회원 한 명을 찾는다. 없을 수도 있어서 Optional 로 감싸서 준다
    Optional<User> findByEmail(String email);

    // 그 이메일로 가입한 회원이 이미 있는지 알려 준다
    boolean existsByEmail(String email);

}

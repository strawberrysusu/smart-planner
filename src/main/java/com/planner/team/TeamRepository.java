package com.planner.team;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

// teams 표에서 읽고 쓰는 창구
public interface TeamRepository extends JpaRepository<Team, Long> {

    Optional<Team> findByInviteCode(String inviteCode);

    boolean existsByInviteCode(String inviteCode);

}

package com.planner.team;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

public interface TeamRepository extends JpaRepository<Team, Long> {

    Optional<Team> findByInviteCode(String inviteCode);

    @Query("select t.id from Team t where t.inviteCode = :code")
    Optional<Long> findIdByInviteCode(@Param("code") String code);

    boolean existsByInviteCode(String inviteCode);

    // 들어가기도 초대 코드로 팀 번호를 먼저 찾은 뒤 이것으로 잠근다. 두 일이 같은 순서로 잠가야 서로 기다리다 멈추지 않는다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Team t where t.id = :id")
    Optional<Team> findByIdForUpdate(@Param("id") Long id);

}

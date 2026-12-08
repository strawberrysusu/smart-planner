package com.planner.team;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

// teams 표에서 읽고 쓰는 창구
public interface TeamRepository extends JpaRepository<Team, Long> {

    Optional<Team> findByInviteCode(String inviteCode);

    boolean existsByInviteCode(String inviteCode);

    // 팀 한 줄을 찾으면서 잠근다. 같은 팀에 들어오기·나가기가 동시에 오면 하나씩 차례로 처리된다.
    // (마지막 팀원이 나가며 팀을 지우는 동안 누가 들어오면, 나가기가 끝난 뒤 "그런 팀 없음"으로 보게 된다)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Team t where t.id = :id")
    Optional<Team> findByIdForUpdate(@Param("id") Long id);

    // 초대 코드로 팀을 찾으면서 잠근다 (팀에 들어갈 때)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Team t where t.inviteCode = :inviteCode")
    Optional<Team> findByInviteCodeForUpdate(@Param("inviteCode") String inviteCode);

}

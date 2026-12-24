package com.planner.team;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamMemberRepository extends JpaRepository<TeamMember, Long> {

    // 팀을 고르지 않은 요청은 가장 먼저 들어간 팀으로 본다
    Optional<TeamMember> findFirstByUserIdOrderByJoinedAtAscIdAsc(Long userId);

    List<TeamMember> findByUserIdOrderByJoinedAtAscIdAsc(Long userId);

    Optional<TeamMember> findByTeamIdAndUserId(Long teamId, Long userId);

    boolean existsByUserId(Long userId);

    long countByUserId(Long userId);

    List<TeamMember> findByTeamIdOrderByJoinedAtAscIdAsc(Long teamId);

    long countByTeamId(Long teamId);

    List<TeamMember> findByTeamIdIn(Collection<Long> teamIds);

}

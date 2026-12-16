package com.planner.team;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TeamMemberRepository extends JpaRepository<TeamMember, Long> {

    Optional<TeamMember> findByUserId(Long userId);

    List<TeamMember> findByTeamIdOrderByJoinedAtAscIdAsc(Long teamId);

    long countByTeamId(Long teamId);

}

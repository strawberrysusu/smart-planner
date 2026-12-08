package com.planner.team;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

// team_members 표에서 읽고 쓰는 창구
public interface TeamMemberRepository extends JpaRepository<TeamMember, Long> {

    // 이 회원이 들어가 있는 팀 (없으면 비어 있다)
    Optional<TeamMember> findByUserId(Long userId);

    // 한 팀의 팀원들을 들어온 순서대로
    List<TeamMember> findByTeamIdOrderByJoinedAtAscIdAsc(Long teamId);

    // 한 팀에 남은 팀원 수
    long countByTeamId(Long teamId);

}

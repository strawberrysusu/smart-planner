// ====================================================================================
// 이 파일 한눈에 보기: TeamMemberRepository.java
// ====================================================================================
// [한마디로]
// team_members 표에서 팀원 카드(TeamMember)를 꺼내고 넣는 창고 담당이에요.
// 코드는 메서드 이름만 적혀 있어요. 실제 일은 스프링이 해 줘요.
//
// [왜 필요한가요]
// 이 파일이 없으면 TeamService 가 DB 에서 팀원을 찾을 방법이 없어요.
//
// [앞뒤로 이어지는 파일]
// TeamService(주방)가 이 파일의 메서드를 불러요 → 이 파일 → DB 의 team_members 표
//
// [이 파일에 나오는 낯선 말]
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 스프링이 만들어 줘요.
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡아요. 메서드 이름을 규칙대로 지으면
//   스프링이 SQL(DB 에 말하는 언어)을 대신 만들어 줘요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
// ====================================================================================

// 이 파일은 com/planner/team 폴더(패키지)에 있어요.
package com.planner.team;

// [가져오기(import)]
// - JpaRepository: 저장, 한 줄 찾기, 지우기 같은 기본 일을 이미 갖춘 창고 담당의 뼈대

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

// team_members 표에서 읽고 쓰는 창구
// JpaRepository<TeamMember, Long>: "다루는 카드는 TeamMember, 번호(id)의 종류는 Long(큰 정수)"이라는 뜻이에요.
// 이렇게만 적어도 저장(save)과 지우기(delete) 같은 기본 일은 스프링이 만들어 줘요.
public interface TeamMemberRepository extends JpaRepository<TeamMember, Long> {

    // 이 회원이 들어가 있는 팀 (없으면 비어 있다)
    // 이름을 "findBy + 열 이름(UserId)"으로 지으면 "user_id 가 이 값인 줄을 찾아라"가 돼요.
    // 회원은 팀 하나에만 있으니 결과는 한 줄이거나 없어요. 그래서 Optional 에 담아 돌려줘요.
    Optional<TeamMember> findByUserId(Long userId);

    // 한 팀의 팀원들을 들어온 순서대로
    // 이름 뜻: 팀 번호가 이 값인 줄들을, 들어온 시각(JoinedAt) 오름차순, 같으면 번호(Id) 오름차순으로.
    List<TeamMember> findByTeamIdOrderByJoinedAtAscIdAsc(Long teamId);

    // 한 팀에 남은 팀원 수
    // count 로 시작하면 줄을 세어 줘요. 마지막 팀원이 나갈 때 0 이면 팀을 지우는 데 써요.
    long countByTeamId(Long teamId);

}

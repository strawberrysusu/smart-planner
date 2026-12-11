// ====================================================================================
// 이 파일 한눈에 보기: TeamRepository.java
// ====================================================================================
// [한마디로]
// teams 표에서 팀 카드(Team)를 꺼내고 넣는 창고 담당이에요.
// 초대 코드로 팀 찾기, 코드가 겹치는지 보기, 팀 한 줄을 잠그고 꺼내기를 맡아요.
//
// [왜 필요한가요]
// 이 파일이 없으면 TeamService 가 팀을 저장하거나 초대 코드로 찾을 수 없어요.
//
// [앞뒤로 이어지는 파일]
// TeamService(주방)가 이 파일의 메서드를 불러요 → 이 파일 → DB 의 teams 표
//
// [이 파일에 나오는 낯선 말]
// - 리포지토리(JpaRepository): 이름을 규칙대로 지으면 스프링이 SQL 을 대신 만들어 주는 창고 담당이에요.
// - 잠금(lock): 한 사람이 어떤 줄을 쓰는 동안, 다른 사람은 그 줄을 쓰기 전에 기다리게 하는 것이에요.
//   화장실 문을 잠그는 것과 비슷해요.
// - 초대 코드: 팀에 들어올 때 넣는 여섯 글자예요. 이 코드를 아는 사람이 들어올 수 있어요.
// ====================================================================================

// 이 파일은 com/planner/team 폴더(패키지)에 있어요.
package com.planner.team;

// [가져오기(import)]
// - Lock, LockModeType: 줄을 잠그고 꺼내라고 알리는 이름표와 잠금의 종류
// - Query, Param: 직접 쓴 검색문(@Query)과 그 안에 값을 넣는 이름(@Param)

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

// teams 표에서 읽고 쓰는 창구
// JpaRepository<Team, Long>: "다루는 카드는 Team, 번호(id)의 종류는 Long(큰 정수)"이라는 뜻이에요.
public interface TeamRepository extends JpaRepository<Team, Long> {

    // 초대 코드가 이 글자인 팀을 찾아요. 없으면 비어 있어요. 팀에 들어갈 때 써요.
    Optional<Team> findByInviteCode(String inviteCode);

    // 초대 코드가 이 글자인 팀이 이미 있는지 true/false 로 알려 줘요. 새 코드가 겹치는지 볼 때 써요.
    boolean existsByInviteCode(String inviteCode);

    // 팀 한 줄을 번호로 찾으면서 잠근다. 같은 팀에 들어오기·나가기가 동시에 오면 하나씩 차례로 처리된다.
    // (마지막 팀원이 나가며 팀을 지우는 동안 누가 들어오면, 나가기가 끝난 뒤 "그런 팀 없음"으로 보게 된다)
    // 들어가기도 초대 코드로 팀 번호를 먼저 찾은 뒤 이것으로 잠근다. 두 일이 같은 순서로 잠가야 서로 기다리다 멈추지 않는다
    // @Lock(PESSIMISTIC_WRITE): 꺼내면서 그 줄을 잠그라는 이름표예요. 다른 일은 이 일이 끝날 때까지 기다려요.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    // @Query: 이 메서드가 쓸 검색문을 직접 적어요. ":id" 자리에 아래 @Param("id") 로 받은 번호가 들어가요.
    @Query("select t from Team t where t.id = :id")
    Optional<Team> findByIdForUpdate(@Param("id") Long id);

}

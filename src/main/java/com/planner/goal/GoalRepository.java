// ====================================================================================
// 이 파일 한눈에 보기: GoalRepository.java
// ====================================================================================
// [한마디로]
// goals 표(목표 장부)에서 목표를 꺼내 오고 적어 넣는 창고 담당이에요.
// 리포지토리(Repository)는 식당의 창고 담당 같은 거예요. 주방(GoalService)이 "이 사람 목표
// 꺼내 와요"라고 부탁하면 장부(DB)에서 찾아 줘요.
//
// [왜 필요한가요]
// 이 파일이 없으면 GoalService 가 DB 에 접근할 방법이 없어요.
// 코드는 메서드 이름만 적혀 있는데, 스프링이 이름을 읽고 SQL 을 대신 만들어 줘요.
//
// [사이트에서 언제 실행되나요]
// 목표 화면을 열 때(목록), 목표를 만들 때(개수와 이름 확인, 저장), 다 했음 체크와 지우기를
// 할 때(번호로 찾기) 실행돼요.
//
// [앞뒤로 이어지는 파일]
// GoalService → 이 파일 → DB 의 goals 표 (한 줄이 Goal.java 카드 한 장이에요).
//
// [이 파일에 나오는 낯선 말]
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 다른 곳에 있어요.
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요. 메서드 이름을
//   규칙대로 지으면 스프링이 SQL 을 대신 만들어 줘요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.goal 폴더(패키지)에 있어요. 목표(goal)에 관한 파일만 모아 둔 곳이에요.
package com.planner.goal;

// [가져오기(import)]
// - Optional: 값이 있을 수도 없을 수도 있는 상자 (자바 기본 도구)
// - JpaRepository: 저장, 꺼내기, 지우기 같은 기본 일을 미리 갖춘 리포지토리 도구
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

// goals 표에서 읽고 쓰는 창구
// (문법) interface GoalRepository extends JpaRepository<Goal, Long> 은 "Goal 카드를 다루는
// 리포지토리이고, Goal 의 번호(id)는 Long 종류"라는 뜻이에요. 저장(save)과 지우기(delete)는
// JpaRepository 가 이미 갖고 있어서 여기에 따로 적지 않아도 GoalService 가 쓸 수 있어요.
public interface GoalRepository extends JpaRepository<Goal, Long> {

    // 한 회원의 목표를 만든 순서대로 (보여 줄 순서는 화면이 정한다. goals.ts 의 sortGoals)
    // 스프링이 이름을 읽고 SQL 을 만들어요: findBy(찾아라) UserId(회원 번호가 ~인 것)
    // OrderByIdAsc(번호가 작은 것부터). 번호는 만든 순서로 붙으니 만든 순서가 돼요.
    List<Goal> findByUserIdOrderByIdAsc(Long userId);

    // 이 번호의 목표가 이 회원의 것일 때만 찾아 준다. 남의 목표면 비어 있다
    // 번호만으로 찾지 않고 회원 번호도 같이 보는 까닭은, 남의 목표 번호를 보내서 고치거나
    // 지우는 일을 막으려는 거예요.
    Optional<Goal> findByIdAndUserId(Long id, Long userId);

    // 이 회원의 목표 수
    long countByUserId(Long userId);

}

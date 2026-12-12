// ====================================================================================
// 이 파일 한눈에 보기: RecommendItemRepository.java
// ====================================================================================
// [한마디로]
// 회원의 추천 항목(recommend_items 표)을 꺼내고 넣고 지우는 창고 담당이에요.
// 우리는 SQL 을 직접 쓰지 않아요. 아래 메서드 이름을 규칙대로 지어 두면 스프링이 SQL 을 만들어 줘요.
//
// [왜 필요한가요]
// 이 파일이 없으면 RecommendService 가 항목을 읽고 저장할 방법이 없어요.
//
// [사이트에서 언제 실행되나요]
// 추천 화면을 열 때(항목 읽기), 항목을 더할 때(저장), 지울 때(삭제) RecommendService 가 불러요.
//
// [앞뒤로 이어지는 파일]
// RecommendService → 이 파일 → RecommendItem (표의 한 줄)
//
// [이 파일에 나오는 낯선 말]
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
// - SQL: DB 에 "꺼내 줘", "넣어 줘"라고 말할 때 쓰는 언어예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.recommend 폴더(패키지)에 있어요. 추천 화면에 필요한 파일을 모아 둔 곳이에요.
package com.planner.recommend;

import java.util.List;
import java.util.Optional;

// [가져오기(import)]
// - JpaRepository: 저장, 삭제, 찾기 같은 기본 일을 미리 갖춰 둔 도구
import org.springframework.data.jpa.repository.JpaRepository;

// recommend_items 표에서 읽고 쓰는 창구예요.
//
// (문법) JpaRepository<RecommendItem, Long> 은 "다루는 카드는 RecommendItem 이고
// 그 카드의 번호(id)는 Long(큰 정수)"라는 뜻이에요.
// 이렇게 이어 두면 save(저장), delete(삭제) 같은 기본 일은 우리가 안 써도 쓸 수 있어요.
public interface RecommendItemRepository extends JpaRepository<RecommendItem, Long> {

    // 한 회원의 항목 전부를 넣은 순서대로 꺼내 줘요.
    // 이름 읽는 법: findBy(찾아 줘) + UserId(userId 칸이 받은 값과 같은 줄) +
    // OrderByIdAsc(번호가 작은 것부터). 번호는 넣을 때마다 커지니 넣은 순서와 같아요.
    List<RecommendItem> findByUserIdOrderByIdAsc(Long userId);

    // 한 목록의 항목들을 넣은 순서대로 꺼내 줘요. 위와 같은 방식이고, 이번에는 categoryId 로 골라요.
    List<RecommendItem> findByCategoryIdOrderByIdAsc(Long categoryId);

    // 이 번호의 항목이 이 회원의 것일 때만 찾아 줘요. 남의 항목이면 비어 있어요.
    // 번호(Id)와 회원(UserId)이 둘 다 맞아야 찾아져요(And).
    // 그래서 남의 항목 번호를 알아내서 지우려 해도 "없는 것"처럼 취급돼요.
    // Optional 은 "찾았을 수도, 못 찾았을 수도 있다"를 담는 상자예요.
    Optional<RecommendItem> findByIdAndUserId(Long id, Long userId);

}

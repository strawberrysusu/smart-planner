// ====================================================================================
// 이 파일 한눈에 보기: PresetRecommendItemRepository.java
// ====================================================================================
// [한마디로]
// 기본 추천 항목(preset_recommend_items 표)을 꺼내고 넣는 창고 담당이에요.
// 리포지토리(Repository)는 식당의 창고 담당처럼, 장부(DB)에서 꺼내 오고 적어 넣는 일을 맡아요.
//
// [왜 필요한가요]
// 이 파일이 없으면 기본 항목을 저장하거나 읽을 방법이 없어요.
// 우리는 SQL 을 한 줄도 쓰지 않아요. 아래 메서드 이름만 규칙대로 지으면 스프링이 SQL 을 만들어 줘요.
//
// [사이트에서 언제 실행되나요]
// - 서버가 켜질 때: PresetRecommendSeeder 가 표가 비었는지 세어 보고, 비었으면 항목을 저장해요.
// - 추천 화면을 처음 열 때: RecommendService 가 내 상황의 기본 항목을 읽어 가요.
//
// [앞뒤로 이어지는 파일]
// PresetRecommendSeeder, RecommendService → 이 파일 → PresetRecommendItem (표의 한 줄)
//
// [이 파일에 나오는 낯선 말]
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요.
//   메서드 이름을 규칙대로 지으면 스프링이 SQL 을 대신 만들어 줘요.
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 스프링이 만들어요.
// - SQL: DB 에 "꺼내 줘", "넣어 줘"라고 말할 때 쓰는 언어예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.recommend 폴더(패키지)에 있어요.
// 추천 화면에 필요한 파일을 모아 둔 곳이에요.
package com.planner.recommend;

import java.util.List;

// [가져오기(import)]
// - JpaRepository: 저장, 한 줄 찾기, 전부 찾기, 개수 세기 같은 기본 일을 미리 갖춰 둔 도구
import org.springframework.data.jpa.repository.JpaRepository;

// preset_recommend_items 표에서 읽고 쓰는 창구예요.
//
// (문법) JpaRepository<PresetRecommendItem, Long> 의 < > 는 두 가지를 알려 줘요.
// 앞은 "어느 카드를 다루는지", 뒤는 "그 카드의 번호(id)가 어떤 종류인지"예요.
// 이렇게 이어 두면 save(저장), findAll(전부 찾기), count(줄 수 세기) 같은 일을
// 우리가 안 써도 쓸 수 있어요.
public interface PresetRecommendItemRepository extends JpaRepository<PresetRecommendItem, Long> {

    // 한 상황의 기본 추천 항목을 순서대로 꺼내 줘요.
    // 메서드 이름이 곧 주문서예요. 스프링이 이름을 조각조각 읽어서 SQL 을 만들어요.
    // - findBy: 찾아 줘
    // - Situation: situation 칸이 받은 값과 같은 줄만
    // - OrderBySortOrderAsc: sortOrder 가 작은 것부터(Asc) 정렬해서
    // 예: findBySituationOrderBySortOrderAsc("STUDENT") 는 학생용 항목을 적은 순서대로 줘요.
    List<PresetRecommendItem> findBySituationOrderBySortOrderAsc(String situation);

}

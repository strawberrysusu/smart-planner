// ====================================================================================
// 이 파일 한눈에 보기: PresetLabelRepository.java
// ====================================================================================
// [한마디로]
// preset_labels 표(상황별 기본 라벨)에서 줄을 꺼내 오는 창고 담당이에요.
// 리포지토리는 식당의 창고 담당 같은 거예요. 장부(DB)에서 꺼내 오고 적어 넣어요.
//
// [왜 필요한가요]
// 이 파일이 없으면 "대학생이면 수업, 과제, 시험..." 같은 기본 라벨을 DB 에서 읽을 수 없어요.
//
// [사이트에서 언제 실행되나요]
// - 설문 화면을 열 때: 상황마다 기본 라벨이 뭔지 보여 주려고 읽어요 (SurveyService).
// - 설문을 저장할 때: 고른 상황의 기본 라벨을 내 라벨로 복사하려고 읽어요 (SurveyService).
// - 설정에서 상황을 바꾸며 기본 라벨도 더할 때 (SettingsService).
// - 서버가 켜질 때 표가 비어 있는지 세어 봐요 (PresetLabelSeeder).
//
// [앞뒤로 이어지는 파일]
// SurveyService, SettingsService, PresetLabelSeeder → 이 파일 → preset_labels 표(PresetLabel 카드)
//
// [이 파일에 나오는 낯선 말]
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요. 메서드 이름을 규칙대로
//   지으면 스프링이 SQL 을 대신 만들어 줘요.
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 다른 곳에 있어요.
// - SQL: DB 에 "꺼내 줘", "넣어 줘"라고 말할 때 쓰는 언어예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/label 폴더(패키지)에 있어요. 라벨에 관한 코드를 모아 둔 곳이에요.
package com.planner.label;

// [가져오기(import)]
// - List: 목록이라는 약속 (자바 기본 도구)
// - JpaRepository: 저장, 한 줄 찾기, 전부 찾기, 개수 세기 같은 기본 일을 미리 갖춘 약속이에요.
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

// preset_labels 표에서 읽고 쓰는 창구
//
// (문법) extends JpaRepository<PresetLabel, Long> 은 "스프링이 준비한 기본 약속을 물려받는다"예요.
// < > 안의 앞은 다룰 카드(PresetLabel), 뒤는 그 카드의 번호(id) 종류(Long)예요.
// 이 파일에는 실제 코드가 없어요. 스프링이 켜질 때 이 약속대로 일하는 객체를 알아서 만들어 줘요.
public interface PresetLabelRepository extends JpaRepository<PresetLabel, Long> {

    // 한 상황의 기본 라벨을 순서대로
    // 메서드 이름이 곧 명령이에요. 스프링이 이름을 읽고 SQL 을 대신 만들어요.
    // findBy 는 "찾아 줘", Situation 은 situation 칸으로 고른다는 뜻, OrderBySortOrderAsc 는
    // "sortOrder 가 작은 것부터"예요.
    // 예: "STUDENT" 를 넣으면 수업, 과제, 시험, 알바, 휴일이 이 순서로 돌아와요.
    List<PresetLabel> findBySituationOrderBySortOrderAsc(String situation);

}

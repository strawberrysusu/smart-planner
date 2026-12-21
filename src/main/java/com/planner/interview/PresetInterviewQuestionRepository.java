// ====================================================================================
// 이 파일 한눈에 보기: PresetInterviewQuestionRepository.java
// ====================================================================================
// [한마디로]
// 기본 면접 질문(preset_interview_questions 표)을 꺼내고 넣는 창고 담당이에요.
// 식당으로 치면, "기본 세트 메뉴판"이 적힌 장부 칸을 맡은 직원이에요.
//
// [왜 필요한가요]
// 서버가 DB 에 직접 말을 걸려면 이런 담당이 필요해요. 이 파일이 없으면 InterviewService 가
// 내 상황에 맞는 기본 질문을 꺼내 올 방법이 없어요.
//
// [앞뒤로 이어지는 파일]
// InterviewService, PresetInterviewSeeder → 이 파일 → PresetInterviewQuestion(장부의 한 줄)
//
// [이 파일에 나오는 낯선 말]
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요. 메서드 이름을 규칙대로
//   지으면 스프링이 SQL 을 대신 만들어 줘요.
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 다른 곳에 있어요.
// ====================================================================================

// 이 파일은 com.planner.interview 폴더(패키지)에 있어요. 면접 연습에 쓰는 코드를 모아 둔 곳이에요.
package com.planner.interview;

import java.util.List;

// JpaRepository: 스프링이 만들어 주는 DB 도구예요. 저장, 전체 조회, 개수 세기 같은 기본 일이 이미 들어 있어요.
import org.springframework.data.jpa.repository.JpaRepository;

// preset_interview_questions 표에서 읽고 쓰는 창구
//
// JpaRepository<PresetInterviewQuestion, Long> 은 "이 표의 한 줄은 PresetInterviewQuestion 카드이고,
// 줄마다 붙는 번호(id)는 Long(큰 정수)이다"라는 뜻이에요.
// 우리는 설계도(인터페이스)만 적고, 실제 코드는 스프링이 서버를 켤 때 만들어 줘요.
public interface PresetInterviewQuestionRepository extends JpaRepository<PresetInterviewQuestion, Long> {

    // 한 상황의 기본 질문을 순서대로
    //
    // 이름을 읽는 법: findBy(찾아라) Situation(상황이 ~인 것) OrderBy SortOrder Asc(순서 번호가 작은 것부터).
    // 이 규칙대로 이름을 지었기 때문에 스프링이 알아서 SQL 을 만들어 줘요.
    // 예: "JOB_SEEKER" 를 넣으면 취업 준비 중인 사람용 질문 10개가 1번부터 차례로 돌아와요.
    List<PresetInterviewQuestion> findBySituationOrderBySortOrderAsc(String situation);

}

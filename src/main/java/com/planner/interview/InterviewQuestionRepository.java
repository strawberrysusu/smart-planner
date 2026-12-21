// ====================================================================================
// 이 파일 한눈에 보기: InterviewQuestionRepository.java
// ====================================================================================
// [한마디로]
// DB 의 interview_questions 표에서 면접 질문을 꺼내 오고 적어 넣는 창고 담당이에요.
// 리포지토리(Repository)는 "이런 일을 할 수 있어야 한다"고 약속만 적어 둔 인터페이스예요.
// 실제 코드는 우리가 쓰지 않아요. 메서드 이름을 규칙대로 지으면 스프링이 SQL 을 대신 만들어 줘요.
//
// [왜 필요한가요]
// 이 파일이 없으면 InterviewService 가 질문을 읽고 저장할 방법이 없어요.
//
// [사이트에서 언제 실행되나요]
// 면접 연습 화면에서 질문을 보거나 더하거나 지우고 답을 저장할 때, InterviewService 가 불러요.
//
// [앞뒤로 이어지는 파일]
// InterviewService → 이 파일 → DB 의 interview_questions 표 (표의 한 줄 = InterviewQuestion)
//
// [이 파일에 나오는 낯선 말]
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 다른 곳에 있어요.
// - JpaRepository: 저장, 찾기, 지우기 같은 기본 일을 미리 갖춘 스프링의 도구예요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
// ====================================================================================

// 이 파일은 com.planner.interview 폴더(패키지)에 있어요. 면접 연습에 관한 코드를 모아 둔 곳이에요.
package com.planner.interview;

// [가져오기(import)]
// - List, Optional: 목록 상자, 값이 있을 수도 없을 수도 있는 상자 (자바 기본 도구)
// - JpaRepository: 저장·찾기·지우기를 미리 갖춘 도구. 아래 extends 에서 물려받아요
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

// interview_questions 표에서 읽고 쓰는 창구
//
// (문법) extends JpaRepository<InterviewQuestion, Long> 은 "InterviewQuestion 카드를 다루고, 기본 키(번호)는
// Long 종류"라고 알려 주며 기본 기능을 물려받는 거예요. 그래서 save(저장), delete(지우기)는 안 적어도 써요.
public interface InterviewQuestionRepository extends JpaRepository<InterviewQuestion, Long> {

    // 한 회원의 질문을 넣은 순서대로
    // 메서드 이름이 곧 명령이에요. findBy UserId(이 회원의 것) OrderBy Id Asc(번호가 작은 것부터)
    List<InterviewQuestion> findByUserIdOrderByIdAsc(Long userId);

    // 이 번호의 질문이 이 회원의 것일 때만 찾아 준다. 남의 질문이면 비어 있다
    Optional<InterviewQuestion> findByIdAndUserId(Long id, Long userId);

    // 이 회원에게 질문이 하나라도 있는지
    boolean existsByUserId(Long userId);

    // 이 회원의 질문 수
    long countByUserId(Long userId);

}

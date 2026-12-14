// ====================================================================================
// 이 파일 한눈에 보기: PresetCopyRepository.java
// ====================================================================================
// [한마디로]
// preset_copies 표(기본 목록을 받았다는 도장 장부)에서 읽고 쓰는 창고 담당이에요.
//
// [왜 필요한가요]
// 서비스(주방)가 DB 장부를 직접 만지지 않고 이 창구에 부탁하면 돼요.
//
// [사이트에서 언제 실행되나요]
// 추천 화면과 면접 연습 화면을 열 때 "이 사람이 기본 목록을 받았나?"를 물어볼 때 불려요.
//
// [앞뒤로 이어지는 파일]
// RecommendService, InterviewService → 이 파일 → DB 의 preset_copies 표(PresetCopy.java)
//
// [이 파일에 나오는 낯선 말]
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요.
//   메서드 이름을 규칙대로 지으면 스프링이 SQL 을 대신 만들어 줘요.
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 다른 곳에 있어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.common 폴더(패키지)에 있어요.
package com.planner.common;

// JpaRepository: 저장하기, 꺼내기, 지우기 같은 기본 일을 미리 갖춘 스프링의 도구예요.
import org.springframework.data.jpa.repository.JpaRepository;

// preset_copies 표에서 읽고 쓰는 창구
//
// (문법) extends JpaRepository<PresetCopy, Long> 은 "PresetCopy 카드를 다루고, 기본 키(id)는 Long 숫자"라는 뜻이에요.
// 이렇게만 적어도 저장(save)과 꺼내기 같은 기본 일이 생겨요. 이 파일의 구현은 우리가 쓰지 않아요.
public interface PresetCopyRepository extends JpaRepository<PresetCopy, Long> {

    // 이 회원이 이 종류의 기본 목록을 이미 받았는지
    // existsBy... 로 시작하는 이름이면 스프링이 "그런 줄이 있나?"를 묻는 SQL 을 만들어요.
    // UserIdAndKind 는 "회원 번호와 종류가 둘 다 맞는 줄"이라는 뜻이고, 있으면 true 예요.
    boolean existsByUserIdAndKind(Long userId, String kind);

    // 이 회원이 이 종류의 표시를 몇 줄 가졌는지 (자동 테스트가 "한 번만 복사됐다"를 확인할 때 쓴다)
    // countBy... 는 조건에 맞는 줄의 수를 세요. 한 번만 복사됐다면 1 이 나와요.
    long countByUserIdAndKind(Long userId, String kind);

}

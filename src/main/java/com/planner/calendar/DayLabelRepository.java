// ====================================================================================
// 이 파일 한눈에 보기: DayLabelRepository.java
// ====================================================================================
// [한마디로]
// day_labels 표(날짜별 라벨 장부)에서 꺼내 오고 적어 넣는 창고 담당이에요.
// 리포지토리(Repository)는 식당의 창고 담당 같은 거예요. 주방(서비스)이 "이 회원의 이 달 라벨 줘요"
// 하고 부탁하면 장부(DB)에서 찾아서 가져다줘요.
//
// [왜 필요한가요]
// 이 파일이 없으면 서비스가 DayLabel 카드를 DB 에서 꺼내거나 저장할 길이 없어요.
//
// [사이트에서 언제 실행되나요]
// 달력에서 날짜에 라벨을 붙이거나 떼고, 달력과 팀 달력을 열고, 설정 화면에서 라벨을 보거나
// 지울 때 서비스가 이 창고 담당을 불러요.
//
// [앞뒤로 이어지는 파일]
// CalendarService, TeamService, LabelService → 이 파일 → DayLabel(카드) → day_labels 표
//
// [이 파일에 나오는 낯선 말]
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 다른 곳에 있어요.
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요. 메서드 이름을
//   규칙대로 지으면 스프링이 SQL 을 대신 만들어 줘요.
// - SQL: DB 에 "꺼내 줘", "넣어 줘"라고 말할 때 쓰는 언어예요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면 전부
//   없던 일이 돼요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.calendar 폴더(패키지)에 있어요. 달력, 일정, 날짜별 라벨을 모아 둔 곳이에요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - JpaRepository: 저장, 찾기, 지우기 같은 기본 기능을 미리 갖춘 창고 담당의 뼈대
// - Query: 메서드 이름 대신 직접 쓴 질문(JPQL)을 붙이는 이름표
// - Modifying: "이 질문은 읽기가 아니라 고치거나 지우는 것"이라는 이름표
// - Param: 질문 안의 :userId 같은 자리에 메서드가 받은 값을 넣어 달라는 표시
// - Transactional: 한 묶음으로 처리하라는 이름표
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

// day_labels 표에서 읽고 쓰는 창구
//
// (문법) extends JpaRepository<DayLabel, Long> 은 "DayLabel 카드를 다루고, 카드의 번호(id)는
// Long(큰 정수) 종류"라는 뜻이에요. 이렇게만 적어도 save(저장), delete(지우기) 같은 기본 일은
// 스프링이 만들어 줘요. 서버가 켜질 때 이 인터페이스의 실제 코드도 스프링이 대신 채워 둬요.
public interface DayLabelRepository extends JpaRepository<DayLabel, Long> {

    // 한 회원의 한 날짜 줄
    // 메서드 이름을 규칙대로 지으면 스프링이 SQL 을 만들어 줘요. findBy 는 "찾아라",
    // UserId 와 LabelDate 는 "회원 번호와 날짜가 둘 다 같은 것"이라는 뜻이에요.
    // 없을 수도 있어서 Optional 상자에 담겨 돌아와요.
    Optional<DayLabel> findByUserIdAndLabelDate(Long userId, LocalDate labelDate);

    // 한 회원의 기간 안 줄들 (한 달 치를 읽을 때)
    // Between 은 "start 와 end 사이(양쪽 날짜 포함)"라는 뜻이에요.
    List<DayLabel> findByUserIdAndLabelDateBetween(Long userId, LocalDate start, LocalDate end);

    // 여러 회원의 기간 안 줄들 (팀 캘린더용)
    // UserIdIn 은 "회원 번호가 받은 목록 안에 있는 것"이라는 뜻이에요.
    List<DayLabel> findByUserIdInAndLabelDateBetween(Collection<Long> userIds, LocalDate start, LocalDate end);

    // 라벨마다 이 회원의 날짜 몇 개에 붙어 있는지 (설정 화면에서 "12일에 붙어 있음"을 보여 줄 때)
    // 이름 규칙으로 표현하기 어려운 질문이라 @Query 로 직접 적었어요. 뜻은 "이 회원의 줄을 라벨 번호별로
    // 묶어서, 라벨 번호와 줄 수를 달라"예요. :userId 자리에는 아래 @Param 으로 받은 값이 들어가요.
    @Query("select d.labelId as labelId, count(d) as days from DayLabel d where d.userId = :userId group by d.labelId")
    List<LabelDays> countDaysByLabel(@Param("userId") Long userId);

    // 라벨을 둘 이상 붙인 날짜들. 위아래의 개수 세기와 지우기는 대표 라벨만 보므로, 함께 붙은 라벨은 이것으로 챙긴다
    List<DayLabel> findByUserIdAndExtraLabelIdsIsNotNull(Long userId);

    // 이 회원의 날짜 중 이 라벨이 대표로 붙은 날짜 수 (라벨을 지우기 직전에, 화면이 본 숫자와 같은지 다시 셀 때)
    // countBy 는 "개수를 세라"라는 뜻이에요. 돌려주는 long 은 정수 하나예요.
    long countByUserIdAndLabelId(Long userId, Long labelId);

    // 위 질문의 답 한 줄: 라벨 번호와 날짜 수
    // 위 countDaysByLabel 의 답 한 줄을 담는 약속이에요. 질문의 as labelId, as days 이름과
    // 아래 getLabelId, getDays 가 짝이라서, 스프링이 답을 이 모양에 맞춰 담아 줘요.
    interface LabelDays {
        Long getLabelId();

        long getDays();
    }

    // 이 회원의 날짜 중 이 라벨이 붙은 줄을 전부 지운다 (라벨을 지울 때)
    // @Modifying: 읽기가 아니라 DB 의 내용을 바꾸는(여기서는 지우는) 질문이라는 표시예요.
    // @Transactional: 지우는 일을 한 묶음으로 처리해요. 중간에 실패하면 없던 일이 돼요.
    // 돌려주는 int 는 실제로 지워진 줄 수예요.
    @Modifying
    @Transactional
    @Query("delete from DayLabel d where d.userId = :userId and d.labelId = :labelId")
    int deleteByUserIdAndLabelId(@Param("userId") Long userId, @Param("labelId") Long labelId);

}

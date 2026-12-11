// ====================================================================================
// 이 파일 한눈에 보기: ScheduleRepository.java
// ====================================================================================
// [한마디로]
// schedules 표(일정 장부)에서 꺼내 오고 적어 넣는 창고 담당이에요.
// 리포지토리(Repository)는 식당의 창고 담당 같은 거예요. 주방(서비스)이 "이 회원의 이 달 일정 줘요"
// 하고 부탁하면 장부(DB)에서 찾아서 가져다줘요.
//
// [왜 필요한가요]
// 이 파일이 없으면 서비스가 Schedule 카드를 DB 에서 꺼내거나 저장할 길이 없어요.
//
// [사이트에서 언제 실행되나요]
// 일정을 추가, 수정, 삭제하거나 달력을 열 때 CalendarService 가 불러요. 또 1분마다 도는
// 알림 작업(ReminderService)이 "알릴 때가 된 일정"을 찾고 "처리했다"고 표시할 때 불러요.
//
// [앞뒤로 이어지는 파일]
// CalendarService, ReminderService → 이 파일 → Schedule(카드) → schedules 표
//
// [이 파일에 나오는 낯선 말]
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 다른 곳에 있어요.
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요. 메서드 이름을
//   규칙대로 지으면 스프링이 SQL 을 대신 만들어 줘요.
// - SQL: DB 에 "꺼내 줘", "넣어 줘"라고 말할 때 쓰는 언어예요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면 전부
//   없던 일이 돼요.
// - 잠금(lock): 한 줄을 내가 고치는 동안 다른 작업이 같은 줄을 건드리지 못하고 기다리게 하는 것이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.calendar 폴더(패키지)에 있어요. 달력, 일정, 날짜별 라벨을 모아 둔 곳이에요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - JpaRepository: 저장, 찾기, 지우기 같은 기본 기능을 미리 갖춘 창고 담당의 뼈대
// - Query / Modifying / Param / Transactional: 직접 쓴 질문 붙이기 / 고치는 질문이라는 표시 /
//   질문 안의 자리에 값 넣기 / 한 묶음으로 처리하기
// - Lock, LockModeType: 찾으면서 그 줄을 잠그라고 알리는 이름표와 그 종류
// - Pageable: "처음 몇 개만 가져와 줘"처럼 가져올 개수를 제한하는 도구
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
// 아래 세 줄은 여러 값을 담는 자바 기본 도구예요. Collection 과 List 는 여러 개의 묶음,
// Optional 은 있을 수도 없을 수도 있는 상자예요.
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
// 아래 줄들은 위에서 풀어 쓴 스프링 도구들이에요.
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.LockModeType;

// schedules 표에서 읽고 쓰는 창구
//
// (문법) extends JpaRepository<Schedule, Long> 은 "Schedule 카드를 다루고, 카드의 번호(id)는
// Long(큰 정수) 종류"라는 뜻이에요. 이렇게만 적어도 save(저장), delete(지우기) 같은 기본 일은
// 스프링이 만들어 줘요. 서버가 켜질 때 이 인터페이스의 실제 코드도 스프링이 대신 채워 둬요.
public interface ScheduleRepository extends JpaRepository<Schedule, Long> {

    // 한 회원의 기간 안 일정을 날짜, 시작 시각 순서로
    // 메서드 이름이 곧 질문이에요. findBy 는 "찾아라", UserId 와 ScheduleDateBetween 은 "회원 번호가
    // 같고 날짜가 start 와 end 사이", OrderBy...Asc 는 "날짜, 시작 시각이 이른 순서로"라는 뜻이에요.
    List<Schedule> findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(
            Long userId, LocalDate start, LocalDate end);

    // 여러 회원의 기간 안 일정 (팀 캘린더용)
    // UserIdIn 은 "회원 번호가 받은 목록 안에 있는 것"이라는 뜻이에요. 나머지는 위와 같아요.
    List<Schedule> findByUserIdInAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(
            Collection<Long> userIds, LocalDate start, LocalDate end);

    // 이 번호의 일정이 이 회원의 것일 때만 찾아 준다. 남의 일정이면 비어 있다
    Optional<Schedule> findByIdAndUserId(Long id, Long userId);

    // 이 회원이 이 요청 번호로 이미 만든 일정 (같은 "일정 추가"를 다시 보냈을 때)
    Optional<Schedule> findByUserIdAndRequestId(Long userId, String requestId);

    // 이 회원의 그날 일정 수 (하루 50개 제한)
    // countBy 는 "개수를 세라"라는 뜻이에요. 돌려주는 long 은 정수 하나예요.
    long countByUserIdAndScheduleDate(Long userId, LocalDate scheduleDate);

    // 이 회원의 모든 일정 수 (모두 합쳐 5000개 제한)
    long countByUserId(Long userId);

    // 위와 같은데, 찾으면서 그 일정 줄을 잠근다 (일정을 고치거나 지울 때).
    // 잠근 동안 알림 작업의 "처리했다" 표시(markReminded)는 이 일이 끝날 때까지 기다렸다가, 바뀐 뒤의 값을 보고 판단한다.
    // 그래서 고치기가 알림 작업이 남긴 표시를 옛 값(비어 있음)으로 덮어써서 같은 알림이 두 번 가는 일이 없다
    //
    // @Lock(PESSIMISTIC_WRITE): 찾은 줄을 "내가 고칠 거니까 끝날 때까지 다른 작업은 기다려"라고 잠그는
    // 이름표예요. @Query 는 이름 규칙 대신 직접 쓴 질문이에요. 뜻은 "번호와 회원이 모두 맞는 일정 하나를
    // 달라"예요. :id 와 :userId 자리에는 아래 @Param 으로 받은 값이 들어가요.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Schedule s where s.id = :id and s.userId = :userId")
    Optional<Schedule> findByIdAndUserIdForUpdate(@Param("id") Long id, @Param("userId") Long userId);

    // 알릴 시각이 지났는데(now 이전) 아직 처리하지 않은 일정들. 알릴 시각이 이른 것부터
    // 질문의 뜻: "처리한 시각이 비어 있고, 알릴 시각이 now 이하인 일정을, 알릴 시각이 이른 순서(같으면 번호
    // 순서)로". Pageable 은 한 번에 가져올 개수의 한도예요. ReminderService 가 한 번에 몇 개씩만 가져가게 해요.
    @Query("select s from Schedule s where s.remindedAt is null and s.remindAt <= :now order by s.remindAt asc, s.id asc")
    List<Schedule> findDueReminders(@Param("now") LocalDateTime now, Pageable pageable);

    // 알릴 시각이 지났고 아직 처리하지 않았는데, 일정이 이미 시작한(시작 시각 <= now) 줄을 한 번에 "처리했다"로 표시한다.
    // 알림은 만들지 않는다 (시작한 일정을 알리는 것은 너무 늦다). 바뀐 줄 수를 돌려준다.
    // 서버가 오래 꺼져 있었거나 지난 알림이 쌓여도 한 문장으로 끝내서, 다른 사람의 알림 처리가 밀리지 않게 한다 (독립 리뷰 E3).
    // 그사이 회원이 일정을 고치는 중이면(일정 줄 잠금) 그 일이 끝날 때까지 기다렸다가 바뀐 뒤의 값으로 다시 판단한다
    //
    // @Modifying 과 @Transactional 은 "DB 의 내용을 바꾸는 질문이고, 한 묶음으로 처리한다"는 이름표예요.
    // 질문의 뜻: "처리한 시각을 now 로 채워라. 대상은 아직 처리 전이고 알릴 시각이 지난 일정 중에서, 날짜가
    // 오늘보다 앞이거나 오늘이면서 시작 시각이 지금 이하인 것이다". 두 줄로 나뉜 글자를 + 로 이어 붙인 거예요.
    @Modifying
    @Transactional
    @Query("update Schedule s set s.remindedAt = :now where s.remindedAt is null and s.remindAt <= :now"
            // 아래 줄은 위 글자에 이어 붙는 뒷부분(일정이 이미 시작했는지 보는 조건)이에요.
            + " and (s.scheduleDate < :today or (s.scheduleDate = :today and s.startTime <= :time))")
    // 메서드가 받는 값: 지금 시각, 오늘 날짜, 지금 시각(시분초)이에요.
    int markStartedAsReminded(@Param("now") LocalDateTime now, @Param("today") LocalDate today,
            @Param("time") LocalTime time);

    // 이 일정에 "처리했다"는 표시를 한다. 바뀐 줄 수(0 또는 1)를 돌려준다.
    // 아직 표시가 없고, 알릴 시각이 읽었을 때와 같을 때만 바뀐다.
    // 그래서 알림 작업이 두 번 겹쳐 돌아도 1을 받는 쪽은 한 번뿐이다 (DB가 이 줄을 한 번에 하나씩만 고친다).
    // 그사이 회원이 일정 시각을 고쳤으면 0이 되고, 새 시각에 다시 처리된다
    //
    // 질문의 뜻: "번호가 id 이고, 아직 처리 전이며, 알릴 시각이 remindAt 과 같은 일정의 처리한 시각을
    // now 로 채워라". 조건이 하나라도 안 맞으면 아무것도 바뀌지 않고 0 이 돌아와요.
    @Modifying
    @Transactional
    @Query("update Schedule s set s.remindedAt = :now"
            // 아래 줄은 위 글자에 이어 붙는 뒷부분(어떤 일정만 바꿀지 정하는 조건)이에요.
            + " where s.id = :id and s.remindedAt is null and s.remindAt = :remindAt")
    // 메서드가 받는 값: 일정 번호, 읽었을 때의 알릴 시각, 처리한 시각이에요.
    int markReminded(@Param("id") Long id, @Param("remindAt") LocalDateTime remindAt,
            @Param("now") LocalDateTime now);

}

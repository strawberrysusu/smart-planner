// ====================================================================================
// 이 파일 한눈에 보기: NotificationRepository.java
// ====================================================================================
// [한마디로]
// notifications 표(알림 장부)에서 알림을 꺼내고 읽음 표시를 하는 창구예요. 리포지토리는 식당의
// 창고 담당 같은 거예요. 주방(서비스)이나 직원(컨트롤러)이 "이 회원의 알림 주세요" 하면 장부에서
// 찾아 줘요.
//
// [왜 필요한가요]
// 이 창구가 없으면 알림을 장부에서 꺼내 종 버튼에 보여 줄 수 없고, 읽음 표시도 남길 수 없어요.
// 알림을 만들기 전에도 여기에 물어봐요. 이미 같은 알림을 만들었다면 종에 다시 넣지 않아요.
//
// [사이트에서 언제 실행되나요]
// 종 버튼 목록이 열릴 때와, 화면이 1분마다 "안 읽은 알림이 몇 개인지" 물을 때 실행돼요.
// 목록을 열면 화면이 읽음 표시를 요청해서 markRead 도 불려요.
//
// [앞뒤로 이어지는 파일]
// NotificationController, ReminderService → 이 파일 → Notification(장부의 한 줄)
//
// [이 파일에 나오는 낯선 말]
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요. 메서드 이름을
//   규칙대로 지으면 스프링이 SQL 을 대신 만들어 줘요.
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 스프링이 만들어 줘요.
// - SQL: DB 에 "꺼내 줘", "넣어 줘"라고 말할 때 쓰는 언어예요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면
//   전부 없던 일이 돼요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.notification 폴더(패키지)에 있어요. 알림에 관한 파일을 모아 둔 곳이에요.
package com.planner.notification;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Collection: 여러 값을 담는 상자 (자바 기본 도구). 아래 ids 가 이 모양이에요.
// - Pageable: "몇 개만 가져와 주세요"를 담은 값. 목록의 개수 제한에 써요.
// - JpaRepository: 기본 꺼내기·저장하기가 미리 갖춰진 창구 틀
// - Modifying: "이 질의는 꺼내는 것이 아니라 장부를 고친다"는 이름표
// - Query: 메서드에 SQL 비슷한 질의를 직접 적는 이름표
// - Param: 메서드가 받은 값을 질의 안의 :이름 자리에 넣는 이름표
// - Transactional: 위에서 말한 "한 묶음" 이름표
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

// 종에 표시할 때는 로그인한 회원 번호로 범위를 좁혀요. 서버가 자동으로 중복을 확인할 때는
// 일정 번호, 시작 날짜와 시각, 몇 분 전 알림인지를 한꺼번에 대조해요.
//
// (문법) JpaRepository<Notification, Long> 은 "다루는 카드는 Notification 이고, 기본 키(번호)의
// 종류는 Long(큰 정수)"이라는 뜻이에요. 이렇게 적기만 해도 저장(save)과 번호로 찾기(findById)
// 같은 기본 일이 자동으로 생겨요. 그래서 이 파일에는 메서드 이름만 있고 몸통({ })이 없어요.
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    @Query("select n.id from Notification n where n.mailNextAt <= :now order by n.mailNextAt, n.id")
    List<Long> dueMail(@Param("now") LocalDateTime now, Pageable page);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from Notification n where n.id = :id")
    java.util.Optional<Notification> lockMail(@Param("id") Long id);

    // ReminderService가 "이 알림을 전에 만들었나요?" 하고 물어요. existsBy는 있으면
    // true를 돌려주고, And로 이은 조건은 하나도 빠짐없이 맞아야 해요.
    // 예를 들어 7번 일정의 1월 2일 09시 회의에 10분 전 알림이 있으면 같은 요청은 true예요.
    // 같은 회의라도 하루 전(1440분)은 따로 확인해요. 읽었는지는 보지 않아요.
    boolean existsByScheduleIdAndOccurrenceDateAndOccurrenceTimeAndLeadMinutes(Long scheduleId,
            java.time.LocalDate date, java.time.LocalTime time, int leadMinutes);

    // 한 회원의 최근 알림 30개를 확인하는 테스트용 조회예요. 휴지통에 숨긴 이력도 포함할 수 있어요.
    //
    // 이름이 곧 질의예요. 스프링이 이름을 읽어서 SQL 을 만들어요.
    // Top30 = 위에서 30개, ByUserId = 회원 번호가 같은 것, OrderByIdDesc = 번호가 큰 것(새것)부터.
    List<Notification> findTop30ByUserIdOrderByIdDesc(Long userId);

    // 목록과 안 읽은 개수에 똑같이 붙일 SQL 조건이에요. 이 둘이 다르면 종 옆에는 1개라고
    // 뜨는데 눌러 보면 목록이 비어 있을 수 있어요.
    // 알림 n과 연결된 일정 s 중 지운 시각(deleted_at)이 적힌 줄이 하나라도 있으면 숨겨요.
    // not exists는 "이 조건에 맞는 줄이 없을 때만 통과"예요. select 1은 그런 줄이 있는지만 봐요.
    // DB에서 알림을 지우지 않아서 일정을 복원하면 같은 알림을 다시 볼 수 있어요.
    String NOT_TRASHED = " not exists (select 1 from schedules s where s.id = n.schedule_id and s.deleted_at is not null) ";

    // 종을 열면 안 읽은 것을 먼저, 그 안에서는 새것부터 보여요. pageable이 가져올 수를 정해요.
    // 예를 들어 안 읽은 알림이 31개라면 첫 30개를 읽은 뒤 다시 열었을 때 남은 1개가 맨 앞에 와요.
    // nativeQuery = true는 실제 DB 표와 칸 이름으로 쓴 SQL이라는 뜻이에요.
    // - n.*는 notifications 표의 한 줄에서 모든 칸을 가져와요.
    // - n.user_id = :userId는 내 회원 번호의 알림만 골라요. :userId에 @Param으로 받은 값이 들어가요.
    // - case when n.read_at is null then 0 else 1 end는 안 읽은 것에 0, 읽은 것에 1을 붙여
    //   0이 먼저 오게 해요. n.id desc는 같은 그룹 안에서 큰 번호부터 보라는 뜻이에요.
    // - +는 글자 여러 덩어리를 이어서 SQL 문장 하나로 만들어요.
    @Query(value = "select n.* from notifications n where n.user_id = :userId and" + NOT_TRASHED
            + "order by case when n.read_at is null then 0 else 1 end, n.id desc", nativeQuery = true)
    List<Notification> findForBell(@Param("userId") Long userId, Pageable pageable);

    // 종 옆 숫자를 구해요. count(*)는 조건에 맞는 줄 수를 세요. 화면에 보이는 30개를 넘어도
    // 내 알림 중 읽은 시각이 비었고 휴지통에 숨기지 않은 것을 모두 세요. long은 큰 정수예요.
    @Query(value = "select count(*) from notifications n where n.user_id = :userId and n.read_at is null and" + NOT_TRASHED, nativeQuery = true)
    long countByUserIdAndReadAtIsNull(@Param("userId") Long userId);

    @Query(value = "select n.* from notifications n where n.user_id = :userId and n.id < :before and" + NOT_TRASHED
            + "order by n.id desc", nativeQuery = true)
    List<Notification> findHistory(@Param("userId") Long userId, @Param("before") Long before, Pageable pageable);

    @Modifying
    @Transactional
    @Query("update Notification n set n.readAt = :now"
            + " where n.userId = :userId and n.readAt is null and n.id in :ids")
    // 돌려주는 int 는 실제로 읽음으로 바뀐 줄 수예요.
    int markRead(@Param("userId") Long userId, @Param("ids") Collection<Long> ids, @Param("now") LocalDateTime now);

    @Modifying
    @Transactional
    @Query("delete from Notification n where n.taskId = :taskId")
    int deleteByTaskId(@Param("taskId") Long taskId);

    @Modifying
    @Transactional
    @Query("delete from Notification n where n.userId = :userId and n.taskId in"
            + " (select t.id from Task t where t.userId = :userId and t.listKey = :listKey)")
    int deleteByUserAndTaskList(@Param("userId") Long userId, @Param("listKey") String listKey);

}

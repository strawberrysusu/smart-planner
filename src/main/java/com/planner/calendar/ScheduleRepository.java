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
// 달력(내 달력과 팀 달력)을 열 때, 일정을 추가·수정·삭제할 때 CalendarService 와 TeamService 가
// 불러요. 일정 파일(.ics)을 내보내고 가져올 때도 불러요. 또 1분마다 도는 알림 작업
// (ReminderService)이 "알릴 때가 된 일정"을 찾고 "처리했다"고 표시할 때 불러요.
//
// [앞뒤로 이어지는 파일]
// CalendarService, TeamService, ReminderService 등 → 이 파일 → Schedule(카드) → schedules 표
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
// - 휴지통: 지운 일정은 줄을 없애지 않고 deleted_at(지운 시각) 칸만 채워 둬요.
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
// - LocalDate, LocalTime, LocalDateTime: 날짜만 / 시각만 / 날짜와 시각을 함께 담는 자바 기본 도구
// - Collection, List, Optional, HashSet, ArrayList: 여러 값을 담는 자바 기본 도구
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.LockModeType;

// schedules 표에서 읽고 쓰는 창구
//
// (문법) extends JpaRepository<Schedule, Long> 은 "Schedule 카드를 다루고, 카드의 번호(id)는
// Long(큰 정수) 종류"라는 뜻이에요. 이렇게만 적어도 save(저장), findById(번호로 찾기) 같은 기본 일은
// 스프링이 만들어 줘요. 서버가 켜질 때 이 인터페이스의 실제 코드도 스프링이 대신 채워 둬요.
// 참고: Schedule 카드에는 "지운 시각이 비어 있는 줄만 꺼낸다"는 조건이 붙어 있어요(Schedule.java 의
// @SQLRestriction). 그래서 아래 질문들은 따로 말하지 않으면 휴지통에 간 일정을 찾지 않아요.
public interface ScheduleRepository extends JpaRepository<Schedule, Long> {
    @Query(value = "select schedule_id from repeat_slots where schedule_id in (:ids)", nativeQuery = true)
    List<Long> findRecurringScheduleIds(@Param("ids") List<Long> ids);

    default java.util.Set<Long> recurringIdsFor(List<Schedule> rows) {
        var ids = new java.util.LinkedHashSet<Long>();
        for (int i = 0; i < rows.size(); i += 500) {
            ids.addAll(findRecurringScheduleIds(rows.subList(i, Math.min(i + 500, rows.size())).stream()
                    .map(Schedule::getId).toList()));
        }
        return ids;
    }


    @Query("""
            select s.occurrenceLabelId as labelId, count(s) as uses from Schedule s
            where s.userId = :userId and s.occurrenceLabelId > 0
              and not exists (select r.id from RepeatSlot r where r.schedule = s)
            group by s.occurrenceLabelId
            """)
    List<LabelUsage> countSchedulesByLabel(@Param("userId") Long userId);

    interface LabelUsage {
        Long getLabelId();
        long getUses();
    }

    List<Schedule> findByUserIdAndScheduleDateAndStartTime(Long userId, LocalDate date, LocalTime startTime);

    // 한 회원의 기간 안 일정을 날짜, 시작 시각 순서로
    // 메서드 이름이 곧 질문이에요. findBy 는 "찾아라", UserId 와 ScheduleDateBetween 은 "회원 번호가
    // 같고 시작 날짜가 start 와 end 사이", OrderBy...Asc 는 "날짜, 시작 시각이 이른 순서로"라는 뜻이에요.
    // 일정 파일(.ics) 내보내기(IcalExchange)가 이 메서드를 써요.
    List<Schedule> findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(
            Long userId, LocalDate start, LocalDate end);

    // 여러 회원의 기간 안 일정 (팀 캘린더용)
    // UserIdIn 은 "회원 번호가 받은 목록 안에 있는 것"이라는 뜻이에요. 나머지는 위와 같아요.
    List<Schedule> findByUserIdInAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(
            Collection<Long> userIds, LocalDate start, LocalDate end);

    // 한 달(first ~ last)과 겹치는 일정을 회원 여러 명 몫으로 한 번에 읽어요.
    // 서로 겹치지 않는 세 집합을 이어 붙여요.
    // 1) 이달에 시작한 일정  2) 이전에 시작해서 이달로 이어지는 기간 일정(종료 날짜를 직접 정한 것)
    // 3) 전날 밤에 시작해서 이달 1일 새벽까지 가는 예전 방식 야간 일정
    // UNION ALL 은 "세 결과를 그대로 이어 붙여라"라는 SQL 이에요. 세 집합이 서로 겹치지 않아서 같은 일정이
    // 두 번 나오지 않고, 원본을 한 번만 돌려줘요. 각 집합에서 회원별 시작일·종료일 색인을 쓸 수 있어요.
    // 기간 일정이 1일 00:00 에 끝나면 이달에 포함하지 않아요. 23:59 에 끝나면 포함해요.
    //
    // 아래는 SQL 을 직접 쓴 질문이에요(nativeQuery = true). 자리표 :userIds, :first, :last 에는 아래
    // @Param 으로 받은 값이 들어가요. deleted_at is null 은 "휴지통에 간 일정은 뺀다"는 뜻이에요
    // (SQL 을 직접 쓰면 Schedule 카드에 붙은 자동 조건이 안 먹어서 여기서 직접 적어요).
    // - 첫째 집합: 시작 날짜가 first 와 last 사이
    // - 둘째 집합: 시작 날짜가 earliest 이상 first 미만이고, 종료 날짜가 first 이후인 것
    //   (종료 날짜가 first 당일이면 끝나는 시각이 00:00 인 것은 뺀다)
    // - 셋째 집합: 시작 날짜가 previous(first 의 전날)이고 종료 날짜가 비어 있으며, 끝나는 시각이 시작
    //   시각보다 이르면서 00:00 이 아닌 것(밤을 넘기는 일정). time '00:00:00' 은 "0시 정각"이에요
    // order by 줄은 이어 붙인 전체를 날짜, 시작 시각, 번호 순서로 정렬해요.
    @Query(value = """
            select s.* from schedules s
             where s.deleted_at is null and s.user_id in (:userIds) and s.schedule_date between :first and :last
            union all
            select s.* from schedules s
             where s.deleted_at is null and s.user_id in (:userIds) and s.schedule_date >= :earliest and s.schedule_date < :first
               and s.end_date >= :first
               and (s.end_date > :first or s.end_time is null or s.end_time <> time '00:00:00')
            union all
            select s.* from schedules s
             where s.deleted_at is null and s.user_id in (:userIds) and s.schedule_date = :previous and s.end_date is null
               and s.end_time < s.start_time and s.end_time <> time '00:00:00'
            order by schedule_date, start_time, id
            """, nativeQuery = true)
    // 위 질문에 값을 넣어 부르는 메서드예요. 받는 값: 회원 번호들, 달의 첫날, 달의 마지막 날,
    // 첫날의 전날(previous), 기간 일정이 이달에 닿을 수 있는 가장 이른 시작 날짜(earliest)예요.
    List<Schedule> findOverlappingDates(@Param("userIds") Collection<Long> userIds,
            @Param("first") LocalDate first, @Param("last") LocalDate last, @Param("previous") LocalDate previous,
            @Param("earliest") LocalDate earliest);

    @Query(value = """
            select s.* from schedules s
             where s.deleted_at is null and s.user_id in (:userIds) and s.schedule_date between :first and :last
            union all
            select s.* from schedules s
             where s.deleted_at is null and s.user_id in (:userIds) and s.schedule_date >= :earliest and s.schedule_date < :first
               and s.end_date >= :first
               and (s.end_date > :first or s.end_time is null or s.end_time <> time '00:00:00')
            union all
            select s.* from schedules s
             where s.deleted_at is null and s.user_id in (:userIds) and s.schedule_date = :previous and s.end_date is null
               and s.end_time < s.start_time and s.end_time <> time '00:00:00'
            order by schedule_date, start_time, id
            limit :limit offset :offset
            """, nativeQuery = true)
    List<Schedule> findOverlappingDatesSlice(@Param("userIds") Collection<Long> userIds,
            @Param("first") LocalDate first, @Param("last") LocalDate last, @Param("previous") LocalDate previous,
            @Param("earliest") LocalDate earliest, @Param("limit") int limit, @Param("offset") long offset);

    // 달력 화면(CalendarService 의 month 메서드)과 팀 달력(TeamService)이 실제로 부르는 메서드예요.
    // (문법) default 는 "인터페이스 안에서 직접 코드를 적은 메서드"라는 표시예요. 스프링이 채워 주는 게
    // 아니라 여기 적힌 코드가 그대로 실행돼요.
    // 회원이 한 명도 없으면 DB 에 묻지 않고 빈 목록을 돌려줘요. 있으면 위 질문을 부르는데, earliest 는
    // 기간 일정의 최대 길이(Schedule.MAX_RANGE_DAYS = 366일, 시작일과 종료일을 모두 센다)에서 거꾸로 센
    // 날짜예요. 그보다 먼저 시작한 기간 일정은 이달에 닿을 수 없어서 찾지 않아요.
    // (문법) 조건 ? A : B 는 "조건이 맞으면 A, 아니면 B"예요. L 은 숫자가 long(큰 정수)이라는 표시예요.
    default List<Schedule> findForMonth(Collection<Long> userIds, LocalDate first, LocalDate last) {
        return userIds.isEmpty() ? List.of() : findOverlappingDates(userIds, first, last, first.minusDays(1),
                first.minusDays(Schedule.MAX_RANGE_DAYS - 1L));
    }

    default List<Schedule> findForMonthSlice(Collection<Long> userIds, LocalDate first, LocalDate last, int limit,
            long offset) {
        return userIds.isEmpty() ? List.of() : findOverlappingDatesSlice(userIds, first, last, first.minusDays(1),
                first.minusDays(Schedule.MAX_RANGE_DAYS - 1L), limit, offset);
    }

    // 달 경계를 넘은 공개 일정(또는 내 비공개 일정)의 시작 날짜 라벨만 가져온다.
    // 팀원별, 일정별로 하나씩 읽지 않고 일정 번호로 묶어서, 정확히 그 회원의 그 날짜만 읽는다.
    // 왜 필요한가요: 지난달에 시작한 기간 일정은 시작한 날이 이달 밖이라, 이달 라벨 목록에 그 날의 라벨이
    // 없어요. 이 질문으로 따로 가져와야 이달 화면에서도 일정에 라벨 색이 이어져요.
    // 질문(JPQL, 카드 이름으로 쓰는 질문)의 뜻: "번호가 ids 안에 있는 일정과, 그 일정 주인이 그 일정의
    // 시작 날짜에 붙인 라벨(DayLabel)을 짝지어서, 라벨만(중복 없이) 달라. 단 일정이 보는 사람(viewer)의
    // 것이거나, 나만 보기가 아닐 때만". privateToMe 가 비어 있으면(null) 공유 일정으로 봐요.
    @Query("""
            select distinct d from Schedule s join DayLabel d on d.userId = s.userId and d.labelDate = s.scheduleDate
             where s.id in :ids and (s.userId = :viewer or s.privateToMe is null or s.privateToMe = false)
            """)
    List<DayLabel> findOriginLabels(@Param("ids") Collection<Long> ids, @Param("viewer") Long viewer);

    // 위 질문을 달 화면용으로 부르는 메서드예요. 받는 값: 이달에 보여 줄 일정들, 보는 사람의 회원 번호,
    // 달의 첫날. 돌려주는 값: 이달 밖에서 시작한 기간 일정의 시작 날짜 라벨들이에요.
    default List<DayLabel> originLabelsForMonth(List<Schedule> schedules, Long viewer, LocalDate first) {
        // 같은 회원의 같은 시작 날짜는 한 번만 조회한다.
        // (문법) 메서드 안에 작은 record 를 만들 수 있어요. 여기서는 "회원 번호와 날짜 한 쌍"을 담는
        // 이름표예요. record 는 두 칸이 모두 같으면 같은 것으로 쳐서, 아래 HashSet 에서 중복을 걸러 줘요.
        record Origin(Long owner, LocalDate date) {}
        // origins 는 이미 담은 (회원, 날짜) 쌍, ids 는 라벨을 가져올 일정 번호들이에요.
        var origins = new HashSet<Origin>();
        List<Long> ids = new ArrayList<>();
        for (Schedule s : schedules) {
            if (s.getScheduleDate().isBefore(first)
                    && (!s.isPrivateToMe() || s.getUserId().equals(viewer))
                    && origins.add(new Origin(s.getUserId(), s.getScheduleDate()))) {
                ids.add(s.getId());
            }
        }
        // 모은 번호를 500개씩 끊어서 위 질문을 부르고, 나온 라벨을 한곳에 모아요.
        // (문법) subList(a, b) 는 목록의 a 번째부터 b 앞까지 잘라 낸 것이고, Math.min 은 둘 중 작은 값이에요.
        List<DayLabel> labels = new ArrayList<>();
        for (int i = 0; i < ids.size(); i += 500) {
            labels.addAll(findOriginLabels(ids.subList(i, Math.min(i + 500, ids.size())), viewer));
        }
        return labels;
    }

    // 이 번호의 일정이 이 회원의 것일 때만 찾아 준다. 남의 일정이면 비어 있다
    Optional<Schedule> findByIdAndUserId(Long id, Long userId);

    // 이 회원이 이 요청 번호로 이미 만든 일정 (같은 "일정 추가"를 다시 보냈을 때)
    // 휴지통에 간 일정은 찾지 않아요(이름의 Active 는 "지워지지 않은"이라는 뜻이에요).
    Optional<Schedule> findActiveByUserIdAndRequestId(Long userId, String requestId);

    // 이 요청 번호로 만든 일정 중 휴지통에 있는 것의 개수예요. 직접 쓴 SQL 이라서 휴지통 줄도 세요.
    // deleted_at is not null 은 "지운 시각이 채워져 있다 = 휴지통에 있다"는 뜻이에요.
    @Query(value = "select count(*) from schedules where user_id = :uid and request_id = :key and deleted_at is not null", nativeQuery = true)
    long countTrashedRequest(@Param("uid") Long userId, @Param("key") String requestId);

    // 위 두 가지를 합쳐서 "이 요청 번호로 이미 만든 일정"을 찾는 메서드예요(CalendarService 의
    // createSchedule 이 불러요). 살아 있는 일정이 있으면 그것을 돌려줘요.
    // 없는데 같은 번호로 만든 일정이 휴지통에 있으면 409(이미 있는 것과 부딪혔다는 뜻의 응답 번호)로
    // 알려요. 휴지통의 줄도 표에 남아 있어서 같은 요청 번호로 새 줄을 만들면 DB 의 "한 회원 한 요청
    // 번호는 한 줄"이라는 약속(uk_schedules_user_request)에 걸리기 때문이에요.
    default Optional<Schedule> findByUserIdAndRequestId(Long userId, String requestId) {
        // 1단계. 살아 있는 일정부터 찾아요.
        var active = findActiveByUserIdAndRequestId(userId, requestId);
        // 2단계. 없고 휴지통에만 있으면 안내 문장과 함께 409 예외를 던져요.
        if (active.isEmpty() && countTrashedRequest(userId, requestId) != 0) {
            throw new CalendarRuleException(org.springframework.http.HttpStatus.CONFLICT, "이 요청으로 만든 일정은 휴지통에 있어요.");
        }
        return active;
    }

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
    // 질문의 뜻: "휴지통에 가지 않았고, 처리한 시각이 비어 있고, 알릴 시각이 now 이하인 일정을, 알릴 시각이
    // 이른 순서(같으면 번호 순서)로". Pageable 은 한 번에 가져올 개수의 한도예요. ReminderService 가 한 번에
    // 몇 개씩만 가져가게 해요.
    @Query("select s from Schedule s where s.deletedAt is null and s.remindedAt is null and s.remindAt <= :now order by s.remindAt asc, s.id asc")
    List<Schedule> findDueReminders(@Param("now") LocalDateTime now, Pageable pageable);

    // 알릴 시각이 지났고 아직 처리하지 않았는데, 일정이 이미 시작한(시작 시각 <= now) 줄을 한 번에 "처리했다"로 표시한다.
    // 알림은 만들지 않는다 (시작한 일정을 알리는 것은 너무 늦다). 바뀐 줄 수를 돌려준다.
    // 서버가 오래 꺼져 있었거나 지난 알림이 쌓여도 한 문장으로 끝내서, 다른 사람의 알림 처리가 밀리지 않게 한다 (독립 리뷰 E3).
    // 그사이 회원이 일정을 고치는 중이면(일정 줄 잠금) 그 일이 끝날 때까지 기다렸다가 바뀐 뒤의 값으로 다시 판단한다
    //
    // @Modifying 과 @Transactional 은 "DB 의 내용을 바꾸는 질문이고, 한 묶음으로 처리한다"는 이름표예요.
    // 질문의 뜻: "처리한 시각을 now 로 채워라. 대상은 휴지통에 가지 않았고 아직 처리 전이며 알릴 시각이
    // 지난 일정 중에서, 날짜가 오늘보다 앞이거나 오늘이면서 시작 시각이 지금 이하인 것이다". 두 줄로 나뉜
    // 글자를 + 로 이어 붙인 거예요. 받는 값: 지금 시각, 오늘 날짜, 지금 시각(시분초)이에요.
    @Modifying
    @Transactional
    @Query("update Schedule s set s.remindedAt = :now where s.deletedAt is null and s.remindedAt is null and s.remindAt <= :now"
            + " and (s.scheduleDate < :today or (s.scheduleDate = :today and s.startTime <= :time))")
    int markStartedAsReminded(@Param("now") LocalDateTime now, @Param("today") LocalDate today,
            @Param("time") LocalTime time);

    // 이 일정에 "처리했다"는 표시를 한다. 바뀐 줄 수(0 또는 1)를 돌려준다.
    // 아직 표시가 없고, 알릴 시각이 읽었을 때와 같을 때만 바뀐다.
    // 그래서 알림 작업이 두 번 겹쳐 돌아도 1을 받는 쪽은 한 번뿐이다 (DB가 이 줄을 한 번에 하나씩만 고친다).
    // 그사이 회원이 일정 시각을 고쳤으면 0이 되고, 새 시각에 다시 처리된다
    //
    // 질문의 뜻: "번호가 id 이고, 휴지통에 가지 않았고, 아직 처리 전이며, 알릴 시각이 remindAt 과 같은
    // 일정의 처리한 시각을 now 로 채워라". 조건이 하나라도 안 맞으면 아무것도 바뀌지 않고 0 이 돌아와요.
    // 받는 값: 일정 번호, 읽었을 때의 알릴 시각, 처리한 시각이에요.
    @Modifying
    @Transactional
    @Query("update Schedule s set s.remindedAt = :now"
            + " where s.id = :id and s.deletedAt is null and s.remindedAt is null and s.remindAt = :remindAt")
    int markReminded(@Param("id") Long id, @Param("remindAt") LocalDateTime remindAt,
            @Param("now") LocalDateTime now);

}

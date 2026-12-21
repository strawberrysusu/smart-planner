// ====================================================================================
// 이 파일 한눈에 보기: ExtraReminderRepository.java
// ====================================================================================
// [화면과 자동 알림이 함께 쓰는 저장소]
// '추가 알림'을 열었을 때는 일정 하나의 설정을 읽고, 서버가 알릴 때를 확인할 때는
// 여러 회원의 설정 중 지금 검사할 것만 찾아요. 두 경우 모두 schedule_extra_reminders 표를 써요.
//
// [왜 알릴 후보를 먼저 찾나요?]
// 지금이 08시 50분이고 10분 전 알림을 찾는다면 08시 50분에 이미 시작한 일정은 늦었고,
// 09시 01분 일정은 1분 더 기다려야 해요. 08시 51분~09시 00분 일정 중 아직 알리지 않은 것만
// 먼저 꺼내요. 목록을 읽은 직후 회원이 설정을 바꿀 수 있으므로 ReminderService가 저장 직전에
// 일정을 잠그고 실제로 알릴 수 있는지 한 번 더 확인해요.
//
// [어디부터 읽으면 되나요?]
// ExtraReminderSettings에서 쓰는 짧은 이름 네 개를 먼저 보고, 자동 알림을 따라갈 때는
// ReminderService.collectExtraReminders와 맨 아래 candidates를 함께 보면 돼요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

package com.planner.notification;

// 날짜(LocalDate), 시각(LocalTime), 목록(List)과 조회 개수 등을 지정하는 Pageable을 가져와요.
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

// interface는 할 수 있는 일을 적은 약속 목록이에요. 메서드 이름을 규칙대로 쓰거나 @Query로
// 조회할 조건을 적으면 스프링이 실제로 DB에 물어보는 코드를 만들어 줘요.
// JpaRepository<ExtraReminder, Long>을 이어받아 번호가 Long인 설정 카드의 save 등도 쓸 수 있어요.
interface ExtraReminderRepository extends JpaRepository<ExtraReminder, Long> {
    // 7번 일정의 추가 알림 카드를 전부 찾아요. OrderByMinutesDesc는 분 수가 큰 것부터예요.
    // 예를 들어 [1440, 30, 5] 순서로 화면에 보낼 수 있어요.
    List<ExtraReminder> findByScheduleIdOrderByMinutesDesc(Long scheduleId);

    // 일정 번호와 분 수가 모두 맞는 카드 한 장을 찾아요. Optional은 값이 없을 수도 있는 상자예요.
    // 자동 알림을 만들기 직전, 설정이 지워지거나 복원 때 건너뛰도록 바뀌지 않았는지 확인할 때 써요.
    java.util.Optional<ExtraReminder> findByScheduleIdAndMinutes(Long scheduleId, int minutes);

    // 설정이 있는지만 참(true)이나 거짓(false)으로 물어요. 체크를 두 번 해도 중복 저장하지 않도록 해요.
    boolean existsByScheduleIdAndMinutes(Long scheduleId, int minutes);

    // 체크를 풀면 그 일정에서 지정한 분 수의 설정만 지워요. void는 돌려줄 값이 없다는 뜻이에요.
    void deleteByScheduleIdAndMinutes(Long scheduleId, int minutes);

    // 지금 확인할 후보는 아래 세 번호만 받아요. 조회 결과의 일부만 꺼내 쓰는 방법이에요.
    // getId는 추가 설정 번호(어디까지 읽었나), getUserId는 회원 번호(누구 것인가),
    // getScheduleId는 일정 번호(어느 일정을 다시 확인할까)예요. 아래 as 뒤의 이름과 짝을 이뤄요.
    interface Candidate {
        Long getId();
        Long getUserId();
        Long getScheduleId();
    }

    // Split date/time comparisons are portable across MySQL and H2. Query only the
    // rolling delivery window (now, now + lead], and skip receipts already in the bell.
    // @Query 안의 세 겹 따옴표는 여러 줄짜리 글 하나예요. 여기서는 자바 카드와 칸 이름으로
    // DB에서 꺼낼 대상을 적어요(JPQL). 콜론(:) 뒤에는 같은 이름의 메서드 인자가 들어가요.
    // 1. join은 추가 설정 r과 그 설정의 일정 s를 연결해요. Schedule의 조회 규칙이 휴지통을 제외해요.
    // 2. 지정한 분 수만 찾아요. 기본과 겹치거나 복원할 때 이 시작일·시각을 건너뛰기로 했다면 빼요.
    //    <>는 '같지 않다'예요. 기본값이 없는 경우(is null)에도 추가 알림은 허용해요.
    // 3. 시작이 지금(today와 time)보다 늦고, 지금에 분 수를 더한 때(last와 through) 이하여야 해요.
    //    23시 55분의 10분 전 알림이라면 다음 날 00시 05분까지라서 날짜도 같이 비교해요.
    // 4. not exists는 같은 일정·시작일·시각·분 수로 만든 알림이 한 건도 없어야 한다는 뜻이에요.
    // 5. 설정 번호가 after보다 큰 것부터 번호순으로 limit이 정한 수만큼 꺼내요.
    //    앞서 처리한 카드가 후보에서 빠져도 마지막으로 본 번호 다음부터 읽으면 중간이 빠지지 않아요.
    // Split date/time comparisons are portable across MySQL and H2. Query only the
    // rolling delivery window (now, now + lead], and skip receipts already in the bell.
    @Query("""
        select r.id as id, s.userId as userId, s.id as scheduleId
        from ExtraReminder r join r.schedule s
        where r.minutes = :minutes and r.id > :after
          and (s.remindMinutes is null or s.remindMinutes <> r.minutes)
          and (r.skippedDate is null or r.skippedDate <> s.scheduleDate or r.skippedTime <> s.startTime)
          and s.scheduleDate between :today and :last
          and (s.scheduleDate > :today or s.startTime > :time)
          and (s.scheduleDate < :last or s.startTime <= :through)
          and not exists (select n.id from Notification n where n.scheduleId = s.id
                  and n.occurrenceDate = s.scheduleDate and n.occurrenceTime = s.startTime and n.leadMinutes = r.minutes)
        order by r.id
        """)
    List<Candidate> candidates(int minutes, long after, LocalDate today, LocalTime time,
            LocalDate last, LocalTime through, Pageable limit);
}

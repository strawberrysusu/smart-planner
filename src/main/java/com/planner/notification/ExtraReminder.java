// ====================================================================================
// 이 파일 한눈에 보기: ExtraReminder.java
// ====================================================================================
// [화면에서 고른 '하루 전'은 어디에 남나요?]
// 내 달력의 일정 도구에서 추가 알림을 고르면 이 카드가 생겨요. 9시 회의에 10분 전과
// 하루 전을 따로 추가하면, 같은 회의에 연결된 카드 두 장에 10과 1440이 각각 적혀요.
// 기본 알림 하나는 일정 자체(Schedule)에 있어요. 여기에는 추가로 고른 것만 담아요.
//
// [왜 08시 50분 대신 10을 적나요?]
// 회의를 09시에서 11시로 미룰 수 있으니까요. 알릴 때마다 현재 시작 시각에서 10분을 빼면
// 새로 계산한 10시 50분에 맞춰 알릴 수 있어요. 제목이나 시각을 이 표에 복사할 필요가 없어요.
//
// [이 파일을 쓰는 순서]
// ExtraReminderSettings가 선택한 값을 저장해요. ReminderService가 분마다 알릴 차례인지
// 확인하고, 때가 되면 Notification을 따로 만들어요. 이 파일에는 '언제 알려 달라'는 설정이,
// Notification에는 '실제로 종에 넣었다'는 기록이 남아요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// package는 파일이 속한 묶음의 이름이에요. notification에는 종과 메일 알림 코드가 모여 있어요.
package com.planner.notification;

// import는 다른 곳에 있는 도구를 짧은 이름으로 쓰게 해 줘요.
// Schedule은 일정 한 건이고, jakarta.persistence.*는 DB와 자바를 이어 주는 이름표들이에요.
import com.planner.calendar.Schedule;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

// @Entity는 자바 객체 하나를 DB 표 한 줄과 연결해요. @Table은 그 표의 이름과 규칙을 정해요.
// @Index는 책 뒤 찾아보기처럼 '몇 분 전, 번호' 순으로 찾는 걸 도와줘요.
// @UniqueConstraint는 같은 일정 번호와 같은 분 수의 조합을 한 줄만 허용해요.
// 두 탭에서 7번 일정의 10분 전을 동시에 골라도 (7, 10)이 두 줄 생기면 안 돼요.
/** Keep offsets, not computed deadlines: edits to the start time apply immediately. */
@Entity
@Table(name = "schedule_extra_reminders", indexes = @Index(name = "idx_extra_lead_cursor",
        columnList = "minutes_before, id"), uniqueConstraints = @UniqueConstraint(
        name = "uk_extra_schedule_lead", columnNames = {"schedule_id", "minutes_before"}))
class ExtraReminder {
    // id는 추가 알림 한 건의 고유 번호예요. @GeneratedValue는 DB가 이 번호를 붙이게 해요.
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 추가 알림 여러 건이 일정 한 건을 가리켜요(@ManyToOne). schedule_id에 그 일정 번호가 들어가요.
    // LAZY는 일정을 가리켜 두었다가 일정 내용이 필요할 때 불러오는 방식이에요.
    // optional과 nullable이 false라서 연결할 일정이 꼭 있어야 해요.
    // CASCADE는 일정 줄을 영구 삭제할 때 연결된 추가 설정도 DB가 함께 지우게 해요.
    // 휴지통으로 옮길 때는 일정 줄이 남아 있으므로 설정도 남아요.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Schedule schedule;

    // DB의 minutes_before 칸을 자바에서는 minutes라고 불러요. int는 소수점 없는 정수예요.
    @Column(name = "minutes_before", nullable = false)
    private int minutes;

    // 예를 들어 9시 회의를 휴지통에 뒀다가 8시 55분에 복원했어요.
    // 이미 시간이 지난 10분 전 알림은 건너뛰고 싶어요. 이때 '이 회의의 어느 시작일·시각을
    // 건너뛸지'를 기억해요. 아직 건너뛴 적이 없으면 두 칸은 비어 있어요(null).
    // Restore must not replay an alert whose deadline elapsed in the trash.
    private java.time.LocalDate skippedDate;
    private java.time.LocalTime skippedTime;

    // 복원 처리를 맡은 ExtraReminderSettings가 불러요. 복원한 시각 대신 회의의 시작을 적어요.
    // void는 칸만 고치고 호출한 쪽에 별도로 돌려줄 값이 없다는 뜻이에요.
    void skip(Schedule s) { skippedDate = s.getScheduleDate(); skippedTime = s.getStartTime(); }

    // 지금 보려는 일정이 그때 건너뛴 일정과 같은 날, 같은 시각에 시작하는지 물어요.
    // equals는 두 값이 같은지, &&는 양쪽 조건이 다 맞는지 확인해요. boolean은 참(true) 또는
    // 거짓(false)이에요. 회의를 11시로 옮기면 09시와 달라서 false가 되고 다시 알릴 수 있어요.
    boolean skipped(Schedule s) {
        return s.getScheduleDate().equals(skippedDate) && s.getStartTime().equals(skippedTime);
    }

    // DB에서 읽은 줄로 객체를 만들 때 JPA가 쓰는 빈 생성자예요. 생성자는 객체를 만드는 첫 작업이에요.
    protected ExtraReminder() {}

    // 새로 추가할 때는 이 생성자에 일정과 분 수를 넣어요. 예를 들어 new ExtraReminder(회의, 10)이에요.
    // this.minutes는 이 카드의 칸, 오른쪽 minutes는 방금 받은 값이에요.
    ExtraReminder(Schedule schedule, int minutes) {
        this.schedule = schedule;
        this.minutes = minutes;
    }

    // 다른 파일이 private으로 감춘 분 수를 읽는 통로예요. 화면에 보낼 선택 목록을 만들 때 써요.
    int getMinutes() { return minutes; }
}

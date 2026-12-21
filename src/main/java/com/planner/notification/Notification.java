// ====================================================================================
// 이 파일 한눈에 보기: Notification.java
// ====================================================================================
// [한마디로]
// 회원에게 보여 줄 알림 한 개를 담는 카드예요. 엔티티(Entity)는 DB 장부의 한 줄을 자바로 옮겨
// 적은 카드예요. 이 카드 한 장이 notifications 표의 한 줄이고, 예를 들면
// "일정 알림 · 12월 9일 14:00 치과" 같은 문장이 들어 있어요.
//
// [왜 필요한가요]
// 이 카드가 없으면 서버가 알림을 만들어도 장부에 적어 둘 방법이 없어요. 그러면 서버를 껐다 켜거나
// 사이트를 다시 열었을 때 알림이 사라져요.
// 또 이 카드로 "같은 일정에 같은 시각의 알림을 이미 만들었나요?"를 확인해요.
// 예를 들어 내일 9시 회의에 하루 전과 10분 전을 골랐다면 각각 한 장씩 생겨요.
// 알림을 읽어도 카드는 남아 있어서, 서버를 다시 켜도 같은 알림을 또 만들지 않아요.
//
// [사이트에서 언제 실행되나요]
// 일정 시작이 가까워지면 서버가 알림을 만들어 이 카드로 장부에 적어요(ReminderService).
// 사이트 위쪽 종 버튼을 열면 이 카드들이 목록으로 보여요(NotificationController).
//
// [앞뒤로 이어지는 파일]
// ReminderService(만들어서 저장) → 이 파일 ← NotificationRepository(꺼내고 읽음 표시)
// NotificationResponses 가 이 카드를 화면에 보낼 모양으로 바꿔요.
//
// [이 파일에 나오는 낯선 말]
// - 엔티티(@Entity): "이 클래스는 DB 표와 이어진다"는 이름표예요. 객체 하나가 표의 한 줄이에요.
// - 표(table): DB 안의 엑셀 시트 한 장 같은 거예요. notifications 표에는 알림이 한 줄씩 들어 있어요.
// - 기본 키(id): 줄마다 하나씩 붙는, 서로 겹치지 않는 번호예요.
// - 색인(index): 책 뒤의 찾아보기 같은 거예요. 있으면 장부에서 원하는 줄을 빨리 찾아요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.notification 폴더(패키지)에 있어요. 알림을 만들고, 저장하고,
// 화면에 보여 주고, 메일로 보내는 파일들을 모아 둔 곳이에요.
package com.planner.notification;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - LocalDateTime: "2026-12-09 13:50" 처럼 날짜와 시각을 함께 담는 자바 기본 도구
// - jakarta.persistence 로 시작하는 것들: 자바 카드를 DB 표와 이어 주는 이름표들
//   (Entity, Table, Index, Id, GeneratedValue, GenerationType, Column)
// - LocalDate는 날짜(1월 2일), LocalTime은 시각(09시), Schedule은 알릴 일정이에요.
// - UniqueConstraint는 여러 칸을 묶어 같은 조합이 두 번 저장되는 걸 DB에서 막는 약속이에요.
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.LocalTime;
import jakarta.persistence.UniqueConstraint;
import com.planner.calendar.Schedule;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

// 회원에게 보여 줄 알림 하나 (notifications 표의 한 줄). 예: "일정 알림 · 12월 9일 14:00 치과".
// 종을 누르면 안 읽은 것부터, 그 안에서는 새것부터 보여요. 휴지통에 있는 일정의 알림은 숨겨요.
//
// @Entity: 스프링(JPA)이 이 표시를 보면 이 클래스를 DB 표와 이어 줘요. 떼면 장부에 적을 수 없어요.
// @Table(name = "notifications", indexes = ...): 표 이름을 notifications 로 하고, 아래 색인 두 개를
// 만들어 달라는 뜻이에요.
// - idx_notifications_user: "회원 번호 + 알림 번호" 순으로 찾아보기를 만들어요. 한 회원의 알림을 빨리 꺼내요.
// - idx_notifications_user_read: "회원 번호 + 읽은 시각" 순이에요. 안 읽은 알림 개수를 셀 때 써요.
// - @UniqueConstraint는 일정 번호·시작일·시작 시각·몇 분 전인지가 모두 같은 새 알림이
//   두 장 생기는 걸 막아요. 제목은 이 조합에서 뺐어요. '회의'를 '팀 회의'로 고쳐도
//   같은 날 같은 시각의 10분 전 알림을 또 받으면 안 되기 때문이에요.
@Entity
@Table(name = "notifications", indexes = {
        @Index(name = "idx_notification_mail_due", columnList = "mail_next_at, id"),
        @Index(name = "idx_notifications_user", columnList = "user_id, id"),
        @Index(name = "idx_notifications_user_read", columnList = "user_id, read_at"),
        @Index(name = "idx_notifications_created", columnList = "created_at, id"),
        @Index(name = "idx_notifications_task", columnList = "task_id, id") },
        uniqueConstraints = @UniqueConstraint(name = "uk_notification_occurrence_lead",
                columnNames = {"schedule_id", "occurrence_date", "occurrence_time", "lead_minutes"}))
public class Notification {

    // 알림마다 붙는 번호예요. @Id 는 "이 칸이 기본 키"라는 표시이고, @GeneratedValue 는
    // "번호는 DB 가 알아서 붙인다"는 표시예요. 그래서 새 알림을 만들 때 번호를 넣지 않아요.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 누구의 알림인지 (회원 번호). @Column(nullable = false) 는 "비워 둘 수 없음"이에요.
    // 주인 없는 알림은 아무에게도 보일 수 없기 때문이에요.
    @Column(nullable = false)
    private Long userId;

    // 어느 일정의 알림인지 번호로 적어 둬요. 휴지통에서 복원하면 이력도 다시 보이고,
    // TrashService가 일정을 영구 삭제할 때 이 번호로 알림도 함께 지워요.
    private Long scheduleId;

    // 예를 들어 1월 2일 09시 회의를 10분 전에 알렸다면 아래 세 값은 1월 2일, 09시, 10이에요.
    // 실제로 알림을 만든 08시 50분은 아래쪽 createdAt에 따로 적어요.
    // 이 세 칸을 추가하기 전에 만든 알림에는 값이 없을 수 있어요. 그래서 leadMinutes도
    // 값이 비어 있을 수 있는 Integer를 써요. 자바의 기본 정수형 int에는 null을 담을 수 없어요.
    private LocalDate occurrenceDate;
    private LocalTime occurrenceTime;
    private Integer leadMinutes;

    // 기본 알림과 추가 알림을 모두 여기서 같은 모양으로 만들어요.
    // (문법) static이라서 Notification.reminder(일정, 분, 문장, 지금)처럼 바로 불러요.
    // new로 빈칸 일부를 채운 카드를 만들고, 일정에서 시작 날짜와 시각을 옮긴 뒤 돌려줘요.
    // 이때는 아직 메모리 안에만 있어요. ReminderService의 record가 save를 불러 DB에 넣어요.
    static Notification reminder(Schedule schedule, int lead, String text, LocalDateTime now) {
        Notification item = new Notification(schedule.getUserId(), schedule.getId(), text, now);
        item.occurrenceDate = schedule.getScheduleDate();
        item.occurrenceTime = schedule.getStartTime();
        item.leadMinutes = lead;
        return item;
    }

    // 화면과 메일에 보여 줄 문장. 길이는 200자까지예요.
    @Column(nullable = false, length = 200)
    private String message;

    // 알림을 만든 시각 (한국 시간)
    @Column(nullable = false)
    private LocalDateTime createdAt;

    // 읽은 시각이에요. 비어 있으면(null) 아직 안 읽은 알림이에요.
    private LocalDateTime readAt;

    private static final int MAX_MAIL_ATTEMPTS = 5;

    enum MailState { PENDING, SENDING, RETRY, SENT, FAILED, CANCELLED }

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    private MailState mailState;
    private Integer mailAttempts;
    private LocalDateTime mailNextAt;
    private LocalDateTime mailSentAt;
    private LocalDate mailTaskDueDate;

    void queueMail(LocalDate taskDueDate) {
        mailTaskDueDate = taskDueDate;
        mailState = MailState.PENDING;
        mailAttempts = 0;
        mailNextAt = createdAt;
    }

    boolean claim(LocalDateTime now) {
        if (mailNextAt == null || mailNextAt.isAfter(now)) return false;
        if (mailAttempts >= MAX_MAIL_ATTEMPTS) {
            mailState = MailState.FAILED;
            mailNextAt = null;
            return false;
        }
        // 발송 중 서버가 종료되면 다음 작업자가 만료된 건을 회수한다.
        mailState = MailState.SENDING;
        mailNextAt = now.plusMinutes(5);
        mailAttempts++;
        return true;
    }

    void finish(int attempt, MailState result, LocalDateTime now) {
        if (mailState != MailState.SENDING || mailAttempts != attempt) return;
        mailNextAt = null;
        if (result == MailState.SENT) mailSentAt = now;
        if (result == MailState.RETRY) {
            if (attempt >= MAX_MAIL_ATTEMPTS) result = MailState.FAILED;
            else mailNextAt = now.plusMinutes(1L << (attempt - 1));
        }
        mailState = result;
    }

    MailState mailState() { return mailState; }
    int mailAttempts() { return mailAttempts; }
    LocalDate mailTaskDueDate() { return mailTaskDueDate; }
    LocalDateTime occurrence() { return occurrenceDate.atTime(occurrenceTime); }
    int leadMinutes() { return leadMinutes; }

    // 기본 생성자예요. 장부에서 줄을 꺼내 카드로 만들 때 JPA 가 불러요. 우리 코드는 쓰지 않아서
    // protected(같은 폴더나 상속한 곳에서만 쓸 수 있음)로 막아 뒀어요.
    protected Notification() {
    }

    // 어느 할 일의 마감 알림인지 번호로 적어 둬요. 일정 알림이면 비어 있어요(null).
    // 일정 알림은 scheduleId로, 할 일 마감 알림은 taskId로 어떤 대상의 알림인지 구분해요.
    private Long taskId;

    // 위 reminder 메서드와 자동 테스트가 쓰는 생성자예요. this.userId는 카드의 칸이고,
    // 오른쪽 userId는 호출한 곳에서 넘긴 값이에요. 같은 이름을 구분할 때 this를 써요.
    // 받은 네 값을 위의 칸에 넣어요. id 는 DB 가 붙이고, readAt 은 비워 둬서 "안 읽음"으로 시작해요.
    public Notification(Long userId, Long scheduleId, String message, LocalDateTime createdAt) {
        this(userId, scheduleId, null, message, createdAt);
    }

    // 할 일 마감 알림처럼 일정이 아닌 대상의 알림을 만들 때 써요. taskId에 그 할 일 번호를 넣어요.
    public Notification(Long userId, Long scheduleId, Long taskId, String message, LocalDateTime createdAt) {
        this.userId = userId;
        this.scheduleId = scheduleId;
        this.taskId = taskId;
        this.message = message;
        this.createdAt = createdAt;
    }

    // 아래 getXxx 메서드들은 칸의 값을 바깥에서 읽을 수 있게 열어 주는 창구예요.
    // 칸이 private 이라 바깥에서 직접 볼 수 없어서 이렇게 만들어요. 값을 바꾸는 메서드는 없어요.
    // 읽음 표시는 이 카드를 고치지 않고 NotificationRepository 의 markRead 가 DB 에 바로 적어요.
    public Long getId() {
        return id;
    }

    // 누구의 알림인지 (회원 번호)를 읽어요.
    public Long getUserId() {
        return userId;
    }

    // 일정 번호를 읽어요. 알림 자체의 번호인 getId()와 구분해요.
    public Long getScheduleId() {
        return scheduleId;
    }

    // 할 일 번호를 읽어요. 일정 알림이면 null 이에요.
    public Long getTaskId() {
        return taskId;
    }

    // 알림 문장을 읽어요.
    public String getMessage() {
        return message;
    }

    // 종에 표시할 알림이 만들어진 시각을 읽어요.
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    // 읽은 시각을 읽어요. 아직 안 읽었으면 null 이 나와요.
    public LocalDateTime getReadAt() {
        return readAt;
    }

}

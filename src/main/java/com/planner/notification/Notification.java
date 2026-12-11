// ====================================================================================
// 이 파일 한눈에 보기: Notification.java
// ====================================================================================
// [한마디로]
// 회원에게 보여 줄 알림 한 개를 담는 카드예요. 엔티티(Entity)는 DB 장부의 한 줄을 자바로 옮겨
// 적은 카드예요. 이 카드 한 장이 notifications 표의 한 줄이고, 예를 들면
// "10분 뒤 일정: 12월 9일 14:00 치과" 같은 문장이 들어 있어요.
//
// [왜 필요한가요]
// 이 카드가 없으면 서버가 알림을 만들어도 장부에 적어 둘 방법이 없어요. 그러면 서버를 껐다 켜거나
// 사이트를 다시 열었을 때 알림이 사라져요.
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
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

// 회원에게 보여 줄 알림 하나 (notifications 표의 한 줄). 예: "10분 뒤 일정: 12월 9일 14:00 치과".
// 종 버튼을 누르면 내 알림이 최근 것부터 보인다. 회원 번호로 빨리 찾도록 색인을 걸었다.
// idx_notifications_user_read 는 종 버튼이 1분마다 묻는 "안 읽은 알림 수"(회원 번호 + 읽은 시각이 빈 것)를 색인만 보고 세게 한다
//
// @Entity: 스프링(JPA)이 이 표시를 보면 이 클래스를 DB 표와 이어 줘요. 떼면 장부에 적을 수 없어요.
// @Table(name = "notifications", indexes = ...): 표 이름을 notifications 로 하고, 아래 색인 두 개를
// 만들어 달라는 뜻이에요.
// - idx_notifications_user: "회원 번호 + 알림 번호" 순으로 찾아보기를 만들어요. 한 회원의 알림을 빨리 꺼내요.
// - idx_notifications_user_read: "회원 번호 + 읽은 시각" 순이에요. 안 읽은 알림 개수를 셀 때 써요.
@Entity
@Table(name = "notifications", indexes = {
        @Index(name = "idx_notifications_user", columnList = "user_id, id"),
        @Index(name = "idx_notifications_user_read", columnList = "user_id, read_at") })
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

    // 어느 일정의 알림인지. 일정이 지워져도 알림은 남는다 (그래서 일정 표와 이어 두지 않고 번호만 적어요)
    private Long scheduleId;

    // 화면과 메일에 보여 줄 문장. 길이는 200자까지예요.
    @Column(nullable = false, length = 200)
    private String message;

    // 알림을 만든 시각 (한국 시간)
    @Column(nullable = false)
    private LocalDateTime createdAt;

    // 읽은 시각. 비어 있으면(null) 아직 안 읽은 알림이다
    private LocalDateTime readAt;

    // 기본 생성자예요. 장부에서 줄을 꺼내 카드로 만들 때 JPA 가 불러요. 우리 코드는 쓰지 않아서
    // protected(같은 폴더나 상속한 곳에서만 쓸 수 있음)로 막아 뒀어요.
    protected Notification() {
    }

    // 새 알림을 만들 때 쓰는 생성자예요. ReminderService 가 알림을 만들 때 부르고,
    // 받은 네 값을 위의 칸에 넣어요. id 는 DB 가 붙이고, readAt 은 비워 둬서 "안 읽음"으로 시작해요.
    public Notification(Long userId, Long scheduleId, String message, LocalDateTime createdAt) {
        this.userId = userId;
        this.scheduleId = scheduleId;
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

    public Long getScheduleId() {
        return scheduleId;
    }

    // 알림 문장을 읽어요.
    public String getMessage() {
        return message;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    // 읽은 시각을 읽어요. 아직 안 읽었으면 null 이 나와요.
    public LocalDateTime getReadAt() {
        return readAt;
    }

}

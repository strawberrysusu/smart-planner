// ====================================================================================
// 이 파일 한눈에 보기: RemindersResumed.java
// ====================================================================================
// [휴지통에서 회의를 되살렸을 때]
// 9시 회의에 하루 전과 10분 전 알림이 있어요. 오늘 8시 40분에 복원하면 하루 전 알림은
// 이미 지났지만 8시 50분 알림은 아직 남았어요. 둘을 구분하려면 복원한 시각을 알아야 해요.
//
// [어디로 전달되나요?]
// TrashService가 일정을 복원한 뒤 이 소식을 발행해요. ExtraReminderSettings.restored가
// 바로 받아서 이미 때가 지난 추가 알림에만 건너뛰기 표시를 해요. 이 과정은 DB 작업 한 묶음
// 안에서 진행돼요. 사용자가 종에서 읽는 Notification과 달리 서버 안에서 주고받는 소식이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

package com.planner.notification;

// 날짜와 시각을 함께 담는 자바 도구예요. 여기서는 복원한 순간을 담아요.
import java.time.LocalDateTime;

// record는 여러 값을 이름 붙여 한 묶음으로 전달할 때 쓰는 자바 문법이에요.
// new RemindersResumed(7L, now)라고 만들면 scheduleId()로 일정 번호 7을,
// at()으로 복원 시각을 읽을 수 있어요. long은 큰 정수이고 7L의 L은 그 종류를 표시해요.
// 자바가 두 값을 받아 보관하고 꺼내는 코드까지 만들어 주기 때문에 끝의 중괄호가 비어 있어요.
/** Published synchronously inside the transaction that restores the original schedule. */
public record RemindersResumed(long scheduleId, LocalDateTime at) {}

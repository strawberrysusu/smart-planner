package com.planner.calendar;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Objects;

import org.hibernate.annotations.SQLRestriction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 일정 하나 (schedules 표의 한 줄). 예: 12월 9일 14:00 치과.
// 색인(index) 두 개로 빨리 찾는다
// - idx_schedules_remind: 알림 작업이 "알릴 때가 됐는데 아직 처리하지 않은 일정"을 1분마다 찾는다
// - idx_schedules_user_date: 내 캘린더·팀 캘린더가 "이 회원의 이 달 일정"을 찾는다. 이것이 없으면 표 전체를 다 읽어서,
//   일정이 많아지면 MySQL 이 느려진다 (독립 리뷰 F6). 운영 DB 에는 ddl-auto 가 색인을 만들어 준다
// 같은 회원의 같은 요청 번호(request_id)는 한 줄만 있을 수 있다 (uk_schedules_user_request). 요청 번호가 빈 줄(NULL)은 몇 개여도 된다
@Entity
@SQLRestriction("deleted_at is null")
@Table(name = "schedules", indexes = {
        @Index(name = "idx_schedules_remind", columnList = "reminded_at, remind_at"),
        @Index(name = "idx_schedules_user_date", columnList = "user_id, schedule_date") },
        uniqueConstraints = @UniqueConstraint(name = "uk_schedules_user_request", columnNames = { "user_id", "request_id" }))
public class Schedule {

    // 요청 번호에 쓸 수 있는 글자와 길이. 화면은 crypto.randomUUID() 로 만든 36자 글자를 보낸다
    public static final int REQUEST_ID_MAX = 64;

    // 알림으로 고를 수 있는 값 (시작 몇 분 전). 5분, 10분, 30분, 1시간, 하루
    public static final List<Integer> REMIND_CHOICES = List.of(5, 10, 30, 60, 1440);

    // 한 회원이 하루에 넣을 수 있는 일정 수, 모두 합쳐 가질 수 있는 일정 수 (끝없이 넣어 DB 를 채우는 일을 막는다)
    public static final int MAX_PER_DAY = 50;
    public static final int MAX_PER_USER = 5000;

    public static final int MEMO_MAX = 500;
    public static final int LOCATION_MAX = 100;

    private Boolean allDay;

    @Column(length = MEMO_MAX)
    private String memo;

    @Column(length = LOCATION_MAX)
    private String location;

    private LocalDateTime deletedAt;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 몇 번 회원의 일정인지
    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private LocalDate scheduleDate;

    // 시작 시각. 반드시 있다
    @Column(nullable = false)
    private LocalTime startTime;

    // 끝나는 시각. 없어도 된다(null)
    private LocalTime endTime;

    @Column(nullable = false, length = 50)
    private String title;

    // 시작 몇 분 전에 알릴지 (REMIND_CHOICES 중 하나). 비어 있으면(null) 알림 없음
    private Integer remindMinutes;

    // 알릴 시각 = 날짜와 시작 시각에서 remindMinutes 만큼 뺀 시각 (한국 시간). 알림이 없으면 null
    private LocalDateTime remindAt;

    // 알림을 처리한 시각. 알림을 만들었거나, 너무 늦어서 건너뛰었으면 채워진다. 비어 있으면 아직 처리 전이다
    private LocalDateTime remindedAt;

    // "나만 보기" 일정인지. true 면 팀 캘린더에서 팀원에게 제목 대신 "비공개 일정"과 시간만 보인다.
    // 비어 있으면(null) 팀원에게 공유하는 일정이다 (이 열이 생기기 전의 일정도 그렇다)
    private Boolean privateToMe;

    // 판 번호. 고칠 때마다 1씩 늘어난다. 화면은 받은 판 번호를 고치기·지우기 요청에 같이 보내고,
    // 서버는 지금 판 번호와 다르면(다른 탭·다른 기기에서 그사이 고침) 아무것도 바꾸지 않고 409 로 답한다.
    // 비어 있으면(null) 0 으로 본다 (이 열이 생기기 전에 만든 일정. 운영 DB 에 열이 NULL 로 덧붙여진다)
    private Long revision;

    // 화면이 "일정 추가"를 보낼 때 붙인 요청 번호 (한 번 누른 추가마다 하나). 비어 있어도 된다(null).
    // 답을 받지 못해(20초 멈춤, 연결 끊김, 화면 이동) 같은 내용을 다시 보내면 같은 번호가 와서, 새 줄을 만들지 않고
    // 먼저 만든 줄을 돌려준다 (독립 리뷰 C3: 다시 누르면 같은 일정이 두 개 생겼다). 이 열이 생기기 전의 일정은 비어 있다
    @Column(length = REQUEST_ID_MAX)
    private String requestId;

    protected Schedule() {
    }

    public Schedule(Long userId, LocalDate scheduleDate, LocalTime startTime, LocalTime endTime, String title,
            Integer remindMinutes, boolean privateToMe) {
        this(userId, scheduleDate, startTime, endTime, title, remindMinutes, privateToMe, null);
    }

    public Schedule(Long userId, LocalDate scheduleDate, LocalTime startTime, LocalTime endTime, String title,
            Integer remindMinutes, boolean privateToMe, String requestId) {
        this.userId = userId;
        this.scheduleDate = scheduleDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.title = title;
        this.privateToMe = privateToMe;
        this.revision = 0L;
        this.requestId = requestId;
        changeReminder(remindMinutes, null);
    }

    // 알릴 시각 = 날짜와 시작 시각에서 minutes 만큼 뺀 시각. 알림이 없으면(null) null
    public static LocalDateTime remindAtOf(LocalDate date, LocalTime start, Integer minutes) {
        return minutes == null ? null : LocalDateTime.of(date, start).minusMinutes(minutes);
    }

    // 이 값으로 고치면 알림이 새로 걸리는지. 알릴 시각이나 시작 시각이 바뀌면 새로 걸린다 (아래 changeReminder 와 같은 규칙).
    // 새로 걸리는 알림만 "알릴 시각이 이미 지났는지" 검사한다 (CalendarService). 제목만 고치면 검사하지 않는다
    public boolean wouldRearm(LocalDate date, LocalTime start, Integer minutes) {
        LocalDateTime newRemindAt = remindAtOf(date, start, minutes);
        return newRemindAt != null
                && (!newRemindAt.equals(remindAt) || !LocalDateTime.of(date, start).equals(getStartAt()));
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public LocalDate getScheduleDate() {
        return scheduleDate;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public String getTitle() {
        return title;
    }

    public boolean isAllDay() {
        return Boolean.TRUE.equals(allDay);
    }

    public String getMemo() {
        return memo == null ? "" : memo;
    }

    public String getLocation() {
        return location == null ? "" : location;
    }

    void setDetails(boolean allDay, String memo, String location) {
        this.allDay = allDay;
        this.memo = memo;
        this.location = location;
    }

    void markDeleted(LocalDateTime now) {
        deletedAt = now;
        revision = getRevision() + 1;
    }

    public Integer getRemindMinutes() {
        return remindMinutes;
    }

    public LocalDateTime getRemindAt() {
        return remindAt;
    }

    public LocalDateTime getRemindedAt() {
        return remindedAt;
    }

    // "나만 보기" 일정이면 true
    public boolean isPrivateToMe() {
        return Boolean.TRUE.equals(privateToMe);
    }

    // 지금 판 번호 (비어 있으면 0)
    public long getRevision() {
        return revision == null ? 0 : revision;
    }

    public String getRequestId() {
        return requestId;
    }

    // 일정이 시작하는 날짜와 시각을 하나로 합친 값
    public LocalDateTime getStartAt() {
        return LocalDateTime.of(scheduleDate, startTime);
    }

    // 날짜, 시간, 제목, 알림, 나만 보기를 고친다. 판 번호가 1 늘어난다
    public void update(LocalDate scheduleDate, LocalTime startTime, LocalTime endTime, String title,
            Integer remindMinutes, boolean privateToMe) {
        LocalDateTime oldStart = getStartAt();
        this.scheduleDate = scheduleDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.title = title;
        this.privateToMe = privateToMe;
        changeReminder(remindMinutes, oldStart);
        this.revision = getRevision() + 1;
    }

    // 알림 시각을 다시 계산한다. oldStart = 고치기 전의 시작 시각 (새로 만들 때는 null).
    // 알릴 시각이나 시작 시각이 바뀌었으면 "처리했다"는 표시를 지워서 새 시각에 다시 알리게 한다.
    // (시작을 14:00 → 14:20 으로, 알림을 10분 전 → 30분 전으로 같이 바꾸면 알릴 시각은 13:50 그대로지만 일정은 바뀐 것이다.
    //  예전에는 알릴 시각만 봐서 이때 다시 알리지 않았다 — 독립 리뷰 E7)
    // 제목만 고친 것처럼 둘 다 그대로면 표시를 남겨 둔다. 이미 알린 일정을 또 알리지 않기 위해서다
    private void changeReminder(Integer minutes, LocalDateTime oldStart) {
        LocalDateTime newRemindAt = remindAtOf(scheduleDate, startTime, minutes);
        if (!Objects.equals(newRemindAt, remindAt) || !getStartAt().equals(oldStart)) {
            remindedAt = null;
        }
        remindMinutes = minutes;
        remindAt = newRemindAt;
    }

}

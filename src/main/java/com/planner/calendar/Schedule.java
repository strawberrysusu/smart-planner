// ====================================================================================
// 이 파일 한눈에 보기: Schedule.java
// ====================================================================================
// [한마디로]
// 시간이 정해진 일정 하나(예: 12월 9일 14:00 치과)를 적은 장부 한 줄을 자바로 옮겨 적은 카드예요.
// 엔티티(Entity)는 창고 장부의 한 줄을 자바로 옮겨 적은 카드 같은 거예요. 이 카드 한 장이
// DB 의 schedules 표 한 줄과 짝이에요. 알림 시각을 계산하는 규칙도 이 카드가 갖고 있어요.
//
// [왜 필요한가요]
// 일정을 저장하고, 달력에 보여 주고, 시작 전에 알려 주려면 "누구의, 언제, 무슨 일정인지"를
// 기억해야 해요. 이 카드가 없으면 서버를 껐다 켰을 때 일정이 모두 사라져요.
//
// [사이트에서 언제 실행되나요]
// 달력에서 일정을 추가, 수정, 삭제할 때 CalendarService 가 이 카드를 만들고 고치고 지워요.
// 달력과 팀 달력을 열 때도 이 카드들을 읽어 와요. 알림 작업(ReminderService)은 1분마다
// "알릴 때가 된 일정"을 이 카드로 찾아서 알림을 만들어요.
//
// [앞뒤로 이어지는 파일]
// CalendarService, ReminderService → ScheduleRepository(창고 담당) → 이 카드
//
// [이 파일에 나오는 낯선 말]
// - 표(table): DB 안의 엑셀 시트 한 장 같은 거예요. schedules 표에는 일정이 한 줄씩 들어 있어요.
// - 색인(index): 책 뒤의 "찾아보기"처럼, 표에서 원하는 줄을 빨리 찾게 도와주는 목록이에요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - @Entity, @Id, @GeneratedValue, @Column: DB 표와 이어 주는 이름표들이에요. 아래에서 풀어요.
// - 409(이미 있는 것과 부딪혔다는 뜻의 응답 번호): 이 파일의 판 번호(revision)와 관련해 나와요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.calendar 폴더(패키지)에 있어요. 달력, 일정, 날짜별 라벨을 모아 둔 곳이에요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - LocalDate / LocalTime / LocalDateTime: 날짜만 / 시각만 / 날짜와 시각을 함께 담는 자바 기본 도구
// - Objects: 두 값이 같은지 비교하는 자바 기본 도구. null 이어도 안전하게 비교해요
// - jakarta.persistence 아래의 것들: 이 클래스를 DB 표와 이어 주는 이름표와 그 설정 도구
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
// 아래 두 줄은 목록(List)과 비교 도구(Objects)예요.
import java.util.List;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
// 아래 줄들은 DB 표와 이어 주는 이름표(@Id, @Index, @Table 등)와 설정 도구예요.
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 시간이 있는 일정 하나 (schedules 표의 한 줄). 예: 12월 9일 14:00 치과.
// 색인(index) 두 개로 빨리 찾는다
// - idx_schedules_remind: 알림 작업이 "알릴 때가 됐는데 아직 처리하지 않은 일정"을 1분마다 찾는다
// - idx_schedules_user_date: 내 캘린더·팀 캘린더가 "이 회원의 이 달 일정"을 찾는다. 이것이 없으면 표 전체를 다 읽어서,
//   일정이 많아지면 MySQL 이 느려진다 (독립 리뷰 F6). 운영 DB 에는 ddl-auto 가 색인을 만들어 준다
// 같은 회원의 같은 요청 번호(request_id)는 한 줄만 있을 수 있다 (uk_schedules_user_request). 요청 번호가 빈 줄(NULL)은 몇 개여도 된다
//
// @Entity: 스프링(JPA)이 이 표시를 보면 이 클래스를 DB 표의 한 줄로 다뤄요. 떼면 저장도 조회도 안 돼요.
// @Table(name = "schedules", ...): 짝이 되는 표의 이름이 schedules 라는 뜻이에요.
// indexes: 위에서 말한 색인 두 개를 만들라는 설정이에요. columnList 는 색인에 넣을 열의 이름이에요.
// uniqueConstraints: "겹칠 수 없는 조합"이에요. 회원 번호와 요청 번호가 모두 같은 줄을 또 만들려고 하면
// DB 가 거부해요.
@Entity
@Table(name = "schedules", indexes = {
        // 알림 작업이 알릴 일정을 찾는 색인
        @Index(name = "idx_schedules_remind", columnList = "reminded_at, remind_at"),
        // 달력이 한 회원의 한 달 일정을 찾는 색인
        @Index(name = "idx_schedules_user_date", columnList = "user_id, schedule_date") },
        // 같은 회원의 같은 요청 번호가 두 줄 생기지 않게 막는 설정
        uniqueConstraints = @UniqueConstraint(name = "uk_schedules_user_request", columnNames = { "user_id", "request_id" }))
public class Schedule {

    // 요청 번호에 쓸 수 있는 글자와 길이. 화면은 crypto.randomUUID() 로 만든 36자 글자를 보낸다
    // (문법) public static final 은 "어디서나 쓸 수 있고, 객체 없이 쓰며, 값을 바꿀 수 없는" 상수예요.
    public static final int REQUEST_ID_MAX = 64;

    // 알림으로 고를 수 있는 값 (시작 몇 분 전). 5분, 10분, 30분, 1시간, 하루
    // List.of(...) 는 값이 든 목록을 만드는 자바 기본 도구예요. 1440 은 하루(24시간)를 분으로 센 값이에요.
    public static final List<Integer> REMIND_CHOICES = List.of(5, 10, 30, 60, 1440);

    // 한 회원이 하루에 넣을 수 있는 일정 수, 모두 합쳐 가질 수 있는 일정 수 (끝없이 넣어 DB 를 채우는 일을 막는다)
    public static final int MAX_PER_DAY = 50;
    public static final int MAX_PER_USER = 5000;

    // 줄마다 붙는 번호예요. 직접 정하지 않고 DB 가 저장할 때 알아서 붙여요(IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 몇 번 회원의 일정인지
    @Column(nullable = false)
    private Long userId;

    // 일정이 있는 날짜예요. 예: 2026-12-09. 비워 둘 수 없어요.
    @Column(nullable = false)
    private LocalDate scheduleDate;

    // 시작 시각. 반드시 있다
    @Column(nullable = false)
    private LocalTime startTime;

    // 끝나는 시각. 없어도 된다(null)
    private LocalTime endTime;

    // 일정 제목이에요. 비워 둘 수 없고 50글자까지예요.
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

    // 기본 생성자예요. 스프링(JPA)이 DB 에서 줄을 꺼내 카드를 만들 때 쓰므로 꼭 있어야 해요.
    // protected 라서 우리 코드는 부를 수 없어요.
    protected Schedule() {
    }

    // 새 일정 카드를 만드는 생성자예요. 요청 번호가 없는 경우예요.
    // 아래의 요청 번호가 있는 생성자에 requestId 만 null(비어 있음)로 채워서 넘겨요.
    public Schedule(Long userId, LocalDate scheduleDate, LocalTime startTime, LocalTime endTime, String title,
            Integer remindMinutes, boolean privateToMe) {
        this(userId, scheduleDate, startTime, endTime, title, remindMinutes, privateToMe, null);
    }

    // 새 일정 카드를 만드는 생성자예요. CalendarService 가 일정을 추가할 때 불러요.
    // 받은 값을 칸에 넣고, 판 번호는 0 에서 시작해요. 알림 시각은 마지막 줄의 changeReminder 가 계산해요.
    public Schedule(Long userId, LocalDate scheduleDate, LocalTime startTime, LocalTime endTime, String title,
            Integer remindMinutes, boolean privateToMe, String requestId) {
        // 회원 번호, 날짜, 시작과 끝 시각, 제목을 칸에 넣어요.
        this.userId = userId;
        this.scheduleDate = scheduleDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.title = title;
        // 나만 보기 표시, 판 번호(처음은 0), 요청 번호도 칸에 넣어요.
        this.privateToMe = privateToMe;
        this.revision = 0L;
        this.requestId = requestId;
        changeReminder(remindMinutes, null);
    }

    // 알릴 시각 = 날짜와 시작 시각에서 minutes 만큼 뺀 시각. 알림이 없으면(null) null
    // (문법) 조건 ? A : B 는 "조건이 맞으면 A, 아니면 B"예요. 예: 2026-12-09 14:00 시작에 10분 전이면
    // 13:50 이 돌아와요.
    public static LocalDateTime remindAtOf(LocalDate date, LocalTime start, Integer minutes) {
        return minutes == null ? null : LocalDateTime.of(date, start).minusMinutes(minutes);
    }

    // 이 값으로 고치면 알림이 새로 걸리는지. 알릴 시각이나 시작 시각이 바뀌면 새로 걸린다 (아래 changeReminder 와 같은 규칙).
    // 새로 걸리는 알림만 "알릴 시각이 이미 지났는지" 검사한다 (CalendarService). 제목만 고치면 검사하지 않는다
    public boolean wouldRearm(LocalDate date, LocalTime start, Integer minutes) {
        // 1단계. 고친 값으로 알릴 시각을 미리 계산해 봐요.
        LocalDateTime newRemindAt = remindAtOf(date, start, minutes);
        // 2단계. 알림이 있고, 알릴 시각이나 시작 시각 중 하나라도 지금과 다르면 true 예요.
        // (문법) && 는 "그리고"예요. || 는 "또는"이에요. ! 는 "아니다"로 뒤집어요.
        return newRemindAt != null
                && (!newRemindAt.equals(remindAt) || !LocalDateTime.of(date, start).equals(getStartAt()));
    }

    // 아래 getId 부터 getRequestId 까지는 칸의 값을 읽어 가는 메서드예요.
    // 칸이 private 라서 다른 파일은 이 메서드로만 값을 볼 수 있어요.
    // 일정 번호
    public Long getId() {
        return id;
    }

    // 이 일정의 주인 회원 번호
    public Long getUserId() {
        return userId;
    }

    // 일정이 있는 날짜
    public LocalDate getScheduleDate() {
        return scheduleDate;
    }

    // 시작 시각
    public LocalTime getStartTime() {
        return startTime;
    }

    // 끝나는 시각 (없으면 null)
    public LocalTime getEndTime() {
        return endTime;
    }

    // 제목
    public String getTitle() {
        return title;
    }

    // 시작 몇 분 전에 알릴지 (없으면 null)
    public Integer getRemindMinutes() {
        return remindMinutes;
    }

    // 알릴 시각 (없으면 null)
    public LocalDateTime getRemindAt() {
        return remindAt;
    }

    // 알림을 처리한 시각 (아직이면 null)
    public LocalDateTime getRemindedAt() {
        return remindedAt;
    }

    // "나만 보기" 일정이면 true
    // 칸이 비어 있어도(null) 에러가 나지 않도록, 값이 true 인 경우에만 true 로 답해요.
    public boolean isPrivateToMe() {
        return Boolean.TRUE.equals(privateToMe);
    }

    // 지금 판 번호 (비어 있으면 0)
    public long getRevision() {
        return revision == null ? 0 : revision;
    }

    // 일정 추가 때 붙은 요청 번호 (없으면 null)
    public String getRequestId() {
        return requestId;
    }

    // 일정이 시작하는 날짜와 시각을 하나로 합친 값
    public LocalDateTime getStartAt() {
        return LocalDateTime.of(scheduleDate, startTime);
    }

    // 날짜, 시간, 제목, 알림, 나만 보기를 고친다. 판 번호가 1 늘어난다
    // CalendarService 가 일정을 고칠 때 불러요. 값이 바뀌면 스프링(JPA)이 DB 줄도 같이 고쳐 줘요.
    public void update(LocalDate scheduleDate, LocalTime startTime, LocalTime endTime, String title,
            Integer remindMinutes, boolean privateToMe) {
        // 1단계. 바꾸기 전의 시작 시각을 적어 둬요. 알림을 다시 걸어야 하는지 비교할 때 써요.
        LocalDateTime oldStart = getStartAt();
        // 2단계. 받은 새 값으로 칸을 바꿔요.
        this.scheduleDate = scheduleDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.title = title;
        this.privateToMe = privateToMe;
        // 3단계. 알림 시각을 다시 계산하고, 판 번호를 1 올려요.
        changeReminder(remindMinutes, oldStart);
        this.revision = getRevision() + 1;
    }

    // 알림 시각을 다시 계산한다. oldStart = 고치기 전의 시작 시각 (새로 만들 때는 null).
    // 알릴 시각이나 시작 시각이 바뀌었으면 "처리했다"는 표시를 지워서 새 시각에 다시 알리게 한다.
    // (시작을 14:00 → 14:20 으로, 알림을 10분 전 → 30분 전으로 같이 바꾸면 알릴 시각은 13:50 그대로지만 일정은 바뀐 것이다.
    //  예전에는 알릴 시각만 봐서 이때 다시 알리지 않았다 — 독립 리뷰 E7)
    // 제목만 고친 것처럼 둘 다 그대로면 표시를 남겨 둔다. 이미 알린 일정을 또 알리지 않기 위해서다
    private void changeReminder(Integer minutes, LocalDateTime oldStart) {
        // 새 알릴 시각을 계산해요. 알림을 쓰지 않으면 null 이에요.
        LocalDateTime newRemindAt = remindAtOf(scheduleDate, startTime, minutes);
        // (문법) Objects.equals(a, b) 는 a 와 b 가 같은지 비교해요. 둘 다 null 이어도 에러 없이 같다고 봐요.
        // 알릴 시각이나 시작 시각이 달라졌다면 "처리했다" 표시를 지워서 아직 처리 전으로 돌려요.
        if (!Objects.equals(newRemindAt, remindAt) || !getStartAt().equals(oldStart)) {
            remindedAt = null;
        }
        // 새 알림 설정과 알릴 시각을 칸에 적어 둬요.
        remindMinutes = minutes;
        remindAt = newRemindAt;
    }

}

// ====================================================================================
// 이 파일 한눈에 보기: Schedule.java
// ====================================================================================
// [한마디로]
// 시간이 정해진 일정 하나(예: 12월 9일 14:00 치과)를 적은 장부 한 줄을 자바로 옮겨 적은 카드예요.
// 엔티티(Entity)는 창고 장부의 한 줄을 자바로 옮겨 적은 카드 같은 거예요. 이 카드 한 장이
// DB 의 schedules 표 한 줄과 짝이에요. 알림 시각을 계산하는 규칙과, 메모·주소·회의 주소 같은
// 덧붙이는 내용을 검사하는 규칙도 이 카드가 갖고 있어요.
//
// [왜 필요한가요]
// 일정을 저장하고, 달력에 보여 주고, 시작 전에 알려 주려면 "누구의, 언제, 무슨 일정인지"를
// 기억해야 해요. 이 카드가 없으면 서버를 껐다 켰을 때 일정이 모두 사라져요.
//
// [사이트에서 언제 실행되나요]
// 달력에서 일정을 추가, 수정, 삭제할 때 CalendarService 가 이 카드를 만들고 고치고 지워요.
// 지운 일정은 바로 사라지지 않고 휴지통으로 가요(moveToTrash). 휴지통에서 되살리거나 30일이 지나
// 완전히 지우는 일은 trash 폴더의 TrashService 가 해요.
// 달력과 팀 달력을 열 때도 이 카드들을 읽어 와요. 알림 작업은 1분마다
// "알릴 때가 된 일정"을 이 카드로 찾아서 알림을 만들어요.
//
// [앞뒤로 이어지는 파일]
// CalendarService, TrashService, RepeatService → ScheduleRepository(창고 담당) → 이 카드
// 이 카드는 label 폴더의 Label 에서 쓸 수 있는 색 목록(COLORS)을 가져와 일정 색을 검사해요.
//
// [이 파일에 나오는 낯선 말]
// - 표(table): DB 안의 엑셀 시트 한 장 같은 거예요. schedules 표에는 일정이 한 줄씩 들어 있어요.
// - 색인(index): 책 뒤의 "찾아보기"처럼, 표에서 원하는 줄을 빨리 찾게 도와주는 목록이에요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - @Entity, @Id, @GeneratedValue, @Column: DB 표와 이어 주는 이름표들이에요. 아래에서 풀어요.
// - 409(이미 있는 것과 부딪혔다는 뜻의 응답 번호): 이 파일의 판 번호(revision)와 관련해 나와요.
// - 휴지통: 지운 일정을 지우는 시각만 적어 두고 한동안 남겨 두는 곳이에요. 줄은 표에 그대로 있어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.calendar 폴더(패키지)에 있어요. 달력, 일정, 날짜별 라벨을 모아 둔 곳이에요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - LocalDate / LocalTime / LocalDateTime: 날짜만 / 시각만 / 날짜와 시각을 함께 담는 자바 기본 도구
// - URI, URISyntaxException: 인터넷 주소를 조각조각 나눠 읽는 도구와, 주소 모양이 틀렸을 때 나는 예외
// - Objects: 두 값이 같은지 비교하는 자바 기본 도구. null 이어도 안전하게 비교해요
// - Label: 일정에 고를 수 있는 색 목록을 갖고 있는 다른 파일이에요
// - HttpStatus: 400, 409 같은 응답 번호에 이름을 붙여 둔 목록
// - jakarta.persistence 아래의 것들: 이 클래스를 DB 표와 이어 주는 이름표와 그 설정 도구
// 회의 주소를 검사할 때 쓰는 도구 (아래 validMeetingUrl)
import java.net.URI;
import java.net.URISyntaxException;
// 날짜와 시각을 담는 도구
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
// 목록과 비교 도구
import java.util.List;
import java.util.Objects;

// 일정 색 목록(Label.COLORS)과 응답 번호 이름표
import com.planner.label.Label;
import org.springframework.http.HttpStatus;

// DB 표와 이어 주는 이름표(@Entity, @Id, @Column, @Index, @Table 등)와 설정 도구
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 시간이 있는 일정 하나 (schedules 표의 한 줄). 예: 12월 9일 14:00 치과.
//
// @Entity: 스프링(JPA)이 이 표시를 보면 이 클래스를 DB 표의 한 줄로 다뤄요. 떼면 저장도 조회도 안 돼요.
@Entity
// @SQLRestriction("deleted_at is null"): 이 카드를 DB 에서 꺼낼 때마다 "지운 시각이 비어 있는 줄만"
// 가져오라는 조건을 붙여요. 그래서 휴지통에 간 일정은 달력과 알림에 나오지 않아요.
@org.hibernate.annotations.SQLRestriction("deleted_at is null")
// @Table(name = "schedules", ...): 짝이 되는 표의 이름이 schedules 라는 뜻이에요.
// indexes: 아래 색인(index)을 만들라는 설정이에요. columnList 는 색인에 넣을 열의 이름이에요.
// - idx_schedules_trash_expiry: 휴지통 정리 작업이 "지운 지 오래된 줄"을 지운 시각 순으로 찾는다
// - idx_schedules_remind: 알림 작업이 "알릴 때가 됐는데 아직 처리하지 않은 일정"을 1분마다 찾는다
// - idx_schedules_user_date: 내 캘린더·팀 캘린더가 "이 회원의 이 달 일정"을 찾는다.
//   이것이 없으면 표 전체를 다 읽어서, 일정이 많아지면 MySQL 이 느려진다 (독립 리뷰 F6).
//   운영 DB 에는 ddl-auto 가 색인을 만들어 준다
// - idx_schedules_user_end: 지난달 이전에 시작한 명시 기간의 종료일을 회원별로 찾는다
// uniqueConstraints: "겹칠 수 없는 조합"이에요. 같은 회원의 같은 요청 번호(request_id)는 한 줄만
// 있을 수 있고(uk_schedules_user_request), 둘 다 같은 줄을 또 만들려고 하면 DB 가 거부해요.
// 요청 번호가 빈 줄(NULL)은 몇 개여도 돼요.
@Table(name = "schedules", indexes = {
        @Index(name = "idx_schedules_trash_expiry", columnList = "deleted_at, id"),
// (색인 설명은 위에 있어요. 아래도 같은 순서예요.)
        @Index(name = "idx_schedules_remind", columnList = "reminded_at, remind_at"),
        @Index(name = "idx_schedules_user_date", columnList = "user_id, schedule_date"),
        @Index(name = "idx_schedules_user_end", columnList = "user_id, end_date"),
        @Index(name = "idx_schedules_user_active_date", columnList = "user_id, deleted_at, schedule_date"),
        @Index(name = "idx_schedules_user_active_end", columnList = "user_id, deleted_at, end_date") },
// 같은 회원의 같은 요청 번호가 두 줄 생기지 않게 막는 설정
        uniqueConstraints = @UniqueConstraint(name = "uk_schedules_user_request", columnNames = { "user_id", "request_id" }))
public class Schedule {

    public static final int REQUEST_ID_MAX = 64;

    public static final List<Integer> REMIND_CHOICES = List.of(5, 10, 30, 60, 1440);

    // 한 회원이 하루에 넣을 수 있는 일정 수, 모두 합쳐 가질 수 있는 일정 수예요.
    // 끝없이 넣어 DB 를 채우는 일을 막으려는 한도예요.
    public static final int MAX_PER_DAY = 50;
    public static final int MAX_PER_USER = 5000;
    // 여러 날에 걸친 일정(기간 일정)의 최대 길이예요. 시작일과 종료일을 모두 세서 366일까지예요.
    public static final int MAX_RANGE_DAYS = 366;

    // 줄마다 붙는 번호예요. 직접 정하지 않고 DB 가 저장할 때 알아서 붙여요(IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 몇 번 회원의 일정인지예요. 비워 둘 수 없어요.
    @Column(nullable = false)
    private Long userId;

    // 일정이 시작하는 날짜예요. 예: 2026-12-09. 비워 둘 수 없어요.
    @Column(nullable = false)
    private LocalDate scheduleDate;

    // 기간 일정의 종료 날짜예요. 종일 일정은 이 날까지 포함해요.
    // 비어 있으면(null) 기간 일정이 아니라서, 예전처럼 하루짜리 일정이나 밤을 넘기는 일정으로 읽어요.
    @Column(name = "end_date")
    private LocalDate endDate;

    // 시작 시각이에요. 반드시 있어요.
    @Column(nullable = false)
    private LocalTime startTime;

    // 끝나는 시각이에요. 없어도 돼요(null).
    private LocalTime endTime;

    @Column(name = "all_day")
    private Boolean allDay;

    // 롤백한 이전 앱은 시각만 수정해 all_day=true를 남길 수 있다. 명시한 false는 같은 시각이어도 유지한다.
    public static boolean resolveAllDay(Boolean value, LocalTime start, LocalTime end) {
        return !Boolean.FALSE.equals(value) && LocalTime.MIDNIGHT.equals(start) && LocalTime.of(23, 59).equals(end);
    }

    public boolean isAllDay() {
        return resolveAllDay(allDay, startTime, endTime);
    }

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

    // 일정에 덧붙이는 내용들이에요. 모두 비어 있어도 돼요.
    // - memo: 메모 (2000자까지)
    // - memoShared: 메모를 팀원에게도 보여 줄지. 팀 달력의 응답을 만드는 CalendarResponses 가 이 값을
    //   보고, 공유하지 않은 메모는 팀원 화면에 담지 않아요
    // - address: 장소 주소 (300자까지)
    // - meetingUrl: 온라인 회의 주소 (2048자까지)
    // - eventColor: 일정에 붙이는 색 이름 (10자까지, 예: blue). 쓸 수 있는 색은 Label.COLORS 에 있어요
    @Column(length = 2000)
    private String memo;
// 메모를 팀원에게도 보여 줄지 (위 설명 참고)
    private Boolean memoShared;
// 장소 주소 (300자까지)
    @Column(length = 300)
    private String address;
// 온라인 회의 주소 (2048자까지)
    @Column(length = 2048)
    private String meetingUrl;
// 일정 색 이름 (10자까지)
    @Column(length = 10)
    private String eventColor;

    // 보상은 만들 때(라벨을 바꾸면 그때) 고정한다. 나중에 라벨의 보상을 바꿔도 그대로다.
    private Integer spoonReward;
    private Long spoonLabelId;

    private LocalDateTime completedAt;

    public int getSpoonReward() {
        return spoonReward == null ? 0 : spoonReward;
    }

    public Long getSpoonLabelId() {
        return spoonLabelId;
    }

    public boolean isCompleted() {
        return completedAt != null;
    }

    public void changeReward(Long labelId, int spoonReward) {
        this.spoonLabelId = labelId;
        this.spoonReward = spoonReward;
    }

    // 이미 지난 알림은 보낸 것으로 표시해서 뒤늦게 울리지 않게 한다
    public void skipReminder(LocalDateTime now) {
        this.remindedAt = now;
    }

    public void changeCompleted(LocalDateTime now) {
        this.completedAt = now;
        this.revision = getRevision() + 1;
    }

    @Column(name = "occurrence_label_id")
    private Long occurrenceLabelId;
    @Column(name = "occurrence_label_name", length = 20)
    private String occurrenceLabelName;
    @Column(name = "occurrence_label_color", length = 20)
    private String occurrenceLabelColor;

    public record OccurrenceLabel(Long labelId, String customName, String customColor) {}

    public OccurrenceLabel getOccurrenceLabel() {
        return occurrenceLabelId == null ? null
                : new OccurrenceLabel(occurrenceLabelId, occurrenceLabelName, occurrenceLabelColor);
    }

    public void setOccurrenceLabel(OccurrenceLabel label) {
        occurrenceLabelId = label == null ? null : label.labelId();
        occurrenceLabelName = label == null ? null : label.customName();
        occurrenceLabelColor = label == null ? null : label.customColor();
    }

    public record Details(String memo, Boolean memoShared, String address, String meetingUrl, String eventColor) {
        // (문법) record 안에서 이름만 쓰고 괄호가 없는 이 블록(압축 생성자)은, 값을 칸에 넣기 전에 한 번 검사하는 자리예요.
        // 한 칸이라도 규칙을 어기면 CalendarRuleException 으로 400(보낸 내용이 잘못됐다는 응답 번호)을 보내요.
        // 1단계. 글자 수를 검사하고 앞뒤 빈칸을 잘라 내요 (bounded 메서드).
        public Details {
            memo = bounded(memo, 2000, "메모");
            address = bounded(address, 300, "주소");
            meetingUrl = bounded(meetingUrl, 2048, "회의 URL");
            // 2단계. 회의 주소가 있으면 모양을 검사해요. 빈 문자열은 "지우기"라서 검사하지 않아요.
            if (meetingUrl != null && !meetingUrl.isEmpty() && !validMeetingUrl(meetingUrl)) {
                throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "회의 URL은 로그인 정보가 없는 올바른 https:// 주소여야 해요.");
            }
            // 3단계. 색이 있으면 Label.COLORS 에 있는 색이어야 해요. 목록에 없는 이름이면 거부해요.
            if (eventColor != null && !eventColor.isEmpty() && !Label.COLORS.contains(eventColor)) {
                throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "일정 색상을 다시 골라 주세요.");
            }
        }
        // 글자 수를 검사하는 도우미예요. null 이면 그대로 null 을 돌려줘서 "건드리지 않음"을 지켜요.
        // 값이 있으면 앞뒤 빈칸을 자르고(strip), 한도(max)를 넘으면 "메모은(는) 2000자 이하여야 해요." 같은
        // 문장과 함께 400 을 보내요. 한도 안이면 잘라 낸 값을 돌려줘요.
        private static String bounded(String value, int max, String name) {
            if (value == null) return null;
// 한도 검사: 앞뒤 빈칸을 자른 글자 수가 한도를 넘으면 400 으로 거부해요.
            String clean = value.strip();
            if (clean.length() > max) throw new CalendarRuleException(HttpStatus.BAD_REQUEST,
                    name + "은(는) " + max + "자 이하여야 해요.");
// 통과하면 잘라 낸 값을 돌려줘요.
            return clean;
        }
        // 회의 주소가 안전한 모양인지 검사해요. 다음을 모두 만족해야 true 예요.
        // - 주소가 https 로 시작한다 (대소문자는 상관없다)
        // - 주소에 사이트 이름(host)이 들어 있다
        // - https://아이디:비밀번호@... 처럼 로그인 정보가 주소에 섞여 있지 않다
        // - 포트 번호가 65535 이하다 (포트가 없으면 -1 이라서 통과해요)
        // - 빈칸, 줄바꿈 같은 눈에 안 보이는 글자가 없다
        // 주소 모양이 아예 틀려서 읽을 수 없으면(URISyntaxException) false 예요.
        private static boolean validMeetingUrl(String value) {
            try {
// 주소를 조각(종류, 사이트 이름, 로그인 정보, 포트)으로 나눠서 하나씩 확인해요.
                URI uri = new URI(value);
                return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
// 로그인 정보가 없고 포트가 범위 안이며,
                        && uri.getRawUserInfo() == null && uri.getPort() <= 65535
// 빈칸·제어 글자·눈에 안 보이는 서식 글자가 하나도 없어야 해요.
                        && value.codePoints().noneMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c)
                                || Character.isISOControl(c) || Character.getType(c) == Character.FORMAT);
            } catch (URISyntaxException ex) {
                return false;
            }
        }
    }

    // ------------------------------------------------------------------------------
    // applyDetails: 덧붙이는 내용 고치기
    // ------------------------------------------------------------------------------
    // [하는 일] 위 Details 묶음에서 null 이 아닌 칸만 이 일정에 반영해요.
    // [언제 불리나요] CalendarService 가 일정을 새로 만들거나 고칠 때, RepeatService 가 반복 일정의 새 줄에
    //   원본의 메모·주소·색을 옮겨 적을 때예요.
    // [받는 것] patch = 위 Details 묶음. 통째로 null 이면 아무것도 하지 않아요.
    // 각 칸은 null 이면 그대로 두고, 빈 문자열이면 emptyToNull 로 null 로 바꿔서 지워요.
    // 마지막 줄: 메모가 없어졌으면 "팀원에게 공유" 표시도 끄는 게 맞아서 false 로 맞춰요.
    public void applyDetails(Details patch) {
        if (patch == null) return;
        // 칸마다 "비어 있지 않을 때만" 고쳐요. 빈 문자열은 지우라는 뜻이라 null 로 바꿔 저장해요.
        if (patch.memo() != null) memo = emptyToNull(patch.memo());
        if (patch.memoShared() != null) memoShared = patch.memoShared();
        if (patch.address() != null) address = emptyToNull(patch.address());
        if (patch.meetingUrl() != null) meetingUrl = emptyToNull(patch.meetingUrl());
        if (patch.eventColor() != null) eventColor = emptyToNull(patch.eventColor());
        // 메모가 없으면 팀원에게 공유할 메모도 없으니 공유 표시를 끈다.
        if (memo == null) memoShared = false;
    }

    // 빈 문자열이면 null 로 바꿔 "비어 있음"으로 저장하는 도우미예요.
    private static String emptyToNull(String value) { return value.isEmpty() ? null : value; }
    // 아래 getMemo 부터 getEventColor 까지는 덧붙이는 칸의 값을 읽어 가는 메서드예요.
    // memoShared 는 칸이 비어 있어도(null) 에러가 나지 않도록, 값이 true 인 경우에만 true 로 답해요.
    public String getMemo() { return memo; }
    public boolean isMemoShared() { return Boolean.TRUE.equals(memoShared); }
// 주소, 회의 주소, 색 이름도 같은 방식이에요.
    public String getAddress() { return address; }
    public String getMeetingUrl() { return meetingUrl; }
    public String getEventColor() { return eventColor; }

    // 판 번호. 고칠 때마다 1씩 늘어난다. 화면은 받은 판 번호를 고치기·지우기 요청에 같이 보내고,
    // 서버는 지금 판 번호와 다르면(다른 탭·다른 기기에서 그사이 고침) 아무것도 바꾸지 않고 409 로 답한다.
    // 비어 있으면(null) 0 으로 본다 (이 열이 생기기 전에 만든 일정. 운영 DB 에 열이 NULL 로 덧붙여진다)
    private Long revision;

    // 화면이 "일정 추가"를 보낼 때 붙인 요청 번호 (한 번 누른 추가마다 하나). 비어 있어도 된다(null).
    // 답을 받지 못해(20초 멈춤, 연결 끊김, 화면 이동) 같은 내용을 다시 보내면 같은 번호가 와서,
    // 새 줄을 만들지 않고 먼저 만든 줄을 돌려준다
    // (독립 리뷰 C3: 다시 누르면 같은 일정이 두 개 생겼다). 이 열이 생기기 전의 일정은 비어 있다
    @Column(length = REQUEST_ID_MAX)
    private String requestId;

    // 휴지통으로 보낸 시각이에요. 비어 있으면(null) 평범한 일정이고, 값이 있으면 휴지통에 있는 일정이에요.
    // 위 @SQLRestriction 때문에 값이 있는 줄은 달력과 알림에서 빠져요.
    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    // 일정을 휴지통으로 보내요. 줄을 지우지 않고 지운 시각(now)만 적어 둬요. 판 번호도 1 올려요.
    // CalendarService 의 deleteSchedule 이 불러요. 되살리기와 30일 뒤 완전히 지우기는 TrashService 가 해요.
    public void moveToTrash(LocalDateTime now) {
        // 지운 시각을 적고 판 번호를 올려요. 줄은 표에 남아요.
        deletedAt = now;
        revision = getRevision() + 1;
    }

    // 기본 생성자예요. 스프링(JPA)이 DB 에서 줄을 꺼내 카드를 만들 때 쓰므로 꼭 있어야 해요.
    // protected 라서 우리 코드는 부를 수 없어요.
    protected Schedule() {
    }

    // 새 일정 카드를 만드는 생성자예요. 요청 번호도 종료 날짜도 없는 경우예요.
    // 아래 생성자에 requestId 만 null(비어 있음)로 채워서 넘겨요.
    public Schedule(Long userId, LocalDate scheduleDate, LocalTime startTime, LocalTime endTime, String title,
            Integer remindMinutes, boolean privateToMe) {
        this(userId, scheduleDate, startTime, endTime, title, remindMinutes, privateToMe, null);
    }

    // 새 일정 카드를 만드는 생성자예요. 종료 날짜가 없는 경우라서, 아래 생성자에 endDate 를 null 로 채워 넘겨요.
    public Schedule(Long userId, LocalDate scheduleDate, LocalTime startTime, LocalTime endTime, String title,
            Integer remindMinutes, boolean privateToMe, String requestId) {
        this(userId, scheduleDate, null, startTime, endTime, title, remindMinutes, privateToMe, requestId);
    }

    // 새 일정 카드를 만드는 생성자예요. CalendarService 가 일정을 추가할 때 불러요.
    // 받은 값을 칸에 넣고, 판 번호는 0 에서 시작해요. 알림 시각은 마지막 줄의 changeReminder 가 계산해요.
    public Schedule(Long userId, LocalDate scheduleDate, LocalDate endDate, LocalTime startTime, LocalTime endTime,
            String title, Integer remindMinutes, boolean privateToMe, String requestId) {
        this(userId, scheduleDate, endDate, startTime, endTime, title, remindMinutes, privateToMe, requestId,
                resolveAllDay(null, startTime, endTime));
    }

    Schedule(Long userId, LocalDate scheduleDate, LocalDate endDate, LocalTime startTime, LocalTime endTime,
            String title, Integer remindMinutes, boolean privateToMe, String requestId, boolean allDay) {
        this.allDay = allDay;
        // 받은 값을 칸에 넣어요 (회원 번호, 날짜, 시각, 제목, 나만 보기).
        this.endDate = endDate;
        this.userId = userId;
        // 날짜와 시작·끝 시각을 넣어요.
        this.scheduleDate = scheduleDate;
        this.startTime = startTime;
        this.endTime = endTime;
        // 제목과 나만 보기 표시를 넣어요.
        this.title = title;
        this.privateToMe = privateToMe;
        // 판 번호는 0 에서 시작하고, 요청 번호도 칸에 넣어요.
        this.revision = 0L;
        this.requestId = requestId;
        // 알림 시각은 아래 changeReminder 가 계산해서 채워요.
        changeReminder(remindMinutes, null);
    }

    // 알릴 시각 = 날짜와 시작 시각에서 minutes 만큼 뺀 시각. 알림이 없으면(null) null
    // (문법) 조건 ? A : B 는 "조건이 맞으면 A, 아니면 B"예요. 예: 2026-12-09 14:00 시작에 10분 전이면
    // 13:50 이 돌아와요.
    public static LocalDateTime remindAtOf(LocalDate date, LocalTime start, Integer minutes) {
        return minutes == null ? null : LocalDateTime.of(date, start).minusMinutes(minutes);
    }

    // 이 값으로 고치면 알림이 새로 걸리는지. 알릴 시각이나 시작 시각이 바뀌면 새로 걸린다
    // (아래 changeReminder 와 같은 규칙).
    // 새로 걸리는 알림만 "알릴 시각이 이미 지났는지" 검사한다 (CalendarService). 제목만 고치면 검사하지 않는다
    // 알림이 있고, 알릴 시각이나 시작 시각 중 하나라도 지금과 다르면 true 예요.
    // (문법) && 는 "그리고"예요. || 는 "또는"이에요. ! 는 "아니다"로 뒤집어요.
    public boolean wouldRearm(LocalDate date, LocalTime start, Integer minutes) {
        LocalDateTime newRemindAt = remindAtOf(date, start, minutes);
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

    // 일정이 시작하는 날짜
    public LocalDate getScheduleDate() {
        return scheduleDate;
    }

    // 기간 일정의 종료 날짜 (기간 일정이 아니면 null)
    public LocalDate getEndDate() {
        return endDate;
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

    // 날짜, 종료 날짜, 시간, 제목, 알림, 나만 보기를 고친다. 판 번호가 1 늘어난다
    // CalendarService 의 updateSchedule 이 일정을 고칠 때 불러요. 값이 바뀌면 스프링(JPA)이 DB 줄도 같이 고쳐 줘요.
    // 메모·주소 같은 덧붙이는 내용은 이 메서드가 아니라 위의 applyDetails 가 따로 고쳐요.
    public void update(LocalDate scheduleDate, LocalDate endDate, LocalTime startTime, LocalTime endTime,
            String title, Integer remindMinutes, boolean privateToMe) {
        update(scheduleDate, endDate, startTime, endTime, title, remindMinutes, privateToMe,
                resolveAllDay(null, startTime, endTime));
    }

    void update(LocalDate scheduleDate, LocalDate endDate, LocalTime startTime, LocalTime endTime,
            String title, Integer remindMinutes, boolean privateToMe, boolean allDay) {
        LocalDateTime oldStart = getStartAt();
        this.allDay = allDay;
        // 2단계. 받은 새 값으로 칸을 바꿔요.
        this.endDate = endDate;
        // 날짜와 시작·끝 시각을 바꿔요.
        this.scheduleDate = scheduleDate;
        this.startTime = startTime;
        this.endTime = endTime;
        // 제목과 나만 보기 표시를 바꿔요.
        this.title = title;
        this.privateToMe = privateToMe;
        // 3단계. 알림 시각을 다시 계산하고, 판 번호를 1 올려요.
        changeReminder(remindMinutes, oldStart);
        this.revision = getRevision() + 1;
    }

    // 알림 시각을 다시 계산한다. oldStart = 고치기 전의 시작 시각 (새로 만들 때는 null).
    // 알릴 시각이나 시작 시각이 바뀌었으면 "처리했다"는 표시를 지워서 새 시각에 다시 알리게 한다.
    // (시작을 14:00 → 14:20 으로, 알림을 10분 전 → 30분 전으로 같이 바꾸면
    //  알릴 시각은 13:50 그대로지만 일정은 바뀐 것이다.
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

package com.planner.calendar;

import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.planner.label.Label;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.springframework.http.HttpStatus;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@org.hibernate.annotations.SQLRestriction("deleted_at is null")
@Table(name = "schedules", indexes = {
        @Index(name = "idx_schedules_trash_expiry", columnList = "deleted_at, id"),
        @Index(name = "idx_schedules_remind", columnList = "reminded_at, remind_at"),
        @Index(name = "idx_schedules_user_date", columnList = "user_id, schedule_date"),
        @Index(name = "idx_schedules_user_end", columnList = "user_id, end_date"),
        @Index(name = "idx_schedules_user_active_date", columnList = "user_id, deleted_at, schedule_date"),
        @Index(name = "idx_schedules_user_active_end", columnList = "user_id, deleted_at, end_date") },
        uniqueConstraints = @UniqueConstraint(name = "uk_schedules_user_request", columnNames = { "user_id", "request_id" }))
public class Schedule {

    public static final int REQUEST_ID_MAX = 64;

    public static final int MIDNIGHT = -1;
    public static final List<Integer> REMIND_CHOICES = List.of(5, 10, 30, 60, 1440, MIDNIGHT);

    public static final int MAX_PER_DAY = 50;
    public static final int MAX_PER_USER = 5000;
    public static final int MAX_RANGE_DAYS = 366;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private LocalDate scheduleDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(nullable = false)
    private LocalTime startTime;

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

    @Column(nullable = false, length = 50)
    private String title;

    private Integer remindMinutes;

    private LocalDateTime remindAt;

    private LocalDateTime remindedAt;

    private Boolean privateToMe;

    // 이 일정을 보여 줄 팀. 나만 보기면 비어 있다. 팀이 없는 회원의 일정은 나만 보기가 아니어도 비어 있다가 첫 팀에 들어갈 때 채워진다.
    @ElementCollection(fetch = FetchType.EAGER)
    @BatchSize(size = 500)
    @OnDelete(action = OnDeleteAction.CASCADE)
    @CollectionTable(name = "schedule_teams", joinColumns = @JoinColumn(name = "schedule_id"),
            indexes = @Index(name = "idx_schedule_teams_team", columnList = "team_id"))
    @Column(name = "team_id", nullable = false)
    private Set<Long> teamIds = new HashSet<>();

    @Column(length = 2000)
    private String memo;
    private Boolean memoShared;
    @Column(length = 300)
    private String address;
    @Column(length = 2048)
    private String meetingUrl;
    @Column(length = 10)
    private String eventColor;
    private Boolean important;

    public boolean isImportant() { return Boolean.TRUE.equals(important); }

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

    public record Details(String memo, Boolean memoShared, String address, String meetingUrl, String eventColor, Boolean important) {
        public Details(String memo, Boolean memoShared, String address, String meetingUrl, String eventColor) {
            this(memo, memoShared, address, meetingUrl, eventColor, null);
        }

        public Details {
            memo = bounded(memo, 2000, "메모");
            address = bounded(address, 300, "주소");
            meetingUrl = bounded(meetingUrl, 2048, "회의 URL");
            if (meetingUrl != null && !meetingUrl.isEmpty() && !validMeetingUrl(meetingUrl)) {
                throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "회의 URL은 로그인 정보가 없는 올바른 https:// 주소여야 해요.");
            }
            if (eventColor != null && !eventColor.isEmpty() && !Label.COLORS.contains(eventColor)) {
                throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "일정 색상을 다시 골라 주세요.");
            }
        }
        private static String bounded(String value, int max, String name) {
            if (value == null) return null;
            String clean = value.strip();
            if (clean.length() > max) throw new CalendarRuleException(HttpStatus.BAD_REQUEST,
                    name + "은(는) " + max + "자 이하여야 해요.");
            return clean;
        }
        private static boolean validMeetingUrl(String value) {
            try {
                URI uri = new URI(value);
                return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                        && uri.getRawUserInfo() == null && uri.getPort() <= 65535
                        && value.codePoints().noneMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c)
                                || Character.isISOControl(c) || Character.getType(c) == Character.FORMAT);
            } catch (URISyntaxException ex) {
                return false;
            }
        }
    }

    public void applyDetails(Details patch) {
        if (patch == null) return;
        if (patch.memo() != null) memo = emptyToNull(patch.memo());
        if (patch.memoShared() != null) memoShared = patch.memoShared();
        if (patch.address() != null) address = emptyToNull(patch.address());
        if (patch.meetingUrl() != null) meetingUrl = emptyToNull(patch.meetingUrl());
        if (patch.important() != null) important = patch.important();
        if (patch.eventColor() != null) eventColor = emptyToNull(patch.eventColor());
        if (memo == null) memoShared = false;
    }

    private static String emptyToNull(String value) { return value.isEmpty() ? null : value; }
    public String getMemo() { return memo; }
    public boolean isMemoShared() { return Boolean.TRUE.equals(memoShared); }
    public String getAddress() { return address; }
    public String getMeetingUrl() { return meetingUrl; }
    public String getEventColor() { return eventColor; }

    private Long revision;

    @Column(length = REQUEST_ID_MAX)
    private String requestId;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    public void moveToTrash(LocalDateTime now) {
        deletedAt = now;
        revision = getRevision() + 1;
    }

    protected Schedule() {
    }

    public Schedule(Long userId, LocalDate scheduleDate, LocalTime startTime, LocalTime endTime, String title,
            Integer remindMinutes, boolean privateToMe) {
        this(userId, scheduleDate, startTime, endTime, title, remindMinutes, privateToMe, null);
    }

    public Schedule(Long userId, LocalDate scheduleDate, LocalTime startTime, LocalTime endTime, String title,
            Integer remindMinutes, boolean privateToMe, String requestId) {
        this(userId, scheduleDate, null, startTime, endTime, title, remindMinutes, privateToMe, requestId);
    }

    public Schedule(Long userId, LocalDate scheduleDate, LocalDate endDate, LocalTime startTime, LocalTime endTime,
            String title, Integer remindMinutes, boolean privateToMe, String requestId) {
        this(userId, scheduleDate, endDate, startTime, endTime, title, remindMinutes, privateToMe, requestId,
                resolveAllDay(null, startTime, endTime));
    }

    Schedule(Long userId, LocalDate scheduleDate, LocalDate endDate, LocalTime startTime, LocalTime endTime,
            String title, Integer remindMinutes, boolean privateToMe, String requestId, boolean allDay) {
        this.allDay = allDay;
        this.endDate = endDate;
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

    public static LocalDateTime remindAtOf(LocalDate date, LocalTime start, Integer minutes) {
        if (minutes == null) return null;
        return minutes == MIDNIGHT ? date.atStartOfDay() : LocalDateTime.of(date, start).minusMinutes(minutes);
    }

    public LocalDateTime reminderTime(int minutes) {
        return remindAtOf(scheduleDate, startTime, minutes);
    }

    public boolean reminderActive(int minutes, LocalDateTime now) {
        return minutes == MIDNIGHT ? scheduleDate.equals(now.toLocalDate()) : now.isBefore(getStartAt());
    }

    public boolean wouldRearm(LocalDate date, LocalTime start, Integer minutes) {
        LocalDateTime newRemindAt = remindAtOf(date, start, minutes);
        return newRemindAt != null
                && (!newRemindAt.equals(remindAt)
                    || followsStart(minutes) && !LocalDateTime.of(date, start).equals(getStartAt()));
    }

    // 당일 0시 알림은 날짜만 따르므로 시작 시각만 바뀌면 다시 확인하거나 보내지 않는다
    private static boolean followsStart(Integer minutes) {
        return minutes == null || minutes != MIDNIGHT;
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

    public LocalDate getEndDate() {
        return endDate;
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

    public Integer getRemindMinutes() {
        return remindMinutes;
    }

    public LocalDateTime getRemindAt() {
        return remindAt;
    }

    public LocalDateTime getRemindedAt() {
        return remindedAt;
    }

    public boolean isPrivateToMe() {
        return Boolean.TRUE.equals(privateToMe);
    }

    public List<Long> getTeamIds() {
        return teamIds.stream().sorted().toList();
    }

    public boolean isSharedWith(Long teamId) {
        return !isPrivateToMe() && teamIds.contains(teamId);
    }

    public void shareWith(Set<Long> chosen) {
        teamIds.retainAll(chosen);
        teamIds.addAll(chosen);
    }

    public long getRevision() {
        return revision == null ? 0 : revision;
    }

    public String getRequestId() {
        return requestId;
    }

    public LocalDateTime getStartAt() {
        return LocalDateTime.of(scheduleDate, startTime);
    }

    public void update(LocalDate scheduleDate, LocalDate endDate, LocalTime startTime, LocalTime endTime,
            String title, Integer remindMinutes, boolean privateToMe) {
        update(scheduleDate, endDate, startTime, endTime, title, remindMinutes, privateToMe,
                resolveAllDay(null, startTime, endTime));
    }

    void update(LocalDate scheduleDate, LocalDate endDate, LocalTime startTime, LocalTime endTime,
            String title, Integer remindMinutes, boolean privateToMe, boolean allDay) {
        LocalDateTime oldStart = getStartAt();
        this.allDay = allDay;
        this.endDate = endDate;
        this.scheduleDate = scheduleDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.title = title;
        this.privateToMe = privateToMe;
        changeReminder(remindMinutes, oldStart);
        this.revision = getRevision() + 1;
    }

    private void changeReminder(Integer minutes, LocalDateTime oldStart) {
        LocalDateTime newRemindAt = remindAtOf(scheduleDate, startTime, minutes);
        if (!Objects.equals(newRemindAt, remindAt) || followsStart(minutes) && !getStartAt().equals(oldStart)) {
            remindedAt = null;
        }
        remindMinutes = minutes;
        remindAt = newRemindAt;
    }

}

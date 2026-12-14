package com.planner.task;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 할 일 하나 (tasks 표의 한 줄). 예: "12월 15일까지 제안서 정리".
//
// 마감 알림은 일정 알림(schedules)과 같은 방식으로 처리한다. 다만 일정처럼 "몇 분 전"이 아니라
// 마감까지 남은 날에 따라 세 단계(곧 마감 soon, 오늘 today, 지남 overdue)로 한 번씩 알린다.
// reminded_tone 에 마지막으로 알린 단계를 적어 두어, 같은 단계에서는 다시 알리지 않는다.
// 마감일이 바뀌면 이 표시를 지워서 새 날짜에 다시 알린다.
@Entity
@Table(name = "tasks", indexes = {
        @Index(name = "idx_tasks_user_due", columnList = "user_id, due_date, completed"),
        @Index(name = "idx_tasks_remind", columnList = "completed, due_date, reminded_tone") },
        uniqueConstraints = @UniqueConstraint(name = "uk_tasks_user_key", columnNames = { "user_id", "client_key" }))
public class Task {

    public static final int KEY_MAX = 64;
    public static final int LIST_KEY_MAX = 64;
    public static final int TITLE_MAX = 200;
    public static final int NOTES_MAX = 2000;
    public static final int SUBTASKS_MAX = 50;
    public static final int SUBTASK_TITLE_MAX = 120;
    // 한 회원이 가질 수 있는 할 일 수 (끝없이 넣어 DB 를 채우는 일을 막는다)
    public static final int MAX_PER_USER = 5000;

    // 마감 임박으로 알리는 범위 (오늘부터 3일 뒤까지)
    public static final int SOON_DAYS = 3;
    // 마감이 지난 뒤에도 며칠까지 알릴지 (그 뒤로는 조용히 한다)
    public static final int OVERDUE_DAYS = 7;

    public static final String TONE_SOON = "soon";
    public static final String TONE_TODAY = "today";
    public static final String TONE_OVERDUE = "overdue";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    // 화면이 쓰는 할 일 번호. 브라우저에 있던 할 일을 서버로 옮길 때 그대로 쓴다
    @Column(name = "client_key", nullable = false, length = KEY_MAX)
    private String clientKey;

    // 어느 목록에 속하는지 (task_lists.client_key)
    @Column(name = "list_key", nullable = false, length = LIST_KEY_MAX)
    private String listKey;

    @Column(nullable = false, length = TITLE_MAX)
    private String title;

    @Column(nullable = false, length = NOTES_MAX)
    private String notes;

    // 마감일. 없어도 된다(null). 있으면 그날이 D-DAY 다
    @Column(name = "due_date")
    private LocalDate dueDate;

    // focus, collab, recovery 중 하나 (화면의 에너지 층)
    @Column(nullable = false, length = 20)
    private String layer;

    // 이 할 일이 쓰는 스푼 수 (음수는 회복)
    @Column(nullable = false)
    private double spoons;

    @Column(nullable = false)
    private boolean completed;

    @Column(nullable = false)
    private boolean starred;

    // 화면이 만든 시각 (1970년 1월 1일부터 센 밀리초). 화면의 순서를 그대로 지키려고 그 값을 저장한다
    @Column(nullable = false)
    private long createdAt;

    // 하위 할 일 목록을 JSON 글자로 저장한다. 예: [{"id":"st-1","title":"초안","completed":false}]
    @Column(columnDefinition = "text")
    private String subtasks;

    // 마지막으로 마감 알림을 만든 단계 (soon/today/overdue). 비어 있으면 아직 알리지 않았다
    @Column(name = "reminded_tone", length = 20)
    private String remindedTone;

    // 보관함으로 옮긴 시각 (1970년부터 센 밀리초). 비어 있으면 아직 보관하지 않은 할 일이다.
    // 다 한 할 일(completed)과 마감이 지난 할 일(overdue)을 화면의 할 일 목록에서 빼서 보관함에 모아 둔다.
    // 지우는 것이 아니어서 언제든 복원할 수 있고, 마감일도 그대로 남는다
    @Column(name = "archived_at")
    private Long archivedAt;

    // 보관한 까닭: completed(다 해서) 또는 overdue(마감이 지나서). archivedAt 이 비어 있으면 null
    @Column(name = "archive_reason", length = 20)
    private String archiveReason;

    protected Task() {
    }

    public Task(Long userId, String clientKey, String listKey, String title, String notes, LocalDate dueDate,
            String layer, double spoons, boolean completed, boolean starred, long createdAt, String subtasks) {
        this.userId = userId;
        this.clientKey = clientKey;
        this.listKey = listKey;
        this.title = title;
        this.notes = notes;
        this.dueDate = dueDate;
        this.layer = layer;
        this.spoons = spoons;
        this.completed = completed;
        this.starred = starred;
        this.createdAt = createdAt;
        this.subtasks = subtasks;
    }

    // 보관 상태까지 한 번에 넣어 만들 때 쓴다 (화면이 보관함에서 복원한 내용을 그대로 보낼 수 있다)
    public Task(Long userId, String clientKey, String listKey, String title, String notes, LocalDate dueDate,
            String layer, double spoons, boolean completed, boolean starred, long createdAt, String subtasks,
            Long archivedAt, String archiveReason) {
        this(userId, clientKey, listKey, title, notes, dueDate, layer, spoons, completed, starred, createdAt, subtasks);
        this.archivedAt = archivedAt;
        this.archiveReason = archiveReason;
    }

    // 이 마감일이 오늘(today) 기준으로 어느 알림 단계인지. 알릴 범위 밖이면 null
    public static String toneOf(LocalDate dueDate, LocalDate today) {
        if (dueDate == null) {
            return null;
        }
        long days = ChronoUnit.DAYS.between(today, dueDate);
        if (days > SOON_DAYS || days < -OVERDUE_DAYS) {
            return null;
        }
        if (days < 0) {
            return TONE_OVERDUE;
        }
        if (days == 0) {
            return TONE_TODAY;
        }
        return TONE_SOON;
    }

    // 마감일, 목록, 내용을 고친다. 마감일이 바뀌면 "알린 단계"를 지워 새 날짜에 다시 알린다.
    // 다 했던 할 일을 다시 열어도(completed true -> false) 같은 단계에 다시 알리지는 않는다
    public void update(String listKey, String title, String notes, LocalDate dueDate, String layer, double spoons,
            boolean completed, boolean starred, String subtasks, Long archivedAt, String archiveReason) {
        if (!Objects.equals(this.dueDate, dueDate)) {
            this.remindedTone = null;
        }
        this.listKey = listKey;
        this.title = title;
        this.notes = notes;
        this.dueDate = dueDate;
        this.layer = layer;
        this.spoons = spoons;
        this.completed = completed;
        this.starred = starred;
        this.subtasks = subtasks;
        this.archivedAt = archivedAt;
        this.archiveReason = archiveReason;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getClientKey() {
        return clientKey;
    }

    public String getListKey() {
        return listKey;
    }

    public String getTitle() {
        return title;
    }

    public String getNotes() {
        return notes;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public String getLayer() {
        return layer;
    }

    public double getSpoons() {
        return spoons;
    }

    public boolean isCompleted() {
        return completed;
    }

    public boolean isStarred() {
        return starred;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public String getSubtasks() {
        return subtasks;
    }

    public String getRemindedTone() {
        return remindedTone;
    }

    public Long getArchivedAt() {
        return archivedAt;
    }

    public String getArchiveReason() {
        return archiveReason;
    }

}

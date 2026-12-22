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

@Entity
@Table(name = "tasks", indexes = {
        @Index(name = "idx_tasks_user_due", columnList = "user_id, due_date, completed"),
        @Index(name = "idx_tasks_remind", columnList = "completed, due_date, reminded_tone"),
        @Index(name = "idx_tasks_user_id", columnList = "user_id, id"),
        @Index(name = "idx_tasks_user_list", columnList = "user_id, list_key") },
        uniqueConstraints = @UniqueConstraint(name = "uk_tasks_user_key", columnNames = { "user_id", "client_key" }))
public class Task {

    public static final int KEY_MAX = 64;
    public static final int LIST_KEY_MAX = 64;
    public static final int TITLE_MAX = 200;
    public static final int NOTES_MAX = 2000;
    public static final int SUBTASKS_MAX = 50;
    public static final int SUBTASK_TITLE_MAX = 120;
    public static final int MAX_PER_USER = 5000;

    public static final int SOON_DAYS = 3;
    public static final int OVERDUE_DAYS = 7;

    public static final String TONE_SOON = "soon";
    public static final String TONE_TODAY = "today";
    public static final String TONE_OVERDUE = "overdue";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long revision = 0L;

    public long getRevision() {
        return revision == null ? 0L : revision;
    }

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "client_key", nullable = false, length = KEY_MAX)
    private String clientKey;

    @Column(name = "list_key", nullable = false, length = LIST_KEY_MAX)
    private String listKey;

    @Column(nullable = false, length = TITLE_MAX)
    private String title;

    @Column(nullable = false, length = NOTES_MAX)
    private String notes;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "due_time", length = 5)
    private String dueTime;

    @Column(name = "starred_at")
    private Long starredAt;

    public String getDueTime() { return dueTime; }

    public Long getStarredAt() { return starredAt; }

    void setDueTime(String time) {
        // 이전 클라이언트는 시간을 보내지 않는다. 빈 문자열로만 시간을 해제한다.
        if (dueDate == null || "".equals(time)) dueTime = null;
        else if (time != null) dueTime = time;
    }

    @Column(nullable = false, length = 20)
    private String layer;

    @Column(nullable = false)
    private double spoons;

    @Column(nullable = false)
    private boolean completed;

    @Column(nullable = false)
    private boolean starred;

    @Column(nullable = false)
    private long createdAt;

    @Column(columnDefinition = "text")
    private String subtasks;

    @Column(name = "reminded_tone", length = 20)
    private String remindedTone;

    @Column(name = "archived_at")
    private Long archivedAt;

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
        this.starredAt = starred ? System.currentTimeMillis() : null;
        this.starred = starred;
        this.createdAt = createdAt;
        this.subtasks = subtasks;
    }

    public Task(Long userId, String clientKey, String listKey, String title, String notes, LocalDate dueDate,
            String layer, double spoons, boolean completed, boolean starred, long createdAt, String subtasks,
            Long archivedAt, String archiveReason) {
        this(userId, clientKey, listKey, title, notes, dueDate, layer, spoons, completed, starred, createdAt, subtasks);
        this.archivedAt = archivedAt;
        this.archiveReason = archiveReason;
    }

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

    public void update(String listKey, String title, String notes, LocalDate dueDate, String layer, double spoons,
            boolean completed, boolean starred, String subtasks, Long archivedAt, String archiveReason) {
        revision = getRevision() + 1;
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
        if (this.starred != starred) starredAt = starred ? System.currentTimeMillis() : null;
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

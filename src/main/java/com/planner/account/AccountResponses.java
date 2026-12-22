package com.planner.account;

import java.util.List;

public final class AccountResponses {

    private AccountResponses() {
    }

    public record AccountDeletionResponse(String status, String requestedAt, String scheduledFor, int graceDays) {
    }

    public record AccountExport(String formatVersion, String exportedAt, AccountView account, SettingsView settings,
            List<ScheduleView> schedules, List<TaskListView> taskLists, List<TaskView> tasks, List<GoalView> goals) {
    }

    public record AccountView(Long id, String email, String nickname, String situation, String useType,
            String timezone, boolean emailNotify, boolean goalsShared, String createdAt,
            String deletionScheduledFor) {
    }

    public record SettingsView(String timezone, boolean emailNotify, String situation, String useType,
            boolean goalsShared, List<LabelView> labels, List<DayLabelView> dayLabels) {
    }

    public record LabelView(Long id, String name, String color, int sortOrder) {
    }

    public record DayLabelView(String date, Long labelId, String customName, String customColor) {
    }

    public record ScheduleView(Long id, String date, String endDate, String startTime, String endTime, String title,
            Integer remindMinutes, boolean privateToMe, long revision, String memo, boolean memoShared, String address,
            String meetingUrl, String eventColor, String deletedAt, boolean allDay) {
    }

    public record TaskListView(String id, String title, String color, String createdAt, boolean shared) {
    }

    public record TaskView(String id, String listId, String title, String notes, String dueDate, String layer,
            double spoons, boolean completed, boolean starred, List<?> subtasks, long createdAt, Long archivedAt,
            String archiveReason, Long revision, String dueTime, Long starredAt) {
    }

    public record GoalView(Long id, String title, String targetDate, boolean done, String doneAt, String createdAt) {
    }

}

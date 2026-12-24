package com.planner.task;

import java.util.List;

public final class TaskResponses {

    private TaskResponses() {
    }

    public record TaskListResponse(String id, String title, String color, boolean shared, List<Long> teamIds) {
    }

    public record Subtask(String id, String title, boolean completed) {
    }

    public record TaskItemResponse(String id, String listId, String title, String notes, String dueDate, String layer,
            double spoons, boolean completed, boolean starred, List<Subtask> subtasks, long createdAt,
            Long archivedAt, String archiveReason, Long revision, String dueTime, Long starredAt) {
    }

    public record TaskBoardResponse(List<TaskListResponse> lists, List<TaskItemResponse> tasks,
            int page, int size, boolean hasMore) {
    }

    public record TaskListRequest(String id, String title, String color) {
    }

    public record TaskListShareRequest(Boolean shared, List<Long> teamIds) {
    }

    public record TaskRequest(String id, String listId, String title, String notes, String dueDate, String layer,
            Double spoons, Boolean completed, Boolean starred, List<Subtask> subtasks, Long createdAt,
            Long archivedAt, String archiveReason, Long revision, String dueTime) {
    }

}

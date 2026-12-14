package com.planner.task;

import java.util.List;

// 할 일 화면과 주고받는 값의 모양을 모아 둔 곳.
// 번호(id)는 화면이 예전부터 쓰던 글자 번호다 (예: list-focus, task-1699999999999).
public final class TaskResponses {

    private TaskResponses() {
    }

    // 할 일 목록 하나
    public record TaskListResponse(String id, String title, String color) {
    }

    // 하위 할 일 하나
    public record Subtask(String id, String title, boolean completed) {
    }

    // 할 일 하나. dueDate = "2026-12-15" (없으면 null)
    // archivedAt = 보관함으로 옮긴 시각(1970년부터 센 밀리초, 보관하지 않았으면 null)
    // archiveReason = completed(다 해서) 또는 overdue(마감이 지나서), 보관하지 않았으면 null
    public record TaskItemResponse(String id, String listId, String title, String notes, String dueDate, String layer,
            double spoons, boolean completed, boolean starred, List<Subtask> subtasks, long createdAt,
            Long archivedAt, String archiveReason) {
    }

    // 할 일 화면을 열 때 한 번에 받는 값
    public record TaskBoardResponse(List<TaskListResponse> lists, List<TaskItemResponse> tasks) {
    }

    // 목록 만들기·고치기 요청. id 를 비워 보내면 서버가 만든다.
    // 이미 있는 id 로 다시 보내면 새로 만들지 않고 그 목록을 돌려준다 (같은 요청을 두 번 보내도 안전하다)
    public record TaskListRequest(String id, String title, String color) {
    }

    // 할 일 만들기·고치기 요청. 없는 값은 기본값으로 채운다
    public record TaskRequest(String id, String listId, String title, String notes, String dueDate, String layer,
            Double spoons, Boolean completed, Boolean starred, List<Subtask> subtasks, Long createdAt,
            Long archivedAt, String archiveReason) {
    }

}

package com.planner.task;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.task.TaskResponses.TaskBoardResponse;
import com.planner.task.TaskResponses.TaskItemResponse;
import com.planner.task.TaskResponses.TaskListRequest;
import com.planner.task.TaskResponses.TaskListResponse;
import com.planner.task.TaskResponses.TaskListShareRequest;
import com.planner.task.TaskResponses.TaskRequest;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @GetMapping
    public TaskBoardResponse board(@RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size, HttpServletRequest httpRequest) {
        return taskService.board(LoginSession.getUserId(httpRequest), page, size);
    }

    @PostMapping
    public ResponseEntity<?> createTask(@RequestBody(required = false) TaskRequest request,
            HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            TaskService.CreatedTask result = taskService.createTask(userId, request);
            HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
            return ResponseEntity.status(status).body(result.task());
        } catch (DataIntegrityViolationException e) {
            TaskItemResponse earlier = request == null || request.id() == null ? null
                    : taskService.findTask(userId, request.id());
            if (earlier == null) {
                throw e;
            }
            return ResponseEntity.ok(earlier);
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateTask(@PathVariable String id,
            @RequestBody(required = false) TaskRequest request, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(taskService.updateTask(LoginSession.getUserId(httpRequest), id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteTask(@PathVariable String id, @RequestParam(required = false) Long revision,
            HttpServletRequest httpRequest) {
        taskService.deleteTask(LoginSession.getUserId(httpRequest), id, revision);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/lists")
    public ResponseEntity<?> createList(@RequestBody(required = false) TaskListRequest request,
            HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            TaskService.CreatedList result = taskService.createList(userId, request);
            HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
            return ResponseEntity.status(status).body(result.list());
        } catch (DataIntegrityViolationException e) {
            TaskListResponse earlier = request == null || request.id() == null ? null
                    : taskService.findList(userId, request.id());
            if (earlier == null) {
                throw e;
            }
            return ResponseEntity.ok(earlier);
        }
    }

    @PutMapping("/lists/{id}/share")
    public ResponseEntity<?> shareList(@PathVariable String id,
            @RequestBody(required = false) TaskListShareRequest request, HttpServletRequest httpRequest) {
        if (request == null || request.shared() == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new MessageResponse("공유 설정을 골라 주세요."));
        }
        return ResponseEntity.ok(taskService.changeListShared(LoginSession.getUserId(httpRequest), id,
                request.shared(), request.teamIds()));
    }

    @DeleteMapping("/lists/{id}")
    public ResponseEntity<?> deleteList(@PathVariable String id, @RequestParam(required = false) Long taskCount,
            HttpServletRequest httpRequest) {
        taskService.deleteList(LoginSession.getUserId(httpRequest), id, taskCount);
        return ResponseEntity.noContent().build();
    }

}

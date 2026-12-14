package com.planner.task;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.task.TaskResponses.TaskBoardResponse;
import com.planner.task.TaskResponses.TaskItemResponse;
import com.planner.task.TaskResponses.TaskListRequest;
import com.planner.task.TaskResponses.TaskListResponse;
import com.planner.task.TaskResponses.TaskRequest;

import jakarta.servlet.http.HttpServletRequest;

// 할 일 화면의 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
// 회원 번호는 세션에서 꺼내고, 그 회원의 할 일만 읽고 고친다. 그래서 남의 할 일은 볼 수도, 고칠 수도 없다
@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    // 내 목록과 할 일 전부. 화면을 열 때 한 번 부른다
    @GetMapping
    public TaskBoardResponse board(HttpServletRequest httpRequest) {
        return taskService.board(LoginSession.getUserId(httpRequest));
    }

    // 할 일 만들기. 예: POST /api/tasks {"id":"task-...","listId":"list-focus",...}
    @PostMapping
    public ResponseEntity<?> createTask(@RequestBody(required = false) TaskRequest request,
            HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            TaskService.CreatedTask result = taskService.createTask(userId, request);
            HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
            return ResponseEntity.status(status).body(result.task());
        } catch (DataIntegrityViolationException e) {
            // 같은 번호가 거의 같은 순간에 두 번 와서 DB 의 "한 번호 한 줄" 약속에 걸린 경우.
            // 먼저 만든 할 일을 찾아서 돌려준다. 번호가 없는데 걸렸으면 다른 까닭이므로 그대로 던진다 (500)
            TaskItemResponse earlier = request == null || request.id() == null ? null
                    : taskService.findTask(userId, request.id());
            if (earlier == null) {
                throw e;
            }
            return ResponseEntity.ok(earlier);
        }
    }

    // 할 일 고치기. 예: PUT /api/tasks/task-1699999999999
    @PutMapping("/{id}")
    public ResponseEntity<?> updateTask(@PathVariable String id,
            @RequestBody(required = false) TaskRequest request, HttpServletRequest httpRequest) {
        return ResponseEntity.ok(taskService.updateTask(LoginSession.getUserId(httpRequest), id, request));
    }

    // 할 일 지우기
    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteTask(@PathVariable String id, HttpServletRequest httpRequest) {
        taskService.deleteTask(LoginSession.getUserId(httpRequest), id);
        return ResponseEntity.noContent().build();
    }

    // 목록 만들기. 예: POST /api/tasks/lists {"id":"list-focus","title":"내 업무","color":"primary"}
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

    // 목록 지우기. 그 목록에 있던 할 일도 함께 지운다
    @DeleteMapping("/lists/{id}")
    public ResponseEntity<?> deleteList(@PathVariable String id, HttpServletRequest httpRequest) {
        taskService.deleteList(LoginSession.getUserId(httpRequest), id);
        return ResponseEntity.noContent().build();
    }

    // 할 일 규칙에 걸렸을 때의 답 (예: 제목이 비었거나 남의 목록을 골랐다)
    @ExceptionHandler(TaskRuleException.class)
    public ResponseEntity<MessageResponse> ruleBroken(TaskRuleException e) {
        return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
    }

}

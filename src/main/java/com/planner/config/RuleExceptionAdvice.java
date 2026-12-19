package com.planner.config;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import com.planner.account.AccountController;
import com.planner.activity.ActivityController;
import com.planner.auth.MessageResponse;
import com.planner.calendar.collab.CollabController;
import com.planner.calendar.ical.IcalController;
import com.planner.calendar.repeat.RepeatController;
import com.planner.common.RuleException;
import com.planner.goal.GoalController;
import com.planner.interview.InterviewController;
import com.planner.notification.ExtraReminderController;
import com.planner.recommend.RecommendController;
import com.planner.spoon.KokedamaController;
import com.planner.spoon.SpoonController;
import com.planner.task.TaskController;

// 이 경로들은 예외에 별도 코드가 있어도 ApiErrorFilter가 HTTP 상태로 코드를 정한다.
@RestControllerAdvice(assignableTypes = {
        AccountController.class, ActivityController.class, CollabController.class, IcalController.class,
        RepeatController.class, ExtraReminderController.class, GoalController.class, InterviewController.class,
        RecommendController.class, KokedamaController.class, SpoonController.class, TaskController.class
})
class RuleExceptionAdvice {
    @ExceptionHandler(RuleException.class)
    ResponseEntity<MessageResponse> rule(RuleException error) {
        return ResponseEntity.status(error.getStatus()).body(new MessageResponse(error.getMessage()));
    }
}

package com.planner.interview;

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
import com.planner.common.Letters;
import com.planner.common.CreationRequests;
import com.planner.common.InvalidField;
import com.planner.common.RuleException;
import com.planner.interview.InterviewResponses.AnswerRequest;
import com.planner.interview.InterviewResponses.InterviewResponse;
import com.planner.interview.InterviewResponses.QuestionRequest;
import com.planner.interview.InterviewResponses.QuestionResponse;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/interview")
public class InterviewController {

    private final CreationRequests creations;
    private final InterviewService interviewService;

    public InterviewController(InterviewService interviewService, CreationRequests creations) {
        this.creations = creations;
        this.interviewService = interviewService;
    }

    @GetMapping
    public InterviewResponse list(HttpServletRequest httpRequest) {
        return interviewService.list(LoginSession.getUserId(httpRequest));
    }

    @PostMapping("/start")
    public ResponseEntity<?> start(HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            interviewService.start(userId);
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.ok(interviewService.list(userId));
    }

    @PostMapping("/questions")
    public ResponseEntity<?> addQuestion(@RequestBody QuestionRequest request, HttpServletRequest httpRequest) {
        validateQuestion(request);
        Long userId = LoginSession.getUserId(httpRequest);
        boolean created;
        try {
            created = creations.run(userId, "question", request.requestId(), request,
                    () -> interviewService.addQuestion(userId, request.question().strip()));
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            return message(HttpStatus.CONFLICT, InterviewService.SAME_QUESTION);
        }
        return ResponseEntity.status(created ? HttpStatus.CREATED : HttpStatus.OK).body(interviewService.list(userId));
    }

    @DeleteMapping("/questions/{id}")
    public ResponseEntity<?> deleteQuestion(@PathVariable Long id, @RequestParam(required = false) Long revision,
            HttpServletRequest httpRequest) {
        if (revision == null) {
            return message(HttpStatus.BAD_REQUEST, "화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            interviewService.deleteQuestion(userId, id, revision);
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.ok(interviewService.list(userId));
    }

    @PutMapping("/questions/{id}/answer")
    public ResponseEntity<?> saveAnswer(@PathVariable Long id, @RequestBody AnswerRequest request,
            HttpServletRequest httpRequest) {
        if (request == null || request.answer() == null) {
            return message(HttpStatus.BAD_REQUEST, "답을 보내 주세요.");
        }
        if (request.revision() == null) {
            return message(HttpStatus.BAD_REQUEST, "화면을 새로고침한 뒤 다시 저장해 주세요.");
        }
        String answer = request.answer().strip();
        if (Letters.count(answer) > InterviewQuestion.ANSWER_MAX) {
            return message(HttpStatus.BAD_REQUEST, "답은 " + InterviewQuestion.ANSWER_MAX + "자 이하여야 합니다.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            InterviewQuestion saved = interviewService.saveAnswer(userId, id, answer, request.revision());
            return ResponseEntity.ok(QuestionResponse.from(saved));
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        }
    }

    @PostMapping("/questions/{id}/practice")
    public ResponseEntity<?> practice(@PathVariable Long id, HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            InterviewQuestion practiced = interviewService.practice(userId, id);
            return ResponseEntity.ok(QuestionResponse.from(practiced));
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        }
    }

    private void validateQuestion(QuestionRequest request) {
        if (request == null || request.question() == null || request.question().isBlank()) {
            throw new InvalidField("question", "질문을 입력해 주세요.");
        }
        String question = request.question().strip();
        if (Letters.count(question) > InterviewQuestion.QUESTION_MAX) {
            throw new InvalidField("question", "질문은 " + InterviewQuestion.QUESTION_MAX + "자 이하여야 합니다.");
        }
        if (!Letters.hasLetterOrDigit(question)) {
            throw new InvalidField("question", "질문에는 글자나 숫자가 하나 이상 있어야 합니다.");
        }
    }

    private ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}

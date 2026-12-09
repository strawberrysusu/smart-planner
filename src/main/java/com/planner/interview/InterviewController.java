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
import com.planner.common.RuleException;
import com.planner.interview.InterviewResponses.AnswerRequest;
import com.planner.interview.InterviewResponses.InterviewResponse;
import com.planner.interview.InterviewResponses.QuestionRequest;
import com.planner.interview.InterviewResponses.QuestionResponse;

import jakarta.servlet.http.HttpServletRequest;

// 면접 연습 화면의 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
// 회원 번호는 세션에서 꺼내므로 내 질문만 읽고 바꿀 수 있다.
// 질문을 더하거나 지우면 바뀐 뒤의 내 질문 전부를, 답 저장과 연습 기록은 그 질문 하나를 돌려준다
@RestController
@RequestMapping("/api/interview")
public class InterviewController {

    private final InterviewService interviewService;

    public InterviewController(InterviewService interviewService) {
        this.interviewService = interviewService;
    }

    // 내 질문 전부. 아직 기본 질문을 받기 전이면 ready = false 이고 비어 있다
    @GetMapping
    public InterviewResponse list(HttpServletRequest httpRequest) {
        return interviewService.list(LoginSession.getUserId(httpRequest));
    }

    // 처음 쓰기: 내 상황의 기본 질문을 복사해 달라 (이미 받았으면 그대로). 예: POST /api/interview/start
    // GET 에서는 데이터를 바꾸지 않는다는 규칙이 있어서, 복사는 이렇게 따로 POST 로 한다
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

    // 질문 더하기. 예: POST /api/interview/questions {"question":"우리 회사를 어떻게 알게 되었나요?"}
    @PostMapping("/questions")
    public ResponseEntity<?> addQuestion(@RequestBody QuestionRequest request, HttpServletRequest httpRequest) {
        String error = validateQuestion(request);
        if (error != null) {
            return message(HttpStatus.BAD_REQUEST, error);
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            interviewService.addQuestion(userId, request.question().strip());
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            // 같은 질문 금지 약속(DB)에 걸린 경우
            return message(HttpStatus.CONFLICT, InterviewService.SAME_QUESTION);
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(interviewService.list(userId));
    }

    // 질문 지우기. 화면이 본 답의 판 번호(answerRevision)를 같이 보낸다. 예: DELETE /api/interview/questions/7?revision=2
    // 그사이 다른 곳에서 답이 바뀌었으면 409, 판 번호를 보내지 않은 예전 화면은 400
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

    // 답 저장. 예: PUT /api/interview/questions/7/answer {"answer":"저는 ...","revision":2}
    // revision 은 화면이 답을 읽어 갈 때 받은 answerRevision. 그사이 다른 곳에서 답이 바뀌었으면 409
    @PutMapping("/questions/{id}/answer")
    public ResponseEntity<?> saveAnswer(@PathVariable Long id, @RequestBody AnswerRequest request,
            HttpServletRequest httpRequest) {
        if (request == null || request.answer() == null) {
            return message(HttpStatus.BAD_REQUEST, "답을 보내 주세요.");
        }
        if (request.revision() == null) {
            return message(HttpStatus.BAD_REQUEST, "화면을 새로고침한 뒤 다시 저장해 주세요.");
        }
        // 앞뒤 빈칸은 뗀다. 빈 글자를 보내면 적어 둔 답을 지운다
        String answer = request.answer().strip();
        // 글자 수는 사람이 보는 글자로 센다 (Letters 참고)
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

    // 연습 한 번 마침 (화면의 타이머가 끝났거나 "다 말했어요"를 눌렀을 때). 예: POST /api/interview/questions/7/practice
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

    // 질문 글 검사. 문제가 있으면 안내 문장을, 없으면 null. strip 은 앞뒤 빈칸(전각 빈칸 포함)을 뗀다
    private String validateQuestion(QuestionRequest request) {
        if (request == null || request.question() == null || request.question().isBlank()) {
            return "질문을 입력해 주세요.";
        }
        String question = request.question().strip();
        if (Letters.count(question) > InterviewQuestion.QUESTION_MAX) {
            return "질문은 " + InterviewQuestion.QUESTION_MAX + "자 이하여야 합니다.";
        }
        if (!Letters.hasLetterOrDigit(question)) {
            return "질문에는 글자나 숫자가 하나 이상 있어야 합니다.";
        }
        return null;
    }

    private ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}

// ====================================================================================
// 이 파일 한눈에 보기: InterviewController.java
// ====================================================================================
// [한마디로]
// 면접 연습 화면이 보내는 요청(질문 보기, 질문 더하기와 지우기, 답 저장, 연습 기록)을 받는 창구예요.
// 컨트롤러(Controller)는 식당의 주문 받는 직원 같은 거예요. 손님(브라우저)의 주문서(요청)를 받아서
// 내용이 이상하면 그 자리에서 돌려보내고, 괜찮으면 주방(InterviewService)에 넘겨요.
//
// [왜 필요한가요]
// 이 파일이 없으면 면접 연습 화면이 서버에 말을 걸 주소가 없어요. 질문 목록도, 답 저장도 안 돼요.
//
// [사이트에서 언제 실행되나요]
// 면접 연습 화면(InterviewPage.tsx, InterviewPractice.tsx)에서 아래 일을 할 때 돌아요.
// - 화면을 열면 질문 목록을 받아요. 처음이면 이어서 기본 질문을 받아 달라고 해요.
// - 질문을 더하거나 지울 때, 답을 저장할 때
// - 연습을 마쳤을 때 (타이머가 끝나거나 "다 말했어요"를 눌렀을 때)
//
// [앞뒤로 이어지는 파일]
// 브라우저 → 문지기(로그인 확인) → 이 파일 → InterviewService(실제 일) → InterviewQuestionRepository
// 돌려줄 값의 양식은 InterviewResponses.java 에 있어요.
//
// [이 파일에 나오는 낯선 말]
// - 컨트롤러: 요청을 받아 주방(서비스)에 넘기고 결과를 손님에게 전하는 직원이에요.
// - 어노테이션: @ 로 시작하는 이름표예요. 붙이면 스프링이 보고 알아서 처리해 줘요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 200 잘 됐어요 / 400 보낸 내용이 잘못됐어요 /
//   409 이미 있는 것과 부딪혀요 / 404 그런 것이 없어요
// - JSON: 데이터를 글자로 적는 양식이에요. {"question":"..."} 처럼 이름과 값을 짝지어 적어요.
// - 세션: 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 예외(exception): "문제가 생겼다"는 신호예요. throw 로 보내고 try ~ catch 로 받아요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.interview 폴더(패키지)에 있어요. 면접 연습에 관한 코드를 모아 둔 곳이에요.
package com.planner.interview;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - DataIntegrityViolationException: DB 가 "이 저장은 약속에 어긋나요"라고 거절할 때 나오는 예외
// - HttpStatus, ResponseEntity: 상태 코드 이름 목록, 상태 코드와 내용을 함께 담는 응답 상자
// - ...Mapping, PathVariable, RequestBody, RequestParam: 주소와 요청 내용을 꺼내는 이름표들
// - LoginSession: 로그인한 회원 번호를 꺼내 주는 도구, Letters: 글자 수를 세는 도구
// - RuleException: 규칙에 어긋났을 때 서비스가 던지는 예외, MessageResponse: 안내 문장 영수증 양식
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
//
// @RestController: "이 클래스는 요청을 받아서 JSON 으로 답하는 창구"라는 이름표예요.
// 스프링이 켜질 때 이 클래스의 객체를 하나 만들어서 창구로 등록해요.
// @RequestMapping("/api/interview"): 이 클래스의 모든 주소가 /api/interview 로 시작한다는 뜻이에요.
// 아래 메서드의 주소는 이 앞부분 뒤에 이어 붙어요. 예: "/start" 는 /api/interview/start 예요.
@RestController
@RequestMapping("/api/interview")
public class InterviewController {

    // 실제 일(DB 읽고 쓰기, 규칙 확인)을 맡는 주방이에요. 이 직원은 받은 주문을 여기에 넘겨요.
    // (문법) final 은 한 번 정하면 바꿀 수 없다는 표시예요.
    private final InterviewService interviewService;

    // 생성자예요. 스프링이 이 클래스의 객체를 만들 때 InterviewService 를 찾아서 넣어 줘요(주입).
    // 그래서 우리 코드에는 new InterviewController(...) 가 없어요.
    public InterviewController(InterviewService interviewService) {
        this.interviewService = interviewService;
    }

    // ------------------------------------------------------------------------------
    // list: 내 질문 전부 보기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 면접 질문들을 넣은 순서대로 돌려줘요. 읽기만 하고 아무것도 바꾸지 않아요.
    // [언제 불리나요] 주소가 /api/interview 인 GET 요청이 오면 실행돼요. 면접 연습 화면을 열 때예요.
    // [받는 것] httpRequest = 브라우저가 보낸 요청 하나 (여기서 로그인한 회원 번호를 꺼내요)
    // [돌려주는 것] InterviewResponse. 아직 기본 질문을 받기 전이면 ready = false 이고 질문은 비어 있어요.
    //
    // 내 질문 전부. 아직 기본 질문을 받기 전이면 ready = false 이고 비어 있다
    @GetMapping
    public InterviewResponse list(HttpServletRequest httpRequest) {
        // 세션(번호표 보관함)에서 로그인한 회원 번호를 꺼내 서비스에 넘겨요.
        // 번호를 화면에서 받지 않고 세션에서 꺼내서, 남의 질문을 달라고 할 수 없어요.
        return interviewService.list(LoginSession.getUserId(httpRequest));
    }

    // ------------------------------------------------------------------------------
    // start: 기본 질문 받기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 상황에 맞는 기본 질문을 "내 질문"으로 복사해 달라고 서비스에 시켜요.
    // [언제 불리나요] 주소가 /api/interview/start 인 POST 요청이 오면 실행돼요.
    //   화면이 목록을 받았는데 ready 가 false 였을 때 이어서 불러요.
    // [받는 것] httpRequest = 브라우저가 보낸 요청 하나
    // [돌려주는 것] 잘 됐을 때 200 과 내 질문 전부. 설문을 안 마쳤으면 400 과 안내 문장
    //
    // 처음 쓰기: 내 상황의 기본 질문을 복사해 달라 (이미 받았으면 그대로). 예: POST /api/interview/start
    // GET 에서는 데이터를 바꾸지 않는다는 규칙이 있어서, 복사는 이렇게 따로 POST 로 한다
    @PostMapping("/start")
    public ResponseEntity<?> start(HttpServletRequest httpRequest) {
        // 로그인한 회원 번호를 꺼내요.
        Long userId = LoginSession.getUserId(httpRequest);
        // (문법) try { ... } catch (...) { ... } 는 "일단 해 보고, 문제 신호가 오면 catch 쪽을 한다"예요.
        try {
            // 주방에 복사를 시켜요. 이미 받았다면 서비스가 아무것도 하지 않고 돌아와요.
            interviewService.start(userId);
        } catch (RuleException e) {
            // 규칙에 어긋나면 서비스가 정해 준 상태 코드와 문장을 그대로 전해요.
            return message(e.getStatus(), e.getMessage());
        }
        // 복사가 끝났으면 바뀐 내 질문 전부를 200(잘 됐어요)과 함께 돌려줘요.
        return ResponseEntity.ok(interviewService.list(userId));
    }

    // ------------------------------------------------------------------------------
    // addQuestion: 질문 더하기
    // ------------------------------------------------------------------------------
    // [하는 일] 내가 적은 질문 하나를 내 질문 맨 뒤에 더해요.
    // [언제 불리나요] 주소가 /api/interview/questions 인 POST 요청이 오면 실행돼요.
    // [받는 것] request = 요청에 실려 온 {"question":"..."}, httpRequest = 요청 하나
    // [돌려주는 것] 잘 됐을 때 201(새로 만들었어요)과 내 질문 전부.
    //   글이 잘못됐으면 400, 50개를 넘었거나 같은 질문이 있으면 409
    //
    // 질문 더하기. 예: POST /api/interview/questions {"question":"우리 회사를 어떻게 알게 되었나요?"}
    //
    // @RequestBody: 요청에 실려 온 JSON 을 자바 객체(QuestionRequest)로 바꿔서 넣어 달라는 표시예요.
    @PostMapping("/questions")
    public ResponseEntity<?> addQuestion(@RequestBody QuestionRequest request, HttpServletRequest httpRequest) {
        // 1단계. 질문 글이 괜찮은지 검사해요(주문서 검증). 문제가 있으면 안내 문장이 error 에 담겨요.
        String error = validateQuestion(request);
        // (문법) != null 은 "비어 있지 않다"예요. 안내 문장이 있으니 문제가 있다는 뜻이에요.
        if (error != null) {
            return message(HttpStatus.BAD_REQUEST, error);
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            // 2단계. strip() 으로 앞뒤 빈칸을 뗀 질문을 주방에 넘겨 더해요.
            interviewService.addQuestion(userId, request.question().strip());
        } catch (RuleException e) {
            // 50개를 넘었거나, 이미 같은 질문이 있을 때예요.
            return message(e.getStatus(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            // 같은 질문 금지 약속(DB)에 걸린 경우
            // 서비스의 확인을 통과했는데도 DB 가 막은 경우예요. 같은 409 와 같은 문장으로 답해요.
            return message(HttpStatus.CONFLICT, InterviewService.SAME_QUESTION);
        }
        // 3단계. 더한 뒤의 내 질문 전부를 201 과 함께 돌려줘요.
        return ResponseEntity.status(HttpStatus.CREATED).body(interviewService.list(userId));
    }

    // ------------------------------------------------------------------------------
    // deleteQuestion: 질문 지우기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 질문 하나를 지워요. 적어 둔 답과 연습 기록도 같이 없어져요.
    // [언제 불리나요] 주소가 /api/interview/questions/7 처럼 끝에 질문 번호가 붙은 DELETE 요청이 오면
    //   실행돼요.
    // [받는 것] id = 주소 끝의 질문 번호, revision = 화면이 본 답의 판 번호, httpRequest = 요청 하나
    // [돌려주는 것] 잘 됐을 때 200 과 내 질문 전부. 판 번호가 없으면 400, 판 번호가 달라졌으면 409
    //
    // 질문 지우기. 화면이 본 답의 판 번호(answerRevision)를 같이 보낸다. 예: DELETE /api/interview/questions/7?revision=2
    // 그사이 다른 곳에서 답이 바뀌었으면 409, 판 번호를 보내지 않은 예전 화면은 400
    //
    // 판 번호는 "답을 저장한 횟수"예요. 다른 탭에서 새 답을 적었는데 이 화면이 모르고 지워 버리면
    // 방금 쓴 답이 사라지니까, 화면이 아는 번호와 서버의 번호가 같을 때만 지워요.
    //
    // @DeleteMapping("/questions/{id}"): 주소 속 {id} 자리에 질문 번호가 들어온다는 이름표예요.
    // @PathVariable: 그 주소 속 번호(예: 7)를 꺼내서 id 에 넣어 달라는 표시예요.
    // @RequestParam: 주소 뒤의 ?revision=2 에서 값을 꺼내 달라는 표시예요.
    //   required = false 는 "없어도 오류로 막지 말고 null 로 받겠다"는 뜻이에요. 없을 때의 안내를 직접 하려는 거예요.
    @DeleteMapping("/questions/{id}")
    public ResponseEntity<?> deleteQuestion(@PathVariable Long id, @RequestParam(required = false) Long revision,
            HttpServletRequest httpRequest) {
        // 판 번호를 안 보냈다면 예전 버전의 화면이에요. 이대로 지우면 안전을 확인할 수 없어서 400 으로 막아요.
        if (revision == null) {
            return message(HttpStatus.BAD_REQUEST, "화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            // 주방에 지우기를 시켜요. 남의 질문이거나 판 번호가 다르면 서비스가 예외를 던져요.
            interviewService.deleteQuestion(userId, id, revision);
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        }
        // 지운 뒤의 내 질문 전부를 돌려줘요. 화면은 이것으로 목록을 새로 그려요.
        return ResponseEntity.ok(interviewService.list(userId));
    }

    // ------------------------------------------------------------------------------
    // saveAnswer: 답 저장
    // ------------------------------------------------------------------------------
    // [하는 일] 질문 하나에 내가 적은 답을 저장해요. 빈 글자를 보내면 적어 둔 답이 지워져요.
    // [언제 불리나요] 주소가 /api/interview/questions/7/answer 인 PUT 요청이 오면 실행돼요.
    // [받는 것] id = 질문 번호, request = {"answer":"...","revision":2}, httpRequest = 요청 하나
    // [돌려주는 것] 잘 됐을 때 200 과 그 질문 하나. 내용이 잘못됐으면 400, 그사이 답이 바뀌었으면 409
    //
    // 답 저장. 예: PUT /api/interview/questions/7/answer {"answer":"저는 ...","revision":2}
    // revision 은 화면이 답을 읽어 갈 때 받은 answerRevision. 그사이 다른 곳에서 답이 바뀌었으면 409
    @PutMapping("/questions/{id}/answer")
    public ResponseEntity<?> saveAnswer(@PathVariable Long id, @RequestBody AnswerRequest request,
            HttpServletRequest httpRequest) {
        // 1단계. 보낸 내용이 있는지 확인해요. 답 칸이 아예 없거나 판 번호가 없으면 400 이에요.
        // (문법) || 는 "또는"이에요. 하나라도 맞으면 전체가 맞아요.
        if (request == null || request.answer() == null) {
            return message(HttpStatus.BAD_REQUEST, "답을 보내 주세요.");
        }
        if (request.revision() == null) {
            return message(HttpStatus.BAD_REQUEST, "화면을 새로고침한 뒤 다시 저장해 주세요.");
        }
        // 앞뒤 빈칸은 뗀다. 빈 글자를 보내면 적어 둔 답을 지운다
        String answer = request.answer().strip();
        // 글자 수는 사람이 보는 글자로 센다 (Letters 참고)
        // 2단계. 답이 너무 길면 막아요. 최대 글자 수는 InterviewQuestion 에 적혀 있어요.
        if (Letters.count(answer) > InterviewQuestion.ANSWER_MAX) {
            return message(HttpStatus.BAD_REQUEST, "답은 " + InterviewQuestion.ANSWER_MAX + "자 이하여야 합니다.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            // 3단계. 주방에 저장을 시키고, 저장된 질문 하나를 영수증 양식(QuestionResponse)에 담아 돌려줘요.
            InterviewQuestion saved = interviewService.saveAnswer(userId, id, answer, request.revision());
            return ResponseEntity.ok(QuestionResponse.from(saved));
        } catch (RuleException e) {
            // 남의 질문이거나, 판 번호가 달라졌을 때예요.
            return message(e.getStatus(), e.getMessage());
        }
    }

    // ------------------------------------------------------------------------------
    // practice: 연습 한 번 마침
    // ------------------------------------------------------------------------------
    // [하는 일] 이 질문을 연습했다고 기록해요. 연습한 횟수가 1 늘고, 마지막 연습 날이 오늘로 바뀌어요.
    // [언제 불리나요] 주소가 /api/interview/questions/7/practice 인 POST 요청이 오면 실행돼요.
    //   시간 재기는 화면이 하고, 서버는 끝났다는 연락만 받아요.
    // [받는 것] id = 질문 번호, httpRequest = 요청 하나
    // [돌려주는 것] 잘 됐을 때 200 과 그 질문 하나. 내 질문이 아니면 404
    //
    // 연습 한 번 마침 (화면의 타이머가 끝났거나 "다 말했어요"를 눌렀을 때). 예: POST /api/interview/questions/7/practice
    @PostMapping("/questions/{id}/practice")
    public ResponseEntity<?> practice(@PathVariable Long id, HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            // 주방에 기록을 시키고, 기록된 질문 하나를 돌려줘요. 위의 saveAnswer 와 같은 모양이에요.
            InterviewQuestion practiced = interviewService.practice(userId, id);
            return ResponseEntity.ok(QuestionResponse.from(practiced));
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        }
    }

    // ------------------------------------------------------------------------------
    // validateQuestion: 질문 글 검사
    // ------------------------------------------------------------------------------
    // [하는 일] 새로 더할 질문 글이 괜찮은지 봐요. 이 파일 안에서만 쓰는 도우미예요(private).
    // [언제 불리나요] addQuestion 이 맨 처음에 불러요.
    // [받는 것] request = 화면이 보낸 질문 양식
    // [돌려주는 것] 문제가 있으면 화면에 보여 줄 안내 문장, 문제가 없으면 null(비어 있음)
    //
    // 질문 글 검사. 문제가 있으면 안내 문장을, 없으면 null. strip 은 앞뒤 빈칸(전각 빈칸 포함)을 뗀다
    private String validateQuestion(QuestionRequest request) {
        // 1) 양식이나 질문 칸이 없거나, 빈칸뿐이면(isBlank) 안내 문장을 돌려줘요.
        if (request == null || request.question() == null || request.question().isBlank()) {
            return "질문을 입력해 주세요.";
        }
        // 2) 앞뒤 빈칸을 뗀 글로 길이를 재요. 너무 길면 안내 문장을 돌려줘요.
        String question = request.question().strip();
        if (Letters.count(question) > InterviewQuestion.QUESTION_MAX) {
            return "질문은 " + InterviewQuestion.QUESTION_MAX + "자 이하여야 합니다.";
        }
        // 3) 글자나 숫자가 하나도 없으면(느낌표만 있는 경우 등) 안내 문장을 돌려줘요.
        if (!Letters.hasLetterOrDigit(question)) {
            return "질문에는 글자나 숫자가 하나 이상 있어야 합니다.";
        }
        // 세 가지를 다 통과했으니 문제가 없다는 뜻으로 null 을 돌려줘요.
        return null;
    }

    // ------------------------------------------------------------------------------
    // message: 안내 문장 응답 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 상태 코드 하나와 안내 문장 하나를 {"message":"..."} 모양의 응답 상자에 담아 줘요.
    //   위의 메서드들이 실패를 알릴 때마다 같은 모양으로 답하려고 만든 도우미예요.
    // [받는 것] status = 상태 코드(예: 400), text = 화면에 보여 줄 문장
    // [돌려주는 것] 응답 상자(ResponseEntity)
    private ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}

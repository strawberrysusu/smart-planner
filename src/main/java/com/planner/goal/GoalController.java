// ====================================================================================
// 이 파일 한눈에 보기: GoalController.java
// ====================================================================================
// [한마디로]
// 목표 화면에서 오는 요청을 받는 주문 받는 직원이에요. 주문서(요청)를 받아 빠지거나 잘못 적힌
// 칸이 없는지 확인하고, 주방(GoalService)에 넘긴 뒤, 결과를 손님(브라우저)에게 전해요.
//
// [왜 필요한가요]
// 브라우저가 서버의 주소로 요청을 보내면 누군가 받아서 처리해야 해요. 이 파일이 없으면
// /api/goals 로 오는 요청을 맡는 곳이 없어서 목표 화면이 동작하지 않아요.
//
// [사이트에서 언제 실행되나요]
// 화면(GoalsPage.tsx)이 목록을 가져올 때(GET), 목표를 만들 때(POST), 체크 상자를 누를 때(PUT),
// 지울 때(DELETE) 이 파일의 해당 메서드가 실행돼요.
//
// [앞뒤로 이어지는 파일]
// 브라우저 → 문지기(로그인 확인) → 이 파일 → GoalService → GoalRepository → DB
// 요청 양식은 GoalResponses 에 있고, 글자 수는 Letters, 날짜 글자는 DateTexts 가 확인해요.
//
// [이 파일에 나오는 낯선 말]
// - 주소(경로): /api/goals 처럼 "어디로 보내는 요청인지" 적은 글자예요.
// - GET / POST / PUT / PATCH / DELETE: 요청의 종류예요. GET 은 "보여 주세요", POST 는
//   "새로 만들거나 처리해 주세요", PUT 과 PATCH 는 "고쳐 주세요", DELETE 는 "지워 주세요"예요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 200 잘 됐어요 / 201 새로 만들었어요 /
//   400 보낸 내용이 잘못됐어요 / 404 그런 것이 없어요 / 409 이미 있는 것과 부딪혀요
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을 짝지어 적어요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - ResponseEntity: 상태 코드와 내용을 함께 담아 돌려주는 응답 상자예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.goal 폴더(패키지)에 있어요. 목표(goal)에 관한 파일만 모아 둔 곳이에요.
package com.planner.goal;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - GetMapping, PostMapping, PutMapping, DeleteMapping: "이 종류의 요청은 이 메서드가 맡는다"는
//   이름표들. RequestMapping 은 주소의 앞부분을 정하는 이름표
// - RequestBody, PathVariable: 요청의 JSON, 주소 안의 번호를 꺼내 달라는 표시
// - HttpStatus: 200, 400 같은 상태 코드에 이름을 붙여 둔 목록
// - LoginSession: 로그인한 회원 번호를 세션에서 꺼내 주는 우리 도구 (auth 폴더)
// - MessageResponse: {"message":"..."} 모양의 안내 문장 양식 (auth 폴더)
// - RuleException: 상태 코드와 안내 문장을 담은 우리 쪽 예외 (common 폴더)
// - DataIntegrityViolationException: DB 가 "약속에 어긋난다"며 거부했을 때 나오는 예외
import java.time.LocalDate;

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
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.DateTexts;
import com.planner.common.Letters;
import com.planner.common.RuleException;
import com.planner.goal.GoalResponses.DoneRequest;
import com.planner.goal.GoalResponses.GoalListResponse;
import com.planner.goal.GoalResponses.GoalRequest;

import jakarta.servlet.http.HttpServletRequest;

// 목표 화면의 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
// 회원 번호는 세션에서 꺼내므로 내 목표만 읽고 바꿀 수 있다.
// 바꾸는 요청이 성공하면 바뀐 뒤의 내 목표 전부를 돌려준다
//
// @RestController: "이 클래스는 요청을 받아서 JSON 으로 답하는 창구"라는 이름표예요.
// 스프링이 이 표시를 보면 서버가 켜질 때 이 클래스의 객체를 하나 만들어 창구로 등록하고,
// 메서드가 돌려준 값을 JSON 글자로 바꿔 브라우저에 보내 줘요.
// @RequestMapping("/api/goals"): 이 클래스의 모든 메서드 주소가 /api/goals 로 시작한다는 뜻이에요.
@RestController
@RequestMapping("/api/goals")
public class GoalController {

    // 실제 규칙을 처리하는 주방(GoalService)이에요. 처리는 전부 여기에 맡겨요.
    private final GoalService goalService;

    // 스프링이 서버를 켤 때 GoalService 객체를 찾아서 넣어 줘요(생성자 주입).
    public GoalController(GoalService goalService) {
        this.goalService = goalService;
    }

    // ------------------------------------------------------------------------------
    // list: 내 목표 전부 보여 주기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 목표 전부
    // [언제 불리나요] 목표 화면이 열릴 때 GET /api/goals 요청이 오면 실행돼요.
    // [받는 것] httpRequest = 이번 요청 자체 (여기서 로그인한 회원 번호를 꺼내요)
    // [돌려주는 것] 내 목표들과 한도를 담은 GoalListResponse (JSON 으로 바뀌어 가요)
    //
    // @GetMapping: 주소가 /api/goals 인 GET 요청(보여 주세요)은 이 메서드가 맡는다는 이름표예요.
    // 위 @RequestMapping 에 주소가 이미 있어서 여기에는 따로 적지 않았어요.
    @GetMapping
    public GoalListResponse list(HttpServletRequest httpRequest) {
        // 세션(번호표)에서 로그인한 회원 번호를 꺼내 주방에 넘기고, 받은 결과를 그대로 돌려줘요.
        // 회원 번호를 화면이 보내는 값이 아니라 세션에서 꺼내므로 남의 목표는 볼 수 없어요.
        return goalService.list(LoginSession.getUserId(httpRequest));
    }

    // ------------------------------------------------------------------------------
    // create: 목표 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 목표 만들기. 예: POST /api/goals {"title":"토익 900점","targetDate":"2027-03-31"}
    //   (날짜는 빼도 된다)
    // [언제 불리나요] 목표 화면에서 이름과 날짜를 넣고 "목표 만들기"를 누를 때
    // [받는 것] request = 화면이 보낸 JSON 을 옮긴 GoalRequest, httpRequest = 이번 요청 자체
    // [돌려주는 것] 잘 됐을 때 201(새로 만들었다)과 바뀐 뒤의 내 목표 전부
    //   안 됐을 때 400(내용이 잘못됨), 409(20개 초과나 같은 이름) 와 안내 문장
    // [예로 따라가 보기]
    //   "토익 900점" 이 이미 있는 사람이 같은 이름으로 또 만들려 했다면
    //   1) validate 가 이름과 날짜를 확인해요. 문제가 없어서 통과해요.
    //   2) goalService.create 가 같은 이름을 발견하고 RuleException(409)을 던져요.
    //   3) 아래 catch 가 받아서 409 와 "이미 같은 목표가 있습니다." 를 돌려줘요.
    //
    // @PostMapping: 주소가 /api/goals 인 POST 요청(새로 만들어 주세요)을 맡는 이름표예요.
    // @RequestBody: 요청에 실려 온 JSON 을 GoalRequest 객체로 바꿔서 이 자리에 넣어 달라는 표시예요.
    // ResponseEntity<?> 는 상태 코드와 내용을 함께 담는 상자예요. <?> 는 담는 내용의 종류가
    // 경우마다 다르다는 뜻이에요. (안내 문장일 때도, 목록일 때도 있어요.)
    @PostMapping
    public ResponseEntity<?> create(@RequestBody GoalRequest request, HttpServletRequest httpRequest) {
        // 1단계. 이름과 날짜를 확인해요. 문제가 있으면 안내 문장이, 없으면 null 이 돌아와요.
        // 안내 문장이 있으면 400(보낸 내용이 잘못됐어요)과 함께 돌려주고 여기서 끝나요.
        String error = validate(request);
        if (error != null) {
            return message(HttpStatus.BAD_REQUEST, error);
        }
        // 2단계. 세션에서 회원 번호를 꺼내요.
        Long userId = LoginSession.getUserId(httpRequest);
        // 3단계. 주방에 만들어 달라고 해요.
        // (문법) try { ... } catch (...) { ... } 는 "중괄호 안의 일을 해 보고, 예외가 던져지면
        // 그 종류에 맞는 catch 로 넘어간다"예요.
        // 이름은 앞뒤 빈칸을 떼서(strip) 넘기고, 날짜는 글자를 날짜 값으로 바꿔 넘겨요.
        try {
            goalService.create(userId, request.title().strip(), targetDateOf(request));
        } catch (RuleException e) {
            // 20개 초과, 같은 이름 같은 규칙 위반이에요. 예외에 담긴 상태 코드와 문장을 돌려줘요.
            return message(e.getStatus(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            // 같은 이름 금지 약속(DB)에 걸린 경우
            // 서비스의 검사를 통과한 뒤에 DB 가 거부한 경우예요. 같은 순간에 요청이 겹칠 때 등이에요.
            return message(HttpStatus.CONFLICT, GoalService.SAME_TITLE);
        }
        // 4단계. 잘 됐어요. 201(새로 만들었어요)과 바뀐 뒤의 내 목표 전부를 돌려줘요.
        return ResponseEntity.status(HttpStatus.CREATED).body(goalService.list(userId));
    }

    // ------------------------------------------------------------------------------
    // changeDone: 다 했음 / 안 했음 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 다 했음 / 안 했음 바꾸기. 예: PUT /api/goals/3/done {"done":true}
    // [언제 불리나요] 목표 화면에서 체크 상자를 누를 때
    // [받는 것] id = 주소 안의 목표 번호(위 예의 3), request = {"done":true} 를 옮긴 DoneRequest
    // [돌려주는 것] 잘 됐을 때 200 과 바뀐 뒤의 내 목표 전부 / 안 됐을 때 400, 404 와 안내 문장
    //
    // @PutMapping("/{id}/done"): 주소가 /api/goals/3/done 모양인 PUT 요청(고쳐 주세요)을 맡아요.
    // 중괄호 {id} 자리는 목표 번호가 들어오는 자리예요.
    // @PathVariable: 주소 안의 그 번호를 꺼내 id 에 넣어 달라는 표시예요.
    @PutMapping("/{id}/done")
    public ResponseEntity<?> changeDone(@PathVariable Long id, @RequestBody DoneRequest request,
            HttpServletRequest httpRequest) {
        // done 칸이 없는 요청이면 400 으로 돌려보내요. (문법) || 는 "또는"이에요.
        // done 은 비어 있을 수 있는 Boolean 이라서, 값을 꺼내 쓰기 전에 비어 있는지 먼저 봐요.
        if (request == null || request.done() == null) {
            return message(HttpStatus.BAD_REQUEST, "다 했는지 골라 주세요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        // 주방에 바꿔 달라고 해요. 남의 목표거나 이미 지워졌으면 RuleException(404)이 와요.
        try {
            goalService.changeDone(userId, id, request.done());
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        }
        // 잘 됐으니 200 과 바뀐 뒤의 내 목표 전부를 돌려줘요.
        return ResponseEntity.ok(goalService.list(userId));
    }

    // ------------------------------------------------------------------------------
    // delete: 목표 지우기
    // ------------------------------------------------------------------------------
    // [하는 일] 지우기. 예: DELETE /api/goals/3
    // [언제 불리나요] 목표 화면에서 지우기를 누를 때
    // [받는 것] id = 주소 안의 목표 번호, httpRequest = 이번 요청 자체
    // [돌려주는 것] 잘 됐을 때 200 과 바뀐 뒤의 내 목표 전부 / 안 됐을 때 404 와 안내 문장
    //
    // @DeleteMapping("/{id}"): 주소가 /api/goals/3 모양인 DELETE 요청(지워 주세요)을 맡아요.
    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable Long id, HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        // 위 changeDone 과 같은 방식이에요. 없거나 남의 목표면 404 를 돌려줘요.
        try {
            goalService.delete(userId, id);
        } catch (RuleException e) {
            return message(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.ok(goalService.list(userId));
    }

    // 이름과 날짜 검사. 문제가 있으면 안내 문장을, 없으면 null.
    // strip 은 앞뒤 빈칸(전각 빈칸 포함)을 뗀다
    // 화면이 이미 확인했더라도 서버가 다시 확인해요. 화면을 거치지 않은 요청이 올 수 있으니까요.
    private String validate(GoalRequest request) {
        // 요청 자체가 없거나, 이름이 없거나, 빈칸뿐이면 이름을 적어 달라고 해요.
        // isBlank() 는 비어 있거나 빈칸만 있는지 보는 메서드예요.
        if (request == null || request.title() == null || request.title().isBlank()) {
            return "목표를 입력해 주세요.";
        }
        String title = request.title().strip();
        // 글자 수는 사람이 보는 글자로 센다 (Letters 참고)
        if (Letters.count(title) > Goal.TITLE_MAX) {
            return "목표는 " + Goal.TITLE_MAX + "자 이하여야 합니다.";
        }
        // 글자나 숫자가 하나도 없으면(예: 기호만 있으면) 거절해요.
        if (!Letters.hasLetterOrDigit(title)) {
            return "목표에는 글자나 숫자가 하나 이상 있어야 합니다.";
        }
        // 날짜가 적혀 있는데 날짜로 읽을 수 없으면 거절해요. parseDate 는 읽을 수 없으면 null 을 줘요.
        if (hasDate(request) && DateTexts.parseDate(request.targetDate()) == null) {
            return "날짜가 올바르지 않습니다.";
        }
        // 모두 통과했으니 문제 없음(null)이에요.
        return null;
    }

    // 날짜 칸에 무언가 적혀 있는지 (null 이나 빈 글자면 "날짜 없음")
    private boolean hasDate(GoalRequest request) {
        return request.targetDate() != null && !request.targetDate().isBlank();
    }

    // 검사를 통과한 날짜 글자를 날짜 값으로. 비어 있으면 null
    private LocalDate targetDateOf(GoalRequest request) {
        return hasDate(request) ? DateTexts.parseDate(request.targetDate()) : null;
    }

    // 상태 코드와 안내 문장을 {"message":"..."} 모양의 응답 상자에 담아 만들어요.
    // 위 메서드들이 문제를 돌려줄 때마다 같은 모양을 쓰려고 한 곳에 모아 뒀어요.
    private ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}

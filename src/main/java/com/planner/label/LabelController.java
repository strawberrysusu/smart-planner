// ====================================================================================
// 이 파일 한눈에 보기: LabelController.java
// ====================================================================================
// [한마디로]
// 설정의 "라벨 관리"에서 보낸 요청(만들기, 이름과 색 바꾸기, 순서 바꾸기, 지우기)을 받는 창구예요.
// 컨트롤러는 식당의 주문 받는 직원 같은 거예요. 손님(브라우저)의 주문서(요청)를 받아서
// 빠진 칸이 없는지 확인하고, 주방(LabelService)에 넘기고, 나온 결과를 손님에게 전해요.
//
// [왜 필요한가요]
// 이 파일이 없으면 화면이 보낸 라벨 요청을 받아 줄 곳이 없어요.
// 이름이 비었는지, 색이 목록에 있는지 같은 "주문서 확인"도 여기서 먼저 해요.
//
// [사이트에서 언제 실행되나요]
// 메뉴 > 설정의 "라벨 관리"(화면 코드는 LabelSettings.tsx)에서 아래를 누를 때 돌아요.
// - "만들기": create / 위, 아래 화살표: reorder / "저장": update / 확인 창의 "지우기": delete
//
// [앞뒤로 이어지는 파일]
// 브라우저 → 문지기(로그인 확인) → 이 파일 → LabelService(주방) → LabelRepository 등(창고)
// 요청과 답의 양식은 LabelSettingResponses 에 있어요. 로그인한 회원 번호는 LoginSession 에서 꺼내요.
//
// [이 파일에 나오는 낯선 말]
// - 컨트롤러(Controller): 요청을 받아 서비스에 넘기고 결과를 돌려주는 창구예요.
// - 어노테이션: @ 로 시작하는 이름표예요. 붙이면 스프링이 그것을 보고 알아서 처리해 줘요.
// - ResponseEntity: 상태 코드와 내용을 함께 담아 돌려주는 응답 상자예요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 이 파일에는 200 잘 됐어요 / 201 새로 만들었어요 /
//   400 보낸 내용이 잘못됐어요 / 409 이미 있는 것과 부딪혀요가 나와요.
// - 예외(exception): "문제가 생겼다"는 신호예요. throw 로 보내고 try ~ catch 로 받아요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/label 폴더(패키지)에 있어요. 라벨에 관한 코드를 모아 둔 곳이에요.
package com.planner.label;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - DataIntegrityViolationException: DB 의 약속(예: 같은 이름 금지)에 걸렸을 때 나는 예외
// - HttpStatus: 400, 409 같은 응답 번호에 이름을 붙여 둔 목록
// - PostMapping, PutMapping, DeleteMapping: "이 종류의 요청은 이 메서드가 맡는다"는 이름표
// - PathVariable, RequestBody, RequestParam: 요청에서 값을 꺼내 달라는 표시
// - LoginSession: 로그인한 회원의 번호를 꺼내 주는 도구
// - MessageResponse: 안내 문장 하나를 담는 응답 양식
// - Letters: 보이지 않는 글자를 빼고 글자 수를 세는 도구
// - LabelSettingResponses 아래의 것들: 이 폴더에서 정한 요청과 응답 양식
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import com.planner.label.LabelSettingResponses.LabelConflictResponse;
import com.planner.label.LabelSettingResponses.LabelListResponse;
import com.planner.label.LabelSettingResponses.LabelOrderRequest;
import com.planner.label.LabelSettingResponses.LabelRequest;
import com.planner.label.LabelSettingResponses.LabelSpoonRequest;

import jakarta.servlet.http.HttpServletRequest;

// 설정의 "라벨 관리" 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
// 회원 번호는 세션에서 꺼내므로 내 라벨만 바꿀 수 있다. 성공하면 바뀐 뒤의 내 라벨 전체를 돌려준다
//
// @RestController: "이 클래스는 요청을 받아서 JSON 으로 답하는 창구"라는 이름표예요.
// 스프링이 켜질 때 이 클래스의 객체를 하나 만들어 창구로 등록해 둬요.
// @RequestMapping("/api/labels"): 이 클래스의 모든 주소가 /api/labels 로 시작한다는 이름표예요.
// 아래 메서드의 주소는 이 뒤에 이어 붙어요. 예: "/order" 는 /api/labels/order 예요.
@RestController
@RequestMapping("/api/labels")
public class LabelController {

    // 화면이 본 것(이름과 색, 붙은 날짜 수)을 보내지 않은 고치기·지우기
    // (보내기 전의 예전 화면이 열려 있는 경우)
    // 예전 화면은 "내가 본 값"을 같이 보내지 않아서, 서버가 비교할 수 없어요. 그래서 새로고침을 부탁해요.
    private static final String OLD_SCREEN = "화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.";

    // 주방이에요. 실제 규칙(20개까지, 같은 이름 금지 등)을 지키며 일하는 곳이에요.
    private final LabelService labelService;

    // 생성자예요. 스프링이 이 객체를 만들 때 보관해 둔 LabelService 를 넣어 주고(주입),
    // 우리는 위의 칸에 넣어 둬요. 그래서 이 파일에는 new LabelService() 가 없어요.
    public LabelController(LabelService labelService) {
        this.labelService = labelService;
    }

    // ------------------------------------------------------------------------------
    // create: 새 라벨 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 이름과 색을 받아 새 라벨을 만들고, 만든 뒤의 내 라벨 전체를 돌려줘요.
    // [언제 불리나요] 주소가 /api/labels 인 POST 요청("새로 만들어 주세요")이 올 때
    // [받는 것] request = 화면이 보낸 이름과 색, httpRequest = 요청 자체(로그인 회원을 알아낼 때 써요)
    // [돌려주는 것] 잘 됐을 때 201 과 라벨 목록 / 안 됐을 때 400 또는 409 와 안내 문장
    //
    // @PostMapping: 주소가 /api/labels 이고 종류가 POST 인 요청은 아래 메서드가 맡는다는 이름표예요.
    // (문법) ResponseEntity<?> 의 ? 는 "안에 담기는 것이 경우마다 다를 수 있음"이에요.
    // 잘 되면 라벨 목록이, 안 되면 안내 문장이 담겨요.
    // @RequestBody 는 요청에 실려 온 JSON 을 LabelRequest 양식으로 바꿔서 넣어 달라는 표시예요.
    @PostMapping
    public ResponseEntity<?> create(@RequestBody LabelRequest request, HttpServletRequest httpRequest) {
        // 1단계. 주문서 확인. 이름이 비었거나 너무 길거나 색이 목록에 없으면 안내 문장이 나와요.
        // 문제가 없으면 error 는 null 이에요.
        String error = validate(request);
        // (문법) != 는 "같지 않다"예요. error 가 null 이 아니면 문제가 있다는 뜻이에요.
        if (error != null) {
            // 400(보낸 내용이 잘못됐어요)과 안내 문장을 돌려주고 여기서 끝내요.
            return message(HttpStatus.BAD_REQUEST, error);
        }
        // 2단계. 로그인한 회원 번호를 세션에서 꺼내요. 화면이 보낸 번호를 믿지 않으니 남의 라벨은 건드릴 수 없어요.
        Long userId = LoginSession.getUserId(httpRequest);
        // (문법) try { ... } catch (...) { ... } 는 "먼저 시도하고, 문제 신호(예외)가 나면 catch 쪽으로 가라"예요.
        try {
            // 3단계. 주방에 만들어 달라고 해요. 이름은 보이지 않는 글자와 앞뒤 빈칸을 뗀 것을 넘겨요.
            labelService.create(userId, Letters.clean(request.name()), request.color());
        } catch (LabelRuleException e) {
            // 라벨 규칙에 걸린 경우(예: 이미 20개). 예외에 담긴 응답 번호와 문장으로 답해요.
            return message(e.getStatus(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            // 같은 이름 금지 약속(DB)에 걸린 경우
            // 서비스의 이름 확인을 통과해도, DB 가 최종으로 한 번 더 막을 수 있어요.
            return message(HttpStatus.CONFLICT, "이미 같은 이름의 라벨이 있습니다.");
        }
        // 4단계. 201(새로 만들었어요)과, 만든 뒤의 내 라벨 전체를 돌려줘요.
        return ResponseEntity.status(HttpStatus.CREATED).body(listOf(userId));
    }

    // ------------------------------------------------------------------------------
    // reorder: 순서 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 라벨의 순서를 화면이 보낸 순서대로 바꿔요.
    // [언제 불리나요] 주소가 /api/labels/order 인 PUT 요청("고쳐 주세요")이 올 때
    // [받는 것] request = 원하는 순서(ids)와 화면이 보던 순서(previousIds)
    // [돌려주는 것] 잘 됐을 때 200 과 바뀐 뒤의 라벨 목록 / 안 됐을 때 규칙에 걸린 답(주로 409)
    //
    // 순서 바꾸기. 예: PUT /api/labels/order {"ids":[3,1,2],"previousIds":[1,2,3]}
    // previousIds = 화면이 보던 순서. 지금 순서와 다르면 409 (다른 화면에서 바꾼 순서를 모르고 덮어쓰지 않게)
    // (아래 {id} 보다 이 주소가 먼저 맞춰진다. 글자가 정확히 같은 주소가 우선이다)
    @PutMapping("/order")
    public ResponseEntity<?> reorder(@RequestBody LabelOrderRequest request, HttpServletRequest httpRequest) {
        // 로그인한 회원 번호를 꺼내요. 이 번호의 라벨만 순서를 바꿔요.
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            // (문법) request == null ? null : request.ids() 는 "request 가 비어 있으면 null,
            // 아니면 request.ids()"예요. 요청 내용이 통째로 비어 와도 오류로 멈추지 않게 하려는 거예요.
            // 값이 null 이면 서비스가 "화면이 오래됐다"는 409 로 답해요.
            labelService.reorder(userId, request == null ? null : request.ids(),
                    request == null ? null : request.previousIds());
        } catch (LabelRuleException e) {
            // 아래 ruleBroken 이 까닭 이름(code)이 있는지 보고 알맞은 모양으로 답해요.
            return ruleBroken(e);
        }
        return ResponseEntity.ok(listOf(userId));
    }

    // ------------------------------------------------------------------------------
    // update: 이름과 색 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 라벨 하나의 이름과 색을 바꿔요.
    // [언제 불리나요] 주소가 /api/labels/3 처럼 라벨 번호가 붙은 PUT 요청이 올 때
    // [받는 것] id = 주소 속 라벨 번호, request = 새 이름과 색 + 고치기 칸을 열 때 본 이름과 색
    // [돌려주는 것] 잘 됐을 때 200 과 라벨 목록 / 안 됐을 때 400 또는 404 또는 409
    //
    // 이름과 색 바꾸기. 예: PUT /api/labels/3 {"name":"헬스","color":"teal","previousName":"운동",
    // "previousColor":"green"}
    // previousName·previousColor = 고치기 칸을 열 때 본 이름과 색.
    // 지금과 다르면 409, 보내지 않은 예전 화면은 400
    //
    // @PutMapping("/{id}"): 주소 끝의 {id} 자리에 오는 값을 id 로 받는다는 이름표예요.
    // @PathVariable 은 주소 안의 그 값(/api/labels/3 의 3)을 꺼내 달라는 표시예요.
    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody LabelRequest request,
            HttpServletRequest httpRequest) {
        // 1단계. 이름과 색 확인.
        String error = validate(request);
        // (문법) && 는 "그리고"예요. 앞의 확인에 문제가 없고(error == null), 그러면서 "본 이름이나
        // 본 색을 안 보냈다"면, 값을 비교할 수 없는 예전 화면이에요. 그때 안내 문장을 OLD_SCREEN 으로 바꿔요.
        if (error == null && (request.previousName() == null || request.previousColor() == null)) {
            error = OLD_SCREEN;
        }
        if (error != null) {
            return message(HttpStatus.BAD_REQUEST, error);
        }
        // 2단계. 로그인한 회원 번호를 꺼내요.
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            // 3단계. 주방에 바꿔 달라고 해요. 주방이 지금 값과 화면이 본 값을 비교해서, 다르면 바꾸지 않아요.
            labelService.update(userId, id, Letters.clean(request.name()), request.color(), request.previousName(),
                    request.previousColor());
        } catch (LabelRuleException e) {
            return ruleBroken(e);
        } catch (DataIntegrityViolationException e) {
            // create 와 같은 이유로, DB 의 같은 이름 금지 약속에 걸린 경우예요.
            return message(HttpStatus.CONFLICT, "이미 같은 이름의 라벨이 있습니다.");
        }
        return ResponseEntity.ok(listOf(userId));
    }

    // 보상 스푼 바꾸기. 예: PUT /api/labels/3/spoon {"reward":5}
    @PutMapping("/{id}/spoon")
    public ResponseEntity<?> changeSpoonReward(@PathVariable Long id, @RequestBody LabelSpoonRequest request,
            HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            labelService.changeSpoonReward(userId, id, request.reward());
        } catch (LabelRuleException e) {
            return ruleBroken(e);
        }
        return ResponseEntity.ok(listOf(userId));
    }

    // ------------------------------------------------------------------------------
    // delete: 라벨 지우기
    // ------------------------------------------------------------------------------
    // [하는 일] 라벨 하나를 지워요. 그 라벨이 붙어 있던 날짜에서도 함께 빠져요.
    // [언제 불리나요] 주소가 /api/labels/3?dayCount=8 처럼 생긴 DELETE 요청("지워 주세요")이 올 때
    // [받는 것] id = 주소 속 라벨 번호, dayCount = 화면이 확인 창에 보여 준 "붙은 날짜 수"
    // [돌려주는 것] 잘 됐을 때 200 과 라벨 목록 / 안 됐을 때 400 또는 404 또는 409
    //
    // 지우기. 그 라벨이 붙은 날짜에서도 빠진다. 화면이 확인 창에 보여 준 "붙은 날짜 수"를 같이 보낸다.
    // 예: DELETE /api/labels/3?dayCount=8.
    // 지금 날짜 수와 다르면 409(지금 숫자를 dayCount 로 돌려줌), 보내지 않은 예전 화면은 400
    //
    // @RequestParam 은 주소 뒤의 ?이름=값 을 꺼내 달라는 표시예요. required = false 는 "없어도 괜찮다"는
    // 뜻이라, 안 보내면 dayCount 가 null 로 와요. 없을 때의 답을 우리가 직접 정하려고 이렇게 해요.
    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable Long id, @RequestParam(required = false) Long dayCount,
            HttpServletRequest httpRequest) {
        // 날짜 수를 안 보낸 것은 예전 화면이에요. 지우기는 되돌릴 수 없어서, 확인 없이는 지우지 않아요.
        if (dayCount == null) {
            return message(HttpStatus.BAD_REQUEST, OLD_SCREEN);
        }
        // 회원 번호와 함께 주방에 넘겨요. 주방이 지금 붙은 날짜 수를 dayCount 와 비교한 뒤 지워요.
        Long userId = LoginSession.getUserId(httpRequest);
        try {
            labelService.delete(userId, id, dayCount);
        } catch (LabelRuleException e) {
            return ruleBroken(e);
        }
        return ResponseEntity.ok(listOf(userId));
    }

    // ------------------------------------------------------------------------------
    // ruleBroken: 라벨 규칙에 걸렸을 때의 답 만들기
    // ------------------------------------------------------------------------------
    // 라벨 규칙에 걸렸을 때의 답. 까닭 이름(code)이 있으면 같이 보낸다
    // 까닭 이름이 없으면 안내 문장만, 있으면 문장과 까닭 이름과 붙은 날짜 수를 함께 보내요.
    // 화면 코드가 그 까닭 이름을 보고 "다시 확인해 주세요" 같은 알맞은 화면을 띄워요.
    private ResponseEntity<?> ruleBroken(LabelRuleException e) {
        if (e.getCode() == null) {
            return message(e.getStatus(), e.getMessage());
        }
        return ResponseEntity.status(e.getStatus())
                .body(new LabelConflictResponse(e.getMessage(), e.getCode(), e.getDayCount()));
    }

    // ------------------------------------------------------------------------------
    // validate: 이름과 색 확인하기
    // ------------------------------------------------------------------------------
    // 이름과 색 검사. 문제가 있으면 안내 문장을, 없으면 null.
    // 이름은 보이지 않는 글자를 빼고 앞뒤 빈칸을 뗀 뒤(Letters.clean) 검사하고 그대로 저장한다.
    // 빈칸·보이지 않는 글자·한글 채움 문자(ㅤ)로만 된 이름은 받지 않는다
    // (독립 리뷰 E5: 달력에 빈 이름표가 보였다)
    private String validate(LabelRequest request) {
        // 요청이 비어 있거나, 이름이 없거나, 다듬은 뒤에 눈에 보이는 글자가 하나도 없으면 돌려보내요.
        // (문법) ! 는 "아니다"예요. || 는 "또는"이라, 셋 중 하나라도 맞으면 안내 문장을 돌려줘요.
        if (request == null || request.name() == null || !Letters.hasVisible(Letters.clean(request.name()))) {
            return "라벨 이름을 입력해 주세요.";
        }
        // 글자 수는 사람이 보는 글자로 센다 (Letters 참고)
        // 10자(Label.NAME_MAX)를 넘으면 돌려보내요. (문법) > 는 "크다"예요.
        if (Letters.count(Letters.clean(request.name())) > Label.NAME_MAX) {
            return "라벨 이름은 " + Label.NAME_MAX + "자 이하여야 합니다.";
        }
        // 색이 없거나, 고를 수 있는 색 목록(Label.COLORS)에 없는 이름이면 돌려보내요.
        if (request.color() == null || !Label.COLORS.contains(request.color())) {
            return "색을 다시 골라 주세요.";
        }
        // 문제가 없으면 null(비어 있음)을 돌려줘요. 호출한 곳은 이것을 "통과"로 읽어요.
        return null;
    }

    // 내 라벨 전체와 최대 개수를 담은 답을 만들어요. 만들기, 고치기 등이 잘 끝난 뒤의 응답에 쓰여요.
    private LabelListResponse listOf(Long userId) {
        return new LabelListResponse(labelService.list(userId), Label.MAX_PER_USER);
    }

    // 상태 코드와 안내 문장 하나를 담은 응답 상자를 만들어요. 위의 거절 답들이 모두 이것을 써요.
    private ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}

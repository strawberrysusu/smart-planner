// ====================================================================================
// 이 파일 한눈에 보기: RecommendController.java
// ====================================================================================
// [한마디로]
// 추천 화면(고르기 어려울 때 룰렛을 돌려 주는 화면)의 요청을 받는 곳이에요.
// 식당으로 치면 "추천 창구"에서 주문 받는 직원이에요. 손님(브라우저)의 주문서(요청)를 받아서
// 주방(RecommendService)에 넘기고, 주방이 내놓은 결과를 손님에게 전해요.
// 직접 요리하지는 않아요. 주문서에 잘못 적힌 칸이 없는지만 먼저 확인해요.
//
// [왜 필요한가요]
// 이 파일이 없으면 화면이 "/api/recommend" 로 보낸 요청을 받아 줄 곳이 없어요.
// 그러면 추천 화면은 내 추천 목록을 받아 오지도, 항목을 더하거나 지우지도 못해요.
//
// [사이트에서 언제 실행되나요]
// 화면 쪽 파일은 frontend/src/RecommendPage.tsx 예요. 아래 네 가지 때 이 파일이 돌아요.
// 1) 추천 화면이 처음 뜰 때: GET /api/recommend → 이 파일의 list
// 2) 그 답의 ready 가 false 일 때(기본 목록을 아직 안 받은 사람): 화면이 이어서
//    POST /api/recommend/start 를 보내요 → 이 파일의 start
// 3) "새 항목" 칸에 적고 "더하기"를 누를 때:
//    POST /api/recommend/categories/목록번호/items → 이 파일의 addItem
// 4) 항목 옆의 "지우기"를 누를 때: DELETE /api/recommend/items/항목번호 → 이 파일의 deleteItem
// "돌리기"(무작위로 하나 고르기)는 화면이 혼자 해요. 서버에는 요청이 오지 않아요.
//
// [앞뒤로 이어지는 파일]
// RecommendPage.tsx(화면) → 문지기들(config 폴더의 WebConfig 가 /api 아래 전부에 세워 둠)
// → 이 파일 → RecommendService(주방) → 리포지토리들(창고 담당) → DB(장부)
// 이 파일이 도움을 받는 곳:
// - LoginSession: 번호표(세션)에서 "이 사람이 몇 번 회원인지"를 꺼내 줘요.
// - Letters: 글자 수를 세고, 글자나 숫자가 들어 있는지 봐 줘요.
// - RecommendResponses: 주문서 양식(ItemRequest)과 영수증 양식(RecommendResponse)이 있어요.
// - MessageResponse: 안내 문장 하나만 담는 영수증 양식이에요.
// - RuleException: 주방이 "규칙에 어긋났다"고 알릴 때 보내는 신호예요.
//
// [꼭 알아 둘 약속 세 가지]
// - 로그인한 사람만 들어와요. 문지기가 먼저 확인하고, 로그인하지 않은 요청은 여기까지 오지 못해요.
// - 회원 번호는 화면이 보낸 값이 아니라 세션에서 꺼내요. 그래서 내 목록만 읽고 바꿀 수 있어요.
// - 바꾸는 요청(처음 쓰기, 더하기, 지우기)이 성공하면 바뀐 뒤의 내 추천 목록 전부를 돌려줘요.
//   화면은 그것을 받아서 그대로 다시 그려요.
//
// [이 파일에 나오는 낯선 말]
// - 서버: 요청을 받아서 답을 돌려주는 프로그램이에요. 우리 서버는 이 자바 프로그램이에요.
// - 브라우저: 크롬처럼 사이트 화면을 보여 주는 프로그램이에요. 서버에 요청을 보내는 쪽이에요.
// - 요청(request): 브라우저가 서버에 보내는 "이거 해 주세요"예요.
// - 응답(response): 서버가 브라우저에 돌려주는 답이에요.
// - 주소(경로): `/api/auth/login` 처럼 "어디로 보내는 요청인지" 적은 글자예요.
// - GET / POST / DELETE: 요청의 종류예요. GET 은 "보여 주세요", POST 는 "새로 만들거나
//   처리해 주세요", DELETE 는 "지워 주세요"예요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 잘 됐는지 안 됐는지를 번호로 알려 줘요.
//   200 잘 됐어요 / 201 새로 만들었어요 / 400 보낸 내용이 잘못됐어요
//   404 그런 것이 없어요 / 409 이미 있는 것과 부딪혀요
// - JSON: 데이터를 글자로 적는 양식이에요. `{"email":"a@example.com"}` 처럼 이름과 값을
//   짝지어 적어요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 어노테이션: `@` 로 시작하는 이름표예요. 클래스나 메서드에 붙이면 스프링이 그것을 보고
//   알아서 처리해 줘요.
// - 주입(생성자 주입): 필요한 객체를 우리가 `new` 로 만들지 않고, 스프링이 생성자에 넣어 주는
//   것이에요.
// - ResponseEntity: 상태 코드와 내용을 함께 담아 돌려주는 응답 상자예요.
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - 예외(exception): "문제가 생겼다"는 신호예요. `throw` 로 보내고 `try` ~ `catch` 로 받아요.
// - DB(데이터베이스): 데이터를 오래 보관하는 프로그램이에요. 서버를 껐다 켜도 내용이 남아요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/recommend 폴더에 들어 있어요.
// recommend 폴더는 추천 화면에 필요한 코드(창구, 주방, 창고 담당, 장부 카드)를 모아 둔 곳이에요.
package com.planner.recommend;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - DataIntegrityViolationException: DB 가 "이 줄은 약속에 어긋나서 못 넣는다"고 거절했을 때
//   생기는 예외예요. 여기서는 "한 목록 안에 같은 이름은 하나만" 약속에 걸렸을 때 받아요.
// - HttpStatus: 200, 400 같은 응답 번호에 이름을 붙여 둔 목록
// - ResponseEntity: 상태 코드와 내용을 함께 담아 돌려주는 응답 상자
// - DeleteMapping, GetMapping, PostMapping, RequestMapping: "이 주소로 온 이 종류의 요청은
//   이 메서드가 맡는다"는 이름표들
// - PathVariable: 주소 안의 값(예: /api/recommend/items/12 의 12)을 꺼내 달라는 표시
// - RequestBody: 요청에 실려 온 JSON 을 자바 객체로 바꿔서 넣어 달라는 표시
// - RestController: "이 클래스는 요청을 받아서 JSON 으로 답하는 창구"라는 이름표
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// 여기부터는 우리 팀이 만든 다른 폴더의 클래스예요.
// - LoginSession: 세션에서 회원 번호를 꺼내는 도구 (auth 폴더)
// - MessageResponse: 안내 문장 하나를 담는 영수증 양식. JSON 으로는 {"message":"..."} 모양
// - Letters: 사람이 보는 글자 수를 세는 도구 (common 폴더)
// - RuleException: 규칙에 어긋났을 때 주방(서비스)이 보내는 예외. 응답 번호와 안내 문장이 들어 있어요.
// - ItemRequest: 항목을 더할 때 화면이 보내는 주문서 양식. 칸은 title(항목 이름) 하나
// - RecommendResponse: 추천 화면이 받는 영수증 양식. 내 추천 목록 전부가 들어 있어요.
import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.common.Letters;
import com.planner.common.RuleException;
import com.planner.recommend.RecommendResponses.ItemRequest;
import com.planner.recommend.RecommendResponses.RecommendResponse;

// - HttpServletRequest: 손님이 낸 주문서(요청) 한 장을 통째로 담은 객체예요.
//   주소, 쿠키, 세션 같은 것이 다 들어 있어요. 여기서는 세션을 찾을 때만 써요.
import jakarta.servlet.http.HttpServletRequest;

// 추천 화면의 요청을 받는 클래스예요. 로그인한 사람만 들어와요 (문지기가 먼저 확인해요).
// 회원 번호는 세션에서 꺼내니까 내 목록만 읽고 바꿀 수 있어요.
// 바꾸는 요청이 성공하면 바뀐 뒤의 내 추천 목록 전부를 돌려줘요.
//
// @RestController: "이 클래스는 요청을 받아서 JSON 으로 답하는 창구"라는 이름표예요.
// 스프링이 이 표시를 보면 프로그램을 켤 때 이 클래스의 객체를 하나 만들어 두고,
// 메서드가 돌려준 자바 객체를 JSON 글자로 바꿔서 브라우저에 보내 줘요.
//
// @RequestMapping("/api/recommend"): 이 클래스의 모든 메서드 주소 앞에 "/api/recommend" 가
// 붙는다는 뜻이에요. 아래에서 "/start" 라고만 적으면 실제 주소는 "/api/recommend/start" 예요.
@RestController
@RequestMapping("/api/recommend")
public class RecommendController {

    // 주방(RecommendService)을 가리키는 칸이에요. 실제 일은 전부 이 객체에게 시켜요.
    // (문법) private 은 "이 클래스 안에서만 쓸 수 있음", final 은 "한 번 정하면 바꿀 수 없음"이에요.
    private final RecommendService recommendService;

    // 생성자예요. 이 클래스의 객체를 만들 때 한 번 실행돼요.
    // 우리가 직접 부르지 않아요. 스프링이 프로그램을 켤 때 부르면서, 미리 만들어 둔
    // RecommendService 객체를 괄호 안에 넣어 줘요. 이것을 "생성자 주입"이라고 해요.
    public RecommendController(RecommendService recommendService) {
        // 받은 주방 객체를 위의 칸에 넣어 둬요. (문법) this.이름 은 "이 객체의 칸"이라는 뜻이에요.
        this.recommendService = recommendService;
    }

    // ------------------------------------------------------------------------------
    // list: 내 추천 목록 전부 보여 주기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 추천 목록(예: 저녁 메뉴)과 그 안의 항목(예: 김치볶음밥)을 전부 돌려줘요.
    //   읽기만 하고 아무것도 바꾸지 않아요.
    // [언제 불리나요] 추천 화면이 처음 뜰 때 화면이 GET /api/recommend 를 보내요.
    // [받는 것] httpRequest = 손님의 주문서 한 장. 세션에서 회원 번호를 꺼내는 데 써요.
    // [돌려주는 것] RecommendResponse. 칸은 넷이에요.
    //   ready(기본 목록을 이미 받았는지), categories(목록들),
    //   itemLimit(한 목록의 최대 항목 수), titleMax(항목 이름 최대 글자 수)
    //   아직 기본 목록을 받기 전이면 ready 가 false 이고 목록이 비어 있어요.
    // [예로 따라가 보기]
    //   7번 회원이 추천 화면을 처음 열었다면
    //   1) 세션에서 회원 번호 7 을 꺼내요.
    //   2) 주방이 7번 회원의 목록을 읽어 와요. 아직 받은 적이 없으니 ready 는 false 예요.
    //   3) 화면은 ready 가 false 인 것을 보고 바로 아래의 start 를 이어서 불러요.
    //
    // @GetMapping: GET 요청을 이 메서드가 맡는다는 이름표예요. 괄호가 없으니 주소는
    // 클래스에 적은 "/api/recommend" 그대로예요.
    @GetMapping
    public RecommendResponse list(HttpServletRequest httpRequest) {
        // 안쪽 괄호부터 읽어요. LoginSession.getUserId 가 세션에서 회원 번호를 꺼내고,
        // 그 번호를 주방의 list 에 넘겨요. 주방이 만든 결과를 그대로 돌려줘요(return).
        // 상태 코드를 따로 적지 않았으니 스프링이 200(잘 됐어요)으로 보내요.
        return recommendService.list(LoginSession.getUserId(httpRequest));
    }

    // ------------------------------------------------------------------------------
    // start: 처음 쓰기 (내 상황의 기본 목록을 복사해 달라)
    // ------------------------------------------------------------------------------
    // [하는 일] 내 상황에 맞는 기본 목록을 "내 추천 목록"으로 복사해 달라고 주방에 시켜요.
    //   이미 받았으면 주방은 아무것도 하지 않고 그대로 둬요. 그래서 몇 번 불러도 결과가 같아요.
    // [언제 불리나요] 위 list 의 답에서 ready 가 false 였을 때 화면이 바로 이어서 보내요.
    //   예: POST /api/recommend/start
    // [왜 list 안에서 같이 하지 않나요] GET 에서는 데이터를 바꾸지 않는다는 규칙이 있어요.
    //   복사는 DB 에 새 줄을 넣는 일이라서, 이렇게 따로 POST 로 해요.
    // [받는 것] httpRequest = 손님의 주문서 한 장. 회원 번호를 꺼내는 데 써요.
    // [돌려주는 것] 잘 됐을 때 200 과 복사가 끝난 내 목록 전부
    //   안 됐을 때 주방이 정한 번호와 안내 문장.
    //   예: 설문을 아직 안 마쳤으면 400 과 "설문을 먼저 마쳐 주세요."
    // [예로 따라가 보기]
    //   7번 회원이 처음 왔다면
    //   1) 세션에서 7 을 꺼내요.  2) 주방이 기본 목록을 7번 회원 것으로 복사해요.
    //   3) 복사가 끝난 목록을 다시 읽어서 200 과 함께 돌려줘요.
    //
    // @PostMapping("/start"): "/api/recommend/start" 로 온 POST 요청을 이 메서드가 맡아요.
    // (문법) ResponseEntity<?> 의 ? 는 "상자에 담는 것이 그때그때 다르다"는 뜻이에요.
    // 잘 되면 목록을, 안 되면 안내 문장을 담아서 그래요.
    @PostMapping("/start")
    public ResponseEntity<?> start(HttpServletRequest httpRequest) {
        // 1단계. 세션에서 회원 번호를 꺼내 userId 에 담아요. 아래에서 두 번 쓰려고 이름을 붙여요.
        // (문법) Long 은 큰 정수를 담는 종류예요.
        Long userId = LoginSession.getUserId(httpRequest);
        // 2단계. 주방에 복사를 시켜요.
        // (문법) try { } 안의 코드를 해 보다가 예외(문제가 생겼다는 신호)가 오면,
        // 프로그램이 멈추는 대신 아래 catch { } 로 건너가요.
        try {
            recommendService.start(userId);
        } catch (RuleException e) {
            // 주방이 "규칙에 어긋났다"고 알려 온 경우예요. 예외 e 에 들어 있는 응답 번호
            // (getStatus)와 안내 문장(getMessage)을 그대로 손님에게 돌려주고 끝내요.
            return message(e.getStatus(), e.getMessage());
        }
        // 3단계. 여기까지 왔으면 문제가 없었던 거예요. 내 목록을 다시 읽어서
        // 200(잘 됐어요)과 함께 돌려줘요. ResponseEntity.ok(내용) 이 "200 + 내용" 상자를 만들어요.
        return ResponseEntity.ok(recommendService.list(userId));
    }

    // ------------------------------------------------------------------------------
    // addItem: 내 목록 하나에 항목 더하기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 목록 하나(예: 3번 목록)에 새 항목(예: 마라탕)을 더해요.
    // [언제 불리나요] 추천 화면의 "새 항목" 칸에 적고 "더하기"를 누를 때예요.
    //   예: POST /api/recommend/categories/3/items  내용 {"title":"마라탕"}
    // [받는 것]
    //   categoryId = 주소에 적힌 목록 번호 (위 예에서는 3)
    //   request = 화면이 보낸 주문서. 칸은 title(항목 이름) 하나
    //   httpRequest = 손님의 주문서 한 장. 회원 번호를 꺼내는 데 써요.
    // [돌려주는 것] 잘 됐을 때 201(새로 만들었어요)과 항목이 더해진 내 목록 전부
    //   안 됐을 때
    //   - 이름이 비었거나, 너무 길거나, 글자나 숫자가 하나도 없으면 400 과 안내 문장
    //   - 내 목록이 아니거나 없는 목록 번호면 404 와 "추천 목록을 찾을 수 없습니다."
    //   - 한 목록에 이미 30개면 409, 같은 이름이 이미 있으면 409 와 "이미 같은 항목이 있습니다."
    // [예로 따라가 보기]
    //   3번 목록에 "  마라탕 " 을 보냈다면
    //   1) 이름 검사를 통과해요.  2) 세션에서 회원 번호를 꺼내요.
    //   3) 앞뒤 빈칸을 뗀 "마라탕"을 주방에 넘겨서 저장해요.
    //   4) 201 과 "마라탕"이 들어간 내 목록 전부가 돌아가요.
    //
    // @PostMapping 의 {categoryId} 는 "이 자리에 오는 값은 그때그때 다르다"는 빈칸이에요.
    // @PathVariable 이 그 빈칸의 값(3)을 꺼내서 categoryId 에 넣어 줘요.
    // @RequestBody 는 요청에 실려 온 JSON {"title":"마라탕"} 을 ItemRequest 객체로 바꿔서
    // request 에 넣어 줘요. 둘 다 스프링이 대신 해 주는 일이에요.
    @PostMapping("/categories/{categoryId}/items")
    public ResponseEntity<?> addItem(@PathVariable Long categoryId, @RequestBody ItemRequest request,
            HttpServletRequest httpRequest) {
        // 1단계. 주문서에 잘못 적힌 칸이 없는지 확인해요(이 파일 아래쪽의 validate).
        // 문제가 있으면 안내 문장이, 없으면 null(비어 있음)이 error 에 담겨요.
        String error = validate(request);
        // (문법) != 는 "같지 않다"예요. error 가 비어 있지 않으면, 곧 문제가 있으면 안으로 들어가요.
        if (error != null) {
            // 400(보낸 내용이 잘못됐어요)과 안내 문장을 돌려주고 여기서 끝내요.
            // 주방까지 가지 않아요. 잘못된 주문서는 창구에서 바로 돌려보내는 거예요.
            return message(HttpStatus.BAD_REQUEST, error);
        }
        // 2단계. 세션에서 회원 번호를 꺼내요.
        Long userId = LoginSession.getUserId(httpRequest);
        // 3단계. 주방에 "이 회원의 이 목록에 이 이름을 더해 달라"고 시켜요.
        try {
            // request.title() 은 주문서의 title 칸 값을 꺼내요.
            // .strip() 은 앞뒤 빈칸을 떼요. "  마라탕 " 이 "마라탕"이 돼요.
            recommendService.addItem(userId, categoryId, request.title().strip());
        } catch (RuleException e) {
            // 주방이 규칙에 어긋났다고 알려 온 경우예요(없는 목록 404, 30개 초과 409, 같은 이름 409).
            // 주방이 정한 번호와 문장을 그대로 돌려줘요.
            return message(e.getStatus(), e.getMessage());
        } catch (DataIntegrityViolationException e) {
            // 같은 이름 금지 약속(DB)에 걸린 경우예요.
            // 주방이 먼저 같은 이름을 걸러 내지만, 만약을 위해 DB 에도 "한 목록 안에 같은 이름은
            // 하나만"이라는 약속을 걸어 두었어요. 주방 검사를 빠져나간 것이 DB 에서 막히면
            // 이 예외가 와요. 그때도 409(이미 있는 것과 부딪혀요)와 같은 안내 문장으로 답해요.
            // RecommendService.SAME_TITLE 은 "이미 같은 항목이 있습니다." 라는 문장이에요.
            return message(HttpStatus.CONFLICT, RecommendService.SAME_TITLE);
        }
        // 4단계. 잘 됐어요. 201(새로 만들었어요)과 항목이 더해진 내 목록 전부를 돌려줘요.
        // .status(번호) 로 상태 코드를 정하고 .body(내용) 으로 내용을 담아요.
        return ResponseEntity.status(HttpStatus.CREATED).body(recommendService.list(userId));
    }

    // ------------------------------------------------------------------------------
    // deleteItem: 항목 지우기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 항목 하나를 지워요.
    // [언제 불리나요] 추천 화면에서 항목 옆의 "지우기"를 누를 때예요.
    //   예: DELETE /api/recommend/items/12
    // [받는 것]
    //   itemId = 주소에 적힌 항목 번호 (위 예에서는 12)
    //   httpRequest = 손님의 주문서 한 장. 회원 번호를 꺼내는 데 써요.
    // [돌려주는 것] 잘 됐을 때 200 과 항목이 빠진 내 목록 전부
    //   안 됐을 때 남의 항목이거나 이미 지워진 항목이면 404 와 "추천 항목을 찾을 수 없습니다."
    // [예로 따라가 보기]
    //   다른 탭에서 이미 지운 12번 항목의 "지우기"를 또 눌렀다면
    //   1) 세션에서 회원 번호를 꺼내요.  2) 주방이 12번 항목을 찾지 못해서 예외를 보내요.
    //   3) 그래서 404 와 "추천 항목을 찾을 수 없습니다." 문장이 돌아가요.
    //
    // @DeleteMapping("/items/{itemId}"): "/api/recommend/items/번호" 로 온 DELETE 요청을
    // 이 메서드가 맡아요. 주소의 번호는 @PathVariable 이 itemId 에 넣어 줘요.
    @DeleteMapping("/items/{itemId}")
    public ResponseEntity<?> deleteItem(@PathVariable Long itemId, HttpServletRequest httpRequest) {
        // 1단계. 세션에서 회원 번호를 꺼내요.
        Long userId = LoginSession.getUserId(httpRequest);
        // 2단계. 주방에 "이 회원의 이 항목을 지워 달라"고 시켜요.
        // 회원 번호를 같이 넘기니까 주방은 내 항목일 때만 지워요.
        try {
            recommendService.deleteItem(userId, itemId);
        } catch (RuleException e) {
            // 위의 start, addItem 과 같은 방식이에요. 주방이 정한 번호와 문장을 그대로 돌려줘요.
            return message(e.getStatus(), e.getMessage());
        }
        // 3단계. 잘 됐어요. 200 과 항목이 빠진 내 목록 전부를 돌려줘요.
        return ResponseEntity.ok(recommendService.list(userId));
    }

    // ------------------------------------------------------------------------------
    // validate: 항목 이름 검사
    // ------------------------------------------------------------------------------
    // [하는 일] 화면이 보낸 항목 이름이 규칙에 맞는지 확인해요.
    //   식당으로 치면 주문서에 빠지거나 잘못 적힌 칸이 없는지 보는 일이에요.
    // [언제 불리나요] 위 addItem 의 1단계에서만 불려요. private 이라서 이 파일 밖에서는 못 불러요.
    // [받는 것] request = 화면이 보낸 주문서 (칸은 title 하나)
    // [돌려주는 것] 문제가 있으면 손님에게 보여 줄 안내 문장, 문제가 없으면 null
    // [검사하는 순서] 1) 비어 있지 않은가  2) 30자 이하인가  3) 글자나 숫자가 하나라도 있는가
    // [예로 따라가 보기]
    //   "!!!" 를 보냈다면: 1) 비어 있지 않아요. 2) 3자라서 30자 이하예요.
    //   3) 글자도 숫자도 없어요. 그래서 "추천 항목에는 글자나 숫자가 하나 이상 있어야 합니다."
    private String validate(ItemRequest request) {
        // 검사 1. 이름이 아예 없는지 봐요. 셋 중 하나라도 맞으면 "입력해 주세요"로 답해요.
        // - request == null: 주문서 자체가 비어 있음
        // - request.title() == null: 주문서는 있는데 title 칸이 비어 있음
        // - request.title().isBlank(): title 이 "" 이거나 "   " 처럼 빈칸뿐임
        // (문법) || 는 "또는"이에요. 왼쪽부터 차례로 보고 하나라도 맞으면 전체가 맞아요.
        // null 인지를 먼저 보는 까닭은, 비어 있는 것에 .title() 을 부르면 오류가 나기 때문이에요.
        if (request == null || request.title() == null || request.title().isBlank()) {
            return "추천 항목을 입력해 주세요.";
        }
        // 앞뒤 빈칸을 뗀 이름을 title 에 담아요. 아래 검사는 이 다듬은 이름으로 해요.
        // strip 은 보통 빈칸뿐 아니라 전각 빈칸(한글 자판에서 나오는 넓은 빈칸)도 떼요.
        String title = request.title().strip();
        // 검사 2. 글자 수가 최대(RecommendItem.TITLE_MAX, 지금은 30)를 넘는지 봐요.
        // 글자 수는 사람이 보는 글자로 세요 (Letters 참고).
        // 자바의 기본 방법으로 세면 이모지 하나를 2로 세기도 해서, Letters.count 로 세요.
        // 그래서 이모지도 한 글자로 쳐요.
        if (Letters.count(title) > RecommendItem.TITLE_MAX) {
            // (문법) 글자와 숫자를 + 로 이으면 한 문장이 돼요. "추천 항목은 30자 이하여야 합니다."
            return "추천 항목은 " + RecommendItem.TITLE_MAX + "자 이하여야 합니다.";
        }
        // 검사 3. 글자(한글, 영문 등)나 숫자가 하나라도 있는지 봐요.
        // (문법) 맨 앞의 ! 는 "아니다"예요. "글자나 숫자가 있다"가 아니면 안으로 들어가요.
        // "!!!" 처럼 기호만 있거나, 빈칸처럼 보이는 글자만 있는 이름을 막으려는 거예요.
        if (!Letters.hasLetterOrDigit(title)) {
            return "추천 항목에는 글자나 숫자가 하나 이상 있어야 합니다.";
        }
        // 세 검사를 모두 지났어요. 문제가 없다는 뜻으로 null(비어 있음)을 돌려줘요.
        return null;
    }

    // ------------------------------------------------------------------------------
    // message: 안내 문장 응답 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 상태 코드와 안내 문장 하나를 받아서 응답 상자(ResponseEntity)로 만들어요.
    //   브라우저는 {"message":"이미 같은 항목이 있습니다."} 같은 JSON 을 받아요.
    // [언제 불리나요] 위 메서드들이 "안 됐어요"를 돌려줄 때마다 불러요.
    //   같은 코드를 여러 번 쓰지 않으려고 따로 뺀 거예요.
    // [받는 것] status = 응답 번호 (예: HttpStatus.CONFLICT 는 409), text = 안내 문장
    // [돌려주는 것] 그 번호와 문장이 담긴 응답 상자
    private ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        // new MessageResponse(text) 로 문장을 영수증 양식에 담고,
        // .status(status) 로 번호를 정하고 .body(...) 로 내용을 넣어서 돌려줘요.
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}

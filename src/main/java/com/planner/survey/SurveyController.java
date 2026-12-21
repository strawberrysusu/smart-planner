// ====================================================================================
// 이 파일 한눈에 보기: SurveyController.java
// ====================================================================================
// [한마디로]
// 가입한 사람에게 처음 한 번 물어보는 설문의 창구예요. 컨트롤러(Controller)는 식당의 주문 받는
// 직원 같은 거예요. 여기서는 두 가지 주문을 받아요. "고를 수 있는 상황 목록 주세요"와
// "저는 이런 상황이고 이렇게 쓸게요(저장해 주세요)"예요.
//
// [왜 필요한가요]
// 고른 상황에 맞는 기본 라벨을 달력에 채워 주려면 먼저 상황을 알아야 해요.
// 이 창구가 없으면 설문 화면이 서버와 이야기할 길이 없어요.
//
// [사이트에서 언제 실행되나요]
// 로그인했는데 아직 설문을 하지 않은 사람에게 화면이 설문을 먼저 띄워요(App.tsx).
// - 설문 화면이 열릴 때: GET /api/survey/options
// - 설문에서 "시작하기"를 누를 때: POST /api/survey
// /api 로 시작하는 주소라서 문지기가 먼저 로그인 여부를 확인해요.
//
// [앞뒤로 이어지는 파일]
// 화면(SurveyForm.tsx) → 문지기 → 이 파일 → SurveyService(주방) → 리포지토리(DB)
// 저장이 끝나면 UserResponse 로 회원 정보를 돌려줘요.
//
// [이 파일에 나오는 낯선 말]
// - 요청(request): 브라우저가 서버에 보내는 "이거 해 주세요"예요.
// - 응답(response): 서버가 브라우저에 돌려주는 답이에요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 200 잘 됐어요 / 400 보낸 내용이 잘못됐어요 /
//   409 이미 있는 것과 부딪혀요
// - @RestController, @RequestMapping, @GetMapping, @PostMapping: 요청을 받는 창구와, "이 주소의
//   이 종류 요청은 이 메서드가 맡는다"는 이름표예요.
// - ResponseEntity: 상태 코드와 내용을 함께 담아 돌려주는 응답 상자예요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.survey 폴더(패키지)에 있어요. 가입 뒤 처음 보는 설문에 관한 것을 모아 둔 곳이에요.
package com.planner.survey;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - HttpStatus: 400, 409 같은 응답 번호에 이름을 붙여 둔 목록
// - RequestBody: 요청에 실려 온 JSON 을 자바 객체로 바꿔 달라는 표시(@RequestBody)
// - LoginSession: 세션에서 로그인한 회원 번호를 꺼내 주는 도구 (auth 폴더)
// - MessageResponse, UserResponse: 글자 한 줄 답과 회원 정보 답의 양식 (auth 폴더)
// - Situation, UseType: 고를 수 있는 상황과 쓰는 방식의 목록 (user 폴더)
// - HttpServletRequest: 브라우저가 보낸 요청 하나를 통째로 담은 것 (세션도 여기서 꺼내요)
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.auth.UserResponse;
import com.planner.user.Situation;
import com.planner.user.UseType;
import com.planner.user.User;

import jakarta.servlet.http.HttpServletRequest;

// 설문 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
//
// @RestController: "이 클래스는 요청을 받아서 JSON 으로 답하는 창구"라는 이름표예요.
// 스프링이 서버를 켤 때 이 클래스의 객체를 하나 만들어 창구로 등록해 줘요.
// @RequestMapping("/api/survey"): 이 클래스의 모든 창구 주소가 /api/survey 로 시작한다는 이름표예요.
@RestController
@RequestMapping("/api/survey")
public class SurveyController {

    // 실제 일을 하는 주방(SurveyService)이에요. final 이라서 한 번 정하면 바뀌지 않아요.
    private final SurveyService surveyService;

    // 이 생성자는 스프링이 불러요. 서버가 켜질 때 스프링이 SurveyService 를 만들어서
    // 여기로 넣어 줘요(주입). 우리 코드에는 new SurveyController(...) 가 없어요.
    public SurveyController(SurveyService surveyService) {
        this.surveyService = surveyService;
    }

    // ------------------------------------------------------------------------------
    // options: 설문에 보여 줄 상황 목록 내주기
    // ------------------------------------------------------------------------------
    // [하는 일] 고를 수 있는 상황들과 상황마다의 기본 라벨을 한 묶음으로 돌려줘요.
    // [언제 불리나요] 주소가 /api/survey/options 인 GET 요청(보여 주세요)이 오면 실행돼요.
    // [받는 것] 없어요.
    // [돌려주는 것] SurveyOptionsResponse 하나. 스프링이 JSON 글자로 바꿔서 200 과 함께 보내요.
    @GetMapping("/options")
    public SurveyOptionsResponse options() {
        // 목록을 만드는 일은 주방(SurveyService)에 맡기고, 여기서는 양식에 담아 내주기만 해요.
        return new SurveyOptionsResponse(surveyService.situationOptions());
    }

    // ------------------------------------------------------------------------------
    // submit: 설문 결과 저장
    // ------------------------------------------------------------------------------
    // [하는 일] 화면이 보낸 상황과 쓰는 방식이 목록에 있는 값인지 확인하고, 주방에 저장을 맡겨요.
    // [언제 불리나요] 주소가 /api/survey 인 POST 요청(새로 처리해 주세요)이 오면 실행돼요.
    // [받는 것] request = 화면이 보낸 JSON 을 옮겨 담은 SurveyRequest
    //   httpRequest = 브라우저가 보낸 요청 하나 (로그인한 회원 번호를 세션에서 꺼내려고 받아요)
    // [돌려주는 것] 잘 됐으면 200 과 회원 정보(UserResponse).
    //   고른 값이 목록에 없으면 400 과 안내 문장, 이미 설문을 마쳤으면 409 와 안내 문장.
    // [예로 따라가 보기]
    //   로그인한 사람이 {"situation":"STUDENT","useType":"SOLO"} 를 보냈다면
    //   1) 두 값이 목록에 있는지 찾아봐요. 둘 다 있어요.
    //   2) 세션에서 회원 번호를 꺼내 SurveyService 의 complete 에 저장을 맡겨요.
    //   3) 처음 하는 설문이라 저장되고, 200 과 갱신된 회원 정보가 돌아가요.
    //
    // @PostMapping: 바로 아래 메서드가 POST 요청을 맡는다는 이름표예요. 주소를 따로 적지 않아서
    // 클래스 위의 /api/survey 그대로예요.
    // @RequestBody: 요청에 실려 온 JSON 을 SurveyRequest 객체로 바꿔서 넣어 달라는 표시예요.
    // ResponseEntity<?> 는 상태 코드와 함께 돌려주는 상자인데, 안에 담기는 것이 상황마다 달라서
    // (안내 문장 또는 회원 정보) ? 로 적었어요.
    @PostMapping
    public ResponseEntity<?> submit(@RequestBody SurveyRequest request, HttpServletRequest httpRequest) {
        // 1단계. 화면이 보낸 글자가 목록에 있는 값인지 찾아봐요. 목록에 없으면 null 이 돼요.
        // 화면에서는 목록 중에서만 고르게 하지만, 서버는 엉뚱한 값이 직접 올 수도 있다고 보고 다시 확인해요.
        //
        // (문법) a ? b : c 는 "a 가 맞으면 b, 아니면 c"예요. 요청 내용이 아예 비어 있으면(null)
        // 찾아볼 것이 없으니 바로 null 로 둬요.
        Situation situation = request == null ? null : Situation.find(request.situation());
        UseType useType = request == null ? null : UseType.find(request.useType());
        // 둘 중 하나라도 비어 있으면 저장하지 않고 400 으로 돌려보내요.
        // (문법) || 는 "또는"이에요. 왼쪽이나 오른쪽 중 하나라도 맞으면 전체가 맞아요.
        if (situation == null || useType == null) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse("상황과 쓰는 방식을 골라 주세요."));
        }

        // 2단계. 누구의 설문인지는 화면이 보낸 값이 아니라 세션(번호표)에서 꺼내요.
        // 화면이 보낸 번호는 남의 번호로 바꿔 보낼 수 있지만, 세션은 서버가 들고 있어서 속일 수 없어요.
        Long userId = LoginSession.getUserId(httpRequest);
        // 저장은 주방에 맡겨요. 이미 설문을 마친 사람이면 아무것도 바꾸지 않고 null 이 돌아와요.
        User user = surveyService.complete(userId, situation, useType);
        if (user == null) {
            // 이미 설문을 마쳤다 (다른 탭에서). 화면은 이 답을 받으면 지금 회원 정보를 다시 받아 와서 설문 화면을 닫는다.
            // 409 는 "이미 있는 것과 부딪혀요"라는 뜻의 응답 번호예요.
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new MessageResponse("이미 설문을 마쳤어요. 상황과 쓰는 방식은 메뉴 > 설정에서 바꿀 수 있어요."));
        }
        // 3단계. 잘 저장됐어요. 200 과 함께 갱신된 회원 정보를 돌려줘요.
        // 화면이 이 정보로 "설문을 마친 사람"으로 바뀌어요. 비밀번호 같은 것은 UserResponse 에 담기지 않아요.
        return ResponseEntity.ok(UserResponse.from(user));
    }

}

// ====================================================================================
// 이 파일 한눈에 보기: CsrfHeaderInterceptor.java
// ====================================================================================
// [한마디로]
// 문지기 1이에요. 무언가를 바꾸는 요청(POST 등)에 우리 화면이 붙이는 머리글(헤더)
// X-Requested-With 가 있는지 확인해요. 없으면 403(허용되지 않는 요청이에요)으로 돌려보내요.
// 식당으로 치면, 주문서에 우리 가게 도장이 찍혀 있는지 입구에서 맨 먼저 확인하는 직원이에요.
// 도장이 없는 주문서는 다른 데서 몰래 끼워 넣은 것일 수 있어서 받지 않아요.
//
// [왜 필요한가요]
// 내가 우리 사이트에 로그인해 둔 채로 다른 사이트를 구경한다고 해 봐요. 그 사이트가 몰래
// 우리 서버로 "일정을 지워라" 같은 요청을 보내면, 브라우저는 우리 사이트의 로그인 쿠키를
// 붙여서 보낼 수 있어요. 서버가 보기에는 내가 보낸 것처럼 보여요.
// 이렇게 다른 사이트가 로그인한 사람 몰래 우리 서버로 요청을 보내는 공격을 CSRF 라고 해요.
// 다른 사이트의 페이지는 이 머리글을 붙여서 보낼 수 없어요. (브라우저가 막아요)
// 그래서 "이 머리글이 있다"는 것이 "우리 화면이 보낸 요청이다"라는 증거가 돼요.
//
// [사이트에서 언제 실행되나요]
// /api 로 시작하는 모든 요청에서 가장 먼저 돌아요. 가입, 로그인도 포함이에요.
// 화면(frontend/src/api.ts)은 서버로 보내는 요청에 'X-Requested-With': 'fetch' 를 붙여요.
// 그래서 우리 화면에서 버튼을 눌러 보낸 요청은 언제나 통과해요.
//
// [앞뒤로 이어지는 파일]
// WebConfig(문지기를 세우는 곳) → 이 파일(문지기 1) → 문지기 2 LoginCheckInterceptor
// → 문지기 3 AccountMatchInterceptor → 문지기 4 LoginActivityInterceptor → 담당 컨트롤러.
// 주소별로 생략되는 단계도 있어요. 예를 들어 이메일 로그인은 이 파일의 검사만 거쳐요(WebConfig 참고).
// 이 파일이 부르는 우리 파일은 없어요. 화면 쪽 짝은 frontend/src/api.ts 예요.
//
// [이 파일에 나오는 낯선 말]
// - 인터셉터: 요청이 컨트롤러에 닿기 전에 먼저 살펴보는 문지기예요.
// - 머리글(헤더, header): 요청 맨 앞에 "이름: 값" 꼴로 붙이는 덧붙임 표시예요.
// - CSRF: 다른 사이트가 로그인한 사람 몰래 우리 서버로 요청을 보내는 공격이에요.
// - GET / POST / PUT / PATCH / DELETE: 요청의 종류예요. GET 은 "보여 주세요", POST 는
//   "새로 만들거나 처리해 주세요", PUT 과 PATCH 는 "고쳐 주세요", DELETE 는 "지워 주세요"예요.
// - 요청(request): 브라우저가 서버에 보내는 "이거 해 주세요"예요.
// - 응답(response): 서버가 브라우저에 돌려주는 답이에요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 잘 됐는지 안 됐는지를 번호로 알려 줘요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
// - JSON: 데이터를 글자로 적는 양식이에요. 이름과 값을 짝지어 적어요.
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 다른 곳에 있어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 config 폴더(패키지)에 있어요. 문지기와 공통 설정처럼,
// 여러 기능이 함께 쓰는 것을 모아 둔 폴더예요.
package com.planner.config;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - HandlerInterceptor: 스프링이 정해 둔 "문지기라면 이런 메서드가 있어야 한다"는 약속 목록
// - HttpServletRequest: 들어온 요청 하나를 담은 객체. 요청의 종류와 머리글을 여기서 꺼내요
// - HttpServletResponse: 돌려줄 응답 하나를 담은 객체. 상태 코드와 내용을 여기에 적어요
import org.springframework.web.servlet.HandlerInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 문지기 1 클래스예요. (자세한 까닭은 맨 위 [왜 필요한가요]에 있어요)
// (문법) implements HandlerInterceptor 는 "이 클래스는 문지기 약속을 지킨다"는 뜻이에요.
//   이렇게 적어 두어야 스프링이 이 클래스를 문지기로 세울 수 있어요.
// 이 클래스에는 @ 이름표가 없어요. 스프링이 알아서 만들지 않고,
// WebConfig 의 addInterceptors 메서드가 new 로 직접 만들어서 첫 번째 순서로 세워요.
public class CsrfHeaderInterceptor implements HandlerInterceptor {

    // ------------------------------------------------------------------------------
    // preHandle: 컨트롤러에 넘기기 전에 "우리 화면이 보낸 요청인지" 확인
    // ------------------------------------------------------------------------------
    // [하는 일] 바꾸는 요청에 X-Requested-With 머리글이 있는지 봐요. 없으면 403 으로 막아요.
    // [언제 불리나요] /api 로 시작하는 요청이 올 때마다 스프링이 불러요. 컨트롤러보다 먼저 실행돼요.
    // [받는 것] request = 들어온 요청 / response = 돌려줄 응답 /
    //   handler = 이 요청을 맡을 컨트롤러 메서드 정보 (여기서는 쓰지 않아요)
    // [돌려주는 것] true 면 통과(다음 문지기로 넘어가요) / false 면 여기서 끝(컨트롤러는 실행되지 않아요)
    // [예로 따라가 보기]
    //   다른 사이트가 몰래 일정을 지우는 DELETE 요청을 우리 서버로 보냈다면
    //   1) 요청의 종류가 DELETE 라서 "읽기만 하는 요청"이 아니에요. 검사 대상이에요.
    //   2) 다른 사이트는 X-Requested-With 머리글을 붙일 수 없어서 값이 null 이에요.
    //   3) 그래서 403 과 "잘못된 요청입니다." 문장이 돌아가고, 일정은 지워지지 않아요.
    // (문법) @Override 는 "약속 목록(HandlerInterceptor)에 있는 메서드를 내가 채운다"는 표시예요.
    // (문법) throws Exception 은 "이 안에서 문제가 생기면 부른 쪽(스프링)에 넘긴다"는 뜻이에요.
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        // 1단계. 요청의 종류(GET, POST 같은 글자)를 꺼내요.
        String method = request.getMethod();
        // 아래 메서드는 쓰기 요청 검사를 건너뛰므로 사용자 자료를 바꾸는 경로로 쓰지 않는다.
        // 2단계. 읽기만 하는 요청은 검사하지 않고 통과시켜요. 읽기만으로는 데이터가 바뀌지 않기 때문이에요.
        // GET 은 "보여 주세요"예요. HEAD 와 OPTIONS 도 내용을 바꾸지 않고 정보만 묻는 종류예요.
        // (그래서 WebConfig 맨 위에 "GET 요청에서는 데이터를 바꾸지 않는다"는 규칙이 적혀 있어요)
        // (문법) || 는 "또는"이에요. 셋 중 하나라도 맞으면 전체가 맞아요.
        // (문법) 글자가 같은지는 == 가 아니라 equals 로 비교해요.
        if (method.equals("GET") || method.equals("HEAD") || method.equals("OPTIONS")) {
            return true;
        }

        // 3단계. 바꾸는 요청(POST 등)이면 X-Requested-With 머리글을 꺼내 봐요.
        // 머리글이 없으면 null 이 들어와요. 값이 무엇인지는 보지 않고, 있는지만 봐요.
        if (request.getHeader("X-Requested-With") == null) {
            // 머리글이 없으니 우리 화면이 보낸 요청이 아니라고 보고 막아요.
            // SC_FORBIDDEN 은 403(허용되지 않는 요청이에요)에 붙여 둔 이름이에요.
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            // 내용이 JSON 양식이고 한글이 깨지지 않는 글자 방식(UTF-8)이라고 브라우저에 알려요.
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            // 응답 내용으로 안내 문장 하나를 JSON 으로 적어요. message 라는 이름에 문장을 짝지어요.
            // (문법) 따옴표 앞의 역슬래시 기호는 "이 따옴표는 글자의 끝이 아니라 글자 그 자체"라는 표시예요.
            response.getWriter().write("{\"message\":\"잘못된 요청입니다.\"}");
            // false 를 돌려주면 요청은 여기서 끝나요. 다음 문지기도, 컨트롤러도 실행되지 않아요.
            return false;
        }

        // 4단계. 머리글이 있으면 통과시켜요. 다음은 문지기 2(로그인 확인) 차례예요.
        return true;
    }

}

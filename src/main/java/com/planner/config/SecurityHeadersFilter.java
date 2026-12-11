// ====================================================================================
// 이 파일 한눈에 보기: SecurityHeadersFilter.java
// ====================================================================================
// [한마디로]
// 서버가 내보내는 모든 응답(화면 파일, API 의 답, 오류 화면)에
// "브라우저야, 이렇게 조심해 줘" 하는 머리글(헤더)을 붙이는 파일이에요.
// 식당으로 치면, 손님에게 내주는 모든 결과(음식과 영수증)에 "이렇게 다뤄 주세요"라고 적은
// 주의 스티커를 빠짐없이 붙이는 일이에요. 어떤 메뉴든, 잘못 나간 음식이든 똑같이 붙여요.
//
// [왜 필요한가요]
// 브라우저는 서버가 따로 말해 주지 않으면 느슨하게 움직여요. 예를 들어 다른 사이트가 우리 화면을
// 자기 화면 안에 몰래 넣거나, 누가 심어 둔 다른 곳의 스크립트(브라우저가 실행하는 코드)를
// 실행할 수 있어요. 이 파일이 없으면 그런 일을 브라우저가 막아 주지 않아요.
// 화면 파일이든 API 든 같은 서버가 보내기 때문에, 여기 한 곳에서 한꺼번에 붙여요.
//
// [사이트에서 언제 실행되나요]
// 브라우저가 서버에 요청(request)을 보낼 때마다 실행돼요. 사이트를 처음 열 때도, 로그인 버튼을
// 누를 때도, 일정을 불러올 때도 마찬가지예요. 특정 버튼 하나에 딸린 코드가 아니에요.
// 크롬에서 F12 를 누르고 Network 탭에서 아무 요청이나 눌러 Response Headers 를 보면
// 이 파일이 붙인 X-Frame-Options, Content-Security-Policy 같은 머리글이 보여요.
//
// [앞뒤로 이어지는 파일]
// 브라우저의 요청 → (스프링이 이 파일을 가장 먼저 실행) → 이 파일 → 그다음 처리들
// (LoginCheckInterceptor 같은 문지기, 각 컨트롤러) → 응답이 브라우저로 돌아가요.
// - 우리 코드 중에 이 파일의 메서드를 직접 부르는 곳은 없어요. 스프링이 알아서 불러요.
// - WebConfig.java: 화면 파일(/assets/)을 브라우저가 얼마나 오래 저장할지는 거기서 정해요.
// - application-prod.properties: 실제 서버에서 "https 로 들어온 요청인지" 알아보게 하는 설정이
//   거기에 있어요 (server.request.header.forwarded.strategy).
// - LoginLimitApiTests.java, ProdProfileServerTests.java: 머리글이 정말 붙는지 확인하는 테스트예요.
//
// [이 파일에 나오는 낯선 말]
// - 서버: 요청을 받아서 답을 돌려주는 프로그램이에요. 우리 서버는 이 자바 프로그램이에요.
// - 브라우저: 크롬처럼 사이트 화면을 보여 주는 프로그램이에요. 서버에 요청을 보내는 쪽이에요.
// - 요청(request): 브라우저가 서버에 보내는 "이거 해 주세요"예요.
// - 응답(response): 서버가 브라우저에 돌려주는 답이에요.
// - 머리글(헤더, header): 응답의 내용 앞에 붙는 "이름: 값" 모양의 짧은 안내문이에요.
//   화면에는 보이지 않고 브라우저만 읽어요.
// - 필터(filter): 요청이 서버 안쪽으로 들어가기 전에 먼저 거쳐 가는 코드예요.
//   인터셉터(문지기)보다도 앞에 있어요.
// - API: 화면과 서버가 주고받기로 약속한 주소와 양식의 묶음이에요.
// - 주소(경로): `/api/auth/login` 처럼 "어디로 보내는 요청인지" 적은 글자예요.
// - 어노테이션: `@` 로 시작하는 이름표예요. 클래스나 메서드에 붙이면 스프링이 그것을 보고
//   알아서 처리해 줘요.
// - `@Component`: "이 클래스의 객체를 스프링이 하나 만들어서 보관해 달라"는 이름표예요.
// - 프로필(prod 등): 상황별 설정 묶음이에요. prod 는 실제 서버에서 쓰는 설정이에요.
// - 예외(exception): "문제가 생겼다"는 신호예요. `throw` 로 보내고 `try` ~ `catch` 로 받아요.
// - `static`: 객체를 만들지 않고도 쓸 수 있다는 표시예요. `final`: 한 번 정하면 바꿀 수 없다는
//   표시예요.
// - `private` / `public`: 이 클래스 안에서만 쓸 수 있음 / 어디서나 쓸 수 있음.
// - http / https: 브라우저와 서버가 이야기하는 방식이에요. https 는 주고받는 내용을 암호로
//   바꿔서 중간에서 엿볼 수 없게 한 쪽이에요.
// - 캐시(cache): 브라우저가 받은 것을 컴퓨터에 저장해 두었다가 다시 쓰는 거예요.
// - nginx: 실제 서버에서 우리 자바 프로그램 앞에 서서 요청을 먼저 받아 넘겨 주는 프로그램이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/config 폴더(패키지)에 있어요.
// config 는 "설정"이라는 뜻이고, 서버 전체에 두루 걸리는 규칙을 모아 둔 폴더예요.
package com.planner.config;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - IOException: 데이터를 읽거나 보내다가 문제가 생겼다는 예외(신호)예요.
// - Ordered: "몇 번째로 실행할지"를 나타내는 숫자에 이름을 붙여 둔 목록이에요.
// - Order: 실행 순서를 정하는 이름표(@Order)예요.
// - Component: 스프링이 이 클래스의 객체를 만들어 보관하게 하는 이름표(@Component)예요.
// - OncePerRequestFilter: 스프링이 만들어 둔 필터의 뼈대예요. "요청 하나에 한 번만 실행"을
//   대신 지켜 줘요. 우리는 이 뼈대에 할 일만 채워 넣어요.
// - FilterChain: 이 필터 다음에 이어지는 처리들의 줄이에요. "다음으로 넘기기"에 써요.
// - ServletException: 요청을 처리하다가 문제가 생겼다는 예외(신호)예요.
// - HttpServletRequest: 브라우저가 보낸 요청 하나를 담은 객체예요. (식당의 주문서)
// - HttpServletResponse: 브라우저에 돌려줄 응답 하나를 담은 객체예요. (손님에게 내줄 결과)
import java.io.IOException;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 모든 응답(화면 파일, API, 오류 화면)에 "브라우저야, 이렇게 조심해 줘" 하는 머리글(헤더)을 붙여요.
// 화면 파일이든 API 든 같은 서버가 보내므로 여기 한 곳에서 붙여요.
//
// @Component: "이 클래스의 객체를 스프링이 하나 만들어서 보관해 달라"는 이름표예요.
// 이 클래스는 필터라서, 스프링이 객체를 만들면서 "모든 요청이 거쳐 가는 길"에도 끼워 넣어 줘요.
// 그래서 우리가 어디에서도 이 클래스를 new 로 만들거나 부르지 않아요.
//
// @Order(Ordered.HIGHEST_PRECEDENCE): 여러 필터 가운데 몇 번째로 실행할지 정하는 이름표예요.
// HIGHEST_PRECEDENCE 는 "가장 높은 우선순위", 곧 가장 먼저라는 뜻이에요.
// 가장 먼저 실행해야, 뒤의 처리에서 요청이 거절되거나 오류가 나도 머리글은 이미 붙어 있어요.
//
// (문법) extends OncePerRequestFilter 는 "OncePerRequestFilter 라는 뼈대를 물려받는다"는 뜻이에요.
// 뼈대가 가진 기능을 그대로 쓰고, 아래에서 필요한 메서드만 우리 내용으로 바꿔 써요.
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecurityHeadersFilter extends OncePerRequestFilter {

    // CONTENT_SECURITY_POLICY: "내용 보안 정책"이라는 머리글에 넣을 값이에요. 줄여서 CSP 라고 불러요.
    // 이 사이트의 화면이 불러와도 되는 것을 정해요: 우리 서버의 파일만 돼요.
    // 다른 사이트의 스크립트, 글꼴, 이미지는 브라우저가 막아요.
    // 그래서 누가 글자 칸에 스크립트를 심어도 다른 곳의 스크립트는 실행되지 않아요.
    //
    // (문법) public static final 은 "어디서나 쓸 수 있고, 객체를 만들지 않아도 쓸 수 있고,
    // 한 번 정하면 바꿀 수 없는 값"이라는 뜻이에요. 이런 값은 이름을 대문자로 적는 것이 관례예요.
    // public 으로 열어 둔 덕분에 테스트(LoginLimitApiTests)가 이 값을 가져다가 비교해요.
    //
    // (문법) String.join("; ", 가, 나, 다) 는 글자들을 "; " 로 이어 붙여서 한 줄로 만들어요.
    // 결과는 "default-src 'self'; script-src 'self'; ..." 처럼 돼요.
    // 값 안의 'self' 는 "우리 서버 자신", 'none' 은 "아무것도 안 됨"이라는 뜻이에요.
    public static final String CONTENT_SECURITY_POLICY = String.join("; ",
            // default-src: 아래에서 따로 정하지 않은 모든 종류의 기본 규칙이에요. 우리 서버 것만.
            "default-src 'self'",
            // script-src: 스크립트(브라우저가 실행하는 코드)는 우리 서버의 파일만 실행해요.
            // style-src: 화면을 꾸미는 파일(CSS)도 우리 서버 것만 써요.
            "script-src 'self'",
            "style-src 'self'",
            // img-src: 이미지는 우리 서버 것과, data: 로 시작하는(주소 안에 그림 내용이 통째로
            // 적혀 있는) 것만 보여 줘요.
            // font-src: 글꼴도 우리 서버 것만 써요.
            "img-src 'self' data:",
            "font-src 'self'",
            // connect-src: 화면의 코드가 데이터를 주고받으러 접속할 수 있는 곳도 우리 서버뿐이에요.
            // object-src 'none': 옛날 방식의 끼워 넣는 프로그램(플러그인)은 아예 못 쓰게 해요.
            "connect-src 'self'",
            "object-src 'none'",
            // base-uri: 화면 안 주소들의 "기준 주소"를 다른 사이트로 바꾸지 못하게 해요.
            // form-action: 입력 양식(form)을 제출해서 보낼 수 있는 곳도 우리 서버뿐이에요.
            "base-uri 'self'",
            "form-action 'self'",
            // frame-ancestors 'none': 다른 사이트가 우리 화면을 자기 화면 안에(iframe 이라는
            // 액자 기능으로) 넣지 못해요.
            "frame-ancestors 'none'");

    // STRICT_TRANSPORT_SECURITY: "앞으로 이 주소는 https 로만 열어라"라는 머리글에 넣을 값이에요.
    // https 로 들어온 요청에만 붙여요 (아래 doFilterInternal 의 마지막 if 에서 확인해요).
    // max-age 는 "이 약속을 몇 초 동안 기억할지"예요.
    // 31536000 초 = 60초 x 60분 x 24시간 x 365일 = 1년이에요. 곧 "앞으로 1년 동안"이라는 뜻이에요.
    public static final String STRICT_TRANSPORT_SECURITY = "max-age=31536000";

    // ------------------------------------------------------------------------------
    // doFilterInternal: 응답에 머리글을 붙이고, 요청을 다음 처리로 넘기기
    // ------------------------------------------------------------------------------
    // [하는 일] 응답에 보안 머리글 네 개를 붙여요. 주소가 /api/ 로 시작하면 "저장하지 마" 머리글을,
    //   https 로 들어온 요청이면 "https 로만 열어" 머리글을 더 붙여요. 그런 다음 요청을 다음으로 넘겨요.
    // [언제 불리나요] 요청이 하나 들어올 때마다 스프링이 불러요. 우리가 직접 부르지 않아요.
    // [받는 것]
    //   request = 브라우저가 보낸 요청 (주문서). 어느 주소로 왔는지 등이 들어 있어요.
    //   response = 브라우저에 돌려줄 응답 (내줄 결과). 여기에 머리글을 붙여요.
    //   chain = 이 필터 다음에 이어지는 처리들의 줄. "다음으로 넘기기"에 써요.
    // [돌려주는 것] 없어요(void). 대신 response 에 머리글이 붙은 채로 다음 처리로 넘어가요.
    // [예로 따라가 보기]
    //   내 PC 에서 http://localhost 로 켜고, 화면이 /api/ 로 시작하는 주소에 요청을 보냈다면
    //   1) 머리글 네 개(X-Content-Type-Options, X-Frame-Options, Referrer-Policy,
    //      Content-Security-Policy)가 붙어요.
    //   2) 주소가 /api/ 로 시작하니까 Cache-Control: no-store 도 붙어요.
    //   3) https 가 아니라 http 로 들어왔으니까 Strict-Transport-Security 는 붙지 않아요.
    //   4) chain.doFilter 로 다음 처리에 넘겨요. 컨트롤러가 만든 답이 이 머리글들과 함께 나가요.
    //
    // (문법) @Override 는 "물려받은 뼈대에 있던 메서드를 우리 내용으로 바꿔 쓴다"는 표시예요.
    // (문법) protected 는 "이 클래스와 이 클래스를 물려받은 쪽에서 쓸 수 있다"는 뜻이에요.
    // (문법) throws ServletException, IOException 은 "이 메서드 안에서 이런 예외(문제 신호)가
    //   날 수 있고, 여기서 처리하지 않고 부른 쪽으로 그대로 넘긴다"는 뜻이에요.
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // 1단계. 모든 응답에 붙이는 머리글 네 개.
        // (문법) response.setHeader("이름", "값") 은 응답에 "이름: 값" 머리글을 하나 붙여요.
        //
        // X-Content-Type-Options: nosniff
        // 브라우저가 파일 종류를 멋대로 짐작하지 않게 해요. nosniff 는 "냄새 맡아 짐작하지 마"예요.
        // 글자 파일을 스크립트라고 짐작해서 실행해 버리는 일을 막아요.
        response.setHeader("X-Content-Type-Options", "nosniff");
        // X-Frame-Options: DENY (DENY 는 "거절"이에요)
        // 다른 사이트가 우리 화면을 자기 화면 안에 투명하게 겹쳐 놓고 클릭을 가로채는 일을 막아요.
        // 이 머리글은 오래된 브라우저용이에요. 새 브라우저는 위 CSP 의 frame-ancestors 를 봐요.
        response.setHeader("X-Frame-Options", "DENY");
        // Referrer-Policy: 다른 사이트로 넘어갈 때 "어디에서 왔는지"를 얼마나 알려 줄지 정해요.
        // 이 값이면 다른 사이트로 넘어갈 때 우리 주소 전체가 아니라 사이트 이름만 알려 줘요.
        response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        // Content-Security-Policy: 위에서 만들어 둔 값(우리 서버의 파일만 불러오기)을 붙여요.
        response.setHeader("Content-Security-Policy", CONTENT_SECURITY_POLICY);

        // 2단계. API 의 답이면 "저장하지 마" 머리글을 더 붙여요.
        // API 의 답(내 일정, 이메일, 팀원 일정 같은 개인 정보)은 브라우저가 디스크(컴퓨터의
        // 저장 장치)에 저장해 두지 않게 해요. no-store 가 "저장하지 마"라는 뜻이에요.
        // 학원 PC 처럼 여럿이 쓰는 컴퓨터에서 로그아웃한 뒤에도 캐시 파일에 남는 일을 막아요
        // (독립 리뷰 A8·D14).
        // 화면 파일(/assets/, index.html)은 따로 정한 대로 둬요. (/assets/ 는 WebConfig 에서 정해요)
        //
        // (문법) request.getRequestURI() 는 요청이 온 주소를 글자로 꺼내요. (예: "/api/auth/login")
        // (문법) .startsWith("/api/") 는 그 글자가 "/api/" 로 시작하면 true(맞음)를 돌려줘요.
        // (문법) if (조건) { ... } 는 조건이 맞을 때만 중괄호 안을 실행해요.
        if (request.getRequestURI().startsWith("/api/")) {
            response.setHeader("Cache-Control", "no-store");
        }

        // 3단계. https 로 들어온 요청이면 "앞으로 1년 동안 https 로만 열어" 머리글을 더 붙여요.
        // request.isSecure() 는 "이 요청이 https 로 들어왔는지"를 true/false 로 알려 줘요.
        // 실제 서버에서는 nginx 가 요청을 먼저 받아서 X-Forwarded-Proto: https 라는 머리글을
        // 붙여 넘겨주는데, 그것을 보고 true 가 돼요
        // (application-prod.properties 의 server.request.header.forwarded.strategy 설정 덕분).
        // 내 PC 의 http://localhost 에는 붙이지 않아요. 붙이면 브라우저가 localhost 를 https 로만
        // 열려고 해서 개발이 막혀요.
        if (request.isSecure()) {
            response.setHeader("Strict-Transport-Security", STRICT_TRANSPORT_SECURITY);
        }

        // 4단계. 요청과 응답을 다음 처리로 넘겨요.
        // 이 줄이 없으면 요청이 여기서 멈춰서 컨트롤러까지 가지 못해요.
        // 식당으로 치면 주의 스티커를 미리 붙여 두고 주문서를 안쪽으로 넘기는 것과 같아요.
        chain.doFilter(request, response);
    }

    // ------------------------------------------------------------------------------
    // shouldNotFilterErrorDispatch: 오류 화면을 만들 때에도 이 필터를 실행할지 정하기
    // ------------------------------------------------------------------------------
    // [하는 일] 오류가 나서 스프링이 오류 화면을 다시 만들 때(오류 처리용 두 번째 처리)에도
    //   머리글을 다시 붙이게 해요.
    // [언제 불리나요] 스프링의 필터 뼈대(OncePerRequestFilter)가 "오류 처리 때 이 필터를
    //   건너뛸까요" 하고 물을 때 불려요.
    // [돌려주는 것] false. 메서드 이름이 "오류 처리 때는 필터를 실행하지 않는다"라서,
    //   false 는 "아니요, 건너뛰지 말고 실행하세요"라는 뜻이에요.
    //   뼈대의 원래 답은 true(건너뜀)라서, 여기서 false 로 바꿔 쓴 거예요.
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        // (문법) return 은 메서드를 끝내면서 값을 돌려주는 말이에요. 여기서는 false 를 돌려줘요.
        return false;
    }

}

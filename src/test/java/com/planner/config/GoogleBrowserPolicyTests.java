// ====================================================================================
// 이 파일 한눈에 보기: GoogleBrowserPolicyTests.java
// ====================================================================================
// [로그인 화면을 열 때 브라우저는 무엇을 받아야 하나요?]
// 서버는 페이지와 함께 머리글(header)이라는 짧은 안내도 보내요. '어디에서 실행 파일과
// 스타일을 받아도 되는지', '다른 사이트가 이 페이지를 자기 화면 안에 넣어도 되는지' 같은
// 규칙을 담아요. Google 로그인 버튼을 켜면 Google의 도구도 불러올 수 있어야 해요.
//
// [무엇을 시험하나요?]
// 설정을 껐을 때와 켰을 때를 만들어 같은 첫 화면(/)을 요청해요. SecurityHeadersFilter가
// 응답에 적어 준 규칙을 글자로 비교해요. 브라우저를 직접 띄우거나 Google에 로그인할 필요가
// 없어요. 실제 팝업 동작이나 계정 연결 성공 여부는 이 테스트로 알 수 없어요.
//
// [읽는 순서]
// 아래 두 @Test에서 page(false)와 page(true)를 찾아보세요. page는 응답을 준비하고,
// assertThat은 '실제로 받은 값'을 집어 와요. 뒤에 이은 isEqualTo나 contains가 기대와
// 다른 값을 만나면 그 테스트가 실패해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

package com.planner.config;

// Mock은 테스트를 위해 준비한 대역이에요. 요청과 응답을 메모리 안에서 만들 수 있게 해 줘요.
import com.planner.auth.GoogleLoginConfig;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

// import static을 쓰면 도구를 부를 때 앞의 클래스 이름을 생략하고 assertThat처럼 쓸 수 있어요.
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GoogleBrowserPolicyTests {
    // 두 시험에서 함께 쓸 준비 과정이에요. enabled는 켜짐(true)과 꺼짐(false) 중 하나예요.
    // throws Exception은 처리 중 문제가 생기면 이 메서드를 부른 시험에 알리겠다는 뜻이에요.
    private MockHttpServletResponse page(boolean enabled) throws Exception {
        // 진짜 환경 변수는 바꾸지 않아요. 설정 객체만 대역으로 만들고, enabled()를 물으면
        // 이번 시험에서 건넨 값을 답하도록 when과 thenReturn으로 정해요.
        GoogleLoginConfig config = mock(GoogleLoginConfig.class);
        when(config.enabled()).thenReturn(enabled);
        // GET은 가져오기, /는 첫 화면 주소예요. 답을 담을 빈 응답도 하나 만들어요.
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/");
        MockHttpServletResponse response = new MockHttpServletResponse();
        // 실제 필터를 한 번 통과시켜요. 뒤에 이어질 웹 처리 과정은 MockFilterChain으로 대신해요.
        // 필터가 같은 response에 머리글을 적으니 그 객체를 돌려주면 시험에서 읽어 볼 수 있어요.
        new SecurityHeadersFilter(config).doFilter(request, response, new MockFilterChain());
        return response;
    }

    // @Test가 붙은 메서드는 JUnit이라는 테스트 도구가 찾아서 실행해요.
    // Google 로그인을 쓰지 않으면 기존 정책 그대로여야 해요. var는 오른쪽 값에서 자료형을 알아내요.
    @Test void disabledKeepsTheOriginalSameOriginPolicy() throws Exception {
        var response = page(false);
        // Content-Security-Policy(CSP)는 이 화면에서 불러올 수 있는 자원의 출처를 정해요.
        // 문장 전체를 기본값과 비교하고 google.com이 끼어들지 않았는지도 별도로 확인해요.
        assertThat(response.getHeader("Content-Security-Policy")).isEqualTo(SecurityHeadersFilter.CONTENT_SECURITY_POLICY)
                .doesNotContain("google.com");
        // 새 창과 원래 창의 관계를 정하는 머리글도 꺼진 상태에서는 이 필터가 추가하지 않아야 해요.
        assertThat(response.containsHeader("Cross-Origin-Opener-Policy")).isFalse();
    }

    // 이번에는 Google 로그인 도구(GIS)를 쓰는 경우예요. 필요한 주소만 더하고 원래의 화면 보호
    // 규칙도 남아 있는지 확인해요. contains는 적어 둔 조각이 모두 들어 있는지 확인하는 검사예요.
    @Test void enabledPermitsOnlyOfficialGisResourcesAndPreservesFrameProtection() throws Exception {
        var response = page(true);
        // 순서대로 실행 코드(script), 꾸밈(style), 통신(connect), 화면 안 작은 창(frame)의 출처예요.
        // 'self'는 지금 페이지와 같은 출처를 뜻해요. form-action은 입력을 제출할 대상이에요.
        // frame-src는 우리가 안에 띄울 곳, frame-ancestors는 우리를 안에 띄워도 되는 곳이에요.
        // 뒤의 'none'은 어느 사이트도 우리 화면을 자기 창 안에 끼워 넣지 못하게 해요.
        // 마지막에는 모든 곳을 허용하는 *나 실행 범위를 넓히는 두 표현이 섞이지 않았는지도 봐요.
        assertThat(response.getHeader("Content-Security-Policy")).contains(
                "script-src 'self' https://accounts.google.com/gsi/client;",
                "style-src 'self' 'nonce-", "' https://accounts.google.com/gsi/style;",
                "style-src-attr 'unsafe-hashes' 'sha256-qhuPdMIyitsie5l+rVqi1rLMM5kKX8GH2i6ece7IvkY='",
                "connect-src 'self' https://accounts.google.com/gsi/ https://www.googleapis.com/calendar/v3/calendars/primary/events;",
                "frame-src 'self' https://accounts.google.com/gsi/",
                "form-action 'self'", "frame-ancestors 'none'")
                .doesNotContain("unsafe-inline", "unsafe-eval", "*");
        // 로그인 팝업을 고려한 정책값과 다른 페이지 안에 우리 화면을 넣지 못하게 하는 DENY를 확인해요.
        assertThat(response.getHeader("Cross-Origin-Opener-Policy")).isEqualTo("same-origin-allow-popups");
        assertThat(response.getHeader("X-Frame-Options")).isEqualTo("DENY");
    }
}

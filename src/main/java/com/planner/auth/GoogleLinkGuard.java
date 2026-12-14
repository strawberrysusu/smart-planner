// ====================================================================================
// 이 파일 한눈에 보기: GoogleLinkGuard.java
// ====================================================================================
// [한마디로]
// "구글 계정 연결용 일회용 확인 글자를 달라는 요청"에만 문지기 검사를 대신 해 주는 약속이에요.
// 코드는 "검사해서 통과면 true, 막았으면 false"라는 한 가지 일의 모양만 적어 둬요.
//
// [왜 필요한가요]
// /api/auth/google/nonce 주소는 로그인 전 사람도 불러야 해서 문지기 검사에서 빠져 있어요.
// 그런데 같은 주소에서 연결용 글자를 달라고 할 때는 로그인한 사람인지 꼭 확인해야 해요.
// 그래서 그 경우에만 문지기들을 직접 불러 쓰려고 이 약속을 만들었어요.
//
// [사이트에서 언제 실행되나요]
// 설정 화면에서 구글 계정 연결을 시작할 때, GoogleAuthController 의 nonce 가 부르면 돌아요.
//
// [앞뒤로 이어지는 파일]
// config 폴더의 WebConfig(googleLinkGuard 가 실제 검사를 만들어 줌) → 이 파일 → GoogleAuthController
//
// [이 파일에 나오는 낯선 말]
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 다른 곳에 있어요.
// - 인터셉터(문지기): 요청이 컨트롤러에 닿기 전에 먼저 살펴보는 직원이에요.
// - nonce: 한 번만 쓰는 확인용 글자예요. 구글 신분증이 지금 이 요청 때문에 받은 것인지 맞춰 봐요.
// ====================================================================================

// 이 파일은 com/planner/auth 폴더에 속해요. 가입, 로그인처럼 "누구인지 확인하는 일"을 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// - HttpServletRequest, HttpServletResponse: 브라우저가 보낸 요청, 서버가 돌려줄 응답
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

// 로그인한 사람만 쓸 수 있는 API 의 문지기들을, /nonce 주소 중 "연결용" 요청에만 적용해요.
//
// @FunctionalInterface: 해야 할 일이 딱 하나뿐인 약속이라는 표시예요. 그래서 WebConfig 에서
// 한 줄짜리 람다(이름 없는 짧은 메서드)로 바로 만들어 쓸 수 있어요.
@FunctionalInterface
public interface GoogleLinkGuard {
    // 문지기들의 검사를 돌려요. 모두 통과하면 true 예요.
    // 막혔으면 false 인데, 그때는 문지기가 이미 오류 응답(예: 401)을 써 두었으니
    // 부른 쪽은 더 쓰지 말고 끝내야 해요.
    // throws Exception 은 "검사 중에 예외가 날 수 있다"는 표시예요.
    boolean authorize(HttpServletRequest request, HttpServletResponse response) throws Exception;
}

// ====================================================================================
// 이 파일 한눈에 보기: GoogleLoginConfig.java
// ====================================================================================
// [한마디로]
// "이 서버에서 구글 로그인을 켤까 말까"와 "우리 서비스의 구글 신청 번호(클라이언트 ID)"를
// 한 곳에 들고 있는 설정 상자예요. 식당으로 치면 "오늘 구글 회원증 받습니다" 안내판이에요.
//
// [왜 필요한가요]
// 구글 로그인은 운영하는 사람이 구글에서 번호를 받아 서버에 넣어 줘야 쓸 수 있어요.
// 번호가 없으면 기능이 통째로 꺼져야 하는데, 여러 파일이 "켜졌나요?"를 물어보니
// 한 곳에서 대답하게 했어요.
//
// [사이트에서 언제 실행되나요]
// 서버가 켜질 때 한 번 만들어지고, 그 뒤에는 구글 관련 요청이 올 때마다 물어봐요.
// 화면은 /api/auth/google/config 로 이 값을 받아서 구글 버튼을 보여 줄지 정해요.
//
// [앞뒤로 이어지는 파일]
// 환경 변수 GOOGLE_CLIENT_ID → 이 파일 → GoogleAuthController(켜짐 확인, 화면에 ID 알려 주기),
// GoogleCredentialVerifier(구글 신분증이 우리 앞으로 온 것인지 확인), SecurityHeadersFilter(config 폴더,
// 구글 쪽 주소를 허용할지 정함)
//
// [이 파일에 나오는 낯선 말]
// - 환경 변수: 프로그램 밖(서버 설정)에서 넣어 주는 값이에요. 코드를 고치지 않고 값을 바꿀 수 있어요.
// - 클라이언트 ID: 구글이 우리 서비스에 붙여 준 공개 번호예요. 비밀번호가 아니라서 화면에 알려 줘도 돼요.
// - @Component: 스프링이 이 클래스의 객체를 하나 만들어 보관해 달라는 이름표예요.
// - 정규식: 글자가 정해진 모양인지 검사하는 짧은 규칙 글이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/auth 폴더에 속해요. 가입, 로그인처럼 "누구인지 확인하는 일"을 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// - Autowired: "스프링이 객체를 만들 때 이 생성자를 쓰라"고 고르는 이름표(@Autowired)
// - Component: 스프링이 객체를 보관해 두게 하는 이름표(@Component)
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

// 공개 웹 클라이언트 ID 만 담아요. 비밀 열쇠(client secret)는 쓰지도, 담지도 않아요.
// 기본 ID 도 없고, 구글 신분증 확인 주소를 바꿔 끼우는 설정도 없어요. 번호가 없으면 꺼진 상태예요.
//
// @Component 덕분에 서버가 켜질 때 스프링이 객체를 하나 만들어 필요한 곳에 넣어 줘요.
// (문법) final class 는 물려받아 고쳐 쓸 수 없는 클래스예요.
@Component
public final class GoogleLoginConfig {
    // 검사를 통과한 클라이언트 ID 예요. 꺼진 상태이면 빈 글자("")예요.
    private final String clientId;

    // 스프링이 쓰는 생성자예요. 서버 환경 변수 GOOGLE_CLIENT_ID 의 값을 읽어서 아래 생성자에 넘겨요.
    // 환경 변수가 없으면 null 이 넘어가고, 그러면 구글 로그인은 꺼져요.
    // 생성자가 둘이라서 @Autowired 로 "스프링은 이쪽을 쓰라"고 알려요.
    // (문법) this(...) 는 같은 클래스의 다른 생성자를 부르는 거예요.
    @Autowired
    public GoogleLoginConfig() { this(System.getenv("GOOGLE_CLIENT_ID")); }

    // 값을 직접 받는 생성자예요. 테스트가 원하는 ID 를 넣어 볼 때 써요.
    // 값이 있고, 255자 이하이고, 구글 클라이언트 ID 의 모양일 때만 받아들여요.
    // 모양은 "숫자들(-글자숫자).apps.googleusercontent.com" 이에요. 하나라도 어긋나면 꺼짐("")이에요.
    // 엉뚱한 값이 설정돼 있어도 그대로 화면에 내보내지 않으려는 안전장치예요.
    public GoogleLoginConfig(String value) {
        this.clientId = value != null && value.length() <= 255
                && value.matches("[0-9]+(?:-[A-Za-z0-9]+)?\\.apps\\.googleusercontent\\.com") ? value : "";
    }

    // 구글 로그인이 켜져 있으면 true 예요. 클라이언트 ID 가 비어 있지 않다는 뜻이에요.
    public boolean enabled() { return !clientId.isEmpty(); }
    // 클라이언트 ID 를 돌려줘요. 꺼져 있으면 빈 글자예요.
    public String clientId() { return clientId; }
}

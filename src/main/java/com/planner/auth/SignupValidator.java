// ====================================================================================
// 이 파일 한눈에 보기: SignupValidator.java
// ====================================================================================
// [한마디로]
// 가입할 때 손님이 적어 낸 이메일, 비밀번호, 닉네임이 규칙에 맞는지 확인하는 검사 도구예요.
// 식당으로 치면 주문서(요청)를 주방에 넘기기 전에 빠진 칸이나 잘못 적힌 칸이 없는지
// 훑어보는 일(검증)을 맡아요. 문제가 있으면 화면에 보여 줄 안내 문장을, 없으면 null 을 돌려줘요.
//
// [왜 필요한가요]
// 이 검사가 없으면 빈 비밀번호, 모양이 이상한 이메일, 너무 긴 닉네임이 그대로 DB 에 들어가요.
// 규칙을 한 곳에 모아 두었기 때문에 가입과 설정이 같은 규칙을 써요.
//
// [사이트에서 언제 실행되나요]
// - 회원가입 요청이 오면 AuthController 의 signup 메서드가 validate 를 불러요.
// - 설정에서 닉네임이나 비밀번호를 바꿀 때 SettingsController 가 nicknameError,
//   passwordError 를 불러요.
// - 로그인할 때 AuthService 가 looksLikeEmail 로 이메일 모양만 먼저 봐요.
//
// [앞뒤로 이어지는 파일]
// AuthController, SettingsController, AuthService → 이 파일 → Letters(글자 수 세기),
// WeakPasswords(너무 쉬운 비밀번호 걸러내기)
//
// [이 파일에 나오는 낯선 말]
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - static: 객체를 만들지 않고도 쓸 수 있다는 표시예요.
// - private / public: 이 클래스 안에서만 쓸 수 있음 / 어디서나 쓸 수 있음.
// - record: 데이터를 담기만 하는 간단한 클래스예요. 요청 양식(SignupRequest)이 이 모양이에요.
// - BCrypt: 비밀번호를 되돌릴 수 없는 값(해시)으로 바꿔 저장할 때 쓰는 도구예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입, 로그인처럼 회원 확인과 관련된 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - StandardCharsets: 글자를 바이트(컴퓨터가 저장하는 작은 단위)로 바꿀 때 쓰는 방식의 이름표 모음.
//   아래에서 UTF-8 로 비밀번호의 바이트 수를 셀 때 써요
// - Letters: 사람이 보는 글자 수를 세는 우리 도구 (common 폴더)
import java.nio.charset.StandardCharsets;

import com.planner.common.Letters;

// 가입할 때 받은 값이 규칙에 맞는지 검사해요.
// 문제가 있으면 화면에 보여 줄 안내 문장을, 문제가 없으면 null 을 돌려줘요.
//
// (문법) final 을 클래스에 붙이면 "이 클래스를 물려받아 다른 클래스를 만들 수 없다"는 뜻이에요.
// 아래 메서드들은 모두 static 이라서 SignupValidator.validate(...) 처럼 바로 불러 써요.
public final class SignupValidator {

    // 생성자를 private 으로 막아 두었어요. 이 클래스는 도구 모음이라 객체를 만들 일이 없다는 뜻이에요.
    private SignupValidator() {
    }

    // ------------------------------------------------------------------------------
    // validate: 가입 입력값 전체 검사
    // ------------------------------------------------------------------------------
    // [하는 일] 이메일, 비밀번호, 닉네임을 차례로 검사하고 처음 걸린 문제 하나만 알려 줘요.
    // [언제 불리나요] AuthController 의 signup 메서드가 가입 요청을 받자마자 불러요.
    // [받는 것] request = 손님이 적어 낸 가입 주문서 (이메일, 비밀번호, 닉네임)
    // [돌려주는 것] 문제가 있으면 안내 문장, 없으면 null
    // [예로 따라가 보기]
    //   비밀번호를 "1234" 로 적었다면
    //   1) 세 칸이 다 차 있고 이메일 모양도 맞아서 지나가요.
    //   2) passwordError 에서 8자보다 짧아서 "비밀번호는 8자 이상이어야 합니다." 가 돌아와요.
    //   3) 호출한 쪽(AuthController)이 400 과 이 문장을 화면에 보내요.
    public static String validate(SignupRequest request) {
        // 1단계. 하나라도 비어 있으면 더 볼 것 없이 끝내요.
        // (문법) || 는 "또는"이에요. 하나라도 맞으면 전체가 맞아요. request 가 null 인 경우를
        // 맨 앞에서 먼저 막아야 뒤의 request.email() 에서 고장 나지 않아요.
        if (request == null || isBlank(request.email()) || isBlank(request.password()) || isBlank(request.nickname())) {
            return "입력값을 확인해 주세요.";
        }

        // 2단계. 이메일 검사. trim() 은 앞뒤의 빈칸을 잘라 내요.
        String email = request.email().trim();
        if (email.length() > 100) {
            return "이메일은 100자 이하여야 합니다.";
        }
        // 모양 검사는 아래 looksLikeEmail 이 해요.
        if (!looksLikeEmail(email)) {
            return "이메일 형식이 올바르지 않습니다.";
        }

        // 3단계. 비밀번호 검사는 아래 passwordError 에 맡기고, 문제가 있으면 그 문장을 그대로 돌려줘요.
        String passwordError = passwordError(request.password());
        if (passwordError != null) {
            return passwordError;
        }
        // 4단계. 마지막으로 닉네임 검사 결과를 그대로 돌려줘요. 문제가 없으면 null 이에요.
        return nicknameError(request.nickname());
    }

    // ------------------------------------------------------------------------------
    // passwordError: 비밀번호 규칙 검사
    // ------------------------------------------------------------------------------
    // [하는 일] 비밀번호가 비어 있지 않은지, 8자 이상인지, 너무 길지 않은지, 너무 쉽지 않은지 봐요.
    // [언제 불리나요] 가입할 때(validate)와 설정에서 비밀번호를 바꿀 때(SettingsController) 같이 써요.
    // [돌려주는 것] 문제가 없으면 null, 있으면 화면에 보여 줄 안내 문장
    public static String passwordError(String password) {
        if (isBlank(password)) {
            return "비밀번호를 입력해 주세요.";
        }
        // 유니코드 코드 포인트로 세요. 예를 들어 😀를 네 번 입력했다면 4예요.
        // 자바의 length()는 UTF-16 단위를 세어 같은 입력에 8을 돌려줘요. common/Letters.count를 따라가 보세요.
        if (Letters.count(password) < 8) {
            return "비밀번호는 8자 이상이어야 합니다.";
        }
        // BCrypt(비밀번호를 해시로 바꾸는 도구)는 72바이트까지만 받아요.
        // 영문은 한 글자가 1바이트, 한글은 3바이트라서 한글은 24자가 한계예요.
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            return "비밀번호가 너무 깁니다. (영문 72자, 한글 24자 이하)";
        }
        // 길이가 맞아도 너무 쉬운 비밀번호(aaaaaaaa, 12345678, password1 ...)는 받지 않아요
        // (WeakPasswords, 독립 리뷰 D9). 괜찮으면 null, 쉬우면 안내 문장이 돌아와요.
        return WeakPasswords.reason(password);
    }

    // ------------------------------------------------------------------------------
    // nicknameError: 닉네임 규칙 검사
    // ------------------------------------------------------------------------------
    // [하는 일] 닉네임이 비어 있지 않은지, 20자 이하인지, 알아볼 수 있는 글자가 있는지 봐요.
    // [언제 불리나요] 가입할 때(validate)와 설정에서 닉네임을 바꿀 때(SettingsController) 같이 써요.
    // [돌려주는 것] 문제가 없으면 null, 있으면 화면에 보여 줄 안내 문장
    public static String nicknameError(String rawNickname) {
        if (isBlank(rawNickname)) {
            return "닉네임을 입력해 주세요.";
        }
        // 앞뒤 빈칸을 자른 뒤의 글자로 길이를 재요.
        String nickname = rawNickname.trim();
        if (Letters.count(nickname) > 20) {
            return "닉네임은 1~20자로 입력해 주세요.";
        }
        // 기호나 보이지 않는 문자(한글 채움 문자 포함)만으로 된 닉네임은 화면에서 누구인지 알아볼 수 없어요.
        if (!Letters.hasLetterOrDigit(nickname)) {
            return "닉네임에는 글자나 숫자가 하나 이상 있어야 합니다.";
        }
        return null;
    }

    // 값이 null 이거나 빈칸만 있으면 true 예요. 위의 검사들이 "비었는지"를 볼 때 같이 써요.
    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    // 이메일 모양인지 봐요. 진짜 있는 주소인지(메일이 가는지)는 확인하지 않아요.
    // 예: first.last+tag@sub.example.co.kr 는 통과, a@b..com / a@.example.com / a@b/.com 은 거절
    // 이 메서드는 validate 와 로그인(AuthService)이 같이 써서 private 이 아니에요.
    static boolean looksLikeEmail(String email) {
        // @ 는 딱 한 개, 맨 앞이 아닌 곳에 있어야 해요. indexOf 는 글자가 처음 나오는 자리를
        // 알려 주고, 없으면 -1 을 줘요. 두 번째 @ 를 찾아서 있으면 거절해요.
        int at = email.indexOf('@');
        if (at <= 0 || email.indexOf('@', at + 1) != -1) {
            return false;
        }
        // @ 앞부분과 뒷부분을 잘라서 각각 검사해요. (문법) && 는 "그리고"예요. 둘 다 맞아야 통과해요.
        return isLocalPart(email.substring(0, at)) && isDomain(email.substring(at + 1));
    }

    // @ 앞부분: 1~64자, 영문·숫자와 . _ % + - 만. 점으로 시작하거나 끝나면 안 되고, 점 두 개가 붙어 있으면 안 돼요.
    private static boolean isLocalPart(String local) {
        // 글자 수 제한, 허용한 글자만 썼는지(matches), 점 규칙(앞·뒤·연속)을 한꺼번에 봐요.
        return local.length() <= 64
                && local.matches("[A-Za-z0-9._%+-]+")
                && !local.startsWith(".") && !local.endsWith(".") && !local.contains("..");
    }

    // @ 뒷부분: 점으로 나눈 칸이 2개 이상(example.com). 칸마다 1~63자 영문·숫자·- 만, - 로 시작하거나 끝나면 안 돼요.
    // 마지막 칸(com, kr 같은 것)은 영문 2자 이상이에요.
    private static boolean isDomain(String domain) {
        // 점을 기준으로 잘라서 칸 목록(parts)을 만들어요. split 에 -1 을 주면 빈칸도 버리지 않고 세요
        // ("a..com" 은 가운데 빈칸 때문에 거절돼요). 점이 없어서 칸이 1개뿐이면 거절해요.
        String[] parts = domain.split("\\.", -1);
        if (parts.length < 2) {
            return false;
        }
        // 칸을 하나씩 꺼내 검사해요. 비었거나, 63자를 넘거나, 허용한 글자 밖이거나, - 로 시작·끝나면 거절해요.
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 63 || !part.matches("[A-Za-z0-9-]+")
                    || part.startsWith("-") || part.endsWith("-")) {
                return false;
            }
        }
        // 마지막 칸(com, kr 같은 것)이 영문 2자 이상인지 봐요.
        return parts[parts.length - 1].matches("[A-Za-z]{2,}");
    }

}

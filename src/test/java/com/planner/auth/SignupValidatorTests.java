// ====================================================================================
// 이 파일 한눈에 보기: SignupValidatorTests.java
// ====================================================================================
// [한마디로]
// 회원가입 때 적어 내는 이메일, 비밀번호, 닉네임이 규칙에 맞는지 가려내는 검사 도구
// (SignupValidator)가 약속대로 움직이는지, 입력값을 하나씩 넣어 보며 확인하는 테스트예요.
// 식당으로 치면 주문서 양식에 빠진 칸이나 잘못 적힌 칸이 없는지 훑어보는 직원이 일을
// 제대로 하는지 점검하는 거예요.
//
// [왜 필요한가요]
// 규칙이 슬쩍 바뀌어서 이상한 이메일이 가입되거나, 멀쩡한 이름이 거절되는 일을 막아 줘요.
//
// [이 파일이 확인하는 것]
// - 문제없는 입력은 통과해요 (돌려주는 값이 null).
// - 빈 칸, 잘못된 이메일, 너무 짧거나 긴 비밀번호, 너무 긴 닉네임은 안내 문장과 함께 거절돼요.
// - 글자 수는 이모지나 드문 한자도 한 글자로 세요.
// - 화면에서 빈칸처럼 보이는 글자(한글 채움 문자 등)만으로는 닉네임이 될 수 없어요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(검사 도구에 값을 넣음) → 확인(결과가 약속과 같은지 봄)
// 순서예요. 이 파일은 스프링도 DB도 켜지 않고 검사 도구만 바로 불러서 아주 빨리 끝나요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → SignupValidator 의 validate, SignupRequest(가입 주문서 양식).
// 너무 쉬운 비밀번호 규칙은 WeakPasswordTests 에서 따로 확인해요.
//
// [이 파일에 나오는 낯선 말]
// - assertThat(...): "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패(빨간색)해요.
// - null: "비어 있음"이에요. 여기서는 "문제가 없다"는 뜻으로 쓰여요.
// - record: 데이터를 담기만 하는 간단한 클래스예요. SignupRequest 가 가입 주문서 양식이에요.
// - @Test: "이 메서드는 테스트"라는 이름표예요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입, 로그인처럼 회원 확인과 관련된
// 코드와 그 테스트를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// - assertThat: 값이 기대한 것과 같은지 확인하는 도구
// - @Test: "이 메서드는 테스트"라는 이름표
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

// 가입 규칙만 확인한다. 스프링도 DB도 쓰지 않는 가장 가벼운 테스트다.
// 스프링을 켜 달라는 @SpringBootTest 이름표가 없어서 서버를 띄우지 않고, 규칙을 담당하는
// 메서드를 바로 불러서 돌아온 안내 문장을 확인해요.
class SignupValidatorTests {

    // 가입 주문서(이메일, 비밀번호, 닉네임)를 만들어 검사 도구에 넣어 보는 도우미예요.
    // 아래 테스트들이 매번 길게 쓰지 않도록 짧은 이름(validate)을 붙였어요.
    // static 은 객체를 만들지 않고 쓸 수 있다는 표시, private 은 이 파일 안에서만 쓴다는 표시예요.
    // 문제가 없으면 null, 있으면 화면에 보여 줄 안내 문장이 돌아와요.
    private static String validate(String email, String password, String nickname) {
        // new SignupRequest(...) 는 가입 주문서 한 장을 만드는 거예요. 그것을 SignupValidator 의 validate 에 넣어요.
        return SignupValidator.validate(new SignupRequest(email, password, nickname));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 평범한 입력은 통과한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이메일, 비밀번호, 닉네임이 모두 멀쩡하면 null(문제 없음)이 돌아와요.
    //   이메일과 닉네임 앞뒤에 빈칸이 있어도, 이메일에 대문자가 섞여 있어도 괜찮아요.
    // [왜 이 테스트가 있나요] 검사가 너무 빡빡해져서 멀쩡한 가입까지 거절하는 실수를 막아요.
    // [따라가 보기] 이메일 "a@example.com" 은 그대로, 두 번째 줄은 앞뒤 빈칸과 대문자가 있는 값이에요.
    @Test
    void acceptsNormalInput() {
        // 확인. isNull() 은 "비어 있어야 한다"는 확인이에요. 문제가 없으면 안내 문장도 없어요.
        assertThat(validate("a@example.com", "plan-test-77", "수수")).isNull();
        // 앞뒤 빈칸은 검사 도구가 잘라 내고(trim) 보기 때문에 이것도 통과해요.
        assertThat(validate("  A@Example.com  ", "plan-test-77", "  수수  ")).isNull();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 빠진 칸이 있으면 "입력값을 확인해 주세요."
    // ------------------------------------------------------------------------------
    // [지키는 약속] 가입 주문서 자체가 없거나, 세 칸 중 하나가 null 이거나 빈칸뿐이면
    //   "입력값을 확인해 주세요." 가 돌아와요.
    // [왜 이 테스트가 있나요] 빈 값이 다른 검사로 흘러가 서버가 고장 나는 일을 막아요.
    // [따라가 보기] 주문서를 통째로 null 로, 그다음 이메일, 비밀번호, 닉네임을 하나씩 비워 봐요.
    @Test
    void rejectsMissingValues() {
        // 주문서 자체가 null(없음)인 경우와, 이메일 칸이 null 인 경우예요.
        assertThat(SignupValidator.validate(null)).isEqualTo("입력값을 확인해 주세요.");
        assertThat(validate(null, "plan-test-77", "수수")).isEqualTo("입력값을 확인해 주세요.");
        // 비밀번호 칸이 null, 닉네임 칸이 null 인 경우예요.
        assertThat(validate("a@example.com", null, "수수")).isEqualTo("입력값을 확인해 주세요.");
        assertThat(validate("a@example.com", "plan-test-77", null)).isEqualTo("입력값을 확인해 주세요.");
        // 닉네임이나 비밀번호가 빈칸(공백)뿐인 경우도 비었다고 봐요.
        assertThat(validate("a@example.com", "plan-test-77", "   ")).isEqualTo("입력값을 확인해 주세요.");
        assertThat(validate("a@example.com", "        ", "수수")).isEqualTo("입력값을 확인해 주세요.");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 모양이 이상한 이메일은 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] @ 가 없거나 여럿이거나, 점이 빠졌거나, 빈칸·한글·보이지 않는 문자가 낀
    //   이메일에는 "이메일 형식이 올바르지 않습니다." 가 돌아와요.
    // [왜 이 테스트가 있나요] 메일을 받을 수 없는 주소로 가입되는 일을 막아요.
    // [따라가 보기] 이상한 이메일을 하나씩 넣어 보며 모두 같은 안내 문장이 나오는지 봐요.
    @Test
    void rejectsBadEmail() {
        // 거절될 때 돌아와야 하는 안내 문장이에요. 아래 줄들이 모두 이 문장과 같아야 해요.
        String message = "이메일 형식이 올바르지 않습니다.";
        // @ 가 없는 것, @ 앞이 빈 것, @ 가 두 개인 것이에요.
        assertThat(validate("no-at-sign.com", "plan-test-77", "수수")).isEqualTo(message);
        assertThat(validate("@example.com", "plan-test-77", "수수")).isEqualTo(message);
        assertThat(validate("a@b@example.com", "plan-test-77", "수수")).isEqualTo(message);
        // @ 뒤에 점이 없거나, 점 바로 뒤가 비었거나, 점으로 끝나는 것이에요.
        assertThat(validate("a@nodot", "plan-test-77", "수수")).isEqualTo(message);
        assertThat(validate("a@.com", "plan-test-77", "수수")).isEqualTo(message);
        assertThat(validate("a@example.", "plan-test-77", "수수")).isEqualTo(message);
        // 빈칸이 낀 것, 한글이 낀 것이에요. 이메일 앞부분에는 영문, 숫자, 몇몇 기호만 쓸 수 있어요.
        assertThat(validate("a b@example.com", "plan-test-77", "수수")).isEqualTo(message);
        assertThat(validate("한글@example.com", "plan-test-77", "수수")).isEqualTo(message);
        // 눈에 보이지 않는 문자(폭 없는 공백)가 낀 이메일이에요. 겉으로는 정상으로 보여도 거절돼요.
        assertThat(validate("a​@example.com", "plan-test-77", "수수")).isEqualTo(message);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 도메인이나 앞부분이 깨진 주소도 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 점이 연달아 있거나, - 로 시작하거나 끝나거나, 허용하지 않은 기호가 있거나,
    //   칸이 너무 긴 주소도 "이메일 형식이 올바르지 않습니다." 가 돌아와요.
    // [왜 이 테스트가 있나요] Codex 11번: 이런 주소로도 가입이 됐다. 같은 일이 다시 생기지 않게 해요.
    @Test
    void rejectsBrokenDomainsAndLocalParts() {
        // 위 테스트에서 쓴 것과 같은 안내 문장이에요.
        String message = "이메일 형식이 올바르지 않습니다.";
        // 거절되어야 하는 주소들을 글자들의 목록(배열)으로 만들어 둬요. "x".repeat(64) 는 x 를 64번 이어 붙여요.
        // 마지막 것은 도메인 한 칸이 64자라서 길이 한계(63자)를 넘어요.
        String[] bad = {
                "a@b..com", "a@.example.com", "a@b/.com", "a@-example.com", "a@example-.com", "a@example.c",
                "a@example.123", ".a@example.com", "a.@example.com", "a..b@example.com", "a@example..",
                "a@@example.com", "a@exam_ple.com", "a!b@example.com", "a@" + "x".repeat(64) + ".com" };
        // (문법) for (A : B) 는 B 안의 값을 하나씩 꺼내 A 에 담으면서 안의 코드를 되풀이해요.
        // .as(email) 은 실패했을 때 "어느 주소에서 틀렸는지" 이름을 붙여 보여 주는 거예요.
        for (String email : bad) {
            assertThat(validate(email, "plan-test-77", "수수")).as(email).isEqualTo(message);
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 흔한 모양의 주소는 통과한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 점, +, %, _, - 가 들어간 흔한 주소와 대문자 주소는 null(문제 없음)이에요.
    // [왜 이 테스트가 있나요] 위의 거절 규칙이 지나쳐서 멀쩡한 주소까지 막는 실수를 막아요.
    @Test
    void acceptsUsualAddresses() {
        // 통과해야 하는 주소들의 목록이에요.
        String[] good = { "first.last+tag@sub.example.co.kr", "a_b%c-d@ex-ample.com", "A@Example.COM", "a1@b2.io" };
        // 위와 같은 방식으로 하나씩 넣어 보며, 모두 null 이 돌아오는지 확인해요.
        for (String email : good) {
            assertThat(validate(email, "plan-test-77", "수수")).as(email).isNull();
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 100자를 넘는 이메일은 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이메일이 101자이면 "이메일은 100자 이하여야 합니다." 가 돌아와요.
    // [왜 이 테스트가 있나요] 장부(DB)의 칸 크기를 넘는 값이 들어가는 일을 막아요.
    @Test
    void rejectsTooLongEmail() {
        // 영문 a 를 89번 이어 붙인 뒤 @example.com(12자)을 붙이면 모두 101자예요.
        String email = "a".repeat(89) + "@example.com";
        // 먼저 101자가 맞는지 확인해 둬요. 숫자를 잘못 세면 아래 확인이 의미가 없어져요.
        assertThat(email).hasSize(101);
        // 확인. 모양은 맞지만 길이 때문에 길이 문장이 돌아와야 해요.
        assertThat(validate(email, "plan-test-77", "수수")).isEqualTo("이메일은 100자 이하여야 합니다.");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 8자보다 짧은 비밀번호는 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 7자 비밀번호에는 "비밀번호는 8자 이상이어야 합니다." 가 돌아와요.
    // [왜 이 테스트가 있나요] 길이 기준(8자)이 느슨해지는 것을 막아요.
    @Test
    void rejectsShortPassword() {
        assertThat(validate("a@example.com", "1234567", "수수")).isEqualTo("비밀번호는 8자 이상이어야 합니다.");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 72바이트를 넘는 비밀번호는 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 비밀번호는 영문 72자(한글 24자)까지만 받아요. 넘으면 "너무 깁니다" 문장이 돌아와요.
    //   영문은 한 글자가 1바이트(컴퓨터가 저장하는 작은 단위), 한글은 3바이트예요.
    // [왜 이 테스트가 있나요] 비밀번호를 해시(되돌릴 수 없는 값)로 바꾸는 도구 BCrypt 가 72바이트까지만
    //   받아서, 넘는 부분은 무시되기 때문이에요. 한계 바로 위아래를 확인해 기준이 밀리는 것을 막아요.
    @Test
    void rejectsPasswordLongerThan72Bytes() {
        // 거절될 때 돌아와야 하는 안내 문장이에요.
        String message = "비밀번호가 너무 깁니다. (영문 72자, 한글 24자 이하)";
        // 같은 글자만 되풀이한 비밀번호(aaaa...)는 이제 "너무 쉬움"으로 막히므로, 길이만 보려고 섞인 글자를 쓴다
        // "plan-test-77-" 은 13자예요. 6번 이어 붙이면 78자가 돼요.
        String english = "plan-test-77-".repeat(6);
        // substring(0, 72) 는 앞에서 72자까지만 잘라 와요. 72자는 통과, 73자는 거절이어야 해요.
        assertThat(validate("a@example.com", english.substring(0, 72), "수수")).isNull();
        assertThat(validate("a@example.com", english.substring(0, 73), "수수")).isEqualTo(message);
        // 한글 24자 = 72바이트
        // 한글 24자짜리 비밀번호예요. 한글은 한 글자가 3바이트라 24자면 딱 72바이트예요.
        String korean = "봄여름가을겨울하늘바다숲산강들꽃나무돌물불흙바람";
        // codePointCount 는 사람이 보는 글자 수를 세요. 정말 24자인지 먼저 확인해요.
        assertThat(korean.codePointCount(0, korean.length())).isEqualTo(24);
        // 24자는 통과, 한 글자 더 붙인 25자(75바이트)는 거절이어야 해요.
        assertThat(validate("a@example.com", korean, "수수")).isNull();
        assertThat(validate("a@example.com", korean + "별", "수수")).isEqualTo(message);
        // 너무 긴 것은 쉬운지보다 먼저 본다 (aaaa... 73자는 "너무 깁니다")
        assertThat(validate("a@example.com", "a".repeat(73), "수수")).isEqualTo(message);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 21자 이상의 닉네임은 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 닉네임은 20자까지 통과하고, 21자부터 "닉네임은 1~20자로 입력해 주세요." 예요.
    // [왜 이 테스트가 있나요] 한계 바로 위아래를 확인해 길이 기준이 한 글자씩 밀리는 실수를 막아요.
    @Test
    void rejectsLongNickname() {
        // "가".repeat(20) 은 "가"를 20번 이어 붙인 글자예요. 20자는 통과, 21자는 거절이어야 해요.
        assertThat(validate("a@example.com", "plan-test-77", "가".repeat(20))).isNull();
        assertThat(validate("a@example.com", "plan-test-77", "가".repeat(21))).isEqualTo("닉네임은 1~20자로 입력해 주세요.");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 글자 수는 사람이 보는 글자로 센다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이모지나 드문 한자도 한 글자로 세요. 자바의 length() 는 이런 글자를 2로
    //   세어서 사람이 보는 것과 달라지기 때문이에요.
    // [왜 이 테스트가 있나요] Codex 16번: 글자 수를 사람이 보는 글자로 센다 (이모지·드문 한자도 한 글자).
    //   이것이 깨지면 이모지 비밀번호가 길이 검사를 잘못 통과하거나, 닉네임이 억울하게 잘려요.
    @Test
    void countsLettersAsPeopleSeeThem() {
        // 이모지 4개는 4자라서 "8자 이상"이 아니다. 서로 다른 이모지 8개는 8자 (32바이트라 72바이트 안).
        // (같은 이모지 8개는 "같은 글자 되풀이"로 막힌다)
        // 같은 이모지 4개: 4자라서 길이 문장이 돌아와요. 서로 다른 이모지 8개: 8자라서 통과해요.
        assertThat(validate("a@example.com", "😀".repeat(4), "수수")).isEqualTo("비밀번호는 8자 이상이어야 합니다.");
        assertThat(validate("a@example.com", "😀😃😄😁😆😅🤣😂", "수수")).isNull();
        // 드문 한자 𠮷 하나도 글자다. 자바의 length() 로는 2지만 사람이 보는 글자 수는 1이에요.
        assertThat(validate("a@example.com", "plan-test-77", "𠮷")).isNull();
        // 닉네임 20자는 이모지로 세어도 20자. "가" 1자 + 이모지 19자는 통과, 이모지 20자를 붙이면 21자라 거절이에요.
        assertThat(validate("a@example.com", "plan-test-77", "가" + "😀".repeat(19))).isNull();
        assertThat(validate("a@example.com", "plan-test-77", "가" + "😀".repeat(20))).isEqualTo("닉네임은 1~20자로 입력해 주세요.");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 한글 채움 문자는 글자로 치지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 화면에는 빈칸처럼 보이는 한글 채움 문자만으로 된 닉네임에는
    //   "닉네임에는 글자나 숫자가 하나 이상 있어야 합니다." 가 돌아와요. 진짜 글자가 하나라도
    //   섞이면 통과해요.
    // [왜 이 테스트가 있나요] 겉보기에는 빈 닉네임인 사람이 생겨서 누가 누군지 알 수 없게 되는 일을 막아요.
    @Test
    void hangulFillerIsNotALetter() {
        String message = "닉네임에는 글자나 숫자가 하나 이상 있어야 합니다.";
        // 한글 채움 문자는 화면에 빈칸처럼 보인다. 서로 다른 채움 문자와 두 개 붙인 것을 하나씩 넣어 봐요.
        for (String filler : new String[] { "ㅤ", "ᅟ", "ᅠ", "ﾠ", "ㅤㅤ" }) {
            // 닉네임 칸에 채움 문자를 넣었을 때, 위의 안내 문장이 돌아와야 해요.
            assertThat(validate("a@example.com", "plan-test-77", filler)).as(filler).isEqualTo(message);
        }
        // 채움 문자 뒤에 진짜 글자(수수)가 붙어 있으면 통과해요.
        assertThat(validate("a@example.com", "plan-test-77", "ㅤ수수")).isNull();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 글자나 숫자가 하나도 없는 닉네임은 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 기호뿐이거나 보이지 않는 문자뿐인 닉네임에는 "글자나 숫자가 하나 이상 있어야
    //   합니다." 가 돌아와요. 숫자가 섞인 "수수7" 은 통과해요.
    // [왜 이 테스트가 있나요] 화면에서 누구인지 알아볼 수 없는 닉네임이 생기는 일을 막아요.
    @Test
    void rejectsNicknameWithoutLetterOrDigit() {
        // 위 테스트와 같은 안내 문장이에요.
        String message = "닉네임에는 글자나 숫자가 하나 이상 있어야 합니다.";
        // 기호만 있는 닉네임이에요.
        assertThat(validate("a@example.com", "plan-test-77", "!!")).isEqualTo(message);
        // 눈에 보이지 않는 문자만 있는 닉네임 (줄바꿈 없는 공백, 폭 없는 공백)이에요. 아래 두 줄이 각각 그 경우예요.
        assertThat(validate("a@example.com", "plan-test-77", " ")).isEqualTo(message);
        assertThat(validate("a@example.com", "plan-test-77", "​​")).isEqualTo(message);
        // 글자와 숫자가 섞여 있으면 통과해요.
        assertThat(validate("a@example.com", "plan-test-77", "수수7")).isNull();
    }

}

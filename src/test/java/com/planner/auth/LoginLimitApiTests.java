// ====================================================================================
// 이 파일 한눈에 보기: LoginLimitApiTests.java
// ====================================================================================
// [한마디로]
// 로그인을 너무 여러 번 시도하면 막는 규칙과, 모든 응답에 붙는 보안용 안내 줄(머리글)이
// 실제 주소(/api/auth/login 등)에서 약속대로 동작하는지 확인하는 테스트예요.
//
// [왜 필요한가요]
// 이 테스트가 없으면 누가 코드를 고치다가 "5번 틀려도 막히지 않는다"거나 "남의 실수 때문에
// 다른 사람까지 막힌다" 같은 일이 생겨도 사람이 직접 눌러 보기 전까지 모르고 지나가요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 한 이메일로 비밀번호를 5번 틀리면, 6번째는 맞는 비밀번호여도 429(너무 자주 시도함)예요.
// - 같은 IP(접속한 곳의 번호)에서 여러 사람이 조금씩 틀려도 IP 전체가 막히지는 않아요.
// - 한 IP 에서 100번을 채우면 그 IP 만 막히고, 다른 IP 는 로그인돼요.
// - 빈 값이나 필수 머리글이 빠진 요청은 "틀린 시도"로 세지 않아요.
// - 보안용 머리글이 401, 403 같은 오류 응답에도 붙어요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → AuthController(로그인 창구) → LoginAttemptLimiter(시도 횟수 세기)
// 보안 머리글은 SecurityHeadersFilter 가, 머리글 없는 요청 거절은 CsrfHeaderInterceptor 가 맡아요.
//
// [이 파일에 나오는 낯선 말]
// - 머리글(헤더): 요청이나 응답의 본문과 별개로 앞에 붙는 안내 줄이에요.
// - 429: 너무 자주 시도했다는 뜻의 상태 코드예요. 401 은 로그인이 안 됐다는 뜻이에요.
// - BCrypt: 비밀번호를 되돌릴 수 없는 값(해시)으로 바꾸는 방식이에요. 일부러 느리게 만들어 있어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입과 로그인에 관한 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - static import(import static ...): 앞에 클래스 이름을 안 붙이고 get(...), status() 처럼 바로 쓰게 해 줘요.
// - HEADER: 테스트용 도우미(TestAccounts)에 적힌 머리글 이름(X-Requested-With)이에요.
// - post, get, status, header, jsonPath: 가짜 요청을 만들고 결과를 살펴보는 도구들이에요.
// - SecurityHeadersFilter: 보안 머리글을 붙이는 문지기. 그 안의 기준 값을 테스트에서 꺼내 써요.
import static com.planner.support.TestAccounts.HEADER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.planner.config.SecurityHeadersFilter;

// 로그인 시도 제한과 보안 머리글이 실제 주소(/api/auth/login 등)에서 약속대로 동작하는지 확인한다.
// 테스트끼리 서버 메모리(시도 기록)를 같이 쓰므로, 이메일과 IP 를 이 파일에서만 쓰는 값으로 정한다
//
// 풀어서 쓰면 이래요. 시도 횟수 기록은 서버 메모리에 있고, 테스트들이 그 메모리를 같이 써요.
// 그래서 다른 테스트의 이메일이나 IP 와 겹치면 서로의 횟수가 섞여서 결과가 엉켜요.
// 이 파일은 limit-a@example.com, 10.20.0.1 처럼 이 파일에서만 쓰는 값으로 정해 두었어요.
//
// @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요. 진짜 서버와 같은 부품이 다 떠요.
// @AutoConfigureMockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구(MockMvc)를 준비해 달라는 이름표예요.
// @AutoConfigureTestDatabase: 진짜 DB 대신 테스트가 끝나면 사라지는 임시 DB(H2)를 쓰라는 이름표예요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class LoginLimitApiTests {

    // 로그인에 실패했을 때 서버가 돌려주는 안내 문장이에요.
    // 테스트 여러 곳에서 같은 문장을 확인하려고 한 번만 적어 두었어요.
    // (문법) static final 은 객체를 만들지 않고 쓸 수 있고, 한 번 정하면 바꿀 수 없다는 뜻이에요.
    private static final String WRONG = "이메일 또는 비밀번호가 올바르지 않습니다.";

    // 가짜 요청을 보내는 도구예요. 스프링이 만들어서 이 칸에 넣어 줘요(@Autowired).
    // 테스트 안에서 mvc.perform(...) 으로 "가짜 손님의 주문"을 보내요.
    @Autowired
    private MockMvc mvc;

    // 도우미: 이 이메일로 회원 가입을 해 둬요. 로그인을 해 보려면 먼저 회원이 있어야 해서예요.
    // 비밀번호는 모두 plan-test-77, 닉네임은 "제한"으로 같아요.
    // 가입이 잘 됐는지(201, 새로 만들었어요)도 여기서 확인해요.
    private void signUp(String email) throws Exception {
        // (문법) mvc.perform(post(주소)) 는 그 주소로 POST 요청을 가짜로 보내라는 뜻이에요.
        // 아래 줄들은 요청에 붙일 것을 하나씩 더해요.
        // .header(...): 머리글(요청 앞에 붙는 안내 줄)을 붙여요. 서버는 이 머리글이 없는 POST 요청을
        //   거절해요(CsrfHeaderInterceptor). 사이트 화면이 보내는 요청처럼 보이게 하려고 붙여요.
        // .contentType(...): 내용이 JSON(데이터를 글자로 적는 양식)이라고 알려요.
        // .content(...): 요청에 실을 내용이에요. 이메일, 비밀번호, 닉네임을 JSON 으로 적어요.
        mvc.perform(post("/api/auth/signup")
                        .header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"plan-test-77\",\"nickname\":\"제한\"}"))
                // (문법) andExpect(...) 는 "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패해요.
                // status().isCreated() 는 상태 코드가 201(새로 만들었어요)인지 확인해요.
                .andExpect(status().isCreated());
    }

    // ip 에서 보낸 것처럼 로그인 요청을 보낸다
    //
    // 도우미: 이메일, 비밀번호, 접속 IP 를 받아 로그인 요청을 보내고, 결과를 돌려줘요.
    // 돌려주는 결과(ResultActions)에 .andExpect(...) 를 이어 붙여 확인하는 건 부른 쪽이 해요.
    // 서버는 IP 로 "어디서 온 시도인지" 세므로, 테스트마다 IP 를 바꿔 가며 보내요.
    private ResultActions login(String email, String password, String ip) throws Exception {
        return mvc.perform(post("/api/auth/login")
                // (문법) 람다(->)는 이름 없이 짧게 쓴 메서드예요. 여기서는 "요청을 받아서, 접속한 곳의
                // 주소를 ip 로 적어 넣고, 그 요청을 돌려준다"는 뜻이에요. 가짜 요청이 그 IP 에서 온 척해요.
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                // 위 signUp 과 같은 방식으로 머리글, 내용 양식, 내용(이메일과 비밀번호)을 붙여요.
                .header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 비밀번호를 5번 틀리면 그 이메일은 맞는 비밀번호로도 막힌다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 한 이메일로 5번 틀리면 6번째 시도는 429 로 막혀요. 맞는 비밀번호든, 다른 IP 든,
    //   대문자로 적은 이메일이든 똑같아요. 그래도 같은 IP 의 다른 회원은 로그인돼요.
    //   막힐 때는 "몇 초 뒤에 다시 해도 돼요"를 알려 주는 Retry-After 머리글이 890~900 이에요.
    // [왜 이 테스트가 있나요] 이 약속이 깨지면 남의 비밀번호를 끝없이 넣어 볼 수 있게 되고,
    //   반대로 엉뚱한 사람까지 막아 버려도 눈치채지 못해요.
    // [따라가 보기]
    //   1) 가입하고 틀린 비밀번호로 5번 로그인해요. 매번 401 과 같은 안내 문장이 와요.
    //   2) 6번째는 맞는 비밀번호, 다른 IP, 대문자 이메일로 보내도 429 가 와요.
    //   3) 다른 회원(limit-b)은 같은 IP 에서 그대로 200 으로 로그인돼요.
    @Test
    void fiveWrongPasswordsBlockThatEmailEvenWithTheRightPassword() throws Exception {
        // 준비. 회원을 한 명 만들어 둬요.
        signUp("limit-a@example.com");

        // 실행과 확인. 틀린 비밀번호로 5번 보내요. 5는 LoginAttemptLimiter 의 이메일 한도(EMAIL_LIMIT)예요.
        // (문법) for (int i = 0; i < 5; i++) 은 i 를 0부터 4까지 늘려 가며 안의 줄을 5번 되풀이해요.
        // status().isUnauthorized() 는 401(로그인이 안 됐어요)인지, jsonPath("$.message") 는 응답 JSON 의
        // message 칸의 글자가 위에서 정한 안내 문장과 같은지 확인해요.
        for (int i = 0; i < 5; i++) {
            login("limit-a@example.com", "wrong-password", "10.20.0.1")
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.message").value(WRONG));
        }

        // 6번째는 맞는 비밀번호여도, 다른 IP 에서 와도, 대문자로 적어도 429
        //
        // 서버는 이메일을 소문자로 맞춘 뒤 세므로 LIMIT-A 와 limit-a 는 같은 이메일로 봐요.
        // isTooManyRequests() 는 429 인지 확인하고, andReturn().getResponse().getHeader("Retry-After") 는
        // 응답에서 Retry-After 머리글 값(다시 해도 되는 때까지 남은 초)을 글자로 꺼내요.
        String retryAfter = login("LIMIT-A@example.com", "plan-test-77", "10.20.0.2")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.message").value("로그인 시도가 너무 많습니다. 15분 뒤에 다시 시도해 주세요."))
                .andReturn().getResponse().getHeader("Retry-After");
        // 첫 실패부터 15분(900초)이고, 다섯 번 틀리는 데 걸린 시간만큼 줄어든다. 로그인마다 BCrypt 를 돌려서
        // 바쁜 컴퓨터에서는 1초를 넘기므로 900 하나만 기대하지 않는다 (예전에는 899 가 나와서 가끔 실패했다)
        //
        // assertThat(값).isBetween(890, 900) 은 "값이 890 이상 900 이하여야 한다"는 확인이에요.
        // Integer.parseInt 는 글자로 받은 숫자를 진짜 숫자로 바꿔요.
        org.assertj.core.api.Assertions.assertThat(Integer.parseInt(retryAfter)).isBetween(890, 900);

        // 같은 IP 에서 다른 회원은 그대로 로그인할 수 있다
        // 막히는 건 틀린 이메일뿐이라는 약속이에요. 200 은 잘 됐다는 뜻이에요.
        signUp("limit-b@example.com");
        login("limit-b@example.com", "plan-test-77", "10.20.0.1")
                .andExpect(status().isOk());
    }

    // 독립 리뷰 A3·D7: 학원처럼 여럿이 같은 IP 로 나가면 여러 사람의 오타가 한데 쌓인다.
    // 예전에는 20번째 실패부터 그 IP 의 모든 사람이(맞는 비밀번호여도) 15분 동안 막혔다. 지금은 넉넉히 100번이다
    //
    // ------------------------------------------------------------------------------
    // 테스트: 학원처럼 한 IP 를 같이 쓰는 곳의 오타로 IP 전체가 막히지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 같은 IP 에서 30명이 한 번씩 틀려도, 그 IP 의 다른 회원은 로그인돼요.
    // [왜 이 테스트가 있나요] IP 한도를 20번 같은 작은 값으로 되돌리면 반 전체가 막히는 일이
    //   다시 생기는데, 그걸 바로 잡아내요.
    // [따라가 보기] 1) 회원 한 명을 가입시켜요. 2) 서로 다른 30개 이메일로 틀린 로그인을 보내요.
    //   3) 같은 IP 에서 진짜 회원이 로그인하면 200 이에요.
    @Test
    void aClassroomsTyposDoNotLockOutTheSharedIp() throws Exception {
        signUp("limit-room@example.com");

        // 같은 IP 에서 30명이 한 번씩 틀림 (오타, 가입 전에 로그인해 봄)
        for (int i = 0; i < 30; i++) {
            login("typo" + i + "@limit.example.com", "wrong-password", "10.50.0.1")
                    .andExpect(status().isUnauthorized());
        }
        // 같은 IP 의 다른 학생은 그대로 로그인된다
        login("limit-room@example.com", "plan-test-77", "10.50.0.1")
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 한 IP 에서 100번 시도하면 그 IP 만 막힌다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 한 IP 에서 이메일을 바꿔 가며 100번(IP_LIMIT) 시도하면 그 IP 의 로그인이 429 로
    //   막혀요. 다른 IP 에서는 같은 회원이 그대로 로그인돼요.
    // [왜 이 테스트가 있나요] 이메일을 계속 바꿔 가며 넣어 보는 공격은 이메일 횟수로는 못 잡아요.
    //   IP 기준 한도가 일하는지, 그리고 다른 곳까지 막지는 않는지 확인해요.
    // [따라가 보기] 1) 가입해 둬요. 2) 없는 이메일 100개로 시도해 매번 401 을 받아요.
    //   3) 진짜 회원도 그 IP 에서는 429, 다른 IP 에서는 200 이에요.
    @Test
    void manyAttemptsFromOneIpBlockThatIpOnly() throws Exception {
        signUp("limit-c@example.com");

        // 같은 IP 에서 이메일을 바꿔 가며 정한 횟수(100번)만큼 (없는 이메일도 똑같이 센다)
        // LoginAttemptLimiter.IP_LIMIT 는 서버에 적힌 IP 한도(100)예요. 숫자를 또 적지 않고 가져다 써요.
        for (int i = 0; i < LoginAttemptLimiter.IP_LIMIT; i++) {
            login("nobody" + i + "@limit.example.com", "plan-test-77", "10.30.0.1")
                    .andExpect(status().isUnauthorized());
        }

        // 그 IP 에서는 진짜 회원도 막힌다
        login("limit-c@example.com", "plan-test-77", "10.30.0.1")
                .andExpect(status().isTooManyRequests());
        // 다른 IP 에서는 된다
        login("limit-c@example.com", "plan-test-77", "10.30.0.2")
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 입력이 잘못된 요청은 "틀린 시도"로 세지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 비밀번호가 빈 요청(400)이나 필수 머리글이 없는 요청(403)은 25번씩 보내도
    //   시도 횟수에 들어가지 않아요. 그 뒤 가입하고 맞게 로그인하면 200 이에요.
    // [왜 이 테스트가 있나요] 비밀번호를 비교하지 않은 요청까지 세면, 실수로 빈 칸을 보낸 것만으로
    //   로그인이 막힐 수 있어요.
    // [따라가 보기] 1) 같은 IP 에서 빈 비밀번호와 머리글 없는 요청을 25번씩 보내요.
    //   2) 가입한 뒤 맞는 비밀번호로 로그인해요. 3) 막히지 않고 200 이 와요.
    @Test
    void inputErrorsAreNotCounted() throws Exception {
        // 빈 값(400)과 헤더 없는 요청(403)은 비밀번호를 비교하지 않으므로 세지 않는다
        for (int i = 0; i < 25; i++) {
            login("limit-d@example.com", "", "10.40.0.1").andExpect(status().isBadRequest());
            // 아래는 login 도우미를 쓰지 않고 직접 보내요. 도우미는 머리글을 늘 붙이는데,
            // 여기서는 일부러 머리글을 뺀 요청이 필요해서예요.
            mvc.perform(post("/api/auth/login")
                            // 위 login 도우미와 같이 IP 를 10.40.0.1 로 정해요.
                            .with(request -> {
                                request.setRemoteAddr("10.40.0.1");
                                return request;
                            })
                            // 머리글은 일부러 붙이지 않고 내용만 실어요. 그래서 403(허용되지 않는 요청)이 와요.
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"limit-d@example.com\",\"password\":\"x\"}"))
                    .andExpect(status().isForbidden());
        }
        signUp("limit-d@example.com");
        login("limit-d@example.com", "plan-test-77", "10.40.0.1").andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 보안 머리글이 모든 응답에 붙는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 401, 403, 정상 응답 어디서든 보안 머리글이 붙어요. HSTS(앞으로 https 로만
    //   접속하라는 안내)는 https 로 온 요청에만 붙고 http 로 온 요청에는 붙지 않아요.
    // [왜 이 테스트가 있나요] 오류로 끝난 응답에는 머리글이 빠지기 쉬워요. 그 빈틈을 잡아내요.
    // [따라가 보기] 1) 로그인 없이 /api/auth/me 를 열면 401 이고 머리글이 붙어요.
    //   2) 머리글 없는 로그아웃 POST 는 403 이고 머리글이 붙어요.
    //   3) https 로 보낸 요청에는 HSTS 도 붙어요.
    @Test
    void securityHeadersAreOnEveryAnswer() throws Exception {
        // 서버 쪽 SecurityHeadersFilter 에 적힌 기준 값(CSP, 불러올 수 있는 곳을 제한하는 안내)을
        // 그대로 가져와요. 값을 테스트에 또 적으면 한쪽만 바뀔 때 어긋나기 때문이에요.
        String csp = SecurityHeadersFilter.CONTENT_SECURITY_POLICY;

        // 로그인 안 한 사람의 401 (문지기가 돌려보낸 답)
        // nosniff 는 "내용 종류를 멋대로 추측하지 마라", DENY 는 "다른 사이트 화면 안에 이 사이트를 끼워 넣지 마라",
        // strict-origin-when-cross-origin 은 다른 사이트로 넘어갈 때 주소를 어디까지 알려 줄지 정한 값이에요.
        // header().string(이름, 값) 은 그 머리글이 그 값으로 붙었는지 확인해요.
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                // 아래 네 줄은 보안 머리글 네 개가 약속한 값으로 붙었는지 하나씩 확인해요.
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                // 이 줄은 위에서 가져온 CSP 기준 값과 똑같은지 확인해요.
                .andExpect(header().string("Content-Security-Policy", csp))
                // http 로 온 요청에는 HSTS 를 붙이지 않는다
                .andExpect(header().doesNotExist("Strict-Transport-Security"));

        // 헤더 없는 POST 의 403 에도 붙는다
        // 로그아웃 POST 를 머리글 없이 보내서 403 을 받고, 그 응답에도 DENY 머리글이 있는지 봐요.
        mvc.perform(post("/api/auth/logout"))
                .andExpect(status().isForbidden())
                .andExpect(header().string("X-Frame-Options", "DENY"));

        // https 로 온 요청에는 HSTS 가 붙는다
        // (문법) .secure(true) 는 이 가짜 요청이 https(암호화된 접속)로 온 것처럼 만들어요.
        // 값 max-age=31536000 은 "앞으로 1년(31,536,000초) 동안은 https 로만 접속하라"는 뜻이에요.
        mvc.perform(get("/api/auth/me").secure(true))
                .andExpect(header().string("Strict-Transport-Security", "max-age=31536000"));
    }

}

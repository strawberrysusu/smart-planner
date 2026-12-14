// ====================================================================================
// 이 파일 한눈에 보기: SessionIdleServerTests.java
// ====================================================================================
// [한마디로]
// "로그인을 켜 둔 채 가만히 두면 일정 시간 뒤에 저절로 로그아웃되는가"를 확인하는 테스트예요.
// 식당으로 치면, 번호표를 받은 손님이 자리에 앉아만 있고 아무것도 시키지 않으면
// 일정 시간 뒤에 번호표를 거둬 가는 규칙이 약속대로 움직이는지 보는 거예요.
//
// [왜 필요한가요]
// 화면의 종 버튼은 1분마다 알림을 조회해요. 이것도 서버에는 "요청"이에요.
// 그래서 예전에는 창만 띄워 두면 이 조회 때문에 "계속 쓰는 중"으로 잘못 보여서
// 로그인이 영영 풀리지 않았어요. 이 테스트는 그 실수가 다시 생기지 않게 지켜 줘요.
// (독립 리뷰 A4·C2)
//
// [앞뒤로 이어지는 파일]
// 이 테스트 → LoginCheckInterceptor(로그인과 유지 시간을 검사하는 문지기 2)
//   → NotificationController(알림 조회 주소 /api/notifications 를 맡은 컨트롤러)
// 로그인과 가입은 AuthController 가 맡아요. 이 테스트가 먼저 그 두 주소로 로그인해 둬요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 사람이 누르지 않은 요청(알림 조회)만 보내는 브라우저는 유지 시간이 지나면 로그아웃돼요.
// - 사람이 누른 요청을 계속 보내는 브라우저는 로그아웃되지 않아요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
// 실제로 6초 넘게 기다리는 테스트라서 다른 테스트보다 느려요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [이 파일에 나오는 낯선 말]
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 쿠키: 브라우저가 들고 다니는 작은 쪽지예요. 로그인 번호표의 번호가 여기에 적혀 있어요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 200 은 잘 됐어요, 401 은 로그인이 필요해요.
// - 톰캣: 요청을 실제로 받아 주는 웹 서버 프로그램이에요. 스프링 안에 들어 있어요.
// - 머리글(헤더): 요청이나 응답에 덧붙이는 "이름: 값" 모양의 쪽지예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 src/test 아래 config 폴더(패키지)에 있어요. 서버 코드와 같은 폴더 이름을 따라가요.
package com.planner.config;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - assertThat: "결과가 이래야 한다"고 확인하는 줄을 쓰게 해 주는 도구예요.
// - CookieManager, HttpClient, HttpRequest, HttpResponse: 자바에 기본으로 들어 있는,
//   브라우저처럼 서버에 요청을 보내고 답을 받는 도구들이에요.
// - Test: "이 메서드는 테스트"라는 이름표예요.
// - SpringBootTest, AutoConfigureTestDatabase, LocalServerPort: 아래 클래스 위에서 풀어요.
import static org.assertj.core.api.Assertions.assertThat;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;

// 진짜 웹 서버(톰캣)와 진짜 쿠키로, 로그인 유지 시간을 3초로 줄여서 확인한다 (운영은 30분).
// 브라우저 A 는 종 버튼의 조회(사람이 누르지 않은 요청)만 1초마다 보내고,
// 브라우저 B 는 사람이 누른 요청을 1초마다 보낸다.
// 예전에는 A 도 조회 때마다 로그인이 늘어나서 영영 풀리지 않았다 (독립 리뷰 A4·C2)
//
// 아래 이름표를 하나씩 풀어 볼게요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
//   webEnvironment = RANDOM_PORT 는 "진짜 웹 서버를 켜되, 번호(포트)는 비어 있는 것 아무거나"라는
//   뜻이에요. 그래서 MockMvc 같은 가짜 도구가 아니라 진짜 요청을 주고받아요.
//   properties = "server.servlet.session.timeout=3s" 는 로그인 유지 시간을 이 테스트에서만
//   3초로 바꾼다는 뜻이에요. 운영 값은 30분이라서, 그대로 두면 테스트에 30분이 걸려요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
//   테스트가 끝나면 이 DB 는 사라져서, 이 테스트가 만든 회원도 같이 사라져요.
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = "server.servlet.session.timeout=3s")
@AutoConfigureTestDatabase
class SessionIdleServerTests {

    // 스프링이 임시로 켠 서버의 포트 번호예요. 스프링이 테스트 시작 때 알아서 넣어 줘요.
    // (문법) @LocalServerPort 는 "방금 켜진 서버의 번호를 이 칸에 넣어 달라"는 이름표예요.
    @LocalServerPort
    private int port;

    // 준비용 도우미 1: 새 "브라우저"를 하나 만들어요.
    // 쿠키 보관함(CookieManager)을 달아 두면, 로그인할 때 받은 번호표 쿠키를 기억했다가
    // 다음 요청에 자동으로 실어 보내요. 진짜 크롬이 하는 일과 같아요.
    private HttpClient browser() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    }

    // 준비용 도우미 2: 서버에 요청 하나를 보내고 답을 받아 와요.
    // 받는 것: browser = 요청을 보낼 브라우저 / method = GET 이나 POST 같은 요청의 종류
    //   / path = 주소(예: /api/notifications) / body = 실어 보낼 JSON 글자(없으면 null)
    //   / background = 사람이 누르지 않은 요청이면 true
    // 돌려주는 것: 서버의 답(상태 코드와 내용)
    private HttpResponse<String> send(HttpClient browser, String method, String path, String body, boolean background)
            throws Exception {
        // 요청서를 만들기 시작해요. 주소는 방금 켠 서버(127.0.0.1 은 "내 컴퓨터")의 포트 + 경로예요.
        // X-Requested-With 머리글은 "우리 화면이 보낸 요청"이라는 표시예요.
        // 이게 없으면 CsrfHeaderInterceptor 가 바꾸는 요청을 403 으로 막아서 로그인도 안 돼요.
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("X-Requested-With", "fetch");
        // 사람이 누르지 않은 요청이면 "배경 요청"이라는 머리글을 더 붙여요.
        // 실제 화면이 종 버튼의 1분 조회에 붙이는 것과 같은 이름이에요.
        // 문지기 2는 이 머리글이 있는 요청으로는 "마지막으로 한 시각"을 새로 적지 않아요.
        if (background) {
            builder.header(LoginCheckInterceptor.BACKGROUND_HEADER, "1");
        }
        // 실어 보낼 내용이 없으면(null) 빈 요청으로 보내요. 조회(GET)가 이런 경우예요.
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            // 내용이 있으면 JSON 글자를 실어요. Content-Type 머리글로 "내용은 JSON 양식이에요"라고 알려요.
            builder.method(method, HttpRequest.BodyPublishers.ofString(body)).header("Content-Type", "application/json");
        }
        // 요청서를 완성해서 보내고, 서버의 답을 글자로 받아 돌려줘요.
        return browser.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    // 준비용 도우미 3: 가입하고 로그인까지 마친 브라우저를 돌려줘요.
    // 받는 것: email = 가입에 쓸 이메일. 테스트마다 다른 이메일을 써서 회원이 겹치지 않게 해요.
    private HttpClient loggedIn(String email) throws Exception {
        // 쿠키를 기억하는 새 브라우저를 만들어요.
        HttpClient browser = browser();
        // 가입 요청을 보내요. 닉네임 "확인"은 아무 값이에요. 답은 쓰지 않아서 받아 두지 않아요.
        // (문법) 큰따옴표 안에 큰따옴표를 넣으려고 앞에 기울어진 막대를 붙였어요. JSON 모양을 만드는 거예요.
        send(browser, "POST", "/api/auth/signup",
                "{\"email\":\"" + email + "\",\"password\":\"plan-test-77\",\"nickname\":\"확인\"}", false);
        // 같은 이메일과 비밀번호로 로그인해요. 200(잘 됐어요)이 아니면 여기서 테스트가 실패해요.
        // 로그인이 성공하면 서버가 번호표(세션)를 만들고, 브라우저가 그 쿠키를 보관해요.
        assertThat(send(browser, "POST", "/api/auth/login", "{\"email\":\"" + email + "\",\"password\":\"plan-test-77\"}",
                false).statusCode()).isEqualTo(200);
        return browser;
    }

    // ------------------------------------------------------------------------------
    // 테스트: 사람이 누르지 않은 조회만 하면 유지 시간 뒤 로그아웃되고, 누르는 사람은 유지된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 종 버튼의 조회 같은 "사람이 누르지 않은 요청"만 보내는 브라우저는
    //   마지막으로 사람이 한 때부터 3초가 지나면 로그아웃돼요. 사람이 누른 요청을 계속 보내는
    //   브라우저는 같은 시간이 흘러도 로그인이 유지돼요.
    // [왜 이 테스트가 있나요] 이 약속이 깨지면, 창만 띄워 둔 사람의 로그인이 영영 풀리지 않거나
    //   (예전 실수), 반대로 열심히 쓰는 사람이 갑자기 로그아웃돼요. 둘 다 이 테스트가 잡아 줘요.
    // [따라가 보기]
    //   1) 브라우저 두 개를 로그인시켜요. left 는 알림 조회만 할 거예요(창만 띄워 둔 사람).
    //      using 은 사람이 누르는 요청을 보낼 거예요(쓰는 중인 사람).
    //   2) 6초 동안 1초마다 둘 다 알림을 조회하고 상태 코드를 적어 둬요.
    //   3) 3초쯤 뒤 left 는 401 로 바뀌고, 응답에 SESSION_ENDED 와 안내 문장이 들어 있어요.
    //   4) using 은 6번 모두 200 이에요.
    @Test
    void onlyBackgroundPollsEndTheSessionAfterTheIdleTime() throws Exception {
        // 준비. 서로 다른 이메일로 로그인한 브라우저 두 개를 만들어요.
        HttpClient left = loggedIn("idle-left@example.com");
        HttpClient using = loggedIn("idle-using@example.com");

        // 결과를 모아 둘 상자예요. 1초마다의 상태 코드를 차례로 담아요.
        // (문법) List<Integer> 는 "정수들의 목록"이에요. 안에 200 이나 401 이 쌓여요.
        List<Integer> leftStatuses = new ArrayList<>();
        List<Integer> usingStatuses = new ArrayList<>();
        // left 가 처음 401 을 받았을 때의 응답 내용이에요. 아직 없어서 null 로 시작해요.
        String endedBody = null;
        // 실행. (문법) for 는 "이 묶음을 정해진 횟수만큼 되풀이하라"는 뜻이에요. second 는 1 부터 6 이에요.
        for (int second = 1; second <= 6; second++) {
            // 1초 기다려요. 실제로 시간이 흘러야 "3초 동안 안 썼다"가 되어서 진짜로 기다려요.
            Thread.sleep(1000);
            // left 가 알림 조회를 보내요. 마지막 true 는 "사람이 누르지 않은 요청"이라는 뜻이에요.
            // 이 요청은 left 의 "마지막으로 한 시각"을 새로 적지 않아요.
            HttpResponse<String> poll = send(left, "GET", "/api/notifications", null, true);
            leftStatuses.add(poll.statusCode());
            // 처음으로 401 을 받았을 때만 응답 내용을 기억해 둬요.
            // 이후의 401 은 이미 세션이 없어서 안내 문장이 다르기 때문이에요.
            if (poll.statusCode() == 401 && endedBody == null) {
                endedBody = poll.body();
            }
            // using 은 같은 주소를 보내되 마지막 값이 false 라서 "사람이 누른 요청"이에요.
            // 이 요청이 올 때마다 using 의 "마지막으로 한 시각"이 지금으로 바뀌어서 유지 시간이 새로 시작돼요.
            usingStatuses.add(send(using, "GET", "/api/notifications", null, false).statusCode());
        }

        // 결과를 화면에 한 줄 찍어요. 실패했을 때 무슨 값이었는지 보려는 거예요.
        System.out.println("background-only browser: " + leftStatuses + ", person using it: " + usingStatuses);
        // 확인. 조회만 한 브라우저: 처음에는 되다가 3초가 지나면 끝나고, 그 뒤로는 계속 401
        // (문법) assertThat(값).isEqualTo(기대값) 은 "값이 기대값과 같아야 한다"는 확인이에요.
        // 다르면 테스트가 실패(빨간색)해요. get(0)은 목록의 첫 번째, get(5)는 여섯 번째예요.
        // 첫 번째(1초 뒤)는 아직 3초가 안 지났으니 200 이어야 해요.
        assertThat(leftStatuses.get(0)).isEqualTo(200);
        // 여섯 번째(6초 뒤)는 이미 끝났으니 401 이어야 해요.
        assertThat(leftStatuses.get(5)).isEqualTo(401);
        // 처음으로 401 이 나온 자리의 번호예요. (자리 번호는 0 부터 세요.)
        int firstEnd = leftStatuses.indexOf(401);
        // 그 자리는 2 에서 4 사이여야 해요. 3초 유지 시간이 지난 뒤 3~5초째에 끝난다는 뜻이에요.
        assertThat(firstEnd).isBetween(2, 4);
        // 끝난 자리부터 마지막까지는 모두 401 이어야 해요. 한 번 끝난 로그인은 되살아나지 않아요.
        // (문법) subList(a, b) 는 목록의 a 번째부터 b 앞까지만 잘라 낸 부분이에요.
        assertThat(leftStatuses.subList(firstEnd, 6)).containsOnly(401);
        // 처음 401 의 응답에는 SESSION_ENDED 표시와 "쓰지 않아서 로그아웃되었습니다" 문장이 있어야 해요.
        // 화면은 이 표시를 보고 안내 문장을 로그인 화면에 보여 줘요.
        assertThat(endedBody).contains("SESSION_ENDED").contains("쓰지 않아서 로그아웃되었습니다");
        // 사람이 누른 요청을 보낸 브라우저는 6초 내내 된다
        // containsOnly(200) 은 "목록 안이 전부 200 뿐이어야 한다"는 확인이에요.
        assertThat(usingStatuses).containsOnly(200);
    }

}

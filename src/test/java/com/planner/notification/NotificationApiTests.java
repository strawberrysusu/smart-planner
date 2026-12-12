// ====================================================================================
// 이 파일 한눈에 보기: NotificationApiTests.java
// ====================================================================================
// [한마디로]
// 사이트 위쪽 종 버튼(알림)이 약속대로 움직이는지 자동으로 확인하는 테스트 파일이에요.
// 알림 목록 보기와 "읽음으로 바꾸기" 두 가지 주문이 제대로 처리되는지 가짜 손님을 보내 봐요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [왜 필요한가요]
// 알림 코드를 고칠 때마다 사람이 종 버튼을 눌러 보지 않아도, 약속이 깨졌는지 바로 알 수 있어요.
// 예를 들어 남의 알림이 내 목록에 보이는 실수가 생기면 이 테스트가 빨간색으로 알려 줘요.
//
// [이 파일이 확인하는 것]
// - 내 알림만 보이고, 남의 알림은 보이지 않아요. 새것부터 보여요.
// - 읽음 요청은 화면이 보여 준 알림만, 그리고 내 알림만 읽음으로 바꿔요.
// - 번호가 없거나 비었거나 이상한 값이면 400(보낸 내용이 잘못됐다는 응답 번호)을 돌려줘요.
// - 안 읽은 알림이 30개를 넘어도 두 번 열면 모두 읽을 수 있어요.
// - 로그인하지 않으면 401, 읽음 요청에 표시(X-Requested-With)가 없으면 403으로 막혀요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → NotificationController(알림 목록과 읽음 요청을 받는 곳), NotificationRepository(장부 창구)
// 이 파일 → support 폴더의 TestAccounts(가입하고 로그인한 가짜 손님을 만들어 주는 도우미)
//
// [이 파일에 나오는 낯선 말]
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - jsonPath: 응답 JSON 안에서 원하는 칸을 짚는 표기예요. $.items[0].message 는 "items 목록의
//   첫 번째 칸의 message" 예요.
// - 세션(MockHttpSession): 로그인한 손님이 들고 있는 번호표예요. 이것을 붙여 보내면 그 사람의 요청이 돼요.
// - 읽음: 알림의 읽은 시각이 적혀 있으면 읽은 알림, 비어 있으면 안 읽은 알림이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.notification 폴더(패키지)에 있어요. 알림에 관한 파일을 모아 둔 곳이고,
// 이 테스트는 test 폴더 쪽에 같은 이름의 폴더로 놓여 있어요.
package com.planner.notification;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - static import(맨 위 다섯 줄): 클래스 이름을 앞에 안 붙이고 get(...), post(...), status() 처럼
//   바로 쓰게 해 줘요. get / post 는 가짜 요청을 만들고, status / jsonPath 는 결과를 확인해요.
// - HEADER: "우리 화면이 보낸 요청"이라는 표시(X-Requested-With)의 이름이에요 (TestAccounts)
// - LocalDateTime: 날짜와 시각을 함께 담는 자바 기본 도구예요.
// - Test: "이 메서드는 테스트"라는 이름표(@Test)예요.
// - Autowired, SpringBootTest, AutoConfigureMockMvc, AutoConfigureTestDatabase: 아래 클래스 위에서 풀어요.
// - MockHttpSession: 로그인한 손님의 번호표(세션)를 흉내 낸 것이에요.
// - JsonPath: 글자로 된 JSON 에서 값을 꺼내는 도구예요.
import static com.planner.support.TestAccounts.HEADER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

// 테스트가 서버를 켜고 끄는 데 쓰는 이름표들이에요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요. 진짜 서버와 같은 모양으로 움직여요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요. 테스트가 끝나면 사라져요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class NotificationApiTests {

    // 이 테스트가 쓰는 도구 두 가지예요. 스프링이 테스트를 시작할 때 알아서 넣어 줘요(주입).
    // @Autowired 는 "내가 new 로 만들지 않아도 스프링이 채워 달라"는 이름표예요.
    // - mvc: 가짜 요청을 보내는 도구예요. 식당으로 치면 가짜 손님이에요.
    // - notificationRepository: 알림 장부 창구예요. 테스트가 알림을 장부에 바로 적어 넣을 때 써요.
    @Autowired
    private MockMvc mvc;

    @Autowired
    private NotificationRepository notificationRepository;

    // ------------------------------------------------------------------------------
    // userIdOf: 로그인한 손님의 회원 번호 알아내기
    // ------------------------------------------------------------------------------
    // [하는 일] 가입하고 로그인한 손님(session)이 몇 번 회원인지 서버에 물어서 돌려줘요.
    // [언제 불리나요] 아래 테스트들이 "이 손님의 알림"을 장부에 넣기 전에 회원 번호가 필요할 때요.
    // [받는 것] session = 로그인한 손님의 번호표
    // [돌려주는 것] 회원 번호 (예: 7)
        // 1단계. /api/auth/me(지금 로그인한 사람이 누구인지 묻는 주소)로 GET 요청을 보내요.
        // .session(session) 이 번호표를 붙여 보내는 부분이고, 응답 내용을 글자(JSON)로 받아요.
        // (문법) 점(.)으로 이어 쓴 것은 앞의 결과에 이어서 일을 시키는 거예요. perform = 요청 보내기,
        // andReturn = 결과 받기, getResponse = 응답 꺼내기, getContentAsString = 글자로 읽기예요.
    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        // 2단계. 응답 글자에서 "$.id"(맨 위 칸 id)의 값을 꺼내요. 숫자 종류가 경우마다 달라서
        // Number 로 받은 뒤 longValue() 로 긴 정수로 바꿔요.
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // addNotification: 알림 하나를 장부에 바로 넣기
    // ------------------------------------------------------------------------------
    // [하는 일] 알림 줄을 DB에 바로 넣는다 (알림 작업을 거치지 않고 목록만 확인하려고).
    // 알림은 보통 서버가 일정 시작 시각을 보고 스스로 만들어요(ReminderService). 여기서는 그 과정을
    // 건너뛰고 목록만 확인하려고, 테스트가 장부에 직접 카드를 적어 넣어요.
    // [받는 것] userId = 알림 주인의 회원 번호, message = 알림 문장
    // [돌려주는 것] 장부가 새로 붙여 준 알림 번호
        // Notification 카드를 새로 만들어요. 네 칸은 순서대로 회원 번호, 일정 번호(여기서는 null = 비어
        // 있음), 문장, 만든 시각이에요. 시각은 늘 2026-12-09 13:50 으로 같아서 화면에는 "2026-12-09 13:50"
        // 으로 보여요. save 로 장부에 적고, getId 로 붙은 번호를 받아요.
    // 알림 줄을 DB에 바로 넣는다 (알림 작업을 거치지 않고 목록만 확인하려고)
    private long addNotification(long userId, String message) {
        return notificationRepository.save(new Notification(userId, null, message, LocalDateTime.of(2026, 12, 9, 13, 50)))
                .getId();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 내 알림만 보인다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 알림 목록은 내 것만 보여 주고, 새것부터 보여 줘요. 안 읽은 수(unreadCount)도 내 것만 세요.
    // [왜 이 테스트가 있나요] 회원 번호를 가리는 조건이 빠지면 남의 알림이 내 종 버튼에 보이는 큰 실수가 생겨요.
    // [따라가 보기]
    // 1) 손님 둘(나, 남)을 만들고 내 알림 2개, 남의 알림 1개를 장부에 넣어요.
    // 2) 내 번호표로 목록을 요청하면 안 읽은 수 2, 목록 2개가 와야 해요.
    // 3) 남의 번호표로 요청하면 남의 알림 1개만 보여야 해요.
    @Test
    void seesOnlyMyOwnNotifications() throws Exception {
        // 준비. 가입하고 로그인하고 설문까지 마친 가짜 손님 둘을 만들어요. TestAccounts.surveyed 가
        // 그 일을 해 줘요(이메일, 닉네임, 상황, 사용 방식을 넘겨요). 설문은 로그인 뒤 한 번 거치는 단계예요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "noti-me@example.com", "나", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "noti-other@example.com", "남", "STUDENT", "SOLO");
        // 각 손님의 회원 번호를 알아내고, 위의 도우미로 알림을 장부에 넣어요. 나에게 2개, 남에게 1개예요.
        long myId = userIdOf(me);
        long otherId = userIdOf(other);
        addNotification(myId, "첫 번째");
        addNotification(myId, "두 번째");
        addNotification(otherId, "남의 알림");

        // 실행과 확인. 내 번호표로 GET /api/notifications 요청을 보내고 결과를 .andExpect 로 확인해요.
        // andExpect 는 "결과가 이래야 한다"는 줄이고, 다르면 테스트가 실패(빨간색)해요.
        // - status().isOk(): 응답 번호가 200(잘 됐어요)이어야 해요.
        // - jsonPath("$.unreadCount").value(2): 안 읽은 수 칸이 2여야 해요.
        // - $.items.length(): 목록의 개수예요. 내 알림 2개만 와야 해요.
        mvc.perform(get("/api/notifications").session(me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(2))
                .andExpect(jsonPath("$.items.length()").value(2))
                // 목록은 새것부터 와요. 나중에 넣은 "두 번째"가 맨 앞(0번)이에요.
                // 새것부터
                // 맨 앞 알림의 만든 시각은 "연-월-일 시:분" 글자로, 읽음 칸(read)은 false(아직 안 읽음)로 와요.
                // 위의 addNotification 이 시각을 2026-12-09 13:50 으로 넣어 뒀고, 화면 양식(NotificationResponses)이
                // 그것을 이 모양의 글자로 바꿔요.
                .andExpect(jsonPath("$.items[0].message").value("두 번째"))
                .andExpect(jsonPath("$.items[0].createdAt").value("2026-12-09 13:50"))
                .andExpect(jsonPath("$.items[0].read").value(false));

        // 같은 방식으로 남의 번호표로 요청해요. 남에게는 안 읽은 알림 1개, 그 문장은 "남의 알림"이어야 해요.
        mvc.perform(get("/api/notifications").session(other))
                .andExpect(jsonPath("$.unreadCount").value(1))
                .andExpect(jsonPath("$.items[0].message").value("남의 알림"));
    }

    // ------------------------------------------------------------------------------
    // read: 읽음 요청을 보내는 도우미
    // ------------------------------------------------------------------------------
    // [하는 일] POST /api/notifications/read 요청을 만들어서 보내고, 결과를 돌려줘요.
    // 아래 테스트들이 같은 요청을 여러 번 보내서 한 줄로 줄이려고 따로 뺐어요.
    // [받는 것] session = 손님의 번호표, body = 요청에 실을 JSON 글자 (예: {"ids":[12,11]})
    // [돌려주는 것] 결과 확인을 이어서 할 수 있는 ResultActions 예요.
        // POST 요청에는 세 가지를 붙여요. 번호표(session), "우리 화면이 보낸 요청" 표시(header, 이 표시가
        // 없으면 서버가 403 으로 막아요), 그리고 "내용은 JSON 글자예요"라는 설명(contentType)과 내용(content)이에요.
    private org.springframework.test.web.servlet.ResultActions read(MockHttpSession session, String body)
            throws Exception {
        return mvc.perform(post("/api/notifications/read").session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 읽음은 화면이 보여 준 내 알림만 바꾼다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 읽음 요청은 요청에 적힌 번호의 알림만 읽음으로 바꿔요. 남의 알림 번호가 섞여 있어도
    // 남의 것은 바뀌지 않아요. 번호가 없거나 비었거나 이상한 값이면 400 이에요.
    // [왜 이 테스트가 있나요] 이 약속이 깨지면 화면이 보지 못한 알림까지 읽음이 되거나, 남의 알림을
    // 읽음으로 바꿀 수 있어요.
    // [따라가 보기]
    // 1) 내 알림 2개(먼저 온 것, 화면이 목록을 받은 뒤에 온 것)와 남의 알림 1개를 넣어요.
    // 2) 화면이 "먼저 온 알림"만 보여 줬다고 치고, 그 번호와 남의 알림 번호를 함께 보내요.
    // 3) 내 안 읽은 수가 1이 되고, 남의 알림은 그대로 안 읽음이어야 해요.
    // 4) 번호를 빼거나 비우거나 이상한 값을 보내면 400 이 와야 해요.
    @Test
    void readMarksOnlyTheShownOnesAndOnlyMine() throws Exception {
        // 준비. 손님 둘과 알림을 만들어요. first 는 먼저 온 알림의 번호, othersId 는 남의 알림 번호예요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "noti-read@example.com", "읽기", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "noti-read2@example.com", "남2", "STUDENT", "SOLO");
        long myId = userIdOf(me);
        // 내 알림 2개와 남의 알림 1개를 장부에 넣어요. 번호를 돌려받아 두는 이유는 아래 요청에 쓰려고요.
        long first = addNotification(myId, "먼저 온 알림");
        addNotification(myId, "화면이 목록을 받은 뒤에 온 알림");
        long othersId = addNotification(userIdOf(other), "남의 알림");

        // 실행. 화면이 first 만 보여 줬다면 그것만 읽음이 된다. 남의 알림 번호를 섞어 보내도 남의 것은
        // 바뀌지 않는다. 그래서 요청에 first 와 남의 번호를 같이 실어 보내요. 글자 "{"ids":[1,2]}" 꼴을
        // 만들려고 문자열과 번호를 + 로 이어 붙였어요. 문자열 안의 따옴표 앞에 붙은 빗금은 "이 따옴표는
        // 글자 그대로"라는 뜻이에요.
        // 화면이 first 만 보여 줬다면 그것만 읽음이 된다. 남의 알림 번호를 섞어 보내도 남의 것은 바뀌지 않는다
        read(me, "{\"ids\":[" + first + "," + othersId + "]}")
                // 확인. 읽음으로 바꾼 뒤의 목록이 바로 돌아와요(200). 안 읽은 알림은 이제 1개예요.
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1))
                // 안 읽은 것이 먼저 나온다. 그래서 0번은 아직 안 읽은 두 번째 알림이고, 1번(읽은 것)은 read 가 true 예요.
                // 안 읽은 것이 먼저 나온다
                .andExpect(jsonPath("$.items[0].message").value("화면이 목록을 받은 뒤에 온 알림"))
                .andExpect(jsonPath("$.items[0].read").value(false))
                .andExpect(jsonPath("$.items[1].read").value(true));
        // 남의 쪽도 확인해요. 내가 보낸 번호 때문에 남의 안 읽은 수가 줄었다면 약속이 깨진 거예요. 그대로 1이어야 해요.
        mvc.perform(get("/api/notifications").session(other))
                .andExpect(jsonPath("$.unreadCount").value(1));

        // 번호 없이, 빈 목록, 이상한 값은 400. 서버는 아래 네 경우를 모두 "잘못 보냈어요"로 돌려보내요.
        // - 요청 내용이 아예 없을 때
        // - 번호 목록이 비었을 때([])
        // - 목록 안에 null(비어 있음)이 섞였을 때
        // - 목록 자리에 숫자 대신 글자("모두")가 왔을 때
        // 번호 없이, 빈 목록, 이상한 값은 400
        mvc.perform(post("/api/notifications/read").session(me).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        // 나머지 세 경우는 위의 read 도우미로 보내요. 번호 목록이 비었을 때, null 이 섞였을 때, 글자가 왔을 때예요.
        read(me, "{\"ids\":[]}").andExpect(status().isBadRequest());
        read(me, "{\"ids\":[null]}").andExpect(status().isBadRequest());
        read(me, "{\"ids\":\"모두\"}").andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 안 읽은 알림이 30개를 넘어도 두 번 열면 다 읽는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 목록은 30개까지만 보여 주고, 읽음 요청은 보여 준 것만 바꿔요. 못 본 알림은 다음에
    // 목록을 열 때 맨 위에 나와요.
    // [왜 이 테스트가 있나요] Codex 19번: 안 읽은 알림이 30개를 넘을 때 목록(최근 30개)을 열면, 목록에 없어서
    // 보지 못한 알림까지 읽음이 됐다. 이제는 보여 준 것만 읽음이 되고, 남은 안 읽은 알림은 다음에 목록을
    // 열 때 맨 위에 나온다. 이 테스트가 그 실수가 다시 생기지 않게 지켜요.
    // [따라가 보기]
    // 1) 알림 35개를 넣어요. 첫 요청에서는 안 읽은 수 35, 목록은 30개, 맨 앞은 "알림 35"예요.
    // 2) 보인 30개만 읽음으로 보내요. 안 읽은 수는 5가 돼요.
    // 3) 다시 열면 못 본 5개("알림 5" ~ "알림 1")가 맨 위에 와요.
    // 4) 그 5개까지 읽음으로 보내면 안 읽은 수는 0이에요.
    // Codex 19번: 안 읽은 알림이 30개를 넘을 때 목록(최근 30개)을 열면, 목록에 없어서 보지 못한 알림까지 읽음이 됐다.
    // 이제는 보여 준 것만 읽음이 되고, 남은 안 읽은 알림은 다음에 목록을 열 때 맨 위에 나온다
    @Test
    void moreThanThirtyUnreadAreReadOverTwoOpenings() throws Exception {
        // 준비. 손님 한 명을 만들고 "알림 1" 부터 "알림 35" 까지 35개를 장부에 넣어요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "noti-many@example.com", "많음", "STUDENT", "SOLO");
        long myId = userIdOf(me);
        // (문법) for 는 같은 일을 여러 번 되풀이하는 문장이에요. i 가 1 부터 35 까지 하나씩 늘며 아래 줄이 35번 돌아요.
        for (int i = 1; i <= 35; i++) {
            addNotification(myId, "알림 " + i);
        }

        // 1단계. 처음 목록을 열어요. 안 읽은 수는 35인데 목록에는 30개만 와요. 맨 앞은 가장 새것인 "알림 35"예요.
        // andReturn 으로 응답을 받아 두는 것은, 아래에서 어떤 알림이 보였는지(번호들) 꺼내 쓰려고요.
        String first = mvc.perform(get("/api/notifications").session(me))
                .andExpect(jsonPath("$.unreadCount").value(35))
                .andExpect(jsonPath("$.items.length()").value(30))
                .andExpect(jsonPath("$.items[0].message").value("알림 35"))
                .andReturn().getResponse().getContentAsString();
        // 2단계. 응답에서 보인 알림들의 번호(id)를 모두 꺼내요. "$.items[*].id" 의 [*] 는 "목록의 모든 칸"이에요.
        // (문법) List<Number> 는 숫자들의 목록이에요. 이 목록을 글자로 이어 붙이면 [36, 35, ...] 꼴이라서
        // 그대로 JSON 번호 목록으로 쓸 수 있어요.
        List<Number> shown = JsonPath.read(first, "$.items[*].id");
        read(me, "{\"ids\":" + shown + "}")
                // 안 읽은 수는 5로 줄어요. 보이지 않던 5개는 그대로 안 읽음이기 때문이에요.
                .andExpect(jsonPath("$.unreadCount").value(5))
                // 다음에 열면 못 본 5개가 맨 위에 와요. 4번 칸(5번째)까지가 안 읽은 것이고 5번 칸부터는 읽은 것이에요.
                // 다음에 열면 못 본 5개가 맨 위에
                .andExpect(jsonPath("$.items[0].message").value("알림 5"))
                .andExpect(jsonPath("$.items[4].message").value("알림 1"))
                .andExpect(jsonPath("$.items[4].read").value(false))
                .andExpect(jsonPath("$.items[5].read").value(true));

        // 3단계. 다시 목록을 열어요. 이번에는 "$.items[?(@.read == false)].id" 로 안 읽은 알림의 번호만
        // 골라요. (?( ) 안은 "읽음 칸이 false 인 것만"이라는 걸러내기 조건이에요.)
        String second = mvc.perform(get("/api/notifications").session(me)).andReturn().getResponse()
                .getContentAsString();
        List<Number> unreadShown = JsonPath.read(second, "$.items[?(@.read == false)].id");
        // 4단계. 그 번호들을 읽음으로 보내면 안 읽은 수가 0이 돼요. 35개가 모두 읽혔다는 뜻이에요.
        read(me, "{\"ids\":" + unreadShown + "}")
                .andExpect(jsonPath("$.unreadCount").value(0));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 로그인과 표시가 있어야 한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 로그인하지 않으면 알림 목록을 볼 수 없어요(401). 로그인했어도 읽음 요청에
    // "우리 화면이 보낸 요청" 표시(X-Requested-With)가 없으면 막혀요(403).
    // [왜 이 테스트가 있나요] 문지기(인터셉터)가 빠지면 아무나 알림을 보거나, 다른 사이트가 몰래
    // 읽음 요청을 보낼 수 있어요.
    // [따라가 보기]
    // 1) 번호표 없이 목록을 요청하면 401(로그인이 필요해요)이에요.
    // 2) 로그인한 손님이 표시 없이 읽음 요청을 보내면 403(허용되지 않는 요청이에요)이에요.
    @Test
    void needsLoginAndHeader() throws Exception {
        // 번호표(.session)를 붙이지 않고 요청하면 로그인하지 않은 손님이에요. 그래서 401 이 와야 해요.
        mvc.perform(get("/api/notifications"))
                .andExpect(status().isUnauthorized());

        // 로그인한 손님을 만들어요. 읽음 요청에 번호표는 붙이지만 header(표시)는 일부러 붙이지 않았어요.
        // 그래서 서버는 403 으로 돌려보내야 해요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "noti-guard@example.com", "문지기", "STUDENT", "SOLO");
        mvc.perform(post("/api/notifications/read").session(me).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[1]}"))
                .andExpect(status().isForbidden());
    }

}

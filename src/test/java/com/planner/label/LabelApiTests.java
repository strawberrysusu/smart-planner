// ====================================================================================
// 이 파일 한눈에 보기: LabelApiTests.java
// ====================================================================================
// [한마디로]
// 설정 화면의 "라벨 관리"(라벨 만들기, 고치기, 지우기, 순서 바꾸기)가 약속대로 움직이는지
// 확인하는 테스트예요. 라벨은 달력 날짜 칸에 붙이는 "수업", "과제" 같은 이름표예요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 라벨을 만들고, 이름과 색을 바꾸고, 지울 수 있어요. 지우면 날짜에 붙은 것도 같이 빠져요.
// - 이름이 비었거나 너무 길거나 색이 이상하면 400 으로 거절해요.
// - 같은 이름(대소문자만 다른 것도 같은 것)은 안 돼요.
// - 라벨은 한 사람에게 20개까지예요.
// - 남의 라벨은 고치거나 지울 수 없어요.
// - 순서를 바꿀 수 있고, 빠지거나 겹친 순서 목록은 거절해요.
// - 버튼을 동시에 눌러도 "20개까지"와 "같은 이름 금지"가 깨지지 않아요.
// - 헤더(요청에 붙이는 확인 표시)가 없으면 바꾸는 요청이 막혀요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 테스트 → LabelController(요청을 받는 직원) → LabelService(규칙을 지키는 주방)
// 로그인한 회원을 만드는 일은 src/test/java 의 support/TestAccounts 가 해 줘요.
//
// [이 파일에 나오는 낯선 말]
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"name":"수업"} 처럼 이름과 값을 짝지어 적어요.
// - 409: 이미 있는 것과 부딪혔다는 뜻의 응답 번호예요.
// - 스레드: 한 프로그램 안에서 동시에 일하는 일꾼이에요. 동시에 누르는 상황을 흉내 낼 때 써요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================
// 이 파일은 src/test/java 의 com.planner.label 폴더에 있어요. 라벨 기능의 테스트를 모아 둔 곳이에요.
package com.planner.label;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - static import(맨 위 줄들): 앞의 클래스 이름 없이 get(...), status() 처럼 바로 쓰게 해 줘요.
// - HEADER: 바꾸는 요청에 붙여야 하는 머리글 이름(X-Requested-With)이에요.
// - JsonPath: JSON 글자에서 원하는 값만 뽑아 주는 도구예요.
// - CountDownLatch, ExecutorService: 여러 일꾼을 같은 순간에 출발시키는 자바 기본 도구예요.
import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

// 아래 세 이름표는 "테스트할 때 스프링을 통째로 켜고, 가짜 요청 도구를 준비하고,
// 진짜 DB 대신 임시 DB(H2)를 쓰라"는 뜻이에요. 그래서 진짜 데이터는 건드리지 않아요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class LabelApiTests {

    // 가짜 요청을 보내는 도구예요. @Autowired 는 "스프링이 만들어 둔 것을 여기에 넣어 달라"는 표시예요.
    @Autowired
    private MockMvc mvc;

    // 동시에 누르는 테스트(doubleClicksDoNotBreakTheRules)에서 주방(서비스)을 직접 부르려고 받아 둬요.
    @Autowired
    private LabelService labelService;

    // 라벨 표(labels)에서 개수를 세고 줄을 꺼내 보려고 받아 둬요. 결과를 눈으로 확인하는 용도예요.
    @Autowired
    private LabelRepository labelRepository;

    // ------------------------------------------------------------------------------
    // send: 바꾸는 요청을 보내는 도우미
    // ------------------------------------------------------------------------------
    // [하는 일] 헤더와 JSON 내용을 붙여서 요청 한 건을 보내고, 응답을 확인할 수 있게 돌려줘요.
    // [언제 불리나요] 아래 테스트들이 만들기, 고치기, 순서 바꾸기를 보낼 때마다 불러요.
    // [받는 것] request = 요청의 종류와 주소 / session = 로그인한 회원 / body = JSON 글자
    // [돌려주는 것] ResultActions. 뒤에 .andExpect(...) 를 이어 붙여서 결과를 확인해요.
    private ResultActions sendLabel(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            MockHttpSession session, String body) throws Exception {
        return send(request.headers(settingsHeaders(mvc, session)), session, body);
    }

    private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            MockHttpSession session, String body) throws Exception {
        // 요청에 세션(로그인 번호표)과 X-Requested-With 머리글("fetch")과 JSON 내용을 붙여서 보내요.
        // 이 머리글이 없으면 서버 문지기(CsrfHeaderInterceptor)가 바꾸는 요청을 403 으로 막아요.
        return mvc.perform(request.session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // create: 라벨 만들기 요청(POST /api/labels)을 이름과 색으로 보내는 도우미예요.
    private ResultActions create(MockHttpSession session, String name, String color) throws Exception {
        // 이름과 색을 {"name":"...","color":"..."} 모양의 JSON 글자로 이어 붙여서 send 로 보내요.
        return sendLabel(post("/api/labels"), session, "{\"name\":\"" + name + "\",\"color\":\"" + color + "\"}");
    }

    // labelIds: 이 회원의 라벨 번호들을 지금 순서대로 알아내는 도우미예요.
    // 설정 화면이 쓰는 주소(GET /api/settings)로 물어보고, 응답에서 번호만 뽑아요.
    private List<Number> labelIds(MockHttpSession session) throws Exception {
        // 응답 내용을 글자 그대로 꺼내요.
        String body = mvc.perform(get("/api/settings").session(session).headers(settingsHeaders(mvc, session))).andReturn().getResponse().getContentAsString();
        // "$.labels[*].id" 는 "labels 목록에 들어 있는 모든 줄의 id"라는 뜻이에요. 그 번호들을 돌려줘요.
        return JsonPath.read(body, "$.labels[*].id");
    }

    // userIdOf: 로그인한 회원의 번호를 알아내는 도우미예요. 서비스를 직접 부르는 테스트에서 써요.
    private long userIdOf(MockHttpSession session) throws Exception {
        // /api/auth/me 는 "지금 로그인한 사람이 누구인지" 알려 주는 주소예요. 응답에서 id 를 뽑아요.
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 라벨을 만들고, 바꾸고, 지울 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 만든 라벨은 목록 맨 끝에 붙고(앞뒤 공백은 잘려요), 이름과 색을 바꿀 수 있어요.
    //   지우면 그 라벨이 붙어 있던 날짜에서도 빠지고, 다른 라벨이 붙은 날짜는 그대로예요.
    // [왜 이 테스트가 있나요] 지울 때 날짜에 붙은 흔적이 남거나, 엉뚱한 날짜가 지워지는 실수를 놓치지 않으려고요.
    // [따라가 보기]
    //   1) 회원을 만들면 기본 라벨 6개가 있어요. "야근"을 만들면 7번째(번호 6)에 붙어요.
    //   2) 이름을 "야간 근무", 색을 teal 로 고쳐요. 화면이 본 이전 이름과 색도 같이 보내요.
    //   3) 이 라벨을 날짜 두 곳, 다른 라벨을 날짜 한 곳에 붙여요.
    //   4) 이 라벨을 지우면 라벨은 6개로 줄고, 날짜는 다른 라벨을 붙인 한 곳만 남아요.
    @Test
    void createChangeAndDeleteALabel() throws Exception {
        // 준비. 설문을 마친 회원을 만들고 로그인해요. 교대 근무자(SHIFT_WORKER)는 기본 라벨이 6개예요.
        // me 는 그 회원의 세션(로그인 번호표)이에요. 이후 모든 요청에 이것을 붙여서 "나"로 행동해요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "lab-crud@example.com", "라벨", "SHIFT_WORKER", "SOLO");

        // 실행과 확인 1. 앞뒤에 공백이 붙은 "  야근  " 으로 만들어요.
        // andExpect(...) 는 "결과가 이래야 한다"고 확인하는 줄이에요. 다르면 테스트가 실패해요.
        // status().isCreated() 는 201(새로 만들었어요)이에요.
        // jsonPath("$.labels[6].name") 은 응답 JSON 의 labels 목록 7번째 칸(0부터 세요)의 name 이에요.
        // 공백이 잘려서 "야근" 이 되고, 한 사람이 가질 수 있는 최대 개수(limit)는 20이에요.
        String created = create(me, "  야근  ", "orange")
                .andExpect(status().isCreated())
                // 라벨이 6개에서 7개로 늘었고, 새 라벨은 맨 끝(번호 6)에 공백 없는 이름으로 붙었어요.
                .andExpect(jsonPath("$.labels.length()").value(7))
                .andExpect(jsonPath("$.labels[6].name").value("야근"))
                // 색과 최대 개수(limit)도 약속한 값이에요.
                .andExpect(jsonPath("$.labels[6].color").value("orange"))
                .andExpect(jsonPath("$.limit").value(20))
                .andReturn().getResponse().getContentAsString();
        // 방금 만든 라벨의 번호(id)를 응답에서 뽑아 둬요. 뒤에서 이 번호로 고치고 지워요.
        long id = ((Number) JsonPath.read(created, "$.labels[6].id")).longValue();

        // 실행과 확인 2. 이름과 색을 고쳐요. previousName, previousColor 는 "화면이 본 이전 값"이에요.
        // 서버가 이것을 지금 값과 비교해서, 다른 창에서 바뀐 것을 모르고 덮어쓰는 일을 막아요.
        sendLabel(put("/api/labels/" + id), me,
                "{\"name\":\"야간 근무\",\"color\":\"teal\",\"previousName\":\"야근\",\"previousColor\":\"orange\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.labels[6].name").value("야간 근무"))
                .andExpect(jsonPath("$.labels[6].color").value("teal"));

        // 준비. 이 라벨을 날짜 두 곳에 붙인 뒤 지우면, 날짜에서도 빠지는지 보려고 먼저 붙여 둬요.
        // (문법) for (String date : 목록) 은 목록의 글자를 하나씩 date 에 담아 가며 되풀이해요.
        // previousLabelId 가 0 이면 "그 날짜에 원래 붙은 라벨이 없었다"는 뜻이에요.
        for (String date : new String[] { "2026-12-09", "2026-12-10" }) {
            send(put("/api/day-labels/" + date), me, "{\"labelId\":" + id + ",\"previousLabelId\":0}")
                    .andExpect(status().isOk());
        }
        // 첫 번째 라벨(번호 otherLabel)은 지우지 않을 다른 라벨이에요. 이것을 12월 11일에 붙여요.
        long otherLabel = labelIds(me).get(0).longValue();
        send(put("/api/day-labels/2026-12-11"), me, "{\"labelId\":" + otherLabel + ",\"previousLabelId\":0}")
                .andExpect(status().isOk());
        // 확인 3. 설정 화면의 "날짜 N개"(dayCount)가 맞는지 봐요. 지울 라벨은 2곳, 다른 라벨은 1곳이에요.
        mvc.perform(get("/api/settings").session(me).headers(settingsHeaders(mvc, me)))
                .andExpect(jsonPath("$.labels[6].dayCount").value(2))
                .andExpect(jsonPath("$.labels[0].dayCount").value(1));

        // 실행과 확인 4. 지워요. param("dayCount", "2") 는 "화면이 본 날짜 수는 2곳"이라고 알리는 거예요.
        // 서버가 다시 세어서 2곳이 맞으면 지워요. 라벨은 7개에서 6개로 줄어요.
        mvc.perform(delete("/api/labels/" + id).param("dayCount", "2").session(me).headers(settingsHeaders(mvc, me)).header(HEADER, "fetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.labels.length()").value(6));
        // 확인 5. 12월 달력을 보면 날짜에 붙은 라벨은 12월 11일 하나만 남아 있어야 해요.
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(me))
                .andExpect(jsonPath("$.dayLabels.length()").value(1))
                .andExpect(jsonPath("$.dayLabels[0].date").value("2026-12-11"));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 잘못된 이름과 색은 400 으로 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이름이 비었거나(공백만, 아예 없음) 10자를 넘으면, 허용하지 않는 색이거나 색이 없으면
    //   400(보낸 내용이 잘못됐어요)과 이유를 적은 문장으로 거절해요.
    // [왜 이 테스트가 있나요] 이상한 이름이나 색이 저장돼서 화면이 깨지는 일을 막는 검사가 빠지는 실수를 잡으려고요.
    // [따라가 보기] 잘못된 주문서 5장을 차례로 보내고, 매번 400 과 정해 둔 문장이 오는지 봐요.
    @Test
    void rejectsBadNamesAndColors() throws Exception {
        // 준비. 학생(STUDENT) 회원을 만들어요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "lab-bad@example.com", "검사", "STUDENT", "SOLO");
        // 거절돼야 하는 요청 내용(첫 칸)과, 돌아와야 하는 문장(둘째 칸)을 짝지어 적어 둔 표예요.
        // 위에서부터 차례로 "공백만 있는 이름", "이름 없음", "11글자 이름", "없는 색(red)", "색 없음"이에요.
        String[][] cases = {
                { "{\"name\":\"   \",\"color\":\"blue\"}", "라벨 이름을 입력해 주세요." },
                { "{\"color\":\"blue\"}", "라벨 이름을 입력해 주세요." },
                // 11글자 이름이에요. "가".repeat(11) 은 "가"를 11번 이어 붙인 글자예요.
                { "{\"name\":\"" + "가".repeat(11) + "\",\"color\":\"blue\"}", "라벨 이름은 10자 이하여야 합니다." },
                // 아래 둘은 색이 문제예요. 허용된 색 목록에 red 는 없고, 색을 아예 안 보낸 것도 거절이에요.
                { "{\"name\":\"새 라벨\",\"color\":\"red\"}", "색을 다시 골라 주세요." },
                { "{\"name\":\"새 라벨\"}", "색을 다시 골라 주세요." },
        };
        // 표의 줄마다 요청을 보내고, 400 과 그 줄에 적어 둔 문장(c[1])이 돌아오는지 확인해요.
        for (String[] c : cases) {
            sendLabel(post("/api/labels"), me, c[0])
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(c[1]));
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 이름은 서로 달라야 한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이미 있는 이름으로 만들거나 바꾸면 409 로 거절해요. 대소문자만 다른 이름도 같은
    //   것으로 봐요. 다만 자기 이름은 그대로 두고 색만 바꾸는 것은 허용해요.
    // [왜 이 테스트가 있나요] 같은 이름의 라벨이 둘이 생겨 화면에서 구분이 안 되는 실수를 잡으려고요.
    // [따라가 보기] 학생의 기본 라벨(수업, 과제 ...)에서 시작해서 겹치는 이름을 차례로 시도해요.
    @Test
    void namesMustBeDifferent() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lab-same@example.com", "이름", "STUDENT", "SOLO");
        // 이 회원의 라벨 번호들이에요. 0번째는 "수업", 1번째는 "과제"예요.
        List<Number> ids = labelIds(me);

        // 이미 있는 "수업"을 또 만들면 409(이미 있는 것과 부딪혔다는 뜻의 응답 번호)예요.
        create(me, "수업", "blue")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 같은 이름의 라벨이 있습니다."));
        // "Gym" 은 처음이라 만들어져요(201). 대소문자만 다른 "gym" 은 같은 이름으로 봐서 409 예요.
        create(me, "Gym", "green").andExpect(status().isCreated());
        create(me, "gym", "green").andExpect(status().isConflict());
        // "과제"(두 번째 라벨)의 이름을 "수업"으로 바꾸려고 하면 이미 있는 이름과 겹쳐서 409 예요.
        sendLabel(put("/api/labels/" + ids.get(1)), me,
                "{\"name\":\"수업\",\"color\":\"purple\",\"previousName\":\"과제\",\"previousColor\":\"purple\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 같은 이름의 라벨이 있습니다."));
        // "수업"의 이름은 그대로 두고 색만 gray 로 바꾸는 것은 되어야 해요(200). 자기 자신과는 겹치지 않아요.
        sendLabel(put("/api/labels/" + ids.get(0)), me,
                "{\"name\":\"수업\",\"color\":\"gray\",\"previousName\":\"수업\",\"previousColor\":\"blue\"}")
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 라벨은 20개까지만 만들 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 한 사람의 라벨이 20개가 되면 21번째는 409 와 "라벨은 20개까지 만들 수 있습니다."
    //   문장으로 거절해요.
    // [왜 이 테스트가 있나요] 라벨이 끝없이 늘어나는 것을 막는 개수 검사가 빠지는 실수를 잡으려고요.
    // [따라가 보기] 기본 5개 + 15개 = 20개를 채운 뒤 하나 더 만들어 봐요.
    @Test
    void atMostTwentyLabels() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lab-max@example.com", "최대", "STUDENT", "SOLO");
        // 학생의 기본 라벨 5개에 15개를 더하면 20개가 돼요. 이름이 겹치지 않게 "라벨1" ~ "라벨15"로 만들어요.
        for (int i = 1; i <= 15; i++) {
            create(me, "라벨" + i, "gray").andExpect(status().isCreated());
        }
        // 21번째는 거절돼야 해요.
        create(me, "스물한번째", "gray")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("라벨은 20개까지 만들 수 있습니다."));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 남의 라벨은 고치거나 지우거나 순서를 바꿀 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 다른 회원의 라벨 번호로 고치기와 지우기를 하면 404(그런 것이 없어요)가 와요.
    //   남의 번호가 든 순서 바꾸기는 409 예요. 어느 경우든 주인의 라벨은 그대로 남아요.
    // [왜 이 테스트가 있나요] 번호만 알면 남의 라벨을 건드릴 수 있는 구멍이 생기는 실수를 잡으려고요.
    // [따라가 보기]
    //   1) 주인(owner)과 다른 사람(other) 두 명을 만들어요.
    //   2) 다른 사람이 주인의 라벨 번호로 고치기, 지우기, 순서 바꾸기를 해요.
    //   3) 모두 막히고, 주인의 라벨 목록은 처음 그대로예요.
    @Test
    void cannotTouchSomeoneElsesLabels() throws Exception {
        // 준비. 서로 다른 두 회원이에요. 각자 자기 세션(번호표)을 가져요.
        MockHttpSession owner = TestAccounts.surveyed(mvc, "lab-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "lab-other@example.com", "남", "STUDENT", "SOLO");
        // 주인의 라벨 번호들과, 그중 첫 번째("수업") 번호예요.
        List<Number> ownersIds = labelIds(owner);
        long ownersLabel = ownersIds.get(0).longValue();

        // 다른 사람(other)이 주인의 "수업" 라벨을 고치려 하면 404 예요. 남의 것은 "없는 것"처럼 답해요.
        sendLabel(put("/api/labels/" + ownersLabel), other,
                "{\"name\":\"뺏기\",\"color\":\"gray\",\"previousName\":\"수업\",\"previousColor\":\"blue\"}")
                .andExpect(status().isNotFound());
        // 지우기도 404 예요.
        mvc.perform(delete("/api/labels/" + ownersLabel).param("dayCount", "0").session(other).headers(settingsHeaders(mvc, other)).header(HEADER, "fetch"))
                .andExpect(status().isNotFound());
        // 순서 바꾸기도 막혀요. 화면이 본 순서(previousIds)는 자기 것을 맞게 보내도, 새 순서(ids)에
        // 남의 번호가 들어 있어서 409 예요.
        sendLabel(put("/api/labels/order"), other, "{\"ids\":" + ownersIds + ",\"previousIds\":" + labelIds(other) + "}")
                .andExpect(status().isConflict());

        // 마지막으로 주인의 목록을 보면 라벨 5개와 첫 이름 "수업"이 그대로여야 해요.
        mvc.perform(get("/api/settings").session(owner).headers(settingsHeaders(mvc, owner)))
                .andExpect(jsonPath("$.labels.length()").value(5))
                .andExpect(jsonPath("$.labels[0].name").value("수업"));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 라벨 순서를 바꿀 수 있고, 이상한 순서 목록은 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 라벨 번호를 새 순서로 보내면 그 순서로 바뀌고 캘린더에서도 같은 순서예요.
    //   빠졌거나 겹쳤거나 아무것도 안 보낸 목록은 409 로 거절해요.
    // [왜 이 테스트가 있나요] 순서가 저장은 되는데 달력에 반영되지 않거나, 엉터리 목록이 통과하는 실수를 잡으려고요.
    // [따라가 보기]
    //   1) 지금 순서(ids)를 뒤집어서(reversed) 보내요. 첫 줄이 "휴일", 마지막 줄이 "수업"이 돼요.
    //   2) 4개만 보낸 목록, 같은 번호가 두 번 든 목록, 빈 내용은 모두 409 예요.
    @Test
    void reorderLabels() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lab-order@example.com", "순서", "STUDENT", "SOLO");
        // 지금 순서의 번호 목록과, 그것을 거꾸로 뒤집은 목록이에요.
        // new ArrayList<>(ids) 는 목록을 복사해요. 복사본만 뒤집어서 원래 목록은 그대로 둬요.
        List<Number> ids = labelIds(me);
        List<Number> reversed = new ArrayList<>(ids);
        java.util.Collections.reverse(reversed);

        // 뒤집은 순서로 바꿔 달라고 보내요. previousIds 는 화면이 본 지금 순서예요. 맞으면 200 이에요.
        sendLabel(put("/api/labels/order"), me, "{\"ids\":" + reversed + ",\"previousIds\":" + ids + "}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.labels[0].name").value("휴일"))
                .andExpect(jsonPath("$.labels[4].name").value("수업"));
        // 캘린더 화면이 쓰는 목록에서도 같은 순서(첫 줄이 "휴일")로 나와야 해요.
        mvc.perform(get("/api/calendar").param("month", "2026-12").session(me))
                .andExpect(jsonPath("$.labels[0].name").value("휴일"));

        // 거절돼야 하는 경우 세 가지예요. 이제 지금 순서는 reversed 이므로 previousIds 에 그것을 보내요.
        // 그래야 "화면이 본 순서가 틀려서" 막히는 게 아니라 "새 순서 목록이 이상해서" 막히는 것을 확인해요.
        // 1) 5개 중 4개만 보냈어요(빠졌어요).
        sendLabel(put("/api/labels/order"), me, "{\"ids\":" + ids.subList(0, 4) + ",\"previousIds\":" + reversed + "}")
                .andExpect(status().isConflict());
        // 2) 같은 번호가 두 번 든 목록이에요. 개수는 5개로 맞아도 겹쳐서 거절해요.
        List<Number> doubled = new ArrayList<>(ids.subList(0, 4));
        doubled.add(ids.get(0));
        sendLabel(put("/api/labels/order"), me, "{\"ids\":" + doubled + ",\"previousIds\":" + reversed + "}")
                .andExpect(status().isConflict());
        // 3) 아무 내용도 안 보냈어요({}).
        sendLabel(put("/api/labels/order"), me, "{}")
                .andExpect(status().isConflict());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 버튼을 거의 동시에 눌러도 규칙이 깨지지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 이름이 다른 라벨 4개를 동시에 만들어도 20개를 넘지 않고, 같은 이름을 동시에 두 번
    //   만들어도 하나만 생겨요.
    // [왜 이 테스트가 있나요] 서비스가 회원 줄을 잠그고 일하는 덕분에 두 요청이 "지금 19개니까 괜찮아"라고
    //   동시에 판단하는 일이 없어요. 이 잠금이 풀리는 실수를 잡으려고요.
    // [따라가 보기]
    //   1) 라벨을 18개로 채워요. 4개를 동시에 만들면 2개만 만들어지고 20개에서 멈춰요.
    //   2) 하나를 지워 19개로 줄여요. 같은 이름 2개를 동시에 만들면 하나만 생겨요.
    @Test
    void doubleClicksDoNotBreakTheRules() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lab-race@example.com", "동시", "STUDENT", "SOLO");
        // 서비스를 직접 부를 거라서 회원 번호가 필요해요.
        long userId = userIdOf(me);
        // 기본 5개에 13개를 더해서 18개로 만들어요.
        for (int i = 1; i <= 13; i++) {
            create(me, "라벨" + i, "gray").andExpect(status().isCreated());
        }
        // 지금 18개예요. 이름이 다른 라벨 4개를 동시에 만들면 20개에서 멈춰야 해요.
        // (문법) () -> 식 는 람다예요. 이름 없이 짧게 쓴 메서드로, 여기서는 "라벨 하나 만들기"라는 일이에요.
        // 이 일 4개를 runTogether 에 목록으로 넘겨요.
        runTogether(List.of(
                () -> labelService.create(userId, "가", "blue"),
                // 나머지 둘도 위와 같은 방식으로 이름만 다르게 만들어요.
                () -> labelService.create(userId, "나", "blue"),
                () -> labelService.create(userId, "다", "blue"),
                () -> labelService.create(userId, "라", "blue")));
        // 라벨 표에서 이 회원의 줄 수를 세요. 정확히 20개여야 해요. 22개가 되면 잠금이 깨진 거예요.
        assertThat(labelRepository.countByUserId(userId)).isEqualTo(20);

        // 하나를 지워 19개로 줄여요. 순서 번호로 정렬한 목록의 마지막(19번 칸) 라벨을 골라 지워요.
        long someId = labelRepository.findByUserIdOrderBySortOrderAsc(userId).get(19).getId();
        labelService.delete(userId, someId);
        // 같은 이름 "같은이름" 을 동시에 두 번 만들어요. 하나만 만들어져야 해요.
        runTogether(List.of(
                () -> labelService.create(userId, "같은이름", "blue"),
                () -> labelService.create(userId, "같은이름", "blue")));
        // 이 회원의 라벨 중 이름이 "같은이름" 인 것만 걸러서 개수를 세요.
        // (문법) .stream().filter(...).count() 는 목록을 흘려보내며 조건에 맞는 것만 남기고 세는 거예요.
        long same = labelRepository.findByUserIdOrderBySortOrderAsc(userId).stream()
                .filter(label -> label.getName().equals("같은이름")).count();
        assertThat(same).isEqualTo(1);
    }

    // ------------------------------------------------------------------------------
    // runTogether: 여러 일을 거의 같은 순간에 시작하는 도우미
    // ------------------------------------------------------------------------------
    // [하는 일] 받은 일들을 각자 다른 일꾼(스레드)에게 맡기고, 모두 준비되면 한꺼번에 출발시켜요.
    //   규칙에 걸려서 난 예외는 정상(막혀야 하는 요청)이므로 무시하고, 끝날 때까지 기다려요.
    // [언제 불리나요] doubleClicksDoNotBreakTheRules 가 부르는 도우미예요.
    // [받는 것] jobs = 동시에 돌릴 일들의 목록
    private void runTogether(List<Runnable> jobs) throws Exception {
        // 일 개수만큼 일꾼을 준비해요. 일꾼 한 명이 일 하나를 맡아요.
        ExecutorService pool = Executors.newFixedThreadPool(jobs.size());
        // 출발 신호예요. 처음엔 닫혀 있어서(1) 일꾼들이 모두 기다리다가, 열리면(0) 동시에 출발해요.
        CountDownLatch start = new CountDownLatch(1);
        // 각 일꾼이 끝났는지 나중에 확인하려고 "영수증(Future)"을 모아 둬요.
        List<Future<?>> futures = new ArrayList<>();
        for (Runnable job : jobs) {
            // 일꾼에게 일을 맡겨요. 일꾼은 먼저 start.await() 로 출발 신호를 기다려요.
            futures.add(pool.submit(() -> {
                start.await();
                // 신호가 열리면 일을 해요. 라벨 20개 초과나 같은 이름처럼 규칙에 걸려 막히는 것은 정상이에요.
                // (문법) catch (A | B e) 는 A 나 B 중 어느 예외든 받겠다는 뜻이에요.
                // DataIntegrityViolationException 은 DB 가 "같은 이름은 안 돼요"라고 거절할 때 나와요.
                try {
                    job.run();
                } catch (LabelRuleException | DataIntegrityViolationException e) {
                    // 개수 초과, 같은 이름: 막혀야 정상이에요. 그래서 아무것도 하지 않고 넘어가요.
                }
                return null;
            }));
        }
        // 출발 신호를 열어요. 기다리던 일꾼들이 거의 같은 순간에 일을 시작해요.
        start.countDown();
        // 모든 일꾼이 끝날 때까지 기다려요. 일꾼 안에서 예상 밖의 오류가 났다면 여기서 드러나요.
        for (Future<?> future : futures) {
            future.get();
        }
        // 일꾼들을 돌려보내요.
        pool.shutdown();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 헤더가 없으면 바꾸는 요청이 막힌다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 로그인했어도 X-Requested-With 머리글이 없으면 403(허용되지 않는 요청이에요)이에요.
    //   머리글이 있어도 로그인하지 않았으면 401(로그인이 필요해요)이에요.
    // [왜 이 테스트가 있나요] 다른 사이트가 몰래 라벨을 만들게 하는 요청을 막는 문지기가 빠지는 실수를 잡으려고요.
    // [따라가 보기]
    //   1) 로그인한 세션으로, 머리글 없이 라벨 만들기를 보내요. 403 이에요.
    //   2) 머리글은 있지만 세션 없이 보내요. 401 이에요.
    @Test
    void needsHeader() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lab-guard@example.com", "문지기", "STUDENT", "SOLO");
        // 1) send 도우미를 쓰지 않고 직접 보내요. 머리글을 일부러 붙이지 않으려는 거예요.
        mvc.perform(post("/api/labels").session(me).headers(settingsHeaders(mvc, me))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"몰래\",\"color\":\"blue\"}"))
                .andExpect(status().isForbidden());
        // 2) 머리글은 붙였지만 세션(로그인 번호표)을 붙이지 않았어요. 누구인지 알 수 없어서 401 이에요.
        mvc.perform(post("/api/labels").header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"몰래\",\"color\":\"blue\"}"))
                .andExpect(status().isUnauthorized());
    }


    @Test
    void replaysLabelCreation() throws Exception {
        var me = TestAccounts.surveyed(mvc, "label-retry@example.com", "라벨", "STUDENT", "SOLO");
        String body = "{\"name\":\"재시도\",\"color\":\"blue\",\"requestId\":\"retry-1\"}";
        sendLabel(post("/api/labels"), me, body).andExpect(status().isCreated());
        sendLabel(post("/api/labels"), me, body).andExpect(status().isOk());
        sendLabel(post("/api/labels"), me, body.replace("재시도", "다른")).andExpect(status().isConflict());
    }
}

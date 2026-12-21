// ====================================================================================
// 이 파일 한눈에 보기: LabelStaleTests.java
// ====================================================================================
// [한마디로]
// 라벨(달력 날짜에 붙이는 "수업", "과제" 같은 이름표)을 지우거나 고치거나 순서를 바꿀 때,
// "화면이 낡은 정보를 보고 있으면 서버가 거절한다"는 약속을 확인하는 테스트예요.
// 식당으로 치면, 손님이 오래된 메뉴판을 보고 주문했을 때 주방이 말없이 받지 않고
// "메뉴가 바뀌었어요, 다시 확인해 주세요"라고 돌려보내는지 점검하는 거예요.
//
// [왜 필요한가요]
// 설정 화면을 열어 둔 채 다른 화면(다른 탭)에서 라벨을 바꾸면, 열어 둔 화면은 옛 내용을 들고 있어요.
// 이 약속이 깨지면 옛 화면이 저장하는 순간 그사이 바뀐 것이 말없이 사라져요.
// (Codex 3차 9번, 독립 리뷰 C1·C4)
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 지우기: 화면이 본 "붙은 날짜 수"가 지금과 다르면 409 와 지금 날짜 수를 돌려주고, 화면은 새 숫자로 다시 물어요
// - 이름·색 바꾸기: 화면이 본 이름과 색이 지금과 다르면 409
// - 순서 바꾸기: 화면이 본 순서(라벨 번호 목록)가 지금과 다르면 409
// - 같은 순간에 두 요청이 와도 하나만 되고 다른 하나는 거절돼요 (10번)
// - 남의 라벨은 있는지조차 알려 주지 않고 404 를 돌려줘요
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 테스트 → LabelController(요청 받는 직원), LabelService(주방), CalendarService(날짜에 라벨 붙이기)
// 가입과 로그인은 TestAccounts, 동시에 출발시키기는 Together 가 도와줘요.
//
// [이 파일에 나오는 낯선 말]
// - 409: 이미 있는 것과 부딪혔다는 뜻의 응답 번호예요. 여기서는 "그사이 바뀌었어요"라는 뜻으로 써요.
// - 400: 보낸 내용이 잘못됐다는 뜻의 응답 번호예요. 404: 그런 것이 없다는 뜻의 응답 번호예요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - 세션(MockHttpSession): 로그인한 사람이 받는 번호표예요. 이 번호표를 내밀어야 "그 사람"으로 요청해요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"name":"숙제"} 처럼 이름과 값을 짝지어 적어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일이 속한 폴더(패키지)예요. 라벨에 관한 코드와 테스트를 모아 둔 곳이에요.
package com.planner.label;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - HEADER: 브라우저가 보낸 요청이라는 표시를 다는 머리글 이름이에요. 이것이 없는 요청은 서버가 막아요.
// - get, put, delete: 가짜 요청의 종류(보기, 고치기, 지우기)를 만드는 도구예요.
// - status, jsonPath: 응답의 번호와 JSON 안의 값을 확인하는 도구예요.
// - JsonPath: 응답 JSON 에서 원하는 값만 뽑아 주는 도구예요.
// - Callable: 나중에 실행할 일 하나를 담는 상자예요. 동시 실행 테스트에서 써요.
import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
// 아래 import 들은 확인 도구(assertThat)와 요청·응답 도구를 이름만으로 바로 쓰게 해 줘요.
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.planner.calendar.CalendarRuleException;
import com.planner.calendar.CalendarService;
import com.planner.calendar.DayLabelRepository;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

// Codex 3차 9번, 독립 리뷰 C1·C4: 설정 화면을 연 뒤 다른 화면에서 바뀐 것을 모르는 채로 라벨을 지우거나 고치거나 순서를 바꾸면,
// 그사이 바뀐 것이 말없이 사라졌다. 이제 화면은 "자기가 본 것"을 같이 보내고, 서버는 회원 줄을 잠근 뒤 지금과 다르면 409 로 답한다
// - 지우기: 화면이 본 "붙은 날짜 수" (다르면 409 와 지금 날짜 수, 화면은 새 숫자로 다시 묻는다)
// - 이름·색 바꾸기: 화면이 본 이름과 색
// - 순서 바꾸기: 화면이 본 순서 (라벨 번호 목록)
// 아래 클래스 위의 이름표(@) 풀이:
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요. 테스트가 끝나면 사라져요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class LabelStaleTests {

    // 아래 @Autowired 필드들은 스프링이 만들어 둔 객체를 넣어 달라는 표시예요(우리가 new 로 만들지 않아요).
    // mvc: 가짜 요청을 보내는 도구예요.
    @Autowired
    private MockMvc mvc;

    // labelService: 라벨 규칙을 처리하는 주방이에요. 동시 실행 테스트에서 직접 불러요.
    @Autowired
    private LabelService labelService;

    // labelRepository: 라벨 표(labels)를 직접 들여다보는 창고 담당이에요. 결과가 DB 에 어떻게 남았는지 확인해요.
    @Autowired
    private LabelRepository labelRepository;

    // dayLabelRepository: "어느 날짜에 어느 라벨이 붙었나"를 적은 표(day_labels)를 들여다보는 창고 담당이에요.
    @Autowired
    private DayLabelRepository dayLabelRepository;

    // calendarService: 날짜에 라벨을 붙이는 주방이에요. 동시 실행 테스트에서 직접 불러요.
    @Autowired
    private CalendarService calendarService;

    // ------------------------------------------------------------------------------
    // send: 내용이 있는 가짜 요청 보내기
    // ------------------------------------------------------------------------------
    // [하는 일] 로그인한 사람(세션)으로 JSON 내용을 실은 요청을 한 번 보내고, 응답을 돌려줘요.
    // [언제 불리나요] 아래 테스트들이 고치기(PUT) 요청을 보낼 때마다 불러요.
    // [받는 것] request = 요청의 종류와 주소, session = 로그인 번호표, body = 보낼 JSON 글자
    // [돌려주는 것] 응답을 확인할 수 있는 ResultActions (뒤에 .andExpect(...) 를 이어 붙여요)
    private ResultActions sendLabel(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            MockHttpSession session, String body) throws Exception {
        return send(request.headers(settingsHeaders(mvc, session)), session, body);
    }

    private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            MockHttpSession session, String body) throws Exception {
        // mvc.perform(...) 은 가짜 요청을 서버에 보내요. 번호표(session)를 붙이고,
        // 브라우저가 보낸 요청이라는 머리글(HEADER)을 달고, 내용이 JSON 이라고 알린 뒤 body 를 실어요.
        return mvc.perform(request.session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // ------------------------------------------------------------------------------
    // labelIds: 내 라벨 번호 목록 읽기
    // ------------------------------------------------------------------------------
    // [하는 일] 설정 화면이 받는 정보(GET /api/settings)에서 라벨 번호만 순서대로 뽑아요.
    // [언제 불리나요] 테스트가 "지금 내 라벨이 뭐가 있나", "순서가 어떤가"를 알아야 할 때마다 불러요.
    // [돌려주는 것] 화면에 보이는 순서대로 나열한 라벨 번호 목록
    private List<Number> labelIds(MockHttpSession session) throws Exception {
        // 설정 정보를 요청하고, 응답 내용(JSON 글자)을 문자열로 꺼내요.
        String body = mvc.perform(get("/api/settings").session(session).headers(settingsHeaders(mvc, session))).andReturn().getResponse().getContentAsString();
        // (문법) "$.labels[*].id" 는 JSON 안의 labels 목록에서 모든 항목의 id 를 뽑으라는 경로 표현이에요.
        return JsonPath.read(body, "$.labels[*].id");
    }

    // ------------------------------------------------------------------------------
    // userIdOf: 내 회원 번호 알아내기
    // ------------------------------------------------------------------------------
    // [하는 일] 로그인한 사람의 회원 번호를 /api/auth/me 응답에서 읽어요.
    // [언제 불리나요] 주방(서비스)을 직접 부르는 테스트나 DB 를 직접 보는 확인에서 회원 번호가 필요할 때요.
    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        // 위와 같은 방식으로 JSON 에서 id 하나를 읽고, 숫자(long)로 바꿔 돌려줘요.
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // remove: 라벨 지우기 요청 보내기
    // ------------------------------------------------------------------------------
    // [하는 일] 라벨 하나를 지워 달라는 DELETE 요청을 보내요.
    // [받는 것] id = 지울 라벨 번호, dayCount = 화면이 본 "붙은 날짜 수"(null 이면 아예 보내지 않아요)
    private ResultActions remove(MockHttpSession session, long id, String dayCount) throws Exception {
        // (문법) var 는 "오른쪽에서 알 수 있는 종류를 자바가 알아서 채워 달라"는 표시예요.
        var request = delete("/api/labels/" + id).session(session).headers(settingsHeaders(mvc, session)).header(HEADER, "fetch");
        // (문법) 조건 ? A : B 는 "조건이 맞으면 A, 아니면 B"예요.
        // 날짜 수가 없으면 그대로 보내고(예전 화면 흉내), 있으면 주소 뒤에 ?dayCount=값 을 붙여 보내요.
        return mvc.perform(dayCount == null ? request : request.param("dayCount", dayCount));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 옛 날짜 수로 지우면 거절당하고, 새 숫자로 다시 물으면 지워진다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 지울 때 화면이 본 "붙은 날짜 수"가 지금과 다르면 아무것도 지우지 않고 409 와 지금 날짜 수를 돌려줘요.
    // 새 숫자를 보내면 지워지고 날짜에서도 빠져요. 날짜 수를 안 보내거나 숫자가 아니면 400 이에요.
    // [왜 이 테스트가 있나요] 이 약속이 없으면 본 적 없는 날짜에서 라벨이 말없이 사라져요.
    // [따라가 보기]
    //   1) 라벨은 "안 씀(0)"으로 보이는데, 그사이 날짜 3개에 붙여요.
    //   2) 옛 숫자 0 으로 지우기 → 409 와 날짜 수 3, 라벨과 날짜 3개는 그대로예요.
    //   3) 새 숫자 3 으로 지우기 → 200, 라벨도 날짜 붙임도 사라져요.
    //   4) 날짜 수를 빼거나 "many" 를 보내면 400 이고 라벨은 남아요.
    // 아래 @Test 는 "이 메서드는 테스트"라는 JUnit(테스트를 실행해 주는 도구)의 이름표예요.
    @Test
    void deletingWithAnOldDayCountAsksAgainWithTheNewNumber() throws Exception {
        // 준비. 설문까지 마친 가짜 회원을 만들어요. 이메일이 겹치지 않게 테스트마다 다르게 적어요.
        // "STUDENT", "SOLO" 는 설문 답(학생, 혼자 쓰기)이고, 이에 맞는 기본 라벨 5개가 만들어져요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "lb-del-count@example.com", "날짜수", "STUDENT", "SOLO");
        // 회원 번호와, 목록의 네 번째(0 번부터 세므로 3) 라벨 번호를 알아 둬요.
        long userId = userIdOf(me);
        long label = labelIds(me).get(3).longValue();

        // 설정 화면은 "안 씀"(0)을 보고 있다. 그사이 다른 화면에서 날짜 3개에 붙였다
        // 날짜 3개를 돌면서 같은 라벨을 붙여요. previousLabelId 0 은 "그 날짜에 원래 라벨이 없었다"는 뜻이에요.
        for (String date : new String[] { "2026-12-20", "2026-12-21", "2026-12-22" }) {
            send(put("/api/day-labels/" + date), me, "{\"labelId\":" + label + ",\"previousLabelId\":0}")
                    // (문법) andExpect(...) 는 "결과가 이래야 한다"는 확인이에요. 다르면 테스트가 실패해요.
                    // status().isOk() 는 응답 번호가 200(잘 됐어요)인지 봐요.
                    .andExpect(status().isOk());
        }
        // 실행과 확인. 옛 숫자 0 으로 지워 달라고 하면, 409 와 오류 이름표와 지금 날짜 수 3 이 와야 해요.
        remove(me, label, "0")
                .andExpect(status().isConflict())
                // jsonPath("$.code") 는 응답 JSON 의 code 칸을 읽어요. 화면이 까닭을 알아보는 이름표예요.
                .andExpect(jsonPath("$.code").value(LabelService.DAY_COUNT_CHANGED))
                .andExpect(jsonPath("$.dayCount").value(3));
        // 거절됐으니 라벨은 그대로 있어야 해요. (assertThat(...) 도 "결과가 이래야 한다"는 확인이에요.)
        assertThat(labelRepository.findById(label)).isPresent();
        // 12월 한 달 동안 이 회원의 날짜 붙임이 여전히 3개여야 해요.
        assertThat(dayLabelRepository.findByUserIdAndLabelDateBetween(userId, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 31))).hasSize(3);

        // 새 숫자(3)를 보고 다시 지우면 지워지고, 날짜에서도 빠진다
        // 이번에는 지금 숫자 3 을 보냈으니 200 이고, 라벨은 없어지고 날짜 붙임도 하나도 남지 않아야 해요.
        remove(me, label, "3").andExpect(status().isOk());
        assertThat(labelRepository.findById(label)).isEmpty();
        assertThat(dayLabelRepository.findByUserIdAndLabelDateBetween(userId, LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 31))).isEmpty();

        // 날짜 수를 보내지 않은 지우기(예전 화면)는 400
        // 다른 라벨(첫 번째)로, 날짜 수를 빼거나 숫자가 아닌 글자를 보내면 400 이고 라벨은 남아요.
        long another = labelIds(me).get(0).longValue();
        remove(me, another, null).andExpect(status().isBadRequest());
        remove(me, another, "many").andExpect(status().isBadRequest());
        assertThat(labelRepository.findById(another)).isPresent();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 옛 고치기 칸으로는 이름이나 색을 되돌릴 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 고칠 때 화면이 본 이름·색이 지금과 다르면 409 이고 아무것도 바뀌지 않아요.
    // 본 것을 보내지 않은 예전 화면은 400 이에요.
    // [왜 이 테스트가 있나요] 이 약속이 없으면 옛 화면의 저장이 다른 화면에서 바꾼 이름과 색을 말없이 덮어써요.
    // [따라가 보기]
    //   1) 다른 화면에서 "과제"(purple)를 "숙제"(teal)로 바꿨어요.
    //   2) 옛 고치기 칸이 "과제"(purple)를 본 채로 색만 바꿔 저장 → 409, "숙제"·teal 그대로예요.
    //   3) 지금 이름·색("숙제", teal)을 보고 고치면 200 으로 바뀌어요.
    //   4) 본 것을 아예 안 보내면 400 이고 이름은 그대로예요.
    @Test
    void anOldEditBoxCannotRevertARenameOrColor() throws Exception {
        // 준비. 기본 라벨 중 두 번째(과제, purple)를 골라요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "lb-rename@example.com", "이름", "STUDENT", "SOLO");
        long label = labelIds(me).get(1).longValue(); // 과제, purple

        // 다른 화면에서 "숙제", teal 로 바꿨다
        // previousName·previousColor 는 "내가 본 이름과 색"이에요. 지금과 같으니 이 고치기는 통과해요.
        sendLabel(put("/api/labels/" + label), me,
                "{\"name\":\"숙제\",\"color\":\"teal\",\"previousName\":\"과제\",\"previousColor\":\"purple\"}")
                .andExpect(status().isOk());
        // 옛 고치기 칸(과제, purple 을 봄)에서 색만 바꿔 저장 → 409, "숙제"·teal 그대로
        // 이 요청은 아직 "과제, purple" 을 봤다고 말하지만 지금은 "숙제, teal" 이라 거절돼요.
        sendLabel(put("/api/labels/" + label), me,
                "{\"name\":\"과제\",\"color\":\"orange\",\"previousName\":\"과제\",\"previousColor\":\"purple\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(LabelService.LABEL_CHANGED));
        // DB 에서 라벨을 다시 꺼내 보면 이름과 색이 하나도 바뀌지 않았어야 해요.
        Label now = labelRepository.findById(label).orElseThrow();
        assertThat(now.getName()).isEqualTo("숙제");
        assertThat(now.getColor()).isEqualTo("teal");

        // 지금 이름·색을 보고 고치면 된다
        sendLabel(put("/api/labels/" + label), me,
                "{\"name\":\"과제\",\"color\":\"orange\",\"previousName\":\"숙제\",\"previousColor\":\"teal\"}")
                .andExpect(status().isOk());
        // 본 것을 보내지 않으면(예전 화면) 400
        // previousName·previousColor 가 빠진 요청은 거절되고, 이름은 앞 단계에서 바꾼 "과제" 그대로예요.
        sendLabel(put("/api/labels/" + label), me, "{\"name\":\"과제2\",\"color\":\"orange\"}")
                .andExpect(status().isBadRequest());
        assertThat(labelRepository.findById(label).orElseThrow().getName()).isEqualTo("과제");
    }

    // ------------------------------------------------------------------------------
    // 테스트: 옛 목록으로는 순서를 되돌릴 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 순서를 바꿀 때 화면이 본 순서가 지금과 다르면 409 이고 순서는 그대로예요.
    // 본 순서를 안 보내도 409 예요(이름 바꾸기와 달리 400 이 아니에요).
    // [왜 이 테스트가 있나요] 이 약속이 없으면 옛 화면이 다른 화면에서 정리해 둔 순서를 말없이 되돌려 놓아요.
    // [따라가 보기]
    //   1) 처음 순서(seen)를 읽어 두고, 다른 화면에서 거꾸로(reversed) 바꿨어요.
    //   2) 옛 화면(처음 순서를 봄)이 두 개를 바꿔 보내면 → 409, 순서는 거꾸로 된 그대로예요.
    //   3) 본 순서를 안 보내도 409 예요.
    //   4) 지금 순서(reversed)를 보고 처음 순서로 되돌리면 200 이에요.
    @Test
    void anOldListCannotRevertTheOrder() throws Exception {
        // 준비. seen 은 처음 순서, reversed 는 그것을 거꾸로 뒤집은 새 목록이에요.
        // new ArrayList<>(seen) 은 seen 을 복사해요. 복사하지 않고 뒤집으면 seen 도 같이 바뀌어요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "lb-order@example.com", "순서", "STUDENT", "SOLO");
        List<Number> seen = labelIds(me);
        List<Number> reversed = new ArrayList<>(seen);
        java.util.Collections.reverse(reversed);

        // 다른 화면에서 거꾸로 바꿨다
        // ids 는 "바꾸고 싶은 새 순서", previousIds 는 "내가 본 순서"예요. 이 요청은 본 순서가 맞아서 통과해요.
        sendLabel(put("/api/labels/order"), me, "{\"ids\":" + reversed + ",\"previousIds\":" + seen + "}")
                .andExpect(status().isOk());
        // 옛 화면(처음 순서를 봄)에서 두 개를 바꿔 보내면 → 409, 거꾸로 된 순서 그대로
        // swapped 는 처음 순서에서 네 번째와 다섯 번째 자리를 맞바꾼 목록이에요.
        List<Number> swapped = new ArrayList<>(seen);
        java.util.Collections.swap(swapped, 3, 4);
        sendLabel(put("/api/labels/order"), me, "{\"ids\":" + swapped + ",\"previousIds\":" + seen + "}")
                .andExpect(status().isConflict());
        // 서버에 남은 순서가 아직 거꾸로 된 상태(reversed)와 똑같아야 해요.
        assertThat(labelIds(me)).isEqualTo(reversed);

        // 본 순서를 보내지 않으면 409 (예전 화면은 새로고침)
        sendLabel(put("/api/labels/order"), me, "{\"ids\":" + seen + "}").andExpect(status().isConflict());
        // 지금 순서를 보고 하면 된다
        // 이번에는 지금 순서(reversed)를 봤다고 말하니 통과하고, 순서가 처음 상태(seen)로 돌아와요.
        sendLabel(put("/api/labels/order"), me, "{\"ids\":" + seen + ",\"previousIds\":" + reversed + "}")
                .andExpect(status().isOk());
        assertThat(labelIds(me)).isEqualTo(seen);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 순간에 고치기 두 개가 오면 하나만 된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 같은 이름·색을 본 고치기 칸 두 개가 같은 순간에 저장하면 하나만 되고 다른 하나는 409 (10번)
    // [왜 이 테스트가 있나요] 서버가 회원 줄을 잠그지 않으면 두 요청이 둘 다 "본 값과 같다"고 보고
    // 둘 다 저장해서, 나중 것이 먼저 것을 말없이 덮어써요.
    // [따라가 보기]
    //   1) 열 번 되풀이해요. 매번 두 일(A, B)을 같은 순간에 출발시켜요.
    //   2) 둘 다 같은 "본 값"을 들고 있고, 바꾸려는 이름은 서로 달라요.
    //   3) 성공은 정확히 하나, 409 도 정확히 하나여야 해요. 다음 판에는 DB 에 남은 값을 "본 값"으로 써요.
    @Test
    void twoEditBoxesSavingAtOnce() throws Exception {
        // 준비. 첫 번째 라벨을 골라요. 기본 이름과 색은 "수업", blue 예요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "lb-race@example.com", "동시", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        long label = labelIds(me).get(0).longValue(); // 수업, blue

        // name, color 는 "지금 화면이 보고 있는 값"이에요. 한 판이 끝날 때마다 DB 값으로 갱신해요.
        String name = "수업";
        String color = "blue";
        // (문법) for (int round = 0; round < 10; round++) 는 round 를 0 부터 9 까지 늘리며 열 번 되풀이해요.
        for (int round = 0; round < 10; round++) {
            // 아래 람다(이름 없는 짧은 메서드) 안에서 쓰려면 값이 바뀌지 않는 변수여야 해서, 이번 판의 값을 새 변수에 복사해요.
            String seenName = name;
            String seenColor = color;
            // 두 칸 모두 본 값과 다른 이름으로 바꾼다 (같은 값으로 "바꾸면" 뒤의 칸이 본 값도 그대로라 둘 다 맞다)
            String nameA = "가" + round;
            String nameB = "나" + round;
            // 동시에 실행할 일 두 개를 목록에 담아요. A 는 green, B 는 gray 로 바꾸려 해요.
            // 둘 다 같은 seenName, seenColor 를 "내가 본 것"이라며 주방(labelService)을 직접 불러요.
            List<Callable<Object>> jobs = new ArrayList<>();
            jobs.add(() -> {
                labelService.update(userId, label, nameA, "green", seenName, seenColor);
                return "A";
            });
            // 둘째 일(B)도 같은 방식이에요. 이름만 nameB, 색만 gray 로 달라요.
            jobs.add(() -> {
                labelService.update(userId, label, nameB, "gray", seenName, seenColor);
                return "B";
            });
            // Together.run 은 두 일을 거의 같은 순간에 출발시키고, 결과를 모아 줘요.
            // 일이 던진 예외(막힌 것)도 실패로 보지 않고 결과 자리에 그대로 담겨 와요.
            List<Object> results = Together.run(jobs);
            // 성공한 일은 글자("A" 또는 "B")를 돌려줬고, 막힌 일은 예외를 돌려줘요. 각각 개수를 세요.
            // (문법) r instanceof LabelRuleException e 는 "r 이 이 종류의 예외라면 e 라는 이름으로 쓰겠다"예요.
            long ok = results.stream().filter(r -> r instanceof String).count();
            long conflict = results.stream()
                    .filter(r -> r instanceof LabelRuleException e && e.getStatus().value() == 409).count();
            // 성공 1개, 409 1개여야 해요. as(...) 는 실패했을 때 보여 줄 설명을 붙여요.
            assertThat(ok).as("round %d %s", round, results).isEqualTo(1);
            assertThat(conflict).isEqualTo(1);
            // 이긴 쪽이 바꿔 놓은 이름과 색을 DB 에서 읽어, 다음 판의 "본 값"으로 삼아요.
            Label now = labelRepository.findById(label).orElseThrow();
            name = now.getName();
            color = now.getColor();
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 날짜에 붙이기와 라벨 지우기가 같은 순간에 와도 말없이 지워지지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 날짜에 붙이기와 (옛 숫자로) 라벨 지우기가 같은 순간에 오면: 붙이기가 먼저면 지우기는 409(날짜가 늘었음),
    // 지우기가 먼저면 붙이기는 400(라벨 없음). 본 적 없는 날짜가 말없이 지워지는 일은 없다 (10번)
    // [왜 이 테스트가 있나요] 이 약속이 없으면 "안 씀"이라 보고 지운 라벨에서, 그 순간 붙은 날짜 표시가 소리 없이 사라져요.
    // [따라가 보기]
    //   1) 열 번 되풀이해요. 매번 새 라벨을 만들고, 붙이기(A)와 지우기(B, 날짜 수 0 을 봄)를 같이 출발시켜요.
    //   2) 지우기가 이겼다면: 붙이기는 라벨을 못 찾아 null 을 돌려주고, 날짜 붙임은 없어요.
    //   3) 붙이기가 이겼다면: 지우기는 예외로 막히고, 라벨과 날짜 붙임이 그대로 남아요.
    @Test
    void taggingAndDeletingAtOnce() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "lb-race-del@example.com", "지우기", "STUDENT", "SOLO");
        long userId = userIdOf(me);

        for (int round = 0; round < 10; round++) {
            // 1단계. 판마다 이름이 다른 새 라벨을 만들고, 이름으로 찾아 번호를 알아내요.
            // (문법) .stream().filter(...).findFirst() 는 목록에서 조건에 맞는 첫 항목을 찾는 흐름이에요.
            String labelName = "잠깐" + round;
            labelService.create(userId, labelName, "gray");
            long label = labelRepository.findByUserIdOrderBySortOrderAsc(userId).stream()
                    .filter(l -> l.getName().equals(labelName)).findFirst().orElseThrow().getId();
            // 판마다 다른 날짜를 써서 판끼리 부딪히지 않게 해요.
            LocalDate date = LocalDate.of(2034, 1, 1).plusDays(round);
            // 2단계. 일 두 개를 만들어요. 첫째는 날짜에 붙이기(원래 라벨이 없었다고 봄, 0L),
            // 둘째는 날짜 수 0 을 봤다고 말하며 라벨 지우기예요.
            List<Callable<Object>> jobs = new ArrayList<>();
            jobs.add(() -> calendarService.setDayLabel(userId, date, label, 0L));
            jobs.add(() -> {
                labelService.delete(userId, label, 0L);
                return "deleted";
            });
            // 3단계. 같은 순간에 출발시키고 결과를 모아요.
            List<Object> results = Together.run(jobs);
            // tagged: 붙이기가 예외도 null 도 아닌 결과(붙은 기록)를 돌려줬는가.
            boolean tagged = !(results.get(0) instanceof Exception) && results.get(0) != null;
            // deleted: 지우기가 끝까지 성공해서 "deleted" 를 돌려줬는가.
            boolean deleted = "deleted".equals(results.get(1));
            // 4단계. 누가 이겼는지에 따라 약속한 모습인지 확인해요.
            if (deleted) {
                // 지우기가 먼저: 붙이기는 라벨을 찾지 못했다 (null = 400)
                assertThat(results.get(0)).as("round %d %s", round, results).isNull();
                assertThat(dayLabelRepository.findByUserIdAndLabelDate(userId, date)).isEmpty();
            } else {
                // 붙이기가 먼저: 지우기는 날짜 수가 달라 409, 라벨과 날짜가 그대로
                assertThat(tagged).as("round %d %s", round, results).isTrue();
                assertThat(results.get(1)).isInstanceOf(LabelRuleException.class);
                assertThat(labelRepository.findById(label)).isPresent();
                assertThat(dayLabelRepository.findByUserIdAndLabelDate(userId, date)).isPresent();
            }
        }
    }

    // ------------------------------------------------------------------------------
    // 테스트: 남의 라벨은 있는지조차 알려 주지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 남의 라벨은 본 것을 맞게 보내도 404 (있는지조차 알려 주지 않는다)
    // [왜 이 테스트가 있나요] 이 약속이 없으면 남이 내 라벨을 고치거나 지울 수 있고,
    // 거절 번호만 봐도 "그 번호의 라벨이 있다"는 사실이 새어 나가요.
    // [따라가 보기]
    //   1) 주인과 남, 두 회원을 만들고 주인의 첫 라벨("수업")을 골라요.
    //   2) 남이 그 번호로 이름 바꾸기와 지우기를 요청 → 둘 다 404, 이름은 "수업" 그대로예요.
    //   3) 남이 주인의 라벨 번호로 자기 날짜 라벨 지우기를 요청해도 204 이고 아무 일도 없어요.
    @Test
    void someoneElsesLabelStaysHidden() throws Exception {
        // 준비. 회원 둘의 로그인 번호표를 따로 만들어요. owner 가 주인, other 가 남이에요.
        MockHttpSession owner = TestAccounts.surveyed(mvc, "lb-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "lb-other@example.com", "남", "STUDENT", "SOLO");
        long ownersLabel = labelIds(owner).get(0).longValue();
        // 실행과 확인. 남(other)의 번호표로 주인의 라벨을 고치려 하면 404 가 와요.
        // 본 이름과 색("수업", blue)은 맞게 적었는데도 그래요.
        sendLabel(put("/api/labels/" + ownersLabel), other,
                "{\"name\":\"뺏기\",\"color\":\"gray\",\"previousName\":\"수업\",\"previousColor\":\"blue\"}")
                .andExpect(status().isNotFound());
        // 지우기도 날짜 수 0 이 맞는데 404 예요.
        remove(other, ownersLabel, "0").andExpect(status().isNotFound());
        // 주인의 라벨은 이름이 그대로 "수업" 이어야 해요.
        assertThat(labelRepository.findById(ownersLabel).orElseThrow().getName()).isEqualTo("수업");
        // 남의 day 라벨 번호를 써서 "본 라벨"이라고 보내도 내 날짜에는 아무 일도 없다
        // 날짜 라벨 지우기는 지울 것이 없으면 204(잘 됐고 돌려줄 내용은 없어요)로 조용히 끝나요.
        mvc.perform(delete("/api/day-labels/2026-12-24").param("labelId", String.valueOf(ownersLabel))
                        .session(other).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        // CalendarRuleException.DAY_LABEL_CHANGED 이름표가 비어 있지 않은지만 확인해요.
        // 이 줄은 위 검사와 직접 관계가 없어요. 이 이름표를 코드에서 부르고 있다는 표시로 남아 있어요.
        assertThat(CalendarRuleException.DAY_LABEL_CHANGED).isNotBlank();
    }

}

// ====================================================================================
// 이 파일 한눈에 보기: DayLabelStaleTests.java
// ====================================================================================
// [한마디로]
// 날짜에 붙인 라벨(예: 12월 10일은 "시험")을 두 군데 화면에서 동시에 만지다가 서로의 변경을
// 모르고 덮어쓰는 일이 없는지 확인하는 테스트예요. 식당으로 치면, 같은 장부를 두 직원이 각자
// 들고 고치다가 상대가 고친 줄을 지워 버리지 않는지 미리 점검하는 거예요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 옛 화면이 자기가 본 적 없는 라벨을 떼거나 바꾸려 하면 409 로 막혀요.
// - 이미 원하는 상태가 되어 있으면 그냥 성공으로 쳐요.
// - 화면이 "내가 보던 라벨"을 같이 보내지 않은 요청은 400 으로 막혀요.
// - 두 화면이 같은 순간에 같은 날짜를 바꾸면 하나만 되고 다른 하나는 409 예요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [이 파일에 나오는 낯선 말]
// - 라벨: 날짜에 붙이는 색깔 이름표예요. 설정에서 만들어 두고 날짜마다 하나씩 붙여요.
// - 409: 이미 있는 것과 부딪혔다는 뜻의 응답 번호예요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - 세션: 로그인한 사람의 번호표예요. 테스트에서는 "가짜 로그인한 사람" 한 명을 뜻해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================
// 이 폴더(com.planner.calendar 의 테스트)는 캘린더 기능이 약속대로 움직이는지 점검하는 곳이에요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - static import: 클래스 이름을 앞에 안 붙이고 get(...), status() 처럼 바로 쓰게 해 줘요.
// - HEADER: 서버가 "화면에서 온 요청"으로 알아보게 하는 요청 머리 이름이에요.
// - JsonPath: 응답 JSON 글자에서 원하는 값만 뽑아 주는 도구예요.
// - TestAccounts: 가입하고 로그인한 가짜 회원을 빠르게 만들어 주는 테스트용 도우미예요.
// - Together: 여러 일을 거의 같은 순간에 시작시켜 주는 테스트용 도우미예요.
import static com.planner.support.TestAccounts.HEADER;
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
import com.planner.support.TestAccounts;
import com.planner.support.Together;

// 이 클래스가 하는 일을 먼저 적어 둘게요.
// Codex 3차 8번: 옛 달력에서 날짜 라벨을 떼면, 그사이 다른 탭이 바꿔 둔 라벨(지금 붙어 있는 것)이 지워졌다.
// 바꾸기(붙이기)도 같아서, 다른 탭이 붙인 라벨을 모르는 채로 덮어썼다.
// 이제 화면은 그 날짜에 자기가 보던 라벨 번호를 같이 보내고(없으면 0), 서버는 회원 줄을 잠근 뒤 지금 라벨과 다르면 409 로 답한다
// @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요. 테스트가 끝나면 사라져요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class DayLabelStaleTests {

    // 스프링이 만들어 둔 가짜 요청 도구를 넣어 달라는 표시(@Autowired)와 그 도구예요.
    @Autowired
    private MockMvc mvc;

    // 주방(서비스)을 직접 부르기 위한 것이에요. 마지막 동시 실행 테스트에서 써요.
    @Autowired
    private CalendarService calendarService;

    // 창고 담당(리포지토리)이에요. 날짜에 지금 어떤 라벨이 붙어 있는지 DB 에서 직접 확인할 때 써요.
    @Autowired
    private DayLabelRepository dayLabelRepository;

    // 도우미: 이 회원의 12월 달력을 읽어서 가지고 있는 라벨들의 번호 목록을 돌려줘요.
    // 가입하면 기본 라벨이 몇 개 만들어져 있어서, 테스트는 그 앞쪽 번호를 골라 써요.
    private List<Number> labelIds(MockHttpSession session) throws Exception {
        // 가짜 GET 요청("보여 주세요")을 /api/calendar?month=2026-12 로 보내고 응답 글자를 받아요.
        String body = mvc.perform(get("/api/calendar").param("month", "2026-12").session(session))
                .andReturn().getResponse().getContentAsString();
        // JSON 에서 labels 목록의 id 들만 뽑아요.
        return JsonPath.read(body, "$.labels[*].id");
    }

    // 도우미: 로그인한 회원의 번호를 /api/auth/me 응답에서 읽어 와요.
    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // 도우미: 날짜에 라벨을 붙이는 가짜 PUT 요청("고쳐 주세요")을 보내요.
    // labelId = 붙일 라벨, previous = 이 화면이 그 날짜에 보던 라벨(없었으면 0)
    private ResultActions set(MockHttpSession session, String date, long labelId, long previous) throws Exception {
        // perform = 가짜 요청 보내기. session = 그 사람으로 로그인한 상태로.
        // contentType 과 content 는 "보내는 내용이 JSON 이고, 내용은 이것"이라는 뜻이에요.
        return mvc.perform(put("/api/day-labels/" + date).session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"labelId\":" + labelId + ",\"previousLabelId\":" + previous + "}"));
    }

    // 도우미: 날짜의 라벨을 떼는 가짜 DELETE 요청("지워 주세요")을 보내요. shown = 화면이 보던 라벨
    private ResultActions clear(MockHttpSession session, String date, long shown) throws Exception {
        return mvc.perform(delete("/api/day-labels/" + date).param("labelId", String.valueOf(shown))
                .session(session).header(HEADER, "fetch"));
    }

    // 도우미: DB 를 직접 들여다봐서 그 날짜에 지금 붙은 라벨 번호를 알려 줘요. 없으면 null 이에요.
    private Long labelOn(long userId, String date) {
        return dayLabelRepository.findByUserIdAndLabelDate(userId, LocalDate.parse(date)).map(DayLabel::getLabelId)
                .orElse(null);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 옛 화면은 자기가 본 적 없는 라벨을 떼거나 바꿀 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 화면이 보던 라벨과 지금 DB 의 라벨이 다르면, 서버는 아무것도 바꾸지 않고 409 로
    //   답해요. 새로 불러온 라벨을 보고 다시 하면 잘 돼요 (CalendarService 의 setDayLabel, clearDayLabel).
    // [왜 이 테스트가 있나요] 없으면 다른 탭에서 붙인 라벨을 옛 탭이 모르고 지워 버리는 실수를 놓쳐요.
    // [따라가 보기]
    //   1) 10일에 a 를 붙이고 b 로 바꿔요. (옛 화면은 아직 a 를 보고 있어요)
    //   2) 옛 화면이 "a 떼기"를 보내면 409 이고 b 가 그대로 남아요.
    //   3) 새로 불러온 b 를 보고 떼면 204 로 잘 돼요.
    @Test
    void anOldCalendarCannotRemoveOrReplaceALabelItNeverSaw() throws Exception {
        // 준비. 가짜 회원을 만들고 로그인해요. 마지막 두 칸은 설문에서 고른 상황과 사용 방식이에요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "dl-stale@example.com", "옛달력", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        // 이 회원의 라벨 번호 세 개를 a, b, c 라고 부를게요.
        List<Number> ids = labelIds(me);
        long a = ids.get(0).longValue();
        long b = ids.get(1).longValue();
        long c = ids.get(2).longValue();

        // 이 화면은 10일에 a 를 보고 있다. 다른 탭이 10일을 b 로 바꿨다
        // (문법) andExpect(status().isOk()) 는 "응답 번호가 200 이어야 한다"는 확인이에요. 다르면 실패해요.
        set(me, "2026-12-10", a, 0).andExpect(status().isOk());
        set(me, "2026-12-10", b, a).andExpect(status().isOk());
        // 옛 화면에서 "a 떼기" → 409, b 는 그대로
        // jsonPath("$.code") 는 응답 JSON 의 code 칸을 읽어서 기대한 이름표와 같은지 봐요.
        clear(me, "2026-12-10", a)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(CalendarRuleException.DAY_LABEL_CHANGED));
        // (문법) assertThat(값).isEqualTo(기대값) 은 "이 값이 기대값과 같아야 한다"는 확인이에요.
        assertThat(labelOn(userId, "2026-12-10")).isEqualTo(b);
        // 옛 화면에서 "c 붙이기"(a 를 c 로 바꾸기) → 409, b 는 그대로
        set(me, "2026-12-10", c, a).andExpect(status().isConflict());
        assertThat(labelOn(userId, "2026-12-10")).isEqualTo(b);

        // 이 화면은 11일에 아무것도 없다고 본다. 다른 탭이 11일에 b 를 붙였다. 옛 화면의 "a 붙이기" → 409
        set(me, "2026-12-11", b, 0).andExpect(status().isOk());
        set(me, "2026-12-11", a, 0).andExpect(status().isConflict());
        assertThat(labelOn(userId, "2026-12-11")).isEqualTo(b);

        // 새로 받아 와서 지금 라벨을 보고 하면 된다 (204 는 잘 됐고 돌려줄 내용은 없다는 뜻이에요)
        clear(me, "2026-12-10", b).andExpect(status().isNoContent());
        assertThat(labelOn(userId, "2026-12-10")).isNull();
        set(me, "2026-12-11", a, b).andExpect(status().isOk());
        assertThat(labelOn(userId, "2026-12-11")).isEqualTo(a);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 이미 원하는 상태면 그대로 성공이다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 다른 탭이 먼저 같은 일을 해서 결과가 이미 같다면, 붙이기는 200 이고 떼기는 204 예요.
    // [왜 이 테스트가 있나요] 없으면 결과가 같은데도 괜히 오류 창이 뜨는 실수를 놓쳐요.
    // [따라가 보기] 12일에 a 를 두 번 붙여도 200, 이미 뗀 라벨을 또 떼도 204 예요.
    @Test
    void alreadyDoneIsFine() throws Exception {
        // 준비. 위 테스트와 같은 방식으로 가짜 회원을 만들고, 회원 번호를 알아 둬요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "dl-same@example.com", "같은일", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        // 이 테스트는 라벨 두 개(a, b)만 써요.
        long a = labelIds(me).get(0).longValue();
        long b = labelIds(me).get(1).longValue();

        // 다른 탭이 먼저 a 를 붙였다. 이 화면(없음을 봄)도 a 를 붙이면 → 200 (결과가 같다)
        set(me, "2026-12-12", a, 0).andExpect(status().isOk());
        set(me, "2026-12-12", a, 0).andExpect(status().isOk());
        // 다른 탭이 먼저 뗐다. 이 화면(b 를 봄)이 떼면 → 204 (이미 없다)
        clear(me, "2026-12-12", a).andExpect(status().isNoContent());
        clear(me, "2026-12-12", b).andExpect(status().isNoContent());
        assertThat(labelOn(userId, "2026-12-12")).isNull();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 화면이 본 것을 보내지 않은 요청은 400 으로 막힌다
    // ------------------------------------------------------------------------------
    // [지키는 약속] "내가 보던 라벨"을 빼고 보낸 요청(예전 화면)은 400 이고, 아무것도 바뀌지 않아요.
    //   (CalendarController 의 setDayLabel, clearDayLabel 이 막아요)
    // [왜 이 테스트가 있나요] 없으면 옛 화면이 비교 없이 덮어쓰는 길이 다시 열려도 모르고 지나가요.
    // [따라가 보기] 1) 13일에 a 를 붙여요. 2) previousLabelId 없이 붙이기, labelId 없이 떼기,
    //   labelId 가 숫자가 아닌 "abc" 인 떼기를 보내요. 3) 모두 400 이고 a 가 그대로예요.
    @Test
    void requestsMustSayWhatTheScreenShowed() throws Exception {
        // 준비. 가짜 회원을 만들고 첫 번째 라벨(a)을 13일에 붙여 둬요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "dl-old@example.com", "예전화면", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        long a = labelIds(me).get(0).longValue();
        set(me, "2026-12-13", a, 0).andExpect(status().isOk());

        // 1) 붙이기 요청에 previousLabelId 칸이 없어요. (문법) isBadRequest() 는 응답 번호 400 이에요.
        mvc.perform(put("/api/day-labels/2026-12-13").session(me).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"labelId\":" + a + "}"))
                .andExpect(status().isBadRequest());
        // 2) 떼기 요청에 labelId 가 아예 없어요.
        mvc.perform(delete("/api/day-labels/2026-12-13").session(me).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        // 3) 떼기 요청의 labelId 가 숫자가 아니에요. 그래도 400 이고, 끝으로 a 가 그대로인지 봐요.
        mvc.perform(delete("/api/day-labels/2026-12-13").param("labelId", "abc").session(me).header(HEADER, "fetch"))
                .andExpect(status().isBadRequest());
        assertThat(labelOn(userId, "2026-12-13")).isEqualTo(a);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 날짜를 두 화면이 같은 순간에 바꾸면 하나만 된다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 같은 날짜에서 a 를 보던 두 화면이 동시에 b 와 c 로 바꾸면, 하나만 성공하고
    //   다른 하나는 409 예요 (10번). 서버가 회원 줄을 잠가서 한 번에 한 요청만 처리하기 때문이에요.
    // [왜 이 테스트가 있나요] 없으면 동시에 눌렀을 때 둘 다 성공하며 한쪽이 조용히 사라지는 실수를 놓쳐요.
    // [따라가 보기] 날짜를 바꿔 가며 10번 되풀이해요. 매번 a 를 붙여 두고 b 로 바꾸기와 c 로 바꾸기를
    //   함께 출발시킨 뒤, 성공이 1개 / 409 가 1개 / 최종 라벨이 b 또는 c 인지 봐요.
    @Test
    void twoScreensChangingTheSameDateAtOnce() throws Exception {
        // 준비. 가짜 회원을 만들고 라벨 세 개(a, b, c)를 정해 둬요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "dl-race@example.com", "동시", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        // 이 회원의 라벨 번호 앞의 세 개를 a, b, c 라고 불러요.
        List<Number> ids = labelIds(me);
        long a = ids.get(0).longValue();
        long b = ids.get(1).longValue();
        long c = ids.get(2).longValue();

        // 같은 일을 10번 되풀이해서 우연히 통과하는 일을 줄여요. 날짜는 매번 하루씩 달라요.
        for (int round = 0; round < 10; round++) {
            LocalDate date = LocalDate.of(2033, 1, 1).plusDays(round);
            // 먼저 그 날짜에 a 를 붙여 둬요. 두 화면 모두 a 를 보고 있는 상황이에요.
            calendarService.setDayLabel(userId, date, a, 0L);
            // 할 일 두 개를 만들어요. (문법) () -> ... 는 "나중에 실행할 짧은 일"이에요(람다).
            List<Callable<Object>> jobs = new ArrayList<>();
            jobs.add(() -> calendarService.setDayLabel(userId, date, b, a));
            jobs.add(() -> calendarService.setDayLabel(userId, date, c, a));
            // Together 가 두 일을 거의 같은 순간에 시작시키고, 결과(성공한 카드 또는 던져진 예외)를 모아 줘요.
            List<Object> results = Together.run(jobs);
            // 성공한 것(DayLabel 카드)의 개수와, 409 예외의 개수를 세요.
            long ok = results.stream().filter(r -> r instanceof DayLabel).count();
            long conflict = results.stream()
                    .filter(r -> r instanceof CalendarRuleException e && e.getStatus().value() == 409).count();
            // as(...) 는 실패했을 때 보여 줄 설명이에요. 성공은 정확히 1개여야 해요.
            assertThat(ok).as("round %d %s", round, results).isEqualTo(1);
            assertThat(conflict).isEqualTo(1);
            // 마지막으로 DB 에 남은 라벨은 이긴 쪽, 곧 b 또는 c 중 하나여야 해요.
            Long now = dayLabelRepository.findByUserIdAndLabelDate(userId, date).map(DayLabel::getLabelId).orElse(null);
            assertThat(now).isIn(b, c);
        }
    }

}

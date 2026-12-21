// ====================================================================================
// 이 파일 한눈에 보기: IcalApiTests.java
// ====================================================================================
// [한마디로]
// "일정 파일"에서 같은 내용을 두 번 넣거나 꺼내도 일정이 복제되지 않는지 점검해요.
// 식당에서 다른 손님의 주문이 섞이지 않는지, 잘못된 단체 주문이 절반만 접수되지는 않는지도 살펴봐요.
//
// [언제 실행되나요]
// IntelliJ 에서 이 클래스를 실행하거나 서버 테스트를 돌릴 때예요. 실제 파일 열기와 다운로드는
// 브라우저의 몫이에요. 여기서는 브라우저가 변환한 일정 목록이 서버에 도착한 뒤를 확인해요.
//
// [앞뒤로 이어지는 파일]
// 이 파일의 MockMvc(가짜 손님) → IcalController → IcalExchange → 연습 장부.
// 응답으로 온 글과 ScheduleRepository 로 다시 읽은 일정 내용을 함께 확인해요.
//
// [이 파일에 나오는 낯선 말]
// - UID 는 파일 속 일정의 고유 이름이에요. 제목을 고쳐도 같은 일정을 알아보기 위해 써요.
// - @Test 는 자동 점검 한 가지예요. andExpect 는 응답을, assertThat 은 꺼낸 값을 예상과 비교해요.
// - 세션(session)은 로그인한 손님을 기억하는 번호표예요. a 와 b 가 서로 다른 번호표를 써요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 실제 파일 교환 코드와 같은 이름의 묶음이에요. 경로의 src/test 가 테스트라는 표시예요.
package com.planner.calendar.ical;

// import 는 테스트 도구를 쓰기 위한 준비예요. StandardCharsets 는 글자를 읽는 방식, Arrays 는 배열을 다뤄요.
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import com.planner.auth.LoginSession;
import com.planner.calendar.ScheduleRepository;
import com.planner.support.TestAccounts;
import tools.jackson.databind.json.JsonMapper;
// import static 으로 get, post, assertThat 등을 짧은 이름으로 불러요.
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// 테스트용 서버 구성을 준비하면서 알림을 끄고 메일 서버 설정을 비워요.
// 가짜 손님과 연습용 DB(데이터베이스)를 준비해 운영 회원의 일정과 섞이지 않게 해요.
@SpringBootTest(properties={"planner.reminders.enabled=false", "spring.mail.host="})
@AutoConfigureMockMvc
@AutoConfigureTestDatabase(replace=AutoConfigureTestDatabase.Replace.ANY)
class IcalApiTests {
    // 공통 요청 주소를 한 번만 적어요. @Autowired 는 스프링이 준비한 도구를 해당 칸에 넣어 줘요.
    static final String PATH = "/api/calendar/ical";
    @Autowired MockMvc mvc;
    @Autowired JsonMapper mapper;
    @Autowired ScheduleRepository schedules;

    // account 는 회원을 준비하고 설문까지 마친 로그인 번호표를 받아요. key 로 회원마다 주소를 다르게 해요.
    MockHttpSession account(String key) throws Exception { return TestAccounts.surveyed(mvc,"ical-" + key + "@example.com","여행","STUDENT","SOLO"); }
    // owner 는 번호표에 저장된 값을 큰 정수(Long)로 읽어 장부를 조회할 때 써요.
    long owner(MockHttpSession s) { return (Long)s.getAttribute(LoginSession.USER_ID); }
    IcalExchange.Row row(String uid) { return new IcalExchange.Row(uid,"개인 일정","2026-12-01","2026-12-02","00:00","23:59",null); }
    // load 는 가져오기 요청 한 번을 보내요. Row... 는 일정을 0개부터 여러 개까지 받을 수 있다는 문법이에요.
    ResultActions load(MockHttpSession s, IcalExchange.Row... rows) throws Exception {
        // 실제 화면처럼 로그인 정보와 요청 표시를 붙이고, 일정 배열을 JSON 글자의 바이트로 바꿔 보내요.
        return mvc.perform(post(PATH).session(s).header(TestAccounts.HEADER,"fetch").contentType("application/json").content(mapper.writeValueAsBytes(rows)));
    }

    // 첫 점검은 가져오기 → 직접 수정 → 같은 목록 다시 가져오기 → 내보내기 순으로 따라가요.
    @Test void privacyAndStableIdentityAcrossRetriesAndReExport() throws Exception {
        var a=account("a"); var b=account("b");
        // 로그인 전 조회는 401, 로그인했어도 변경 요청에 필요한 표시를 빼면 403이 나와야 해요.
        mvc.perform(get(PATH)).andExpect(status().isUnauthorized());
        mvc.perform(post(PATH).session(a).contentType("application/json").content("[]")).andExpect(status().isForbidden());
        // 같은 내용을 한 목록에 두 번 넣어요. $.created 는 응답 맨 위의 created 칸이에요. 생성 1건, 건너뜀 1건을 기대해요.
        load(a,row("external"),row("external")).andExpect(status().isOk()).andExpect(jsonPath("$.created").value(1)).andExpect(jsonPath("$.skipped").value(1));
        // 실제로 저장된 첫 일정을 읽어 나만 보기가 켜져 있는지도 확인해요. 목록의 첫 번호는 0이에요.
        var s=schedules.findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(owner(a),java.time.LocalDate.of(2026,12,1),java.time.LocalDate.of(2026,12,2)).get(0);
        assertThat(s.isPrivateToMe()).isTrue();
        // 다른 회원 b 의 전체 목록은 비어 있어야 하고, a 의 일정 번호를 직접 지정해도 404가 나와야 해요.
        mvc.perform(get(PATH).session(b)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(PATH).session(b).param("scheduleId",s.getId().toString())).andExpect(status().isNotFound());
        // 이번에는 a 가 일반 일정 편집으로 제목을 고치고 메모를 적어요. 큰따옴표 세 개로 여러 줄의 글을 감싸요.
        String changed="""
            {"title":"수정한 제목","revision":0,"date":"2026-12-01","endDate":"2026-12-02","startTime":"00:00","endTime":"23:59","privateToMe":true,"memo":"secret123"}
            """;
        mvc.perform(put("/api/schedules/range/"+s.getId()).session(a).header(TestAccounts.HEADER,"fetch").contentType("application/json").content(changed)).andExpect(status().isOk());
        // 원래의 파일 내용을 다시 보내도 새로 생기거나 방금 입력한 메모가 사라지면 안 돼요.
        load(a,row("external")).andExpect(jsonPath("$.created").value(0));
        var stored=schedules.findByIdAndUserId(s.getId(),owner(a)).orElseThrow();
        assertThat(stored.getMemo()).isEqualTo("secret123");
        // 수정 횟수는 직접 편집한 한 번뿐이고, 내보내는 목록의 첫 항목에도 고친 제목이 있어야 해요.
        assertThat(stored.getRevision()).isEqualTo(1);
        String body=mvc.perform(get(PATH).session(a)).andExpect(jsonPath("$[0].title").value("수정한 제목")).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        // 내보낼 수 없는 메모와 내부 관리용 항목이 응답 글에 섞이지 않았는지 검사해요.
        assertThat(body).doesNotContain("secret123","memo","privateToMe","requestId");
        // 내보낸 것을 다시 넣으면 a 에게는 이미 있던 일정이에요. b 가 같은 외부 일정을 처음 넣는 건 허용해야 해요.
        load(a,mapper.readValue(body,IcalExchange.Row[].class)).andExpect(jsonPath("$.skipped").value(1));
        load(b,row("external")).andExpect(jsonPath("$.created").value(1));
    }

    @Test void timedMidnightRangeSurvivesImportAndExport() throws Exception {
        var user = account("timed");
        load(user, new IcalExchange.Row("timed", "시간 지정", "2026-12-01", "2026-12-01",
                "00:00", "23:59", false)).andExpect(status().isOk());
        mvc.perform(get(PATH).session(user)).andExpect(jsonPath("$[0].allDay").value(false));
    }

    // 두 번째 점검은 사이트에서 직접 만든 일정이에요. 외부에서 가져온 일정과 UID 를 만드는 방식이 달라 따로 확인해요.
    @Test void nativeExportUidIsNotImportedAsANewSchedule() throws Exception {
        var a=account("native");
        // 일반 일정 등록 주소로 먼저 만들어요. isCreated 는 새로 저장했다는 응답 201을 기대해요.
        mvc.perform(post("/api/schedules/range").session(a).header(TestAccounts.HEADER,"fetch").contentType("application/json").content("""
            {"title":"직접 만든 일정","date":"2026-12-01","endDate":"2026-12-01","startTime":"10:00","privateToMe":true}
            """)).andExpect(status().isCreated());
        // 내보낸 응답을 다시 Row 배열로 읽어서 가져와요. 건너뜬 수가 1이어야 해요.
        var body=mvc.perform(get(PATH).session(a)).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        load(a, mapper.readValue(body,IcalExchange.Row[].class)).andExpect(jsonPath("$.skipped").value(1));
    }

    // 세 번째 점검은 여러 건 중 하나라도 잘못되면 먼저 쓴 것까지 취소하는지(롤백)와 요청 한도를 봐요.
    @Test void invalidBatchRollsBackAndLimitsAreEnforcedBeforeWriting() throws Exception {
        var a=account("limits");
        load(a,row("valid"), new IcalExchange.Row("bad","잘못된 기간","2026-12-03","2026-12-02","10:00","11:00",null)).andExpect(status().isBadRequest());
        // 두 번째는 101칸을 같은 값으로 채워요. 중복을 빼기 전부터 한 번에 받을 수 있는 100건을 넘어요.
        var many=new IcalExchange.Row[101]; Arrays.fill(many,row("many")); load(a,many).andExpect(status().isBadRequest());
        // 세 번째는 크기를 딱 한 바이트 넘겨요. JSON 모양을 읽기 전에 크기 오류 413이 나와야 해요.
        mvc.perform(post(PATH).session(a).header(TestAccounts.HEADER,"fetch").contentType("application/json").content(new byte[256*1024+1])).andExpect(status().is(413));
        // 빈 목록 두 번도 각각 400이에요. 이로써 허용된 다섯 번의 시도를 모두 썼어요.
        load(a).andExpect(status().isBadRequest()); load(a).andExpect(status().isBadRequest());
        // 여섯 번째는 정상 일정도 429로 거절돼야 해요. 끝으로 처음의 정상 건까지 포함해 저장된 수가 0인지 확인해요.
        load(a,row("rate")).andExpect(status().isTooManyRequests());
        assertThat(schedules.countByUserId(owner(a))).isZero();
    }

    @Test void trashedEventDoesNotFailTheWholeImport() throws Exception {
        var a=account("trash");
        load(a,row("gone")).andExpect(status().isOk());
        var s=schedules.findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(owner(a),java.time.LocalDate.of(2026,12,1),java.time.LocalDate.of(2026,12,2)).get(0);
        mvc.perform(delete("/api/schedules/"+s.getId()).session(a).header(TestAccounts.HEADER,"fetch").param("revision","0"))
                .andExpect(status().is2xxSuccessful());
        load(a,row("gone"),row("fresh")).andExpect(status().isOk()).andExpect(jsonPath("$.created").value(1))
                .andExpect(jsonPath("$.skipped").value(1)).andExpect(jsonPath("$.trashed").value(1));
        assertThat(schedules.countByUserId(owner(a))).isEqualTo(1);
    }
}

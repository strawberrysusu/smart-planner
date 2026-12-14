// ====================================================================================
// 이 파일 한눈에 보기: CalendarSearchTests.java
// ====================================================================================
// [한마디로]
// 일정 검색의 세 가지 약속을 검증해요. 볼 수 있는 제목만 나오고, 일정이 실제로 걸친 날을 찾을 수 있고,
// 여러 페이지로 넘겨도 정해 둔 순서대로 나오는지 살펴봐요.
//
// [언제 실행되나요]
// IntelliJ 에서 이 클래스를 실행하거나 서버 테스트를 돌릴 때예요. 식당에 연습 손님을 여러 명 보내
// 같은 장부를 보더라도 본인, 동료, 외부인이 각각 받아야 하는 답이 맞는지 확인하는 셈이에요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → MockMvc(가짜 손님) → CalendarSearchController → CalendarSearchService → 연습용 DB.
// 응답은 JSON 이라는 글자로 돌아와요. {"items":[{"title":"산책"}]}에서 제목 한 칸만 꺼내 비교할 수도 있어요.
//
// [이 파일에 나오는 낯선 말]
// - @Test 는 검사 한 가지, assertThat 은 실제 값을 확인하겠다는 말이에요.
// - containsExactly 는 순서와 내용이 모두 같아야 한다는 뜻이고, isEmpty 는 아무것도 없어야 한다는 뜻이에요.
// - 세션은 로그인한 손님이 누군지 기억하는 번호표예요. 같은 검색도 어떤 번호표로 하느냐에 따라 답이 달라져요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 테스트는 src/test 아래에 두고, 검색을 담당하는 코드와 같은 이름의 묶음을 써요.
package com.planner.calendar.search;

// import static 은 요청을 만들고 결과를 확인하는 도구를 바로 이름으로 쓰기 위한 준비예요.
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

// JsonPath 는 응답에서 원하는 칸을 뽑고, TestAccounts 는 연습용 회원을 준비해요.
import com.jayway.jsonpath.JsonPath;
import com.planner.auth.LoginSession;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.support.TestAccounts;
import com.planner.team.Team;
import com.planner.team.TeamMember;
import com.planner.team.TeamMemberRepository;
import com.planner.team.TeamRepository;

// 스프링에서 검색에 필요한 구성과 가짜 손님, 테스트용 장부를 준비해요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
// 테스트마다 장부 작업을 한 묶음으로 두고 끝나면 되돌려요. 다음 검사에 앞의 일정이 섞이지 않게 해요.
@Transactional
class CalendarSearchTests {
    // API 는 요청을 보낼 주소예요. @Autowired 로 가짜 손님과 일정, 팀, 가입 기록 담당자를 받아요.
    private static final String API = "/api/calendar/search";
    @Autowired MockMvc mvc;
    @Autowired ScheduleRepository schedules;
    @Autowired TeamRepository teams;
    @Autowired TeamMemberRepository members;

    // login 은 다른 이름을 줄 때마다 다른 회원으로 가입과 설문을 마친 번호표를 만들어요.
    MockHttpSession login(String name) throws Exception {
        return TestAccounts.surveyed(mvc, "global-search-" + name + "@example.com", name, "STUDENT", "TEAM");
    }
    // id 는 번호표의 회원 번호를 꺼내요. (Long) 은 그 값을 큰 정수로 읽겠다는 표시예요.
    Long id(MockHttpSession session) { return (Long) session.getAttribute(LoginSession.USER_ID); }
    // add 는 항상 밤 10시에 시작하는 일정을 넣어요. hidden 이 true 면 나만 보기예요.
    Schedule add(MockHttpSession who, String date, String endDate, String endTime, String title, boolean hidden) {
        // 끝 날짜나 시각이 없으면 null 로 둬요. saveAndFlush 는 바로 다음 조회에 쓰도록 장부에 변경 사항을 전달해요.
        return schedules.saveAndFlush(new Schedule(id(who), LocalDate.parse(date), endDate == null ? null : LocalDate.parse(endDate),
                LocalTime.of(22, 0), endTime == null ? null : LocalTime.parse(endTime), title, null, hidden, null));
    }

    // read 는 로그인 번호표와 검색 조건으로 조회하고 성공(200)을 확인한 뒤 응답 글을 돌려줘요.
    String read(MockHttpSession who, String... pairs) throws Exception {
        var request = get(API).session(who);
        // "q","소풍","page","1"처럼 이름과 값이 짝이라서 두 칸씩(i += 2) 이동해요.
        for (int i = 0; i < pairs.length; i += 2) request.param(pairs[i], pairs[i + 1]);
        return mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }
    // titles 는 응답 전체($)에서 결과 목록(items)의 모든 항목([*])을 돌며 제목만 꺼내요.
    List<String> titles(String body) { return JsonPath.read(body, "$.items[*].title"); }

    @Test void distinguishesAllDayFromMidnightStart() throws Exception {
        var me = login("midnight");
        var day = LocalDate.of(2031, 7, 10);
        schedules.saveAndFlush(new Schedule(id(me), day, day, LocalTime.MIDNIGHT, LocalTime.of(23, 59), "연차", null, false, null));
        schedules.saveAndFlush(new Schedule(id(me), day, day, LocalTime.MIDNIGHT, LocalTime.of(7, 0), "야간", null, false, null));
        Map<String, Object> allDay = JsonPath.read(read(me, "q", "연차"), "$.items[0]");
        Map<String, Object> timed = JsonPath.read(read(me, "q", "야간"), "$.items[0]");
        assertThat(allDay).containsEntry("allDay", true);
        assertThat(timed).containsEntry("startTime", "00:00").doesNotContainKey("allDay");
    }

    // 첫 번째 검사예요. 나와 동료만 한 팀으로 묶고 외부인도 준비해요.
    @Test void personalAndTeamUseOnlyAuthorizedTitlesAndNeverReturnTrashedRows() throws Exception {
        var me = login("mine"); var peer = login("peer"); var outsider = login("outside");
        var team = teams.saveAndFlush(new Team("검색 팀", "FIND123"));
        members.saveAndFlush(new TeamMember(team.getId(), id(me)));
        var membership = members.saveAndFlush(new TeamMember(team.getId(), id(peer)));
        // 내 비공개 일정, 동료의 비공개·공개 일정, 외부인 일정을 서로 다른 제목으로 만들어요.
        add(me, "1999-03-01", null, null, "내 비밀", true);
        add(peer, "2039-03-01", null, null, "동료의 숨은 제목", true);
        add(peer, "2039-03-02", null, null, "Team%_", false);
        add(outsider, "2039-03-01", null, null, "외부 일정", false);
        // 내 일정 하나를 휴지통으로 옮겨요. 장부에 줄이 남아 있어도 일반 검색에는 나오면 안 돼요.
        var trash = add(me, "2039-03-03", null, null, "삭제 일정", false);
        trash.moveToTrash(LocalDateTime.now()); schedules.flush();
        // 개인 검색에는 내 제목만, 팀 검색에는 동료의 비공개 제목을 가린 목록이 나와야 해요.
        assertThat(titles(read(me))).containsExactly("내 비밀");
        assertThat(titles(read(me, "scope", "team"))).containsExactly("내 비밀", "비공개 일정", "Team%_");
        // "숨은"이라는 단어로 동료의 원제를 추측할 수 없어야 해요. 날짜로 찾으면 가려진 한 건은 보여요.
        assertThat(titles(read(me, "scope", "team", "q", "숨은"))).isEmpty();
        var masked = read(me, "scope", "team", "q", "2039-03-01");
        assertThat(titles(masked)).containsExactly("비공개 일정");
        // 첫 항목의 번호는 비어 있고 정한 여섯 칸만 있어야 해요. 다른 정보가 딸려 나오면 실패예요.
        Map<String,Object> row = JsonPath.read(masked, "$.items[0]");
        assertThat(row).containsEntry("id", null).containsOnlyKeys("id", "title", "date", "ownerId", "matchDate", "startTime");
        // 같은 조건으로 주인인 동료가 검색하면 자기 원제목을 볼 수 있어야 해요.
        assertThat(titles(read(peer, "scope", "team", "q", "숨은"))).containsExactly("동료의 숨은 제목");
        // 영문 대소문자는 구분하지 않아요. % 기호를 넣어도 그 글자가 있는 제목만 찾아야 해요.
        assertThat(titles(read(me, "scope", "team", "q", "tEAM%_"))).containsExactly("Team%_");
        assertThat(titles(read(me, "scope", "team", "q", "%"))).containsExactly("Team%_");
        // 휴지통 일정은 날짜로도 안 보여야 해요. 외부인이 팀 번호를 적어 보내도 팀원이 될 수 없어요.
        assertThat(titles(read(me, "q", "2039-03-03"))).isEmpty();
        assertThat(titles(read(outsider, "scope", "team", "teamId", team.getId().toString()))).isEmpty();
        // 동료의 가입 기록을 지우고 다시 읽어요. 검색할 때마다 지금 팀원인지 확인하는지 살펴봐요.
        members.delete(membership); members.flush();
        assertThat(titles(read(me, "scope", "team"))).containsExactly("내 비밀");
    }

    @Test void searchesOnlyVisibleMemosAndAddressesAcrossYears() throws Exception {
        var me = login("reader"); var peer = login("author");
        var team = teams.saveAndFlush(new Team("공유 팀", "MEMO123"));
        members.saveAndFlush(new TeamMember(team.getId(), id(me)));
        members.saveAndFlush(new TeamMember(team.getId(), id(peer)));
        add(me, "1999-05-01", null, null, "옛 일정", true)
                .applyDetails(new Schedule.Details("Cafe%_", false, "서울역", null, null));
        add(peer, "2040-05-01", null, null, "공개", false)
                .applyDetails(new Schedule.Details("혼자만", false, "Busan역", null, null));
        add(peer, "2041-05-01", null, null, "공유", false)
                .applyDetails(new Schedule.Details("Cafe%_", true, null, null, null));
        add(peer, "2042-05-01", null, null, "숨김", true)
                .applyDetails(new Schedule.Details("Cafe%_", true, "Busan역", null, null));
        schedules.flush();
        assertThat(titles(read(me, "q", "cAFE%_"))).containsExactly("옛 일정");
        assertThat(titles(read(me, "q", "서울"))).containsExactly("옛 일정");
        assertThat(titles(read(me, "scope", "team", "q", "Cafe"))).containsExactly("옛 일정", "공유");
        assertThat(titles(read(me, "scope", "team", "q", "busan"))).containsExactly("공개");
        assertThat(titles(read(me, "scope", "team", "q", "혼자만"))).isEmpty();
        assertThat(titles(read(peer, "scope", "team", "q", "혼자만"))).containsExactly("공개");
    }

    // 두 번째 검사는 연말과 새해 사이예요. 오래 이어진 일정, 야간 일정, 자정에 딱 끝난 일정을 만들어요.
    @Test void inclusiveRangeAndDateTermIntersectAndNavigateToActuallyOccupiedDay() throws Exception {
        var me = login("dates");
        add(me, "2031-12-01", "2032-01-02", "00:00", "묵은 기간", false);
        add(me, "2031-12-31", null, "06:00", "야간", false);
        // 종료일을 따로 적어도, 끝 시각만 적어도 1월 1일 00시 종료라면 새해에는 시간이 남지 않아요.
        add(me, "2031-12-31", null, "00:00", "자정 종료", false);
        add(me, "2031-12-31", "2032-01-01", "00:00", "명시 자정 종료", false);
        add(me, "2032-01-02", null, null, "이후", false);
        // 1일을 검색하면 실제로 1일에 걸친 두 건만 나와야 해요. 둘 다 시작일은 작년이어도 이동 날짜는 1일이에요.
        var day = read(me, "q", "2032-01-01");
        assertThat(titles(day)).containsExactly("묵은 기간", "야간");
        assertThat(JsonPath.<List<String>>read(day, "$.items[*].matchDate")).containsOnly("2032-01-01");
        // 1월 중 2일부터 찾으면 "이후"만 남아요. 1월 1일을 작년 안에서 찾으면 겹치는 날이 없어요.
        assertThat(titles(read(me, "q", "2032-01", "from", "2032-01-02"))).containsExactly("이후");
        assertThat(titles(read(me, "q", "2032-01-01", "to", "2031-12-31"))).isEmpty();
        // 검색 시작과 끝을 같은 날로 지정해도 그날 새벽에 걸친 "야간"을 찾아야 해요.
        assertThat(titles(read(me, "q", "야간", "from", "2032-01-01", "to", "2032-01-01"))).containsExactly("야간");
    }

    // 세 번째 검사는 페이지 순서와 입력 제한이에요. A 는 멀리 과거에, B 와 C 는 같은 미래 날짜와 시각에 둬요.
    @Test void stablePagesAcrossYearsAndBoundedInput() throws Exception {
        var me = login("pages");
        add(me, "1999-01-01", null, null, "A", false);
        add(me, "2099-01-01", null, null, "B", false);
        add(me, "2099-01-01", null, null, "C", false);
        // 두 건씩 나눠서 0번 페이지에 A·B, 1번에 C 가 있어야 중복이나 누락이 없어요.
        var p0 = read(me, "page", "0", "size", "2"); var p1 = read(me, "page", "1", "size", "2");
        assertThat(titles(p0)).containsExactly("A", "B");
        assertThat(titles(p1)).containsExactly("C");
        // hasNext 는 다음 페이지가 있는지를 말해요. 첫 장만 참이고 마지막 장은 거짓이어야 해요.
        assertThat(JsonPath.<Boolean>read(p0,"$.hasNext")).isTrue();
        assertThat(JsonPath.<Boolean>read(p1,"$.hasNext")).isFalse();
        // 크기, 페이지 번호, 범위, 검색어 길이와 날짜가 잘못된 요청을 하나씩 보내요.
        // 예를 들어 2031년에는 2월 29일이 없어요. 이런 요청은 모두 400을 받아야 해요.
        for (var input : List.of(get(API).param("size", "51"), get(API).param("size", "0"), get(API).param("page", "-1"),
                get(API).param("page", "10001"), get(API).param("scope", "other"), get(API).param("q", "x".repeat(101)),
                get(API).param("from", "2031-02-29"), get(API).param("from", "2031-03-01").param("to", "2031-02-28")))
            mvc.perform(input.session(me)).andExpect(status().isBadRequest());
        // 로그인 번호표를 빼면 조건이 멀쩡해도 401(로그인이 필요해요)이 나와야 해요.
        mvc.perform(get(API)).andExpect(status().isUnauthorized());
    }
}

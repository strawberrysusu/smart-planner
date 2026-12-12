// ====================================================================================
// 이 파일 한눈에 보기: RangeMonthQueryTests.java
// ====================================================================================
// [한마디로]
// "한 달 달력"을 그릴 때, 며칠에 걸친 일정(기간 일정)이 그 달에 실제로 걸쳐 있는 경우만 골라
// 오는지 확인하는 테스트예요. 식당으로 치면, 1월 예약표를 뽑을 때 12월에 시작해서 1월까지
// 이어지는 단체 예약은 넣고, 1월 1일 0시에 딱 끝나는 예약은 빼는지 점검하는 거예요.
//
// [왜 필요한가요]
// 기간 일정이 생기면서 "시작일이 이달인 일정"만 가져오면 안 되게 됐어요. 지난달에 시작해서
// 이달로 넘어오는 일정을 빠뜨리거나, 반대로 이달에 하나도 안 걸친 일정을 보여 주면 달력이 틀려요.
// 팀원에게 나만 보기 일정이 새는지, 라벨이 엉뚱한 달에 나오는지도 해가 바뀌는 달에서 함께 봐요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - ScheduleRepository 의 findForMonth 가 요청한 회원들의 일정 중 그 달과 실제로 겹치는 것만
//   돌려줘요. (기간 일정, 끝 시각이 다음 날로 넘어가는 야간 일정 포함)
// - 내 달력과 팀 달력이 해가 바뀌는 달(2026년 12월과 2027년 1월)에도 기간 일정을 올바르게
//   보여 주고, 팀원에게는 나만 보기 일정의 제목, 번호, 라벨을 숨겨요.
//
// [사이트에서 언제 실행되나요]
// 사이트에서는 실행되지 않아요. 테스트(src/test 폴더)에서만 돌아요. 가짜 요청이 부르는 주소
// (/api/calendar, /api/teams/calendar)는 사이트에서 달력의 달을 넘길 때 서버에 가는 요청이에요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [앞뒤로 이어지는 파일]
// 이 파일 → ScheduleRepository(일정 창고 담당), Schedule(일정 카드), 서버의 CalendarController
// (내 달력)와 TeamController(팀 달력). 가입과 로그인은 TestAccounts 가 해 줘요.
//
// [이 파일에 나오는 낯선 말]
// - 기간 일정: 시작일과 종료일(endDate)이 있어서 며칠에 걸친 일정이에요.
// - 나만 보기(privateToMe): 팀원에게는 제목이 가려지는 일정이에요.
// - 라벨: 날짜에 붙이는 색깔 이름표예요. (예: "정신과")
// - @Transactional: 이 테스트에서 DB 에 넣은 것은 테스트가 끝나면 모두 되돌려져요.
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - JsonPath: JSON 안에서 "$.schedules[0]" 처럼 길을 적어 원하는 값을 꺼내는 도구예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.calendar 폴더(패키지)에 있어요. 일정과 달력에 관한 코드를 모아 둔 곳이에요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요. (static 은 이름만으로 바로 쓰게 해 줘요)
// - HEADER: 문지기를 통과하려고 요청에 붙이는 표시의 이름 (TestAccounts 에 있어요)
// - assertThat: "이 값이 이래야 한다"고 확인하는 도구 (AssertJ)
// - get, post, put: 가짜 GET, POST, PUT 요청을 만드는 도구
// - status: 응답의 상태 코드를 확인하는 도구
// - LocalDate, LocalTime: 날짜(2027-01-01)와 시각(23:59)을 담는 자바 기본 도구
// - MockHttpSession: 테스트용 가짜 세션(입장 번호표 보관함)
// - @Transactional: 위의 낯선 말에 적은 "끝나면 되돌리기" 이름표
// - JsonPath: JSON 에서 값을 꺼내는 도구
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;
import com.planner.support.TestAccounts;

// @SpringBootTest 는 "테스트할 때 스프링을 통째로 켜 달라"는 이름표예요.
@SpringBootTest
// "가짜 요청 도구(MockMvc)를 준비해 달라"는 이름표예요.
@AutoConfigureMockMvc
// "진짜 DB 대신 임시 DB(H2)를 쓰라"는 이름표예요.
@AutoConfigureTestDatabase
class RangeMonthQueryTests {

    // @Autowired 는 "스프링이 만들어 둔 객체를 여기에 넣어 달라"는 이름표예요.
    // mvc 는 가짜 요청을 보내는 도구, repository 는 일정을 DB 에서 꺼내고 넣는 창고 담당이에요.
    @Autowired private MockMvc mvc;
    @Autowired private ScheduleRepository repository;

    // ------------------------------------------------------------------------------
    // save: 일정 하나를 DB 에 곧바로 넣기
    // ------------------------------------------------------------------------------
    // [하는 일] 가짜 요청을 거치지 않고, 창고 담당(repository)에게 일정 카드를 바로 저장시켜요.
    // [받는 것] owner = 일정 주인의 회원 번호, date = 시작일, endDate = 종료일(없으면 null),
    // start = 시작 시각, end = 끝 시각(없으면 null), title = 제목. 날짜와 시각은 "2027-01-01" 같은 글자예요.
    private Schedule save(long owner, String date, String endDate, String start, String end, String title) {
        // saveAndFlush 는 저장하고 곧바로 DB 에 반영하라는 뜻이에요. 바로 이어서 조회해도 보이게 해요.
        // (문법) 조건 ? A : B 는 "조건이 맞으면 A, 아니면 B"예요. 종료일과 끝 시각이 없으면 null 을 넣어요.
        // 뒤의 null, false, null 은 순서대로 알림 분, 나만 보기 아님, 요청 이름표 칸이에요.
        return repository.saveAndFlush(new Schedule(owner, LocalDate.parse(date),
                endDate == null ? null : LocalDate.parse(endDate), LocalTime.parse(start),
                end == null ? null : LocalTime.parse(end), title, null, false, null));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 그 달에 실제로 걸친 일정만, 요청한 회원들 것만 돌려준다
    // ------------------------------------------------------------------------------
    // [지키는 약속] findForMonth 는 지난달에 시작한 기간 일정, 지난달 밤에 시작해서 자정을 넘기는
    // 일정, 이달에 시작한 일정을 모두 가져와요. 이달에 걸치지 않는 것(1일 0시에 끝남, 이미 끝남, 아직
    // 시작 전, 끝 시각 없음, 요청하지 않은 사람 것)은 빼요. 결과는 날짜, 시작 시각, 번호 순서예요.
    // [왜 이 테스트가 있나요] 경계(1일 0시에 딱 끝나는 일정, 23:59 에 끝나는 일정)에서 하루씩
    // 틀리기 쉬워서, 경계 값을 하나씩 넣어 두고 확인해요.
    // [따라가 보기]
    //   1) 회원 a, b, 그리고 요청하지 않을 outsider 의 일정을 열 개 저장해요.
    //   2) a 와 b 를 요청하면 4개만, 2027년 1월 기준으로 날짜 순서대로 나와요.
    //   3) a 만 요청하면 그중 a 의 것 2개만 나와요. 아무도 요청하지 않으면 빈 목록이에요.
    // @Test 는 "이 메서드는 테스트"라는 이름표예요. 위의 @Transactional 덕분에 넣은 일정은 끝나면 사라져요.
    @Test
    @Transactional
    void repositoryUnionsOnlyActualOverlapsForRequestedOwners() {
        // 가짜 회원 번호 세 개예요. a 와 b 는 같은 팀이라고 보고 같이 조회하고, outsider 는 팀 밖이에요.
        long a = 89001L, b = 89002L, outsider = 89003L;
        // 조회할 달은 2027년 1월(1일부터 31일까지)이에요.
        LocalDate first = LocalDate.of(2027, 1, 1), last = LocalDate.of(2027, 1, 31);
        // 이달에 걸치는 일정 네 개예요. 이름 뒤의 설명이 왜 포함되는지예요.
        // max: 2026-01-01 부터 2027-01-01 까지 366일(기간 일정의 최대 길이). 1일 23:59 에 끝나서 포함돼요.
        var max = save(a, "2026-01-01", "2027-01-01", "00:00", "23:59", "최대 366일");
        // shared: b 의 일정. 1월 2일까지 이어져요.
        var shared = save(b, "2026-11-10", "2027-01-02", "12:00", "00:00", "1월 1일까지");
        // legacy: 종료일 없이 12/31 23:00 에 시작해 다음 날 06:00 에 끝나는 예전 방식의 야간 일정이에요.
        var legacy = save(a, "2026-12-31", null, "23:00", "06:00", "기존 야간");
        // local: 이달 31일에 시작해서 다음 달로 넘어가요.
        var local = save(b, "2027-01-31", "2027-02-05", "00:00", "23:59", "월말 시작");
        // 아래 다섯 개는 1월에 걸치지 않아서 결과에 나오면 안 돼요. 변수에 담지 않고 저장만 해 둬요.
        // 1월 1일 0시에 끝나는 일정은 1월에 속하지 않아요.
        save(a, "2026-12-20", "2027-01-01", "14:00", "00:00", "1월에는 안 보임");
        // 야간 일정이 정확히 자정에 끝나는 것도 1월에 속하지 않아요.
        save(a, "2026-12-31", null, "23:00", "00:00", "기존 자정");
        // 끝 시각이 없는 12/31 일정은 다음 날로 넘어가지 않아요.
        save(a, "2026-12-31", null, "15:00", null, "끝 시각 없음");
        // 12/31 에 이미 끝난 기간 일정이에요.
        save(a, "2026-01-01", "2026-12-31", "00:00", "23:59", "이미 끝남");
        // 2월 1일에 시작하는 일정은 아직 시작하지 않았어요.
        save(a, "2027-02-01", "2027-02-03", "00:00", "23:59", "아직 시작하지 않음");
        // 요청하지 않은 사람의 일정이에요.
        save(outsider, "2026-12-25", "2027-01-05", "00:00", "23:59", "팀 밖");

        // 확인 1. a 와 b 를 조회하면 네 개가 날짜 순서로 나와요. extracting(Schedule::getId)는 일정에서
        // 번호만 뽑아서 비교하겠다는 뜻이고, containsExactly 는 "정확히 이것만, 이 순서로"예요.
        assertThat(repository.findForMonth(List.of(a, b), first, last)).extracting(Schedule::getId)
                .containsExactly(max.getId(), shared.getId(), legacy.getId(), local.getId());
        // 확인 2. a 만 조회하면 a 의 것만 나와요.
        assertThat(repository.findForMonth(List.of(a), first, last)).extracting(Schedule::getId)
                .containsExactly(max.getId(), legacy.getId());
        // 확인 3. 조회할 회원이 없으면 빈 목록이에요.
        assertThat(repository.findForMonth(List.of(), first, last)).isEmpty();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 내 달력과 팀 달력이 해가 바뀌는 달에도 기간 일정과 비공개를 올바르게 보여 준다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 2026년 11월에 시작해 2027년 1월 이후까지 이어지는 일정이 11월, 12월, 1월 달력에
    // 모두 나와요. 1월 1일 0시에 끝나는 일정은 1월에 나오지 않고, 2월 1일 0시에 끝나는 일정은
    // 2월에 나오지 않아요. 팀원에게는 나만 보기 일정이 "비공개 일정"으로 보이고 번호와 라벨이 숨겨져요.
    // [왜 이 테스트가 있나요] 위의 창고 담당 테스트가 통과해도 실제 요청의 응답(내 달력, 팀 달력)에서
    // 제목이나 라벨이 새거나 달이 어긋날 수 있어서, 화면이 받는 응답 그대로 확인해요.
    // [따라가 보기]
    //   1) 주인과 동료를 한 팀으로 만들고, 주인이 일정 네 개와 라벨 세 개를, 동료가 일정 하나를 만들어요.
    //   2) 주인의 1월 달력에는 "연말 여행", "개인 상담", "기존 야간" 세 개가 나와요.
    //   3) 동료가 보는 주인의 1월 달력에는 "개인 상담" 대신 "비공개 일정"이 나오고, 11/23 라벨만 보여요.
    @Test
    void personalAndTeamApisPreserveOriginAndPrivacyAcrossYearBoundary() throws Exception {
        // 준비 1단계. 설문까지 마친 두 사람을 만들어요. "TEAM" 은 팀으로 쓰겠다는 설문 답이에요.
        var owner = TestAccounts.surveyed(mvc, "month-range-owner@example.com", "주인", "STUDENT", "TEAM");
        var peer = TestAccounts.surveyed(mvc, "month-range-peer@example.com", "동료", "STUDENT", "TEAM");
        // 준비 2단계. 주인이 팀을 만들면(201) 응답에 초대 코드가 들어 있어요. 동료가 그 코드로 들어와요(200).
        String created = postJson(owner, "/api/teams", "{\"name\":\"범위\"}", 201);
        String code = JsonPath.read(created, "$.team.inviteCode");
        postJson(peer, "/api/teams/join", "{\"inviteCode\":\"" + code + "\"}", 200);
        // 준비 3단계. 일정을 만들어요. add 의 마지막 칸이 true 면 나만 보기예요. 반환값은 일정 번호예요.
        // visible 은 공개 기간 일정, hidden 은 나만 보기 기간 일정(2월 1일 0시에 끝나요)이에요.
        long visible = add(owner, "2026-11-23", "2027-01-01", "00:00", "23:59", "연말 여행", false);
        long hidden = add(owner, "2026-11-24", "2027-02-01", "09:00", "00:00", "개인 상담", true);
        // 1월 1일 0시에 끝나서 1월에는 나오면 안 되는 일정이에요. 번호는 안 써서 변수에 담지 않아요.
        add(owner, "2026-12-01", "2027-01-01", "10:00", "00:00", "12월에 끝", false);
        // 종료일 없는 예전 방식의 야간 일정(12/31 22:00 에서 다음 날 06:00)이에요.
        add(owner, "2026-12-31", null, "22:00", "06:00", "기존 야간", false);
        // 동료의 일정이에요. 2027-01-18 에 시작해서 3월 1일까지 이어져요.
        long peerId = add(peer, "2027-01-18", "2027-03-01", "09:00", "08:00", "동료 일정", false);

        // 준비 4단계. 11월 달력을 읽어서 주인이 쓸 수 있는 라벨 두 개의 번호를 꺼내요.
        // 첫째를 publicLabel, 둘째를 privateLabel 이라고 불러요. 라벨은 날짜에 붙이는 색깔 이름표예요.
        String nov = readMonth(owner, "/api/calendar", "2026-11");
        int publicLabel = JsonPath.read(nov, "$.labels[0].id"), privateLabel = JsonPath.read(nov, "$.labels[1].id");
        // 11/23(공개 일정이 시작하는 날)에 첫째 라벨을, 11/24(나만 보기 일정이 시작하는 날)와
        // 11/25 에 둘째 라벨을 붙여요. 11/25 는 원래 주석에 "겹치는 일정이 없는 날짜"라고 적혀 있어요.
        labelDay(owner, "2026-11-23", publicLabel);
        labelDay(owner, "2026-11-24", privateLabel);
        labelDay(owner, "2026-11-25", privateLabel); // 겹치는 일정이 없는 날짜

        // 확인 1. 주인의 2027년 1월 달력이에요. schedules 가 일정 목록이고, 제목이 정해진 순서로 세 개예요.
        // "12월에 끝"은 1월 1일 0시에 끝나므로 빠져 있어야 해요.
        String personal = readMonth(owner, "/api/calendar", "2027-01");
        List<Map<String, Object>> own = JsonPath.read(personal, "$.schedules");
        assertThat(own).extracting(s -> s.get("title")).containsExactly("연말 여행", "개인 상담", "기존 야간");
        // 확인 2. 첫 일정은 달이 바뀌어도 원래 시작일, 종료일, 시각 그대로 보여요. 달력이 날짜를 잘라 내지 않는다는 약속이에요.
        assertThat(own.get(0)).containsEntry("date", "2026-11-23").containsEntry("endDate", "2027-01-01")
                .containsEntry("startTime", "00:00").containsEntry("endTime", "23:59");
        // 확인 3. 번호도 만든 일정과 같아요. id 는 아래에 있는 도우미로 Map 에서 번호를 꺼내요.
        assertThat(id(own.get(0))).isEqualTo(visible);
        assertThat(id(own.get(1))).isEqualTo(hidden);
        // 확인 4. 1월 달력의 날짜 라벨은 11/23 과 11/24 만이에요. 11/25 라벨은 나오지 않아요.
        // containsExactlyInAnyOrder 는 "이것들만, 순서는 상관없이"예요.
        assertThat(JsonPath.<List<String>>read(personal, "$.dayLabels[*].date"))
                .containsExactlyInAnyOrder("2026-11-23", "2026-11-24");
        // 확인 5. 2월 달력은 일정이 없어요. 나만 보기 일정이 2월 1일 0시에 끝나기 때문이에요.
        assertThat(JsonPath.<List<?>>read(readMonth(owner, "/api/calendar", "2027-02"), "$.schedules")).isEmpty();
        // 확인 6. 11월 달력에는 11월에 걸친 두 일정만 나와요. 12월 달력에는 네 개 모두 나와요.
        assertThat(JsonPath.<List<String>>read(nov, "$.schedules[*].title")).containsExactly("연말 여행", "개인 상담");
        assertThat(JsonPath.<List<String>>read(readMonth(owner, "/api/calendar", "2026-12"), "$.schedules[*].title"))
                .containsExactly("연말 여행", "개인 상담", "12월에 끝", "기존 야간");

        // 확인 7. 이번에는 동료가 팀 달력의 2027년 1월을 봐요. members[0] 이 주인의 칸이에요.
        // 제목은 "개인 상담"이 "비공개 일정"으로 바뀌어 보여요.
        String team = readMonth(peer, "/api/teams/calendar", "2027-01");
        List<Map<String, Object>> others = JsonPath.read(team, "$.members[0].schedules");
        assertThat(others).extracting(s -> s.get("title")).containsExactly("연말 여행", "비공개 일정", "기존 야간");
        // 확인 8. 공개 일정은 번호가 보여요. 비공개 일정은 번호가 비어(null) 있고 날짜 범위만 보여요.
        assertThat(id(others.get(0))).isEqualTo(visible);
        assertThat(others.get(1).get("id")).isNull();
        assertThat(others.get(1)).containsEntry("date", "2026-11-24").containsEntry("endDate", "2027-02-01");
        // 확인 9. 응답 글자 전체에 "개인 상담"이라는 제목이 들어 있지 않아요.
        assertThat(team).doesNotContain("개인 상담");
        // 확인 10. 팀원에게 보이는 날짜 라벨은 공개 일정이 시작하는 11/23 하나뿐이고, 라벨 목록에도
        // 그 라벨 하나만 있어요. 나만 보기 일정의 시작일에 붙인 라벨은 숨겨져요.
        assertThat(JsonPath.<List<String>>read(team, "$.members[0].dayLabels[*].date")).containsExactly("2026-11-23");
        assertThat(JsonPath.<List<Integer>>read(team, "$.members[0].labels[*].id")).containsExactly(publicLabel);
        // 확인 11. members[1] 은 동료 본인이에요. 동료의 일정 번호가 맞아요.
        assertThat(id(JsonPath.read(team, "$.members[1].schedules[0]"))).isEqualTo(peerId);
        // 확인 12. 팀 달력의 2월에는 주인의 일정이 없어요.
        assertThat(JsonPath.<List<?>>read(readMonth(peer, "/api/teams/calendar", "2027-02"), "$.members[0].schedules"))
                .isEmpty();
        // 확인 13. 주인이 자기 팀 달력을 열면 나만 보기 일정도 번호가 보여요. 숨기는 대상은 남이에요.
        String asOwner = readMonth(owner, "/api/teams/calendar", "2027-01");
        assertThat(id(JsonPath.read(asOwner, "$.members[0].schedules[1]"))).isEqualTo(hidden);
    }

    // ------------------------------------------------------------------------------
    // add: 일정 만들기 요청을 보내고 일정 번호 받기
    // ------------------------------------------------------------------------------
    // [받는 것] who = 만드는 사람, date, endDate(없으면 null), start, end = 날짜와 시각 글자,
    // title = 제목, hidden = 나만 보기 여부  [돌려주는 것] 새로 만들어진 일정의 번호
    private long add(MockHttpSession who, String date, String endDate, String start, String end,
            String title, boolean hidden) throws Exception {
        // 종료일이 있으면 JSON 에 끼워 넣을 조각(,"endDate":"...")을 만들고, 없으면 빈 글자예요.
        String range = endDate == null ? "" : ",\"endDate\":\"" + endDate + "\"";
        // (문법) """ 로 둘러싼 것은 여러 줄 글자예요. .formatted(...) 가 %s 자리에 값을 차례로 넣어 줘요.
        String json = """
                {"date":"%s", "startTime":"%s", "endTime":"%s", "title":"%s", "privateToMe":%s %s}
                """.formatted(date, start, end, title, hidden, range);
        // 일정을 만드는 요청을 보내요. 201(새로 만들었어요)이 와야 해요. 응답의 id 를 Number 로 읽어 long 으로 돌려줘요.
        Number id = JsonPath.read(postJson(who, "/api/schedules", json, 201), "$.id");
        return id.longValue();
    }

    // 응답의 일정 한 개(Map)에서 번호를 꺼내 long 으로 돌려줘요. JSON 숫자는 종류가 제각각이라 Number 로 받아요.
    private long id(Map<String, Object> schedule) {
        return ((Number) schedule.get("id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // labelDay: 날짜에 라벨 붙이기
    // ------------------------------------------------------------------------------
    // 날짜(예: 2026-11-23)에 라벨을 붙이는 요청(PUT /api/day-labels/날짜)을 보내요. 200 이 와야 해요.
    // previousLabelId 0 은 "그 날짜에 전에 붙어 있던 라벨이 없다"는 뜻으로 보내는 값이에요.
    private void labelDay(MockHttpSession who, String date, int labelId) throws Exception {
        mvc.perform(put("/api/day-labels/" + date).session(who).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"labelId\":" + labelId + ",\"previousLabelId\":0}"))
                .andExpect(status().isOk());
    }

    // ------------------------------------------------------------------------------
    // readMonth: 달력 한 달 치 읽기
    // ------------------------------------------------------------------------------
    // path 는 내 달력(/api/calendar) 또는 팀 달력(/api/teams/calendar) 주소, month 는 "2027-01" 같은 글자예요.
    // 주소 뒤에 ?month=... 를 붙여 GET 으로 읽고, 200 이 오면 응답 글자를 돌려줘요. GET 은 읽기만 해서
    // 문지기 통과 표시(머리글)를 붙이지 않아요.
    private String readMonth(MockHttpSession who, String path, String month) throws Exception {
        return mvc.perform(get(path).session(who).param("month", month)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    // ------------------------------------------------------------------------------
    // postJson: JSON 내용을 실어 POST 요청 보내기
    // ------------------------------------------------------------------------------
    // 요청에 세션과 문지기 통과 표시를 붙이고, JSON 글자(body)를 실어 보내요. 상태 코드가 statusCode 와
    // 다르면 테스트가 실패하고, 맞으면 응답 글자를 돌려줘요.
    private String postJson(MockHttpSession who, String path, String body, int statusCode) throws Exception {
        return mvc.perform(post(path).session(who).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(statusCode)).andReturn().getResponse().getContentAsString();
    }
}

// ====================================================================================
// 이 파일 한눈에 보기: CollabApiTests.java
// ====================================================================================
// [한마디로]
// 같은 팀 사람끼리 "회의에 초대하기", "초대에 답하기", "모두가 비는 시간 찾기", "부재중 표시"를
// 할 때 서버가 약속대로 움직이는지 확인하는 테스트예요. 식당으로 치면, 가짜 손님 네 명(주최자,
// 초대받는 팀원, 다른 팀원, 다른 팀 사람)을 보내서 "남의 일정 제목이 새어 나가지 않는지"까지
// 미리 점검하는 일이에요.
//
// [왜 필요한가요]
// 이 기능은 남의 일정을 건드리는 기능이에요. 약속이 깨지면 다른 사람의 비공개 일정 제목이나
// 사유가 보이거나, 팀이 아닌 사람이 초대를 받거나 답할 수 있어요. 그 실수를 코드를 고칠 때마다
// 사람이 손으로 확인하기는 어려워서 테스트로 남겨 둬요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 초대는 일정 주인이 같은 팀 사람에게만 보낼 수 있고, 답장은 초대받은 본인만 해요(아니면 404 예요).
// - 초대받은 사람의 받은함에는 일정 제목, 이메일, 사유가 담기지 않아요.
// - 답장을 받아들여도 초대받은 사람의 달력에 일정이 새로 생기지는 않아요.
// - 팀을 나갔다가 다시 들어오면 예전 초대는 되살아나지 않아요.
// - 부재중 표시는 "겹침이 있다/없다"만 알려 주고, 제목은 알려 주지 않아요.
// - 수락한 회의는 비는 시간에서 빠지지만, 거절했거나 휴지통에 간 회의는 빠지지 않아요.
// - 자정을 넘기는 일정, 끝나는 시각이 없는 일정, 끝 시각이 딱 맞닿는 경우의 시간 계산
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [사이트에서 언제 실행되나요]
// 사이트에서는 실행되지 않아요. 테스트(src/test 폴더)에서만 돌아요. 확인하는 서버 쪽 주소는
// 화면의 "팀 일정 도구"(frontend/src/review/TeamToolsPanel.tsx)가 부르는 것과 같아요.
// 그 화면에서 받은 초대에 답장하기, 부재중 표시하기, 가능한 시간 보기, 충돌 확인하기,
// 팀원 초대하기를 누르면 이 파일이 확인하는 주소들이 불려요.
//
// [앞뒤로 이어지는 파일]
// 이 테스트 → 서버의 CollabController(주문 받는 직원) → CollabService(주방)
// → MeetingInvite(초대 카드), AwayMarker(부재중 표시 카드), MeetingWindow(일정이 차지하는 시간대)
// 준비 단계에서는 TeamService(팀 만들기와 들어가기), TestAccounts(가입과 로그인)를 써요.
//
// [이 파일에 나오는 낯선 말]
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을 짝지어 적어요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 200 잘 됐어요 / 400 보낸 내용이 잘못됐어요 /
//   401 로그인이 필요해요 / 404 그런 것이 없어요
// - JdbcTemplate: DB 에 SQL 을 직접 보내는 스프링 도구예요. 테스트에서 "일정을 휴지통으로 보내기"
//   같은 상황을 한 줄로 만들 때 써요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.calendar.collab 폴더(패키지)에 있어요.
// 팀원끼리 일정을 맞추는 기능(초대, 부재중, 가능한 시간)의 코드와 테스트를 모아 둔 곳이에요.
package com.planner.calendar.collab;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// 끝이 * 인 줄은 "그 폴더의 도구를 전부 가져온다"는 뜻이에요.
// - assertThat: "이 값이 이래야 한다"고 확인하는 도구
// - MockMvcRequestBuilders.*, MockMvcResultMatchers.*: 가짜 요청을 만드는 get/post/put 과,
//   결과를 확인하는 status/jsonPath 도구
// - JsonPath: JSON 글자에서 원하는 칸의 값을 꺼내는 도구
// - LoginSession, TestAccounts: 로그인 번호표 읽기와 가짜 가입/로그인 도우미
// - Team, TeamService: 팀 카드와 팀 만들기, 들어가기, 나가기를 맡는 곳
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import com.planner.auth.LoginSession;
import com.planner.calendar.*;
import com.planner.team.*;
import com.planner.support.TestAccounts;
import com.jayway.jsonpath.JsonPath;

// 클래스 위의 이름표 세 개예요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
// 이 클래스는 @Transactional 이 없어서, 테스트 중 저장한 내용이 테스트마다 그대로 DB 에 남아요.
// 그래서 아래 start 에서 이메일을 매번 새로 만들어 서로 겹치지 않게 해요.
@SpringBootTest @AutoConfigureMockMvc @AutoConfigureTestDatabase
class CollabApiTests {
    // ROOT: 확인하는 주소의 공통 앞부분이에요. 서버의 CollabController 에 적힌 주소와 같아요.
    // SECRET: "개인 병원 예약 비밀"이라는 가짜 비공개 제목이에요. 응답에 이 글자가 새어 나오면 안 돼요.
    static final String ROOT="/api/calendar/collab", SECRET="개인 병원 예약 비밀";
    // DAY: 테스트 내내 쓰는 기준 날짜(2026년 12월 12일)예요.
    static final LocalDate DAY=LocalDate.of(2026,12,12);
    // 스프링이 넣어 주는 도구들이에요(@Autowired). mvc = 가짜 요청 도구, teams = 팀 만들기와 들어가기,
    // schedules = 일정 창고 담당(Repository), jdbc = DB 에 SQL 을 직접 보내는 도구예요.
    @Autowired MockMvc mvc; @Autowired TeamService teams; @Autowired ScheduleRepository schedules; @Autowired JdbcTemplate jdbc;
    // 가짜 손님 네 명의 번호표(세션)예요. host = 회의 주최자, guest = 초대받는 팀원, other = 같은 팀의
    // 다른 팀원, outsider = 다른 팀 사람. h, g, o, x 는 그 네 명의 회원 번호예요.
    // team = 만든 팀, meeting = 주최자의 12시 회의 일정이에요.
    MockHttpSession host, guest, other, outsider; Team team; long h,g,o,x; Schedule meeting;
    // account: 임의의 이메일로 가입하고 로그인한 세션을 돌려줘요. UUID 는 겹치지 않는 임의의 글자를
    // 만들어 주는 자바 기본 도구예요. 앞 8글자만 이메일 앞부분으로 써요.
    MockHttpSession account(String name) throws Exception {return TestAccounts.signUpAndLogin(mvc,UUID.randomUUID().toString().substring(0,8)+"@example.com",name);}
    // id: 세션에 적힌 회원 번호를 꺼내요. 로그인할 때 서버가 번호표에 이 번호를 적어 둬요.
    static long id(MockHttpSession s) {return (Long)s.getAttribute(LoginSession.USER_ID);}

    // ------------------------------------------------------------------------------
    // start: 모든 테스트 앞에 한 번씩 하는 준비
    // ------------------------------------------------------------------------------
    // [하는 일] 가짜 손님 네 명을 가입시키고, 팀을 만들고, 주최자의 회의 일정 하나를 저장해 둬요.
    // [언제 불리나요] @BeforeEach 이름표 때문에 JUnit(테스트 실행 도구)이 테스트마다 먼저 불러요.
    @BeforeEach void start() throws Exception {
        // 1단계. 네 명이 가입하고 로그인해요. 이름(닉네임)이 응답에 나오는지 아래에서 확인해요.
        host=account("주최자"); guest=account("초대팀원"); other=account("다른팀원"); outsider=account("타팀사람");
        // 2단계. 세션에서 회원 번호를 꺼내 둬요.
        h=id(host);g=id(guest);o=id(other);x=id(outsider);
        // 3단계. 주최자가 "회의팀"을 만들고, 초대받는 팀원과 다른 팀원이 초대 코드로 들어가요.
        // 타팀사람은 "다른팀"이라는 별도의 팀을 만들어서, 회의팀과는 남남이 돼요.
        team=teams.create(h,"회의팀"); teams.join(g,team.getInviteCode()); teams.join(o,team.getInviteCode()); teams.create(x,"다른팀");
        // 4단계. 주최자의 일정을 저장해요. 12월 12일 낮 12시~12시 30분, 제목 "비공개 회의 제목",
        // 마지막 true 는 "나만 볼 수 있는 비공개 일정"이라는 뜻이에요.
        // 이 제목이 초대받은 사람 쪽 응답에 새어 나오면 안 되는지를 아래에서 확인해요.
        meeting=schedules.save(new Schedule(h,DAY,LocalTime.NOON,LocalTime.of(12,30),"비공개 회의 제목",null,true));
    }

    // event: 주최자의 회의 일정을 가리키는 주소 뒷부분을 만들어요. 예: "/schedules/7/invites"
    String event(String suffix) {return "/schedules/"+meeting.getId()+suffix;}
    // selection: 요청에 실을 JSON 을 만들어요. 날짜(2026-12-12)와 고른 팀원들의 회원 번호 목록이에요.
    // 예: selection(5, 6) → {"date":"2026-12-12","memberIds":[5, 6]}
    String selection(long... ids) {return "{\"date\":\"2026-12-12\",\"memberIds\":"+Arrays.toString(ids)+"}";}

    // request: 가짜 요청을 한 번 보내는 공통 도구예요. s = 누가 보내는지(그 사람의 번호표),
    // req = 요청의 종류와 주소, body = 실을 JSON(없으면 null)이에요.
    ResultActions request(MockHttpSession s,MockHttpServletRequestBuilder req,String body) throws Exception {
        // 내용이 있는 요청이면, 문지기를 통과하는 표시(X-Requested-With)와 "JSON 이에요"라는 안내, 내용을 붙여요.
        if(body!=null)req.header(TestAccounts.HEADER,"fetch").contentType(MediaType.APPLICATION_JSON).content(body);
        // 그 사람의 번호표를 붙여 서버에 보내고, 결과(ResultActions)를 돌려줘요. 호출한 쪽이 이어서 확인해요.
        return mvc.perform(req.session(s));
    }

    // invite: 주최자가 초대받는 팀원을 초대하고, 그 팀원의 받은함에서 초대 번호를 꺼내 돌려줘요.
    // 여러 테스트가 같은 준비를 쓰도록 묶어 둔 도우미예요.
    long invite() throws Exception {
        // 1단계. 주최자가 자기 회의에 초대받는 팀원을 초대해요. 잘 됐으면 200 이에요.
        request(host,post(ROOT+event("/invites")),selection(g)).andExpect(status().isOk());
        // 2단계. 초대받는 팀원이 받은함(inbox)을 열어요. 첫 항목의 답장 상태가 "PENDING"(아직 답 안 함)이어야 해요.
        // (문법) jsonPath("$[0].reply") 는 JSON 응답에서 "첫 번째 항목의 reply 칸"을 가리켜요.
        // getContentAsString(UTF_8) 은 응답 내용을 한글이 깨지지 않게 글자로 꺼내는 거예요.
        var b=request(guest,get(ROOT+"/inbox"),null).andExpect(status().isOk()).andExpect(jsonPath("$[0].reply").value("PENDING"))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        // 3단계. 받은함 응답에 일정 제목, "title" 칸, 이메일, 사유가 아예 들어 있지 않은지 확인해요.
        // 마지막으로 첫 항목의 id(초대 번호)를 숫자로 꺼내 돌려줘요.
        assertThat(b).doesNotContain("비공개 회의 제목","title","email","reason"); return ((Number)JsonPath.read(b,"$[0].id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 초대는 지금 같은 팀 사람에게만 가고, 답장은 받은 사람만 하며, 달력은 건드리지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    // - 팀원 목록에는 같은 팀의 다른 팀원 닉네임만 나와요(내 닉네임, 다른 팀 사람, 이메일은 안 나와요).
    // - 일정 주인이 아닌 사람, 다른 팀 사람을 고른 초대는 404 예요.
    // - 초대에 답할 수 있는 사람은 초대받은 본인뿐이고, 답은 수락, 거절, 미정 세 가지만 돼요.
    // - 답을 받아들여도 초대받은 사람의 달력에는 일정이 생기지 않아요.
    // - 팀을 나갔다가 다시 들어오면 예전 초대는 보이지도 답해지지도 않아요.
    // [왜 이 테스트가 있나요] 남의 일정과 초대가 팀 밖으로, 또는 옛 소속 때문에 새어 나가는 실수를 막으려고요.
    // [따라가 보기]
    //   1) 로그인 없이 받은함을 열면 401 이에요.  2) 주최자의 팀원 목록을 확인해요.
    //   3) 초대 보내기의 실패 경우들을 확인해요.  4) 초대 후 답장 규칙을 확인해요.
    //   5) 나갔다 다시 들어오면 초대가 사라지는지 확인해요.
    @Test void recipientOnlyScopedToCurrentMembershipAndNoPersonalWrites() throws Exception {
        // 번호표(세션) 없이 받은함을 열면 문지기가 401(로그인이 필요해요)로 막아요.
        // (문법) status().isUnauthorized() 는 "상태 코드가 401 이어야 한다"는 확인이에요.
        mvc.perform(get(ROOT+"/inbox")).andExpect(status().isUnauthorized());
        // 주최자가 팀원 목록(/members)을 열어요. 같은 팀의 다른 팀원 닉네임은 있어야 하고,
        // 다른 팀 사람 닉네임, "email" 글자, 자기 자신의 닉네임("주최자")은 없어야 해요.
        var b=request(host,get(ROOT+"/members"),null).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(b).contains("초대팀원").doesNotContain("타팀사람","email","주최자");
        // 일정 주인이 아닌 다른 팀원이 주최자의 회의에 초대를 보내면 404(그런 것이 없어요)예요.
        // 남의 일정이 있는지 없는지도 알려 주지 않으려고 403 이 아니라 404 로 답해요.
        request(other,post(ROOT+event("/invites")),selection(g)).andExpect(status().isNotFound());
        // 주최자가 다른 팀 사람(x)을 같이 고르면 404 예요. 다른 팀 사람은 초대할 수 없어요.
        request(host,post(ROOT+event("/invites")),selection(g,x)).andExpect(status().isNotFound());
        // 아직 초대가 성공한 적이 없으니 초대받는 팀원의 받은함은 비어 있어요. $.length() 는 목록의 개수예요.
        request(guest,get(ROOT+"/inbox"),null).andExpect(jsonPath("$.length()").value(0));
        // 이번에는 제대로 초대해요. invitation 은 초대 번호이고, path 는 그 초대에 답하는 주소예요.
        var invitation=invite(); String path=ROOT+"/inbox/"+invitation;
        // 초대받지 않은 사람들(주최자, 다른 팀원, 다른 팀 사람)이 그 초대에 답하면 모두 404 예요.
        for(var s:List.of(host,other,outsider))request(s,put(path),"{\"reply\":\"ACCEPTED\"}").andExpect(status().isNotFound());
        // 초대받은 본인이어도 "PENDING"(아직 답 안 함)으로 답하는 것은 안 돼요. 400(보낸 내용이 잘못됐어요)이에요.
        request(guest,put(path),"{\"reply\":\"PENDING\"}").andExpect(status().isBadRequest());
        // 허용되는 답 세 가지를 차례로 보내 봐요. ACCEPTED = 참석, DECLINED = 거절, TENTATIVE = 미정이에요.
        for(String r:List.of("ACCEPTED","DECLINED","TENTATIVE")) {
            // 답을 보내요. 200 이어야 해요.
            request(guest,put(path),"{\"reply\":\""+r+"\"}").andExpect(status().isOk());
            // 주최자가 같은 사람을 또 초대해도 이미 한 답이 지워지지 않고 유지돼요(다시 시도해도 안전해요).
            request(host,post(ROOT+event("/invites")),selection(g)).andExpect(status().isOk());
            // 주최자가 자기 일정을 보면 초대받은 사람이 한 명이고, 그 사람의 답이 방금 보낸 답과 같아야 해요.
            request(host,get(ROOT+event("")),null).andExpect(jsonPath("$.guests.length()").value(1)).andExpect(jsonPath("$.guests[0].reply").value(r));
        }
        // 답을 받아들였어도 초대받은 사람의 달력에는 일정이 한 개도 생기지 않았어요(isZero = 0이어야 한다).
        assertThat(schedules.countByUserId(g)).isZero();
        // 초대받은 팀원이 팀을 나갔다가 같은 초대 코드로 다시 들어와요. 새로 들어온 소속은
        // 옛 초대를 되살릴 수 없어요.
        teams.leave(g,team.getId()); teams.join(g,team.getInviteCode());
        // 다시 들어온 뒤에는 받은함이 비어 있고, 옛 초대에 답하면 404 예요.
        request(guest,get(ROOT+"/inbox"),null).andExpect(jsonPath("$.length()").value(0));
        request(guest,put(path),"{\"reply\":\"ACCEPTED\"}").andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 부재중은 "겹쳐요/안 겹쳐요"만 알려 주고, 일정의 공개 여부는 그대로 둔다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    // - 부재중 표시는 그 일정의 주인만 켜고 끌 수 있어요(아니면 404).
    // - 부재중으로 표시해도 그 일정의 "나만 보기" 설정은 바뀌지 않아요.
    // - 다른 팀원이 충돌을 확인하면 "겹쳐요"와 "부재중과 겹쳐요"만 알려 주고, 제목과 사유는 안 알려 줘요.
    // - 비는 시간 찾기에는 같은 팀 사람만, 중복 없이, 최대 12명까지 고를 수 있어요.
    // [왜 이 테스트가 있나요] 휴가 같은 사적인 일정의 내용이 팀원에게 새어 나가는 실수를 막으려고요.
    // [따라가 보기]
    //   1) 초대받는 팀원이 12월 11일~13일 휴가 일정을 가졌고, 그 일정을 부재중으로 표시해요.
    //   2) 주최자가 충돌을 확인하면 겹침과 부재중 겹침이 true 로 나와요(제목은 안 나와요).
    //   3) 선택이 잘못된 경우(다른 팀, 중복, 13명)는 404 또는 400 이에요.
    @Test void awayRangeIsAggregateOnlyAndConsentStaysUnchanged() throws Exception {
        // 초대받는 팀원(g)의 휴가 일정이에요. 11일부터 13일까지, 0시 0분~23시 59분은 "하루 종일"이라는 뜻이에요
        // (MeetingWindow 가 이 값을 하루 종일로 읽어요). 제목은 SECRET, 마지막에서 두 번째 false 는
        // "나만 보기가 아님"이에요.
        var vacation=schedules.save(new Schedule(g,DAY.minusDays(1),DAY.plusDays(1),LocalTime.MIDNIGHT,LocalTime.of(23,59),SECRET,null,false,null));
        // 부재중 표시를 켜고 끄는 주소예요.
        var away=ROOT+"/schedules/"+vacation.getId()+"/away";
        // 휴가 일정의 주인이 아닌 주최자가 부재중 표시를 켜려고 하면 404 예요.
        request(host,put(away),"{\"enabled\":true}").andExpect(status().isNotFound());
        // 주인인 초대받는 팀원이 켜면 200 이에요.
        request(guest,put(away),"{\"enabled\":true}").andExpect(status().isOk());
        // 부재중으로 표시해도 휴가 일정의 "나만 보기"는 그대로 false 여야 해요.
        // (문법) findById(...).orElseThrow() 는 "있으면 꺼내고, 없으면 오류"예요.
        assertThat(schedules.findById(vacation.getId()).orElseThrow().isPrivateToMe()).isFalse();
        // 주최자가 자기 회의가 팀원 g 와 겹치는지 확인해요(/check). 휴가 때문에 겹치고(conflict),
        // 그 겹침이 부재중 때문이라는 것(awayConflict)도 true 로 나와요.
        var b=request(host,post(ROOT+event("/check")),selection(g)).andExpect(jsonPath("$.conflict").value(true)).andExpect(jsonPath("$.awayConflict").value(true))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        // 그 응답 글자에 제목 칸, 회원 번호 칸, 사유 칸, 휴가 일정의 비밀 제목이 하나도 없어야 해요.
        assertThat(b).doesNotContain("title","memberId","reason",SECRET);
        // 12일 하루 종일 휴가라서, 주최자와 g 가 모두 비는 30분 칸이 하나도 없어요(목록 개수 0).
        request(host,post(ROOT+"/slots"),selection(g)).andExpect(jsonPath("$.length()").value(0));
        // 휴가가 없는 다른 팀원 o 와는 겹치지 않아요(conflict 가 false).
        request(host,post(ROOT+event("/check")),selection(o)).andExpect(jsonPath("$.conflict").value(false));
        // 다른 팀 사람(x)을 골라 비는 시간을 찾으면 404 예요.
        request(host,post(ROOT+"/slots"),selection(x)).andExpect(status().isNotFound());
        // 다른 팀 사람이 주최자의 일정으로 충돌을 확인하려 해도 404 예요(그 일정의 주인이 아니니까요).
        request(outsider,post(ROOT+event("/check")),selection(g)).andExpect(status().isNotFound());
        // 같은 사람을 두 번 고르면(g,g) 400 이에요.
        request(host,post(ROOT+"/slots"),selection(g,g)).andExpect(status().isBadRequest());
        // 13명을 고르면 400 이에요. 한 번에 고를 수 있는 사람은 최대 12명(MEMBER_LIMIT)이에요.
        request(host,post(ROOT+"/slots"),selection(1,2,3,4,5,6,7,8,9,10,11,12,13)).andExpect(status().isBadRequest());
        // 휴가 주인이 부재중 표시를 끄면, 다시 확인했을 때 부재중 겹침은 false 가 돼요.
        request(guest,put(away),"{\"enabled\":false}").andExpect(status().isOk());
        request(host,post(ROOT+event("/check")),selection(g)).andExpect(jsonPath("$.awayConflict").value(false));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 수락한 회의는 바쁜 시간이고, 거절한 회의와 휴지통의 일정은 아니다
    // ------------------------------------------------------------------------------
    // [지키는 약속]
    // - 초대를 수락하면 그 회의 시간(12:00~12:30)은 비는 시간 목록에서 빠져요.
    // - 수락한 회의에 간다고 해서 그 사람이 "부재중"이 되지는 않아요. 고르지 않은 주최자의
    //   부재중 표시도 새어 나오지 않아요.
    // - 거절하면 그 시간이 다시 비는 시간에 들어와요.
    // - 휴지통에 간 일정은 겹침 계산에서 빠지고, 휴지통에 간 회의의 초대는 사라져요.
    // [왜 이 테스트가 있나요] 지운 일정이나 거절한 회의 때문에 "비는 시간"이 잘못 계산되는 실수를 막으려고요.
    // [따라가 보기] 하루(9시~18시)는 30분 칸 18개예요. 12:00 칸이 막히면 17개, 풀리면 18개예요.
    @Test void acceptedMeetingsAffectAvailabilityButTrashedAndDeclinedOnesDoNot() throws Exception {
        // 초대하고, 초대받는 팀원이 수락해요.
        var invitation=invite(); String path=ROOT+"/inbox/"+invitation;
        request(guest,put(path),"{\"reply\":\"ACCEPTED\"}").andExpect(status().isOk());
        // 초대받은 팀원이 수락한 회의가 있어도, 고르지 않은 주최자의 부재중 표시는 드러나면 안 돼요.
        // 먼저 주최자가 자기 회의를 부재중으로 표시해요.
        request(host,put(ROOT+event("/away")),"{\"enabled\":true}").andExpect(status().isOk());
        // 다른 팀원(o)의 같은 시간(12:00~12:30) 일정 probe 를 저장하고, o 가 g 와의 충돌을 확인해요.
        // g 는 수락한 회의가 있어서 겹치지만(conflict true), 그것이 부재중 때문은 아니에요(awayConflict false).
        var probe=schedules.save(new Schedule(o,DAY,LocalTime.NOON,LocalTime.of(12,30),"팀원 회의",null,false));
        request(other,post(ROOT+"/schedules/"+probe.getId()+"/check"),selection(g))
                .andExpect(jsonPath("$.conflict").value(true)).andExpect(jsonPath("$.awayConflict").value(false));
        // probe 일정을 휴지통으로 보내요(지운 시각을 DB 에 직접 적어요). "?" 는 아래 값이 들어갈 자리예요.
        jdbc.update("update schedules set deleted_at=current_timestamp where id=?",probe.getId());
        // 이제 o 가 g 와 비는 시간을 찾으면 12:00 칸 하나만 빠져서 17개예요.
        // (이 요청은 처음 초대한 주최자가 아니라, 다른 팀원이 보내는 거예요.)
        request(other,post(ROOT+"/slots"),selection(g)).andExpect(jsonPath("$.length()").value(17));
        // g 가 거절로 바꾸면 12:00 칸이 다시 비어서 18개가 돼요.
        request(guest,put(path),"{\"reply\":\"DECLINED\"}").andExpect(status().isOk());
        request(other,post(ROOT+"/slots"),selection(g)).andExpect(jsonPath("$.length()").value(18));
        // 이번에는 주최자의 회의 자체를 휴지통으로 보내요.
        jdbc.update("update schedules set deleted_at=current_timestamp where id=?",meeting.getId());
        // 받은함에서 그 초대가 사라지고, 그 초대에 답하려 하면 404 이고, 주최자도 그 일정을 못 열어요(404).
        request(guest,get(ROOT+"/inbox"),null).andExpect(jsonPath("$.length()").value(0));
        request(guest,put(path),"{\"reply\":\"ACCEPTED\"}").andExpect(status().isNotFound());
        request(host,get(ROOT+event("")),null).andExpect(status().isNotFound());
        // 휴지통의 회의는 주최자의 바쁜 시간으로도 치지 않아서, 비는 시간이 18개 그대로예요.
        request(other,post(ROOT+"/slots"),selection(h)).andExpect(jsonPath("$.length()").value(18));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 자정을 넘기는 일정, 끝 시각이 없는 일정, 끝과 시작이 딱 맞닿는 경계
    // ------------------------------------------------------------------------------
    // [지키는 약속] 일정이 차지하는 시간은 "시작은 포함, 끝은 미포함"으로 계산해요.
    // - 전날 23:00 에 시작해 이날 9:30 에 끝나는 일정은 9:00 칸만 막아요.
    // - 이틀 전에 시작해 이날 0:00 에 끝나는 일정은 이날을 막지 않아요.
    // - 17:45 에 시작하고 끝 시각이 없는 일정은 그날 끝까지 바쁜 것으로 쳐서 17:30 칸을 막아요.
    // [왜 이 테스트가 있나요] 딱 맞닿는 시각에서 칸이 하나 더 막히거나 덜 막히는 실수를 놓치지 않으려고요.
    // [따라가 보기] 18개 칸에서 9:00 칸과 17:30 칸이 빠지면 16개이고, 첫 칸은 9:30 이에요.
    @Test void midnightOvernightAndHalfOpenTimeBoundaries() throws Exception {
        // 1) 전날 23:00 에 시작해서 12월 12일 9:30 에 끝나요(끝 시각이 시작보다 빠르면 다음 날 끝나는 걸로 읽어요).
        schedules.save(new Schedule(g,DAY.minusDays(1),LocalTime.of(23,0),LocalTime.of(9,30),SECRET,null,true));
        // 2) 이틀 전 낮 12시에 시작해서 12월 12일 0:00 에 끝나요. 끝 시각 0:00 은 12일에 걸치지 않아요.
        schedules.save(new Schedule(g,DAY.minusDays(2),DAY,LocalTime.NOON,LocalTime.MIDNIGHT,SECRET,null,true,null));
        // 3) 12월 12일 17:45 에 시작하고 끝 시각이 없어요(null). 그날 끝까지 바쁜 것으로 쳐요.
        schedules.save(new Schedule(g,DAY,LocalTime.of(17,45),null,SECRET,null,true));
        // 다른 팀원(o)이 g 와 비는 시간을 찾으면 16개이고, 첫 비는 칸의 시작은 9시 30분이에요.
        request(other,post(ROOT+"/slots"),selection(g)).andExpect(jsonPath("$.length()").value(16))
                .andExpect(jsonPath("$[0].start").value("2026-12-12T09:30:00"));
    }

    String times(String date,String start,String end) {
        return "{\"date\":\""+date+"\",\"startTime\":\""+start+"\",\"endTime\":\""+end+"\",\"title\":\"비공개 회의 제목\",\"privateToMe\":true,\"revision\":"
                +schedules.findById(meeting.getId()).orElseThrow().getRevision()+"}";
    }
    void edit(String date,String start,String end) throws Exception {
        request(host,put("/api/schedules/"+meeting.getId()),times(date,start,end)).andExpect(status().isOk());
    }
    ResultActions guestReply() throws Exception { return request(host,get(ROOT+event("")),null); }

    @Test void changingDateOrTimeAsksGuestsAgainButOtherEditsDoNot() throws Exception {
        String path=ROOT+"/inbox/"+invite();
        String accept="{\"reply\":\"ACCEPTED\"}";
        request(guest,put(path),accept).andExpect(status().isOk());
        edit("2026-12-12","12:00","12:30");
        guestReply().andExpect(jsonPath("$.guests[0].reply").value("ACCEPTED"));
        for(String[] next:new String[][]{{"2026-12-13","12:00","12:30"},{"2026-12-13","13:00","13:30"},{"2026-12-13","13:00","14:00"}}) {
            request(guest,put(path),accept).andExpect(status().isOk());
            edit(next[0],next[1],next[2]);
            guestReply().andExpect(jsonPath("$.guests[0].reply").value("PENDING"));
        }
    }

    @Test void replyToAnOutdatedTimeIsRefused() throws Exception {
        String path=ROOT+"/inbox/"+invite();
        String seen="{\"reply\":\"ACCEPTED\",\"seen\":{\"date\":\"2026-12-12\",\"start\":\"12:00:00\",\"endDate\":null,\"end\":\"12:30:00\"}}";
        request(guest,put(path),seen).andExpect(status().isOk());
        edit("2026-12-12","15:00","15:30");
        request(guest,put(path),seen).andExpect(status().isConflict());
        guestReply().andExpect(jsonPath("$.guests[0].reply").value("PENDING"));
    }

    @Test void openEndedEventsBlockOneHourUnlessMarkedAway() throws Exception {
        var open=schedules.save(new Schedule(g,DAY,LocalTime.of(9,0),null,SECRET,null,true));
        request(other,post(ROOT+"/slots"),selection(g)).andExpect(jsonPath("$.length()").value(16))
                .andExpect(jsonPath("$[0].start").value("2026-12-12T10:00:00"));
        request(guest,put(ROOT+"/schedules/"+open.getId()+"/away"),"{\"enabled\":true}").andExpect(status().isOk());
        request(other,post(ROOT+"/slots"),selection(g)).andExpect(jsonPath("$.length()").value(0));
    }

    @Test void onlyTheHostCanCancelAnInvitation() throws Exception {
        String path=ROOT+"/inbox/"+invite();
        request(guest,put(path),"{\"reply\":\"ACCEPTED\"}").andExpect(status().isOk());
        String cancel=ROOT+event("/invites/"+g);
        for(var s:List.of(guest,other,outsider))request(s,delete(cancel).header(TestAccounts.HEADER,"fetch"),null).andExpect(status().isNotFound());
        request(host,delete(cancel),null).andExpect(status().isForbidden());
        request(host,delete(cancel).header(TestAccounts.HEADER,"fetch"),null).andExpect(status().isOk());
        request(guest,get(ROOT+"/inbox"),null).andExpect(jsonPath("$.length()").value(0));
        request(guest,put(path),"{\"reply\":\"ACCEPTED\"}").andExpect(status().isNotFound());
        guestReply().andExpect(jsonPath("$.guests.length()").value(0));
    }

    @Test void acceptedMeetingsAreListedForTheGuestWithoutPrivateContent() throws Exception {
        String path=ROOT+"/inbox/"+invite(), month=ROOT+"/meetings?month=2026-12";
        request(guest,get(month),null).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        request(guest,put(path),"{\"reply\":\"ACCEPTED\"}").andExpect(status().isOk());
        var b=request(guest,get(month),null).andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].host").value("주최자"))
                .andExpect(jsonPath("$[0].date").value("2026-12-12"))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(b).doesNotContain("비공개 회의 제목","title","memo","email");
        request(other,get(month),null).andExpect(jsonPath("$.length()").value(0));
        request(guest,get(ROOT+"/meetings?month=2027-03"),null).andExpect(jsonPath("$.length()").value(0));
        teams.leave(g,team.getId());
        request(guest,get(month),null).andExpect(jsonPath("$.length()").value(0));
    }

    @Test void explicitTimedMeetingEndsOneMinuteBeforeAllDayAndRequiresFreshReply() throws Exception {
        var edit = """
                {"date":"2026-12-12","startTime":"00:00","endTime":"23:59","title":"회의",
                 "allDay":false,"privateToMe":true,"revision":0}
                """;
        String path = "/api/schedules/" + meeting.getId();
        request(host, put(path), edit).andExpect(status().isOk());
        String inbox = ROOT + "/inbox/" + invite();
        var seen = """
                {"reply":"ACCEPTED","seen":{"date":"2026-12-12","start":"00:00","end":"23:59","allDay":false}}
                """;
        request(guest, put(inbox), seen).andExpect(status().isOk());
        var last = schedules.save(new Schedule(o, DAY, LocalTime.of(23,59), null, "마지막 1분", null, false));
        String check = ROOT + "/schedules/" + last.getId() + "/check";
        request(other, post(check), selection(h)).andExpect(jsonPath("$.conflict").value(false));
        request(host, put(path), edit.replace("false", "true").replace(":0}", ":1}")).andExpect(status().isOk());
        request(other, post(check), selection(h)).andExpect(jsonPath("$.conflict").value(true));
        request(guest, get(ROOT + "/inbox"), null).andExpect(jsonPath("$[0].reply").value("PENDING"));
        request(guest, put(inbox), seen).andExpect(status().isConflict());
    }
}

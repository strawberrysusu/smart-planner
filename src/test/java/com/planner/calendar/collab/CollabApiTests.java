package com.planner.calendar.collab;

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

@SpringBootTest @AutoConfigureMockMvc @AutoConfigureTestDatabase
class CollabApiTests {
    static final String ROOT="/api/calendar/collab", SECRET="개인 병원 예약 비밀";
    static final LocalDate DAY=LocalDate.of(2026,12,12);
    @Autowired MockMvc mvc; @Autowired TeamService teams; @Autowired ScheduleRepository schedules; @Autowired JdbcTemplate jdbc;
    MockHttpSession host, guest, other, outsider; Team team; long h,g,o,x; Schedule meeting;
    MockHttpSession account(String name) throws Exception {return TestAccounts.signUpAndLogin(mvc,UUID.randomUUID().toString().substring(0,8)+"@example.com",name);}
    static long id(MockHttpSession s) {return (Long)s.getAttribute(LoginSession.USER_ID);}

    @BeforeEach void start() throws Exception {
        host=account("주최자"); guest=account("초대팀원"); other=account("다른팀원"); outsider=account("타팀사람");
        h=id(host);g=id(guest);o=id(other);x=id(outsider);
        team=teams.create(h,"회의팀"); teams.join(g,team.getInviteCode()); teams.join(o,team.getInviteCode()); teams.create(x,"다른팀");
        meeting=schedules.save(new Schedule(h,DAY,LocalTime.NOON,LocalTime.of(12,30),"비공개 회의 제목",null,true));
    }

    // 회의팀에 보여 주기로 고른 일정
    Schedule share(Schedule schedule) {
        schedule.shareWith(java.util.Set.of(team.getId()));
        return schedules.save(schedule);
    }

    String event(String suffix) {return "/schedules/"+meeting.getId()+suffix;}
    String selection(long... ids) {return "{\"date\":\"2026-12-12\",\"memberIds\":"+Arrays.toString(ids)+"}";}

    ResultActions request(MockHttpSession s,MockHttpServletRequestBuilder req,String body) throws Exception {
        if(body!=null)req.header(TestAccounts.HEADER,"fetch").contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(req.session(s));
    }

    long invite() throws Exception {
        request(host,post(ROOT+event("/invites")),selection(g)).andExpect(status().isOk());
        var b=request(guest,get(ROOT+"/inbox"),null).andExpect(status().isOk()).andExpect(jsonPath("$[0].reply").value("PENDING"))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(b).doesNotContain("비공개 회의 제목","title","email","reason"); return ((Number)JsonPath.read(b,"$[0].id")).longValue();
    }

    @Test void recipientOnlyScopedToCurrentMembershipAndNoPersonalWrites() throws Exception {
        mvc.perform(get(ROOT+"/inbox")).andExpect(status().isUnauthorized());
        var b=request(host,get(ROOT+"/members"),null).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(b).contains("초대팀원").doesNotContain("타팀사람","email","주최자");
        request(other,post(ROOT+event("/invites")),selection(g)).andExpect(status().isNotFound());
        request(host,post(ROOT+event("/invites")),selection(g,x)).andExpect(status().isNotFound());
        request(guest,get(ROOT+"/inbox"),null).andExpect(jsonPath("$.length()").value(0));
        var invitation=invite(); String path=ROOT+"/inbox/"+invitation;
        for(var s:List.of(host,other,outsider))request(s,put(path),"{\"reply\":\"ACCEPTED\"}").andExpect(status().isNotFound());
        request(guest,put(path),"{\"reply\":\"PENDING\"}").andExpect(status().isBadRequest());
        for(String r:List.of("ACCEPTED","DECLINED","TENTATIVE")) {
            request(guest,put(path),"{\"reply\":\""+r+"\"}").andExpect(status().isOk());
            request(host,post(ROOT+event("/invites")),selection(g)).andExpect(status().isOk());
            request(host,get(ROOT+event("")),null).andExpect(jsonPath("$.guests.length()").value(1)).andExpect(jsonPath("$.guests[0].reply").value(r));
        }
        assertThat(schedules.countByUserId(g)).isZero();
        teams.leave(g,team.getId()); teams.join(g,team.getInviteCode());
        request(guest,get(ROOT+"/inbox"),null).andExpect(jsonPath("$.length()").value(0));
        request(guest,put(path),"{\"reply\":\"ACCEPTED\"}").andExpect(status().isNotFound());
    }

    @Test void awayRangeIsAggregateOnlyAndConsentStaysUnchanged() throws Exception {
        var vacation=share(new Schedule(g,DAY.minusDays(1),DAY.plusDays(1),LocalTime.MIDNIGHT,LocalTime.of(23,59),SECRET,null,false,null));
        var away=ROOT+"/schedules/"+vacation.getId()+"/away";
        request(host,put(away),"{\"enabled\":true}").andExpect(status().isNotFound());
        request(guest,put(away),"{\"enabled\":true}").andExpect(status().isOk());
        assertThat(schedules.findById(vacation.getId()).orElseThrow().isPrivateToMe()).isFalse();
        var b=request(host,post(ROOT+event("/check")),selection(g)).andExpect(jsonPath("$.conflict").value(true)).andExpect(jsonPath("$.awayConflict").value(true))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(b).doesNotContain("title","memberId","reason",SECRET);
        request(host,post(ROOT+"/slots"),selection(g)).andExpect(jsonPath("$.length()").value(0));
        request(host,post(ROOT+event("/check")),selection(o)).andExpect(jsonPath("$.conflict").value(false));
        request(host,post(ROOT+"/slots"),selection(x)).andExpect(status().isNotFound());
        request(outsider,post(ROOT+event("/check")),selection(g)).andExpect(status().isNotFound());
        request(host,post(ROOT+"/slots"),selection(g,g)).andExpect(status().isBadRequest());
        request(host,post(ROOT+"/slots"),selection(1,2,3,4,5,6,7,8,9,10,11,12,13)).andExpect(status().isBadRequest());
        request(guest,put(away),"{\"enabled\":false}").andExpect(status().isOk());
        request(host,post(ROOT+event("/check")),selection(g)).andExpect(jsonPath("$.awayConflict").value(false));
    }

    @Test void acceptedMeetingsAffectAvailabilityButTrashedAndDeclinedOnesDoNot() throws Exception {
        var invitation=invite(); String path=ROOT+"/inbox/"+invitation;
        request(guest,put(path),"{\"reply\":\"ACCEPTED\"}").andExpect(status().isOk());
        request(host,put(ROOT+event("/away")),"{\"enabled\":true}").andExpect(status().isOk());
        var probe=schedules.save(new Schedule(o,DAY,LocalTime.NOON,LocalTime.of(12,30),"팀원 회의",null,false));
        request(other,post(ROOT+"/schedules/"+probe.getId()+"/check"),selection(g))
                .andExpect(jsonPath("$.conflict").value(true)).andExpect(jsonPath("$.awayConflict").value(false));
        jdbc.update("update schedules set deleted_at=current_timestamp where id=?",probe.getId());
        request(other,post(ROOT+"/slots"),selection(g)).andExpect(jsonPath("$.length()").value(17));
        request(guest,put(path),"{\"reply\":\"DECLINED\"}").andExpect(status().isOk());
        request(other,post(ROOT+"/slots"),selection(g)).andExpect(jsonPath("$.length()").value(18));
        jdbc.update("update schedules set deleted_at=current_timestamp where id=?",meeting.getId());
        request(guest,get(ROOT+"/inbox"),null).andExpect(jsonPath("$.length()").value(0));
        request(guest,put(path),"{\"reply\":\"ACCEPTED\"}").andExpect(status().isNotFound());
        request(host,get(ROOT+event("")),null).andExpect(status().isNotFound());
        request(other,post(ROOT+"/slots"),selection(h)).andExpect(jsonPath("$.length()").value(18));
    }

    @Test void midnightOvernightAndHalfOpenTimeBoundaries() throws Exception {
        share(new Schedule(g,DAY.minusDays(1),LocalTime.of(23,0),LocalTime.of(9,30),SECRET,null,false));
        share(new Schedule(g,DAY.minusDays(2),DAY,LocalTime.NOON,LocalTime.MIDNIGHT,SECRET,null,false,null));
        share(new Schedule(g,DAY,LocalTime.of(17,45),null,SECRET,null,false));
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
        var open=share(new Schedule(g,DAY,LocalTime.of(9,0),null,SECRET,null,false));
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

    ResultActions bell(MockHttpSession s) throws Exception { return request(s,get("/api/notifications"),null).andExpect(status().isOk()); }

    @Test void invitedMemberGetsOneNoticeWithoutTitleOrMailAndCancelRemovesIt() throws Exception {
        invite();
        request(host,post(ROOT+event("/invites")),selection(g)).andExpect(status().isOk());
        var b=bell(guest).andExpect(jsonPath("$.unreadCount").value(1)).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].message").value("주최자님이 일정에 초대했어요. 일정 도구 > 팀 약속·부재중에서 답해 주세요."))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(b).doesNotContain("비공개 회의 제목");
        assertThat(jdbc.queryForObject("select count(*) from notifications where schedule_id=? and mail_state is null",Integer.class,meeting.getId())).isEqualTo(1);
        request(host,post(ROOT+event("/invites")),selection(g,o)).andExpect(status().isOk());
        bell(guest).andExpect(jsonPath("$.items.length()").value(1));
        bell(other).andExpect(jsonPath("$.items.length()").value(1));
        bell(host).andExpect(jsonPath("$.items.length()").value(0));
        request(host,delete(ROOT+event("/invites/"+g)).header(TestAccounts.HEADER,"fetch"),null).andExpect(status().isOk());
        bell(guest).andExpect(jsonPath("$.items.length()").value(0));
        bell(other).andExpect(jsonPath("$.items.length()").value(1));
    }

    @Test void leavingOrRemovingAMemberTakesTheInviteNoticeAway() throws Exception {
        request(host,post(ROOT+event("/invites")),selection(g,o)).andExpect(status().isOk());
        teams.leave(g,team.getId());
        bell(guest).andExpect(jsonPath("$.unreadCount").value(0));
        bell(other).andExpect(jsonPath("$.unreadCount").value(1));
        teams.removeMember(h,team.getId(),o);
        bell(other).andExpect(jsonPath("$.unreadCount").value(0));
        teams.join(g,team.getInviteCode()); invite();
        teams.leave(h,team.getId());
        bell(guest).andExpect(jsonPath("$.unreadCount").value(0));
    }

    @Test void searchersOwnPrivateEventsCountAsBusy() throws Exception {
        request(host,post(ROOT+"/slots"),selection(g)).andExpect(jsonPath("$.length()").value(17));
        request(guest,post(ROOT+"/slots"),selection(h)).andExpect(jsonPath("$.length()").value(18));
        var probe=schedules.save(new Schedule(h,DAY,LocalTime.of(12,10),LocalTime.of(12,20),"겹침 확인",null,false));
        request(host,post(ROOT+"/schedules/"+probe.getId()+"/check"),selection(g)).andExpect(jsonPath("$.conflict").value(true));
    }

    @Test void explicitTimedMeetingEndsOneMinuteBeforeAllDayAndRequiresFreshReply() throws Exception {
        var edit = """
                {"date":"2026-12-12","startTime":"00:00","endTime":"23:59","title":"회의",
                 "allDay":false,"privateToMe":false,"revision":0}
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
        request(host, put(path), edit.replace("\"allDay\":false", "\"allDay\":true").replace(":0}", ":1}")).andExpect(status().isOk());
        request(other, post(check), selection(h)).andExpect(jsonPath("$.conflict").value(true));
        request(guest, get(ROOT + "/inbox"), null).andExpect(jsonPath("$[0].reply").value("PENDING"));
        request(guest, put(inbox), seen).andExpect(status().isConflict());
    }

    @Test void privateSchedulesDoNotCountInMeetingAvailabilityOrConflicts() throws Exception {
        var secret = schedules.save(new Schedule(g, DAY, LocalTime.of(10, 0), LocalTime.of(11, 0), SECRET, null, true));
        request(guest, put(ROOT + "/schedules/" + secret.getId() + "/away"), "{\"enabled\":true}")
                .andExpect(status().isOk());
        request(other, post(ROOT + "/slots"), selection(g)).andExpect(jsonPath("$.length()").value(18));
        var probe = schedules.save(new Schedule(o, DAY, LocalTime.of(10, 30), LocalTime.of(10, 45), "겹침 확인", null, false));
        request(other, post(ROOT + "/schedules/" + probe.getId() + "/check"), selection(g))
                .andExpect(jsonPath("$.conflict").value(false))
                .andExpect(jsonPath("$.awayConflict").value(false));
    }
}

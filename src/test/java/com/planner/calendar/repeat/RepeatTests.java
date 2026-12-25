package com.planner.calendar.repeat;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.time.*;
import java.util.*;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import com.planner.calendar.*;
import com.planner.calendar.CalendarService.ScheduleInput;
import com.planner.support.*;
import com.planner.user.*;

@SpringBootTest @AutoConfigureMockMvc @AutoConfigureTestDatabase
class RepeatTests {
    @Autowired RepeatService repeat;
    @Autowired CalendarService calendar;
    @Autowired ScheduleRepository schedules;
    @Autowired UserRepository users;
    @Autowired MockMvc mvc;

    static String key() { return UUID.randomUUID().toString(); }
    static LocalDate day(String d) { return LocalDate.parse(d); }
    Long owner() { return users.save(new User(key()+"@example.test","not-a-login","test")).getId(); }
    Schedule add(Long u,String date) {
        LocalDate d=day(date);
        return calendar.createSchedule(u,new ScheduleInput(d,d.plusDays(1),LocalTime.of(23,0),LocalTime.of(1,0),"원본",null,true),null).schedule();
    }
    RepeatService.Create rule(Long u,Long id,String end) {
        return new RepeatService.Create(key(),repeat.view(u,id).version(),RepeatRule.Frequency.DAILY,end,List.of());
    }
    RepeatService.Change cmd(Long u,Long id,RepeatService.Scope scope,RepeatService.Action action,String title) {
        return new RepeatService.Change(key(),repeat.view(u,id).version(),scope,action,title,null,null);
    }
    List<Schedule> rows(Long u) {
        return schedules.findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(u,day("2032-01-01"),day("2032-12-31"));
    }

    @Test void localTimeAndReminderSurviveDaylightSavingChange() {
        var user = new User(key()+"@example.test", "not-a-login", "test");
        user.changeTimezone("America/New_York");
        Long id = users.save(user).getId();
        var date = day("2032-03-13");
        var source = calendar.createSchedule(id, new ScheduleInput(date, date.plusDays(1),
                LocalTime.of(23, 0), LocalTime.of(1, 0), "반복", 10, true), null).schedule();
        repeat.create(id, source.getId(), rule(id, source.getId(), "2032-03-15"));
        var list = rows(id);
        assertThat(list).extracting(Schedule::getStartTime)
                .containsExactly(LocalTime.of(23, 0), LocalTime.of(22, 0), LocalTime.of(22, 0));
        assertThat(list.get(1).getRemindAt()).isEqualTo(day("2032-03-14").atTime(21, 50));
        assertThat(list.get(1).getEndTime()).isEqualTo(LocalTime.MIDNIGHT);
        assertThat(RepeatService.recurringStart(day("2032-11-06").atTime(22, 0), day("2032-11-07"), user.zone()))
                .isEqualTo(day("2032-11-07").atTime(23, 0));
    }

    @Test void registerOvernightSeriesOnceAndRejectChangedReplay() throws Exception {
        String email = key()+"@example.test";
        var session = TestAccounts.surveyed(mvc,email,"회원","STUDENT","SOLO");
        Long u = users.findByEmail(email).orElseThrow().getId();
        String url = "/api/schedules/series";
        String body = """
                {"schedule":{"date":"2032-03-01","endDate":"2032-03-02","startTime":"22:00","endTime":"07:00",
                "title":"야간","privateToMe":true,"remindMinutes":60,"memo":"기록","address":"1층","requestId":"%s"},
                "repeat":{"frequency":"WEEKLY","weekdays":[1],"until":"2032-03-15"}}
                """.formatted(key());
        mvc.perform(post(url).header(TestAccounts.HEADER,"fetch").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        for (int i=0; i<2; i++) mvc.perform(post(url).session(session).header(TestAccounts.HEADER,"fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(i == 0 ? status().isCreated() : status().isOk());
        mvc.perform(post(url).session(session).header(TestAccounts.HEADER,"fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body.replace("03-15","03-22"))).andExpect(status().isConflict());
        var list = rows(u);
        assertThat(list).hasSize(3).allSatisfy(s -> {
            assertThat(s.isPrivateToMe()).isTrue();
            assertThat(s.getEndDate()).isEqualTo(s.getScheduleDate().plusDays(1));
            assertThat(s.getRemindMinutes()).isEqualTo(60);
            assertThat(s.getMemo()).isEqualTo("기록");
            assertThat(s.getAddress()).isEqualTo("1층");
        });
        assertThat(repeat.view(u,list.get(1).getId()).following()).isEqualTo(2);
    }

    @Test void seriesRollsBackOriginalAndCopiesOnLateFailure() {
        Long u = owner();
        var input = new ScheduleInput(day("2999-12-29"), day("2999-12-30"), LocalTime.of(22,0), LocalTime.of(7,0),
                "경계", null, true, new Schedule.Details(null,false,null,null,null));
        String request = key();
        assertThatThrownBy(() -> repeat.register(u,input,request,new RepeatService.Registration("DAILY","2999-12-31",List.of())))
                .isInstanceOf(CalendarRuleException.class);
        assertThat(schedules.countByUserId(u)).isZero();
        assertThat(repeat.register(u,input,request,new RepeatService.Registration("DAILY","2999-12-30",List.of())).created()).isTrue();
        assertThat(schedules.countByUserId(u)).isEqualTo(2);
    }

    @Test void finiteInclusiveRulesAndMonthlySkip() {
        var jan=day("2032-01-31");
        assertThat(RepeatRule.plan(jan,RepeatRule.Frequency.MONTHLY,"2032-05-31",null).dates()).containsExactly(jan,day("2032-03-31"),day("2032-05-31"));
        assertThat(RepeatRule.plan(jan,RepeatRule.Frequency.WEEKLY,"2032-02-09",List.of(1,5)).dates()).containsExactly(jan,day("2032-02-02"),day("2032-02-06"),day("2032-02-09"));
        assertThat(RepeatRule.plan(jan,RepeatRule.Frequency.DAILY,jan.plusDays(99).toString(),null).dates()).hasSize(100);
        assertThatThrownBy(()->RepeatRule.plan(jan,RepeatRule.Frequency.DAILY,jan.plusDays(100).toString(),null)).hasMessageContaining("100");
        assertThatThrownBy(()->RepeatRule.plan(jan,RepeatRule.Frequency.MONTHLY,jan.plusDays(366).toString(),null)).hasMessageContaining("365일 이내");
        assertThatThrownBy(()->RepeatRule.plan(jan,RepeatRule.Frequency.WEEKLY,"2032-02-04",List.of(0))).isInstanceOf(CalendarRuleException.class);
    }

    @Test void extendedRulesSupportIntervalsCustomMonthlyDaysYearlyAndCount() {
        var daily = day("2032-01-01");
        var everyTwoDays = RepeatRule.plan(daily, RepeatRule.Frequency.DAILY, "2032-01-07", List.of(),
                2, null, null, null);
        assertThat(everyTwoDays.dates()).containsExactly(daily, day("2032-01-03"), day("2032-01-05"), day("2032-01-07"));
        var weekly = day("2032-01-05");
        var biweekly = RepeatRule.plan(weekly, RepeatRule.Frequency.WEEKLY, "2032-01-19", List.of(1, 3),
                2, null, null, null);
        assertThat(biweekly.dates()).containsExactly(weekly, day("2032-01-07"), day("2032-01-19"));

        var monthly = day("2032-01-20");
        var everyOtherMonth = RepeatRule.plan(monthly, RepeatRule.Frequency.MONTHLY, "2032-05-20", List.of(),
                2, 15, null, null);
        assertThat(everyOtherMonth.dates()).containsExactly(monthly, day("2032-03-15"), day("2032-05-15"));
        assertThat(everyOtherMonth.monthDay()).isEqualTo(15);
        assertThat(everyOtherMonth.interval()).isEqualTo(2);

        var march = day("2032-03-01");
        assertThat(RepeatRule.plan(march, RepeatRule.Frequency.YEARLY, "2033-03-01", List.of(), null, null, null, null)
                .dates()).containsExactly(march, day("2033-03-01"));
        // 2028년 2월 29일이 끼면 다음 해 같은 날짜가 366일 뒤다.
        var beforeLeapDay = day("2027-05-05");
        for (var plan : List.of(
                RepeatRule.plan(beforeLeapDay, RepeatRule.Frequency.YEARLY, "2028-05-05", List.of()),
                RepeatRule.plan(beforeLeapDay, RepeatRule.Frequency.YEARLY, null, List.of(), null, null, null, 2))) {
            assertThat(plan.dates()).containsExactly(beforeLeapDay, day("2028-05-05"));
        }
        assertThatThrownBy(() -> RepeatRule.plan(beforeLeapDay, RepeatRule.Frequency.YEARLY, "2028-05-06", List.of()))
                .hasMessageContaining("366일 이내");
        assertThatThrownBy(() -> RepeatRule.plan(beforeLeapDay, RepeatRule.Frequency.YEARLY, null, List.of(),
                null, null, null, 3)).hasMessageContaining("366일 안에");
        assertThatThrownBy(() -> RepeatRule.plan(beforeLeapDay, RepeatRule.Frequency.MONTHLY, "2028-05-05", List.of()))
                .hasMessageContaining("365일 이내");
        assertThat(RepeatRule.plan(day("2032-01-01"), RepeatRule.Frequency.DAILY, null, List.of(),
                null, null, null, 5).dates())
                .containsExactly(day("2032-01-01"), day("2032-01-02"), day("2032-01-03"), day("2032-01-04"), day("2032-01-05"));

        var custom = RepeatRule.plan(day("2032-01-01"), RepeatRule.Frequency.CUSTOM, null, List.of(),
                null, null, List.of("2032-02-01", "2032-01-10", "2032-01-10"), null);
        assertThat(custom.dates()).containsExactly(day("2032-01-01"), day("2032-01-10"), day("2032-02-01"));
        assertThat(custom.customDates()).containsExactly(day("2032-01-10"), day("2032-02-01"));
        assertThat(custom.until()).isEqualTo(day("2032-02-01"));

        assertThatThrownBy(() -> RepeatRule.plan(daily, RepeatRule.Frequency.DAILY, null, List.of(),
                null, null, null, 101)).hasMessageContaining("2~100");
        assertThatThrownBy(() -> RepeatRule.plan(march, RepeatRule.Frequency.YEARLY, null, List.of(),
                null, null, null, 3)).hasMessageContaining("365일");
        assertThatThrownBy(() -> RepeatRule.plan(daily, RepeatRule.Frequency.MONTHLY, "2032-02-01", List.of(),
                null, 0, null, null)).hasMessageContaining("1~31");
        assertThatThrownBy(() -> RepeatRule.plan(daily, RepeatRule.Frequency.CUSTOM, null, List.of(),
                null, null, List.of("2032-01-01"), null)).hasMessageContaining("365일");
        assertThatThrownBy(() -> RepeatRule.plan(daily, RepeatRule.Frequency.CUSTOM, null, List.of(),
                null, null, List.of("2033-01-02"), null)).hasMessageContaining("365일");
        assertThatThrownBy(() -> RepeatRule.plan(daily, RepeatRule.Frequency.CUSTOM, null, List.of(),
                2, null, List.of("2032-01-02"), null)).hasMessageContaining("간격");
        assertThatThrownBy(() -> RepeatRule.plan(daily, RepeatRule.Frequency.CUSTOM, null, List.of(),
                null, null, List.of("2032-01-02"), 2)).hasMessageContaining("횟수");
        assertThatThrownBy(() -> RepeatRule.plan(daily, RepeatRule.Frequency.DAILY, "2032-01-02", List.of(1)))
                .hasMessageContaining("매주");
    }

    @Test void createStoresExtendedRuleMetadataAndReplaysOnlyIdenticalRequests() {
        Long dailyOwner = owner(), dailyId = add(dailyOwner, "2032-01-01").getId();
        var create = new RepeatService.Create(key(), repeat.view(dailyOwner, dailyId).version(),
                RepeatRule.Frequency.DAILY, null, List.of(), 2, null, null, 4);
        assertThat(repeat.create(dailyOwner, dailyId, create).affected()).isEqualTo(4);
        assertThat(repeat.create(dailyOwner, dailyId, create).affected()).isEqualTo(4);
        assertThat(rows(dailyOwner)).extracting(Schedule::getScheduleDate)
                .containsExactly(day("2032-01-01"), day("2032-01-03"), day("2032-01-05"), day("2032-01-07"));
        var view = repeat.view(dailyOwner, dailyId);
        assertThat(view.interval()).isEqualTo(2);
        assertThat(view.until()).isEqualTo(day("2032-01-07"));
        assertThat(view.count()).isEqualTo(4);
        assertThatThrownBy(() -> repeat.create(dailyOwner, dailyId, new RepeatService.Create(create.requestId(),
                create.version(), create.frequency(), create.until(), create.weekdays(), 3, null, null, 4)))
                .isInstanceOf(CalendarRuleException.class);

        Long customOwner = owner(), customId = add(customOwner, "2032-02-01").getId();
        repeat.create(customOwner, customId, new RepeatService.Create(key(), repeat.view(customOwner, customId).version(),
                RepeatRule.Frequency.CUSTOM, null, List.of(), null, null, List.of("2032-02-20", "2032-02-10"), null));
        assertThat(rows(customOwner)).extracting(Schedule::getScheduleDate)
                .containsExactly(day("2032-02-01"), day("2032-02-10"), day("2032-02-20"));
        var customView = repeat.view(customOwner, customId);
        assertThat(customView.frequency()).isEqualTo(RepeatRule.Frequency.CUSTOM);
        assertThat(customView.dates()).containsExactly("2032-02-10", "2032-02-20");
        assertThat(customView.until()).isEqualTo(day("2032-02-20"));
    }

    @Test void copiesAreRealSchedulesAndLegacyChangesAreSingleOccurrence() {
        Long u=owner(),id=add(u,"2032-01-31").getId();
        var create=rule(u,id,"2032-02-03"); repeat.create(u,id,create); repeat.create(u,id,create);
        var list=rows(u); assertThat(list).hasSize(4); assertThat(list.get(0).getId()).isEqualTo(id);
        assertThat(list).allSatisfy(s->{assertThat(s.isPrivateToMe()).isTrue(); assertThat(s.getEndDate()).isEqualTo(s.getScheduleDate().plusDays(1));});
        assertThat(calendar.month(u,YearMonth.of(2032,2)).schedules()).hasSize(4);
        var pivot=list.get(1); var stale=cmd(u,pivot.getId(),RepeatService.Scope.ALL,RepeatService.Action.UPDATE,"덮기");
        calendar.updateSchedule(u,pivot.getId(),pivot.getRevision(),new ScheduleInput(day("2032-02-06"),pivot.getStartTime(),pivot.getEndTime(),"예외",null,true));
        assertThatThrownBy(()->repeat.change(u,pivot.getId(),stale)).isInstanceOf(CalendarRuleException.class);
        assertThat(rows(u)).extracting(Schedule::getTitle).containsExactly("원본","원본","원본","예외");
        var following=cmd(u,pivot.getId(),RepeatService.Scope.FOLLOWING,RepeatService.Action.UPDATE,"수정");
        assertThat(repeat.change(u,pivot.getId(),following).affected()).isEqualTo(3);
        assertThat(repeat.change(u,pivot.getId(),following).affected()).isEqualTo(3);
        assertThat(rows(u)).extracting(Schedule::getTitle).containsExactly("원본","수정","수정","수정");
        var single=cmd(u,id,RepeatService.Scope.THIS,RepeatService.Action.DELETE,null);
        repeat.change(u,id,single); repeat.change(u,id,single); assertThat(rows(u)).hasSize(3);
        var all=cmd(u,pivot.getId(),RepeatService.Scope.ALL,RepeatService.Action.DELETE,null);
        assertThat(repeat.change(u,pivot.getId(),all).affected()).isEqualTo(3);
        assertThat(repeat.change(u,pivot.getId(),all).affected()).isEqualTo(3); assertThat(rows(u)).isEmpty();
    }

    @Test void allAndSingleUpdatesRetainDetailsAndDurationAndFollowingDeletionKeepsPrefix() {
        Long u=owner(); LocalDate first=day("2032-04-01");
        var details=new Schedule.Details("비공개 노트",false,"서울","https://example.test/place","teal");
        var source=calendar.createSchedule(u,new ScheduleInput(first,first.plusDays(1),LocalTime.of(23,0),LocalTime.of(1,0),"원본",5,true,details),null).schedule();
        Long id=source.getId(); repeat.create(u,id,rule(u,id,"2032-04-04"));
        Long pivot=rows(u).get(1).getId();
        repeat.change(u,id,new RepeatService.Change(key(),repeat.view(u,id).version(),RepeatService.Scope.ALL,
                RepeatService.Action.UPDATE,null,"2032-04-03","10:15"));
        assertThat(rows(u)).extracting(Schedule::getScheduleDate).containsExactly(first.plusDays(2),first.plusDays(3),first.plusDays(4),first.plusDays(5));
        assertThat(rows(u)).allSatisfy(s->{
            assertThat(s.getStartTime()).isEqualTo(LocalTime.of(10,15)); assertThat(s.getEndTime()).isEqualTo(LocalTime.of(12,15));
            assertThat(s.getEndDate()).isEqualTo(s.getScheduleDate()); assertThat(s.getRemindMinutes()).isEqualTo(5);
            assertThat(s.getMemo()).isEqualTo("비공개 노트"); assertThat(s.isMemoShared()).isFalse();
            assertThat(s.getAddress()).isEqualTo("서울"); assertThat(s.getMeetingUrl()).isEqualTo("https://example.test/place");
            assertThat(s.getEventColor()).isEqualTo("teal"); assertThat(s.isPrivateToMe()).isTrue();
        });
        repeat.change(u,pivot,cmd(u,pivot,RepeatService.Scope.THIS,RepeatService.Action.UPDATE,"하나"));
        assertThat(rows(u)).extracting(Schedule::getTitle).containsExactly("원본","하나","원본","원본");
        repeat.change(u,pivot,cmd(u,pivot,RepeatService.Scope.FOLLOWING,RepeatService.Action.DELETE,null));
        assertThat(rows(u)).extracting(Schedule::getId).containsExactly(id);
    }

    @Test void parallelReplayAndDifferentOwner() throws Exception {
        Long u=owner(),id=add(u,"2032-02-01").getId(); var create=rule(u,id,"2032-02-03");
        List<Callable<Object>> jobs=List.of(()->repeat.create(u,id,create),()->repeat.create(u,id,create));
        assertThat(Together.run(jobs)).allMatch(r->r instanceof RepeatService.Result); assertThat(rows(u)).hasSize(3);
        assertThatThrownBy(()->repeat.create(owner(),id,create)).hasMessageContaining("찾을 수");
        assertThatThrownBy(()->repeat.create(u,id,new RepeatService.Create(create.requestId(),create.version(),create.frequency(),"2032-02-04",List.of()))).isInstanceOf(CalendarRuleException.class);
    }

    @Test void failureOnLastDayRollsBackEarlierRowsAndMembership() {
        Long u=owner(),id=add(u,"2032-01-01").getId();
        for (int i=0;i<Schedule.MAX_PER_DAY;i++) add(u,"2032-01-03");
        assertThatThrownBy(()->repeat.create(u,id,rule(u,id,"2032-01-03"))).isInstanceOf(CalendarRuleException.class);
        assertThat(rows(u)).hasSize(51); assertThat(repeat.view(u,id).frequency()).isNull();
    }

    @Test void authenticatedApiMaterializesAndDeletesWithoutDuplicatingReplay() throws Exception {
        var session=TestAccounts.surveyed(mvc,"repeat-action@example.test","회원","STUDENT","SOLO");
        Long owner=users.findByEmail("repeat-action@example.test").orElseThrow().getId();
        Long id=add(owner,"2032-03-01").getId();
        String url="/api/calendar/repeat/"+id;
        String expectedVersion=repeat.view(owner,id).version();
        String body="""
                {"frequency":"WEEKLY","until":"2032-03-18","weekdays":[1,4],"version":"%s","requestId":"%s"}
                """.formatted(expectedVersion,key());
        for(int i=0;i<2;i++) mvc.perform(post(url).session(session).header(TestAccounts.HEADER,"fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        assertThat(rows(owner)).hasSize(6);
        String delete="""
                {"scope":"ALL","action":"DELETE","version":"%s","requestId":"%s"}
                """.formatted(repeat.view(owner,id).version(),key());
        for(int i=0;i<2;i++) mvc.perform(put(url).session(session).header(TestAccounts.HEADER,"fetch")
                .contentType(MediaType.APPLICATION_JSON).content(delete)).andExpect(status().isOk());
        mvc.perform(get(url).session(session)).andExpect(status().isNotFound());
        assertThat(rows(owner)).isEmpty();
    }

    @Test void protectedApiUsesOnlyOwnedSchedule() throws Exception {
        Long owner=owner(),id=add(owner,"2032-03-01").getId();
        var session=TestAccounts.surveyed(mvc,"repeat-api@example.test","검증","STUDENT","SOLO");
        mvc.perform(get("/api/calendar/repeat/"+id)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/calendar/repeat/"+id).session(session)).andExpect(status().isNotFound());
        mvc.perform(post("/api/calendar/repeat/"+id).session(session).header(TestAccounts.HEADER,"fetch").contentType(MediaType.APPLICATION_JSON)
                .content("{\"requestId\":\""+key()+"\",\"version\":\"stale\",\"frequency\":\"DAILY\",\"until\":\"2032-03-04\"}")).andExpect(status().isNotFound());
    }

    static LocalDate today() { return LocalDate.now(com.planner.config.TimeConfig.ZONE); }
    Schedule stored(Long u, LocalDate date, Integer remind) {
        return schedules.save(new Schedule(u,date,LocalTime.of(10,0),LocalTime.of(11,0),"알림",remind,true));
    }
    List<Schedule> around(Long u) {
        return schedules.findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(u,today().minusDays(40),today().plusDays(40));
    }
    // 등록 당시에는 미래였던 알림 중 일부가 이미 지난 상황을 재현한다.
    Long remindedSeries(Long u) {
        Long id=stored(u,today().minusDays(2),null).getId();
        repeat.create(u,id,rule(u,id,today().plusDays(2).toString()));
        for (var s:around(u)) {
            s.update(s.getScheduleDate(),null,s.getStartTime(),s.getEndTime(),s.getTitle(),10,true);
            schedules.save(s);
        }
        return id;
    }

    @Test void pastScheduleWithReminderCanRepeatWithoutReplayingPastAlerts() {
        Long u=owner(),id=stored(u,today().minusDays(3),10).getId();
        repeat.create(u,id,rule(u,id,today().plusDays(3).toString()));
        var list=around(u);
        assertThat(list).hasSize(7).allSatisfy(s->assertThat(s.getRemindMinutes()).isEqualTo(10));
        assertThat(list).filteredOn(s->!s.getId().equals(id) && s.getRemindAt().isBefore(LocalDateTime.now(com.planner.config.TimeConfig.ZONE)))
                .isNotEmpty().allSatisfy(s->assertThat(s.getRemindedAt()).isNotNull());
        assertThat(list).filteredOn(s->s.getScheduleDate().isAfter(today()))
                .hasSize(3).allSatisfy(s->assertThat(s.getRemindedAt()).isNull());
    }

    @Test void changingTimeOfWholeSeriesIsNotBlockedByPastOccurrences() {
        Long u=owner(),id=remindedSeries(u);
        var change=new RepeatService.Change(key(),repeat.view(u,id).version(),RepeatService.Scope.ALL,
                RepeatService.Action.UPDATE,null,null,"10:30");
        assertThat(repeat.change(u,id,change).affected()).isEqualTo(5);
        assertThat(around(u)).allSatisfy(s->assertThat(s.getStartTime()).isEqualTo(LocalTime.of(10,30)));
        assertThat(around(u)).filteredOn(s->s.getScheduleDate().isBefore(today()))
                .allSatisfy(s->assertThat(s.getRemindedAt()).isNotNull());
        assertThat(around(u)).filteredOn(s->s.getScheduleDate().isAfter(today()))
                .allSatisfy(s->assertThat(s.getRemindedAt()).isNull());
    }

    @Test void editingWholeSeriesFromTheEventFormIsNotBlockedByPastOccurrences() throws Exception {
        String email=key()+"@example.test";
        var session=TestAccounts.surveyed(mvc,email,"회원","STUDENT","SOLO");
        Long u=users.findByEmail(email).orElseThrow().getId(),id=remindedSeries(u);
        var pivot=around(u).get(4);
        String body="""
                {"requestId":"%s","version":"%s","scope":"ALL","schedule":{"date":"%s","startTime":"10:30","endTime":"11:30",
                "title":"알림","remindMinutes":10,"privateToMe":true,"revision":%d}}
                """.formatted(key(),repeat.view(u,pivot.getId()).version(),pivot.getScheduleDate(),pivot.getRevision());
        mvc.perform(put("/api/calendar/repeat/"+pivot.getId()+"/edit").session(session).header(TestAccounts.HEADER,"fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        assertThat(around(u)).allSatisfy(s->assertThat(s.getStartTime()).isEqualTo(LocalTime.of(10,30)));
    }

    @Test void movingAFutureSeriesIntoThePastStillRejectsTheReminder() {
        Long u=owner(),id=stored(u,today().plusDays(5),10).getId();
        repeat.create(u,id,rule(u,id,today().plusDays(7).toString()));
        var change=new RepeatService.Change(key(),repeat.view(u,id).version(),RepeatService.Scope.ALL,
                RepeatService.Action.UPDATE,null,today().minusDays(10).toString(),null);
        assertThatThrownBy(()->repeat.change(u,id,change)).hasMessageContaining("이미 지났어요");
    }

    @Test void addingAReminderToAWholeSeriesSkipsOnlyTheAlertThatHasPassed() throws Exception {
        String email=key()+"@example.test";
        var session=TestAccounts.surveyed(mvc,email,"회원","STUDENT","SOLO");
        Long u=users.findByEmail(email).orElseThrow().getId();
        // 첫 회차는 두 시간 뒤에 시작하므로 24시간 전 알림 시각은 이미 지났다.
        var start=LocalDateTime.now(com.planner.config.TimeConfig.ZONE).plusHours(2).withSecond(0).withNano(0);
        Long first=schedules.save(new Schedule(u,start.toLocalDate(),start.toLocalTime(),null,"알림",null,true)).getId();
        repeat.create(u,first,rule(u,first,start.toLocalDate().plusDays(3).toString()));
        for (String scope : List.of("THIS","ALL")) {
            var row=around(u).get(scope.equals("ALL") ? 2 : 0);
            String body="""
                    {"requestId":"%s","version":"%s","scope":"%s","schedule":{"date":"%s","startTime":"%s","title":"알림",
                    "remindMinutes":1440,"privateToMe":true,"revision":%d}}
                    """.formatted(key(),repeat.view(u,row.getId()).version(),scope,row.getScheduleDate(),row.getStartTime(),row.getRevision());
            mvc.perform(put("/api/calendar/repeat/"+row.getId()+"/edit").session(session).header(TestAccounts.HEADER,"fetch")
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(scope.equals("ALL") ? status().isOk() : status().isBadRequest());
        }
        var list=around(u);
        assertThat(list).hasSize(4).allSatisfy(s->assertThat(s.getRemindMinutes()).isEqualTo(1440));
        assertThat(list.get(0).getRemindedAt()).isNotNull();
        assertThat(list.subList(1,4)).allSatisfy(s->assertThat(s.getRemindedAt()).isNull());
    }

    @Test void turningAWholeSeriesIntoAllDayKeepsTheReminderOfLaterDays() throws Exception {
        String email=key()+"@example.test";
        var session=TestAccounts.surveyed(mvc,email,"회원","STUDENT","SOLO");
        Long u=users.findByEmail(email).orElseThrow().getId();
        // 첫 회차는 아직 시작 전이지만 종일로 바꾸면 하루 전 0시 알림은 이미 지났다.
        var start=LocalDateTime.now(com.planner.config.TimeConfig.ZONE).plusMinutes(5).withSecond(0).withNano(0);
        Long first=schedules.save(new Schedule(u,start.toLocalDate(),start.toLocalTime(),null,"알림",null,true)).getId();
        repeat.create(u,first,rule(u,first,start.toLocalDate().plusDays(3).toString()));
        var row=around(u).get(2);
        mvc.perform(put("/api/calendar/repeat/"+row.getId()+"/edit").session(session).header(TestAccounts.HEADER,"fetch")
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"requestId":"%s","version":"%s","scope":"ALL","schedule":{"date":"%s","allDay":true,"title":"알림",
                        "remindMinutes":1440,"privateToMe":true,"revision":%d}}
                        """.formatted(key(),repeat.view(u,row.getId()).version(),row.getScheduleDate(),row.getRevision())))
                .andExpect(status().isOk());
        var list=around(u);
        assertThat(list).hasSize(4).allSatisfy(s->assertThat(s.isAllDay()).isTrue());
        assertThat(list.get(0).getRemindedAt()).isNotNull();
        assertThat(list.subList(2,4)).allSatisfy(s->assertThat(s.getRemindedAt()).isNull());
    }

    @Test void repeatCopiesExtraRemindersAndAwayMarker() throws Exception {
        String email=key()+"@example.test";
        var session=TestAccounts.surveyed(mvc,email,"회원","STUDENT","SOLO");
        Long u=users.findByEmail(email).orElseThrow().getId(),id=add(u,"2032-05-01").getId();
        mvc.perform(put("/api/schedules/"+id+"/extra-reminders/1440").session(session).header(TestAccounts.HEADER,"fetch")).andExpect(status().isOk());
        mvc.perform(put("/api/calendar/collab/schedules/"+id+"/away").session(session).header(TestAccounts.HEADER,"fetch")
                .contentType(MediaType.APPLICATION_JSON).content("{\"enabled\":true}")).andExpect(status().isOk());
        repeat.create(u,id,rule(u,id,"2032-05-03"));
        for (var s:rows(u)) {
            mvc.perform(get("/api/schedules/"+s.getId()+"/extra-reminders").session(session))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.extraMinutes[0]").value(1440));
            mvc.perform(get("/api/calendar/collab/schedules/"+s.getId()).session(session))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.away").value(true));
        }
    }
}

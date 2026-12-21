// ====================================================================================
// 이 파일 한눈에 보기: RepeatTests.java
// ====================================================================================
// [한마디로]
// 반복 일정에서 날짜 계산, 저장, 수정, 삭제가 서로 잘 맞는지 확인하는 자동 점검표예요.
// 식당의 연습 장부에 예약을 넣고, 두 번 주문하거나 마지막 날이 꽉 차도 예상한 줄만 남는지 봐요.
//
// [언제 실행되나요]
// 팀원이 IntelliJ 에서 이 클래스 옆 실행 버튼을 누르거나 서버 테스트를 돌릴 때 실행돼요.
// 일정 도구의 "반복 적용"과 "반복 회차 관리"가 보내는 부탁을 흉내 내요.
//
// [앞뒤로 이어지는 파일]
// 날짜 계산은 RepeatRule.plan 을 직접 불러요. 저장은 RepeatService 를 거쳐 장부를 다시 읽어요.
// 아래쪽 두 검사는 MockMvc 라는 가짜 손님을 통해 RepeatController 의 주소로도 요청을 보내요.
//
// [이 파일에 나오는 낯선 말]
// - @Test 는 자동으로 실행할 점검 한 가지예요. assertThat(실제 값).isEqualTo(기대값)으로 비교해요.
// - assertThatThrownBy 는 문제가 생겨야 맞는 경우예요. 잘못된 부탁이 통과하면 오히려 검사가 실패해요.
// - 테스트 DB 는 연습용 장부예요. MockMvc 는 실제 브라우저를 열지 않고 서버 안에서 요청과 응답을 살펴봐요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 테스트도 제품 코드와 같은 repeat 묶음이라 그 안의 계산 도구를 직접 불러볼 수 있어요.
package com.planner.calendar.repeat;

// import static 은 assertThat, get, post 같은 도구 이름을 바로 쓰기 위한 준비예요.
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

// 스프링으로 서버의 구성 요소를 준비하고, 가짜 손님과 연습용 장부를 연결해요.
@SpringBootTest @AutoConfigureMockMvc @AutoConfigureTestDatabase
class RepeatTests {
    // @Autowired 는 준비된 도구를 이 칸에 넣어 달라는 뜻이에요. 위 두 개는 서비스, 다음 두 개는 장부 담당이에요.
    @Autowired RepeatService repeat;
    @Autowired CalendarService calendar;
    @Autowired ScheduleRepository schedules;
    @Autowired UserRepository users;
    @Autowired MockMvc mvc;

    // key 는 매번 새 요청 번호를 만들어요. 같은 부탁을 다시 보내는 실험에서는 처음 만든 번호를 재사용해요.
    static String key() { return UUID.randomUUID().toString(); }
    // day 는 "2032-01-31" 같은 글자를 날짜로 읽어서 며칠 뒤인지 계산할 수 있게 해요.
    static LocalDate day(String d) { return LocalDate.parse(d); }
    // owner 는 새 회원 한 명을 연습 장부에 쓰고 번호만 돌려줘요. 메일 주소에 새 번호를 넣어 서로 구분해요.
    Long owner() { return users.save(new User(key()+"@example.test","not-a-login","test")).getId(); }
    // add 는 지정한 날 밤 11시부터 다음 날 새벽 1시까지인 나만 보기 일정을 만들어요.
    Schedule add(Long u,String date) {
        LocalDate d=day(date);
        return calendar.createSchedule(u,new ScheduleInput(d,d.plusDays(1),LocalTime.of(23,0),LocalTime.of(1,0),"원본",null,true),null).schedule();
    }
    // rule 은 최신 상태를 읽은 뒤 종료일까지 매일 반복하는 설정을 만들어요. 매일이라 요일 목록은 비워요.
    RepeatService.Create rule(Long u,Long id,String end) {
        return new RepeatService.Create(key(),repeat.view(u,id).version(),RepeatRule.Frequency.DAILY,end,List.of());
    }
    // cmd 는 범위와 작업 종류, 제목을 넣어 변경 요청을 만들어요. 날짜와 시각은 그대로 둬요.
    RepeatService.Change cmd(Long u,Long id,RepeatService.Scope scope,RepeatService.Action action,String title) {
        return new RepeatService.Change(key(),repeat.view(u,id).version(),scope,action,title,null,null);
    }
    // rows 는 2032년에 시작하는 이 회원의 활성 일정을 날짜와 시각 순으로 다시 읽어 와요.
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

    // 첫 점검은 DB 없이 날짜만 계산해요. containsExactly 는 순서와 개수까지 모두 같아야 통과예요.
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
        // 1월 31일에서 시작하면 31일이 없는 2월과 4월은 건너뛰고, 종료일인 5월 31일은 포함해요.
        assertThat(RepeatRule.plan(jan,RepeatRule.Frequency.MONTHLY,"2032-05-31",null).dates()).containsExactly(jan,day("2032-03-31"),day("2032-05-31"));
        // 매주 월·금만 골라도 처음 고른 원본은 목록 맨 앞에 남아야 해요.
        assertThat(RepeatRule.plan(jan,RepeatRule.Frequency.WEEKLY,"2032-02-09",List.of(1,5)).dates()).containsExactly(jan,day("2032-02-02"),day("2032-02-06"),day("2032-02-09"));
        // 첫날을 포함하니 99일 뒤까지가 딱 100회예요. 하루 늘리면 한도 안내가 나와야 해요.
        assertThat(RepeatRule.plan(jan,RepeatRule.Frequency.DAILY,jan.plusDays(99).toString(),null).dates()).hasSize(100);
        assertThatThrownBy(()->RepeatRule.plan(jan,RepeatRule.Frequency.DAILY,jan.plusDays(100).toString(),null)).hasMessageContaining("100");
        // 366일 뒤는 첫날을 세면 367일째예요. 범위를 벗어난 날짜와 존재하지 않는 0번 요일도 거절해요.
        assertThatThrownBy(()->RepeatRule.plan(jan,RepeatRule.Frequency.MONTHLY,jan.plusDays(366).toString(),null)).hasMessageContaining("366");
        assertThatThrownBy(()->RepeatRule.plan(jan,RepeatRule.Frequency.WEEKLY,"2032-02-04",List.of(0))).isInstanceOf(CalendarRuleException.class);
    }

    // 두 번째 점검은 일반 편집과 반복 편집을 섞어 봐요. 기존 창에서 새 편집 내용을 덮어쓰면 안 돼요.
    @Test void copiesAreRealSchedulesAndLegacyChangesAreSingleOccurrence() {
        Long u=owner(),id=add(u,"2032-01-31").getId();
        // 같은 생성 요청을 두 번 보내도 1월 31일부터 2월 3일까지 총 네 건만 있어야 해요.
        var create=rule(u,id,"2032-02-03"); repeat.create(u,id,create); repeat.create(u,id,create);
        var list=rows(u); assertThat(list).hasSize(4); assertThat(list.get(0).getId()).isEqualTo(id);
        // allSatisfy 는 네 건을 하나씩 검사해요. 전부 비공개이고, 각자 다음 날 끝나야 해요.
        assertThat(list).allSatisfy(s->{assertThat(s.isPrivateToMe()).isTrue(); assertThat(s.getEndDate()).isEqualTo(s.getScheduleDate().plusDays(1));});
        // 첫 일정도 2월 1일 새벽에 끝나요. 그래서 2월 달력에 네 건 모두 나와야 해요.
        assertThat(calendar.month(u,YearMonth.of(2032,2)).schedules()).hasSize(4);
        // 전체 수정 요청을 미리 만들고, 그 뒤 일반 편집으로 둘째 회차만 6일로 옮겨 옛 요청을 보내요.
        var pivot=list.get(1); var stale=cmd(u,pivot.getId(),RepeatService.Scope.ALL,RepeatService.Action.UPDATE,"덮기");
        calendar.updateSchedule(u,pivot.getId(),pivot.getRevision(),new ScheduleInput(day("2032-02-06"),pivot.getStartTime(),pivot.getEndTime(),"예외",null,true));
        // 예전 버전은 거절돼야 해요. extracting 은 각 일정에서 제목만 뽑아서 비교해요.
        assertThatThrownBy(()->repeat.change(u,pivot.getId(),stale)).isInstanceOf(CalendarRuleException.class);
        assertThat(rows(u)).extracting(Schedule::getTitle).containsExactly("원본","원본","원본","예외");
        // 둘째 회차를 옮겼어도 "이번부터"는 원래 둘째·셋째·넷째를 뜻해요. 재시도해도 결과는 3회예요.
        // A moved exception still starts the original chain at Feb 1.
        var following=cmd(u,pivot.getId(),RepeatService.Scope.FOLLOWING,RepeatService.Action.UPDATE,"수정");
        assertThat(repeat.change(u,pivot.getId(),following).affected()).isEqualTo(3);
        assertThat(repeat.change(u,pivot.getId(),following).affected()).isEqualTo(3);
        assertThat(rows(u)).extracting(Schedule::getTitle).containsExactly("원본","수정","수정","수정");
        // 이번엔 첫 회차만 삭제해요. 남은 세 회차끼리는 계속 한 묶음이어야 전체 삭제까지 성공해요.
        var single=cmd(u,id,RepeatService.Scope.THIS,RepeatService.Action.DELETE,null);
        repeat.change(u,id,single); repeat.change(u,id,single); assertThat(rows(u)).hasSize(3);
        // 전체 삭제가 끝난 뒤 같은 요청이 와도 처리 기록 덕분에 3건이라는 답을 받을 수 있어요.
        var all=cmd(u,pivot.getId(),RepeatService.Scope.ALL,RepeatService.Action.DELETE,null);
        assertThat(repeat.change(u,pivot.getId(),all).affected()).isEqualTo(3);
        assertThat(repeat.change(u,pivot.getId(),all).affected()).isEqualTo(3); assertThat(rows(u)).isEmpty();
    }

    // 세 번째 점검은 시간이 바뀌어도 원래 길이와 상세 내용이 보존되는지 살펴봐요.
    @Test void allAndSingleUpdatesRetainDetailsAndDurationAndFollowingDeletionKeepsPrefix() {
        Long u=owner(); LocalDate first=day("2032-04-01");
        // 주소·메모·색과 5분 전 알림까지 주고 4월 1일부터 4일까지 총 네 건을 만들어요.
        var details=new Schedule.Details("비공개 노트",false,"서울","https://example.test/place","teal");
        var source=calendar.createSchedule(u,new ScheduleInput(first,first.plusDays(1),LocalTime.of(23,0),LocalTime.of(1,0),"원본",5,true,details),null).schedule();
        Long id=source.getId(); repeat.create(u,id,rule(u,id,"2032-04-04"));
        // 둘째 회차의 번호를 기억해 둬요. 전체 시작 날짜를 이틀 밀고 시작 시각은 오전 10시 15분으로 바꿔요.
        Long pivot=rows(u).get(1).getId();
        repeat.change(u,id,new RepeatService.Change(key(),repeat.view(u,id).version(),RepeatService.Scope.ALL,
                RepeatService.Action.UPDATE,null,"2032-04-03","10:15"));
        // 날짜들이 3~6일로 옮겨지고, 밤을 넘겼던 두 시간이 이제 같은 날 낮 12시 15분에 끝나야 해요.
        assertThat(rows(u)).extracting(Schedule::getScheduleDate).containsExactly(first.plusDays(2),first.plusDays(3),first.plusDays(4),first.plusDays(5));
        assertThat(rows(u)).allSatisfy(s->{
            assertThat(s.getStartTime()).isEqualTo(LocalTime.of(10,15)); assertThat(s.getEndTime()).isEqualTo(LocalTime.of(12,15));
            assertThat(s.getEndDate()).isEqualTo(s.getScheduleDate()); assertThat(s.getRemindMinutes()).isEqualTo(5);
            // 날짜·시간과 무관한 메모, 공개 여부, 주소, 링크, 색이 빠지지 않았는지도 하나씩 읽어요.
            assertThat(s.getMemo()).isEqualTo("비공개 노트"); assertThat(s.isMemoShared()).isFalse();
            assertThat(s.getAddress()).isEqualTo("서울"); assertThat(s.getMeetingUrl()).isEqualTo("https://example.test/place");
            assertThat(s.getEventColor()).isEqualTo("teal"); assertThat(s.isPrivateToMe()).isTrue();
        });
        // 둘째 회차만 수정하면 제목 하나만 바뀌고, 둘째부터 지우면 맨 처음 번호 하나만 남아야 해요.
        repeat.change(u,pivot,cmd(u,pivot,RepeatService.Scope.THIS,RepeatService.Action.UPDATE,"하나"));
        assertThat(rows(u)).extracting(Schedule::getTitle).containsExactly("원본","하나","원본","원본");
        repeat.change(u,pivot,cmd(u,pivot,RepeatService.Scope.FOLLOWING,RepeatService.Action.DELETE,null));
        assertThat(rows(u)).extracting(Schedule::getId).containsExactly(id);
    }

    // 네 번째 점검은 같은 요청이 거의 동시에 두 번 들어오는 상황이에요.
    @Test void parallelReplayAndDifferentOwner() throws Exception {
        Long u=owner(),id=add(u,"2032-02-01").getId(); var create=rule(u,id,"2032-02-03");
        // Callable 은 나중에 실행해 결과를 받는 일이에요. () -> 뒤의 두 일을 Together.run 으로 함께 출발시켜요.
        List<Callable<Object>> jobs=List.of(()->repeat.create(u,id,create),()->repeat.create(u,id,create));
        // 두 요청 모두 정상 결과를 받아도 실제 일정은 세 건이어야 해요. instanceof 는 결과의 종류를 확인해요.
        assertThat(Together.run(jobs)).allMatch(r->r instanceof RepeatService.Result); assertThat(rows(u)).hasSize(3);
        // 다른 회원이 같은 번호를 쓰거나, 원래 회원이 요청 번호를 재사용하면서 종료일만 바꾼 경우는 모두 막아야 해요.
        assertThatThrownBy(()->repeat.create(owner(),id,create)).hasMessageContaining("찾을 수");
        assertThatThrownBy(()->repeat.create(u,id,new RepeatService.Create(create.requestId(),create.version(),create.frequency(),"2032-02-04",List.of()))).isInstanceOf(CalendarRuleException.class);
    }

    // 다섯 번째 점검은 마지막 날만 실패시켜 앞선 저장도 취소되는지(롤백) 봐요.
    @Test void failureOnLastDayRollsBackEarlierRowsAndMembership() {
        Long u=owner(),id=add(u,"2032-01-01").getId();
        // 1일 원본은 한 건, 3일은 50건으로 가득 채워요. 2일에는 자리가 있어요.
        for (int i=0;i<Schedule.MAX_PER_DAY;i++) add(u,"2032-01-03");
        // 3일 때문에 반복 설정이 실패하면 처음 51건만 남고 1일 원본의 반복 설정도 비어 있어야 해요.
        assertThatThrownBy(()->repeat.create(u,id,rule(u,id,"2032-01-03"))).isInstanceOf(CalendarRuleException.class);
        assertThat(rows(u)).hasSize(51); assertThat(repeat.view(u,id).frequency()).isNull();
    }

    // 여섯 번째 점검은 로그인부터 화면처럼 해 봐요. session 은 로그인한 손님임을 기억하는 번호표예요.
    @Test void authenticatedApiMaterializesAndDeletesWithoutDuplicatingReplay() throws Exception {
        var session=TestAccounts.surveyed(mvc,"repeat-action@example.test","회원","STUDENT","SOLO");
        Long owner=users.findByEmail("repeat-action@example.test").orElseThrow().getId();
        Long id=add(owner,"2032-03-01").getId();
        // URL 은 요청 주소예요. %s 두 자리는 formatted 가 현재 버전과 요청 번호로 채워요.
        String url="/api/calendar/repeat/"+id;
        String expectedVersion=repeat.view(owner,id).version();
        String body="""
                {"frequency":"WEEKLY","until":"2032-03-18","weekdays":[1,4],"version":"%s","requestId":"%s"}
                """.formatted(expectedVersion,key());
        // 같은 번호로 POST(생성)를 두 번 보내요. andExpect 는 실제 응답이 기대와 맞는지 봐요.
        for(int i=0;i<2;i++) mvc.perform(post(url).session(session).header(TestAccounts.HEADER,"fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
        // 매주 월·목을 골라 원본 3월 1일과 4·8·11·15·18일, 총 여섯 건이어야 해요.
        assertThat(rows(owner)).hasSize(6);
        // 바뀐 버전을 다시 읽고 전체 삭제 주문서를 만들어요. 삭제는 회차 관리의 PUT(변경)으로 보내요.
        String delete="""
                {"scope":"ALL","action":"DELETE","version":"%s","requestId":"%s"}
                """.formatted(repeat.view(owner,id).version(),key());
        for(int i=0;i<2;i++) mvc.perform(put(url).session(session).header(TestAccounts.HEADER,"fetch")
                .contentType(MediaType.APPLICATION_JSON).content(delete)).andExpect(status().isOk());
        // 화면에서 찾으면 404이고 장부에서도 활성 일정이 없어야 해요.
        mvc.perform(get(url).session(session)).andExpect(status().isNotFound());
        assertThat(rows(owner)).isEmpty();
    }

    // 마지막 점검은 내 일정만 조작할 수 있는지 확인해요. 일정 소유자와 로그인 회원을 다르게 만들어요.
    @Test void protectedApiUsesOnlyOwnedSchedule() throws Exception {
        Long owner=owner(),id=add(owner,"2032-03-01").getId();
        var session=TestAccounts.surveyed(mvc,"repeat-api@example.test","검증","STUDENT","SOLO");
        // 로그인하지 않으면 401, 로그인해도 남의 번호면 조회와 반복 적용 모두 404여야 해요.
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

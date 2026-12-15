// ====================================================================================
// 이 파일 한눈에 보기: TrashApiTests.java
// ====================================================================================
// [한마디로]
// 일정을 지우고 되살릴 때 달력, 팀 검색, 알림, 휴지통에 남는 내용까지 확인하는 자동 점검이에요.
// 식당의 연습 장부에서 예약을 취소한 뒤 주인만 복원할 수 있는지, 빈자리가 하나인데 두 예약을
// 함께 되살리면 어떻게 되는지, 보관 기한을 넘겨도 취소 기록을 볼 수 있는지 살펴봐요.
//
// [언제 실행되나요]
// IntelliJ 에서 이 클래스를 실행하거나 서버 테스트를 돌릴 때예요. @Test 가 붙은 세 가지 경우를 검사해요.
//
// [앞뒤로 이어지는 파일]
// MockMvc(가짜 손님) → 일반 달력·팀·알림·휴지통의 각 창구 → 연습 장부.
// 동시 복원은 Together 로 TrashService 를 직접 불러요. 마지막에는 SQL 로 장부의 실제 줄 수도 세요.
//
// [이 파일에 나오는 낯선 말]
// - 테스트 DB 는 연습하는 장부예요. 평소 달력에서 안 보이는 것과 장부에서도 줄이 지워진 것은 구분해서 검사해요.
// - andExpect 는 요청의 답을, assertThat 은 실제 값을 기대와 비교해요. 틀리면 그 검사가 실패해요.
// - revision 은 일정이 바뀔 때 올라가는 번호예요. 옛 화면에서 실수로 또 지우거나 복원하는 것을 막아 줘요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 경로 중 src/test 는 점검용 코드라는 표시이고 trash 는 휴지통 묶음이에요.
package com.planner.calendar.trash;

// import static 으로 요청을 만드는 get, post, delete 와 결과 확인 도구를 바로 불러요.
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static com.planner.support.TestAccounts.HEADER;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.Callable;
import com.planner.support.Together;
import com.planner.calendar.CalendarRuleException;
import com.planner.calendar.Schedule;
import java.time.LocalDateTime;
import com.jayway.jsonpath.JsonPath;
import com.planner.calendar.ScheduleRepository;
import com.planner.notification.Notification;
import com.planner.notification.NotificationRepository;
import com.planner.support.TestAccounts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// 스프링이 테스트용 구성을 준비해요. 실제 브라우저 대신 가짜 손님을 쓰고 연습용 장부를 연결해요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class TrashApiTests {
    // @Autowired 로 주방과 장부 담당, 시계 등을 받아요. db 로는 일반 조회에서 가려진 줄까지 확인할 수 있어요.
    @Autowired MockMvc mvc;
    @Autowired ScheduleRepository schedules;
    @Autowired NotificationRepository notifications;
    @Autowired TrashService trash;
    @Autowired JdbcTemplate db;
    @Autowired Clock clock;
    // CONTENT 는 매번 같은 일정으로 실험하려고 준비한 요청 글이에요. 두 달에 걸치고 메모와 알림이 있는
    // 나만 보기 일정이에요. 요청 번호도 고정해 이전 요청이 다시 도착했을 때를 재현해요.
    private static final String CONTENT = """
            {"date":"2035-12-30","endDate":"2036-01-02","startTime":"12:00","endTime":"13:00","title":"private-goal",
             "remindMinutes":30,"privateToMe":true,"memo":"private-note","address":"private-place","eventColor":"teal",
             "meetingUrl":"https://example.org/room","requestId":"stable-key"}
            """;

    // user 는 가입과 설문을 끝낸 회원의 로그인 번호표를 만들어요. name 으로 회원을 구분해요.
    MockHttpSession user(String name) throws Exception {
        return TestAccounts.surveyed(mvc, "trash-" + name + "@example.com", "테스트", "STUDENT", "TEAM");
    }
    // create 는 그 회원으로 일반 달력에 일정 추가를 요청해요. ResultActions 는 이어서 응답을 검사할 수 있는 값이에요.
    ResultActions create(MockHttpSession who) throws Exception {
        return mvc.perform(post("/api/schedules/range").session(who).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON).content(CONTENT));
    }
    // id 는 실제로 일정을 만들고 201(생성 성공)인지 본 뒤 응답의 id 칸을 숫자로 읽어요.
    long id(MockHttpSession who) throws Exception {
        return ((Number) JsonPath.read(create(who).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id")).longValue();
    }
    // remove 는 일정 번호와 화면에서 본 변경 번호로 삭제해요. "" + revision 은 숫자를 글자로 바꿔요.
    ResultActions remove(MockHttpSession who, long id, int revision) throws Exception {
        return mvc.perform(delete("/api/schedules/{id}", id).session(who).header(HEADER, "fetch").param("revision", "" + revision));
    }
    // restore 는 같은 정보를 휴지통의 복원 주소로 보내요. 누가 보냈는지는 who 에 담겨요.
    ResultActions restore(MockHttpSession who, long id, int revision) throws Exception {
        return mvc.perform(post("/api/calendar/trash/{id}/restore", id).session(who).header(HEADER, "fetch").param("revision", "" + revision));
    }

    // 첫 번째 점검은 두 회원을 한 팀으로 만들어요. 같은 팀원이라도 남의 일정을 삭제하거나 복원할 수 없어야 해요.
    @Test void originalDeleteHidesFromAllActiveReadsAndOwnerAloneCanRestoreTheSameRow() throws Exception {
        var owner = user("owner"); var other = user("other"); long id = id(owner);
        String team = mvc.perform(post("/api/teams").session(owner).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"휴지통 검증팀\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        // 만든 팀의 응답에서 초대 코드를 꺼내 다른 회원을 가입시켜요.
        mvc.perform(post("/api/teams/join").session(other).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON)
                .content("{\"inviteCode\":\"" + JsonPath.read(team, "$.team.inviteCode") + "\"}")).andExpect(status().isOk());
        // 삭제 전 원본을 기억하고 일부러 읽지 않은 알림 한 개도 넣어 둬요.
        var row = schedules.findById(id).orElseThrow(); long uid = row.getUserId();
        notifications.save(new Notification(uid, id, "private-alert", LocalDateTime.now(clock)));
        // 다른 사람이면 404, 주인이라도 변경 번호가 틀리면 409예요. 맞는 번호로 한 번만 삭제되고 204가 나와야 해요.
        remove(other, id, 0).andExpect(status().isNotFound());
        remove(owner, id, 3).andExpect(status().isConflict());
        remove(owner, id, 0).andExpect(status().isNoContent());
        remove(owner, id, 0).andExpect(status().isNotFound());
        // 일반 일정 조회에서 사라지고 개수에도 포함되지 않아야 해요. 알림을 처리했다고 표시할 수 있는 줄도 0개예요.
        assertThat(schedules.findById(id)).isEmpty(); assertThat(schedules.countByUserId(uid)).isZero();
        assertThat(schedules.markReminded(id, row.getRemindAt(), row.getRemindAt())).isZero();
        // 12월과 1월 양쪽 개인 달력에서 사라져야 해요. 동료가 보는 팀 달력도 확인해요.
        for (String month : new String[]{"2035-12", "2036-01"}) mvc.perform(get("/api/calendar").session(owner).param("month", month)).andExpect(jsonPath("$.schedules").isEmpty());
        mvc.perform(get("/api/teams/calendar").session(other).param("month", "2036-01"))
                .andExpect(jsonPath("$.members[0].schedules").isEmpty());
        // 제목으로 개인 검색, 날짜로 팀 검색을 해요. 두 응답의 items 목록이 모두 비어 있어야 해요.
        mvc.perform(get("/api/calendar/search").session(owner).param("q", "private-goal")).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get("/api/calendar/search").session(other).param("scope", "team").param("q", "2036-01"))
                .andExpect(jsonPath("$.items").isEmpty());
        // 알림 목록과 읽지 않은 수도 확인해요. 휴지통에서 변경 번호 1로 보이는 쪽은 주인뿐이에요.
        mvc.perform(get("/api/notifications").session(owner)).andExpect(jsonPath("$.items").isEmpty()).andExpect(jsonPath("$.unreadCount").value(0));
        mvc.perform(get("/api/calendar/trash").session(other)).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get("/api/calendar/trash").session(owner)).andExpect(jsonPath("$.items[0].id").value(id)).andExpect(jsonPath("$.items[0].revision").value(1))
                .andExpect(jsonPath("$.items[0].startTime").value("12:00")).andExpect(jsonPath("$.items[0].endTime").value("13:00"));
        // 동료의 복원과 주인의 낡은 요청은 실패해야 해요. 처음 만들었던 요청을 다시 보내도 복원되면 안 돼요.
        restore(other, id, 1).andExpect(status().isNotFound()); restore(owner, id, 0).andExpect(status().isConflict());
        create(owner).andExpect(status().isConflict()); // Retransmitting the original create must not resurrect the row.
        // 주인이 정확한 번호로 복원하면 성공해요. 똑같이 한 번 더 시도하면 이미 휴지통에 없으므로 404예요.
        restore(owner, id, 1).andExpect(status().isNoContent()); restore(owner, id, 1).andExpect(status().isNotFound());
        // 같은 번호로 다시 조회해 변경 번호는 2가 됐고 날짜, 알림 시각, 메모와 상세 정보가 보존됐는지 살펴봐요.
        var back = schedules.findById(id).orElseThrow();
        assertThat(back.getRevision()).isEqualTo(2); assertThat(back.getEndDate()).isEqualTo(row.getEndDate());
        assertThat(back.getScheduleDate()).isEqualTo(row.getScheduleDate()); assertThat(back.getRemindAt()).isEqualTo(row.getRemindAt());
        assertThat(back.getMemo()).isEqualTo("private-note"); assertThat(back.getAddress()).isEqualTo("private-place");
        assertThat(back.getMeetingUrl()).isEqualTo("https://example.org/room"); assertThat(back.getEventColor()).isEqualTo("teal");
        // 나만 보기도 유지되고 읽지 않은 알림은 다시 한 건이어야 해요.
        assertThat(back.isPrivateToMe()).isTrue(); assertThat(notifications.countByUserIdAndReadAtIsNull(uid)).isOne();
        // 재삭제한 뒤 처음 삭제 때의 번호 1로 복원을 시도해요. 같은 일정이라도 다른 차례라서 409가 맞아요.
        remove(owner, id, 0).andExpect(status().isConflict());
        remove(owner, id, 2).andExpect(status().isNoContent()); restore(owner, id, 1).andExpect(status().isConflict());
    }

    // 두 번째 점검은 자리가 하나만 남은 날에 두 복원 요청이 동시에 들어오는 상황이에요.
    @Test void simultaneousRestoresCannotExceedTheDailyCap() throws Exception {
        var owner = user("capacity"); long first = id(owner);
        var original = schedules.findById(first).orElseThrow(); long uid = original.getUserId();
        // Supplier 는 get()을 부를 때마다 새 일정을 만들어 주는 도구예요. () -> 뒤에 만들 방법을 적어요.
        java.util.function.Supplier<Schedule> newRow = () -> new Schedule(uid, original.getScheduleDate(), original.getStartTime(), null, "test", null, false);
        long second = schedules.save(newRow.get()).getId();
        // 같은 날 일정 두 건을 지우고, 다른 일정 49건을 채워 한 자리만 남겨요.
        remove(owner, first, 0).andExpect(status().isNoContent()); remove(owner, second, 0).andExpect(status().isNoContent());
        schedules.saveAll(java.util.stream.IntStream.range(0, Schedule.MAX_PER_DAY - 1).mapToObj(n -> newRow.get()).toList());
        // Together.run 으로 서로 다른 두 복원을 같이 시작해요. 서비스를 직접 부르므로 성공하면 이 코드가 204를 돌려줘요.
        var outcomes = Together.run(List.<Callable<Object>>of(() -> { trash.restore(uid, first, 1); return 204; }, () -> { trash.restore(uid, second, 1); return 204; }));
        // filter 로 성공과 409 예외를 각각 세어요. 어느 요청이 먼저였든 성공 하나, 실패 하나여야 해요.
        assertThat(outcomes.stream().filter(x -> x.equals(204)).count()).isOne();
        assertThat(outcomes.stream().filter(x -> x instanceof CalendarRuleException e && e.getStatus().value() == 409).count()).isOne();
        // 그 결과 휴지통에는 한 건, 달력에는 한도인 50건이 남아야 해요.
        assertThat(trash.list(uid, 0).items()).hasSize(1); assertThat(schedules.countByUserId(uid)).isEqualTo(Schedule.MAX_PER_DAY);
    }

    // 세 번째 점검은 기한 만료와 실제 정리를 구분해요. 먼저 일정과 알림을 만들고 일정을 지워요.
    @Test void deadlineIsEnforcedBeforeCleanupAndPurgeDeletesTheArchivedRowAndItsNotificationOnly() throws Exception {
        var owner = user("expiry"); long id = id(owner); long uid = schedules.findById(id).orElseThrow().getUserId();
        notifications.save(new Notification(uid, id, "purge-me", LocalDateTime.now(clock)));
        remove(owner, id, 0).andExpect(status().isNoContent());
        // 한 달을 기다리지 않고 연습 장부에서 삭제 시각을 30일 전으로 바꿔요.
        db.update("update schedules set deleted_at = ? where id = ?", LocalDateTime.now(clock).minusDays(30), id);
        // 정리 작업 전부터 목록이 비고 복원이 거절돼야 해요. 그 뒤 정리를 직접 실행해요.
        mvc.perform(get("/api/calendar/trash").session(owner)).andExpect(jsonPath("$.items").isEmpty());
        restore(owner, id, 1).andExpect(status().isNotFound()); trash.purgeExpired();
        // count(*) 로 원본 표를 세어요. 해당 일정과 관련 알림이 실제로 0줄이어야 해요.
        assertThat(db.queryForObject("select count(*) from schedules where id = ?", Long.class, id)).isZero();
        assertThat(db.queryForObject("select count(*) from notifications where schedule_id = ?", Long.class, id)).isZero();
    }

    @Test void duplicateAllDayRestoreRequiresExplicitChoiceAndNeverMerges() throws Exception {
        var owner = user("restore-choice");
        long uid = schedules.findById(id(owner)).orElseThrow().getUserId();
        var date = LocalDate.of(2037, 1, 1);
        var archived = new Schedule(uid, date, LocalTime.MIDNIGHT, LocalTime.of(23, 59), "새해", null, false);
        archived.applyDetails(new Schedule.Details("원본 메모", false, null, null, null));
        long original = schedules.save(archived).getId();
        remove(owner, original, 0).andExpect(status().isNoContent());
        long candidate = schedules.save(new Schedule(uid, date, date, LocalTime.MIDNIGHT, LocalTime.of(23, 59),
                "새해", null, false, null)).getId();
        restore(owner, original, 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_SCHEDULE"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("#" + candidate)))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("다른 항목: 메모")));
        assertThat(schedules.findById(original)).isEmpty();
        mvc.perform(post("/api/calendar/trash/{id}/restore", original).session(owner).header(HEADER, "fetch")
                .param("revision", "1").param("keepBoth", "true")).andExpect(status().isNoContent());
        assertThat(schedules.findById(original).orElseThrow().getMemo()).isEqualTo("원본 메모");
        assertThat(schedules.findById(candidate).orElseThrow().getMemo()).isNull();
        assertThat(schedules.countByUserIdAndScheduleDate(uid, date)).isEqualTo(2);
    }

    @Test void latestOnUsesOnlyStartDayForUnknownEndButIncludesAllDayThroughLastDay() throws Exception {
        var owner = user("latest-legacy");
        long uid = schedules.findById(id(owner)).orElseThrow().getUserId();
        var first = LocalDate.of(2037, 1, 12);
        var last = first.plusDays(2);
        var now = LocalDateTime.now(clock);
        var allDay = new Schedule(uid, first, last, LocalTime.MIDNIGHT, LocalTime.of(23, 59), "종일", null, false, null);
        allDay.moveToTrash(now.minusHours(1));
        long allDayId = schedules.save(allDay).getId();
        var legacy = new Schedule(uid, first, last, LocalTime.NOON, null, "종료 미정", null, false, null);
        legacy.moveToTrash(now);
        long legacyId = schedules.save(legacy).getId();

        var item = trash.latestOn(uid, first).items().get(0);
        assertThat(item.id()).isEqualTo(legacyId);
        assertThat(item.startTime()).isEqualTo("12:00");
        assertThat(item.endTime()).isNull();
        assertThat(item.endDate()).isNull();
        assertThat(trash.list(uid, 0).items().get(0)).isEqualTo(item);
        for (var day : java.util.List.of(first.plusDays(1), last)) {
            var candidate = trash.latestOn(uid, day).items().get(0);
            assertThat(candidate.id()).isEqualTo(allDayId);
            assertThat(candidate.endDate()).isEqualTo(last);
            assertThat(candidate.startTime()).isEqualTo("00:00");
            assertThat(candidate.endTime()).isEqualTo("23:59");
        }
        assertThat(trash.latestOn(uid, last.plusDays(1)).items()).isEmpty();
    }

    @Test void latestOnFiltersBeforeLimitingAndExcludesMidnightEnd() throws Exception {
        var owner = user("latest-date");
        var other = user("latest-other");
        long uid = schedules.findById(id(owner)).orElseThrow().getUserId();
        long otherUid = schedules.findById(id(other)).orElseThrow().getUserId();
        var date = LocalDate.of(2037, 1, 1);
        var now = LocalDateTime.now(clock).withNano(0);
        var period = new Schedule(uid, date.minusDays(2), date, LocalTime.NOON, LocalTime.of(1, 0), "기간", null, false, null);
        period.moveToTrash(now.minusHours(1));
        long periodId = schedules.save(period).getId();
        var overnight = new Schedule(uid, date.minusDays(1), LocalTime.NOON, LocalTime.of(2, 0), "야간", null, false);
        overnight.moveToTrash(now.minusHours(1));
        long overnightId = schedules.save(overnight).getId();
        var midnight = new Schedule(uid, date.minusDays(2), date, LocalTime.NOON, LocalTime.MIDNIGHT, "자정", null, false, null);
        midnight.moveToTrash(now);
        schedules.save(midnight);
        var foreign = new Schedule(otherUid, date, LocalTime.NOON, null, "다른 회원", null, false);
        foreign.moveToTrash(now);
        schedules.save(foreign);
        var expired = new Schedule(uid, date.plusDays(1), LocalTime.NOON, null, "만료", null, false);
        expired.moveToTrash(now.minusDays(31));
        schedules.save(expired);
        schedules.saveAll(java.util.stream.IntStream.range(0, 41).mapToObj(n -> {
            var unrelated = new Schedule(uid, date.plusDays(2), LocalTime.NOON, null, "다른 날짜" + n, null, false);
            unrelated.moveToTrash(now);
            return unrelated;
        }).toList());
        mvc.perform(get("/api/calendar/trash/latest").session(owner).param("date", date.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].startTime").value("12:00")).andExpect(jsonPath("$.items[0].endTime").value("02:00"))
                .andExpect(jsonPath("$.items[0].id").value(overnightId)).andExpect(jsonPath("$.hasMore").value(false));
        restore(owner, overnightId, 1).andExpect(status().isNoContent());
        assertThat(trash.latestOn(uid, date).items()).extracting(TrashService.Item::id).containsExactly(periodId);
        assertThat(trash.latestOn(uid, date.plusDays(1)).items()).isEmpty();
    }
}

// ====================================================================================
// 이 파일 한눈에 보기: MultiReminderTests.java
// ====================================================================================
// [회의 하나에 알림을 두 개 고르면 어떻게 될까요?]
// 내 달력 1월 2일 09시 '회의'에 하루 전과 10분 전을 골랐다고 해요. 종에는 1월 1일 09시에
// 한 건, 1월 2일 08시 50분에 한 건이 생겨야 해요. 같은 항목을 두 번 눌러도, 서버가 두 번
// 확인해도, 회의 제목만 고쳐도 이미 만든 건을 또 만들면 안 돼요.
//
// [하루를 기다리지 않고 확인하는 방법]
// 테스트가 ReminderService.sendDueReminders에 '지금이라고 가정할 시각'을 직접 넣어요.
// 한 번은 알릴 때보다 1초 앞서, 한 번은 정확히 그때에 넣어 두 결과를 비교할 수 있어요.
// DB에 몇 건 저장됐는지와 종을 연 회원에게 무엇이 보이는지를 따로 확인해요. 휴지통에 있는
// 일정은 DB에 기록이 남아 있어도 종과 안 읽은 개수에서는 빠져야 하거든요.
//
// [무엇을 실제로 실행하나요?]
// Spring의 요청 처리 코드와 저장소를 테스트용 DB에 연결해요. MockMvc는 브라우저 역할을
// 대신해 서버 안으로 요청을 보내요. 실제 브라우저 화면이나 외부 메일 수신 여부는 확인하지 않아요.
// @Test 하나가 한 상황이고, assertThat(실제 값).isEqualTo(기대값)이 다르면 그 시험이 실패해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

package com.planner.notification;

// import static은 가져온 메서드 이름만으로 부를 수 있게 해요. get은 조회, put은 설정,
// delete는 해제, post는 여기서 복원 요청을 만들어요. status는 응답 번호, jsonPath는 응답 내용을 봐요.
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static com.planner.support.TestAccounts.HEADER;

import com.planner.auth.LoginSession;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.support.TestAccounts;
import com.planner.support.Together;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;

// 스프링을 테스트용으로 켜고, 가짜 브라우저와 테스트용 DB를 준비하라는 이름표들이에요.
@SpringBootTest @AutoConfigureMockMvc @AutoConfigureTestDatabase
class MultiReminderTests {
    // @Autowired를 보고 스프링이 각 칸에 필요한 도구를 넣어 줘요. dispatcher는 알림을 만들고
    // schedules는 일정을 읽고 저장해요. db는 SQL이라는 DB 명령으로 표의 실제 값을 확인해요.
    @Autowired MockMvc mvc;
    @Autowired ReminderService dispatcher;
    @Autowired ScheduleRepository schedules;
    @Autowired JdbcTemplate db;
    @Autowired Clock clock;
    @Autowired com.planner.calendar.trash.TrashService trash;
    // factory는 작업 담당 객체를 새로 만들어 볼 때 써요. 기존 객체가 기억하는 값에 기대지 않는지 확인해요.
    @Autowired org.springframework.beans.factory.config.AutowireCapableBeanFactory factory;
    // owner는 일정 주인의 로그인 상태, id는 일정 번호예요. start는 모든 예에서 쓸 회의 시작 시각이에요.
    MockHttpSession owner;
    Long id;
    final LocalDateTime start = LocalDateTime.of(2042, 1, 2, 9, 0);

    // 7번 일정이라면 /api/schedules/7/extra-reminders가 돼요. 뒤에 /10처럼 분 수를 붙여 쓸 수도 있어요.
    String endpoint() { return "/api/schedules/" + id + "/extra-reminders"; }

    // 각 시험에서 이름이 다른 회원을 만들고 설문까지 거친 뒤 그 회원의 회의 하나를 저장해요.
    // legacy는 일정 자체에 붙는 기본 알림이에요. 10은 10분 전, null은 기본 알림 없음이에요.
    // save가 돌려준 일정에서 번호를 꺼내 두면 이 시험의 회의만 골라서 확인할 수 있어요.
    void fixture(String name, Integer legacy) throws Exception {
        owner = TestAccounts.surveyed(mvc, "multi-" + name + "@example.com", "알림", "STUDENT", "SOLO");
        id = schedules.save(new Schedule((Long)owner.getAttribute(LoginSession.USER_ID), start.toLocalDate(),
                start.toLocalTime(), null, "회의", legacy, false)).getId();
    }

    // @AfterEach는 시험 하나가 끝날 때마다 실행해요. 일정이 생겼으면 그 번호로 일정 줄을 지워요.
    // SQL의 물음표 자리에는 뒤에서 넘긴 id가 들어가요. 다른 시험의 일정을 건드리지 않아요.
    @AfterEach void clean() { if (id != null) db.update("delete from schedules where id=?", id); }

    // 회원이 추가 알림에 체크한 것처럼 요청해요. session은 누구인지, header는 화면에서 보낸
    // 변경 요청이라는 표시예요. andExpect는 응답 상태가 200(성공)이어야 한다는 확인이에요.
    void add(int lead) throws Exception {
        mvc.perform(put(endpoint() + "/" + lead).session(owner).header(HEADER, "fetch")).andExpect(status().isOk());
    }

    // 이 일정 번호의 알림이 DB에 실제로 몇 줄 있는지 세요. Integer.class는 숫자로 받아 달라는 뜻이에요.
    int count() { return db.queryForObject("select count(*) from notifications where schedule_id=?", Integer.class, id); }

    // 편집 화면을 거치지 않고 일정의 시작·제목·기본값을 직접 바꿔 저장해요.
    // orElseThrow는 있어야 할 일정이 없으면 예외를 던져 시험이 거기서 멈추게 해요.
    void edit(LocalDateTime time, String title, Integer legacy) {
        var s = schedules.findById(id).orElseThrow();
        s.update(time.toLocalDate(), null, time.toLocalTime(), null, title, legacy, false);
        schedules.save(s);
    }

    @Test void expiredChoicesAndRemovedReminderStayOutOfTheBell() throws Exception {
        fixture("choices", null);
        add(60);
        var soon = LocalDateTime.now(clock).plusMinutes(20).withSecond(0).withNano(0);
        edit(soon, "회의", null);
        mvc.perform(get(endpoint()).session(owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.expiredMinutes").value(org.hamcrest.Matchers.contains(30, 60, 1440)))
                .andExpect(jsonPath("$.extraMinutes[0]").value(60));
        mvc.perform(delete(endpoint() + "/60").session(owner).header(HEADER, "fetch"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.extraMinutes.length()").value(0));
        add(5);
        dispatcher.sendDueReminders(soon.minusMinutes(6));
        assertThat(count()).isZero();
        dispatcher.sendDueReminders(soon.minusMinutes(5));
        dispatcher.sendDueReminders(soon.minusMinutes(4));
        assertThat(count()).isEqualTo(1);
    }

    // 첫 시험은 '한 칸을 두 번 눌렀을 때'와 '자동 작업이 동시에 두 번 돌 때'를 함께 확인해요.
    @Test void primaryAndExtrasReachExistingBellOnceEvenAcrossConcurrentRuns() throws Exception {
        fixture("bell", 10);
        // 기본과 같은 10분 전 한 번, 하루 전 두 번을 요청해도 추가 목록에는 하루 전 한 개만 있어야 해요.
        add(10); add(1440); add(1440);
        // $.primaryMinutes는 응답 맨 위의 기본값, extraMinutes[0]은 추가 목록 첫 항목이에요.
        mvc.perform(get(endpoint()).session(owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.primaryMinutes").value(10)).andExpect(jsonPath("$.extraMinutes.length()").value(1))
                .andExpect(jsonPath("$.extraMinutes[0]").value(1440));
        // 하루 전보다 1초 이르면 종에 미리 들어가면 안 돼요. isZero는 0건인지 확인해요.
        dispatcher.sendDueReminders(start.minusDays(1).minusSeconds(1)); assertThat(count()).isZero();
        var due = start.minusDays(1);
        // 같은 시각의 작업 두 개를 Together로 같이 시작해요. () -> 뒤는 나중에 실행할 일이에요.
        // Together는 중간에 난 예외도 결과로 돌려주므로 둘 다 숫자였는지 먼저 확인해요.
        // 한쪽이 실패해 우연히 1건만 남은 경우와 두 쪽이 성공해서 정확히 1건만 만든 경우를 구분해요.
        assertThat(Together.run(List.of(() -> dispatcher.sendDueReminders(due), () -> dispatcher.sendDueReminders(due))))
                .allMatch(result -> result instanceof Integer);
        assertThat(count()).isEqualTo(1);
        // 10분 전과 그 1분 뒤에도 돌려 봐요. 종에는 총 2건이 최신순으로 보여야 해요.
        // 목록의 0번은 방금 온 10분 전 알림이고 1번은 먼저 온 하루 전 알림이에요.
        dispatcher.sendDueReminders(start.minusMinutes(10)); dispatcher.sendDueReminders(start.minusMinutes(9));
        mvc.perform(get("/api/notifications").session(owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(2)).andExpect(jsonPath("$.items[1].message").value("일정 알림 · 1월 2일 09:00 회의 (하루 전 알림)"))
                .andExpect(jsonPath("$.items[0].message").value("일정 알림 · 1월 2일 09:00 회의"));
    }

    // 서버가 늦게 켜진 상황이에요. 알릴 시각을 둘 다 놓쳤어도 아직 회의 전이면 두 건을 따라잡아요.
    @Test void freshDispatcherUsesDatabaseReceiptsAndCatchesUpOnlyBeforeStart() throws Exception {
        fixture("restart", null); add(1440); add(10);
        var due = start.minusMinutes(3);
        dispatcher.sendDueReminders(due);
        assertThat(count()).isEqualTo(2);
        // 남은 시간은 둘 다 3분이지만 원래 골랐던 시간은 달라요. 순서는 묻지 않고
        // 두 문장이 정확히 한 개씩 들어 있는지 containsExactlyInAnyOrder로 확인해요.
        assertThat(db.queryForList("select message from notifications where schedule_id=?", String.class, id))
                .containsExactlyInAnyOrder("일정 알림 · 1월 2일 09:00 회의 (하루 전 알림)",
                        "일정 알림 · 1월 2일 09:00 회의 (10분 전 알림)");
        // 같은 DB를 쓰는 새 담당자를 만들어요. 서버 전체를 재시작하지 않고도 DB의 기존
        // 알림 기록을 보고 중복을 피하는지 확인해요. 다음 1분에 또 돌려도 그대로 2건이어야 해요.
        var fresh = factory.createBean(ReminderService.class);
        fresh.sendDueReminders(due.plusMinutes(1)); assertThat(count()).isEqualTo(2);
        // 회의를 이틀 미루고 그 시작 시각에 정확히 맞춰 돌려요. 이미 시작했으니 더 만들지 않아요.
        edit(start.plusDays(2), "옮긴 일정", null);
        fresh.sendDueReminders(start.plusDays(2)); assertThat(count()).isEqualTo(2);
    }

    // 기능을 업데이트하기 전 데이터도 지켜야 해요. 새 알림 기록 없이 일정에 처리 시각만 적어
    // 예전 상태를 재현해요. 종에 새 기록이 없다는 이유로 예전 기본 알림을 또 만들면 실패예요.
    @Test void preUpgradeMarkerWithoutNewReceiptIsNotReplayed() throws Exception {
        fixture("upgrade", 10);
        db.update("update schedules set reminded_at=? where id=?", start.minusMinutes(10), id);
        dispatcher.sendDueReminders(start.minusMinutes(9)); assertThat(count()).isZero();
    }

    // 제목, 기본·추가 구분, 시작 시각을 차례로 바꾸면서 무엇이 새 알림의 기준인지 확인해요.
    @Test void titleEditRemovalAndPrimaryHandoffDoNotRepeatButMovedStartRearms() throws Exception {
        fixture("edit", null); add(1440); add(10); add(5);
        // 세 개 중 5분 전은 해제해요. 이후 새 일정 시각에서도 이 선택이 되살아나면 안 돼요.
        mvc.perform(delete(endpoint() + "/5").session(owner).header(HEADER, "fetch")).andExpect(status().isOk());
        var due = start.minusDays(1);
        dispatcher.sendDueReminders(due); assertThat(count()).isEqualTo(1);
        // 이미 하루 전 알림을 받았어요. 제목을 바꾸고 그 분 수를 기본으로 옮겨도,
        // 다시 기본값을 비워도 같은 시작 시각의 하루 전 알림은 한 번이면 돼요.
        edit(start, "바뀐 제목", 1440); dispatcher.sendDueReminders(due.plusMinutes(1));
        assertThat(count()).isEqualTo(1); // same lead promoted to primary
        edit(start, "다시 변경", null); dispatcher.sendDueReminders(due.plusMinutes(2)); assertThat(count()).isEqualTo(1);
        // 시작을 3일 미뤘다면 예전 날짜의 10분 전에는 아무것도 오면 안 돼요.
        // 새 날짜의 하루 전 한 건, 5분 전에 뒤늦게 만든 10분 전 한 건을 더해 기존 한 건까지 총 3건이에요.
        var moved = start.plusDays(3); edit(moved, "다음 회의", null);
        dispatcher.sendDueReminders(start.minusMinutes(10)); assertThat(count()).isEqualTo(1);
        dispatcher.sendDueReminders(moved.minusDays(1)); dispatcher.sendDueReminders(moved.minusMinutes(5));
        dispatcher.sendDueReminders(moved); assertThat(count()).isEqualTo(3);
    }

    // 마지막 시험에서는 권한과 시간 오류, 휴지통 이동·복원·영구 삭제를 순서대로 확인해요.
    @Test void rejectForeignDeletedInvalidOrPastSettingsAndKeepRulesOnRestore() throws Exception {
        fixture("trash", null); add(1440); add(10);
        var other = TestAccounts.surveyed(mvc, "multi-other@example.com", "타인", "STUDENT", "SOLO");
        // 로그인이 없으면 401이에요. 다른 사람의 조회·추가·해제에는 전부 404로 답해서
        // 그 번호의 일정이 실제로 있는지 알려 주지 않아요. 주인이라도 지원하지 않는 13분은 400이에요.
        mvc.perform(get(endpoint())).andExpect(status().isUnauthorized());
        mvc.perform(get(endpoint()).session(other)).andExpect(status().isNotFound());
        mvc.perform(put(endpoint() + "/30").session(other).header(HEADER, "fetch")).andExpect(status().isNotFound());
        mvc.perform(delete(endpoint() + "/10").session(other).header(HEADER, "fetch")).andExpect(status().isNotFound());
        mvc.perform(put(endpoint() + "/13").session(owner).header(HEADER, "fetch")).andExpect(status().isBadRequest());
        // 실제 시계 기준 약 20분 뒤로 회의를 옮겨요. 30분 전은 이미 지난 시각이므로 추가할 수 없어요.
        LocalDateTime soon = LocalDateTime.now(clock).plusMinutes(20).withSecond(0).withNano(0);
        edit(soon, "복원 회의", null);
        mvc.perform(put(endpoint() + "/30").session(owner).header(HEADER, "fetch")).andExpect(status().isBadRequest());
        // 휴지통에 둔 사이에는 자동 작업에 시작 1분 전을 넣어도 알림이 생기지 않고, 설정 조회도 막혀요.
        // 시험에서 전달한 시각은 그 호출에만 쓰여요. 아래 복원 작업은 다시 실제 시계를 사용해요.
        var s = schedules.findById(id).orElseThrow(); s.moveToTrash(LocalDateTime.now(clock)); schedules.save(s);
        dispatcher.sendDueReminders(soon.minusMinutes(1)); assertThat(count()).isZero();
        mvc.perform(get(endpoint()).session(owner)).andExpect(status().isNotFound());
        // revision은 편집할 때마다 바뀌는 판 번호예요. 편집과 휴지통 이동으로 0에서 2가 됐어요.
        // 복원 성공은 본문이 없는 204예요. 하루 전은 복원 시점에 이미 지났으므로 10분 전만 남아야 해요.
        mvc.perform(post("/api/calendar/trash/" + id + "/restore").param("revision", "2").session(owner).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        dispatcher.sendDueReminders(soon.minusMinutes(10)); assertThat(count()).isEqualTo(1); // old day alert is suppressed
        assertThat(db.queryForList("select lead_minutes from notifications where schedule_id=?", Integer.class, id)).containsExactly(10);
        // 그 한 건이 있는 상태로 다시 휴지통에 보내요. DB에는 1건이지만 회원의 종에는
        // 목록 길이와 안 읽은 개수가 모두 0이어야 해요.
        // The receipt stays in the DB while archived, but not in the owner's bell or unread count.
        var archived = schedules.findById(id).orElseThrow();
        archived.moveToTrash(LocalDateTime.now(clock)); schedules.save(archived);
        assertThat(count()).isOne();
        mvc.perform(get("/api/notifications").session(owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0)).andExpect(jsonPath("$.items.length()").value(0));
        // 첫 복원과 두 번째 이동으로 판 번호가 4가 됐어요. 다시 살리면 원래 1건이 보이고
        // 1분 뒤 다시 확인해도 같은 10분 전 알림이 두 번 쌓이지 않아야 해요.
        mvc.perform(post("/api/calendar/trash/" + id + "/restore").param("revision", "4").session(owner).header(HEADER, "fetch"))
                .andExpect(status().isNoContent());
        dispatcher.sendDueReminders(soon.minusMinutes(9));
        mvc.perform(get("/api/notifications").session(owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1)).andExpect(jsonPath("$.items.length()").value(1));
        // 실제로 한 달을 기다리는 대신 DB에서 삭제 시각을 31일 전으로 맞춰요.
        // 보관 기한이 지난 일정을 정리하면 추가 설정과 제목이 담긴 알림 이력까지 모두 0건이어야 해요.
        db.update("update schedules set deleted_at=? where id=?", LocalDateTime.now(clock).minusDays(31), id);
        trash.purgeExpired();
        assertThat(db.queryForObject("select count(*) from schedule_extra_reminders where schedule_id=?", Integer.class, id)).isZero();
        assertThat(count()).isZero(); // purge permanently removes the archived title and receipt
    }
}

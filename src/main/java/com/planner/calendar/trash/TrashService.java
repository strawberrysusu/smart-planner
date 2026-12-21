// ====================================================================================
// 이 파일 한눈에 보기: TrashService.java
// ====================================================================================
// [한마디로]
// 삭제한 일정을 30일 동안 보관하고 다시 쓸 수 있게 해 줘요. 식당에서 취소된 예약에 취소 시각을 적고
// 평소 예약 목록에서는 빼 두었다가, 손님이 기간 안에 돌아오면 같은 예약의 취소 표시를 지우는 방식이에요.
//
// [사이트에서 언제 실행되나요]
// 휴지통을 열면 list, 복원이나 삭제 직후 되돌리기를 누르면 restore 가 불려요.
// 기한이 지난 일정은 화면이 열려 있지 않아도 서버가 purgeExpired 로 조금씩 정리해요.
//
// [앞뒤로 이어지는 파일]
// TrashController(접수) → 이 파일 → 회원·일정 장부. 복원 뒤에는 RemindersResumed 로 알림 담당에게도 알려요.
// CalendarService.deleteSchedule 이 처음 지울 때 Schedule 에 남긴 deleted_at(지운 시각)을 여기서 읽어요.
//
// [이 파일에 나오는 낯선 말]
// - DB 는 자료를 보관하는 장부이고 SQL 은 그 장부를 읽고 고치는 문장이에요.
// - 일반 조회는 Schedule 에 붙인 조건으로 휴지통 항목을 건너뛰어요. 여기서는 SQL 을 직접 적어
//   지운 시각이 남은 줄을 찾아요. 이때도 목록과 복원에는 반드시 로그인한 회원 번호를 함께 써요.
// - revision 은 일정이 바뀔 때 올라가는 번호예요. 생성 직후 0 → 삭제 뒤 1 → 복원 뒤 2처럼 변해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 휴지통 코드가 들어 있는 trash 묶음이에요.
package com.planner.calendar.trash;

// Clock 은 현재 시각을 얻는 시계, LocalDate 는 날짜, LocalDateTime 은 날짜와 시각을 합친 값이에요.
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Objects;
import java.sql.ResultSet;
import java.sql.SQLException;

import org.springframework.beans.factory.annotation.Autowired;
// JdbcTemplate 은 SQL 을 실행하고 결과를 받는 도구예요. Scheduled 는 정해 둔 간격으로 일을 시켜요.
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.activity.ActivityAction;
import com.planner.activity.ActivityCategory;
import com.planner.activity.ActivityService;
import com.planner.calendar.CalendarRuleException;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.user.UserRepository;
import com.planner.notification.RemindersResumed;
import org.springframework.context.ApplicationEventPublisher;

// @Service 는 스프링에 이 클래스를 실제 처리를 맡는 주방으로 등록하는 표시예요.
@Service
public class TrashService {
    // static final 은 공통으로 쓰는 고정값이에요. 보관은 30일, 한 페이지에는 40건까지예요.
    static final int DAYS = 30;
    static final int PAGE_SIZE = 40;
    // db 로 장부를 직접 읽고, users 로 회원을 확인하고, active 로 휴지통 밖의 일정을 세요.
    private final JdbcTemplate db;
    private final UserRepository users;
    private final ScheduleRepository active;
    private final Clock clock;
    private final ApplicationEventPublisher events;
    private final ActivityService activity;

    @Autowired
    public TrashService(JdbcTemplate db, UserRepository users, ScheduleRepository active, Clock clock,
            ApplicationEventPublisher events, ActivityService activity) {
        this.events = events;
        this.db = db;
        this.users = users;
        this.active = active;
        this.clock = clock;
        this.activity = activity;
    }

    public TrashService(JdbcTemplate db, UserRepository users, ScheduleRepository active, Clock clock,
            ApplicationEventPublisher events) {
        this(db, users, active, clock, events, null);
    }

    // record 는 값을 한데 담아요. Item 은 휴지통 한 줄이에요. deletedAt 은 지운 시각, expiresAt 은 복원 기한이에요.
    public record Item(long id, String title, LocalDate date, LocalDate endDate, String startTime, String endTime, long revision,
                       LocalDateTime deletedAt, LocalDateTime expiresAt, boolean allDay) {}
    // Page 는 지금 보여 줄 목록과 다음 장이 있는지(hasMore)를 담아요.
    public record Page(List<Item> items, boolean hasMore) {}

    // list 는 장부를 읽기만 해요(readOnly=true). 시작 장을 0번으로 세고 음수는 400으로 거절해요.
    @Transactional(readOnly = true)
    public Page list(long userId, int page) {
        if (page < 0) throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "목록 번호가 올바르지 않아요.");
        // 큰따옴표 세 개 사이가 한 SQL 문장이에요. select 로 꺼낼 칸을 적고 where 로 내 것 중 기한 안인 줄만 골라요.
        // 지운 시각이 최근인 순서로, 같은 시각이면 번호가 큰 순서로 봐요. ? 칸들은 아래에서 순서대로 채워요.
        var rows = db.query("""
                select id, title, schedule_date, end_date, start_time, end_time, revision, deleted_at, all_day from schedules
                where user_id = ? and deleted_at > ? order by deleted_at desc, id desc limit ? offset ?
                """, TrashService::item, userId, LocalDateTime.now(clock).minusDays(DAYS), PAGE_SIZE + 1, (long) page * PAGE_SIZE);
        // 41번째가 있으면 다음 장이 있어요. 실제 목록에는 앞의 40건까지만 담아요.
        return new Page(rows.stream().limit(PAGE_SIZE).toList(), rows.size() > PAGE_SIZE);
    }

    private static Item item(ResultSet r, int index) throws SQLException {
        var deleted = r.getObject("deleted_at", LocalDateTime.class);
        var start = r.getObject("start_time", LocalTime.class);
        var end = r.getObject("end_time", LocalTime.class);
        return new Item(r.getLong("id"), r.getString("title"), r.getObject("schedule_date", LocalDate.class),
                end == null ? null : r.getObject("end_date", LocalDate.class),
                start.withSecond(0).withNano(0).toString(), end == null ? null : end.withSecond(0).withNano(0).toString(),
                r.getLong("revision"), deleted, deleted.plusDays(DAYS), allDay(r));
    }

    private static boolean allDay(ResultSet r) throws SQLException {
        return Schedule.resolveAllDay(r.getObject("all_day", Boolean.class),
                r.getObject("start_time", LocalTime.class), r.getObject("end_time", LocalTime.class));
    }

    @Transactional(readOnly = true)
    public Page latestOn(long userId, LocalDate date) {
        var rows = db.query("""
                select id, title, schedule_date, end_date, start_time, end_time, revision, deleted_at, all_day from schedules
                where user_id = ? and deleted_at > ? and (
                    schedule_date = ? or (schedule_date < ? and end_time is not null and (
                        end_date > ? or (end_date = ? and end_time <> time '00:00:00')
                        or (end_date is null and schedule_date = ? and end_time < start_time and end_time <> time '00:00:00')
                    )))
                order by deleted_at desc, id desc limit 1
                """, TrashService::item, userId, LocalDateTime.now(clock).minusDays(DAYS), date, date, date, date, date.minusDays(1));
        return new Page(rows, false);
    }

    private record Row(LocalDate date, long revision, LocalDateTime deleted, String title,
                       LocalDate endDate, LocalTime start, LocalTime end, String memo, boolean memoShared,
                       String address, String meetingUrl, String color, boolean privateToMe, Integer remindMinutes, boolean allDay) {
        private static LocalDate effectiveEnd(LocalDate date, LocalDate endDate, LocalTime start, LocalTime end) {
            if (endDate != null) return endDate;
            return end != null && end.isBefore(start) ? date.plusDays(1) : date;
        }

        boolean matches(Schedule other) {
            return allDay == other.isAllDay() && title.equals(other.getTitle()) && Objects.equals(end, other.getEndTime())
                    && effectiveEnd(date, endDate, start, end).equals(effectiveEnd(date, other.getEndDate(), start, end));
        }

        String comparison(Schedule other) {
            var differences = new ArrayList<String>();
            if (!Objects.equals(memo, other.getMemo())) differences.add("메모");
            if (memoShared != other.isMemoShared()) differences.add("메모 공유");
            if (!Objects.equals(address, other.getAddress())) differences.add("장소");
            if (!Objects.equals(meetingUrl, other.getMeetingUrl())) differences.add("회의 링크");
            if (!Objects.equals(color, other.getEventColor())) differences.add("색상");
            if (privateToMe != other.isPrivateToMe()) differences.add("공개 범위");
            if (!Objects.equals(remindMinutes, other.getRemindMinutes())) differences.add("알림");
            var last = effectiveEnd(date, endDate, start, end);
            String time = allDay ? "종일"
                    : start + (end == null ? "" : " ~ " + end);
            return "같은 일정이 이미 있어요: " + title + " (기존 #" + other.getId() + ")\n"
                    + date + (date.equals(last) ? "" : " ~ " + last) + " · " + time + "\n"
                    + (differences.isEmpty() ? "기본 세부 정보도 같아요." : "다른 항목: " + String.join(", ", differences));
        }
    }

    // restore 는 내 휴지통의 일정을 원래 자리로 되돌려요. @Transactional 은 여러 장부 작업을 묶어
    // 처리 중 규칙 위반으로 멈추면 앞의 변경도 취소하도록 해요.
    @Transactional
    public void restore(long userId, long id, long revision) {
        restore(userId, id, revision, false);
    }

    @Transactional
    public void restore(long userId, long id, long revision, boolean keepBoth) {
        // Same lock order as create/update/delete. Even two different restores must obey the user's caps.
        // 1단계. 회원 줄부터 잠가요. 하루 한 자리만 남았을 때 두 복원 요청이 동시에 그 자리를 차지하면 안 돼요.
        // Same lock order as create/update/delete. Even two different restores must obey the user's caps.
        users.findByIdForUpdate(userId).orElseThrow(TrashService::notFound);
        // 회원 번호와 일정 번호가 모두 맞아야 하고 삭제 표시도 있어야 해요. for update 는 그 줄을 잠가요.
        // 활성 일정, 남의 일정 등 조건에 맞는 줄이 없으면 orElseThrow 가 notFound 신호를 던져요.
        var row = db.query("""
                select schedule_date, revision, deleted_at, title, end_date, start_time, end_time, memo,
                       memo_shared, address, meeting_url, event_color, private_to_me, remind_minutes, all_day from schedules
                where user_id = ? and id = ? and deleted_at is not null for update
                """, (r, i) -> new Row(r.getObject(1, LocalDate.class), r.getLong(2), r.getObject(3, LocalDateTime.class),
                        r.getString("title"), r.getObject("end_date", LocalDate.class), r.getObject("start_time", LocalTime.class),
                        r.getObject("end_time", LocalTime.class), r.getString("memo"), r.getBoolean("memo_shared"),
                        r.getString("address"), r.getString("meeting_url"), r.getString("event_color"),
                        r.getBoolean("private_to_me"), r.getObject("remind_minutes", Integer.class), allDay(r)),
                userId, id).stream().findFirst().orElseThrow(TrashService::notFound);
        // 3단계. 지금부터 30일 전보다 나중에 지웠어야 해요. 딱 30일이 된 순간부터는 정리 전이어도 복원할 수 없어요.
        var now = LocalDateTime.now(clock);
        if (!row.deleted().isAfter(now.minusDays(DAYS))) throw notFound();
        // 화면에서 본 번호와 DB 에 적힌 번호가 다르면 409로 멈춰요. 다른 창에서 복원했다가 다시 지웠을 수 있어요.
        if (row.revision() != revision) throw new CalendarRuleException(HttpStatus.CONFLICT, "다른 화면에서 바뀐 일정이에요. 휴지통을 새로고침해 주세요.");
        // 회원 전체 5,000건 또는 같은 시작일 50건에 이미 닿았어도 멈춰요. 한 건 더 넣을 자리가 필요해요.
        if (active.countByUserId(userId) >= Schedule.MAX_PER_USER
                || active.countByUserIdAndScheduleDate(userId, row.date()) >= Schedule.MAX_PER_DAY) {
            throw new CalendarRuleException(HttpStatus.CONFLICT, "일정 개수 제한으로 복원할 수 없어요. 먼저 자리를 비워 주세요.");
        }
        if (!keepBoth) {
            var match = active.findByUserIdAndScheduleDateAndStartTime(userId, row.date(), row.start()).stream()
                    .filter(row::matches).findFirst();
            if (match.isPresent()) {
                throw new CalendarRuleException(HttpStatus.CONFLICT, row.comparison(match.get()), "DUPLICATE_SCHEDULE");
            }
        }
        // Original ID, period, metadata and related rows stay in place. Leave already-fired reminders fired.
        // 4단계. 원래 줄에서 삭제 표시를 비우고 변경 번호를 올려요. 번호·메모·기간은 원래대로 남아요.
        // remind_at 은 알릴 예정 시각, reminded_at 은 이미 처리한 시각이에요. 이미 지난 알림을 다시 보내지 않도록
        // 아직 처리 표시가 없고 예정 시각도 지난 경우에만 지금을 처리 시각으로 기록해요.
        // Original ID, period, metadata and related rows stay in place. Leave already-fired reminders fired.
        db.update("""
                update schedules set deleted_at = null, revision = revision + 1,
                    reminded_at = case when reminded_at is null and remind_at <= ? then ? else reminded_at end
                where id = ? and user_id = ?
                """, now, now, id, userId);
        // 추가 알림을 처리하는 쪽에도 어떤 일정이 언제 복원됐는지 알려 줘요.
        events.publishEvent(new RemindersResumed(id, now));
        if (activity != null) {
            activity.record(userId, ActivityCategory.SCHEDULE, ActivityAction.RESTORED, id,
                    "일정 '" + row.title() + "' 복원했어요.");
        }
    }

    // notFound 는 기한이 지났거나 내 휴지통에서 찾지 못했을 때 같은 404 예외를 만들어요.
    private static CalendarRuleException notFound() {
        return new CalendarRuleException(HttpStatus.NOT_FOUND, "복원할 일정을 찾을 수 없어요.");
    }

    // Access expires at the exact boundary even while the application is down; physically reclaim in small batches.
    // purgeExpired 는 기한이 끝난 줄을 장부에서 완전히 지워요.
    // fixedDelay 는 지난 정리가 끝나고 기다릴 시간이에요. 설정이 없으면 60,000밀리초, 즉 1분이에요.
    // Access expires at the exact boundary even while the application is down; physically reclaim in small batches.
    @Scheduled(fixedDelayString = "${planner.trash.cleanup-ms:60000}")
    @Transactional
    public int purgeExpired() {
        // 한 번에 500건까지 오래된 순서로 골라요. 한꺼번에 너무 많은 줄을 지우느라 장부를 오래 붙잡지 않도록 해요.
        var cutoff = LocalDateTime.now(clock).minusDays(DAYS);
        List<Long> ids = db.queryForList("select id from schedules where deleted_at <= ? order by deleted_at, id limit 500", Long.class, cutoff);
        int removed = 0;
        // for 로 번호를 하나씩 꺼내요. 지우는 순간에도 아직 기한이 지난 삭제 상태인지 다시 확인해요.
        for (long id : ids) {
            if (db.update("delete from schedules where id = ? and deleted_at <= ?", id, cutoff) != 0) {
                // 실제로 일정 줄이 지워진 경우만 관련 알림을 지우고 removed++ 로 정리한 일정 수를 하나 올려요.
                db.update("delete from notifications where schedule_id = ?", id);
                removed++;
            }
        }
        // 이번 작업에서 장부에서 완전히 지운 일정의 수를 돌려줘요.
        return removed;
    }
}

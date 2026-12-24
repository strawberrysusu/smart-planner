package com.planner.calendar.trash;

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

@Service
public class TrashService {
    static final int DAYS = 30;
    static final int PAGE_SIZE = 40;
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

    public record Item(long id, String title, LocalDate date, LocalDate endDate, String startTime, String endTime, long revision,
                       LocalDateTime deletedAt, LocalDateTime expiresAt, boolean allDay) {}
    public record Page(List<Item> items, boolean hasMore) {}

    @Transactional(readOnly = true)
    public Page list(long userId, int page) {
        if (page < 0) throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "목록 번호가 올바르지 않아요.");
        var rows = db.query("""
                select id, title, schedule_date, end_date, start_time, end_time, revision, deleted_at, all_day from schedules
                where user_id = ? and deleted_at > ? order by deleted_at desc, id desc limit ? offset ?
                """, TrashService::item, userId, LocalDateTime.now(clock).minusDays(DAYS), PAGE_SIZE + 1, (long) page * PAGE_SIZE);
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
                       String address, String meetingUrl, String color, boolean privateToMe, Integer remindMinutes, boolean allDay, List<Long> teamIds) {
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
            if (privateToMe != other.isPrivateToMe() || !teamIds.equals(other.getTeamIds())) differences.add("공개 범위");
            if (!Objects.equals(remindMinutes, other.getRemindMinutes())) differences.add("알림");
            var last = effectiveEnd(date, endDate, start, end);
            String time = allDay ? "종일"
                    : start + (end == null ? "" : " ~ " + end);
            return "같은 일정이 이미 있어요: " + title + " (기존 #" + other.getId() + ")\n"
                    + date + (date.equals(last) ? "" : " ~ " + last) + " · " + time + "\n"
                    + (differences.isEmpty() ? "기본 세부 정보도 같아요." : "다른 항목: " + String.join(", ", differences));
        }
    }

    @Transactional
    public void restore(long userId, long id, long revision) {
        restore(userId, id, revision, false);
    }

    @Transactional
    public void restore(long userId, long id, long revision, boolean keepBoth) {
        // Same lock order as create/update/delete. Even two different restores must obey the user's caps.
        users.findByIdForUpdate(userId).orElseThrow(TrashService::notFound);
        var row = db.query("""
                select schedule_date, revision, deleted_at, title, end_date, start_time, end_time, memo,
                       memo_shared, address, meeting_url, event_color, private_to_me, remind_minutes, all_day from schedules
                where user_id = ? and id = ? and deleted_at is not null for update
                """, (r, i) -> new Row(r.getObject(1, LocalDate.class), r.getLong(2), r.getObject(3, LocalDateTime.class),
                        r.getString("title"), r.getObject("end_date", LocalDate.class), r.getObject("start_time", LocalTime.class),
                        r.getObject("end_time", LocalTime.class), r.getString("memo"), r.getBoolean("memo_shared"),
                        r.getString("address"), r.getString("meeting_url"), r.getString("event_color"),
                        r.getBoolean("private_to_me"), r.getObject("remind_minutes", Integer.class), allDay(r),
                        db.queryForList("select team_id from schedule_teams where schedule_id = ? order by team_id", Long.class, id)),
                userId, id).stream().findFirst().orElseThrow(TrashService::notFound);
        var now = LocalDateTime.now(clock);
        if (!row.deleted().isAfter(now.minusDays(DAYS))) throw notFound();
        if (row.revision() != revision) throw new CalendarRuleException(HttpStatus.CONFLICT, "다른 화면에서 바뀐 일정이에요. 휴지통을 새로고침해 주세요.");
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
        db.update("""
                update schedules set deleted_at = null, revision = revision + 1,
                    reminded_at = case when reminded_at is null and remind_at <= ? then ? else reminded_at end
                where id = ? and user_id = ?
                """, now, now, id, userId);
        events.publishEvent(new RemindersResumed(id, now));
        if (activity != null) {
            activity.record(userId, ActivityCategory.SCHEDULE, ActivityAction.RESTORED, id,
                    "일정 '" + row.title() + "' 복원했어요.");
        }
    }

    private static CalendarRuleException notFound() {
        return new CalendarRuleException(HttpStatus.NOT_FOUND, "복원할 일정을 찾을 수 없어요.");
    }

    // Access expires at the exact boundary even while the application is down; physically reclaim in small batches.
    @Scheduled(fixedDelayString = "${planner.trash.cleanup-ms:60000}")
    @Transactional
    public int purgeExpired() {
        var cutoff = LocalDateTime.now(clock).minusDays(DAYS);
        List<Long> ids = db.queryForList("select id from schedules where deleted_at <= ? order by deleted_at, id limit 500", Long.class, cutoff);
        int removed = 0;
        for (long id : ids) {
            if (db.update("delete from schedules where id = ? and deleted_at <= ?", id, cutoff) != 0) {
                db.update("delete from notifications where schedule_id = ?", id);
                removed++;
            }
        }
        return removed;
    }
}

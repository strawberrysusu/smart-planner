package com.planner.calendar.trash;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.calendar.CalendarRuleException;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.user.UserRepository;
import com.planner.notification.RemindersResumed;
import org.springframework.context.ApplicationEventPublisher;

/** Only this owner-scoped API reads archived schedule content, bypassing the active-row ORM filter. */
@Service
public class TrashService {
    static final int DAYS = 30;
    static final int PAGE_SIZE = 40;
    private final JdbcTemplate db;
    private final UserRepository users;
    private final ScheduleRepository active;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public TrashService(JdbcTemplate db, UserRepository users, ScheduleRepository active, Clock clock, ApplicationEventPublisher events) {
        this.events = events;
        this.db = db;
        this.users = users;
        this.active = active;
        this.clock = clock;
    }

    public record Item(long id, String title, LocalDate date, LocalDate endDate, long revision,
                       LocalDateTime deletedAt, LocalDateTime expiresAt) {}
    public record Page(List<Item> items, boolean hasMore) {}

    @Transactional(readOnly = true)
    public Page list(long userId, int page) {
        if (page < 0) throw new CalendarRuleException(HttpStatus.BAD_REQUEST, "목록 번호가 올바르지 않아요.");
        var rows = db.query("""
                select id, title, schedule_date, end_date, revision, deleted_at from schedules
                where user_id = ? and deleted_at > ? order by deleted_at desc, id desc limit ? offset ?
                """, (r, n) -> {
                    var deleted = r.getObject("deleted_at", LocalDateTime.class);
                    return new Item(r.getLong("id"), r.getString("title"), r.getObject("schedule_date", LocalDate.class),
                            r.getObject("end_date", LocalDate.class), r.getLong("revision"), deleted, deleted.plusDays(DAYS));
                }, userId, LocalDateTime.now(clock).minusDays(DAYS), PAGE_SIZE + 1, (long) page * PAGE_SIZE);
        return new Page(rows.stream().limit(PAGE_SIZE).toList(), rows.size() > PAGE_SIZE);
    }

    @Transactional
    public void restore(long userId, long id, long revision) {
        // Same lock order as create/update/delete. Even two different restores must obey the user's caps.
        users.findByIdForUpdate(userId).orElseThrow(TrashService::notFound);
        record Row(LocalDate date, long revision, LocalDateTime deleted) {}
        var row = db.query("""
                select schedule_date, revision, deleted_at from schedules
                where user_id = ? and id = ? and deleted_at is not null for update
                """, (r, i) -> new Row(r.getObject(1, LocalDate.class), r.getLong(2), r.getObject(3, LocalDateTime.class)),
                userId, id).stream().findFirst().orElseThrow(TrashService::notFound);
        var now = LocalDateTime.now(clock);
        if (!row.deleted().isAfter(now.minusDays(DAYS))) throw notFound();
        if (row.revision() != revision) throw new CalendarRuleException(HttpStatus.CONFLICT, "다른 화면에서 바뀐 일정이에요. 휴지통을 새로고침해 주세요.");
        if (active.countByUserId(userId) >= Schedule.MAX_PER_USER
                || active.countByUserIdAndScheduleDate(userId, row.date()) >= Schedule.MAX_PER_DAY) {
            throw new CalendarRuleException(HttpStatus.CONFLICT, "일정 개수 제한으로 복원할 수 없어요. 먼저 자리를 비워 주세요.");
        }
        // Original ID, period, metadata and related rows stay in place. Leave already-fired reminders fired.
        db.update("""
                update schedules set deleted_at = null, revision = revision + 1,
                    reminded_at = case when reminded_at is null and remind_at <= ? then ? else reminded_at end
                where id = ? and user_id = ?
                """, now, now, id, userId);
        events.publishEvent(new RemindersResumed(id, now));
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

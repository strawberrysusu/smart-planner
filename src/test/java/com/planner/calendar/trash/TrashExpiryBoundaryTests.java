package com.planner.calendar.trash;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.planner.calendar.CalendarRuleException;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.user.User;
import com.planner.user.UserRepository;

@SpringBootTest
@AutoConfigureTestDatabase
@Transactional
class TrashExpiryBoundaryTests {
    private static final LocalDateTime DELETED = LocalDateTime.of(2035, 12, 15, 12, 0);
    @Autowired JdbcTemplate db;
    @Autowired UserRepository users;
    @Autowired ScheduleRepository schedules;
    @Autowired ApplicationEventPublisher events;

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 1})
    void accessAndPurgeChangeAtExactlyThirtyDays(int secondsAfterExpiry) {
        var expiry = DELETED.plusDays(30);
        var clock = Clock.fixed(expiry.plusSeconds(secondsAfterExpiry).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
        var trash = new TrashService(db, users, schedules, clock, events);
        long uid = users.saveAndFlush(new User("expiry-boundary@example.com", "test", "경계")).getId();
        long restoreId = archive(uid, "복원");
        long purgeId = archive(uid, "정리");
        var items = trash.list(uid, 0).items();
        if (secondsAfterExpiry < 0) {
            assertThat(items).extracting(TrashService.Item::id).containsExactlyInAnyOrder(restoreId, purgeId);
            assertThat(items).allSatisfy(item -> assertThat(item.expiresAt()).isEqualTo(expiry));
            trash.restore(uid, restoreId, 1);
            assertThat(schedules.countByUserId(uid)).isOne();
        } else {
            assertThat(items).isEmpty();
            var error = assertThrows(CalendarRuleException.class, () -> trash.restore(uid, restoreId, 1));
            assertThat(error.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        }
        assertThat(db.queryForObject("select count(*) from schedules where user_id = ?", Integer.class, uid)).isEqualTo(2);
        trash.purgeExpired();
        assertThat(db.queryForObject("select count(*) from schedules where user_id = ?", Integer.class, uid))
                .isEqualTo(secondsAfterExpiry < 0 ? 2 : 0);
    }

    private long archive(long uid, String title) {
        var row = new Schedule(uid, DELETED.toLocalDate(), LocalTime.NOON, null, title, null, false);
        row.moveToTrash(DELETED);
        return schedules.saveAndFlush(row).getId();
    }
}

package com.planner.calendar;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.planner.calendar.CalendarResponses.MonthResponse;
import com.planner.calendar.CalendarResponses.ScheduleResponse;

class CalendarSyncTests {

    private static final long USER = 7L;
    private static final YearMonth MONTH = YearMonth.of(2031, 5);

    private final CalendarSync sync = new CalendarSync();

    private static MonthResponse month(int memoLength) {
        var row = new ScheduleResponse(1L, "2031-05-10", null, "10:00", null, "회의", null, true, 0,
                "a".repeat(memoLength), false, null, null, null, null, false, false, 0, false, false, List.of(), false);
        return new MonthResponse(MONTH.toString(), List.of(), List.of(), List.of(row));
    }

    private String remember(MonthResponse data) {
        return sync.changes(USER, MONTH, "처음", data).cursor();
    }

    // 모르는 커서면 전체를 다시 보내면서 새로 기억하므로, 잊은 달은 맨 나중에 확인한다
    private boolean remembers(String cursor, MonthResponse data) {
        return !sync.changes(USER, MONTH, cursor, data).reset();
    }

    @Test
    void ordinaryMonthsAreLimitedOnlyByCount() {
        MonthResponse data = month(2000);
        List<String> cursors = new ArrayList<>();
        for (int i = 0; i < 129; i++) {
            cursors.add(remember(data));
        }
        assertThat(cursors.subList(1, 129)).allMatch(cursor -> remembers(cursor, data));
        assertThat(remembers(cursors.get(0), data)).isFalse();
    }

    @Test
    void heavyMonthsPushOutTheOldestOnes() {
        MonthResponse heavy = month(3_000_000);
        String first = remember(heavy), second = remember(heavy), third = remember(heavy);
        // 밀려난 달의 무게를 빼지 않았다면 여기서 둘째도 밀려난다
        MonthResponse light = month(1_000_000);
        String fourth = remember(light);

        assertThat(remembers(second, heavy)).isTrue();
        assertThat(remembers(third, heavy)).isTrue();
        assertThat(remembers(fourth, light)).isTrue();
        assertThat(remembers(first, heavy)).isFalse();
    }

    @Test
    void weightLeavesTogetherWithAMonthPushedOutByCount() {
        MonthResponse heavy = month(5_000_000), small = month(0);
        remember(heavy);
        List<String> cursors = new ArrayList<>();
        for (int i = 0; i < 128; i++) {
            cursors.add(remember(small));
        }
        String again = remember(heavy);
        assertThat(cursors.subList(1, 128)).allMatch(cursor -> remembers(cursor, small));
        assertThat(remembers(again, heavy)).isTrue();
    }

    @Test
    void aMonthOverTheLimitIsNotKeptAndDoesNotPushOutOthers() {
        MonthResponse small = month(10), huge = month(8_000_000);
        String kept = remember(small), forgotten = remember(huge);

        var again = sync.changes(USER, MONTH, forgotten, huge);
        assertThat(again.reset()).isTrue();
        assertThat(again.schedules().upserts()).hasSize(1);
        assertThat(remembers(kept, small)).isTrue();
    }
}

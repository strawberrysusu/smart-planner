package com.planner.calendar;

import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.planner.calendar.CalendarResponses.DayLabelResponse;
import com.planner.calendar.CalendarResponses.MonthResponse;
import com.planner.calendar.CalendarResponses.ScheduleResponse;
import com.planner.label.LabelResponse;

@Component
class CalendarSync {
    record Changes<T, K>(List<T> upserts, List<K> deleted, List<K> order) {}
    record Update(String month, String cursor, boolean reset, Changes<LabelResponse, Long> labels,
            Changes<DayLabelResponse, String> dayLabels, Changes<ScheduleResponse, Long> schedules) {}
    private record Snapshot(Long user, MonthResponse data, long weight) {}

    // 개수만 제한하면 긴 메모로 가득 찬 달 때문에 메모리가 바닥날 수 있어 글자 수도 어림해서 제한한다.
    private static final long MAX_WEIGHT = 8_000_000;
    private static final int ROW_WEIGHT = 200;

    // Eviction or a different server instance simply requires a fresh baseline.
    private final LinkedHashMap<String, Snapshot> history = new LinkedHashMap<>(16, 0.75f, true);
    private long totalWeight;

    private synchronized Snapshot lookup(String cursor) {
        return history.get(cursor);
    }

    private synchronized String remember(Long user, MonthResponse data) {
        String cursor = UUID.randomUUID().toString();
        long weight = weigh(data);
        // 한 달만으로 한도를 넘으면 기억하지 않는다. 다음 조회에서 모르는 cursor가 되어 전체를 다시 보낸다.
        if (weight > MAX_WEIGHT) return cursor;
        history.put(cursor, new Snapshot(user, data, weight));
        totalWeight += weight;
        while (history.size() > 128 || totalWeight > MAX_WEIGHT) {
            totalWeight -= history.remove(history.keySet().iterator().next()).weight();
        }
        return cursor;
    }

    private static long weigh(MonthResponse data) {
        long weight = 0;
        for (ScheduleResponse row : data.schedules()) {
            weight += ROW_WEIGHT + length(row.title()) + length(row.memo()) + length(row.address()) + length(row.meetingUrl());
        }
        return weight;
    }

    private static int length(String text) {
        return text == null ? 0 : text.length();
    }

    Update changes(Long user, YearMonth month, String cursor, MonthResponse current) {
        Snapshot snapshot = lookup(cursor);
        boolean reset = snapshot == null || !user.equals(snapshot.user())
                || !month.toString().equals(snapshot.data().month());
        MonthResponse old = reset ? new MonthResponse(current.month(), List.of(), List.of(), List.of())
                : snapshot.data();
        String next = reset || !current.equals(old) ? remember(user, current) : cursor;
        return new Update(current.month(), next, reset,
                diff(old.labels(), current.labels(), LabelResponse::id),
                diff(old.dayLabels(), current.dayLabels(), DayLabelResponse::date),
                diff(old.schedules(), current.schedules(), ScheduleResponse::id));
    }

    private static <T, K> Changes<T, K> diff(List<T> before, List<T> after, Function<T, K> key) {
        var previous = before.stream().collect(Collectors.toMap(key, Function.identity()));
        var keys = after.stream().map(key).toList();
        var changed = after.stream().filter(row -> !row.equals(previous.remove(key.apply(row)))).toList();
        return new Changes<>(changed, List.copyOf(previous.keySet()),
                keys.equals(before.stream().map(key).toList()) ? null : keys);
    }
}

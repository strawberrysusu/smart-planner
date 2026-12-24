package com.planner.spoon;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.planner.spoon.MonthlyBadges.Tier.*;

// 월별로 한 번만 합산한다. 진행 중인 날에는 취소될 수 없는 완료 기록만 반영한다.
final class MonthlyBadges {
    enum Tier { EASY, MEDIUM, HARD }
    record Badge(String id, Tier tier, int progress, int goal, int reward) {
        Badge {
            progress = Math.min(progress, goal);
        }
    }

    private static final LocalDate LAUNCH = LocalDate.of(2026, 12, 1);
    private int events, pairs, small, mixed, weekends, days, points, balanced;
    private int bestDay, run, bestRun, exact, balancedWeekends, balancedRun, bestBalancedRun;
    private int week, bestWeek, triples, mixedBalance;
    private final Set<Integer> weekdays = new HashSet<>();
    private final Set<LocalDate> weeks = new HashSet<>();

    void count(LocalDate day, SpoonEntryRepository.Day row, int activity, int target, boolean settled) {
        if (day.isBefore(LAUNCH)) return;
        if (day.getDayOfWeek().getValue() == 1) week = 0;
        if (activity == 0) {
            run = balancedRun = 0;
            return;
        }
        int count = Math.toIntExact(row.getCompletions());
        events += count;
        bestDay = Math.max(bestDay, count);
        if (count >= 2) pairs++;
        if (count >= 3) triples++;
        if (row.getLowest() <= 2) small++;
        boolean varied = row.getLowest() < row.getHighest();
        if (varied) mixed++;
        int weekday = day.getDayOfWeek().getValue();
        weekdays.add(weekday);
        weeks.add(SpoonPolicy.weekStart(day));
        if (weekday >= 6) weekends++;
        days++;
        points += activity;
        bestRun = Math.max(bestRun, ++run);
        if (!settled) return;
        if (Balance.payout(activity, target) == 100) {
            balanced++;
            if (activity == target) exact++;
            if (weekday >= 6) balancedWeekends++;
            if (varied) mixedBalance++;
            bestWeek = Math.max(bestWeek, ++week);
            bestBalancedRun = Math.max(bestBalancedRun, ++balancedRun);
        } else {
            balancedRun = 0;
        }
    }

    List<Badge> badges() {
        return List.of(
                new Badge("SEED", EASY, events, 1, 2),
                new Badge("PAIR", EASY, bestDay, 2, 3),
                new Badge("PEBBLE", EASY, small, 1, 3),
                new Badge("MIX", EASY, mixed, 1, 4),
                new Badge("PICNIC", EASY, weekends, 1, 4),
                new Badge("VISITS", EASY, days, 3, 5),
                new Badge("SPARK", EASY, points, 10, 5),
                new Badge("SCALES", EASY, balanced, 1, 5),
                new Badge("BOUQUET", MEDIUM, events, 12, 8),
                new Badge("TWINS", MEDIUM, pairs, 4, 8),
                new Badge("BREEZE", MEDIUM, bestRun, 4, 10),
                new Badge("RAINBOW", MEDIUM, weekdays.size(), 6, 10),
                new Badge("BULLSEYE", MEDIUM, exact, 1, 10),
                new Badge("BRIDGE", MEDIUM, weeks.size(), 3, 12),
                new Badge("HONEY", MEDIUM, points, 80, 12),
                new Badge("HARMONY", MEDIUM, balanced, 5, 15),
                new Badge("FOREST", HARD, days, 20, 25),
                new Badge("ORBIT", HARD, bestRun, 12, 25),
                new Badge("HARVEST", HARD, triples, 10, 25),
                new Badge("ISLAND", HARD, balancedWeekends, 4, 30),
                new Badge("PRISM", HARD, mixedBalance, 8, 30),
                new Badge("CROWN", HARD, bestWeek, 7, 35),
                new Badge("COMET", HARD, bestBalancedRun, 10, 40),
                new Badge("DIAMOND", HARD, exact, 8, 45));
    }

    int dew() {
        return badges().stream().filter(b -> b.progress() == b.goal()).mapToInt(Badge::reward).sum();
    }
}

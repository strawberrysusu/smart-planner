package com.planner.spoon;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

public record Balance(int activity, int target, Integer pendingTarget, LocalDate activatesOn, boolean checkedIn, Pace mode, Pace pendingMode,
        int projectedSprouts, int sprouts, int hydration, int balancedDays, int streak, int weekDays, int monthDays,
        long milestoneDew, boolean openingDew, int dailySprouts, int achievementSprouts, List<Achievement> achievements,
        String badgeMonth, List<MonthlyBadges.Badge> badges, long badgeDew) {

    long totalDew() {
        return milestoneDew + badgeDew;
    }

    public enum Pace {
        LIGHT(15), STEADY(20), FULL(30);

        final int points;

        static Pace from(Integer points) {
            for (Pace option : values()) {
                if (Integer.valueOf(option.points).equals(points)) return option;
            }
            return null;
        }

        Pace(int points) {
            this.points = points;
        }
    }

    public record Achievement(String id, int progress, int goal) {
        static Achievement of(String id, int progress, int goal) {
            return new Achievement(id, Math.min(progress, goal), goal);
        }
    }

    static int payout(int activity, int target) {
        long value = 100L * activity;
        if (value < 65L * target) return 40;
        if (value < 75L * target) return 80;
        if (value <= 125L * target) return 100;
        return value <= 135L * target ? 80 : 60;
    }

    private static int legacyPayout(int activity, int target) {
        long distance = Math.abs((long) activity - target) * 100;
        if (distance <= 15L * target) return 100;
        if (distance <= 35L * target) return 70;
        return distance <= 60L * target ? 40 : 10;
    }

    // 완료 기록을 날짜별로 합산하고, 끝난 날만 확정한다. 조회나 재시도로 중복 지급되지 않는다.
    static Balance through(List<SpoonEntryRepository.Day> history, LocalDate today) {
        boolean current = history.isEmpty(), checkedIn = false;
        int bonus = 0;
        int target = current ? Pace.STEADY.points : 10, activity = 0, sprouts = 0, hydration = 0;
        int balanced = 0, streak = 0, week = 0, month = 0;
        int bestStreak = 0, bestWeek = 0, bestMonth = 0;
        boolean event = false, team = false, opening = false;
        Integer pending = null;
        LocalDate activation = null;
        long dew = 0, badgeDew = 0;
        MonthlyBadges badges = new MonthlyBadges();
        int index = 0;
        LocalDate first = history.isEmpty() ? today : history.get(0).getDay();
        for (LocalDate day = first; !day.isAfter(today); day = day.plusDays(1)) {
            if (day.getDayOfWeek() == DayOfWeek.MONDAY) week = 0;
            if (day.getDayOfMonth() == 1) {
                month = 0;
                badgeDew += badges.dew();
                badges = new MonthlyBadges();
            }
            if (day.equals(activation)) {
                target = pending;
                pending = null;
                activation = null;
            }
            checkedIn = false;
            activity = 0;
            SpoonEntryRepository.Day row = null;
            if (index < history.size() && day.equals(history.get(index).getDay())) {
                row = history.get(index++);
                // 전환일 전까지 확정된 보상은 당시 규칙으로 보존한다.
                opening |= row.getOpening() > 0;
                if (row.getGauge() != null) {
                    bonus = row.getGauge();
                    current = true;
                    target = Pace.STEADY.points;
                    pending = null;
                    activation = null;
                }
                checkedIn = row.getCheckins() > 0 || row.getActivity() > 0;
                event |= row.getEventCount() > 0;
                team |= row.getTeamCount() > 0;
                activity = Math.toIntExact(row.getActivity());
                if (row.getPace() != null || (!current && row.getTarget() != null)) {
                    pending = current ? row.getPace() : row.getTarget();
                    activation = row.getNextWeek() > 0 ? SpoonPolicy.weekStart(day).plusWeeks(1) : day.plusDays(1);
                }
            }
            if (!current && day.equals(today)) {
                bonus = (event ? 15 : 0) + (team ? 20 : 0) + (bestStreak >= 3 ? 25 : 0)
                        + (bestWeek >= 5 ? 40 : 0) + (bestMonth >= 15 ? 75 : 0);
            }
            if (current) badges.count(day, row, activity, target, !day.equals(today));
            if (day.equals(today)) break;
            hydration = current ? payout(activity, target) : legacyPayout(activity, target);
            sprouts += hydration;
            if (hydration == 100) {
                balanced++;
                if (++streak % 3 == 0) dew += 15;
                if (++week == 5) dew += 40;
                if (++month == 20) dew += 100;
                bestStreak = Math.max(bestStreak, streak);
                bestWeek = Math.max(bestWeek, week);
                bestMonth = Math.max(bestMonth, month);
            } else {
                streak = 0;
            }
        }
        List<Achievement> achievements = List.of(
                Achievement.of("FIRST_EVENT", event ? 1 : 0, 1),
                Achievement.of("TEAM", team ? 1 : 0, 1),
                Achievement.of("STREAK", bestStreak, 3),
                Achievement.of("WEEK", bestWeek, 5),
                Achievement.of("HALF_MONTH", bestMonth, 15));
        int total = sprouts + bonus;
        if (total >= KokedamaStage.STUDENT) dew += 50;
        if (total >= KokedamaStage.ADULT) dew += 150;
        return new Balance(activity, target, pending, activation, checkedIn, Pace.from(target), Pace.from(pending), payout(activity, target),
                total, hydration, balanced, streak, week, month, dew, opening, sprouts, bonus, achievements,
                SpoonPolicy.monthKey(today), badges.badges(), badgeDew + badges.dew());
    }
}

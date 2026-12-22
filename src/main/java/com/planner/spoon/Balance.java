package com.planner.spoon;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

public record Balance(int activity, int target, Integer pendingTarget, LocalDate activatesOn, LocalDate editableOn,
        int projectedSprouts, int sprouts, int hydration, int balancedDays, int streak, int weekDays, int monthDays,
        long milestoneDew, int dailySprouts, int achievementSprouts, List<Achievement> achievements) {

    public record Achievement(String id, int progress, int goal, int reward) {
        static Achievement of(String id, int progress, int goal, int reward) {
            return new Achievement(id, Math.min(progress, goal), goal, reward);
        }

        int earned() {
            return progress == goal ? reward : 0;
        }
    }

    static int payout(int activity, int target) {
        long distance = Math.abs((long) activity - target) * 100;
        if (distance <= 15L * target) return 100;
        if (distance <= 35L * target) return 70;
        return distance <= 60L * target ? 40 : 10;
    }

    // 완료 기록을 날짜별로 합산하고, 끝난 날만 확정한다. 조회나 재시도로 중복 지급되지 않는다.
    static Balance through(List<SpoonEntryRepository.Day> history, LocalDate today) {
        int target = 10, activity = 0, sprouts = 0, hydration = 0;
        int balanced = 0, streak = 0, week = 0, month = 0;
        int bestStreak = 0, bestWeek = 0, bestMonth = 0;
        boolean event = false, team = false;
        Integer pending = null;
        LocalDate activation = null, editable = null;
        long dew = 0;
        int index = 0;
        LocalDate first = history.isEmpty() ? today : history.get(0).getDay();
        for (LocalDate day = first; !day.isAfter(today); day = day.plusDays(1)) {
            if (day.getDayOfWeek() == DayOfWeek.MONDAY) week = 0;
            if (day.getDayOfMonth() == 1) month = 0;
            if (pending != null) {
                target = pending;
                pending = null;
                activation = null;
            }
            activity = 0;
            if (index < history.size() && day.equals(history.get(index).getDay())) {
                var row = history.get(index++);
                event |= row.getEventCount() > 0;
                team |= row.getTeamCount() > 0;
                activity = Math.toIntExact(row.getActivity());
                if (row.getTarget() != null) {
                    pending = row.getTarget();
                    activation = day.plusDays(1);
                    editable = activation.plusDays(7);
                }
            }
            if (day.equals(today)) break;
            hydration = payout(activity, target);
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
        // 업적은 한 번만 성장에 더하고, 하루 물 주기와 균형 판정에는 합산하지 않는다.
        List<Achievement> achievements = List.of(
                Achievement.of("FIRST_EVENT", event ? 1 : 0, 1, 15),
                Achievement.of("TEAM", team ? 1 : 0, 1, 20),
                Achievement.of("STREAK", bestStreak, 3, 25),
                Achievement.of("WEEK", bestWeek, 5, 40),
                Achievement.of("HALF_MONTH", bestMonth, 15, 75));
        int bonus = achievements.stream().mapToInt(Achievement::earned).sum();
        int total = sprouts + bonus;
        if (total >= KokedamaStage.STUDENT) dew += 50;
        if (total >= KokedamaStage.ADULT) dew += 150;
        if (editable != null && !today.isBefore(editable)) editable = null;
        return new Balance(activity, target, pending, activation, editable, payout(activity, target),
                total, hydration, balanced, streak, week, month, dew, sprouts, bonus, achievements);
    }
}

package com.planner.notification;

import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.user.User;
import com.planner.user.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class DailySummaryService {
    public record Preferences(Boolean enabled, Boolean previousDay, Integer minute) {
        static Preferences of(User user) {
            return new Preferences(user.summaryEnabled(), user.summaryPreviousDay(), user.summaryMinute());
        }

        boolean valid() {
            return enabled != null && previousDay != null && minute != null && minute >= 0 && minute < 1440;
        }
    }

    public record Entry(String time, String title, boolean important) {}

    private final UserRepository users;
    private final NotificationRepository notifications;
    private final ScheduleRepository schedules;
    private final TransactionTemplate transaction;

    public DailySummaryService(UserRepository users, NotificationRepository notifications,
            ScheduleRepository schedules, TransactionTemplate transaction) {
        this.users = users;
        this.notifications = notifications;
        this.schedules = schedules;
        this.transaction = transaction;
    }

    Preferences preferences(Long id) {
        return Preferences.of(users.findById(id).orElseThrow());
    }

    @Transactional
    public Preferences update(Long id, Preferences value) {
        var user = users.findByIdForUpdate(id).orElseThrow();
        user.changeSummary(value.enabled(), value.previousDay(), value.minute());
        return Preferences.of(user);
    }

    public void deliver(LocalDateTime now) {
        int minute = now.getHour() * 60 + now.getMinute();
        for (boolean previous : List.of(false, true)) {
            var day = now.toLocalDate().plusDays(previous ? 1 : 0);
            for (Long id : notifications.dueSummaries(day, previous, minute, PageRequest.of(0, 500))) {
                transaction.executeWithoutResult(status -> {
                    var user = users.findByIdForUpdate(id).orElse(null);
                    if (user == null || user.isDeletionPending() || !user.summaryEnabled() || user.summaryPreviousDay() != previous
                            || user.summaryMinute() > minute || notifications.existsByUserIdAndSummaryDate(id, day)
                            || schedules.findForMonth(List.of(id), day, day).isEmpty()) return;
                    notifications.save(Notification.summary(id, day, now));
                });
            }
        }
    }

    List<Entry> entries(Notification notice) {
        var day = notice.getSummaryDate();
        if (day == null) return null;
        return schedules.findForMonth(List.of(notice.getUserId()), day, day)
                .stream().map(s -> new Entry(timeOn(day, s), s.getTitle(), s.isImportant()))
                .sorted(Comparator.comparing(Entry::time, Comparator.nullsFirst(Comparator.naturalOrder()))).toList();
    }

    // 전에 시작한 일정은 그날을 넘겨 이어지면 종일(null), 그날 끝나면 0시부터로 적는다
    private static String timeOn(LocalDate day, Schedule s) {
        if (s.isAllDay()) return null;
        if (s.getScheduleDate().equals(day)) return s.getStartTime().toString().substring(0, 5);
        return s.getEndDate() != null && s.getEndDate().isAfter(day) ? null : "00:00";
    }
}

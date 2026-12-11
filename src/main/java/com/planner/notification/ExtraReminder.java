package com.planner.notification;

import com.planner.calendar.Schedule;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** Keep offsets, not computed deadlines: edits to the start time apply immediately. */
@Entity
@Table(name = "schedule_extra_reminders", indexes = @Index(name = "idx_extra_lead_cursor",
        columnList = "minutes_before, id"), uniqueConstraints = @UniqueConstraint(
        name = "uk_extra_schedule_lead", columnNames = {"schedule_id", "minutes_before"}))
class ExtraReminder {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Schedule schedule;

    @Column(name = "minutes_before", nullable = false)
    private int minutes;

    // Restore must not replay an alert whose deadline elapsed in the trash.
    private java.time.LocalDate skippedDate;
    private java.time.LocalTime skippedTime;
    void skip(Schedule s) { skippedDate = s.getScheduleDate(); skippedTime = s.getStartTime(); }
    boolean skipped(Schedule s) {
        return s.getScheduleDate().equals(skippedDate) && s.getStartTime().equals(skippedTime);
    }

    protected ExtraReminder() {}
    ExtraReminder(Schedule schedule, int minutes) {
        this.schedule = schedule;
        this.minutes = minutes;
    }
    int getMinutes() { return minutes; }
}

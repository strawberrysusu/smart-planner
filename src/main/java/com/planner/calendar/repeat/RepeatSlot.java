package com.planner.calendar.repeat;

import java.time.LocalDate;
import java.util.stream.Collectors;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import com.planner.calendar.Schedule;

@Entity
@Table(name="repeat_slots", uniqueConstraints=@UniqueConstraint(columnNames={"series_key","slot_date"}))
class RepeatSlot {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @OneToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="schedule_id", unique=true, nullable=false)
    @OnDelete(action=OnDeleteAction.CASCADE) Schedule schedule;
    @Column(name="series_key", nullable=false) Long seriesKey;
    @Column(name="slot_date", nullable=false) LocalDate slotDate;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=8) RepeatRule.Frequency frequency;
    @Column(nullable=false) LocalDate untilDate;
    @Column(nullable=false, length=13) String weekdays;
    @Column(name="interval_count", nullable=false) int intervalCount = 1;
    @Column(name="month_day") Integer monthDay;
    @Column(name="custom_dates", length=1200) String customDates;

    protected RepeatSlot() {}
    RepeatSlot(Schedule s, Long series, LocalDate date, RepeatRule.Frequency freq, RepeatRule.Plan plan) {
        schedule=s; seriesKey=series; slotDate=date; frequency=freq; untilDate=plan.until(); weekdays=plan.weekdayText();
        intervalCount=plan.interval(); monthDay=plan.monthDay();
        customDates=plan.customDates().isEmpty() ? null
                : plan.customDates().stream().map(LocalDate::toString).collect(Collectors.joining(","));
    }
}

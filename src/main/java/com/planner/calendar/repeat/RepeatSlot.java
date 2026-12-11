package com.planner.calendar.repeat;

import java.time.LocalDate;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import com.planner.calendar.Schedule;

/** No reference to a master schedule: deleting the first occurrence never deletes its siblings. */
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
    protected RepeatSlot() {}
    RepeatSlot(Schedule s, Long series, LocalDate date, RepeatRule.Frequency freq, RepeatRule.Plan plan) {
        schedule=s; seriesKey=series; slotDate=date; frequency=freq; untilDate=plan.until(); weekdays=plan.weekdayText();
    }
}

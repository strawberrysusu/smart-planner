package com.planner.calendar.collab;

import com.planner.calendar.Schedule;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

@Entity @Table(name="schedule_away_markers")
class AwayMarker {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @OneToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="schedule_id",unique=true)
    @OnDelete(action=OnDeleteAction.CASCADE) Schedule schedule;
    protected AwayMarker() {}
    AwayMarker(Schedule schedule) { this.schedule=schedule; }
}

package com.planner.calendar.collab;

import com.planner.calendar.Schedule;
import com.planner.team.TeamMember;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/** Membership row IDs are capabilities for this particular membership, not a user's lifetime. */
@Entity
@Table(name="meeting_invites", uniqueConstraints=@UniqueConstraint(columnNames={"schedule_id","guest_id"}),
        indexes=@Index(name="idx_invite_guest_page", columnList="guest_id,id"))
class MeetingInvite {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="schedule_id")
    @OnDelete(action=OnDeleteAction.CASCADE) Schedule schedule;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="host_id")
    @OnDelete(action=OnDeleteAction.CASCADE) TeamMember host;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="guest_id")
    @OnDelete(action=OnDeleteAction.CASCADE) TeamMember guest;
    @Column(nullable=false,length=16) String reply;
    protected MeetingInvite() {}
    MeetingInvite(Schedule schedule, TeamMember host, TeamMember guest) {
        this.schedule=schedule; this.host=host; this.guest=guest; this.reply="PENDING";
    }
}

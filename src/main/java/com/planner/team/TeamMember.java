package com.planner.team;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "team_members", indexes = { @Index(name = "idx_team_members_team", columnList = "team_id"),
        @Index(name = "idx_team_members_user", columnList = "user_id") },
        uniqueConstraints = @UniqueConstraint(name = "uk_team_members_team_user", columnNames = { "team_id", "user_id" }))
public class TeamMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long teamId;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private LocalDateTime joinedAt;

    // 목표는 팀마다 따로 공유한다
    private Boolean goalsShared;

    protected TeamMember() {
    }

    public TeamMember(Long teamId, Long userId) {
        this.teamId = teamId;
        this.userId = userId;
        this.joinedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getTeamId() {
        return teamId;
    }

    public Long getUserId() {
        return userId;
    }

    public LocalDateTime getJoinedAt() {
        return joinedAt;
    }

    public boolean isGoalsShared() {
        return Boolean.TRUE.equals(goalsShared);
    }

    public void changeGoalsShared(boolean shared) {
        this.goalsShared = shared;
    }

}

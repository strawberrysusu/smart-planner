package com.planner.team;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

// "몇 번 회원이 몇 번 팀에 있다" 를 적은 한 줄 (team_members 표).
// 지금은 한 사람이 팀 하나에만 들어갈 수 있다. user_id 가 두 번 들어가지 않게 DB가 막는다.
// 팀원 목록·팀원 수는 team_id 로 찾으므로 그 열에 색인을 걸었다 (없으면 표 전체를 읽는다, 독립 리뷰 F6)
@Entity
@Table(name = "team_members", indexes = @Index(name = "idx_team_members_team", columnList = "team_id"))
public class TeamMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long teamId;

    @Column(nullable = false, unique = true)
    private Long userId;

    @Column(nullable = false)
    private LocalDateTime joinedAt;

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

}

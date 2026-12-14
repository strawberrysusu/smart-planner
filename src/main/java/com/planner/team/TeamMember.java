// ====================================================================================
// 이 파일 한눈에 보기: TeamMember.java
// ====================================================================================
// [한마디로]
// "몇 번 회원이 몇 번 팀에 들어가 있다"를 적은 한 줄을 담는 카드(엔티티)예요.
// 식당으로 치면, 창고 장부(DB)의 team_members 쪽에 적힌 한 줄을 자바로 옮겨 적은 카드예요.
// 카드 한 장이 "팀원 한 명"이에요.
//
// [왜 필요한가요]
// 누가 어느 팀에 있는지는 서버를 껐다 켜도 남아 있어야 해요. 이 카드가 없으면 팀원 목록도,
// 팀 달력도 만들 수 없어요.
//
// [사이트에서 언제 실행되나요]
// 팀을 만들 때와 초대 코드로 들어갈 때 새 카드가 만들어져요. 나갈 때는 카드가 지워져요.
// 내 팀을 볼 때와 팀 달력을 볼 때는 이 카드들을 꺼내서 써요.
//
// [앞뒤로 이어지는 파일]
// TeamService → TeamMemberRepository(창고 담당) → 이 파일(카드)
// 팀 자체의 정보(이름, 초대 코드)는 Team 이 담고, 이 카드는 팀 번호만 적어 둬요.
//
// [이 파일에 나오는 낯선 말]
// - 엔티티(@Entity): "이 클래스는 DB 표와 이어진다"는 이름표예요. 객체 하나가 표의 한 줄이에요.
// - 기본 키(id): 줄마다 하나씩 붙는, 서로 겹치지 않는 번호예요.
// - 색인(index): 책 뒤의 찾아보기 같은 거예요. 있으면 표 전체를 읽지 않고도 빨리 찾아요.
// - unique: 같은 값이 두 줄에 들어갈 수 없다는 조건이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/team 폴더(패키지)에 있어요. 팀 만들기, 들어가기, 나가기, 팀 달력 코드를 모아 둔 곳이에요.
package com.planner.team;

// [가져오기(import)]
// - LocalDateTime: "2026-12-11 10:30" 같은 날짜와 시각을 담는 자바 기본 도구
// - jakarta.persistence 의 것들: 이 클래스를 DB 표와 이어 주는 이름표들(@Entity, @Id, @Column 등)

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

// "몇 번 회원이 몇 번 팀에 있다" 를 적은 한 줄 (team_members 표).
// @Entity 는 "이 클래스는 표 한 줄과 이어진다"는 이름표예요.
// 지금은 한 사람이 팀 하나에만 들어갈 수 있다. user_id 가 두 번 들어가지 않게 DB가 막는다.
// 팀원 목록·팀원 수는 team_id 로 찾으므로 그 열에 색인을 걸었다 (없으면 표 전체를 읽는다, 독립 리뷰 F6)
// @Table 은 이 클래스가 team_members 표와 이어지고, team_id 열에 찾아보기(색인)를 만든다는 뜻이에요.
@Entity
@Table(name = "team_members", indexes = @Index(name = "idx_team_members_team", columnList = "team_id"))
public class TeamMember {

    // 이 줄의 번호예요. DB 가 알아서 1, 2, 3... 으로 붙여 줘요. (@Id: 기본 키, @GeneratedValue: 자동 번호)
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 들어가 있는 팀의 번호예요. nullable = false 는 비워 둘 수 없다는 뜻이에요.
    @Column(nullable = false)
    private Long teamId;

    // 회원 번호예요. unique = true 라서 같은 회원이 두 줄에 들어갈 수 없어요.
    // 그래서 한 사람은 팀 하나에만 들어갈 수 있고, 어기면 DB 가 막아요.
    @Column(nullable = false, unique = true)
    private Long userId;

    // 팀에 들어온 시각이에요. 팀원 목록을 들어온 순서로 보여 줄 때 써요.
    @Column(nullable = false)
    private LocalDateTime joinedAt;

    // 빈 생성자예요. DB 에서 꺼낸 줄을 객체로 만들 때 JPA 가 써요. protected 라서 우리 코드는 못 불러요.
    protected TeamMember() {
    }

    // 새 팀원 카드를 만들어요. 팀 번호와 회원 번호를 받고, 들어온 시각은 지금으로 넣어요.
    // 번호(id)는 저장할 때 DB 가 붙여요.
    public TeamMember(Long teamId, Long userId) {
        this.teamId = teamId;
        this.userId = userId;
        this.joinedAt = LocalDateTime.now();
    }

    // 아래 get... 메서드들은 private 칸의 값을 밖에서 읽게 해 주는 창구예요.
    public Long getId() {
        return id;
    }

    // 들어가 있는 팀의 번호를 돌려줘요.
    public Long getTeamId() {
        return teamId;
    }

    // 회원 번호를 돌려줘요.
    public Long getUserId() {
        return userId;
    }

    // 팀에 들어온 시각을 돌려줘요.
    public LocalDateTime getJoinedAt() {
        return joinedAt;
    }

}

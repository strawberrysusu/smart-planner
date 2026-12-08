package com.planner.common;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// "이 회원은 OO 기본 목록을 이미 받았다"는 표시 (preset_copies 표의 한 줄).
// 추천 목록과 면접 질문은 그 화면을 처음 열 때 내 상황의 기본 목록을 한 번 복사해 준다.
// 이 표시가 있으면 다시 복사하지 않는다. 그래서 받은 항목을 다 지워도 기본 항목이 저절로 되살아나지 않는다.
// 같은 회원, 같은 종류의 줄은 하나만 있을 수 있다 (DB가 막는다)
@Entity
@Table(name = "preset_copies", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "kind" }))
public class PresetCopy {

    // 종류: 추천 목록
    public static final String RECOMMEND = "RECOMMEND";

    // 종류: 면접 질문
    public static final String INTERVIEW = "INTERVIEW";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 몇 번 회원의 표시인지
    @Column(nullable = false)
    private Long userId;

    // 무엇을 받았는지 (RECOMMEND 또는 INTERVIEW)
    @Column(nullable = false, length = 20)
    private String kind;

    // 복사한 시각 (한국 시간)
    @Column(nullable = false)
    private LocalDateTime copiedAt;

    protected PresetCopy() {
    }

    public PresetCopy(Long userId, String kind, LocalDateTime copiedAt) {
        this.userId = userId;
        this.kind = kind;
        this.copiedAt = copiedAt;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getKind() {
        return kind;
    }

    public LocalDateTime getCopiedAt() {
        return copiedAt;
    }

}

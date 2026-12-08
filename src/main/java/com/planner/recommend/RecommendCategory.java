package com.planner.recommend;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 한 회원의 추천 목록 하나 (recommend_categories 표의 한 줄). 예: "저녁 메뉴", "오늘 할 일".
// 추천 화면을 처음 열 때 내 상황의 기본 목록 이름이 복사된다. 목록 안의 항목을 다 지워도 목록은 남아서 다시 더할 수 있다.
// 한 사람의 목록 중에 같은 이름이 두 개 생기지 않게 DB가 막는다
@Entity
@Table(name = "recommend_categories", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "name" }))
public class RecommendCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 몇 번 회원의 목록인지
    @Column(nullable = false)
    private Long userId;

    // 목록 이름 (화면 위쪽의 목록 고르기에 보인다)
    @Column(nullable = false, length = 40)
    private String name;

    // 보여 줄 순서. 작은 숫자가 앞
    @Column(nullable = false)
    private int sortOrder;

    protected RecommendCategory() {
    }

    public RecommendCategory(Long userId, String name, int sortOrder) {
        this.userId = userId;
        this.name = name;
        this.sortOrder = sortOrder;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public int getSortOrder() {
        return sortOrder;
    }

}

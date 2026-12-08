package com.planner.recommend;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 한 회원의 추천 목록에 든 항목 하나 (recommend_items 표의 한 줄). 예: "저녁 메뉴" 목록의 "김치볶음밥".
// 처음에는 내 상황의 기본 항목(preset_recommend_items)이 복사되어 들어오고, 추천 화면에서 더하거나 지울 수 있다.
// 한 목록 안에 같은 이름이 두 개 생기지 않게 DB가 막는다 (MySQL 에서는 대소문자도 같은 것으로 본다).
// 회원 번호로 빨리 찾도록 색인을 걸었다
@Entity
@Table(name = "recommend_items",
        uniqueConstraints = @UniqueConstraint(columnNames = { "category_id", "title" }),
        indexes = @Index(name = "idx_recommend_items_user", columnList = "user_id"))
public class RecommendItem {

    // 한 목록에 넣을 수 있는 항목 수
    public static final int MAX_PER_CATEGORY = 30;

    // 항목 이름 최대 글자 수 (사람이 보는 글자로 센다. Letters 참고)
    public static final int TITLE_MAX = 30;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 몇 번 회원의 항목인지
    @Column(nullable = false)
    private Long userId;

    // 어느 목록(recommend_categories 의 번호)에 들었는지
    @Column(nullable = false)
    private Long categoryId;

    // 항목 이름. 글자 수 검사(30자)는 컨트롤러가 하고, 칸은 넉넉히 둔다
    @Column(nullable = false, length = 60)
    private String title;

    protected RecommendItem() {
    }

    public RecommendItem(Long userId, Long categoryId, String title) {
        this.userId = userId;
        this.categoryId = categoryId;
        this.title = title;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    public String getTitle() {
        return title;
    }

}

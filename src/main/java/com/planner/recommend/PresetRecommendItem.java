package com.planner.recommend;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// 상황마다 처음에 주는 추천 항목 하나 (preset_recommend_items 표의 한 줄).
// 예: 상황 SHIFT_WORKER(교대 근무), 목록 "근무 전후 식사", 항목 "따뜻한 우동 한 그릇".
// 추천 화면을 처음 열면 이 표에서 내 상황의 줄들을 읽어 "내 추천 목록"(recommend_categories, recommend_items)으로 복사한다
@Entity
@Table(name = "preset_recommend_items")
public class PresetRecommendItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 어느 상황의 항목인지 (Situation 의 영어 이름)
    @Column(nullable = false, length = 30)
    private String situation;

    // 어느 목록에 드는지. 화면 위쪽의 목록 고르기에 보이는 이름 (예: "저녁 메뉴", "오늘 할 일")
    @Column(nullable = false, length = 40)
    private String category;

    // 항목 이름. 룰렛을 돌리면 이 글자가 나오고, "오늘 일정에 넣기"를 하면 일정 제목이 된다
    @Column(nullable = false, length = 60)
    private String title;

    // 보여 줄 순서. 작은 숫자가 앞. 목록의 순서도 이 순서를 따른다 (그 목록의 첫 항목이 앞에 있는 목록이 앞)
    @Column(nullable = false)
    private int sortOrder;

    protected PresetRecommendItem() {
    }

    public PresetRecommendItem(String situation, String category, String title, int sortOrder) {
        this.situation = situation;
        this.category = category;
        this.title = title;
        this.sortOrder = sortOrder;
    }

    public Long getId() {
        return id;
    }

    public String getSituation() {
        return situation;
    }

    public String getCategory() {
        return category;
    }

    public String getTitle() {
        return title;
    }

    public int getSortOrder() {
        return sortOrder;
    }

}

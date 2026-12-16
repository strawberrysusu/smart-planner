package com.planner.recommend;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "preset_recommend_items")
public class PresetRecommendItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String situation;

    @Column(nullable = false, length = 40)
    private String category;

    @Column(nullable = false, length = 60)
    private String title;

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

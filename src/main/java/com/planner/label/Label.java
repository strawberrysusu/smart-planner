package com.planner.label;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// 한 회원이 가진 라벨 (labels 표의 한 줄). 날짜 칸에 채우는 "데이", "수업" 같은 것.
// 설문을 마치면 내 상황의 기본 라벨(preset_labels)이 여기로 복사된다
@Entity
@Table(name = "labels")
public class Label {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 이 라벨이 몇 번 회원의 것인지
    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 20)
    private String name;

    // 색 이름 (blue, purple ...). 실제 색은 화면 코드가 정한다
    @Column(nullable = false, length = 20)
    private String color;

    @Column(nullable = false)
    private int sortOrder;

    protected Label() {
    }

    public Label(Long userId, String name, String color, int sortOrder) {
        this.userId = userId;
        this.name = name;
        this.color = color;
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

    public String getColor() {
        return color;
    }

    public int getSortOrder() {
        return sortOrder;
    }

}

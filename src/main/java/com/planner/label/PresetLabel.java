package com.planner.label;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// 상황마다 처음에 주는 기본 라벨 (preset_labels 표의 한 줄).
// 예: 상황이 SHIFT_WORKER(교대 근무)인 줄들 = 데이, 이브닝, 나이트, 오프, 휴가, 교육
// 설문을 마치면 이 표에서 내 상황의 줄들을 읽어 "내 라벨"(labels 표)로 복사한다
@Entity
@Table(name = "preset_labels")
public class PresetLabel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 어느 상황의 라벨인지 (Situation 의 영어 이름)
    @Column(nullable = false, length = 30)
    private String situation;

    // 라벨 이름. 달력 칸에 보이는 글자
    @Column(nullable = false, length = 20)
    private String name;

    // 색 이름 (blue, purple, green, orange, teal, yellow, gray). 실제 색은 화면 코드가 정한다
    @Column(nullable = false, length = 20)
    private String color;

    // 보여 줄 순서. 작은 숫자가 앞
    @Column(nullable = false)
    private int sortOrder;

    protected PresetLabel() {
    }

    public PresetLabel(String situation, String name, String color, int sortOrder) {
        this.situation = situation;
        this.name = name;
        this.color = color;
        this.sortOrder = sortOrder;
    }

    public Long getId() {
        return id;
    }

    public String getSituation() {
        return situation;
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

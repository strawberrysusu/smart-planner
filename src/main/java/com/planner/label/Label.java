package com.planner.label;

import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 한 회원이 가진 라벨 (labels 표의 한 줄). 날짜 칸에 채우는 "데이", "수업" 같은 것.
// 설문을 마치면 내 상황의 기본 라벨(preset_labels)이 여기로 복사되고, 설정에서 고치거나 새로 만들 수 있다.
// 한 사람의 라벨 중에 같은 이름이 두 개 생기지 않게 DB가 막는다 (MySQL 에서는 대소문자도 같은 것으로 본다)
@Entity
@Table(name = "labels", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "name" }))
public class Label {

    // 고를 수 있는 색 이름. 실제 색은 화면의 labelColors.ts 가 정하므로 두 곳을 같이 고쳐야 한다
    public static final List<String> COLORS = List.of("blue", "purple", "green", "orange", "teal", "yellow", "gray");

    // 한 사람이 가질 수 있는 라벨 수
    public static final int MAX_PER_USER = 20;

    // 라벨 이름 최대 글자 수. 달력 칸이 좁아서 짧게 둔다
    public static final int NAME_MAX = 10;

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

    // 보여 줄 순서. 작은 숫자가 앞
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

    // 이름과 색을 바꾼다 (설정)
    public void change(String name, String color) {
        this.name = name;
        this.color = color;
    }

    // 순서를 바꾼다 (설정)
    public void changeSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

}

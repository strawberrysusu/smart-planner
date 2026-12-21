package com.planner.spoon;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 색·꽃을 바꾼 달에만 행이 있다(없으면 초록·원래 꽃). 성장 단계·얻은 색·액세서리는 spoon_items로 구한다.
@Entity
@Table(name = "kokedamas", uniqueConstraints = @UniqueConstraint(name = "uk_kokedamas_month", columnNames = {
        "user_id", "month_key" }))
public class Kokedama {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "month_key", nullable = false, length = 7)
    private String monthKey;

    @Column(nullable = false, length = 20)
    private String color = KokedamaColor.GREEN.name();

    // null이면 원래 그림의 꽃
    @Column(length = 20)
    private String flower;

    protected Kokedama() {
    }

    Kokedama(Long userId, String monthKey) {
        this.userId = userId;
        this.monthKey = monthKey;
    }

    public KokedamaColor getColor() {
        return KokedamaColor.valueOf(color);
    }

    void changeColor(KokedamaColor color) {
        this.color = color.name();
    }

    public KokedamaFlower getFlower() {
        return flower == null ? null : KokedamaFlower.valueOf(flower);
    }

    void changeFlower(KokedamaFlower flower) {
        this.flower = flower.name();
    }

}

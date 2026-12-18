package com.planner.spoon;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 회원이 한 달 동안 키우는 코케다마 (kokedamas 표). 달마다 하나뿐이다.
//
// 여기에는 지금 고른 색과 꽃만 적는다. 성장 단계, 얻은 색, 단 액세서리는 그달에 쓴 물건(spoon_items)으로 구한다.
// 색이나 꽃을 한 번도 바꾸지 않은 달에는 줄이 없고, 그때는 초록에 원래 그림의 꽃이다.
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

    // KokedamaColor 의 이름
    @Column(nullable = false, length = 20)
    private String color = KokedamaColor.GREEN.name();

    // KokedamaFlower 의 이름. 비어 있으면 원래 그림의 꽃이다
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

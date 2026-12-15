package com.planner.spoon;

// 상점에서 파는 것과 가격
public enum SpoonShopItem {

    WATER(12),
    NUTRIENT(20),
    ACCESSORY_BASIC(30),
    ACCESSORY_PREMIUM(40),
    ACCESSORY_SPECIAL(50);

    private final int price;

    SpoonShopItem(int price) {
        this.price = price;
    }

    public int price() {
        return price;
    }

}

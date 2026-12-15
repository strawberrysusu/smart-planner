package com.planner.spoon;

// 상점에서 파는 것과 가격. 액세서리는 기본 30, 고급 40, 특별 50스푼이다
public enum SpoonShopItem {

    WATER(12, false),
    NUTRIENT(20, false),
    RIBBON(30, true),
    WOOD_STAND(30, true),
    MUSHROOM(40, true),
    BELL(40, true),
    LIGHTS(50, true),
    HOUSE(50, true);

    private final int price;
    private final boolean accessory;

    SpoonShopItem(int price, boolean accessory) {
        this.price = price;
        this.accessory = accessory;
    }

    public int price() {
        return price;
    }

    public boolean accessory() {
        return accessory;
    }

}

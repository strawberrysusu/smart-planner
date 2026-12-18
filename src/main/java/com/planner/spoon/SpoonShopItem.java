package com.planner.spoon;

// 상점에서 파는 것과 가격. 액세서리는 기본 30, 고급 40, 특별 50스푼이다.
// 이름은 DB 에 글자로 남으므로(spoon_items.item) 이미 판 물건의 이름은 바꾸지 않는다
public enum SpoonShopItem {

    WATER(12, Slot.NONE),
    NUTRIENT(20, Slot.NONE),
    // 쓰면 머리의 꽃이 무작위로 바뀐다
    FLOWER_SEED(25, Slot.NONE),
    RIBBON(30, Slot.BODY),
    WOOD_STAND(30, Slot.BASE),
    MUSHROOM(40, Slot.FLOOR),
    BELL(40, Slot.BODY),
    LIGHTS(50, Slot.BODY),
    HOUSE(50, Slot.FLOOR),

    // 안경
    HEART_GLASSES(30, Slot.FACE),
    STAR_GLASSES(30, Slot.FACE),
    PINK_GLASSES(30, Slot.FACE),
    DAISY_GLASSES(30, Slot.FACE),
    BLUE_GLASSES(30, Slot.FACE),
    OVAL_GLASSES(30, Slot.FACE),
    BOW_GLASSES(30, Slot.FACE),
    PIXEL_GLASSES(40, Slot.FACE),
    CAT_GLASSES(40, Slot.FACE),
    GOGGLES(40, Slot.FACE),

    // 옆에 놓는 장식
    ROCK(30, Slot.FLOOR),
    STUMP(30, Slot.FLOOR),
    SIGN(30, Slot.FLOOR),
    FENCE(30, Slot.FLOOR),
    BOW(30, Slot.FLOOR),
    STAR(30, Slot.FLOOR),
    MOON(30, Slot.FLOOR),
    CLOUD(30, Slot.FLOOR),
    LANTERN(40, Slot.FLOOR),
    STREET_LAMP(40, Slot.FLOOR),
    WATERING_CAN(40, Slot.FLOOR),
    BEE(40, Slot.FLOOR),
    LADYBUG(40, Slot.FLOOR),
    BUTTERFLY(40, Slot.FLOOR),
    CHICK(40, Slot.FLOOR),
    FROG(40, Slot.FLOOR),
    FLOWER_HAT(40, Slot.FLOOR),
    PARTY_HAT(40, Slot.FLOOR),
    PARASOL(40, Slot.FLOOR),
    CAT(50, Slot.FLOOR),
    RABBIT(50, Slot.FLOOR),
    PANDA(50, Slot.FLOOR),
    PIG(50, Slot.FLOOR),
    WINDMILL(50, Slot.FLOOR),
    CROWN(50, Slot.FLOOR),
    CRYSTAL(50, Slot.FLOOR),

    // 받침
    SPROUT_PLATE(30, Slot.BASE),
    FLOWER_STAND(30, Slot.BASE),
    CLOVER_STAND(30, Slot.BASE),
    CAT_STAND(30, Slot.BASE),

    // 화분
    STUMP_POT(40, Slot.BASE),
    TEA_BOWL(40, Slot.BASE),
    BASKET(40, Slot.BASE),
    ROCK_POT(40, Slot.BASE),
    TEACUP(40, Slot.BASE),
    WOODEN_BOX(40, Slot.BASE),
    WATERING_POT(40, Slot.BASE),
    STONE_POT(40, Slot.BASE),
    FISHBOWL(50, Slot.BASE),
    MUSHROOM_POT(50, Slot.BASE),
    CAT_POT(50, Slot.BASE),
    GLASS_BALL(50, Slot.BASE),
    CAULDRON(50, Slot.BASE),
    RIBBON_POT(50, Slot.BASE),
    STAR_ROCK(50, Slot.BASE),
    STAR_BARREL(50, Slot.BASE);

    // 액세서리를 다는 자리와 그 자리에 함께 둘 수 있는 개수. NONE 은 액세서리가 아닌 소모품이다
    public enum Slot {

        NONE(0), BODY(Integer.MAX_VALUE), FACE(1), FLOOR(2), BASE(1);

        private final int room;

        Slot(int room) {
            this.room = room;
        }

        public int room() {
            return room;
        }

    }

    private final int price;
    private final Slot slot;

    SpoonShopItem(int price, Slot slot) {
        this.price = price;
        this.slot = slot;
    }

    public int price() {
        return price;
    }

    public Slot slot() {
        return slot;
    }

    public boolean accessory() {
        return slot != Slot.NONE;
    }

}

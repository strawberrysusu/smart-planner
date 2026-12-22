package com.planner.spoon;

// 이름이 DB(spoon_items.item)에 남으므로 판 물건의 이름은 바꾸지 않는다.
public enum SpoonShopItem {

    WATER(Slot.NONE),
    NUTRIENT(Slot.NONE),
    FLOWER_SEED(Slot.NONE),
    RIBBON(Slot.BODY),
    WOOD_STAND(Slot.BASE),
    MUSHROOM(Slot.FLOOR),
    BELL(Slot.BODY),
    LIGHTS(Slot.BODY),
    HOUSE(Slot.FLOOR),

    HEART_GLASSES(Slot.FACE),
    STAR_GLASSES(Slot.FACE),
    PINK_GLASSES(Slot.FACE),
    DAISY_GLASSES(Slot.FACE),
    BLUE_GLASSES(Slot.FACE),
    OVAL_GLASSES(Slot.FACE),
    BOW_GLASSES(Slot.FACE),
    PIXEL_GLASSES(Slot.FACE),
    CAT_GLASSES(Slot.FACE),
    GOGGLES(Slot.FACE),

    ROCK(Slot.FLOOR),
    STUMP(Slot.FLOOR),
    SIGN(Slot.FLOOR),
    FENCE(Slot.FLOOR),
    BOW(Slot.FLOOR),
    STAR(Slot.FLOOR),
    MOON(Slot.FLOOR),
    CLOUD(Slot.FLOOR),
    LANTERN(Slot.FLOOR),
    STREET_LAMP(Slot.FLOOR),
    WATERING_CAN(Slot.FLOOR),
    BEE(Slot.FLOOR),
    LADYBUG(Slot.FLOOR),
    BUTTERFLY(Slot.FLOOR),
    CHICK(Slot.FLOOR),
    FROG(Slot.FLOOR),
    FLOWER_HAT(Slot.FLOOR),
    PARTY_HAT(Slot.FLOOR),
    PARASOL(Slot.FLOOR),
    CAT(Slot.FLOOR),
    RABBIT(Slot.FLOOR),
    PANDA(Slot.FLOOR),
    PIG(Slot.FLOOR),
    WINDMILL(Slot.FLOOR),
    CROWN(Slot.FLOOR),
    CRYSTAL(Slot.FLOOR),

    SPROUT_PLATE(Slot.BASE),
    FLOWER_STAND(Slot.BASE),
    CLOVER_STAND(Slot.BASE),
    CAT_STAND(Slot.BASE),

    STUMP_POT(Slot.BASE),
    TEA_BOWL(Slot.BASE),
    BASKET(Slot.BASE),
    ROCK_POT(Slot.BASE),
    TEACUP(Slot.BASE),
    WOODEN_BOX(Slot.BASE),
    WATERING_POT(Slot.BASE),
    STONE_POT(Slot.BASE),
    FISHBOWL(Slot.BASE),
    MUSHROOM_POT(Slot.BASE),
    CAT_POT(Slot.BASE),
    GLASS_BALL(Slot.BASE),
    CAULDRON(Slot.BASE),
    RIBBON_POT(Slot.BASE),
    STAR_ROCK(Slot.BASE),
    STAR_BARREL(Slot.BASE);

    enum Gate {
        BASIC(0, 0), DECORATIVE(KokedamaStage.STUDENT, 10), RARE(KokedamaStage.ADULT, 25);

        private final int sprouts;
        private final int days;

        Gate(int sprouts, int days) {
            this.sprouts = sprouts;
            this.days = days;
        }

        int sprouts() { return sprouts; }
        int days() { return days; }

        boolean locked(Balance growth) {
            return growth.sprouts() < sprouts && growth.balancedDays() < days;
        }
    }

    // 판매 가격을 변경해도 해금 조건은 유지한다.
    Gate gate() {
        return switch (this) {
            case WATER, RIBBON, WOOD_STAND, HEART_GLASSES, STAR_GLASSES, PINK_GLASSES, DAISY_GLASSES,
                    BLUE_GLASSES, OVAL_GLASSES, BOW_GLASSES, ROCK, STUMP, SIGN, FENCE, BOW, STAR, MOON, CLOUD,
                    SPROUT_PLATE, FLOWER_STAND, CLOVER_STAND, CAT_STAND -> Gate.BASIC;
            case NUTRIENT, FLOWER_SEED, MUSHROOM, BELL, PIXEL_GLASSES, CAT_GLASSES, GOGGLES, LANTERN, STREET_LAMP,
                    WATERING_CAN, BEE, LADYBUG, BUTTERFLY, CHICK, FROG, FLOWER_HAT, PARTY_HAT, PARASOL,
                    STUMP_POT, TEA_BOWL, BASKET, ROCK_POT, TEACUP, WOODEN_BOX, WATERING_POT, STONE_POT -> Gate.DECORATIVE;
            case LIGHTS, HOUSE, CAT, RABBIT, PANDA, PIG, WINDMILL, CROWN, CRYSTAL, FISHBOWL, MUSHROOM_POT, CAT_POT,
                    GLASS_BALL, CAULDRON, RIBBON_POT, STAR_ROCK, STAR_BARREL -> Gate.RARE;
        };
    }

    // 자리별 동시 착용 개수. NONE은 소모품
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

    private final Slot slot;

    SpoonShopItem(Slot slot) {
        this.slot = slot;
    }

    public Slot slot() {
        return slot;
    }

    public boolean accessory() {
        return slot != Slot.NONE;
    }

}

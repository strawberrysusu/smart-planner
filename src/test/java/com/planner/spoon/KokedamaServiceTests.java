package com.planner.spoon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.InstantSource;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import com.planner.common.RuleException;
import com.planner.config.TimeConfig;
import com.planner.support.Together;
import com.planner.user.User;
import com.planner.user.UserRepository;

// 산 물건을 코케다마에 썼을 때 모습과 보관함이 맞게 바뀌는지 임시 DB 로 확인한다
@SpringBootTest
@AutoConfigureTestDatabase
class KokedamaServiceTests {

    private static volatile Instant now;

    @TestConfiguration
    static class TestClock {
        @Bean
        @Primary
        Clock kokedamaClock() {
            return ((InstantSource) () -> now).withZone(TimeConfig.ZONE);
        }
    }

    @Autowired
    private KokedamaService kokedama;
    @Autowired
    private SpoonShopService shop;
    @Autowired
    private SpoonService spoons;
    @Autowired
    private UserRepository users;

    private Long userId;

    // 12월 첫 세 주 동안 150스푼을 모아 둔다
    @BeforeEach
    void newUserWithSpoons() {
        at("2026-12-01T10:00");
        userId = users.save(new User("koke-" + UUID.randomUUID() + "@example.com", "x", "이끼")).getId();
        for (String day : List.of("2026-12-01T10:00", "2026-12-07T10:00", "2026-12-14T10:00")) {
            at(day);
            spoons.earn(userId, 50, day);
        }
    }

    private static void at(String koreaTime) {
        now = LocalDateTime.parse(koreaTime).atZone(TimeConfig.ZONE).toInstant();
    }

    private void buy(SpoonShopItem item) {
        shop.buy(userId, item, UUID.randomUUID().toString());
    }

    @Test
    void wateringDecidesTheStageAndAnOldCountDoesNotWaterAgain() {
        for (int i = 0; i < 6; i++) {
            buy(SpoonShopItem.WATER);
        }
        // 산 것만으로는 자라지 않는다
        assertThat(kokedama.view(userId)).extracting("stage", "waterUsed", "waterLeft")
                .containsExactly(KokedamaStage.EARLY, 0, 6);

        KokedamaStage[] expected = { KokedamaStage.EARLY, KokedamaStage.EARLY, KokedamaStage.MIDDLE,
                KokedamaStage.MIDDLE, KokedamaStage.MIDDLE, KokedamaStage.LATE };
        for (int i = 0; i < 6; i++) {
            assertThat(kokedama.water(userId, i).stage()).isEqualTo(expected[i]);
            assertThat(kokedama.water(userId, i).waterUsed()).isEqualTo(i + 1);
        }
        assertThatThrownBy(() -> kokedama.water(userId, 6)).isInstanceOf(RuleException.class)
                .hasMessageStartingWith("물이 없어요.");
    }

    @Test
    void nutrientOpensAColorOnceAndOwnedColorsSwapFreely() {
        assertThatThrownBy(() -> kokedama.changeColor(userId, KokedamaColor.PINK)).isInstanceOf(RuleException.class)
                .hasMessageStartingWith("영양제가 없어요.");
        assertThat(kokedama.view(userId).color()).isEqualTo(KokedamaColor.GREEN);

        buy(SpoonShopItem.NUTRIENT);
        buy(SpoonShopItem.NUTRIENT);
        KokedamaService.View pink = kokedama.changeColor(userId, KokedamaColor.PINK);
        assertThat(pink.ownedColors()).containsExactly(KokedamaColor.GREEN, KokedamaColor.PINK);
        assertThat(pink.stage()).isEqualTo(KokedamaStage.EARLY);

        kokedama.changeColor(userId, KokedamaColor.GREEN);
        KokedamaService.View back = kokedama.changeColor(userId, KokedamaColor.PINK);
        assertThat(back.color()).isEqualTo(KokedamaColor.PINK);
        assertThat(back.nutrientLeft()).isEqualTo(1);
    }

    @Test
    void accessoriesAttachTogetherAndComeBackWhenDetached() {
        assertThatThrownBy(() -> kokedama.attach(userId, SpoonShopItem.BELL, true)).isInstanceOf(RuleException.class);
        buy(SpoonShopItem.BELL);
        buy(SpoonShopItem.RIBBON);
        kokedama.attach(userId, SpoonShopItem.BELL, true);
        kokedama.attach(userId, SpoonShopItem.RIBBON, true);
        assertThat(kokedama.view(userId).accessories()).containsExactly(
                new KokedamaService.Accessory(SpoonShopItem.RIBBON, true),
                new KokedamaService.Accessory(SpoonShopItem.BELL, true));

        assertThat(kokedama.attach(userId, SpoonShopItem.BELL, false).accessories())
                .contains(new KokedamaService.Accessory(SpoonShopItem.BELL, false));
        // 달았든 뗐든 같은 액세서리를 또 사서 스푼을 잃지 않는다
        assertThatThrownBy(() -> buy(SpoonShopItem.BELL)).isInstanceOf(RuleException.class);
        assertThatThrownBy(() -> buy(SpoonShopItem.RIBBON)).isInstanceOf(RuleException.class);
        assertThat(spoons.status(userId).balance()).isEqualTo(80);
    }

    @Test
    void nutrientIsNotSoldBeyondTheColors() {
        for (int i = 0; i < 5; i++) {
            buy(SpoonShopItem.NUTRIENT);
        }
        assertThatThrownBy(() -> buy(SpoonShopItem.NUTRIENT)).isInstanceOf(RuleException.class);
        assertThat(spoons.status(userId).balance()).isEqualTo(50);
    }

    @Test
    void newMonthStartsWithANewKokedama() {
        buy(SpoonShopItem.NUTRIENT);
        buy(SpoonShopItem.RIBBON);
        buy(SpoonShopItem.WATER);
        kokedama.changeColor(userId, KokedamaColor.TEAL);
        kokedama.attach(userId, SpoonShopItem.RIBBON, true);

        at("2027-01-01T00:00");
        assertThat(kokedama.view(userId)).isEqualTo(new KokedamaService.View("2027-01", KokedamaStage.EARLY, 0, 0,
                KokedamaColor.GREEN, List.of(KokedamaColor.GREEN), 0, List.of(), null, 0, 0));
    }

    @Test
    void finishedMonthsStayOnTheShelfAsTheyWere() {
        for (int i = 0; i < 4; i++) {
            buy(SpoonShopItem.WATER);
        }
        for (int i = 0; i < 3; i++) {
            kokedama.water(userId, i);
        }
        buy(SpoonShopItem.NUTRIENT);
        buy(SpoonShopItem.RIBBON);
        buy(SpoonShopItem.BELL);
        kokedama.changeColor(userId, KokedamaColor.TEAL);
        kokedama.attach(userId, SpoonShopItem.RIBBON, true);
        assertThat(kokedama.shelf(userId)).isEmpty();

        KokedamaService.Shelved december = new KokedamaService.Shelved("2026-12", KokedamaStage.MIDDLE,
                KokedamaColor.TEAL, List.of(SpoonShopItem.RIBBON), null);
        at("2027-01-01T00:00");
        assertThat(kokedama.shelf(userId)).containsExactly(december);
        // 새 달에는 지난달에 남긴 물과 떼어 둔 방울을 쓸 수 없다
        assertThatThrownBy(() -> kokedama.water(userId, 0)).isInstanceOf(RuleException.class);
        assertThatThrownBy(() -> kokedama.attach(userId, SpoonShopItem.BELL, true)).isInstanceOf(RuleException.class);

        // 스푼만 받은 1월도, 스푼 기록이 없는 2월도 쉬는 모습으로 놓이고, 최근 달이 앞에 온다
        spoons.earn(userId, 3, "january");
        at("2027-03-05T10:00");
        assertThat(kokedama.shelf(userId)).containsExactly(resting("2027-02"), resting("2027-01"), december);
    }

    private static KokedamaService.Shelved resting(String month) {
        return new KokedamaService.Shelved(month, KokedamaStage.RESTING, KokedamaColor.GREEN, List.of(), null);
    }

    // 랜덤 꽃씨는 쓸 때마다 꽃을 지금과 다른 꽃으로 바꾸고, 낡은 횟수로 다시 보내도 한 번만 쓴다. 바뀐 꽃은 선반에도 남는다
    @Test
    void aFlowerSeedChangesTheFlowerToADifferentOne() {
        assertThatThrownBy(() -> kokedama.changeFlower(userId, 0)).isInstanceOf(RuleException.class)
                .hasMessageStartingWith("꽃씨가 없어요.");
        assertThat(kokedama.view(userId).flower()).isNull();

        buy(SpoonShopItem.FLOWER_SEED);
        buy(SpoonShopItem.FLOWER_SEED);
        KokedamaService.View first = kokedama.changeFlower(userId, 0);
        assertThat(first.flower()).isNotNull();
        assertThat(first).extracting("seedUsed", "seedLeft", "color").containsExactly(1, 1, KokedamaColor.GREEN);
        assertThat(kokedama.changeFlower(userId, 0)).extracting("flower", "seedUsed").containsExactly(first.flower(), 1);

        KokedamaService.View second = kokedama.changeFlower(userId, 1);
        assertThat(second.flower()).isNotNull().isNotEqualTo(first.flower());
        assertThat(second.seedLeft()).isZero();

        at("2027-01-01T00:00");
        assertThat(kokedama.shelf(userId).get(0).flower()).isEqualTo(second.flower());
        assertThat(kokedama.view(userId).flower()).isNull();
    }

    // 안경은 새것으로 바뀌고 먼저 것은 보관함으로 돌아간다
    @Test
    void aNewPairOfGlassesReplacesTheOldOne() {
        buy(SpoonShopItem.HEART_GLASSES);
        buy(SpoonShopItem.STAR_GLASSES);
        kokedama.attach(userId, SpoonShopItem.HEART_GLASSES, true);
        assertThat(kokedama.attach(userId, SpoonShopItem.STAR_GLASSES, true).accessories()).containsExactly(
                new KokedamaService.Accessory(SpoonShopItem.HEART_GLASSES, false),
                new KokedamaService.Accessory(SpoonShopItem.STAR_GLASSES, true));
    }

    @Test
    void onlyTwoDecorationsStandBesideTheKokedama() {
        for (SpoonShopItem item : List.of(SpoonShopItem.ROCK, SpoonShopItem.MOON, SpoonShopItem.CLOUD)) {
            buy(item);
        }
        kokedama.attach(userId, SpoonShopItem.ROCK, true);
        kokedama.attach(userId, SpoonShopItem.MOON, true);
        assertThatThrownBy(() -> kokedama.attach(userId, SpoonShopItem.CLOUD, true)).isInstanceOf(RuleException.class)
                .hasMessageStartingWith("옆에 놓는 장식은 두 개까지예요.");
        kokedama.attach(userId, SpoonShopItem.ROCK, false);
        kokedama.attach(userId, SpoonShopItem.CLOUD, true);
        assertThat(kokedama.view(userId).accessories()).filteredOn(KokedamaService.Accessory::attached).hasSize(2);
    }

    // 물을 주지 않았어도 액세서리를 달았으면 돌본 달이다
    @Test
    void aMonthWithOnlyAnAccessoryIsNotResting() {
        buy(SpoonShopItem.BELL);
        kokedama.attach(userId, SpoonShopItem.BELL, true);
        at("2027-01-01T00:00");
        assertThat(kokedama.shelf(userId)).containsExactly(new KokedamaService.Shelved("2026-12", KokedamaStage.EARLY,
                KokedamaColor.GREEN, List.of(SpoonShopItem.BELL), null));
    }

    @Test
    void simultaneousWateringUsesOnlyOne() throws Exception {
        buy(SpoonShopItem.WATER);
        buy(SpoonShopItem.WATER);
        List<Callable<Object>> waters = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            waters.add(() -> kokedama.water(userId, 0));
        }
        assertThat(Together.run(waters)).allMatch(KokedamaService.View.class::isInstance);
        assertThat(kokedama.view(userId)).extracting("waterUsed", "waterLeft").containsExactly(1, 1);
    }

}

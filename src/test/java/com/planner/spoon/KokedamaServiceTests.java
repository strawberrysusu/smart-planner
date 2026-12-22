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

    @Autowired private SpoonEntryRepository entries;

    private void credit(int amount) {
        entries.save(new SpoonEntry(userId, "EARN", amount, amount, UUID.randomUUID().toString(),
                LocalDateTime.ofInstant(now, TimeConfig.ZONE)));
    }

    private Long userId;

    @BeforeEach
    void newUserWithSpoons() {
        at("2026-12-01T10:00");
        userId = users.save(new User("koke-" + UUID.randomUUID() + "@example.com", "x", "이끼")).getId();
        credit(30);
        for (int day = 7; day <= 13; day++) {
            at("2026-12-%02dT10:00".formatted(day));
            spoons.recordActivity(userId, 10, "schedule:" + day);
        }
        at("2026-12-14T10:00");
    }

    private static void at(String koreaTime) {
        now = LocalDateTime.parse(koreaTime).atZone(TimeConfig.ZONE).toInstant();
    }

    private void buy(SpoonShopItem item) {
        shop.buy(userId, item, UUID.randomUUID().toString());
    }

    @Test
    void newMonthAchievementsDoNotChangeThePreviousShelf() {
        Long other = users.save(new User("shelf-" + UUID.randomUUID() + "@example.com", "x", "선반")).getId();
        for (int day = 26; day <= 31; day++) {
            at("2027-01-%02dT10:00".formatted(day));
            spoons.recordActivity(other, 10, "schedule:" + day);
        }
        at("2027-02-01T00:00");
        assertThat(spoons.status(other).growth().sprouts()).isEqualTo(665);
        spoons.recordFirst(other, SpoonService.First.EVENT);
        spoons.recordFirst(other, SpoonService.First.TEAM);
        assertThat(kokedama.view(other).stage()).isEqualTo(KokedamaStage.MIDDLE);
        assertThat(kokedama.shelf(other).get(0).stage()).isEqualTo(KokedamaStage.EARLY);
    }

    @Test
    void wateringDoesNotChangeStageAndAnOldCountDoesNotWaterAgain() {
        for (int i = 0; i < 6; i++) {
            buy(SpoonShopItem.WATER);
        }
        assertThat(kokedama.view(userId)).extracting("stage", "waterUsed", "waterLeft")
                .containsExactly(KokedamaStage.MIDDLE, 0, 6);


        for (int i = 0; i < 6; i++) {
            assertThat(kokedama.water(userId, i).stage()).isEqualTo(KokedamaStage.MIDDLE);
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
        assertThat(pink.stage()).isEqualTo(KokedamaStage.MIDDLE);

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
        assertThat(kokedama.view(userId)).isEqualTo(new KokedamaService.View("2027-01", KokedamaStage.MIDDLE, 0, 0,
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
        assertThatThrownBy(() -> kokedama.water(userId, 0)).isInstanceOf(RuleException.class);
        assertThatThrownBy(() -> kokedama.attach(userId, SpoonShopItem.BELL, true)).isInstanceOf(RuleException.class);


        at("2027-03-05T10:00");
        assertThat(kokedama.shelf(userId)).containsExactly(resting("2027-02"), resting("2027-01"), december);
    }

    private static KokedamaService.Shelved resting(String month) {
        return new KokedamaService.Shelved(month, KokedamaStage.RESTING, KokedamaColor.GREEN, List.of(), null);
    }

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

    @Test
    void aMonthWithOnlyAnAccessoryIsNotResting() {
        buy(SpoonShopItem.BELL);
        kokedama.attach(userId, SpoonShopItem.BELL, true);
        at("2027-01-01T00:00");
        assertThat(kokedama.shelf(userId)).containsExactly(new KokedamaService.Shelved("2026-12", KokedamaStage.MIDDLE,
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

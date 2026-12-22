package com.planner.spoon;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;

import com.planner.user.User;
import com.planner.user.UserRepository;

@SpringBootTest(properties = "planner.spoons.unlimited=true")
@AutoConfigureTestDatabase
class SpoonUnlimitedTests {

    @Autowired
    private SpoonService spoons;
    @Autowired
    private SpoonShopService shop;
    @Autowired
    private UserRepository users;

    private Long newUser() {
        return users.save(new User("unlimited-" + UUID.randomUUID() + "@example.com", "x", "무한")).getId();
    }

    @Test
    void infiniteTestBalanceStillRequiresGrowth() {
        Long userId = newUser();

        SpoonService.Status before = spoons.status(userId);
        assertThat(before.unlimited()).isTrue();
        assertThat(before.balance()).isEqualTo(Long.MAX_VALUE);

        for (SpoonShopItem item : SpoonShopItem.values()) {
            if (shop.shop(userId).products().stream().anyMatch(p -> p.item() == item && p.locked())) {
                org.assertj.core.api.Assertions.assertThatThrownBy(() -> shop.buy(userId, item, "buy-" + item.name()))
                        .isInstanceOf(com.planner.common.RuleException.class);
            } else {
                shop.buy(userId, item, "buy-" + item.name());
            }
        }

        SpoonShopService.Shop result = shop.shop(userId);
        assertThat(result.products()).allMatch(product -> product.locked() ? product.owned() == 0 : product.owned() >= 1);
        assertThat(result.spoons().unlimited()).isTrue();
        assertThat(result.spoons().balance()).isEqualTo(Long.MAX_VALUE);
        assertThat(shop.buy(userId, SpoonShopItem.WATER, "buy-WATER").spoons().balance()).isEqualTo(Long.MAX_VALUE);
    }

    @Test
    void repeatedRequestIsStillBoughtOnlyOnceAndBalanceNeverRunsOut() {
        Long userId = newUser();

        for (int i = 0; i < 20; i++) {
            shop.buy(userId, SpoonShopItem.WATER, "buy-" + i);
        }
        shop.buy(userId, SpoonShopItem.WATER, "buy-0");
        ShopInfo info = owned(userId, SpoonShopItem.WATER);

        assertThat(info.owned()).isEqualTo(20);
        assertThat(info.balance()).isEqualTo(Long.MAX_VALUE);
    }

    private record ShopInfo(long owned, long balance) {
    }

    private ShopInfo owned(Long userId, SpoonShopItem item) {
        SpoonShopService.Shop result = shop.shop(userId);
        long owned = result.products().stream().filter(product -> product.item() == item)
                .findFirst().orElseThrow().owned();
        return new ShopInfo(owned, result.spoons().balance());
    }

}

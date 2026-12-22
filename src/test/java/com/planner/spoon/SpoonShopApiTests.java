package com.planner.spoon;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.planner.config.TimeConfig;
import com.planner.support.TestAccounts;
import com.planner.support.Together;
import com.planner.user.UserRepository;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class SpoonShopApiTests {

    private static volatile Instant now;

    @TestConfiguration
    static class TestClock {
        @Bean
        @Primary
        Clock shopClock() {
            return ((InstantSource) () -> now).withZone(TimeConfig.ZONE);
        }
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private SpoonService spoons;
    @Autowired
    private SpoonShopService shop;
    @Autowired
    private UserRepository users;
    @Autowired
    private JdbcTemplate db;

    private MockHttpSession session;
    @Autowired private SpoonEntryRepository entries;

    private void credit(int amount) {
        entries.save(new SpoonEntry(userId, "EARN", amount, amount, UUID.randomUUID().toString(),
                LocalDateTime.ofInstant(now, TimeConfig.ZONE)));
    }

    private Long userId;

    @BeforeEach
    void login() throws Exception {
        at("2026-12-09T10:00");
        String email = "shop-" + UUID.randomUUID() + "@example.com";
        session = TestAccounts.signUpAndLogin(mvc, email, "상점");
        userId = users.findByEmail(email).orElseThrow().getId();
    }

    private static void at(String koreaTime) {
        now = LocalDateTime.parse(koreaTime).atZone(TimeConfig.ZONE).toInstant();
    }

    private String send(MockHttpServletRequestBuilder request, int expected) throws Exception {
        return mvc.perform(request.session(session).header(HEADER, "fetch")).andExpect(status().is(expected))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String buy(String item, String requestId, int expected) throws Exception {
        return send(post("/api/spoons/shop").contentType(MediaType.APPLICATION_JSON)
                .content("{\"item\":\"" + item + "\",\"requestId\":\"" + requestId + "\"}"), expected);
    }

    private static int balance(String json) {
        return JsonPath.read(json, "$.spoons.balance");
    }

    private static int owned(String json, String item) {
        List<Integer> found = JsonPath.read(json, "$.products[?(@.item=='" + item + "')].owned");
        return found.get(0);
    }

    @Test
    void showsPlannedPrices() throws Exception {
        String json = send(get("/api/spoons/shop"), 200);

        assertThat((List<Integer>) JsonPath.<List<Integer>>read(json, "$.products[*].price"))
                .startsWith(20, 25, 30, 30, 40, 40, 50, 50).hasSize(SpoonShopItem.values().length - 1);
        assertThat(owned(json, "RIBBON")).isZero();
        assertThat(shop.shop(userId).products()).filteredOn(product -> product.item().accessory())
                .extracting(SpoonShopService.Product::price).containsOnly(30, 40, 50);
    }

    @Test
    @Transactional
    void catalogPriceAppliesToNewPurchasesOnly() {
        credit(50);
        assertThat(shop.buy(userId, SpoonShopItem.RIBBON, "first").spoons().balance()).isEqualTo(20);
        db.update("update spoon_products set price = 15 where item = 'RIBBON'");
        var retry = shop.buy(userId, SpoonShopItem.RIBBON, "first");
        assertThat(retry.products().get(2).price()).isEqualTo(15);
        assertThat(retry.products().get(2).owned()).isOne();
        assertThat(retry.spoons().balance()).isEqualTo(20);
        db.update("update spoon_products set price = 15 where item = 'WOOD_STAND'");
        assertThat(shop.buy(userId, SpoonShopItem.WOOD_STAND, "second").spoons().balance()).isEqualTo(5);
    }

    @Test
    @Transactional
    void missingProductCannotBeBought() throws Exception {
        credit(50);
        db.update("delete from spoon_products where item = 'RIBBON'");
        assertThat(shop.shop(userId).products()).noneMatch(product -> product.item() == SpoonShopItem.RIBBON);
        buy("RIBBON", "missing", 409);
        assertThat(spoons.status(userId).balance()).isEqualTo(50);
    }

    @Test
    void buyingPutsOneInTheInventoryAndARepeatedRequestDoesNot() throws Exception {
        credit(60);

        assertThat(owned(buy("RIBBON", "one", 200), "RIBBON")).isEqualTo(1);
        String again = buy("RIBBON", "one", 200);
        assertThat(owned(again, "RIBBON")).isEqualTo(1);
        assertThat(balance(again)).isEqualTo(30);

        String second = buy("WOOD_STAND", "two", 200);
        assertThat(owned(second, "WOOD_STAND")).isEqualTo(1);
        assertThat(balance(second)).isZero();
    }

    @Test
    void rejectedPurchasesChangeNothing() throws Exception {
        credit(11);

        assertThat(buy("RIBBON", "one", 409)).contains("이슬이 19개 모자라요.");
        buy("WATER", "water", 409);
        buy("NOTHING", "one", 400);
        buy("RIBBON", "띄어 쓰기", 400);

        String json = send(get("/api/spoons/shop"), 200);
        assertThat(balance(json)).isEqualTo(11);
        assertThat(owned(json, "RIBBON")).isZero();
    }

    // 로그인 유지 시간도 같은 시계를 보므로, 달을 넘기는 확인은 주소 대신 서비스로 한다
    @Test
    void affordabilityDoesNotOverrideProgression() throws Exception {
        credit(100);
        spoons.begin(userId);
        buy("CROWN", "rare", 409);
        buy("NUTRIENT", "tool", 409);
        assertThat(spoons.status(userId).balance()).isEqualTo(100);
        for (int i = 1; i <= 21; i++) {
            at("2026-12-%02dT11:00".formatted(i + 8));
            if (i == 8) {
                shop.buy(userId, SpoonShopItem.NUTRIENT, "tool");
                assertThat(shop.shop(userId).products()).filteredOn(p -> p.item() == SpoonShopItem.CROWN)
                        .allMatch(p -> p.locked() && p.requiredStage() == KokedamaStage.LATE);
            }
            spoons.recordActivity(userId, 20, "schedule:" + i);
        }
        at("2026-12-30T00:00");
        assertThat(shop.buy(userId, SpoonShopItem.CROWN, "rare").products())
                .anyMatch(p -> p.item() == SpoonShopItem.CROWN && !p.locked() && p.owned() == 1);
    }

    @Test
    void unusedItemsDisappearInTheNextMonth() {
        at("2026-12-31T23:59");
        credit(60);
        assertThat(shop.buy(userId, SpoonShopItem.RIBBON, "one").products().get(2).owned()).isEqualTo(1);

        at("2027-01-01T00:00");
        assertThat(shop.shop(userId).products()).allMatch(product -> product.owned() == 0);
        assertThat(shop.shop(userId).spoons().balance()).isEqualTo(30);
    }

    @Test
    void simultaneousRepeatsBuyOnlyOne() throws Exception {
        credit(50);
        List<Callable<Object>> buys = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            buys.add(() -> shop.buy(userId, SpoonShopItem.RIBBON, "same"));
        }

        assertThat(Together.run(buys)).allMatch(SpoonShopService.Shop.class::isInstance);
        assertThat(shop.shop(userId).spoons().balance()).isEqualTo(20);
        assertThat(shop.shop(userId).products().get(2).owned()).isEqualTo(1);
    }

}

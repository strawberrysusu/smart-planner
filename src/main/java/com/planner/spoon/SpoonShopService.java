package com.planner.spoon;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.common.RuleException;
import com.planner.user.UserRepository;

@Service
public class SpoonShopService {

    private final SpoonService spoonService;
    private final SpoonItemRepository itemRepository;
    private final UserRepository userRepository;
    private final SpoonCatalog catalog;
    private final Clock clock;

    public SpoonShopService(SpoonService spoonService, SpoonItemRepository itemRepository,
            UserRepository userRepository, SpoonCatalog catalog, Clock clock) {
        this.spoonService = spoonService;
        this.itemRepository = itemRepository;
        this.userRepository = userRepository;
        this.catalog = catalog;
        this.clock = clock;
    }

    // owned = 이번 달에 사서 아직 안 쓴 개수
    public record Product(SpoonShopItem item, int price, long owned, boolean complete, KokedamaStage requiredStage, boolean locked) {
    }

    public record Shop(SpoonService.Status spoons, List<Product> products) {
    }

    @Transactional(readOnly = true)
    public Shop shop(Long userId) {
        return shop(userId, catalog.prices());
    }

    private Shop shop(Long userId, Map<String, Integer> prices) {
        String month = SpoonPolicy.monthKey(LocalDate.now(clock));
        List<SpoonItem> items = itemRepository.findByUserIdAndMonthKeyOrderByIdAsc(userId, month);
        var status = spoonService.status(userId);
        List<Product> products = Arrays.stream(SpoonShopItem.values())
                .filter(item -> item != SpoonShopItem.WATER && prices.containsKey(item.name()))
                .map(item -> {
                    int price = prices.get(item.name());
                    var gate = item.gate();
                    long owned = items.stream().filter(each -> each.is(item) && !each.isUsed()).count();
                    return new Product(item, price, owned, complete(items, item), gate.stage,
                            gate.locked(status.growth()));
                })
                .toList();
        return new Shop(status, products);
    }

    // 회원 행을 먼저 잠가, 같은 requestId의 재전송·동시 요청에도 한 번만 산다.
    @Transactional
    public Shop buy(Long userId, SpoonShopItem item, String requestId) {
        userRepository.findByIdForUpdate(userId).orElseThrow();
        String sourceKey = "shop:" + item.name() + ":" + requestId;
        if (spoonService.hasEntry(userId, sourceKey)) {
            return shop(userId);
        }
        Map<String, Integer> prices = catalog.prices();
        Integer price = prices.get(item.name());
        if (item == SpoonShopItem.WATER || price == null) {
            throw new RuleException(HttpStatus.CONFLICT, "상점에 없는 물건입니다.");
        }
        if (item.gate().locked(spoonService.growth(userId, LocalDate.now(clock)))) {
            throw new RuleException(HttpStatus.CONFLICT, "아직 잠겨 있는 물건이에요.");
        }
        if (complete(itemRepository.findByUserIdAndMonthKeyOrderByIdAsc(
                userId, SpoonPolicy.monthKey(LocalDate.now(clock))), item)) {
            throw new RuleException(HttpStatus.CONFLICT, "이번 달에는 더 사지 않아도 돼요.");
        }
        SpoonEntry paid = spoonService.spend(userId, price, sourceKey);
        itemRepository.save(new SpoonItem(item, paid));
        return shop(userId, prices);
    }

    // 쓸 데 없이 스푼만 잃는 구매를 막는 기준
    private static boolean complete(List<SpoonItem> items, SpoonShopItem item) {
        long bought = items.stream().filter(each -> each.is(item)).count();
        if (item.accessory()) {
            return bought >= 1;
        }
        return item == SpoonShopItem.NUTRIENT && bought >= KokedamaColor.values().length - 1;
    }

}

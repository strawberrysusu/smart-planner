package com.planner.spoon;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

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
    private final Clock clock;

    public SpoonShopService(SpoonService spoonService, SpoonItemRepository itemRepository,
            UserRepository userRepository, Clock clock) {
        this.spoonService = spoonService;
        this.itemRepository = itemRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    // owned = 이번 달에 사서 아직 안 쓴 개수
    public record Product(SpoonShopItem item, int price, long owned, boolean complete) {
    }

    public record Shop(SpoonService.Status spoons, List<Product> products) {
    }

    @Transactional(readOnly = true)
    public Shop shop(Long userId) {
        String month = SpoonPolicy.monthKey(LocalDate.now(clock));
        List<SpoonItem> items = itemRepository.findByUserIdAndMonthKeyOrderByIdAsc(userId, month);
        List<Product> products = Arrays.stream(SpoonShopItem.values()).map(item -> new Product(item, item.price(),
                items.stream().filter(each -> each.is(item) && !each.isUsed()).count(), complete(items, item)))
                .toList();
        return new Shop(spoonService.status(userId), products);
    }

    // 회원 행을 먼저 잠가, 같은 requestId의 재전송·동시 요청에도 한 번만 산다.
    @Transactional
    public Shop buy(Long userId, SpoonShopItem item, String requestId) {
        userRepository.findByIdForUpdate(userId).orElseThrow();
        String sourceKey = "shop:" + item.name() + ":" + requestId;
        if (!spoonService.hasEntry(userId, sourceKey) && complete(itemRepository.findByUserIdAndMonthKeyOrderByIdAsc(
                userId, SpoonPolicy.monthKey(LocalDate.now(clock))), item)) {
            throw new RuleException(HttpStatus.CONFLICT, "이번 달에는 더 사지 않아도 돼요.");
        }
        SpoonEntry paid = spoonService.spend(userId, item.price(), sourceKey);
        if (!itemRepository.existsByEntryId(paid.getId())) {
            itemRepository.save(new SpoonItem(item, paid));
        }
        return shop(userId);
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

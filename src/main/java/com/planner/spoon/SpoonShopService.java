package com.planner.spoon;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// 상점 진열과 구매. 값을 치르는 일은 SpoonService 가 하고, 여기서는 산 물건을 보관함에 넣는다
@Service
public class SpoonShopService {

    private final SpoonService spoonService;
    private final SpoonItemRepository itemRepository;
    private final Clock clock;

    public SpoonShopService(SpoonService spoonService, SpoonItemRepository itemRepository, Clock clock) {
        this.spoonService = spoonService;
        this.itemRepository = itemRepository;
        this.clock = clock;
    }

    // 파는 물건 하나와, 내가 이번 달에 사서 아직 쓰지 않은 개수
    public record Product(SpoonShopItem item, int price, long owned) {
    }

    public record Shop(SpoonService.Status spoons, List<Product> products) {
    }

    @Transactional(readOnly = true)
    public Shop shop(Long userId) {
        String month = SpoonPolicy.monthKey(LocalDate.now(clock));
        List<Product> products = Arrays.stream(SpoonShopItem.values()).map(item -> new Product(item, item.price(),
                itemRepository.countByUserIdAndMonthKeyAndItemAndUsedAtIsNull(userId, month, item.name()))).toList();
        return new Shop(spoonService.status(userId), products);
    }

    // 한 개를 산다. 스푼이 모자라면 아무것도 바뀌지 않는다.
    // 답을 못 받아 같은 requestId 로 다시 보낸 요청은 또 사지 않는다. spend 가 회원 줄을 잠가서 동시에 와도 같다
    @Transactional
    public Shop buy(Long userId, SpoonShopItem item, String requestId) {
        SpoonEntry paid = spoonService.spend(userId, item.price(), "shop:" + item.name() + ":" + requestId);
        if (!itemRepository.existsByEntryId(paid.getId())) {
            itemRepository.save(new SpoonItem(item, paid));
        }
        return shop(userId);
    }

}

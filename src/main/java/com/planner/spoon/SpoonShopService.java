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

// 상점 진열과 구매. 값을 치르는 일은 SpoonService 가 하고, 여기서는 산 물건을 보관함에 넣는다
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

    // 파는 물건 하나. owned = 이번 달에 사서 아직 쓰지 않은 개수, complete = 이번 달에는 더 살 필요가 없는지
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

    // 한 개를 산다. 스푼이 모자라면 아무것도 바뀌지 않는다.
    // 답을 못 받아 같은 requestId 로 다시 보낸 요청은 또 사지 않는다. 회원 줄을 먼저 잠가서 동시에 와도 같다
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

    // 사도 쓸 데가 없어 스푼만 잃는 경우. 액세서리는 한 종류에 하나, 영양제는 새로 얻을 색의 수만큼이면 충분하다
    private static boolean complete(List<SpoonItem> items, SpoonShopItem item) {
        long bought = items.stream().filter(each -> each.is(item)).count();
        if (item.accessory()) {
            return bought >= 1;
        }
        return item == SpoonShopItem.NUTRIENT && bought >= KokedamaColor.values().length - 1;
    }

}

package com.planner.spoon;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.common.RuleException;
import com.planner.user.UserRepository;

// 이번 달 코케다마에 물건을 쓰고 모습을 알려 주는 곳.
// 쓰기 전에 회원 줄을 잠근다. 빠르게 두 번 눌러도 물건이 두 개 줄지 않는다.
@Service
public class KokedamaService {

    private final KokedamaRepository kokedamaRepository;
    private final SpoonItemRepository itemRepository;
    private final SpoonEntryRepository entryRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public KokedamaService(KokedamaRepository kokedamaRepository, SpoonItemRepository itemRepository,
            SpoonEntryRepository entryRepository, UserRepository userRepository, Clock clock) {
        this.kokedamaRepository = kokedamaRepository;
        this.itemRepository = itemRepository;
        this.entryRepository = entryRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    // accessories = 달 수 있는 액세서리와 지금 달았는지 여부
    public record Accessory(SpoonShopItem item, boolean attached) {
    }

    // flower 는 비어 있으면 원래 그림의 꽃. seedUsed/seedLeft 는 이번 달에 쓴/남은 랜덤 꽃씨
    public record View(String month, KokedamaStage stage, int waterUsed, int waterLeft, KokedamaColor color,
            List<KokedamaColor> ownedColors, int nutrientLeft, List<Accessory> accessories, KokedamaFlower flower,
            int seedUsed, int seedLeft) {
    }

    // 선반에 놓인 지난달 코케다마. 감상만 하므로 모습에 필요한 것만 담는다
    public record Shelved(String month, KokedamaStage stage, KokedamaColor color, List<SpoonShopItem> accessories,
            KokedamaFlower flower) {
    }

    // 지난달 코케다마들, 최근 달부터. 그달에 쓴 물건이 그대로 남아 있어서 따로 옮겨 담는 작업이 없다.
    // 처음 스푼을 받은 달부터 지난달까지 빠짐없이 놓고, 아무것도 쓰지 않은 달은 쉬는 모습(RESTING)으로 둔다.
    // 쓰지 않고 남긴 물건은 보이지 않는다
    @Transactional(readOnly = true)
    public List<Shelved> shelf(Long userId) {
        String first = entryRepository.firstMonth(userId);
        if (first == null) {
            return List.of();
        }
        return Stream.iterate(YearMonth.parse(thisMonth()).minusMonths(1), month -> month.minusMonths(1))
                .takeWhile(month -> !month.isBefore(YearMonth.parse(first)))
                .map(month -> shelved(userId, month.toString())).toList();
    }

    private Shelved shelved(Long userId, String month) {
        View past = view(userId, month);
        boolean rested = items(userId, month).stream().noneMatch(SpoonItem::isUsed);
        return new Shelved(month, rested ? KokedamaStage.RESTING : past.stage(), past.color(),
                past.accessories().stream().filter(Accessory::attached).map(Accessory::item).toList(),
                rested ? null : past.flower());
    }

    @Transactional(readOnly = true)
    public View view(Long userId) {
        return view(userId, thisMonth());
    }

    // 물을 한 번 준다. waterUsed 는 화면이 알고 있는 "지금까지 준 횟수"이다.
    // 서버의 횟수와 다르면 이미 처리한 요청이거나 낡은 화면이므로, 물을 쓰지 않고 지금 모습만 돌려준다
    @Transactional
    public View water(Long userId, int waterUsed) {
        lockUser(userId);
        String month = thisMonth();
        List<SpoonItem> items = items(userId, month);
        if (countUsed(items, SpoonShopItem.WATER) == waterUsed) {
            unused(items, SpoonShopItem.WATER, "물이 없어요. 상점에서 먼저 사 주세요.").use(LocalDateTime.now(clock));
        }
        return view(userId, month);
    }

    // 색을 바꾼다. 이미 얻은 색이면 그냥 바꾸고, 처음 쓰는 색이면 영양제를 하나 쓴다
    @Transactional
    public View changeColor(Long userId, KokedamaColor color) {
        lockUser(userId);
        String month = thisMonth();
        List<SpoonItem> items = items(userId, month);
        if (!ownedColors(items).contains(color)) {
            unused(items, SpoonShopItem.NUTRIENT, "영양제가 없어요. 상점에서 먼저 사 주세요.")
                    .useForColor(color, LocalDateTime.now(clock));
        }
        Kokedama kokedama = kokedamaRepository.findByUserIdAndMonthKey(userId, month)
                .orElseGet(() -> new Kokedama(userId, month));
        kokedama.changeColor(color);
        kokedamaRepository.save(kokedama);
        return view(userId, month);
    }

    // 랜덤 꽃씨를 하나 써서 머리의 꽃을 지금과 다른 꽃으로 무작위로 바꾼다.
    // seedUsed 는 화면이 알고 있는 "지금까지 쓴 꽃씨 수"이다. 물처럼, 다르면 이미 처리한 요청이므로 다시 쓰지 않는다
    @Transactional
    public View changeFlower(Long userId, int seedUsed) {
        lockUser(userId);
        String month = thisMonth();
        List<SpoonItem> items = items(userId, month);
        if (countUsed(items, SpoonShopItem.FLOWER_SEED) == seedUsed) {
            unused(items, SpoonShopItem.FLOWER_SEED, "꽃씨가 없어요. 상점에서 먼저 사 주세요.").use(LocalDateTime.now(clock));
            Kokedama kokedama = kokedamaRepository.findByUserIdAndMonthKey(userId, month)
                    .orElseGet(() -> new Kokedama(userId, month));
            List<KokedamaFlower> others = Arrays.stream(KokedamaFlower.values())
                    .filter(each -> each != kokedama.getFlower()).toList();
            kokedama.changeFlower(others.get(ThreadLocalRandom.current().nextInt(others.size())));
            kokedamaRepository.save(kokedama);
        }
        return view(userId, month);
    }

    // 액세서리를 달거나 뗀다. 떼면 보관함으로 돌아가고 이번 달 안에 다시 달 수 있다.
    // 안경·받침·화분처럼 하나만 두는 자리는 새것으로 바꾸고, 옆에 놓는 장식은 두 개가 차면 먼저 떼도록 알린다
    @Transactional
    public View attach(Long userId, SpoonShopItem accessory, boolean attached) {
        lockUser(userId);
        String month = thisMonth();
        List<SpoonItem> items = items(userId, month);
        SpoonItem item = items.stream().filter(each -> each.is(accessory)).findFirst()
                .orElseThrow(() -> new RuleException(HttpStatus.CONFLICT, "아직 사지 않은 액세서리예요."));
        if (item.isUsed() != attached) {
            if (attached) {
                makeRoom(items, accessory.slot());
                item.use(LocalDateTime.now(clock));
            } else {
                item.putBack();
            }
        }
        return view(userId, month);
    }

    private static void makeRoom(List<SpoonItem> items, SpoonShopItem.Slot slot) {
        List<SpoonItem> there = items.stream().filter(each -> each.isUsed() && each.slot() == slot).toList();
        if (there.size() < slot.room()) {
            return;
        }
        if (slot.room() > 1) {
            throw new RuleException(HttpStatus.CONFLICT, "옆에 놓는 장식은 두 개까지예요. 먼저 하나를 떼어 주세요.");
        }
        there.forEach(SpoonItem::putBack);
    }

    private View view(Long userId, String month) {
        List<SpoonItem> items = items(userId, month);
        int waterUsed = countUsed(items, SpoonShopItem.WATER);
        Kokedama kokedama = kokedamaRepository.findByUserIdAndMonthKey(userId, month).orElse(null);
        KokedamaColor color = kokedama == null ? KokedamaColor.GREEN : kokedama.getColor();
        List<Accessory> accessories = Arrays.stream(SpoonShopItem.values()).filter(SpoonShopItem::accessory)
                .flatMap(kind -> items.stream().filter(each -> each.is(kind)).limit(1)
                        .map(each -> new Accessory(kind, each.isUsed())))
                .toList();
        return new View(month, KokedamaStage.of(waterUsed), waterUsed, countUnused(items, SpoonShopItem.WATER), color,
                ownedColors(items), countUnused(items, SpoonShopItem.NUTRIENT), accessories,
                kokedama == null ? null : kokedama.getFlower(), countUsed(items, SpoonShopItem.FLOWER_SEED),
                countUnused(items, SpoonShopItem.FLOWER_SEED));
    }

    private static List<KokedamaColor> ownedColors(List<SpoonItem> items) {
        return Arrays.stream(KokedamaColor.values())
                .filter(color -> color == KokedamaColor.GREEN
                        || items.stream().anyMatch(each -> color.name().equals(each.getColor())))
                .toList();
    }

    private static SpoonItem unused(List<SpoonItem> items, SpoonShopItem kind, String whenNone) {
        return items.stream().filter(each -> each.is(kind) && !each.isUsed()).findFirst()
                .orElseThrow(() -> new RuleException(HttpStatus.CONFLICT, whenNone));
    }

    private static int countUsed(List<SpoonItem> items, SpoonShopItem kind) {
        return (int) items.stream().filter(each -> each.is(kind) && each.isUsed()).count();
    }

    private static int countUnused(List<SpoonItem> items, SpoonShopItem kind) {
        return (int) items.stream().filter(each -> each.is(kind) && !each.isUsed()).count();
    }

    private List<SpoonItem> items(Long userId, String month) {
        return itemRepository.findByUserIdAndMonthKeyOrderByIdAsc(userId, month);
    }

    private String thisMonth() {
        return SpoonPolicy.monthKey(LocalDate.now(clock));
    }

    private void lockUser(Long userId) {
        userRepository.findByIdForUpdate(userId).orElseThrow();
    }

}

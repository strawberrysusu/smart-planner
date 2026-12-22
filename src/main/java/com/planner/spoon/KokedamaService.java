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

// 물건을 쓰기 전에 회원 행을 잠가, 빠르게 두 번 눌러도 두 개가 줄지 않게 한다.
@Service
public class KokedamaService {

    private final KokedamaRepository kokedamaRepository;
    private final SpoonItemRepository itemRepository;
    private final SpoonEntryRepository entryRepository;
    private final UserRepository userRepository;
    private final Clock clock;
    private final SpoonService spoons;

    public KokedamaService(KokedamaRepository kokedamaRepository, SpoonItemRepository itemRepository,
            SpoonEntryRepository entryRepository, UserRepository userRepository, Clock clock, SpoonService spoons) {
        this.spoons = spoons;
        this.kokedamaRepository = kokedamaRepository;
        this.itemRepository = itemRepository;
        this.entryRepository = entryRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    public record Accessory(SpoonShopItem item, boolean attached) {
    }

    public record View(String month, KokedamaStage stage, int waterUsed, int waterLeft, KokedamaColor color,
            List<KokedamaColor> ownedColors, int nutrientLeft, List<Accessory> accessories, KokedamaFlower flower,
            int seedUsed, int seedLeft) {
    }

    public record Shelved(String month, KokedamaStage stage, KokedamaColor color, List<SpoonShopItem> accessories,
            KokedamaFlower flower) {
    }

    // 첫 스푼을 받은 달부터 지난달까지 빠짐없이 놓고, 아무것도 안 쓴 달은 RESTING이다.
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
        boolean rested = !entryRepository.hasActivity(userId, month) && items(userId, month).stream().noneMatch(SpoonItem::isUsed);
        return new Shelved(month, rested ? KokedamaStage.RESTING : past.stage(), past.color(),
                past.accessories().stream().filter(Accessory::attached).map(Accessory::item).toList(),
                rested ? null : past.flower());
    }

    @Transactional(readOnly = true)
    public View view(Long userId) {
        return view(userId, thisMonth());
    }

    // waterUsed(화면이 아는 횟수)가 서버와 다르면 처리한 요청이나 낡은 화면이므로 쓰지 않는다.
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

    // seedUsed도 waterUsed처럼 중복 요청을 막는다.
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
        LocalDate today = LocalDate.now(clock);
        LocalDate end = YearMonth.parse(month).plusMonths(1).atDay(1);
        // 다음 달 첫날의 즉시 지급 업적은 이전 달의 모습에 반영하지 않는다.
        Balance growth = end.isAfter(today) ? spoons.growth(userId, today)
                : Balance.through(entryRepository.history(userId, end.atStartOfDay()), end);
        // 개편 이전에 진열한 모습은 당시 물 주기 횟수로 복원한다.
        KokedamaStage stage = !end.isAfter(today) && growth.sprouts() == 0
                ? (waterUsed >= 6 ? KokedamaStage.LATE : waterUsed >= 3 ? KokedamaStage.MIDDLE : KokedamaStage.EARLY)
                : KokedamaStage.of(growth.sprouts());
        return new View(month, stage, waterUsed, countUnused(items, SpoonShopItem.WATER), color,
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

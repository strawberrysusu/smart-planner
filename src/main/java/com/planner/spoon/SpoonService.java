package com.planner.spoon;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.calendar.ScheduleRepository;
import com.planner.common.RuleException;
import com.planner.team.TeamMemberRepository;
import com.planner.user.UserRepository;

// 지급·차감 전에 회원 행을 잠가, 동시 요청이 한도나 잔액을 넘지 못하게 한다.
@Service
public class SpoonService {

    private final SpoonEntryRepository entryRepository;
    private final UserRepository userRepository;
    private final ScheduleRepository schedules;
    private final TeamMemberRepository members;
    private final Clock clock;
    private final boolean unlimited;

    public SpoonService(SpoonEntryRepository entryRepository, UserRepository userRepository, ScheduleRepository schedules,
            TeamMemberRepository members, Clock clock,
            @Value("${planner.spoons.unlimited:false}") boolean unlimited) {
        this.entryRepository = entryRepository;
        this.userRepository = userRepository;
        this.schedules = schedules;
        this.members = members;
        this.clock = clock;
        this.unlimited = unlimited;
    }

    private long legacyBalance(Long userId, LocalDate today) {
        return Math.max(0, entryRepository.legacyBalance(userId, SpoonPolicy.monthKey(today)));
    }

    private void start(Long userId, LocalDateTime now) {
        boolean existing = hasEntry(userId, "balance:start");
        if (!existing) {
            int opening = Math.toIntExact(legacyBalance(userId, now.toLocalDate()));
            entryRepository.save(new SpoonEntry(userId, "START", opening, opening, "balance:start", now));
            if (schedules.existsByUserId(userId)) mark(userId, First.EVENT, now);
            if (members.findByUserId(userId).isPresent()) mark(userId, First.TEAM, now);
        }
        if (!hasEntry(userId, "balance:v2")) {
            int carried = existing ? growth(userId, now.toLocalDate()).achievementSprouts() : 0;
            entryRepository.save(new SpoonEntry(userId, "GAUGE", 0, carried, "balance:v2", now));
        }
    }

    @Transactional
    public void checkIn(Long userId) {
        lockUser(userId);
        LocalDateTime now = LocalDateTime.now(clock);
        start(userId, now);
        String key = "checkin:" + now.toLocalDate();
        if (!hasEntry(userId, key)) {
            entryRepository.save(new SpoonEntry(userId, "CHECKIN", 0, 0, key, now));
        }
    }

    public enum First { EVENT, TEAM }

    // 활동 로그는 보관 기간 뒤에 지워지므로 업적은 별도로 남긴다.
    @Transactional
    public void recordFirst(Long userId, First first) {
        lockUser(userId);
        LocalDateTime now = LocalDateTime.now(clock);
        start(userId, now);
        mark(userId, first, now);
    }

    private void mark(Long userId, First first, LocalDateTime now) {
        String key = "first:" + first.name();
        if (!hasEntry(userId, key)) {
            entryRepository.save(new SpoonEntry(userId, first.name(), 0, 0, key, now));
        }
    }

    public record Status(long balance, Balance growth, boolean hasWeeklySetback, boolean unlimited, boolean enrolled, boolean marketUnlocked) {
    }

    @Transactional
    public Status begin(Long userId) {
        lockUser(userId);
        start(userId, LocalDateTime.now(clock));
        return status(userId);
    }

    @Transactional
    public Status target(Long userId, String mode, String when) {
        Balance.Pace pace = java.util.Arrays.stream(Balance.Pace.values())
                .filter(option -> option.name().equals(mode)).findFirst().orElse(null);
        if (pace == null || !("TOMORROW".equals(when) || "NEXT_WEEK".equals(when))) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "계획을 선택해 주세요.");
        }
        lockUser(userId);
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        start(userId, now);
        Balance growth = growth(userId, today);
        if (growth.pendingTarget() != null) {
            throw new RuleException(HttpStatus.CONFLICT, "목표 변경이 잠겨 있어요.");
        }
        if (pace.points != growth.target()) {
            String kind = "NEXT_WEEK".equals(when) ? "WEEKPACE" : "PACE";
            entryRepository.save(new SpoonEntry(userId, kind, 0, pace.points, "pace:" + today, now));
        }
        return status(userId);
    }

    Balance growth(Long userId, LocalDate today) {
        return Balance.through(entryRepository.history(userId, today.plusDays(1).atStartOfDay()), today);
    }

    @Transactional(readOnly = true)
    public Status status(Long userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        LocalDate monday = SpoonPolicy.weekStart(today);
        Balance growth = growth(userId, today);
        Long wallet = entryRepository.wallet(userId);
        long balance = wallet == null ? legacyBalance(userId, today) : wallet + growth.milestoneDew();
        return new Status(unlimited ? Long.MAX_VALUE : balance, growth,
                schedules.countWeeklySetbacks(userId, monday, monday.plusWeeks(1), today, now.toLocalTime()) > 0, unlimited, hasEntry(userId, "balance:v2"),
                unlimited || balance > 0 || growth.milestoneDew() > 0 || growth.openingDew());
    }

    @Transactional(readOnly = true)
    public boolean hasEntry(Long userId, String sourceKey) {
        return entryRepository.findByUserIdAndSourceKey(userId, sourceKey).isPresent();
    }

    @Transactional
    public int recordActivity(Long userId, int points, String sourceKey) {
        requirePositive(points);
        lockUser(userId);
        if (hasEntry(userId, sourceKey)) return 0;
        LocalDateTime now = LocalDateTime.now(clock);
        start(userId, now);
        entryRepository.save(new SpoonEntry(userId, "ACTIVITY", 0, points, sourceKey, now));
        return points;
    }

    // 같은 sourceKey는 다시 빼지 않고 처음 기록을 돌려준다.
    @Transactional
    public SpoonEntry spend(Long userId, int price, String sourceKey) {
        requirePositive(price);
        lockUser(userId);
        SpoonEntry earlier = earlier(userId, sourceKey, price);
        if (earlier != null) {
            return earlier;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        start(userId, now);
        long balance = entryRepository.wallet(userId) + growth(userId, now.toLocalDate()).milestoneDew();
        if (!unlimited && balance < price) {
            throw new RuleException(HttpStatus.CONFLICT, "이슬이 " + (price - balance) + "개 모자라요.");
        }
        return entryRepository.save(SpoonEntry.spent(userId, price, sourceKey, now));
    }

    // 쓸 때는 가격까지 같아야 같은 요청이다(아니면 같은 번호로 다른 물건을 공짜로 산다).
    private SpoonEntry earlier(Long userId, String sourceKey, int price) {
        if (sourceKey == null || sourceKey.isBlank() || sourceKey.length() > SpoonEntry.SOURCE_KEY_MAX) {
            throw new IllegalArgumentException("스푼 기록의 sourceKey 가 올바르지 않습니다.");
        }
        SpoonEntry found = entryRepository.findByUserIdAndSourceKey(userId, sourceKey).orElse(null);
        if (found != null && (!found.getKind().equals(SpoonEntry.PURCHASE)
                || found.getRequestedAmount() != price)) {
            throw new IllegalStateException("이미 다른 스푼 기록에 쓴 sourceKey 입니다.");
        }
        return found;
    }

    private static void requirePositive(int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("스푼은 1개 이상이어야 합니다.");
        }
    }

    private void lockUser(Long userId) {
        userRepository.findByIdForUpdate(userId).orElseThrow();
    }

}

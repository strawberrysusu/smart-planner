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
import com.planner.user.UserRepository;

// 지급·차감 전에 회원 행을 잠가, 동시 요청이 한도나 잔액을 넘지 못하게 한다.
@Service
public class SpoonService {

    private final SpoonEntryRepository entryRepository;
    private final UserRepository userRepository;
    private final ScheduleRepository schedules;
    private final Clock clock;
    // 기록 없이 잔액에만 더해 받는 한도에 세지 않는다.
    private final int startingSpoons;
    // 예: 2026-12. 비우면 매달 준다.
    private final String startingMonth;
    // 테스트용 상점 확인을 위해 잔액 부족으로 구매하지 못하지 않는다.
    private final boolean unlimited;

    public SpoonService(SpoonEntryRepository entryRepository, UserRepository userRepository, ScheduleRepository schedules, Clock clock,
            @Value("${planner.spoons.starting:50}") int startingSpoons,
            @Value("${planner.spoons.starting-month:}") String startingMonth,
            @Value("${planner.spoons.unlimited:false}") boolean unlimited) {
        this.entryRepository = entryRepository;
        this.userRepository = userRepository;
        this.schedules = schedules;
        this.clock = clock;
        this.startingSpoons = startingSpoons;
        this.startingMonth = startingMonth.strip();
        this.unlimited = unlimited;
    }

    private long balance(Long userId, String month) {
        int starting = startingMonth.isEmpty() || startingMonth.equals(month) ? startingSpoons : 0;
        return starting + entryRepository.balance(userId, month);
    }

    public record Status(long balance, long earnedThisWeek, int weeklyLimit, long earnedThisMonth, int monthlyLimit,
            boolean hasWeeklySetback, boolean unlimited) {
    }

    @Transactional(readOnly = true)
    public Status status(Long userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        LocalDate monday = SpoonPolicy.weekStart(today);
        String month = SpoonPolicy.monthKey(today);
        return new Status(unlimited ? Long.MAX_VALUE : balance(userId, month),
                entryRepository.earnedInWeek(userId, monday), SpoonPolicy.WEEKLY_LIMIT,
                entryRepository.earnedInMonth(userId, month), SpoonPolicy.MONTHLY_LIMIT,
                schedules.countWeeklySetbacks(userId, monday, monday.plusWeeks(1), today, now.toLocalTime()) > 0, unlimited);
    }

    @Transactional(readOnly = true)
    public boolean hasEntry(Long userId, String sourceKey) {
        return entryRepository.findByUserIdAndSourceKey(userId, sourceKey).isPresent();
    }

    // 같은 sourceKey는 새로 주지 않고 처음 기록을 돌려준다.
    @Transactional
    public SpoonEntry earn(Long userId, int reward, String sourceKey) {
        requirePositive(reward);
        lockUser(userId);
        SpoonEntry earlier = earlier(userId, sourceKey, SpoonEntry.EARN, reward);
        if (earlier != null) {
            return earlier;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        int granted = SpoonPolicy.grant(reward,
                entryRepository.earnedInWeek(userId, SpoonPolicy.weekStart(today)),
                entryRepository.earnedInMonth(userId, SpoonPolicy.monthKey(today)));
        return entryRepository.save(SpoonEntry.earned(userId, granted, reward, sourceKey, now));
    }

    // 같은 sourceKey는 다시 빼지 않고 처음 기록을 돌려준다.
    @Transactional
    public SpoonEntry spend(Long userId, int price, String sourceKey) {
        requirePositive(price);
        lockUser(userId);
        SpoonEntry earlier = earlier(userId, sourceKey, SpoonEntry.SPEND, price);
        if (earlier != null) {
            return earlier;
        }
        LocalDateTime now = LocalDateTime.now(clock);
        long balance = balance(userId, SpoonPolicy.monthKey(now.toLocalDate()));
        if (!unlimited && balance < price) {
            throw new RuleException(HttpStatus.CONFLICT, "이슬이 " + (price - balance) + "개 모자라요.");
        }
        return entryRepository.save(SpoonEntry.spent(userId, price, sourceKey, now));
    }

    // 쓸 때는 가격까지 같아야 같은 요청이다(아니면 같은 번호로 다른 물건을 공짜로 산다).
    // 받을 때는 보상 값이 달라도 처음 기록을 유지한다.
    private SpoonEntry earlier(Long userId, String sourceKey, String kind, int amount) {
        if (sourceKey == null || sourceKey.isBlank() || sourceKey.length() > SpoonEntry.SOURCE_KEY_MAX) {
            throw new IllegalArgumentException("스푼 기록의 sourceKey 가 올바르지 않습니다.");
        }
        SpoonEntry found = entryRepository.findByUserIdAndSourceKey(userId, sourceKey).orElse(null);
        if (found != null && (!found.getKind().equals(kind)
                || (kind.equals(SpoonEntry.SPEND) && found.getRequestedAmount() != amount))) {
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

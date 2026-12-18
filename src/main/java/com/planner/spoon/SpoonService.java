package com.planner.spoon;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.common.RuleException;
import com.planner.user.UserRepository;

// 스푼을 주고, 빼고, 지금 상태를 알려 주는 곳.
// 주고 빼기 전에 회원 줄을 잠근다. 동시에 눌러도 한도를 넘겨 받거나 잔액보다 많이 쓰지 못한다.
@Service
public class SpoonService {

    private final SpoonEntryRepository entryRepository;
    private final UserRepository userRepository;
    private final Clock clock;
    // 처음부터 가지고 시작하는 스푼. 기록으로 남기지 않고 잔액에만 더해서, 받는 한도에는 세지 않는다
    private final int startingSpoons;
    // 기본 스푼을 주는 달(예: 2026-12). 비워 두면 매달 준다
    private final String startingMonth;

    public SpoonService(SpoonEntryRepository entryRepository, UserRepository userRepository, Clock clock,
            @Value("${planner.spoons.starting:50}") int startingSpoons,
            @Value("${planner.spoons.starting-month:}") String startingMonth) {
        this.entryRepository = entryRepository;
        this.userRepository = userRepository;
        this.clock = clock;
        this.startingSpoons = startingSpoons;
        this.startingMonth = startingMonth.strip();
    }

    // 이번 달 잔액. 처음 가진 스푼에 받은 것과 쓴 것을 더한다
    private long balance(Long userId, String month) {
        int starting = startingMonth.isEmpty() || startingMonth.equals(month) ? startingSpoons : 0;
        return starting + entryRepository.balance(userId, month);
    }

    // 지금 잔액과, 이번 주와 이번 달에 받은 합계
    public record Status(long balance, long earnedThisWeek, int weeklyLimit, long earnedThisMonth, int monthlyLimit) {
    }

    @Transactional(readOnly = true)
    public Status status(Long userId) {
        LocalDate today = LocalDate.now(clock);
        String month = SpoonPolicy.monthKey(today);
        return new Status(balance(userId, month),
                entryRepository.earnedInWeek(userId, SpoonPolicy.weekStart(today)), SpoonPolicy.WEEKLY_LIMIT,
                entryRepository.earnedInMonth(userId, month), SpoonPolicy.MONTHLY_LIMIT);
    }

    // 이미 이 일로 준 적이 있는지. 완료를 취소했다가 다시 완료한 일정을 알아보는 데 쓴다
    @Transactional(readOnly = true)
    public boolean hasEntry(Long userId, String sourceKey) {
        return entryRepository.findByUserIdAndSourceKey(userId, sourceKey).isPresent();
    }

    // 스푼을 준다. 한도가 모자라면 남은 만큼만 주고, 한도가 찼으면 0으로 적는다.
    // 같은 sourceKey 로 다시 부르면 새로 주지 않고 처음 기록을 돌려준다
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

    // 스푼을 쓴다. 이번 달 잔액이 모자라면 아무것도 빼지 않고 막는다.
    // 같은 sourceKey 로 다시 부르면 또 빼지 않고 처음 기록을 돌려준다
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
        if (balance < price) {
            throw new RuleException(HttpStatus.CONFLICT, "이슬이 " + (price - balance) + "개 모자라요.");
        }
        return entryRepository.save(SpoonEntry.spent(userId, price, sourceKey, now));
    }

    // 쓸 때는 가격까지 같아야 같은 요청이다. 다른 물건을 같은 번호로 사면 공짜가 되기 때문이다.
    // 받을 때는 처음 준 기록이 그대로 유지되므로 보상 값이 달라도 처음 기록을 돌려준다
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

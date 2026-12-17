package com.planner.activity;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.activity.ActivityResponses.ActivityItem;
import com.planner.activity.ActivityResponses.ActivityPage;
import com.planner.common.RuleException;

@Service
public class ActivityService {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;

    private final ActivityRepository activityRepository;
    private final Clock clock;

    public ActivityService(ActivityRepository activityRepository, Clock clock) {
        this.activityRepository = activityRepository;
        this.clock = clock;
    }

    // 변경을 만든 트랜잭션 안에서 기록된다. 실패한 요청은 남지 않는다.
    @Transactional
    public void record(Long userId, ActivityCategory category, ActivityAction action, Object entityId, String summary) {
        String key = entityId == null ? null : entityId.toString();
        if (key != null && key.length() > ActivityLog.ENTITY_ID_MAX) {
            key = key.substring(0, ActivityLog.ENTITY_ID_MAX);
        }
        String text = summary == null ? "" : summary.strip();
        if (text.codePointCount(0, text.length()) > ActivityLog.SUMMARY_MAX) {
            text = text.substring(0, text.offsetByCodePoints(0, ActivityLog.SUMMARY_MAX - 1)) + "…";
        }
        activityRepository.save(new ActivityLog(userId, category, action, key, text, LocalDateTime.now(clock)));
    }

    @Transactional(readOnly = true)
    public ActivityPage feed(Long userId, Long before, Integer limit, String category) {
        if (before != null && before <= 0) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "목록 위치가 올바르지 않아요.");
        }
        int size = limit == null ? DEFAULT_LIMIT : limit;
        if (size < 1 || size > MAX_LIMIT) {
            throw new RuleException(HttpStatus.BAD_REQUEST,
                    "한 번에 " + 1 + "~" + MAX_LIMIT + "개의 활동만 불러올 수 있어요.");
        }
        ActivityCategory filter = categoryOf(category);
        var page = PageRequest.of(0, size + 1);
        List<ActivityLog> rows;
        if (filter == null) {
            rows = before == null ? activityRepository.findByUserIdOrderByIdDesc(userId, page)
                    : activityRepository.findByUserIdAndIdLessThanOrderByIdDesc(userId, before, page);
        } else {
            rows = before == null ? activityRepository.findByUserIdAndCategoryOrderByIdDesc(userId, filter, page)
                    : activityRepository.findByUserIdAndCategoryAndIdLessThanOrderByIdDesc(userId, filter, before, page);
        }
        boolean hasMore = rows.size() > size;
        List<ActivityItem> items = new ArrayList<>();
        for (ActivityLog log : rows.stream().limit(size).toList()) {
            items.add(ActivityItem.from(log));
        }
        Long nextBefore = hasMore && !items.isEmpty() ? items.get(items.size() - 1).id() : null;
        return new ActivityPage(items, hasMore, nextBefore);
    }

    private static ActivityCategory categoryOf(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ActivityCategory.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "활동 종류는 SCHEDULE, TASK, TEAM 중 하나여야 합니다.");
        }
    }

}

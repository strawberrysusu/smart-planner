package com.planner.activity;

import java.util.List;

public final class ActivityResponses {

    private ActivityResponses() {
    }

    public record ActivityItem(Long id, String category, String action, String entityId, String summary,
            String createdAt) {

        public static ActivityItem from(ActivityLog log) {
            return new ActivityItem(log.getId(), log.getCategory().name(), log.getAction().name(), log.getEntityId(),
                    log.getSummary(), log.getCreatedAt().toString());
        }
    }

    public record ActivityPage(List<ActivityItem> items, boolean hasMore, Long nextBefore) {
    }

}

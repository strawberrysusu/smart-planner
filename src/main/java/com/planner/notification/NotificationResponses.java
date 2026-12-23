package com.planner.notification;

import java.time.format.DateTimeFormatter;
import java.util.List;

public final class NotificationResponses {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private NotificationResponses() {
    }

    public record NotificationListResponse(long unreadCount, List<NotificationItem> items, boolean hasMore) {
    }

    public record NotificationHistoryResponse(List<NotificationItem> items, boolean hasMore, Long nextBefore) {
    }

    public record NotificationItem(Long id, String message, String createdAt, boolean read,
            java.time.LocalDate summaryDate, List<DailySummaryService.Entry> entries) {

        public static NotificationItem from(Notification notification, List<DailySummaryService.Entry> entries) {
            return new NotificationItem(notification.getId(), notification.getMessage(),
                    notification.getCreatedAt().format(TIME), notification.getReadAt() != null,
                    notification.getSummaryDate(), entries);
        }
    }

    public record ReadRequest(List<Long> ids) {
    }

}

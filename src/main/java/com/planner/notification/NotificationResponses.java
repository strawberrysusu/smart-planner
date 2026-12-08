package com.planner.notification;

import java.time.format.DateTimeFormatter;
import java.util.List;

// 알림 화면과 주고받는 값의 모양을 모아 둔 곳
public final class NotificationResponses {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private NotificationResponses() {
    }

    // 내 알림 목록: 안 읽은 수와 최근 알림들
    public record NotificationListResponse(long unreadCount, List<NotificationItem> items) {
    }

    // 알림 하나. createdAt = "2026-12-09 13:50", read = 읽었는지
    public record NotificationItem(Long id, String message, String createdAt, boolean read) {

        public static NotificationItem from(Notification notification) {
            return new NotificationItem(notification.getId(), notification.getMessage(),
                    notification.getCreatedAt().format(TIME), notification.getReadAt() != null);
        }
    }

    // 읽음 처리할 때 화면이 보내는 값. upToId = 화면이 받아 간 알림 중 가장 큰 번호 (없으면 전부)
    public record ReadRequest(Long upToId) {
    }

}

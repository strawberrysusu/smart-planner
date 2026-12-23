package com.planner.notification;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.notification.NotificationResponses.NotificationHistoryResponse;
import com.planner.notification.NotificationResponses.NotificationItem;
import com.planner.notification.NotificationResponses.NotificationListResponse;
import com.planner.notification.NotificationResponses.ReadRequest;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private static final int LIST_SIZE = 30;
    private static final int LIST_MAX = 100;
    private static final int READ_MAX = 100;

    private final NotificationRepository notificationRepository;
    private final Clock clock;
    private final DailySummaryService summaries;

    public NotificationController(NotificationRepository notificationRepository, Clock clock, DailySummaryService summaries) {
        this.notificationRepository = notificationRepository;
        this.clock = clock;
        this.summaries = summaries;
    }

    @GetMapping("/summary")
    public DailySummaryService.Preferences summary(HttpServletRequest request) {
        return summaries.preferences(LoginSession.getUserId(request));
    }

    @PostMapping("/summary")
    public ResponseEntity<?> summary(@RequestBody DailySummaryService.Preferences value, HttpServletRequest request) {
        if (value == null || !value.valid()) return badRequest("요약 알림 시간을 확인해 주세요.");
        return ResponseEntity.ok(summaries.update(LoginSession.getUserId(request), value));
    }

    // 배경 조회가 보지 않은 알림까지 읽음 처리하지 않도록 실제 표시한 번호만 POST로 받는다.
    @GetMapping
    public ResponseEntity<?> list(@RequestParam(required = false) Integer limit, HttpServletRequest httpRequest) {
        int size = limit == null ? LIST_SIZE : limit;
        if (size < 1 || size > LIST_MAX) {
            return badRequest("알림은 한 번에 1~" + LIST_MAX + "개까지 불러올 수 있어요.");
        }
        return ResponseEntity.ok(listOf(LoginSession.getUserId(httpRequest), size));
    }

    // 오래된 알림 기록은 번호(before) 커서로 읽어 중간에 읽음 처리되어도 다음 쪽이 겹치지 않는다.
    @GetMapping("/history")
    public ResponseEntity<?> history(@RequestParam(required = false) Long before,
            @RequestParam(required = false) Integer limit, HttpServletRequest httpRequest) {
        if (before != null && before <= 0) {
            return badRequest("목록 위치가 올바르지 않아요.");
        }
        int size = limit == null ? LIST_SIZE : limit;
        if (size < 1 || size > LIST_MAX) {
            return badRequest("알림은 한 번에 1~" + LIST_MAX + "개까지 불러올 수 있어요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        Long cursor = before == null ? Long.MAX_VALUE : before;
        List<Notification> rows = notificationRepository.findHistory(userId, cursor, PageRequest.of(0, size + 1));
        boolean hasMore = rows.size() > size;
        List<NotificationItem> items = new ArrayList<>();
        for (Notification notification : rows.stream().limit(size).toList()) {
            items.add(NotificationItem.from(notification, summaries.entries(notification)));
        }
        Long nextBefore = hasMore && !items.isEmpty() ? items.get(items.size() - 1).id() : null;
        return ResponseEntity.ok(new NotificationHistoryResponse(items, hasMore, nextBefore));
    }

    private static ResponseEntity<MessageResponse> badRequest(String message) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse(message));
    }

    @PostMapping("/read")
    public ResponseEntity<?> read(@RequestBody(required = false) ReadRequest request,
            HttpServletRequest httpRequest) {
        if (request == null || request.ids() == null || request.ids().isEmpty() || request.ids().size() > READ_MAX
                || request.ids().contains(null)) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new MessageResponse("읽음으로 바꿀 알림을 다시 골라 주세요."));
        }
        Long userId = LoginSession.getUserId(httpRequest);
        notificationRepository.markRead(userId, request.ids(), LocalDateTime.now(clock));
        return ResponseEntity.ok(listOf(userId, LIST_SIZE));
    }

    private NotificationListResponse listOf(Long userId, int size) {
        var today = java.time.LocalDate.now(clock);
        List<Notification> rows = notificationRepository.findForBell(userId, today, PageRequest.of(0, size + 1));
        boolean hasMore = rows.size() > size;
        List<NotificationItem> items = new ArrayList<>();
        for (Notification notification : rows.stream().limit(size).toList()) {
            items.add(NotificationItem.from(notification, summaries.entries(notification)));
        }
        return new NotificationListResponse(notificationRepository.unreadForBell(userId, today), items,
                hasMore);
    }

}

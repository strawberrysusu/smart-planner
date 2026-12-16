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
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.notification.NotificationResponses.NotificationItem;
import com.planner.notification.NotificationResponses.NotificationListResponse;
import com.planner.notification.NotificationResponses.ReadRequest;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private static final int LIST_SIZE = 30;
    private static final int READ_MAX = 100;

    private final NotificationRepository notificationRepository;
    private final Clock clock;

    public NotificationController(NotificationRepository notificationRepository, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.clock = clock;
    }

    // 배경 조회가 보지 않은 알림까지 읽음 처리하지 않도록 실제 표시한 번호만 POST로 받는다.
    @GetMapping
    public NotificationListResponse list(HttpServletRequest httpRequest) {
        return listOf(LoginSession.getUserId(httpRequest));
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
        return ResponseEntity.ok(listOf(userId));
    }

    private NotificationListResponse listOf(Long userId) {
        List<NotificationItem> items = new ArrayList<>();
        for (Notification notification : notificationRepository.findForBell(userId, PageRequest.of(0, LIST_SIZE))) {
            items.add(NotificationItem.from(notification));
        }
        return new NotificationListResponse(notificationRepository.countByUserIdAndReadAtIsNull(userId), items);
    }

}

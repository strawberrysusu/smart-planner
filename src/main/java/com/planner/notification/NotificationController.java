package com.planner.notification;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.notification.NotificationResponses.NotificationItem;
import com.planner.notification.NotificationResponses.NotificationListResponse;
import com.planner.notification.NotificationResponses.ReadRequest;

import jakarta.servlet.http.HttpServletRequest;

// 종 버튼의 알림 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
// 회원 번호는 세션에서 꺼내고, 그 회원의 알림만 읽고 고친다. 그래서 남의 알림은 볼 수도, 읽음으로 바꿀 수도 없다
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationRepository notificationRepository;
    private final Clock clock;

    public NotificationController(NotificationRepository notificationRepository, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.clock = clock;
    }

    // 내 알림 최근 30개와 안 읽은 수. 화면이 1분마다 부른다
    @GetMapping
    public NotificationListResponse list(HttpServletRequest httpRequest) {
        return listOf(LoginSession.getUserId(httpRequest));
    }

    // 내 알림을 읽음으로 바꾼다 (종 버튼으로 목록을 열면 화면이 부른다). 바뀐 뒤의 목록을 돌려준다
    @PostMapping("/read-all")
    public NotificationListResponse readAll(@RequestBody(required = false) ReadRequest request,
            HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        Long upToId = request == null || request.upToId() == null ? Long.MAX_VALUE : request.upToId();
        notificationRepository.markRead(userId, upToId, LocalDateTime.now(clock));
        return listOf(userId);
    }

    private NotificationListResponse listOf(Long userId) {
        List<NotificationItem> items = new ArrayList<>();
        for (Notification notification : notificationRepository.findTop30ByUserIdOrderByIdDesc(userId)) {
            items.add(NotificationItem.from(notification));
        }
        return new NotificationListResponse(notificationRepository.countByUserIdAndReadAtIsNull(userId), items);
    }

}

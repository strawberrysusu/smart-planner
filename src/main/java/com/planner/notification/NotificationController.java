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

// 종 버튼의 알림 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
// 회원 번호는 세션에서 꺼내고, 그 회원의 알림만 읽고 고친다. 그래서 남의 알림은 볼 수도, 읽음으로 바꿀 수도 없다
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    // 목록에 보여 주는 알림 수
    private static final int LIST_SIZE = 30;
    // 한 번에 읽음으로 바꿀 수 있는 알림 수 (화면은 목록에 보여 준 것만 보내므로 30개를 넘지 않는다)
    private static final int READ_MAX = 100;

    private final NotificationRepository notificationRepository;
    private final Clock clock;

    public NotificationController(NotificationRepository notificationRepository, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.clock = clock;
    }

    // 내 알림 30개(안 읽은 것 먼저)와 안 읽은 수. 화면이 1분마다 부른다
    @GetMapping
    public NotificationListResponse list(HttpServletRequest httpRequest) {
        return listOf(LoginSession.getUserId(httpRequest));
    }

    // 화면이 보여 준 알림을 읽음으로 바꾼다 (종 버튼으로 목록을 열면 화면이 부른다). 바뀐 뒤의 목록을 돌려준다.
    // 예: POST /api/notifications/read {"ids":[12,11,9]}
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

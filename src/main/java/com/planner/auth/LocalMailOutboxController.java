package com.planner.auth;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.notification.ReminderMailer;

import jakarta.servlet.http.HttpServletRequest;

@RestController
@Profile("!prod")
@ConditionalOnProperty(name = "planner.mail.outbox.enabled", havingValue = "true")
@RequestMapping("/api/auth/mail-outbox")
public class LocalMailOutboxController {
    private final ReminderMailer mailer;

    public LocalMailOutboxController(ReminderMailer mailer) {
        this.mailer = mailer;
    }

    // 배포 jar에서 이 컨트롤러를 빼면 인증번호를 보관할 발송함도 생기지 않는다.
    @Bean
    static ReminderMailer.LocalOutbox localMailOutbox() {
        return new ReminderMailer.LocalOutbox();
    }

    record OutboxResponse(boolean enabled, List<ReminderMailer.OutboxMail> messages) {}

    @GetMapping
    public ResponseEntity<OutboxResponse> list(HttpServletRequest request) {
        String peer = request.getRemoteAddr();
        boolean loopback = "127.0.0.1".equals(peer) || "::1".equals(peer) || "0:0:0:0:0:0:0:1".equals(peer);
        if (!loopback || request.getHeader("Forwarded") != null || request.getHeader("X-Forwarded-For") != null
                || !mailer.outboxEnabled()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new OutboxResponse(true, mailer.outboxMessages()));
    }
}

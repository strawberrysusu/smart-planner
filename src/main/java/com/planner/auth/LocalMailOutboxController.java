package com.planner.auth;

import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.notification.ReminderMailer;

@RestController
@RequestMapping("/api/auth/mail-outbox")
public class LocalMailOutboxController {
    private final ReminderMailer mailer;

    public LocalMailOutboxController(ReminderMailer mailer) {
        this.mailer = mailer;
    }

    record OutboxResponse(boolean enabled, List<ReminderMailer.OutboxMail> messages) {}

    @GetMapping
    public ResponseEntity<OutboxResponse> list() {
        if (!mailer.outboxEnabled()) return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new OutboxResponse(true, mailer.outboxMessages()));
    }
}

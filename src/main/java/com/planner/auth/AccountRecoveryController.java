package com.planner.auth;

import java.time.Clock;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.planner.account.AccountDeletionService;
import com.planner.common.RuleException;
import com.planner.user.User;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

@RestController
class AccountRecoveryController {
    private final AccountDeletionService deletions;
    private final PersistentLoginService devices;
    private final Clock clock;

    AccountRecoveryController(AccountDeletionService deletions, PersistentLoginService devices, Clock clock) {
        this.deletions = deletions;
        this.devices = devices;
        this.clock = clock;
    }

    record Confirmation(String recoveryTicket) {
        @Override public String toString() { return "RecoveryConfirmation [redacted]"; }
    }

    @PostMapping("/api/auth/recover")
    ResponseEntity<?> recover(@RequestBody(required = false) Confirmation body, HttpServletRequest request,
            HttpServletResponse response) {
        HttpSession session = request.getSession(false);
        if (session == null || body == null) return expired();
        synchronized (session) {
            if (!RecoveryTicket.canRecover(request, devices)) return RecoveryTicket.accountChanged();
            RecoveryTicket ticket = RecoveryTicket.take(session, body.recoveryTicket(), clock);
            if (ticket == null) return expired();
            User user = deletions.restore(ticket.userId(), ticket.version());
            SessionIssuer.start(user, ticket.rememberMe(), request, response, devices, clock);
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(UserResponse.from(user));
        }
    }

    private ResponseEntity<CodeMessageResponse> expired() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(new CodeMessageResponse(
                "계정 복구 확인이 만료되었어요. 다시 로그인해 주세요.", "ACCOUNT_RECOVERY_EXPIRED"));
    }

    @ExceptionHandler(RuleException.class)
    ResponseEntity<CodeMessageResponse> denied(RuleException error) {
        return ResponseEntity.status(error.getStatus()).body(new CodeMessageResponse(error.getMessage(), error.getCode()));
    }
}

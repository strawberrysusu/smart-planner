package com.planner.auth;

import java.time.Duration;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@RestController
public class DeviceSessionController {
    private final AuthService auth;
    private final PersistentLoginService devices;
    private final long minutes;

    public DeviceSessionController(AuthService auth, PersistentLoginService devices,
            @Value("${server.servlet.session.timeout:30m}") Duration timeout) {
        this.auth = auth;
        this.devices = devices;
        this.minutes = Math.max(1, timeout.toMinutes());
    }

    public record Status(boolean enabled, long minutes) {}
    public record Change(Boolean enabled) {}

    @PostMapping("/api/settings/logout-all")
    public ResponseEntity<Void> logoutAll(HttpServletRequest request, HttpServletResponse response) {
        var actor = LoginSession.principal(request);
        if (!auth.logoutAll(actor.userId(), actor.version())) return ResponseEntity.status(401).build();
        LoginSession.end(actor.session());
        devices.writeCookie(request, response, null);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/auth/auto-logout")
    public ResponseEntity<Status> read(HttpServletRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Status(LoginSession.principal(request).deviceHash() == null, minutes));
    }

    @PostMapping("/api/settings/auto-logout")
    public ResponseEntity<Status> change(@RequestBody Change change, HttpServletRequest request,
            HttpServletResponse response) {
        if (change.enabled() == null) return ResponseEntity.badRequest().build();
        var actor = LoginSession.principal(request);
        var session = actor.session();
        if (session == null) return ResponseEntity.status(401).build();
        synchronized (session) {
            var user = auth.findUser(actor.userId());
            if (user == null || user.isDeletionPending() || user.getSessionVersion() != actor.version()
                    || !actor.userId().equals(session.getAttribute(LoginSession.USER_ID))
                    || !Objects.equals(actor.deviceHash(), session.getAttribute(LoginSession.DEVICE_HASH))) {
                return ResponseEntity.status(409).build();
            }
            if (change.enabled() != (actor.deviceHash() == null)) {
                var token = devices.replace(user, !change.enabled(), actor.deviceHash(),
                        PersistentLoginService.hash(PersistentLoginService.presented(request)));
                session.setAttribute(LoginSession.DEVICE_HASH, PersistentLoginService.hash(token));
                devices.writeCookie(request, response, token);
            }
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Status(change.enabled(), minutes));
        }
    }
}

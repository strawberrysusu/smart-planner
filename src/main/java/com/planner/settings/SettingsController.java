package com.planner.settings;

import java.time.Clock;
import java.time.Duration;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.PersistentLoginService;
import com.planner.auth.MessageResponse;
import com.planner.auth.SignupValidator;
import com.planner.auth.SettingsProof;
import com.planner.auth.SocialConnections;
import com.planner.auth.UserResponse;
import com.planner.common.AttemptLimiter;
import com.planner.common.RuleException;
import com.planner.common.TooManyAttempts;
import com.planner.label.Label;
import com.planner.label.LabelService;
import com.planner.notification.ReminderMailer;
import com.planner.settings.SettingsResponses.EmailNotifyRequest;
import com.planner.settings.SettingsResponses.EmailNotifyResponse;
import com.planner.settings.SettingsResponses.NicknameRequest;
import com.planner.settings.SettingsResponses.PasswordRequest;
import com.planner.settings.SettingsResponses.SettingsResponse;
import com.planner.settings.SettingsResponses.SituationRequest;
import com.planner.settings.SettingsResponses.SituationResponse;
import com.planner.settings.SettingsService.PasswordChange;
import com.planner.settings.SettingsService.PasswordResult;
import com.planner.settings.SettingsService.SituationChange;
import com.planner.survey.SurveyService;
import com.planner.team.TeamService;
import com.planner.user.Situation;
import com.planner.user.User;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    static final int PASSWORD_CHECK_LIMIT = 5;

    private final SettingsService settingsService;
    private final PersistentLoginService devices;
    private final LabelService labelService;
    private final SurveyService surveyService;
    private final ReminderMailer reminderMailer;
    private final TeamService teamService;
    private final SocialConnections social;
    private final AttemptLimiter passwordChecks;

    public SettingsController(SettingsService settingsService, LabelService labelService, SurveyService surveyService,
            ReminderMailer reminderMailer, TeamService teamService, Clock clock, PersistentLoginService devices,
            SocialConnections social) {
        this.social = social;
        this.settingsService = settingsService;
        this.devices = devices;
        this.labelService = labelService;
        this.surveyService = surveyService;
        this.reminderMailer = reminderMailer;
        this.teamService = teamService;
        this.passwordChecks = new AttemptLimiter(clock, PASSWORD_CHECK_LIMIT, Duration.ofMinutes(15));
    }

    @GetMapping
    public SettingsResponse settings(HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        User user = settingsService.findUser(userId);
        return new SettingsResponse(UserResponse.from(user), user.zone().getId(), user.isEmailNotify(),
                reminderMailer.isAvailable(), surveyService.situationOptions(), labelService.list(userId),
                labelService.other(userId), Label.MAX_PER_USER, Label.NAME_MAX, teamService.teamNameOf(userId),
                social.links(userId, SettingsProof.passwordVerified(httpRequest)));
    }

    @DeleteMapping("/social/{provider:kakao|naver}")
    public ResponseEntity<?> unlink(@PathVariable String provider, HttpServletRequest request,
            HttpServletResponse response) {
        var actor = LoginSession.principal(request);
        try {
            social.unlink(actor, provider, SettingsProof.passwordVerified(request));
        } catch (RuleException failure) {
            return message(failure.getStatus(), failure.getMessage());
        }
        LoginSession.end(actor.session());
        devices.writeCookie(request, response, null);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/nickname")
    public ResponseEntity<?> nickname(@RequestBody NicknameRequest request, HttpServletRequest httpRequest) {
        String error = SignupValidator.nicknameError(request == null ? null : request.nickname());
        if (error != null) {
            return message(HttpStatus.BAD_REQUEST, error);
        }
        User user = settingsService.changeNickname(LoginSession.getUserId(httpRequest), request.nickname().trim());
        return ResponseEntity.ok(UserResponse.from(user));
    }

    @PutMapping("/password")
    public ResponseEntity<?> password(@RequestBody PasswordRequest request, HttpServletRequest httpRequest,
            HttpServletResponse response) {
        if (request == null || request.currentPassword() == null || request.currentPassword().isEmpty()) {
            return message(HttpStatus.BAD_REQUEST, "현재 비밀번호를 입력해 주세요.");
        }
        String error = SignupValidator.passwordError(request.newPassword());
        if (error != null) {
            return message(HttpStatus.BAD_REQUEST, error);
        }
        var actor = LoginSession.principal(httpRequest);
        Long userId = actor.userId();
        // 비밀번호를 새로 만들면 세션 버전이 바뀐다. 예전 비밀번호로 틀린 횟수는 이어서 세지 않는다.
        String key = userId + ":" + actor.version();
        Duration wait = passwordChecks.checkAndCount(key);
        if (wait != null) {
            return TooManyAttempts.answer(wait, "현재 비밀번호를 너무 여러 번 틀렸습니다.");
        }
        HttpSession session = actor.session();
        boolean remembered = actor.deviceHash() != null;
        PasswordResult result;
        if (remembered) {
            result = settingsService.tryChangePassword(userId, request.currentPassword(), request.newPassword(), actor.version());
            if (result.outcome() == PasswordChange.CHANGED) {
                LoginSession.end(session);
                devices.writeCookie(httpRequest, response, null);
            }
        } else {
            try {
                session.setAttribute(LoginSession.PENDING_VERSION, actor.version() + 1);
            } catch (IllegalStateException ended) {
                return ResponseEntity.status(401).build();
            }
            try {
                result = settingsService.tryChangePassword(userId, request.currentPassword(), request.newPassword(), actor.version());
                if (result.outcome() == PasswordChange.CHANGED) {
                    try {
                        session.setAttribute(LoginSession.SESSION_VERSION, result.sessionVersion());
                        httpRequest.changeSessionId();
                    } catch (IllegalStateException ended) {
                        LoginSession.end(session);
                        return ResponseEntity.status(401).build();
                    }
                }
            } finally {
                try { session.removeAttribute(LoginSession.PENDING_VERSION); }
                catch (IllegalStateException ended) { /* concurrent logout */ }
            }
        }
        if (result.outcome() == PasswordChange.SESSION_ENDED) return ResponseEntity.status(401).build();
        if (result.outcome() == PasswordChange.WRONG_PASSWORD) {
            return message(HttpStatus.BAD_REQUEST, "현재 비밀번호가 맞지 않습니다.");
        }
        passwordChecks.forget(key);
        if (result.outcome() == PasswordChange.CHANGED_ELSEWHERE) {
            return message(HttpStatus.CONFLICT, "그사이 다른 곳에서 비밀번호가 바뀌어서 바꾸지 않았습니다. 바뀐 비밀번호로 다시 해 주세요.");
        }
        return ResponseEntity.noContent().header("X-Planner-Session-Ended", Boolean.toString(remembered)).build();
    }

    @PutMapping("/situation")
    public ResponseEntity<?> situation(@RequestBody SituationRequest request, HttpServletRequest httpRequest) {
        Situation situation = request == null ? null : Situation.find(request.situation());
        if (situation == null) {
            return message(HttpStatus.BAD_REQUEST, "상황을 골라 주세요.");
        }
        boolean addPresets = Boolean.TRUE.equals(request.addPresetLabels());
        SituationChange change;
        try {
            change = settingsService.changeSituation(LoginSession.getUserId(httpRequest), situation, addPresets);
        } catch (DataIntegrityViolationException e) {
            return message(HttpStatus.CONFLICT,
                    "기본 라벨 중에 이미 있는 라벨과 같은 이름이 있어서 바꾸지 못했습니다. '기본 라벨도 더하기'를 끄고 다시 해 주세요.");
        }
        return ResponseEntity.ok(new SituationResponse(UserResponse.from(change.user()), change.addedLabels(),
                change.skippedForLimit()));
    }

    public record Timezone(String timezone) {}

    @PutMapping("/timezone")
    public ResponseEntity<?> timezone(@RequestBody Timezone request, HttpServletRequest httpRequest) {
        String zone = request.timezone();
        if (zone == null || zone.length() > 64 || !java.util.Set.of("Asia/Seoul", "Asia/Tokyo",
                "America/New_York", "America/Los_Angeles", "Europe/London").contains(zone)) {
            throw new com.planner.common.InvalidField("timezone", "올바른 시간대를 선택해 주세요.");
        }
        settingsService.changeTimezone(LoginSession.getUserId(httpRequest), zone);
        return ResponseEntity.ok(request);
    }

    @PutMapping("/email-notify")
    public ResponseEntity<?> emailNotify(@RequestBody EmailNotifyRequest request, HttpServletRequest httpRequest) {
        if (request == null || request.on() == null) {
            return message(HttpStatus.BAD_REQUEST, "켜기 또는 끄기를 골라 주세요.");
        }
        User user = settingsService.changeEmailNotify(LoginSession.getUserId(httpRequest), request.on());
        return ResponseEntity.ok(new EmailNotifyResponse(user.isEmailNotify(), reminderMailer.isAvailable()));
    }

    private ResponseEntity<MessageResponse> message(HttpStatus status, String text) {
        return ResponseEntity.status(status).body(new MessageResponse(text));
    }

}

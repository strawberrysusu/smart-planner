package com.planner.settings;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.PersistentLoginService;
import com.planner.auth.MessageResponse;
import com.planner.auth.SignupValidator;
import com.planner.auth.UserResponse;
import com.planner.common.AttemptLimiter;
import com.planner.common.TooManyAttempts;
import com.planner.label.Label;
import com.planner.label.LabelService;
import com.planner.notification.ReminderMailer;
import com.planner.settings.SettingsResponses.EmailNotifyRequest;
import com.planner.settings.SettingsResponses.EmailNotifyResponse;
import com.planner.settings.SettingsResponses.NicknameRequest;
import com.planner.settings.SettingsResponses.Option;
import com.planner.settings.SettingsResponses.PasswordRequest;
import com.planner.settings.SettingsResponses.SettingsResponse;
import com.planner.settings.SettingsResponses.SituationRequest;
import com.planner.settings.SettingsResponses.SituationResponse;
import com.planner.settings.SettingsResponses.UseTypeRequest;
import com.planner.settings.SettingsService.PasswordChange;
import com.planner.settings.SettingsService.PasswordResult;
import com.planner.settings.SettingsService.SituationChange;
import com.planner.survey.SurveyService;
import com.planner.team.TeamService;
import com.planner.user.Situation;
import com.planner.user.UseType;
import com.planner.user.User;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpServletResponse;

// 설정 화면의 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
// 회원 번호는 언제나 세션에서 꺼낸다. 그래서 남의 닉네임, 비밀번호, 상황은 바꿀 수 없다.
// 라벨 관리는 label/LabelController 가 따로 받는다
@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    // 지금 비밀번호 확인: 한 회원당 15분에 5번까지 (서버 메모리에만 기록, AttemptLimiter 참고)
    static final int PASSWORD_CHECK_LIMIT = 5;

    private final SettingsService settingsService;
    private final PersistentLoginService devices;
    private final LabelService labelService;
    private final SurveyService surveyService;
    private final ReminderMailer reminderMailer;
    private final TeamService teamService;
    private final AttemptLimiter passwordChecks;

    public SettingsController(SettingsService settingsService, LabelService labelService, SurveyService surveyService,
            ReminderMailer reminderMailer, TeamService teamService, Clock clock, PersistentLoginService devices) {
        this.settingsService = settingsService;
        this.devices = devices;
        this.labelService = labelService;
        this.surveyService = surveyService;
        this.reminderMailer = reminderMailer;
        this.teamService = teamService;
        this.passwordChecks = new AttemptLimiter(clock, PASSWORD_CHECK_LIMIT, Duration.ofMinutes(15));
    }

    // 설정 화면에 필요한 것을 한 번에
    @GetMapping
    public SettingsResponse settings(HttpServletRequest httpRequest) {
        Long userId = LoginSession.getUserId(httpRequest);
        User user = settingsService.findUser(userId);

        List<Option> useTypes = new ArrayList<>();
        for (UseType useType : UseType.values()) {
            useTypes.add(new Option(useType.name(), useType.getKoreanName()));
        }
        return new SettingsResponse(UserResponse.from(user), user.isEmailNotify(), reminderMailer.isAvailable(),
                surveyService.situationOptions(), useTypes, labelService.list(userId), Label.MAX_PER_USER, Label.NAME_MAX,
                teamService.teamNameOf(userId));
    }

    // 닉네임 바꾸기. 규칙은 가입할 때와 같다
    @PutMapping("/nickname")
    public ResponseEntity<?> nickname(@RequestBody NicknameRequest request, HttpServletRequest httpRequest) {
        String error = SignupValidator.nicknameError(request == null ? null : request.nickname());
        if (error != null) {
            return message(HttpStatus.BAD_REQUEST, error);
        }
        User user = settingsService.changeNickname(LoginSession.getUserId(httpRequest), request.nickname().trim());
        return ResponseEntity.ok(UserResponse.from(user));
    }

    // 비밀번호 바꾸기. 지금 비밀번호를 한 번 더 확인한다 (자리를 비운 사이에 남이 바꾸지 못하게).
    // 지금 비밀번호 확인은 한 회원당 15분에 5번까지다. 넘으면 비밀번호를 비교하지 않고 429 로 돌려보낸다
    // (독립 리뷰 D11: 로그인해 둔 채 두고 간 PC 에서 남이 지금 비밀번호를 끝없이 넣어 볼 수 있었다)
    @PutMapping("/password")
    public ResponseEntity<?> password(@RequestBody PasswordRequest request, HttpServletRequest httpRequest,
            HttpServletResponse response) {
        if (request == null || request.currentPassword() == null || request.currentPassword().isEmpty()) {
            return message(HttpStatus.BAD_REQUEST, "지금 비밀번호를 입력해 주세요.");
        }
        String error = SignupValidator.passwordError(request.newPassword());
        if (error != null) {
            return message(HttpStatus.BAD_REQUEST, error);
        }
        Long userId = LoginSession.getUserId(httpRequest);
        String key = String.valueOf(userId);
        // BCrypt 를 하기 전에 센다. 그래서 같은 순간에 많이 보내도 5번을 넘겨 비교하지 못한다
        Duration wait = passwordChecks.checkAndCount(key);
        if (wait != null) {
            return TooManyAttempts.answer(wait, "지금 비밀번호를 너무 여러 번 틀렸습니다.");
        }
        // 비밀번호를 바꾸면 로그인 판 번호가 1 올라가서, 세션에 옛 번호가 적힌 로그인은 문지기 2가 끝낸다.
        // 이 세션(지금 바꾸는 사람)은 남아야 하므로 바꾼 뒤 새 번호를 적는다. 그런데 DB 에 저장된 뒤 새 번호를 적기 전의
        // 아주 짧은 틈에 같은 브라우저의 다른 탭 요청이 오면 끝나 버리므로, 바꾸는 동안에는 "곧 바뀔 번호"를 적어 둔다
        HttpSession session = httpRequest.getSession(false);
        boolean remembered = LoginSession.principal(httpRequest).deviceHash() != null;
        PasswordResult result;
        if (remembered) {
            // Do not promote this device across a password change: a concurrent logout/switch may have revoked it.
            // This branch never edits session attributes after the commit, even if a concurrent read invalidated it.
            result = settingsService.tryChangePassword(userId, request.currentPassword(), request.newPassword());
            if (result.outcome() == PasswordChange.CHANGED) {
                LoginSession.end(session);
                devices.writeCookie(httpRequest, response, null);
            }
        } else {
            session.setAttribute(LoginSession.PENDING_VERSION, LoginSession.getSessionVersion(session) + 1);
            try {
                result = settingsService.tryChangePassword(userId, request.currentPassword(), request.newPassword());
                if (result.outcome() == PasswordChange.CHANGED) {
                    session.setAttribute(LoginSession.SESSION_VERSION, result.sessionVersion());
                }
            } finally {
                session.removeAttribute(LoginSession.PENDING_VERSION);
            }
        }
        if (result.outcome() == PasswordChange.WRONG_PASSWORD) {
            // 401 이 아니라 400 으로 답한다. 화면은 401 을 "로그인이 풀렸다"로 알아듣기 때문이다
            return message(HttpStatus.BAD_REQUEST, "지금 비밀번호가 맞지 않습니다.");
        }
        // 지금 비밀번호는 맞았으므로 틀린 횟수는 지운다
        passwordChecks.forget(key);
        if (result.outcome() == PasswordChange.CHANGED_ELSEWHERE) {
            return message(HttpStatus.CONFLICT, "그사이 다른 곳에서 비밀번호가 바뀌어서 바꾸지 않았습니다. 바뀐 비밀번호로 다시 해 주세요.");
        }
        // 세션 번호표를 새것으로 바꾼다. 이 세션의 로그인은 그대로 유지된다
        if (!remembered) httpRequest.changeSessionId();
        return ResponseEntity.noContent().build();
    }

    // 상황 바꾸기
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
            // 위의 검사를 지나서도 "같은 이름 금지" 약속에 걸린 경우 (DB 가 자바와 다르게 같은 이름으로 본 경우).
            // 상황 바꾸기도 함께 취소되었다. 예전에는 500 이었다 (독립 리뷰 B6·E4)
            return message(HttpStatus.CONFLICT,
                    "기본 라벨 중에 이미 있는 라벨과 같은 이름이 있어서 바꾸지 못했습니다. '기본 라벨도 더하기'를 끄고 다시 해 주세요.");
        }
        return ResponseEntity.ok(new SituationResponse(UserResponse.from(change.user()), change.addedLabels(),
                change.skippedForLimit()));
    }

    // 쓰는 방식(혼자 / 팀) 바꾸기
    @PutMapping("/use-type")
    public ResponseEntity<?> useType(@RequestBody UseTypeRequest request, HttpServletRequest httpRequest) {
        UseType useType = request == null ? null : UseType.find(request.useType());
        if (useType == null) {
            return message(HttpStatus.BAD_REQUEST, "쓰는 방식을 골라 주세요.");
        }
        User user = settingsService.changeUseType(LoginSession.getUserId(httpRequest), useType);
        return ResponseEntity.ok(UserResponse.from(user));
    }

    // 이메일 알림 켜기 / 끄기. 서버가 메일을 보낼 수 없는 상태여도 켜 둘 수는 있다 (서버가 켜지면 그때부터 간다)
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

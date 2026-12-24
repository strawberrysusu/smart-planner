package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpServletRequest;

import com.planner.notification.ReminderMailer;
import com.planner.user.User;
import com.planner.user.UserRepository;

class SettingsEmailCodeTests {
    private static final String EMAIL = "registered@example.org";
    private final Clock clock = mock(Clock.class);
    private final UserRepository users = mock(UserRepository.class);
    private final GoogleIdentityRepository identities = mock(GoogleIdentityRepository.class);
    private final SocialIdentityRepository social = mock(SocialIdentityRepository.class);
    private final User user = new User(EMAIL, "unused", "회원");
    private final JavaMailSender sender = mock(JavaMailSender.class);
    private final List<SimpleMailMessage> messages = new ArrayList<>();
    private final LoginSession.Principal owner = login(1L, 0);
    private SettingsEmailCode codes;

    private LoginSession.Principal login(long id, int version) {
        var request = new MockHttpServletRequest();
        LoginSession.start(request, id, version, null, 0);
        return new LoginSession.Principal(id, version, null, request.getSession(false), false);
    }

    @BeforeEach
    void setup() {
        var beans = new DefaultListableBeanFactory();
        beans.registerSingleton("sender", sender);
        var mailer = new ReminderMailer(beans.getBeanProvider(JavaMailSender.class), true, "");
        codes = new SettingsEmailCode(users, identities, social, mailer, clock);
        when(users.findById(1L)).thenReturn(Optional.of(user));
        when(identities.existsByUser_Id(1L)).thenReturn(true);
        when(clock.instant()).thenReturn(Instant.EPOCH);
        doAnswer(call -> {
            messages.add(call.getArgument(0, SimpleMailMessage.class));
            return null;
        }).when(sender).send(any(SimpleMailMessage.class));
    }

    private String issue() {
        assertThat(codes.send(owner)).isNull();
        var mail = messages.get(messages.size() - 1);
        assertThat(mail.getTo()).containsExactly(EMAIL);
        assertThat(mail.getSubject()).contains("설정 변경").doesNotContain("비밀번호 재설정");
        assertThat(mail.getText()).contains("5분").doesNotContain("10분", "이메일 알림");
        String code = mail.getText().lines().findFirst().orElseThrow().replace("인증번호: ", "");
        assertThat(code).matches("[0-9]{6}");
        return code;
    }

    @Test
    void requiresDirectLinkAndLiveSession() {
        assertThat(codes.links(1L).emailAllowed()).isTrue();
        assertThat(codes.send(new LoginSession.Principal(1L, 0, "device", null, false))).isEqualTo("REAUTH_MAIL");
        when(identities.existsByUser_Id(1L)).thenReturn(false);
        assertThat(codes.links(1L).emailAllowed()).isFalse();
        assertThat(codes.send(owner)).isEqualTo("REAUTH_MAIL");
        verifyNoInteractions(sender);
    }

    @Test
    void onlyIssuingSessionCanConsumeOnce() {
        String code = issue();
        var other = login(1L, 0);
        codes.clear(other);
        assertThat(codes.consume(other, code)).isFalse();
        assertThat(codes.consume(owner, null)).isFalse();
        assertThat(codes.consume(owner, code + " ")).isFalse();
        assertThat(codes.consume(owner, code.equals("000000") ? "111111" : "000000")).isFalse();
        when(clock.instant()).thenReturn(Instant.ofEpochMilli(299_999));
        assertThat(codes.consume(owner, code)).isTrue();
        assertThat(codes.consume(owner, code)).isFalse();
    }

    @Test
    void expiresExactlyAfterFiveMinutes() {
        String code = issue();
        when(clock.instant()).thenReturn(Instant.ofEpochSecond(300));
        assertThat(codes.consume(owner, code)).isFalse();
        codes.purge();
        issue();
    }

    @Test
    void accountCooldownSurvivesClearAndResendReplacesOldCode() {
        String first = issue();
        when(clock.instant()).thenReturn(Instant.ofEpochMilli(59_999));
        assertThat(codes.send(login(1L, 0))).isEqualTo("REAUTH_SEND_LIMIT");
        when(clock.instant()).thenReturn(Instant.ofEpochSecond(60));
        String second = issue();
        assertThat(second).isNotEqualTo(first);
        assertThat(codes.consume(owner, first)).isFalse();
        codes.clear(owner);
        assertThat(codes.consume(owner, second)).isFalse();
        assertThat(codes.send(owner)).isEqualTo("REAUTH_SEND_LIMIT");
        assertThat(messages).hasSize(2);
    }

    @Test
    void rejectsAccountEmailLinkGenerationAndSessionChanges() {
        String code = issue();
        when(identities.existsByUser_Id(2L)).thenReturn(true);
        when(users.findById(2L)).thenReturn(Optional.of(new User(EMAIL, "unused", "다른 회원")));
        assertThat(codes.consume(login(2L, 0), code)).isFalse();
        when(identities.existsByUser_Id(1L)).thenReturn(false);
        assertThat(codes.consume(owner, code)).isFalse();
        when(identities.existsByUser_Id(1L)).thenReturn(true);
        when(users.findById(1L)).thenReturn(Optional.of(new User("new@example.org", "unused", "회원")));
        assertThat(codes.consume(owner, code)).isFalse();
        when(users.findById(1L)).thenReturn(Optional.of(user));
        user.invalidateSessions();
        assertThat(codes.consume(owner, code)).isFalse();
        owner.session().setAttribute(LoginSession.SESSION_VERSION, 1);
        var renewed = new LoginSession.Principal(1L, 1, null, owner.session(), false);
        assertThat(codes.consume(renewed, code)).isFalse();
        LoginSession.end(owner.session());
        assertThat(codes.send(renewed)).isEqualTo("REAUTH_MAIL");
    }

    @Test
    void failedMailNeverActivatesAndCannotBypassCooldown() {
        doAnswer(call -> {
            SimpleMailMessage mail = call.getArgument(0);
            messages.add(mail);
            throw new MailSendException(mail.getText());
        }).when(sender).send(any(SimpleMailMessage.class));
        assertThat(codes.send(owner)).isEqualTo("REAUTH_MAIL");
        String code = messages.get(0).getText().lines().findFirst().orElseThrow().replace("인증번호: ", "");
        assertThat(codes.consume(owner, code)).isFalse();
        assertThat(codes.send(owner)).isEqualTo("REAUTH_SEND_LIMIT");
    }

    @Test
    void clearDuringDeliveryPreventsLateActivation() {
        doAnswer(call -> {
            SimpleMailMessage mail = call.getArgument(0);
            messages.add(mail);
            codes.clear(owner);
            return null;
        }).when(sender).send(any(SimpleMailMessage.class));
        assertThat(codes.send(owner)).isEqualTo("REAUTH_MAIL");
        String code = messages.get(0).getText().lines().findFirst().orElseThrow().replace("인증번호: ", "");
        assertThat(codes.consume(owner, code)).isFalse();
    }

    @Test
    void unavailableSenderFailsClosed() {
        var mailer = new ReminderMailer(new DefaultListableBeanFactory().getBeanProvider(JavaMailSender.class), true, "");
        codes = new SettingsEmailCode(users, identities, social, mailer, clock);
        assertThat(codes.available()).isFalse();
        assertThat(codes.send(owner)).isEqualTo("REAUTH_MAIL");
        verifyNoInteractions(sender);
    }
}

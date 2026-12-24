package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.InstantSource;
import java.time.ZoneOffset;
import java.util.List;

import com.planner.common.RuleException;
import com.planner.notification.ReminderMailer;
import com.planner.support.Together;
import com.planner.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mail.javamail.JavaMailSender;

class SocialEnrollmentTests {
    private static final String EMAIL = "social@example.com";
    private static final String IP = "192.0.2.1";
    private final SocialAccountService accounts = mock(SocialAccountService.class);
    private final SocialAccountService.Recipient recipient = new SocialAccountService.Recipient(null, 0, true);
    private final ReminderMailer mailer = new ReminderMailer(
            new DefaultListableBeanFactory().getBeanProvider(JavaMailSender.class), false, "", true);
    private Instant now = Instant.parse("2026-12-01T00:00:00Z");
    private final Clock clock = ((InstantSource) () -> now).withZone(ZoneOffset.UTC);
    private final SocialEnrollmentService service = new SocialEnrollmentService(accounts, mailer, clock, 40, 150);

    @BeforeEach void setup() {
        when(accounts.recipient(EMAIL)).thenReturn(recipient);
    }

    @Test void signupAndLinkMailIsDistinctAndBoundToSessionProviderSubjectAndEmail() {
        String code = send();
        var mail = mailer.outboxMessages().get(0);
        assertThat(mail.kind()).isEqualTo("social-enrollment");
        assertThat(mail.to()).isEqualTo(EMAIL);
        assertThat(mail.subject()).contains("네이버", "계정 연결", "회원가입");
        assertThat(mail.html()).contains("네이버", "계정 연결", "회원가입", "10분", "최대 5회");
        assertThat(code).matches("[0-9]{6}");
        error(400, () -> service.confirm("naver", "subject", EMAIL, code, "other"));
        error(400, () -> service.confirm("kakao", "subject", EMAIL, code, "ticket"));
        error(400, () -> service.confirm("naver", "Subject", EMAIL, code, "ticket"));
        error(400, () -> service.confirm("naver", "subject", "other@example.com", code, "ticket"));
        verify(accounts, never()).enroll(anyString(), anyString(), anyString(), any());
        confirm(code);
        error(400, () -> confirm(code));
        verify(accounts, times(1)).enroll("naver", "subject", EMAIL, recipient);
    }

    @Test void expiresOnTheTenMinuteBoundaryAndCannotBeUsedAfterFiveFailures() {
        String first = send();
        String wrong = first.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 5; i++) error(400, () -> confirm(wrong));
        error(400, () -> confirm(first));
        now = now.plusSeconds(60);
        String next = send();
        now = now.plusSeconds(600);
        error(400, () -> confirm(next));
        service.purge();
        error(400, () -> confirm(next));
        verify(accounts, never()).enroll(anyString(), anyString(), anyString(), any());
    }

    @Test void resendingInvalidatesOldCodesAndEnforcesEmailLimitAcrossSessions() {
        String old = send();
        error(429, () -> service.send("kakao", "other", EMAIL, "192.0.2.2", "other-ticket"));
        now = now.plusSeconds(60);
        String current = send();
        error(400, () -> confirm(old));
        confirm(current);
        for (int i = 0; i < 3; i++) {
            now = now.plusSeconds(60);
            send();
        }
        now = now.plusSeconds(60);
        error(429, () -> service.send("kakao", "other", EMAIL, "192.0.2.2", "other-ticket"));
        assertThat(mailer.outboxMessages()).hasSize(5);
    }

    @Test void invalidRequestsCannotSendMailAndAddressRotationDoesNotBypassIpLimit() {
        var limited = new SocialEnrollmentService(accounts, mailer, clock, 1, 2);
        error(400, () -> limited.send("kakao", "id", "not-an-email", IP, "ticket"));
        error(400, () -> limited.send("naver", "id", EMAIL, IP, ""));
        error(409, () -> limited.send("unknown", "id", EMAIL, IP, "ticket"));
        error(409, () -> limited.send("naver", "한".repeat(100), EMAIL, IP, "ticket"));
        assertThat(mailer.outboxMessages()).isEmpty();
        limited.send("kakao", "id", EMAIL, IP, "ticket");
        assertThat(mailer.outboxMessages().get(0).subject()).contains("카카오");
        error(429, () -> limited.send("naver", "other", "other@example.com", IP, "else"));
        now = now.plusSeconds(600);
        limited.send("kakao", "id", EMAIL, IP, "ticket");
        now = now.plusSeconds(600);
        error(429, () -> limited.send("kakao", "id", EMAIL, IP, "ticket"));
    }

    @Test void deliveryFailureDoesNotLeaveUsableProof() {
        var failing = mock(ReminderMailer.class);
        var unavailable = new SocialEnrollmentService(accounts, failing, clock, 40, 150);
        error(503, () -> unavailable.send("naver", "subject", EMAIL, IP, "ticket"));
        when(failing.isVerificationMailAvailable()).thenReturn(true);
        doThrow(new IllegalStateException()).when(failing).sendSocialEnrollmentCode(anyString(), anyString(), anyString());
        error(503, () -> unavailable.send("naver", "subject", EMAIL, IP, "ticket"));
        var code = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(failing).sendSocialEnrollmentCode(eq(EMAIL), eq("naver"), code.capture());
        error(400, () -> unavailable.confirm("naver", "subject", EMAIL, code.getValue(), "ticket"));
        verify(accounts, never()).enroll(anyString(), anyString(), anyString(), any());
    }

    @Test void parallelVerificationOnlyConsumesCodeOnce() throws Exception {
        String code = send();
        var result = mock(User.class);
        when(accounts.enroll("naver", "subject", EMAIL, recipient)).thenReturn(result);
        var results = Together.run(List.of(() -> confirm(code), () -> confirm(code)));
        assertThat(results).containsOnlyOnce(result);
        assertThat(results.stream().filter(RuleException.class::isInstance)).hasSize(1);
        verify(accounts, times(1)).enroll("naver", "subject", EMAIL, recipient);
    }

    private String send() {
        service.send("naver", "subject", " Social@example.com ", IP, "ticket");
        var messages = mailer.outboxMessages();
        return messages.get(messages.size() - 1).code();
    }

    private User confirm(String code) {
        return service.confirm("naver", "subject", EMAIL, code, "ticket");
    }

    private static void error(int status, Runnable action) {
        assertThatExceptionOfType(RuleException.class).isThrownBy(action::run)
                .satisfies(e -> assertThat(e.getStatus().value()).isEqualTo(status));
    }
}

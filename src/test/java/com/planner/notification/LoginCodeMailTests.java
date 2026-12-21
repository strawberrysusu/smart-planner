package com.planner.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mail.javamail.JavaMailSender;

class LoginCodeMailTests {
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void localOutboxDoesNotLogRecipientsOrCodes(CapturedOutput output) {
        var providers = new DefaultListableBeanFactory();
        var mailer = new ReminderMailer(providers.getBeanProvider(JavaMailSender.class), false, "", true);
        mailer.sendLoginCode("local-outbox@example.com", "test-only-code");
        assertThat(mailer.outboxMessages()).hasSize(1);
        assertThat(output.getAll()).doesNotContain("local-outbox@example.com", "test-only-code");
    }

    @Test
    void loginCodeHtmlUsesSiteDesignAndEscapesInput() {
        String html = ReminderMailer.loginCodeHtml("012345");
        assertThat(html).contains("<!DOCTYPE html>", "lang=\"ko\"", "viewport", "#F4F7F6", "#006C47",
                "#2B5B78", "border-radius:24px", "font-size:36px", "012345", "10분", "최대 5회",
                "누구에게도 알려 주지 마세요", "본인이 요청하지 않았다면",
                "src=\"cid:" + ReminderMailer.ICON_CID + "\"", "alt=\"pentask\"", "width=\"32\"", "height=\"32\"");
        assertThat(html).doesNotContain(">p</td>", "http://", "https://", "<script");
        String unsafe = ReminderMailer.loginCodeHtml("<script>\"&");
        assertThat(unsafe).doesNotContain("<script>").contains("&lt;script&gt;&quot;&amp;");
    }

    @Test
    void sendLoginCodeDoesNothingWhenMailIsDisabledOrMissing() {
        var providers = new DefaultListableBeanFactory();
        var mailer = new ReminderMailer(providers.getBeanProvider(JavaMailSender.class), false, "", false);
        assertThat(mailer.isAvailable()).isFalse();
        assertThatCode(() -> mailer.sendLoginCode("planner@example.com", "012345")).doesNotThrowAnyException();
    }

    @Test
    void verificationMailSendsWhenSmtpSenderExistsEvenIfReminderFlagIsOff() {
        var providers = new DefaultListableBeanFactory();
        providers.registerSingleton("mailSender", new SMTPCapture());
        var mailer = new ReminderMailer(providers.getBeanProvider(JavaMailSender.class), false, "", false);
        assertThat(mailer.isVerificationMailAvailable()).isTrue();
        assertThat(mailer.isAvailable()).isFalse();
        mailer.sendSignupCode("planner@example.com", "654321");
        assertThat(providers.getBean(SMTPCapture.class).sent).isEqualTo(1);
    }

    static class SMTPCapture extends org.springframework.mail.javamail.JavaMailSenderImpl {
        int sent;
        @Override
        public void send(jakarta.mail.internet.MimeMessage message) {
            sent++;
        }
    }
}

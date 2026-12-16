package com.planner.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mail.javamail.JavaMailSender;

class LoginCodeMailTests {
    @Test
    void loginCodeHtmlUsesSiteDesignAndEscapesInput() {
        String html = ReminderMailer.loginCodeHtml("012345");
        assertThat(html).contains("<!DOCTYPE html>", "lang=\"ko\"", "viewport", "#F4F7F6", "#006C47",
                "#2B5B78", "border-radius:24px", "font-size:36px", "012345", "10분", "최대 5회",
                "누구에게도 알려 주지 마세요", "본인이 요청하지 않았다면");
        assertThat(html).doesNotContain("http://", "https://", "<img", "<script");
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
}

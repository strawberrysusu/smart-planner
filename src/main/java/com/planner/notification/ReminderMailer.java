package com.planner.notification;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class ReminderMailer {

    private final ObjectProvider<JavaMailSender> mailSender;
    private final boolean enabled;
    private final String from;

    public ReminderMailer(ObjectProvider<JavaMailSender> mailSender,
            @Value("${planner.mail.enabled:false}") boolean enabled,
            @Value("${planner.mail.from:${spring.mail.username:}}") String from) {
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.from = from;
    }

    public boolean isAvailable() {
        return enabled && mailSender.getIfAvailable() != null;
    }

    public void send(String to, String text) {
        send(to, "[스마트 플래너] 일정 알림", text);
    }

    public void send(String to, String subject, String text) {
        deliver(to, subject, text + "\n\n스마트 플래너에서 이메일 알림을 켠 분께 보내는 메일입니다."
                + "\n그만 받으려면 메뉴 > 설정에서 이메일 알림을 꺼 주세요.");
    }

    public void sendPasswordReset(String to, String code) {
        deliver(to, "[펜타스크] 비밀번호 재설정 인증번호",
                "인증번호: " + code + "\n10분 안에 입력해 주세요. 누구에게도 인증번호를 알려 주지 마세요."
                + "\n본인이 요청하지 않았다면 이 메일을 무시해 주세요.");
    }

    public void sendSettingsReauth(String to, String code) {
        if (!deliver(to, "[펜타스크] 설정 변경 본인 확인 인증번호",
                "인증번호: " + code + "\n설정 변경을 요청한 화면에서 5분 안에 입력해 주세요."
                + "\n비밀번호 재설정에는 사용할 수 없습니다. 누구에게도 인증번호를 알려 주지 마세요."
                + "\n본인이 요청하지 않았다면 이 메일을 무시해 주세요.")) {
            throw new IllegalStateException("Mail unavailable");
        }
    }

    private boolean deliver(String to, String subject, String text) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (!enabled || sender == null) {
            return false;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        if (!from.isBlank()) {
            message.setFrom(from);
        }
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        sender.send(message);
        return true;
    }

}

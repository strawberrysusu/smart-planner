package com.planner.notification;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

// 알림 메일을 보내는 곳.
// 메일은 두 가지가 모두 갖춰졌을 때만 나간다.
// 1. 서버 설정 planner.mail.enabled=true (기본은 false)
// 2. 메일 서버 설정 spring.mail.host 등이 있어서 스프링이 메일 보내는 객체(JavaMailSender)를 만들어 둔 경우
// 메일 서버 설정은 깃허브에 올라가지 않는 config/secret.properties 에 적는다 (config/secret.properties.example 참고)
@Component
public class ReminderMailer {

    // 메일 보내는 객체. 메일 서버 설정이 없으면 만들어지지 않으므로 "있으면 꺼내 쓰는" 상자(ObjectProvider)로 받는다.
    // 이렇게 하면 메일 설정이 없어도 서버가 켜진다
    private final ObjectProvider<JavaMailSender> mailSender;
    private final boolean enabled;
    // 보내는 사람 주소. 따로 적지 않으면 메일 계정(spring.mail.username)을 쓴다
    private final String from;

    public ReminderMailer(ObjectProvider<JavaMailSender> mailSender,
            @Value("${planner.mail.enabled:false}") boolean enabled,
            @Value("${planner.mail.from:${spring.mail.username:}}") String from) {
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.from = from;
    }

    // 지금 서버가 메일을 보낼 수 있는 상태인지
    public boolean isAvailable() {
        return enabled && mailSender.getIfAvailable() != null;
    }

    // 메일 한 통을 보낸다. 보낼 수 없는 상태면 아무것도 하지 않는다.
    // 메일 서버가 거절하거나 연결이 안 되면 MailException 이 난다 (부르는 쪽에서 잡는다)
    public void send(String to, String text) {
        send(to, "[스마트 플래너] 일정 알림", text);
    }

    // 제목을 골라 메일 한 통을 보낸다 (할 일 마감 알림은 다른 제목을 쓴다)
    public void send(String to, String subject, String text) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (!enabled || sender == null) {
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        if (!from.isBlank()) {
            message.setFrom(from);
        }
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text + "\n\n스마트 플래너에서 이메일 알림을 켠 분께 보내는 메일입니다."
                + "\n그만 받으려면 메뉴 > 설정에서 이메일 알림을 꺼 주세요.");
        sender.send(message);
    }

}

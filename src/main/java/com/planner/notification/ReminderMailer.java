// ====================================================================================
// 이 파일 한눈에 보기: ReminderMailer.java
// ====================================================================================
// [한마디로]
// 알림 문장을 이메일 한 통으로 만들어 보내는 곳이에요. 식당으로 치면 손님에게 우편으로 영수증을
// 부쳐 주는 담당이에요. 보낼 수 없는 상태면 아무것도 하지 않고 조용히 넘어가요.
//
// [왜 필요한가요]
// 사이트를 열어 두지 않은 사람에게도 일정 알림을 전하려면 메일이 필요해요. 이 파일이 없으면
// 알림은 사이트 종 버튼에만 보여요.
//
// [사이트에서 언제 실행되나요]
// 회원이 설정에서 이메일 알림을 켜 두었고, 서버의 메일 설정도 켜져 있을 때, 알림이 만들어진
// 직후에 ReminderService 가 이 파일의 send 를 불러요.
//
// [앞뒤로 이어지는 파일]
// ReminderService(sendMail 메서드) → 이 파일 → 메일 서버(스프링의 JavaMailSender 가 연결)
//
// [이 파일에 나오는 낯선 말]
// - @Component: "이 클래스의 객체를 스프링이 하나 만들어서 보관해 달라"는 이름표예요.
// - 주입(생성자 주입): 필요한 객체를 우리가 new 로 만들지 않고, 스프링이 생성자에 넣어 주는 것이에요.
// - 프로퍼티(설정): config 폴더나 application.properties 에 적는 "이름=값" 한 줄이에요.
// - 예외(exception): "문제가 생겼다"는 신호예요. throw 로 보내고 try ~ catch 로 받아요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.notification 폴더(패키지)에 있어요. 알림에 관한 파일을 모아 둔 곳이에요.
package com.planner.notification;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - ObjectProvider: "있으면 꺼내 쓰고 없으면 말고"를 할 수 있는 상자 (스프링 도구)
// - Value: 설정 파일의 값을 이 자리에 넣어 달라는 이름표(@Value)
// - SimpleMailMessage: 글자만 있는 간단한 메일 한 통
// - JavaMailSender: 메일을 실제로 보내는 도구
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
//
// @Component: 스프링이 서버를 켤 때 이 클래스의 객체를 하나 만들어 보관해요. ReminderService 가
// 필요할 때 스프링이 이 객체를 넣어 줘요.
@Component
public class ReminderMailer {

    // 메일 보내는 객체. 메일 서버 설정이 없으면 만들어지지 않으므로 "있으면 꺼내 쓰는" 상자(ObjectProvider)로 받는다.
    // 이렇게 하면 메일 설정이 없어도 서버가 켜진다
    private final ObjectProvider<JavaMailSender> mailSender;
    // 메일을 보내도록 켜 두었는지 (planner.mail.enabled 설정값)
    private final boolean enabled;
    // 보내는 사람 주소. 따로 적지 않으면 메일 계정(spring.mail.username)을 쓴다
    private final String from;

    // 스프링이 알아서 부르는 생성자예요.
    // @Value("${이름:기본값}") 은 "설정 파일에서 이 이름의 값을 찾아 넣고, 없으면 콜론 뒤의 기본값을 써라"예요.
    // - planner.mail.enabled 가 없으면 false (메일을 보내지 않음)
    // - planner.mail.from 이 없으면 spring.mail.username 을, 그것도 없으면 빈 글자를 써요.
    public ReminderMailer(ObjectProvider<JavaMailSender> mailSender,
            @Value("${planner.mail.enabled:false}") boolean enabled,
            @Value("${planner.mail.from:${spring.mail.username:}}") String from) {
        // 받은 세 가지를 위의 칸에 그대로 보관해요.
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.from = from;
    }

    // 지금 서버가 메일을 보낼 수 있는 상태인지
    //
    // [하는 일] 설정이 켜져 있고(enabled), 메일 보내는 도구가 실제로 있을 때만 true 를 돌려줘요.
    // (문법) && 는 "그리고"예요. 양쪽이 모두 맞아야 전체가 맞아요.
    // getIfAvailable() 은 상자 안에 도구가 있으면 꺼내 주고, 없으면 null 을 줘요.
    public boolean isAvailable() {
        return enabled && mailSender.getIfAvailable() != null;
    }

    // 메일 한 통을 보낸다. 보낼 수 없는 상태면 아무것도 하지 않는다.
    // 메일 서버가 거절하거나 연결이 안 되면 MailException 이 난다 (부르는 쪽에서 잡는다)
    //
    // [받는 것] to = 받는 사람 이메일 주소, text = 알림 문장 (예: "일정 알림 · 12월 9일 14:00 치과")
    public void send(String to, String text) {
        send(to, "[스마트 플래너] 일정 알림", text);
    }

    // 제목을 골라 메일 한 통을 보낸다. 할 일 마감 알림처럼 일정이 아닌 알림은 다른 제목을 쓴다
    public void send(String to, String subject, String text) {
        // 본문은 알림 문장 뒤에 안내 두 줄을 붙여요. 글자 안의 줄 바꿈 표시가 줄을 바꿔 줘요.
        // 안내에는 메일을 그만 받는 방법(설정에서 이메일 알림 끄기)을 적어 둬요.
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
        // 1단계. 메일 보내는 도구를 상자에서 꺼내요. 없으면 null 이에요.
        JavaMailSender sender = mailSender.getIfAvailable();
        // 2단계. 메일을 꺼 두었거나 도구가 없으면 여기서 끝내요. (문법) return; 은 "아무것도 돌려주지
        // 않고 메서드를 끝낸다"예요. || 는 "또는"이에요.
        if (!enabled || sender == null) {
            return false;
        }
        // 3단계. 빈 메일 한 통을 만들어요.
        SimpleMailMessage message = new SimpleMailMessage();
        // 보내는 사람 주소가 있을 때만 적어요. 비어 있으면 메일 서버 쪽 기본 주소가 쓰여요.
        if (!from.isBlank()) {
            message.setFrom(from);
        }
        // 받는 사람과 제목을 적어요.
        // 받는 사람 주소를 적어요.
        message.setTo(to);
        // 제목은 알림 종류에 맞춰 적어요.
        message.setSubject(subject);
        message.setText(text);
        // 4단계. 메일을 실제로 보내요. 메일 서버가 거절하면 여기서 MailException 이 나요.
        sender.send(message);
        return true;
    }

}

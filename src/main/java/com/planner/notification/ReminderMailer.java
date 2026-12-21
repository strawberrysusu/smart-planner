package com.planner.notification;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

import jakarta.activation.DataHandler;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.util.ByteArrayDataSource;

@Component
public class ReminderMailer {

    // 메일 보내는 객체. 메일 서버 설정이 없으면 만들어지지 않으므로 "있으면 꺼내 쓰는" 상자(ObjectProvider)로 받는다.
    // 이렇게 하면 메일 설정이 없어도 서버가 켜진다
    private final ObjectProvider<JavaMailSender> mailSender;
    private static final Logger log = LoggerFactory.getLogger(ReminderMailer.class);
    private static final int OUTBOX_LIMIT = 50;
    public static final String ICON_CID = "pentask-icon";
    private static final byte[] ICON_PNG = loadIcon();
    // 메일을 보내도록 켜 두었는지 (planner.mail.enabled 설정값)
    private final boolean enabled;
    // 보내는 사람 주소. 따로 적지 않으면 메일 계정(spring.mail.username)을 쓴다
    private final String from;
    private final boolean outboxEnabled;
    private final ArrayDeque<OutboxMail> outbox = new ArrayDeque<>();

    public record OutboxMail(long sentAt, String kind, String to, String subject, String text, String html, String code) {}

    private static byte[] loadIcon() {
        try (InputStream input = ReminderMailer.class.getResourceAsStream("/email/pentask-icon.png")) {
            if (input == null) throw new IllegalStateException("pentask email icon is missing");
            return input.readAllBytes();
        } catch (IOException failed) {
            throw new IllegalStateException(failed);
        }
    }

    // 스프링이 알아서 부르는 생성자예요.
    // @Value("${이름:기본값}") 은 "설정 파일에서 이 이름의 값을 찾아 넣고, 없으면 콜론 뒤의 기본값을 써라"예요.
    // - planner.mail.enabled 가 없으면 false (메일을 보내지 않음)
    // - planner.mail.from 이 없으면 spring.mail.username 을, 그것도 없으면 빈 글자를 써요.
    public ReminderMailer(ObjectProvider<JavaMailSender> mailSender,
            @Value("${planner.mail.enabled:false}") boolean enabled,
            @Value("${planner.mail.from:${spring.mail.username:}}") String from) {
        this(mailSender, enabled, from, false);
    }

    @Autowired
    public ReminderMailer(ObjectProvider<JavaMailSender> mailSender,
            @Value("${planner.mail.enabled:false}") boolean enabled,
            @Value("${planner.mail.from:${spring.mail.username:}}") String from,
            @Value("${planner.mail.outbox.enabled:false}") boolean outboxEnabled) {
        // 받은 세 가지를 위의 칸에 그대로 보관해요.
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.from = from;
        this.outboxEnabled = outboxEnabled;
    }

    public boolean isVerificationMailAvailable() {
        return usableSender() != null || outboxEnabled;
    }

    public boolean outboxEnabled() {
        return outboxEnabled;
    }

    public boolean hasSmtpSender() {
        return usableSender() != null;
    }

    private JavaMailSender usableSender() {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender instanceof JavaMailSenderImpl implementation
                && implementation.getHost() != null && implementation.getHost().isBlank()) {
            return null;
        }
        return sender;
    }

    public List<OutboxMail> outboxMessages() {
        synchronized (outbox) {
            return List.copyOf(outbox);
        }
    }

    private void addToOutbox(String kind, String to, String subject, String text, String html, String code) {
        if (!outboxEnabled) return;
        OutboxMail mail = new OutboxMail(System.currentTimeMillis(), kind, to, subject, text, html, code);
        synchronized (outbox) {
            outbox.addLast(mail);
            while (outbox.size() > OUTBOX_LIMIT) outbox.removeFirst();
        }
        log.info("로컬 테스트 발송함 kind={} to={} subject={} code={}", kind, to, subject, code == null ? "" : code);
    }

    boolean remindersEnabled() {
        return enabled;
    }

    // 지금 서버가 메일을 보낼 수 있는 상태인지
    //
    // [하는 일] 설정이 켜져 있고(enabled), 메일 보내는 도구가 실제로 있을 때만 true 를 돌려줘요.
    // (문법) && 는 "그리고"예요. 양쪽이 모두 맞아야 전체가 맞아요.
    // getIfAvailable() 은 상자 안에 도구가 있으면 꺼내 주고, 없으면 null 을 줘요.
    public boolean isAvailable() {
        return enabled && usableSender() != null;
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
        deliverLogged(to, subject, text + "\n\n스마트 플래너에서 이메일 알림을 켠 분께 보내는 메일입니다."
                + "\n그만 받으려면 메뉴 > 설정에서 이메일 알림을 꺼 주세요.", "reminder", null, true);
    }

    public void sendPasswordReset(String to, String code) {
        deliverLogged(to, "[펜타스크] 비밀번호 재설정 인증번호",
                "인증번호: " + code + "\n10분 안에 입력해 주세요. 누구에게도 인증번호를 알려 주지 마세요."
                + "\n본인이 요청하지 않았다면 이 메일을 무시해 주세요.", "password-reset", code, false);
    }

    public void sendSettingsReauth(String to, String code) {
        if (!deliver(to, "[펜타스크] 설정 변경 본인 확인 인증번호",
                "인증번호: " + code + "\n설정 변경을 요청한 화면에서 5분 안에 입력해 주세요."
                + "\n비밀번호 재설정에는 사용할 수 없습니다. 누구에게도 인증번호를 알려 주지 마세요."
                + "\n본인이 요청하지 않았다면 이 메일을 무시해 주세요.")) {
            throw new IllegalStateException("Mail unavailable");
        }
    }

    public void sendLoginCode(String to, String code) {
        String subject = "[펜타스크] 이메일 로그인 인증번호";
        String text = "인증번호: " + code + "\n10분 안에 로그인 화면에 입력해 주세요."
                + "\n누구에게도 인증번호를 알려 주지 마세요. 본인이 요청하지 않았다면 이 메일을 무시해 주세요.";
        deliverHtml(to, subject, text, loginCodeHtml(code), "email-login", code);
    }

    public void sendSignupCode(String to, String code) {
        String subject = "[펜타스크] 회원가입 인증번호";
        String text = "인증번호: " + code + "\n10분 안에 회원가입 화면에 입력해 주세요."
                + "\n누구에게도 인증번호를 알려 주지 마세요. 본인이 요청하지 않았다면 이 메일을 무시해 주세요.";
        deliverHtml(to, subject, text, signupCodeHtml(code), "signup", code);
    }

    static String loginCodeHtml(String code) {
        return codeHtml(code, "이메일 로그인 인증번호", "로그인", "이메일 로그인 인증");
    }

    static String signupCodeHtml(String code) {
        return codeHtml(code, "회원가입 인증번호", "회원가입", "회원가입 이메일 확인");
    }

    private static String codeHtml(String code, String heading, String screen, String purpose) {
        String safeCode = escapeHtml(code);
        return "<!DOCTYPE html>"
                + "<html lang=\"ko\"><head><meta charset=\"UTF-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<title>pentask " + heading + "</title></head>"
                + "<body style=\"margin:0;padding:0;background:#F4F7F6;color:#192423;"
                + "font-family:'Instrument Sans','Apple SD Gothic Neo','Malgun Gothic','Noto Sans KR',Arial,sans-serif;\">"
                + "<div style=\"display:none;max-height:0;overflow:hidden;opacity:0;color:transparent;font-size:1px;line-height:1px;mso-hide:all;\">"
                + "인증번호 " + safeCode + "를 10분 안에 입력해 주세요.</div>"
                + "<table role=\"presentation\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" border=\"0\" "
                + "style=\"background:#F4F7F6;\"><tr><td align=\"center\" style=\"padding:32px 16px;\">"
                + "<table role=\"presentation\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" border=\"0\" "
                + "style=\"max-width:520px;background:#FFFFFF;border:1px solid #DFE7E4;border-radius:24px;"
                + "box-shadow:0 10px 36px rgba(19,56,41,0.04);\"><tr><td style=\"padding:36px 32px 28px;\">"
                + "<table role=\"presentation\" cellspacing=\"0\" cellpadding=\"0\" border=\"0\"><tr>"
                + "<td width=\"32\" height=\"32\" style=\"width:32px;height:32px;\">"
                + "<img src=\"cid:" + ICON_CID + "\" width=\"32\" height=\"32\" alt=\"pentask\" "
                + "style=\"display:block;width:32px;height:32px;border:0;border-radius:8px;\"></td>"
                + "<td style=\"padding-left:9px;color:#192423;font-size:22px;font-weight:600;letter-spacing:-0.2px;\">pentask</td>"
                + "</tr></table>"
                + "<h1 style=\"margin:28px 0 10px;color:#192423;font-size:28px;line-height:1.25;font-weight:700;"
                + "letter-spacing:-0.3px;\">" + heading + "</h1>"
                + "<p style=\"margin:0;color:#526360;font-size:15px;line-height:1.65;\">"
                + "아래 6자리 인증번호를 " + screen + " 화면에 입력해 주세요.</p>"
                + "<table role=\"presentation\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" border=\"0\" "
                + "style=\"margin:24px 0;\"><tr><td align=\"center\" style=\"padding:24px 12px 24px 22px;"
                + "background:#EEF4F8;border:1px solid #D7E5EF;border-radius:16px;color:#2B5B78;"
                + "font-family:'Source Code Pro','SFMono-Regular',Menlo,Consolas,monospace;font-size:36px;"
                + "font-weight:700;line-height:1;letter-spacing:10px;\">" + safeCode + "</td></tr></table>"
                + "<p style=\"margin:0 0 24px;color:#555858;font-size:14px;line-height:1.6;text-align:center;\">"
                + "<span style=\"color:#006C47;font-weight:600;\">10분</span> 안에 입력해 주세요. · 최대 5회 시도</p>"
                + "<table role=\"presentation\" width=\"100%\" cellspacing=\"0\" cellpadding=\"0\" border=\"0\"><tr>"
                + "<td style=\"padding:14px 16px;background:#F9F9F9;border-radius:12px;color:#555858;"
                + "font-size:13px;line-height:1.65;\">보안을 위해 인증번호를 누구에게도 알려 주지 마세요.<br>"
                + "본인이 요청하지 않았다면 이 메일을 무시해 주세요.</td></tr></table>"
                + "<p style=\"margin:28px 0 0;padding-top:20px;border-top:1px solid #E8EEEC;color:#747777;"
                + "font-size:12px;line-height:1.6;\">스마트 플래너 · pentask<br>"
                + "이 메일은 " + purpose + "를 위해 발송되었습니다.</p>"
                + "</td></tr></table></td></tr></table></body></html>";
    }

    private static String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private void deliverHtml(String to, String subject, String text, String html, String kind, String code) {
        JavaMailSender sender = usableSender();
        if (sender == null) {
            addToOutbox(kind, to, subject, text, html, code);
            return;
        }
        try {
            MimeMessage message = sender.createMimeMessage();
            if (!from.isBlank()) {
                message.setFrom(new InternetAddress(from));
            }
            message.setRecipient(Message.RecipientType.TO, new InternetAddress(to));
            message.setSubject(subject, "UTF-8");

            MimeBodyPart textPart = new MimeBodyPart();
            textPart.setText(text, "UTF-8");
            MimeBodyPart htmlPart = new MimeBodyPart();
            htmlPart.setContent(html, "text/html; charset=UTF-8");
            MimeMultipart alternative = new MimeMultipart("alternative");
            alternative.addBodyPart(textPart);
            alternative.addBodyPart(htmlPart);
            MimeBodyPart alternativePart = new MimeBodyPart();
            alternativePart.setContent(alternative);

            MimeBodyPart iconPart = new MimeBodyPart();
            iconPart.setDataHandler(new DataHandler(new ByteArrayDataSource(ICON_PNG, "image/png")));
            iconPart.setContentID("<" + ICON_CID + ">");
            iconPart.setDisposition(MimeBodyPart.INLINE);
            iconPart.setFileName("pentask-icon.png");

            MimeMultipart related = new MimeMultipart("related");
            related.addBodyPart(alternativePart);
            related.addBodyPart(iconPart);
            message.setContent(related);
            message.saveChanges();
            sender.send(message);
        } catch (MessagingException failed) {
            throw new MailPreparationException(failed);
        }
        // 실제 SMTP 발송이 성공한 뒤에만 발송함에 남긴다. 실패한 인증번호가 발송함에 보이지 않게 한다.
        addToOutbox(kind, to, subject, text, html, code);
    }

    private boolean deliverLogged(String to, String subject, String text, String kind, String code,
            boolean requireEnabled) {
        boolean delivered = deliver(to, subject, text, requireEnabled);
        addToOutbox(kind, to, subject, text, null, code);
        return delivered;
    }

    private boolean deliver(String to, String subject, String text) {
        return deliver(to, subject, text, true);
    }

    private boolean deliver(String to, String subject, String text, boolean requireEnabled) {
        JavaMailSender sender = usableSender();
        if ((requireEnabled && !enabled) || sender == null) {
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

package com.planner.auth;

import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.PASSWORD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.InstantSource;
import java.time.ZoneOffset;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.planner.account.AccountDeletionService;
import com.planner.notification.ReminderMailer;
import com.planner.user.UserRepository;

import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeBodyPart;
import jakarta.mail.internet.MimeMultipart;
import jakarta.mail.internet.MimeUtility;

@SpringBootTest(properties = "planner.mail.enabled=true")
@AutoConfigureMockMvc(printOnlyOnFailure = false, print = org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint.NONE)
@AutoConfigureTestDatabase
class EmailLoginApiTests {
    private static final String BASE = "/api/auth/email-login/";

    @TestConfiguration(proxyBeanMethods = false)
    static class Fixture {
        volatile Instant now = Instant.parse("2030-01-01T00:00:00Z");
        @Bean @Primary Clock emailLoginTestClock() { return ((InstantSource) () -> now).withZone(ZoneOffset.UTC); }
        @Bean EmailLoginFakeSender emailLoginSender() { return new EmailLoginFakeSender(); }
        void advance(int seconds) { now = now.plusSeconds(seconds); }
    }

    static class EmailLoginFakeSender extends JavaMailSenderImpl {
        volatile MimeMessage last;
        @Override public void send(MimeMessage message) {
            try {
                var to = message.getRecipients(Message.RecipientType.TO);
                if (to != null && to.length > 0 && to[0].toString().startsWith("fail@")) {
                    throw new MailSendException("simulated failure");
                }
            } catch (MessagingException failed) {
                throw new MailPreparationException(failed);
            }
            last = message;
        }
        @Override public void send(MimeMessage... messages) {
            for (MimeMessage message : messages) send(message);
        }
        @Override public void send(SimpleMailMessage... messages) {
            throw new UnsupportedOperationException("email login sends HTML mail only");
        }
    }

    @Autowired MockMvc mvc;
    @Autowired Fixture time;
    @Autowired EmailLoginFakeSender sender;
    @Autowired AuthService auth;
    @Autowired UserRepository users;
    @Autowired EmailLoginService logins;
    @Autowired AccountDeletionService deletions;

    private ResultActions submit(String path, String json) throws Exception {
        return mvc.perform(post(path).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private String request(String email) throws Exception {
        sender.last = null;
        ThreadPoolExecutor pool = (ThreadPoolExecutor) ReflectionTestUtils.getField(logins, "workers");
        long before = pool.getCompletedTaskCount();
        String body = submit(BASE + "request", "{\"email\":\"" + email + "\"}").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        for (int i = 0; i < 300 && pool.getCompletedTaskCount() == before; i++) Thread.sleep(10);
        assertThat(pool.getCompletedTaskCount()).isGreaterThan(before);
        return body;
    }

    private MimeMultipart multipart() throws Exception {
        assertThat(sender.last).isNotNull();
        assertThat(sender.last.getContent()).isInstanceOf(MimeMultipart.class);
        MimeMultipart related = (MimeMultipart) sender.last.getContent();
        assertThat(related.getContentType()).startsWith("multipart/related");
        assertThat(related.getCount()).isEqualTo(2);
        assertThat(related.getBodyPart(0).getContentType()).startsWith("multipart/alternative");
        assertThat(related.getBodyPart(1).getContentType()).startsWith("image/png");
        assertThat(((MimeBodyPart) related.getBodyPart(1)).getContentID()).contains(ReminderMailer.ICON_CID);
        assertThat(String.valueOf(related.getBodyPart(1).getDisposition())).isEqualToIgnoringCase("inline");
        byte[] icon = related.getBodyPart(1).getInputStream().readAllBytes();
        assertThat(icon).isEqualTo(java.nio.file.Files.readAllBytes(
                java.nio.file.Path.of("src/main/resources/email/pentask-icon.png")));
        MimeMultipart parts = (MimeMultipart) related.getBodyPart(0).getContent();
        assertThat(parts.getCount()).isEqualTo(2);
        assertThat(parts.getBodyPart(0).getContentType()).startsWith("text/plain");
        assertThat(parts.getBodyPart(1).getContentType()).startsWith("text/html");
        return parts;
    }

    private String textPart() throws Exception {
        return multipart().getBodyPart(0).getContent().toString();
    }

    private String htmlPart() throws Exception {
        return multipart().getBodyPart(1).getContent().toString();
    }

    private String code() throws Exception {
        Matcher matcher = Pattern.compile("인증번호: ([0-9]{6})\\n").matcher(textPart());
        assertThat(matcher.find()).isTrue();
        String code = matcher.group(1);
        assertThat(htmlPart()).contains(code);
        return code;
    }

    private ResultActions verify(String email, String code, boolean rememberMe) throws Exception {
        return submit(BASE + "verify", "{\"email\":\"" + email + "\",\"code\":\"" + code
                + "\",\"rememberMe\":" + rememberMe + "}");
    }

    @Test
    void configGenericResponseAndStyledHtmlMail() throws Exception {
        mvc.perform(get(BASE + "config")).andExpect(status().isOk()).andExpect(jsonPath("$.enabled").value(true));
        submit(BASE + "request", "{\"email\":\"not-an-email\"}").andExpect(status().isBadRequest());
        String missing = request("missing-login@example.com");
        assertThat(sender.last).isNull();
        auth.createUser("known-login@example.com", PASSWORD, "테스트");
        String known = request(" Known-Login@EXAMPLE.COM ");
        assertThat(known).isEqualTo(missing).doesNotContain(code());
        assertThat(sender.last.getAllRecipients()[0].toString()).isEqualTo("known-login@example.com");
        assertThat(MimeUtility.decodeText(sender.last.getSubject())).contains("이메일 로그인 인증번호");
        String code = code();
        assertThat(textPart()).contains("10분").contains("인증번호를 알려 주지 마세요");
        assertThat(htmlPart()).contains("<!DOCTYPE html>", "<html lang=\"ko\">", "background:#F4F7F6",
                "border-radius:24px", "font-size:36px", "letter-spacing:10px", code, "10분", "최대 5회",
                "src=\"cid:" + ReminderMailer.ICON_CID + "\"", "alt=\"pentask\"")
                .doesNotContain("알림을 꺼", "<script", ">p</td>");
        for (String local : new String[]{"known-login", "missing-login"}) {
            submit(BASE + "request", "{\"email\":\"" + local + "@example.com\"}")
                    .andExpect(status().isTooManyRequests());
        }
    }

    @Test
    void verifyIssuesSessionRememberCookieAndCodeIsSingleUse() throws Exception {
        String email = "email-login-session@example.com";
        auth.createUser(email, PASSWORD, "세션테스트");
        request(email);
        String code = code();
        String wrong = code.equals("000000") ? "000001" : "000000";
        verify(email, wrong, true).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("인증번호가 올바르지 않거나 만료되었습니다. 5회 실패하면 다시 요청해 주세요."));
        var result = verify(email, code, true).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.nickname").value("세션테스트"))
                .andReturn();
        var session = (MockHttpSession) result.getRequest().getSession(false);
        assertThat(session).isNotNull();
        assertThat(result.getResponse().getCookie("PLANNER_REMEMBER")).isNotNull();
        verify(email, code, false).andExpect(status().isBadRequest());
        mvc.perform(get("/api/auth/me").session(session)).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void onlyAFreshEmailCodeOffersRecoveryAndItNeverSignsInWithoutConfirmation() throws Exception {
        String email = "mail-recovery@example.com";
        Long id = auth.createUser(email, PASSWORD, "메일 복구").getId();
        request(email);
        String oldCode = code();
        time.advance(1);
        deletions.requestDeletion(id);
        verify(email, oldCode, true).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.recoveryTicket").doesNotExist());
        time.advance(60);
        request(email);
        String fresh = code();
        var offer = verify(email, fresh, false).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_RECOVERY_REQUIRED")).andReturn();
        var session = (MockHttpSession) offer.getRequest().getSession(false);
        assertThat(session.getAttribute(LoginSession.USER_ID)).isNull();
        verify(email, fresh, false).andExpect(status().isBadRequest());
        String ticket = JsonPath.read(offer.getResponse().getContentAsString(), "$.recoveryTicket");
        var restored = mvc.perform(post("/api/auth/recover").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recoveryTicket\":\"" + ticket + "\",\"rememberMe\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id)).andReturn();
        assertThat(restored.getResponse().getCookie("PLANNER_REMEMBER")).isNull();
        assertThat(users.findById(id).orElseThrow().isDeletionPending()).isFalse();
    }

    @Test
    void exhaustedExpiredAndReplacedCodesFail() throws Exception {
        String attemptsEmail = "email-login-attempts@example.com";
        auth.createUser(attemptsEmail, PASSWORD, "테스트");
        request(attemptsEmail);
        String first = code();
        String wrong = first.equals("000000") ? "000001" : "000000";
        for (int i = 0; i < 5; i++) verify(attemptsEmail, wrong, false).andExpect(status().isBadRequest());
        verify(attemptsEmail, first, false).andExpect(status().isBadRequest());

        String expiredEmail = "email-login-expired@example.com";
        auth.createUser(expiredEmail, PASSWORD, "테스트");
        request(expiredEmail);
        String expiredCode = code();
        time.advance(600);
        verify(expiredEmail, expiredCode, false).andExpect(status().isBadRequest());

        String replacedEmail = "email-login-replaced@example.com";
        auth.createUser(replacedEmail, PASSWORD, "테스트");
        request(replacedEmail);
        String oldCode = code();
        time.advance(60);
        request(replacedEmail);
        String newCode = code();
        assertThat(newCode).isNotEqualTo(oldCode);
        verify(replacedEmail, oldCode, false).andExpect(status().isBadRequest());
        verify(replacedEmail, newCode, false).andExpect(status().isOk());
    }

    @Test
    void limitsCodeRequestsPerEmailToFivePerFifteenMinutes() throws Exception {
        String email = "email-login-rate@example.com";
        auth.createUser(email, PASSWORD, "제한");
        for (int i = 0; i < 5; i++) {
            if (i > 0) time.advance(60);
            request(email);
        }
        time.advance(60);
        submit(BASE + "request", "{\"email\":\"" + email + "\"}")
                .andExpect(status().isTooManyRequests());
        time.advance(601);
        request(email);
    }

    @Test
    void failedDeliveryUnknownAndChangedAccountNeverAuthorize() throws Exception {
        String failed = "fail@example.com";
        auth.createUser(failed, PASSWORD, "테스트");
        String normal = request("absent-login@example.com");
        assertThat(request(failed)).isEqualTo(normal);
        assertThat(sender.last).isNull();
        verify(failed, "123456", false).andExpect(status().isBadRequest());
        verify("absent-login@example.com", "123456", false).andExpect(status().isBadRequest());

        String changed = "changed-login@example.com";
        var user = auth.createUser(changed, PASSWORD, "테스트");
        request(changed);
        String changedCode = code();
        user.invalidateSessions();
        users.saveAndFlush(user);
        verify(changed, changedCode, false).andExpect(status().isBadRequest());
    }
}

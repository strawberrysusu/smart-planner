package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import com.planner.user.User;
import com.planner.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;

@SpringBootTest(properties = {"KAKAO_APP_ID=12345", "KAKAO_ADMIN_KEY=mock-only"})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE, printOnlyOnFailure = false)
@AutoConfigureTestDatabase
class KakaoUnlinkWebhookTests {
    private static final String AUTH = "KakaoAK mock-only";
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired SocialIdentityRepository identities;
    @Autowired PersistentLoginRepository tokens;
    @Autowired JdbcTemplate db;
    @Autowired PlatformTransactionManager transactions;

    @Test void unlinkTwiceRevokesOnlyTheLinkedUsersSessionsOnceAndPreservesAccountAndOtherLogins() throws Exception {
        User owner = linked("1001");
        User other = linked("1002");
        identities.saveAndFlush(new SocialIdentity("naver", key("1001"), owner));
        tokens.saveAndFlush(device("a", owner));
        tokens.saveAndFlush(device("b", other));
        for (int i = 0; i < 2; i++) {
            mvc.perform(callback("1001", "UNLINK_FROM_APPS")).andExpect(status().isOk());
        }
        User remaining = users.findById(owner.getId()).orElseThrow();
        assertThat(remaining.getSessionVersion()).isEqualTo(owner.getSessionVersion() + 1);
        assertThat(remaining.getEmail()).isEqualTo(owner.getEmail());
        assertThat(remaining.isDeletionPending()).isFalse();
        assertThat(identities.findOwner("kakao", key("1001"))).isEmpty();
        assertThat(identities.findOwner("naver", key("1001"))).get().extracting(User::getId).isEqualTo(owner.getId());
        assertThat(tokens.existsById("a".repeat(64))).isFalse();
        assertThat(tokens.existsById("b".repeat(64))).isTrue();
        assertThat(identities.findOwner("kakao", key("1002"))).get().extracting(User::getSessionVersion)
                .isEqualTo(other.getSessionVersion());
    }

    @ParameterizedTest
    @CsvSource({"2001,ACCOUNT_DELETE", "2002,FORCED_ACCOUNT_DELETE", "2003,UNLINK_FROM_ADMIN", "2004,INCOMPLETE_SIGN_UP"})
    void otherKakaoUnlinkReasonsPreserveTheLocalAccount(String subject, String reason) throws Exception {
        User owner = linked(subject);
        mvc.perform(callback(subject, reason)).andExpect(status().isOk());
        assertThat(identities.findOwner("kakao", key(subject))).isEmpty();
        assertThat(users.existsById(owner.getId())).isTrue();
    }

    @Test void rejectsWrongCredentialsHostAndAmbiguousRequestsAndIgnoresUnknownUsers() throws Exception {
        User owner = linked("3001");
        String reason = "ACCOUNT_DELETE";
        mvc.perform(form("3001", reason)).andExpect(status().isForbidden());
        mvc.perform(form("3001", reason).header(HttpHeaders.AUTHORIZATION, "KakaoAK invalid"))
                .andExpect(status().isForbidden());
        mvc.perform(callback("3001", reason).header(HttpHeaders.AUTHORIZATION, AUTH)).andExpect(status().isForbidden());
        mvc.perform(callback("3001", reason).secure(false)).andExpect(status().isForbidden());
        mvc.perform(callback("3001", reason).with(req -> {
            req.setServerName("example.invalid");
            return req;
        })).andExpect(status().isForbidden());
        mvc.perform(callback("3001", reason).with(req -> {
            req.setParameter("app_id", "99999");
            return req;
        })).andExpect(status().isForbidden());
        mvc.perform(callback("3001", reason).param("app_id", "wrong")).andExpect(status().isForbidden());
        mvc.perform(callback("3001", reason).param("user_id", "3002")).andExpect(status().isOk());
        mvc.perform(callback("3001", "UNKNOWN")).andExpect(status().isOk());
        mvc.perform(callback("9999", reason)).andExpect(status().isOk());
        assertThat(identities.findOwner("kakao", key("3001"))).get().extracting(User::getSessionVersion)
                .isEqualTo(owner.getSessionVersion());
    }

    @Test void disabledWithoutConfiguredKey() throws Exception {
        var disabled = new KakaoUnlinkWebhook("12345", "", users, db, transactions);
        MockMvcBuilders.standaloneSetup(disabled).build()
                .perform(form("4001", "ACCOUNT_DELETE").header(HttpHeaders.AUTHORIZATION, "KakaoAK "))
                .andExpect(status().isForbidden());
    }

    private User linked(String subject) {
        User owner = users.saveAndFlush(new User("unlink-" + subject + "@example.test", "mock-hash", "임시회원"));
        identities.saveAndFlush(new SocialIdentity("kakao", key(subject), owner));
        return owner;
    }

    private static byte[] key(String subject) {
        return SocialAccountService.key("kakao", subject);
    }

    private static PersistentLogin device(String prefix, User user) {
        return new PersistentLogin(prefix.repeat(64), user.getId(), user.getSessionVersion(), Instant.now().plusSeconds(600));
    }

    private static MockHttpServletRequestBuilder callback(String subject, String reason) {
        return form(subject, reason).header(HttpHeaders.AUTHORIZATION, AUTH);
    }

    private static MockHttpServletRequestBuilder form(String subject, String reason) {
        return post("/oauth/kakao/unlink").secure(true).with(req -> {
            req.setServerName("pentask.duckdns.org");
            req.setServerPort(443);
            return req;
        }).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("app_id", "12345").param("user_id", subject).param("referrer_type", reason);
    }
}

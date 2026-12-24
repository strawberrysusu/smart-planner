package com.planner.account;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.time.Clock;
import java.util.concurrent.Flow;

import com.planner.team.TeamShares;
import com.planner.user.User;
import com.planner.user.UserRepository;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

class KakaoUnlinkTests {
    private static final String SUBJECT = "9007199254740993";
    private static final KakaoUnlink.Target TARGET = new KakaoUnlink.Target(SUBJECT.getBytes(UTF_8));
    private final HttpClient http = mock(HttpClient.class);
    private final KakaoUnlink unlink = new KakaoUnlink("test-only", new JsonMapper(), http);

    @SuppressWarnings("unchecked")
    private static HttpResponse<byte[]> response(int status, String body) {
        HttpResponse<byte[]> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body.getBytes(UTF_8));
        return response;
    }

    @Test void sendsOnlyTheKakaoUserNumberInTheFormBody() throws Exception {
        var success = response(200, "{\"id\":" + SUBJECT + "}");
        when(http.<byte[]>send(any(), any())).thenReturn(success);
        unlink.afterDeletion(TARGET);

        var sent = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(sent.capture(), any());
        var request = sent.getValue();
        assertThat(request.method()).isEqualTo("POST");
        assertThat(request.uri().toString()).isEqualTo("https://kapi.kakao.com/v1/user/unlink");
        assertThat(request.headers().firstValue("Authorization")).contains("KakaoAK test-only");
        assertThat(request.headers().firstValue("Content-Type").orElseThrow()).startsWith("application/x-www-form-urlencoded");
        StringBuilder body = new StringBuilder();
        request.bodyPublisher().orElseThrow().subscribe(new Flow.Subscriber<ByteBuffer>() {
            public void onSubscribe(Flow.Subscription subscription) { subscription.request(Long.MAX_VALUE); }
            public void onNext(ByteBuffer part) { body.append(UTF_8.decode(part)); }
            public void onError(Throwable error) { throw new AssertionError(error); }
            public void onComplete() {}
        });
        assertThat(body.toString()).isEqualTo("target_id_type=user_id&target_id=" + SUBJECT);
        assertThat(TARGET.toString()).doesNotContain(SUBJECT);
    }

    @Test void retriesConnectionErrorsButStopsAfterThreeAttempts() throws Exception {
        when(http.<byte[]>send(any(), any())).thenThrow(new IOException("offline"));
        unlink.afterDeletion(TARGET);
        verify(http, times(3)).send(any(), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 503})
    void stopsRetryingWhenTheNextAttemptSucceeds(int status) throws Exception {
        var temporary = response(status, "");
        var success = response(200, "{\"id\":" + SUBJECT + "}");
        when(http.<byte[]>send(any(), any())).thenReturn(temporary).thenReturn(success);
        unlink.afterDeletion(TARGET);
        verify(http, times(2)).send(any(), any());
    }

    @Test void alreadyUnlinkedAndMalformedResponsesAreNotRetried() throws Exception {
        var absent = response(400, "{\"code\":-101}");
        var malformed = response(200, "bad response");
        when(http.<byte[]>send(any(), any())).thenReturn(absent).thenReturn(malformed);
        unlink.afterDeletion(TARGET);
        verify(http).send(any(), any());
        unlink.afterDeletion(TARGET);
        verify(http, times(2)).send(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "0", "01", "-1", "1&target_id=2", "12345678901234567890", "１２"})
    void invalidSubjectsAreNotSent(String subject) {
        unlink.afterDeletion(new KakaoUnlink.Target(subject.getBytes(UTF_8)));
        verifyNoInteractions(http);
    }

    @Test void missingAdminKeyNeverMakesARequest() {
        new KakaoUnlink(" ", new JsonMapper(), http).afterDeletion(TARGET);
        verifyNoInteractions(http);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestBeans {
        @Bean Clock deletionClock() { return Clock.systemUTC(); }
        @Bean HttpClient mockHttp() { return mock(HttpClient.class); }
        @Bean KakaoUnlink listener(HttpClient client) { return new KakaoUnlink("test-only", new JsonMapper(), client); }
    }

    @Nested
    @DataJpaTest
    @Import({TestBeans.class, AccountDeletionService.class, TeamShares.class})
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    class FinalDeletion {
        @Autowired UserRepository users;
        @Autowired JdbcTemplate db;
        @Autowired AccountDeletionService deletions;
        @Autowired PlatformTransactionManager transactions;
        @Autowired HttpClient client;

        @Test void onlyCommittedFinalDeletionUnlinksKakaoAfterTheGracePeriod() throws Exception {
            var success = response(200, "{\"id\":" + SUBJECT + "}");
            when(client.<byte[]>send(any(), any())).thenReturn(success);
            Long id = users.save(new User("unlink@example.test", "test-hash", "테스트")).getId();
            String sql = "insert into social_identities (provider, provider_subject, user_id) values (?, ?, ?)";
            db.update(sql, "naver", "123".getBytes(UTF_8), id);
            db.update(sql, "kakao", SUBJECT.getBytes(UTF_8), id);
            var due = deletions.requestDeletion(id).scheduledFor().plusSeconds(1);
            assertThat(deletions.purgeDue(due.minusDays(1), 1)).isZero();
            verifyNoInteractions(client);

            var tx = new TransactionTemplate(transactions);
            tx.executeWithoutResult(status -> {
                assertThat(deletions.purgeDue(due, 1)).isOne();
                verifyNoInteractions(client);
                status.setRollbackOnly();
            });
            assertThat(users.existsById(id)).isTrue();
            verifyNoInteractions(client);
            tx.executeWithoutResult(status -> {
                assertThat(deletions.purgeDue(due, 1)).isOne();
                verifyNoInteractions(client);
            });
            assertThat(users.existsById(id)).isFalse();
            assertThat(db.queryForObject("select count(*) from social_identities where user_id = ?", Integer.class, id)).isZero();
            verify(client).send(any(), any());
        }
    }
}

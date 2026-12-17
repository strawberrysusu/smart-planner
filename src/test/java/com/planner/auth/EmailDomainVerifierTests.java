package com.planner.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import javax.naming.NameNotFoundException;
import javax.naming.NamingException;

import org.junit.jupiter.api.Test;

class EmailDomainVerifierTests {

    private static final class MutableClock extends Clock {
        Instant now = Instant.parse("2030-01-01T00:00:00Z");

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private static EmailDomainVerifier verifier(EmailDomainVerifier.Lookup lookup) {
        return new EmailDomainVerifier(true, new MutableClock(), lookup);
    }

    @Test
    void acceptsDomainWithMxRecord() {
        EmailDomainVerifier verifier = verifier(domain -> {
            assertThat(domain).isEqualTo("example.com");
            return new EmailDomainVerifier.Records(List.of("10 mail.example.com."), false);
        });
        assertThat(verifier.accepts("User@Example.COM")).isTrue();
    }

    @Test
    void rejectsNullMxEvenWhenAddressRecordExists() {
        EmailDomainVerifier verifier = verifier(domain -> new EmailDomainVerifier.Records(List.of("0 ."), true));
        assertThat(verifier.accepts("user@example.com")).isFalse();
    }

    @Test
    void fallsBackToAddressRecordWhenMxIsMissing() {
        assertThat(verifier(domain -> new EmailDomainVerifier.Records(List.of(), true)).accepts("user@example.com"))
                .isTrue();
        assertThat(verifier(domain -> new EmailDomainVerifier.Records(List.of(), false)).accepts("user@example.com"))
                .isFalse();
    }

    @Test
    void rejectsMissingDomain() {
        EmailDomainVerifier verifier = verifier(domain -> {
            throw new NameNotFoundException(domain);
        });
        assertThat(verifier.accepts("a@a.com")).isFalse();
    }

    @Test
    void doesNotBlockSignupWhenDnsIsTemporarilyUnavailable() {
        AtomicInteger calls = new AtomicInteger();
        EmailDomainVerifier verifier = verifier(domain -> {
            if (calls.incrementAndGet() == 1) throw new NamingException("timeout");
            return new EmailDomainVerifier.Records(List.of("10 mail.example.com."), false);
        });
        assertThat(verifier.accepts("user@example.com")).isTrue();
        assertThat(verifier.accepts("user@example.com")).isTrue();
        assertThat(calls).hasValue(2);
    }

    @Test
    void cachesResultUntilExpiry() {
        MutableClock clock = new MutableClock();
        AtomicInteger calls = new AtomicInteger();
        EmailDomainVerifier verifier = new EmailDomainVerifier(true, clock, domain -> {
            calls.incrementAndGet();
            throw new NameNotFoundException(domain);
        });
        assertThat(verifier.accepts("a@a.com")).isFalse();
        clock.now = clock.now.plus(Duration.ofMinutes(9));
        assertThat(verifier.accepts("a@a.com")).isFalse();
        assertThat(calls).hasValue(1);
        clock.now = clock.now.plus(Duration.ofMinutes(2));
        assertThat(verifier.accepts("a@a.com")).isFalse();
        assertThat(calls).hasValue(2);
    }

    @Test
    void disabledCheckAcceptsEverythingWithoutLookup() {
        EmailDomainVerifier verifier = new EmailDomainVerifier(false, Clock.systemUTC(), domain -> {
            throw new AssertionError("lookup should not run");
        });
        assertThat(verifier.accepts("a@a.com")).isTrue();
    }

    @Test
    void rejectsMalformedAddress() {
        assertThat(verifier(domain -> {
            throw new AssertionError("lookup should not run");
        }).accepts("no-at-sign")).isFalse();
    }
}

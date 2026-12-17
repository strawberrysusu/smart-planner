package com.planner.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Hashtable;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.naming.Context;
import javax.naming.NameNotFoundException;
import javax.naming.NamingEnumeration;
import javax.naming.NamingException;
import javax.naming.directory.Attribute;
import javax.naming.directory.Attributes;
import javax.naming.directory.DirContext;
import javax.naming.directory.InitialDirContext;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// 가입 인증번호를 보내기 전에 이메일 도메인이 실제로 메일을 받을 수 있는지 확인한다.
// MX 가 없으면 RFC 5321 에 따라 A/AAAA 를 사용할 수 있고, MX 가 "0 ." 인 도메인은 메일을 받지 않는다.
@Component
public class EmailDomainVerifier {
    private static final Logger log = LoggerFactory.getLogger(EmailDomainVerifier.class);
    private static final Duration CACHE_TTL = Duration.ofMinutes(10);
    private static final int CACHE_LIMIT = 1024;
    private static final int DNS_TIMEOUT_MS = 2000;

    @FunctionalInterface
    interface Lookup {
        Records lookup(String domain) throws NamingException;
    }

    record Records(List<String> mx, boolean address) {
    }

    private record Cached(boolean accepted, Instant checkedAt) {
    }

    private final boolean enabled;
    private final Clock clock;
    private final Lookup lookup;
    private final Map<String, Cached> cache = new HashMap<>();

    @Autowired
    public EmailDomainVerifier(@Value("${planner.signup.email-domain-check.enabled:true}") boolean enabled, Clock clock) {
        this(enabled, clock, EmailDomainVerifier::lookupDns);
    }

    EmailDomainVerifier(boolean enabled, Clock clock, Lookup lookup) {
        this.enabled = enabled;
        this.clock = clock;
        this.lookup = lookup;
    }

    static EmailDomainVerifier disabled() {
        return new EmailDomainVerifier(false, Clock.systemUTC(), domain -> new Records(List.of(), false));
    }

    public boolean accepts(String email) {
        if (!enabled) return true;
        String domain = domainOf(email);
        if (domain == null) return false;

        Instant now = clock.instant();
        synchronized (this) {
            Cached cached = cache.get(domain);
            if (cached != null && !now.isAfter(cached.checkedAt().plus(CACHE_TTL))) {
                return cached.accepted();
            }
        }

        boolean accepted;
        try {
            Records records = lookup.lookup(domain);
            accepted = records != null && accepts(records);
        } catch (NameNotFoundException absent) {
            accepted = false;
        } catch (NamingException unavailable) {
            // 일시적인 DNS 장애로 올바른 가입까지 막지 않는다. 이 결과는 캐시하지 않는다.
            log.warn("이메일 도메인 확인 실패: {}", unavailable.getClass().getSimpleName());
            return true;
        }

        synchronized (this) {
            if (cache.size() >= CACHE_LIMIT) {
                cache.values().removeIf(entry -> !now.isBefore(entry.checkedAt().plus(CACHE_TTL)));
                if (cache.size() >= CACHE_LIMIT) cache.clear();
            }
            cache.put(domain, new Cached(accepted, now));
        }
        return accepted;
    }

    private static boolean accepts(Records records) {
        if (!records.mx().isEmpty()) {
            return records.mx().stream().anyMatch(record -> !isNullMx(record));
        }
        return records.address();
    }

    private static boolean isNullMx(String record) {
        String[] parts = record.trim().split("\\s+");
        return parts.length >= 2 && ".".equals(parts[parts.length - 1]);
    }

    private static String domainOf(String email) {
        if (email == null) return null;
        int at = email.indexOf('@');
        if (at <= 0 || at == email.length() - 1) return null;
        return email.substring(at + 1).toLowerCase(Locale.ROOT);
    }

    private static Records lookupDns(String domain) throws NamingException {
        Hashtable<String, String> environment = new Hashtable<>();
        environment.put(Context.INITIAL_CONTEXT_FACTORY, "com.sun.jndi.dns.DnsContextFactory");
        environment.put("com.sun.jndi.dns.timeout.initial", String.valueOf(DNS_TIMEOUT_MS));
        environment.put("com.sun.jndi.dns.timeout.retries", "1");
        DirContext context = new InitialDirContext(environment);
        try {
            List<String> mx = records(context, domain, "MX");
            if (!mx.isEmpty()) return new Records(mx, false);
            boolean address = !records(context, domain, "A").isEmpty()
                    || !records(context, domain, "AAAA").isEmpty();
            return new Records(List.of(), address);
        } finally {
            context.close();
        }
    }

    private static List<String> records(DirContext context, String domain, String type) throws NamingException {
        Attributes attributes = context.getAttributes(domain, new String[] { type });
        Attribute attribute = attributes.get(type);
        if (attribute == null) return List.of();
        List<String> values = new ArrayList<>();
        NamingEnumeration<?> all = attribute.getAll();
        while (all.hasMore()) {
            Object value = all.next();
            if (value != null) values.add(value.toString());
        }
        return List.copyOf(values);
    }
}

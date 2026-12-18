package com.planner.common;

import com.planner.user.UserRepository;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class CreationRequests {
    private final UserRepository users;
    private final EntityManager db;
    private final ObjectMapper json;

    public CreationRequests(UserRepository users, EntityManager db, ObjectMapper json) {
        this.users = users;
        this.db = db;
        this.json = json;
    }

    @Transactional
    public boolean run(Long owner, String operation, String key, Object input, Runnable create) {
        if (key == null) {
            create.run();
            return true;
        }
        if (!key.matches("[A-Za-z0-9-]{1,64}")) {
            throw new InvalidField("requestId", "요청 번호가 올바르지 않습니다.");
        }
        var user = users.findByIdForUpdate(owner).orElseThrow();
        String scoped = hash(operation + "/" + key);
        String digest = hash(json.writeValueAsString(input));
        var prior = db.createQuery("select r from CreationReceipt r where r.owner = :user and r.requestKey = :key",
                CreationReceipt.class).setParameter("user", user).setParameter("key", scoped).getSingleResultOrNull();
        if (prior != null) {
            if (!prior.digest.equals(digest)) {
                throw new RuleException(HttpStatus.CONFLICT, "다른 내용에 사용된 요청 번호입니다.");
            }
            return false;
        }
        create.run();
        var receipt = new CreationReceipt();
        receipt.owner = user;
        receipt.requestKey = scoped;
        receipt.digest = digest;
        db.persist(receipt);
        return true;
    }

    private static String hash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}

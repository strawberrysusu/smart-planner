package com.planner.auth;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.user.User;
import com.planner.user.UserRepository;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    private final String dummyHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.dummyHash = passwordEncoder.encode("not-a-real-password");
    }

    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public boolean emailExists(String email) {
        return userRepository.existsByEmail(normalizeEmail(email));
    }

    public User createUser(String email, String rawPassword, String nickname) {
        return createUserWithPasswordHash(email, passwordEncoder.encode(rawPassword), nickname);
    }

    User createUserWithPasswordHash(String email, String passwordHash, String nickname) {
        User user = new User(normalizeEmail(email), passwordHash, nickname.trim());
        return userRepository.save(user);
    }

    public User login(String email, String rawPassword) {
        User user = verifyLoginPassword(email, rawPassword);
        return user == null || user.isDeletionPending() ? null : user;
    }

    // 탈퇴 대기 회원의 비밀번호 확인은 복구 절차에서만 사용한다. 계정 연결에는 login을 사용한다.
    User verifyLoginPassword(String email, String rawPassword) {
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            return null;
        }

        String normalized = normalizeEmail(email);
        if (normalized.length() > 100 || !SignupValidator.looksLikeEmail(normalized)) {
            passwordEncoder.matches(rawPassword, dummyHash);
            return null;
        }

        Optional<User> found = userRepository.findByEmail(normalized);
        if (found.isEmpty()) {
            passwordEncoder.matches(rawPassword, dummyHash);
            return null;
        }

        User user = found.get();
        if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            return null;
        }
        if (!user.isEmailVerified()) {
            return null;
        }
        return user;
    }

    public User findUser(Long id) {
        return userRepository.findById(id).orElse(null);
    }

    @Transactional
    public boolean logoutAll(Long userId, int sessionVersion) {
        var user = userRepository.findByIdForUpdate(userId).orElse(null);
        if (user == null || user.isDeletionPending() || user.getSessionVersion() != sessionVersion) return false;
        user.logoutAllDevices();
        return true;
    }

    @Transactional
    public String localKey(Long userId, int sessionVersion) {
        User user = userRepository.findByIdForUpdate(userId).orElse(null);
        if (user == null || user.getSessionVersion() != sessionVersion) {
            return null;
        }
        return user.ensureLocalKey();
    }

}

package com.planner.auth;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.planner.user.User;
import com.planner.user.UserRepository;

// 가입과 로그인의 실제 일을 하는 곳. 컨트롤러는 요청을 받아 여기에 시키고, 결과를 보고 답을 정한다
@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    // 없는 이메일로 로그인할 때 대신 비교하는 가짜 값.
    // 있는 이메일일 때와 걸리는 시간을 비슷하게 만들어서, 시간 차이로 가입 여부를 알아내지 못하게 한다
    private final String dummyHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.dummyHash = passwordEncoder.encode("not-a-real-password");
    }

    // 이메일을 한 가지 모양으로 맞춘다. 앞뒤 빈칸을 떼고 전부 소문자로 바꾼다.
    // 가입과 로그인이 똑같이 이 메서드를 거치므로 "A@b.com" 과 "a@b.com" 은 같은 사람이다
    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    // 이미 가입된 이메일인지
    public boolean emailExists(String email) {
        return userRepository.existsByEmail(normalizeEmail(email));
    }

    // 새 회원을 DB에 저장한다
    public User createUser(String email, String rawPassword, String nickname) {
        // 비밀번호는 되돌릴 수 없는 값으로 바꿔서 저장한다. 원래 비밀번호는 여기서 버려진다
        String passwordHash = passwordEncoder.encode(rawPassword);
        User user = new User(normalizeEmail(email), passwordHash, nickname.trim());
        return userRepository.save(user);
    }

    // 이메일과 비밀번호가 맞으면 그 회원을, 틀리면 null 을 돌려준다
    public User login(String email, String rawPassword) {
        // 가입할 때 72바이트를 넘는 비밀번호는 받지 않았으므로, 넘으면 맞을 수가 없다
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            return null;
        }

        // 가입 때와 같은 이메일 모양 검사(영문·숫자 등 ASCII 만, 100자 이하)를 통과하지 못하면 그런 회원은 있을 수 없다.
        // DB 를 찾아보지 않고 없는 이메일과 똑같이 답한다 (독립 리뷰 A2·D4·E2).
        // 운영 MySQL 은 'kím@…'(악센트), 'ｋim@…'(전각), 'k​im@…'(보이지 않는 글자)를 'kim@…' 과 같은 이메일로 찾아 준다.
        // 로그인 시도 제한은 보낸 글자 그대로 세므로, 이렇게 바꿔 쓴 이메일마다 5번씩 새로 넣어 볼 수 있었다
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
        // 입력한 비밀번호를 같은 방식으로 바꿔서, 저장된 값과 같은지 비교한다
        if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            return null;
        }
        return user;
    }

    // 회원 번호로 회원을 찾는다. 없으면 null
    public User findUser(Long id) {
        return userRepository.findById(id).orElse(null);
    }

}

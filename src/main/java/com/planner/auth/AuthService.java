// ====================================================================================
// 이 파일 한눈에 보기: AuthService.java
// ====================================================================================
// [한마디로]
// 회원가입과 로그인의 "실제 일"을 하는 곳이에요. 서비스(Service)는 식당의 주방 같은 거예요.
// 주문 받는 직원(AuthController)이 주문서를 넘기면, 주방은 규칙대로 일하고 결과만 돌려줘요.
// 창고 담당(UserRepository)에게 부탁해서 DB 의 회원 장부를 보거나 적어요.
//
// [왜 필요한가요]
// 이메일을 어떤 모양으로 맞출지, 비밀번호를 어떻게 저장하고 비교할지 같은 규칙을 한 곳에
// 모아 둬요. 이 규칙이 컨트롤러 여기저기에 흩어지면, 가입과 로그인이 서로 다르게 움직여서
// 가입한 사람이 로그인하지 못하는 일이 생길 수 있어요.
//
// [사이트에서 언제 실행되나요]
// 가입 화면에서 가입을 요청하거나(POST /api/auth/signup), 로그인 화면에서 로그인할 때
// (POST /api/auth/login), 그리고 내 정보를 물을 때(GET /api/auth/me) AuthController 가 불러요.
// 기기에 저장한 글을 읽고 쓸 키를 요청할 때(GET /api/auth/local-key)도 여기서 회원을 확인해요.
//
// [앞뒤로 이어지는 파일]
// AuthController → 이 파일 → UserRepository(user 폴더, DB 에서 꺼내고 저장) / SignupValidator
//
// [이 파일에 나오는 낯선 말]
// - 서비스(@Service): "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요.
// - 해시(hash): 원래 값으로 되돌릴 수 없게 바꾼 값이에요. 비밀번호를 이렇게 바꿔서 저장해요.
// - PasswordEncoder: 비밀번호를 해시로 바꾸고, 입력한 것과 저장된 것이 같은지 비교해 주는 도구예요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입, 로그인, 로그아웃에 관한 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// - StandardCharsets: UTF-8 같은 글자 인코딩(글자를 바이트로 바꾸는 방식)의 이름 목록
// - Locale: 언어와 지역을 나타내는 자바 기본 도구. 소문자로 바꿀 때 기준으로 써요.
// - PasswordEncoder: 위에서 말한 비밀번호 변환·비교 도구
// - Service: "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표(@Service)
// - User, UserRepository: 회원 한 명(장부의 한 줄)과, 회원 장부를 다루는 창고 담당
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.user.User;
import com.planner.user.UserRepository;

// 가입과 로그인의 실제 일을 하는 곳이에요. 컨트롤러는 요청을 받아 여기에 시키고, 결과를 보고 답을 정해요.
//
// @Service: "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요.
// 스프링이 서버를 켤 때 이 클래스의 객체를 하나 만들어 보관해 두고, 필요한 곳(AuthController)에
// 넣어 줘요. 그래서 우리 코드에 new AuthService() 라는 줄이 없어요.
@Service
public class AuthService {

    // 회원 장부(DB)에서 꺼내고 적어 넣는 창고 담당이에요.
    // [이 한 줄을 왼쪽부터 읽어 보세요]
    // private   이 클래스 안의 코드가 직접 쓰는 칸이에요. 다른 클래스에서는 서비스의 메서드로 일을 부탁해요.
    // final     생성자에서 한 번 정한 뒤 이 칸에 다른 저장소를 다시 대입할 수 없어요. DB 내용은 바꿀 수 있어요.
    // UserRepository   칸에 어떤 종류의 값이 들어올 수 있는지 정한 타입이에요. 선언은 user 폴더에 있어요.
    // userRepository   이 칸에 붙인 이름이에요. 첫 글자가 소문자인 건 자바에서 흔히 쓰는 이름 짓기 관례예요.
    // ;         여기서 선언 한 문장이 끝나요. 줄바꿈을 해도 세미콜론이 나올 때까지 이어 쓸 수 있어요.
    // 이 줄만으로 회원을 찾지는 않아요. 아래 생성자가 칸을 채우고 login 안의 findByEmail에서 실제로 조회해요.
    private final UserRepository userRepository;
    // 비밀번호를 해시로 바꾸고 비교하는 도구예요.
    private final PasswordEncoder passwordEncoder;

    // 없는 이메일로 로그인할 때 대신 비교하는 가짜 값이에요.
    // 있는 이메일일 때와 걸리는 시간을 비슷하게 만들어서, 시간 차이로 가입 여부를 알아내지 못하게 해요.
    // 비밀번호 비교는 일부러 느리게 만들어져 있어서, 비교를 건너뛰면 눈에 띄게 빨리 끝나요.
    private final String dummyHash;

    // 생성자예요. 스프링이 서버를 켤 때 창고 담당과 비밀번호 도구를 찾아서 넣어 줘요(생성자 주입).
    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        // 오른쪽은 생성자가 방금 전달받은 값, 왼쪽 this.는 '지금 만드는 AuthService 자신의 칸'이에요.
        // 스프링이 필요한 저장소를 준비해서 건네는 과정을 의존성 주입이라고 해요. 회원 데이터 복사는 일어나지 않아요.
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        // 아무 비밀번호나 하나 해시로 바꿔 둬요. 로그인 때 가짜 비교용으로 쓰려고 미리 만들어 두는 거예요.
        this.dummyHash = passwordEncoder.encode("not-a-real-password");
    }

    // ------------------------------------------------------------------------------
    // normalizeEmail: 이메일 모양 맞추기
    // ------------------------------------------------------------------------------
    // [하는 일] 이메일의 앞뒤 빈칸을 떼고 전부 소문자로 바꿔요.
    // [언제 불리나요] 가입, 로그인, 중복 확인이 모두 이 메서드를 거쳐요.
    //   그래서 "A@b.com" 과 "a@b.com" 은 같은 사람으로 봐요.
    // [받는 것] email = 사람이 입력한 이메일 글자
    // [돌려주는 것] 모양을 맞춘 이메일 글자
    //
    // (문법) static 이라서 AuthService 객체를 만들지 않고도 AuthService.normalizeEmail(...) 로 불러요.
    public static String normalizeEmail(String email) {
        // trim() 은 앞뒤 빈칸을 떼고, toLowerCase 는 소문자로 바꿔요.
        // Locale.ROOT 는 "나라마다 다른 소문자 규칙을 쓰지 말고 늘 같은 규칙으로"라는 뜻이에요.
        return email.trim().toLowerCase(Locale.ROOT);
    }

    // 이미 가입된 이메일인지 알려 줘요. 모양을 맞춘 뒤 장부에서 찾아봐요.
    public boolean emailExists(String email) {
        return userRepository.existsByEmail(normalizeEmail(email));
    }

    // ------------------------------------------------------------------------------
    // createUser: 새 회원 저장
    // ------------------------------------------------------------------------------
    // [하는 일] 새 회원을 DB 에 저장해요.
    // [언제 불리나요] 가입 요청의 값 검사와 이메일 중복 확인을 통과했을 때 AuthController 가 불러요.
    // [받는 것] 이메일, 사람이 입력한 그대로의 비밀번호, 닉네임
    // [돌려주는 것] 저장된 회원(User). 번호(id)가 붙어 있어요.
    public User createUser(String email, String rawPassword, String nickname) {
        // 비밀번호는 되돌릴 수 없는 값(해시)으로 바꿔서 저장해요. 원래 비밀번호는 여기서 버려져요.
        // DB 가 유출돼도 원래 비밀번호는 알 수 없게 하려는 거예요.
        return createUserWithPasswordHash(email, passwordEncoder.encode(rawPassword), nickname);
    }

    // 인증번호 확인 전에 미리 바꿔 둔 비밀번호 해시로 회원을 저장해요.
    // 원래 비밀번호를 서버 메모리에 오래 들고 있지 않으려고 SignupVerificationService 가 해시를 맡아 둔다.
    User createUserWithPasswordHash(String email, String passwordHash, String nickname) {
        // 이메일은 모양을 맞추고 닉네임은 앞뒤 빈칸을 떼서 회원 객체(장부의 한 줄)를 만들어요.
        User user = new User(normalizeEmail(email), passwordHash, nickname.trim());
        // save 는 장부에 한 줄을 적어 넣고, 번호가 붙은 그 줄을 돌려줘요.
        return userRepository.save(user);
    }

    // ------------------------------------------------------------------------------
    // login: 로그인 확인
    // ------------------------------------------------------------------------------
    // [하는 일] 이메일과 비밀번호가 맞는지 확인해요.
    // [언제 불리나요] 로그인 요청이 오면 AuthController 의 login 이 불러요.
    // [받는 것] 이메일, 사람이 입력한 그대로의 비밀번호
    // [돌려주는 것] 맞으면 그 회원(User), 틀리면 null. 어느 쪽이 틀렸는지는 알려 주지 않아요.
    // [예로 따라가 보기]
    //   장부에 없는 이메일 "x@example.com" 으로 로그인을 시도했다면
    //   1) 이메일 모양은 검사를 통과해요. 2) 장부에서 찾아도 없어요.
    //   3) 가짜 값과 비교하는 시늉을 해서 걸리는 시간을 맞춘 뒤 null 을 돌려줘요.
    public User login(String email, String rawPassword) {
        // 1단계. 가입할 때 72바이트를 넘는 비밀번호는 받지 않았으므로, 넘으면 맞을 수가 없어요.
        // 바이트는 컴퓨터가 글자를 저장하는 크기 단위예요. 영문은 한 글자가 1바이트, 한글은 3바이트예요.
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            return null;
        }

        // 2단계. 가입 때와 같은 이메일 모양 검사(영문·숫자 등 ASCII 만, 100자 이하)를 통과하지 못하면
        // 그런 회원은 있을 수 없어요.
        // DB 를 찾아보지 않고 없는 이메일과 똑같이 답해요 (독립 리뷰 A2·D4·E2).
        // 운영 MySQL 은 'kím@…'(악센트), 'ｋim@…'(전각), 'k​im@…'(보이지 않는 글자)를 'kim@…' 과
        // 같은 이메일로 찾아 줘요.
        // 로그인 시도 제한은 보낸 글자 그대로 세므로, 이렇게 바꿔 쓴 이메일마다 5번씩 새로 넣어 볼 수 있었어요.
        //
        // (문법) || 는 "또는"이에요. 왼쪽이나 오른쪽 중 하나라도 맞으면 전체가 맞아요.
        // ! 는 "아니다"예요. 즉 "100자를 넘거나, 이메일 모양이 아니면"이라는 뜻이에요.
        String normalized = normalizeEmail(email);
        if (normalized.length() > 100 || !SignupValidator.looksLikeEmail(normalized)) {
            // 결과는 쓰지 않고 시간만 쓰는 비교예요. 없는 이메일도 걸리는 시간을 똑같이 만들려는 거예요.
            passwordEncoder.matches(rawPassword, dummyHash);
            return null;
        }

        // 3단계. 장부에서 이 이메일의 회원을 찾아요. 없을 수 있어서 Optional 로 돌아와요.
        // 예를 들어 "  A@Example.com "을 입력하면 normalized에는 "a@example.com"이 들어 있어요.
        // 결과가 0명이어도 정상적인 조회예요. Optional<User>는 '회원 하나가 있거나 비어 있음'을 표현해요.
        // 아래 isEmpty()에서 비어 있을 때 먼저 끝내므로 그 다음 found.get()은 꺼낼 회원이 있을 때만 실행돼요.
        Optional<User> found = userRepository.findByEmail(normalized);
        if (found.isEmpty()) {
            // 위와 같은 이유로 가짜 비교를 하고 null 을 돌려줘요.
            passwordEncoder.matches(rawPassword, dummyHash);
            return null;
        }

        // 4단계. 찾은 회원을 상자에서 꺼내요.
        User user = found.get();
        // 입력한 비밀번호를 같은 방식으로 바꿔서, 저장된 값과 같은지 비교해요.
        if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            return null;
        }
        // 이메일 확인을 마치지 않은 계정은 비밀번호가 맞아도 로그인할 수 없어요.
        // 예전 회원은 이 칸이 비어 있어도 확인된 것으로 본다.
        if (!user.isEmailVerified()) {
            return null;
        }
        // 이메일도 비밀번호도 맞았어요.
        return user;
    }

    // 회원 번호로 회원을 찾아요. 없으면 null 이에요.
    // (문법) orElse(null) 은 "상자가 비어 있으면 대신 null 을 달라"는 뜻이에요.
    public User findUser(Long id) {
        return userRepository.findById(id).orElse(null);
    }

    // 예를 들어 같은 사람이 탭 두 개에서 동시에 첫 요청을 보내도 키가 하나여야 해요.
    // @Transactional은 조회부터 저장까지 한 작업으로 묶어요. findByIdForUpdate로 회원 한 줄을
    // 잠그면 다음 요청은 앞의 작업이 끝날 때까지 기다렸다가 이미 저장된 키를 읽어요.
    @Transactional
    public String localKey(Long userId, int sessionVersion) {
        User user = userRepository.findByIdForUpdate(userId).orElse(null);
        // 로그인 확인 뒤 잠금을 기다리는 사이에 계정이 사라졌거나 비밀번호가 바뀌었다면 중단해요.
        if (user == null || user.getSessionVersion() != sessionVersion) {
            return null;
        }
        // 회원은 이 작업 안에서 JPA가 관리해요. 처음 만든 키는 작업이 끝날 때 DB에 반영돼요.
        return user.ensureLocalKey();
    }

}

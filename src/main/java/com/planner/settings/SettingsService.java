// ====================================================================================
// 이 파일 한눈에 보기: SettingsService.java
// ====================================================================================
// [한마디로]
// 설정 화면의 "닉네임", "비밀번호", "내 상황", "쓰는 방식", "이메일 알림"을 실제로 바꾸는 곳이에요.
// 식당으로 치면 주방이에요. 주문 받는 직원(SettingsController)이 넘겨 준 주문서를 받아서,
// 정해진 규칙대로 창고의 장부(DB)에서 그 회원의 줄을 찾아 고쳐요.
// 모든 메서드는 세션(로그인 번호표)에서 꺼낸 회원 번호를 받아서 그 회원의 줄만 바꿔요.
//
// [왜 필요한가요]
// 이 파일이 없으면 설정 화면에서 저장을 눌러도 장부(DB)에 아무것도 적히지 않아요.
// 그리고 이 파일은 "같은 회원의 바꾸기 두 개가 같은 순간에 들어와도 서로 덮어쓰지 않게" 지켜 줘요.
// 방법은 회원 줄을 잠그는 거예요. 장부의 그 줄에 "지금 고치는 중" 팻말을 걸어 두는 것과 같아요.
// 바꾸는 메서드는 전부 회원 줄을 잠근 다음에 읽고 바꿔요(맨 아래의 lockUser 메서드).
// 같은 회원의 다른 바꾸기는 이 일이 끝날 때까지 기다렸다가, 바뀐 뒤의 줄을 새로 읽어서 시작해요.
// 잠그지 않으면 이런 일이 생겨요 (Codex 재현):
// - 비밀번호를 바꾸는 동안(BCrypt 계산 중) 닉네임을 바꾸면, 비밀번호 쪽이 처음에 읽어 둔
//   옛 닉네임으로 줄 전체를 다시 써서 닉네임 바꾸기가 사라져요.
//   (DB 에 저장할 때 바뀐 칸만이 아니라 모든 칸을 쓰기 때문이에요.)
// - 같은 "지금 비밀번호"로 바꾸기를 동시에 두 번 보내면 둘 다 성공해요.
//   차례로 처리되면 두 번째는 "지금 비밀번호가 틀림"이어야 해요.
// 비밀번호 바꾸기만은 무거운 BCrypt 계산을 잠그기 전에 하고, 잠근 뒤에는
// "확인한 해시가 그대로인지"만 봐요 (tryChangePassword 메서드).
//
// [사이트에서 언제 실행되나요]
// 메뉴 화면에서 "설정"을 눌러 들어간 설정 화면(SettingsPage.tsx)에서 실행돼요.
// - 설정 화면이 처음 열릴 때: findUser
// - "닉네임 저장"을 누를 때: changeNickname
// - "비밀번호 바꾸기"를 누를 때: tryChangePassword
// - "상황 저장"을 누를 때: changeSituation
// - 쓰는 방식(혼자 / 팀)을 고를 때: changeUseType (고르는 순간 바로 저장돼요)
// - 이메일 알림을 켜거나 끌 때: changeEmailNotify (누르는 순간 바로 저장돼요)
//
// [앞뒤로 이어지는 파일]
// SettingsPage.tsx(화면) → SettingsController(주문 받는 직원) → 이 파일(주방)
//   → UserRepository, LabelRepository, PresetLabelRepository(창고 담당) → DB(장부)
// 회원 줄의 칸을 실제로 바꾸는 코드는 User.java 에 있어요. (changeNickname 같은 메서드들)
//
// [이 파일에 나오는 낯선 말]
// - 서비스(Service): 식당의 주방이에요. 실제 규칙대로 일을 처리해요.
// - DB(데이터베이스): 데이터를 오래 보관하는 프로그램이에요. 서버를 껐다 켜도 내용이 남아요.
// - 회원 줄: DB 의 users 표에서 회원 한 명의 정보가 적힌 가로 한 줄이에요.
// - 잠금(줄 잠그기): 내가 이 줄을 고치는 동안 다른 요청이 같은 줄을 잠그지 못하게 기다리게 하는 거예요.
// - 트랜잭션(`@Transactional`): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면 전부 없던 일이 돼요.
// - DB 연결: 서버가 DB 와 이야기할 때 쓰는 통로예요. 개수가 정해져 있어서 다 쓰이면 다른 요청이 기다려요.
// - 해시(hash): 원래 값으로 되돌릴 수 없게 바꾼 값이에요. 비밀번호를 이렇게 바꿔서 저장해요.
// - BCrypt: 비밀번호를 해시로 바꾸는 방법의 이름이에요. 계산이 무거워서 한 번에 0.1초쯤 걸려요.
// - 로그인 판 번호: 회원 줄에 적힌 숫자예요. 비밀번호를 바꾸면 1 올라가서 다른 곳의 로그인이 풀려요.
// - 라벨: 달력의 날짜에 붙이는 이름표예요. (예: 수업, 시험, 휴일)
// - 기본 라벨: 상황마다 미리 정해 둔 라벨 묶음이에요. (예: 대학생이면 수업, 과제, 시험, 알바, 휴일)
// - enum: 정해진 몇 가지 값만 가질 수 있는 종류예요. (예: 혼자 쓰기, 팀으로 쓰기)
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
// - 람다(`->`): 이름 없이 짧게 쓴 메서드예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/settings 폴더(패키지)에 속해요.
// 설정 화면과 관련된 서버 코드(주문 받는 직원, 주방, 양식)를 모아 둔 폴더예요.
package com.planner.settings;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - StandardCharsets: 글자를 컴퓨터가 저장하는 숫자(바이트)로 바꾸는 방식의 이름 목록 (여기서는 UTF_8 을 써요)
// - List: 여러 개를 순서대로 담는 목록
// - PasswordEncoder: 비밀번호를 해시로 바꾸고, 넣은 비밀번호가 해시와 맞는지 비교해 주는 도구
// - Service: "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표
// - Transactional: 메서드 안의 DB 작업을 한 묶음(트랜잭션)으로 만들어 달라는 이름표
// - TransactionTemplate: 메서드 전체가 아니라 코드의 한 부분만 한 묶음으로 만들 때 쓰는 도구
// - Label, LabelRepository: 내 라벨 한 줄을 옮겨 적은 카드와, 라벨 표를 맡는 창고 담당
// - PresetLabel, PresetLabelRepository: 기본 라벨 한 줄을 옮겨 적은 카드와, 그 표를 맡는 창고 담당
// - Situation: 내 상황의 종류(대학생, 취업 준비 중 등)를 정해 둔 enum
// - UseType: 쓰는 방식의 종류(혼자, 팀)를 정해 둔 enum
// - User, UserRepository: 회원 한 줄을 옮겨 적은 카드와, 회원 표를 맡는 창고 담당
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.planner.label.Label;
import com.planner.label.LabelRepository;
import com.planner.label.PresetLabel;
import com.planner.label.PresetLabelRepository;
import com.planner.user.Situation;
import com.planner.user.UseType;
import com.planner.user.User;
import com.planner.user.UserRepository;

// @Service 는 "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요.
// 스프링(프랜차이즈 본사)이 이 표시를 보면, 프로그램을 켤 때 이 클래스의 객체를 하나 만들어서
// 보관해 둬요. 그리고 이 객체가 필요한 곳(SettingsController)에 알아서 넣어 줘요.
// 그래서 우리가 직접 new SettingsService(...) 라고 쓰는 곳은 없어요.
@Service
public class SettingsService {

    // 회원 표(users)를 맡는 창고 담당이에요. 회원 줄을 읽거나 잠글 때 써요.
    // (문법) private 은 "이 클래스 안에서만 쓴다", final 은 "한 번 정하면 바꿀 수 없다"는 표시예요.
    private final UserRepository userRepository;
    // 내 라벨 표를 맡는 창고 담당이에요. 상황을 바꾸면서 기본 라벨을 더할 때 써요.
    private final LabelRepository labelRepository;
    // 기본 라벨 표를 맡는 창고 담당이에요. "이 상황의 기본 라벨이 무엇인지" 꺼내 올 때 써요.
    private final PresetLabelRepository presetLabelRepository;
    // 비밀번호를 해시로 바꾸고 비교해 주는 도구예요. 실제로는 BCrypt 방식의 도구가 들어와요.
    // (PasswordConfig.java 가 BCryptPasswordEncoder 를 스프링에 등록해 둬요.)
    private final PasswordEncoder passwordEncoder;
    // "이 안의 일은 전부 되거나 전부 안 된다"를 코드 안에서 직접 정할 때 쓰는 도구예요.
    // @Transactional 과 같은 일을 해요. 다른 점은 메서드 전체가 아니라 원하는 부분만 묶을 수 있다는 거예요.
    // 비밀번호 바꾸기에서 BCrypt 계산은 트랜잭션 밖에서 하고,
    // 잠그고 저장하는 일만 트랜잭션 안에서 하려고 써요.
    private final TransactionTemplate transaction;

    // 생성자예요. 객체를 만들 때 한 번 실행돼요.
    // 우리가 부르지 않고 스프링이 불러요. 스프링이 보관해 둔 도구 다섯 개를 괄호 안에 넣어 줘요.
    // 이렇게 필요한 객체를 스프링이 생성자에 넣어 주는 것을 주입(생성자 주입)이라고 해요.
    public SettingsService(UserRepository userRepository, LabelRepository labelRepository,
            PresetLabelRepository presetLabelRepository, PasswordEncoder passwordEncoder,
            TransactionTemplate transaction) {
        // 받은 창고 담당 셋을 위의 필드(칸)에 넣어 둬요. 그래야 아래 메서드들이 꺼내 쓸 수 있어요.
        // (문법) this.userRepository 는 "이 객체의 칸", 오른쪽 userRepository 는 "방금 받은 것"이에요.
        this.userRepository = userRepository;
        this.labelRepository = labelRepository;
        this.presetLabelRepository = presetLabelRepository;
        // 같은 방식으로 비밀번호 도구와 트랜잭션 도구도 넣어 둬요.
        this.passwordEncoder = passwordEncoder;
        this.transaction = transaction;
    }

    // ------------------------------------------------------------------------------
    // findUser: 회원 한 명 찾기
    // ------------------------------------------------------------------------------
    // [하는 일] 회원 번호로 회원 줄을 읽어서 돌려줘요. 바꾸는 것은 없어요.
    // [언제 불리나요] 설정 화면이 열리면 화면이 GET /api/settings 를 보내요.
    //   그때 SettingsController 의 settings 메서드가 이 메서드를 불러요.
    // [받는 것] userId = 회원 번호 (예: 3)
    // [돌려주는 것] 그 회원의 카드(User). 그런 회원이 없으면 예외(문제가 생겼다는 신호)가 나요.
    public User findUser(Long userId) {
        // 창고 담당에게 "이 번호의 회원 줄을 꺼내 줘"라고 해요. 읽기만 하므로 잠그지 않아요.
        // findById 는 Optional(있을 수도 없을 수도 있는 상자)을 돌려줘요.
        // (문법) orElseThrow() 는 "상자에 값이 있으면 꺼내고, 비어 있으면 예외를 낸다"예요.
        return userRepository.findById(userId).orElseThrow();
    }

    // ------------------------------------------------------------------------------
    // changeNickname: 닉네임 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 회원 줄을 잠그고 닉네임 칸을 새 이름으로 바꿔요.
    // [언제 불리나요] 설정 화면에서 "닉네임 저장"을 누르면 화면이 PUT /api/settings/nickname 을 보내요.
    //   SettingsController 의 nickname 메서드가 닉네임 규칙을 먼저 검사하고, 통과하면 이 메서드를 불러요.
    // [받는 것] userId = 회원 번호, nickname = 새 닉네임 (컨트롤러가 앞뒤 빈칸을 뗀 것)
    // [돌려주는 것] 닉네임이 바뀐 회원 카드(User)
    // [예로 따라가 보기]
    //   3번 회원이 닉네임을 "민지"로 바꾼다면
    //   1) users 표의 3번 줄을 잠그고 읽어요.
    //   2) 카드의 닉네임 칸에 "민지"를 적어요.
    //   3) 메서드가 끝날 때 바뀐 내용이 DB 에 저장되고 잠금이 풀려요.
    //
    // @Transactional 은 "이 메서드 안의 DB 작업을 한 묶음으로 해 달라"는 이름표예요.
    // 메서드가 끝까지 잘 가면 바뀐 내용이 DB 에 저장돼요. 중간에 예외가 나면 전부 없던 일이 돼요.
    // 줄을 잠그는 일도 이 묶음 안에서만 할 수 있고, 묶음이 끝날 때 잠금이 풀려요.
    @Transactional
    public User changeNickname(Long userId, String nickname) {
        // 1단계. 회원 줄을 잠그고 읽어요. (맨 아래의 lockUser 메서드)
        // 같은 회원의 다른 바꾸기가 동시에 와도 이 일이 끝날 때까지 기다리게 하려는 거예요.
        User user = lockUser(userId);
        // 2단계. 카드의 닉네임 칸을 바꿔요. (User.java 의 changeNickname 메서드)
        // 저장하라는 줄이 따로 없어요. DB 에서 꺼낸 카드는 JPA 가 지켜보고 있다가,
        // 트랜잭션이 끝날 때 바뀐 것을 알아서 DB 에 써 줘요.
        user.changeNickname(nickname);
        // 3단계. 바뀐 카드를 돌려줘요. 컨트롤러가 이것으로 화면에 보낼 답을 만들어요.
        return user;
    }

    // 비밀번호 바꾸기의 결과를 나타내는 enum(정해진 몇 가지 값만 가질 수 있는 종류)이에요.
    // - CHANGED = 바꿨어요.
    // - WRONG_PASSWORD = 지금 비밀번호가 틀렸어요.
    // - CHANGED_ELSEWHERE = 지금 비밀번호는 맞았는데, 확인하는 사이 다른 곳(다른 탭·기기)에서
    //   비밀번호가 먼저 바뀌었어요.
    // 컨트롤러는 이 값을 보고 응답 번호를 정해요. CHANGED 는 204(잘 됐고 돌려줄 내용은 없어요),
    // WRONG_PASSWORD 는 400(보낸 내용이 잘못됐어요), CHANGED_ELSEWHERE 는 409(이미 있는 것과 부딪혀요)예요.
    public enum PasswordChange {
        CHANGED, WRONG_PASSWORD, CHANGED_ELSEWHERE
    }

    // 비밀번호 바꾸기의 결과를 담는 작은 상자(record)예요. 칸이 두 개예요.
    // - outcome = 위의 세 가지 결과 중 하나
    // - sessionVersion = 바꿨을 때의 새 로그인 판 번호 (바꾸지 않았으면 -1)
    // 메서드는 값을 하나만 돌려줄 수 있어서, 두 가지를 함께 돌려주려고 상자에 담아요.
    public record PasswordResult(PasswordChange outcome, int sessionVersion) {
    }

    // ------------------------------------------------------------------------------
    // tryChangePassword: 비밀번호 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 지금 비밀번호가 맞으면 새 비밀번호로 바꿔요.
    // [언제 불리나요] 설정 화면에서 "비밀번호 바꾸기"를 누르면 화면이 PUT /api/settings/password 를 보내요.
    //   SettingsController 의 password 메서드가 새 비밀번호 규칙과 "15분에 5번" 제한을 먼저 확인하고
    //   이 메서드를 불러요.
    // [받는 것] userId = 회원 번호, currentPassword = 지금 비밀번호, newPassword = 새 비밀번호
    // [돌려주는 것] PasswordResult 상자. 바꿨으면 (CHANGED, 새 로그인 판 번호),
    //   지금 비밀번호가 틀렸으면 (WRONG_PASSWORD, -1),
    //   그사이 다른 곳에서 먼저 바뀌었으면 (CHANGED_ELSEWHERE, -1)
    //
    // [왜 이런 순서로 하나요]
    // BCrypt 계산(비교 0.1초쯤 + 새 해시 0.1초쯤)은 DB 연결과 회원 줄 잠금을 쥐지 않은 채로
    // 먼저 해요 (독립 리뷰 B5·D11).
    // 예전에는 잠근 채로 계산했어요. 그래서 한 계정이 동시에 몇 번만 보내도 DB 연결 5개가 모두
    // 잠금을 기다리며 묶이고, 다른 사람들의 요청까지 몇 초씩 멈췄어요.
    // 식당으로 치면, 오래 걸리는 손질은 장부를 펴 놓지 않고 먼저 해 두고,
    // 장부는 마지막에 잠깐만 펴서 적는 거예요.
    // 1. 회원 줄을 잠그지 않고 읽어서, 지금 비밀번호를 그 해시와 비교하고 새 해시를 만들어요.
    //    (DB 연결은 읽는 순간에만 써요.)
    // 2. 짧은 트랜잭션에서 회원 줄을 잠그고, 저장된 해시가 1에서 확인한 해시와 글자까지 같은지만 봐요.
    //    다르면 그사이 다른 곳에서 비밀번호가 바뀐 것이므로 바꾸지 않아요.
    //    (같은 지금 비밀번호로 동시에 두 번 보내도 하나만 돼요.)
    // 3. 같으면 새 해시를 저장해요. 로그인 판 번호도 1 올라가서,
    //    다른 곳에 남아 있던 로그인은 다음 요청에서 풀려요.
    //
    // [예로 따라가 보기]
    //   지금 비밀번호를 틀리게 넣었다면
    //   1) 회원 줄에서 저장된 해시를 읽어요.
    //   2) 넣은 비밀번호와 해시를 비교하니 맞지 않아요.
    //   3) 그래서 (WRONG_PASSWORD, -1) 이 돌아가고, 컨트롤러가 400 과
    //      "지금 비밀번호가 맞지 않습니다." 문장으로 답해요. DB 는 바뀌지 않아요.
    //
    // 이 메서드에는 @Transactional 이 없어요. 메서드 전체를 묶으면 BCrypt 계산까지
    // 트랜잭션 안에 들어가기 때문이에요. 묶을 부분은 아래에서 transaction 도구로 직접 정해요.
    public PasswordResult tryChangePassword(Long userId, String currentPassword, String newPassword) {
        // 0단계. 지금 비밀번호가 72바이트를 넘는지 먼저 봐요.
        // 72바이트를 넘는 비밀번호는 가입 때 받지 않았으므로 맞을 수가 없어요.
        // BCrypt 가 오류를 내지 않게 여기서 먼저 걸러요.
        // (문법) getBytes(StandardCharsets.UTF_8) 은 글자를 바이트(컴퓨터가 저장하는 숫자 한 칸)들로
        // 바꿔요. .length 는 그 개수예요. 영어 글자는 1바이트, 한글은 한 글자가 3바이트예요.
        if (currentPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            // 넘으면 "지금 비밀번호가 틀림"으로 바로 끝내요. 바꾸지 않았으므로 번호는 -1 이에요.
            // (문법) new PasswordResult(...) 는 위에서 만든 상자에 값 두 개를 담아 새로 만드는 거예요.
            return new PasswordResult(PasswordChange.WRONG_PASSWORD, -1);
        }
        // 1단계. 회원 줄을 잠그지 않고 읽어서, 저장되어 있는 비밀번호 해시를 꺼내 둬요.
        // 이름이 checkedHash(확인한 해시)인 까닭은 3단계에서 "그대로인지" 다시 비교할 값이기 때문이에요.
        // (문법) 점(.)으로 이어 쓰면 왼쪽부터 차례로 실행돼요. 찾기 → 상자에서 꺼내기 → 해시 칸 읽기 순서예요.
        String checkedHash = userRepository.findById(userId).orElseThrow().getPasswordHash();
        // 넣은 "지금 비밀번호"가 저장된 해시와 맞는지 비교해요. 이 계산이 0.1초쯤 걸려요.
        // 해시는 원래 값으로 되돌릴 수 없어요. 그래서 도구(matches)에게 둘이 맞는지 물어봐요.
        // (문법) 맨 앞의 ! 는 "아니다"예요. "맞지 않으면"이라는 뜻이 돼요.
        if (!passwordEncoder.matches(currentPassword, checkedHash)) {
            // 맞지 않으면 "지금 비밀번호가 틀림"으로 끝내요.
            return new PasswordResult(PasswordChange.WRONG_PASSWORD, -1);
        }
        // 2단계. 새 비밀번호를 해시로 바꿔 둬요. 이것도 0.1초쯤 걸려요.
        // 여기까지는 회원 줄을 잠그지 않았고, DB 연결도 쥐고 있지 않아요.
        String newHash = passwordEncoder.encode(newPassword);

        // 3단계. 여기부터가 짧은 트랜잭션이에요. 무거운 계산은 이미 끝났으므로 금방 끝나요.
        // transaction.execute(...) 는 괄호 안의 일을 한 묶음으로 실행하고, 그 결과를 돌려줘요.
        // (문법) status -> { ... } 는 람다(이름 없이 짧게 쓴 메서드)예요.
        // "이 중괄호 안의 코드를 실행해 줘"라고 통째로 건네는 거예요. status 는 여기서는 쓰지 않아요.
        return transaction.execute(status -> {
            // 회원 줄을 잠그고 새로 읽어요. 이제 같은 회원의 다른 바꾸기는 기다려요.
            User user = lockUser(userId);
            // 지금 저장되어 있는 해시가 1단계에서 확인한 해시와 글자까지 같은지 봐요.
            // (문법) equals 는 두 글자가 똑같은지 비교해요. 앞의 ! 때문에 "같지 않으면"이 돼요.
            if (!user.getPasswordHash().equals(checkedHash)) {
                // 다르면 1단계와 지금 사이에 다른 곳(다른 탭·기기)에서 비밀번호가 먼저 바뀐 거예요.
                // 그래서 바꾸지 않고 끝내요. 컨트롤러가 409 로 답해요.
                return new PasswordResult(PasswordChange.CHANGED_ELSEWHERE, -1);
            }
            // 같으면 새 해시를 적어요. User.java 의 changePasswordHash 메서드가
            // 로그인 판 번호도 함께 1 올려요.
            user.changePasswordHash(newHash);
            // "바꿈"과 새 로그인 판 번호를 담아 돌려줘요.
            // 컨트롤러가 이 번호를 지금 세션에 적어서, 비밀번호를 바꾼 이 창의 로그인은 이어지게 해요.
            return new PasswordResult(PasswordChange.CHANGED, user.getSessionVersion());
        });
    }

    // ------------------------------------------------------------------------------
    // changePassword: 비밀번호 바꾸기 (됐는지 안 됐는지만 알려 주는 간단한 판)
    // ------------------------------------------------------------------------------
    // [하는 일] 위의 tryChangePassword 를 부르고, 바꿨으면 true(참), 아니면 false(거짓)를 돌려줘요.
    //   결과의 까닭까지는 필요 없을 때 써요.
    // [언제 불리나요] 사이트에서는 불리지 않아요.
    //   자동 테스트가 "동시에 바꾸기"를 확인할 때 써요. (예: SessionEndTests)
    // [받는 것] tryChangePassword 와 같아요.
    // [돌려주는 것] 바꿨으면 true, 지금 비밀번호가 틀렸거나 다른 곳에서 먼저 바뀌었으면 false
    public boolean changePassword(Long userId, String currentPassword, String newPassword) {
        // 결과 상자에서 outcome 칸을 꺼내서 CHANGED 인지 비교해요.
        // (문법) record 의 칸은 outcome() 처럼 칸 이름에 괄호를 붙여 꺼내요.
        // (문법) == 는 "같은가"예요. 같으면 true, 다르면 false 가 돼요.
        return tryChangePassword(userId, currentPassword, newPassword).outcome() == PasswordChange.CHANGED;
    }

    // ------------------------------------------------------------------------------
    // changeSituation: 내 상황 바꾸기 (+ 새 상황의 기본 라벨 더하기)
    // ------------------------------------------------------------------------------
    // [하는 일] 상황을 바꿔요. addPresets 가 true 면 새 상황의 기본 라벨을 내 라벨 뒤에 더해요.
    //   이미 같은 이름(대소문자 무시)의 라벨이 있으면 건너뛰어요.
    //   라벨이 최대 개수(Label.MAX_PER_USER, 지금은 20개)에 닿으면 더 넣지 않아요.
    //   기존 라벨은 지우지 않아요.
    //   회원 줄을 잠그고 하므로 두 번 빠르게 눌러도 라벨이 두 번 들어가지 않아요.
    // [언제 불리나요] 설정 화면에서 상황을 고르고 "상황 저장"을 누르면 화면이
    //   PUT /api/settings/situation 을 보내요. SettingsController 의 situation 메서드가 이 메서드를 불러요.
    //   "고른 상황의 기본 라벨도 내 라벨에 더하기"를 켜 두었으면 addPresets 가 true 로 와요.
    // [받는 것] userId = 회원 번호, situation = 새 상황, addPresets = 기본 라벨도 더할지 (true / false)
    // [돌려주는 것] SituationChange 상자 (바뀐 회원, 더한 라벨 수, 자리가 없어서 못 더한 라벨 수)
    // [예로 따라가 보기]
    //   대학생(수업, 과제, 시험, 알바, 휴일)이 취업 준비 중(면접, 서류, 스터디, 시험, 휴일)으로
    //   바꾸면서 기본 라벨도 더한다면
    //   1) 회원 줄을 잠그고 상황 칸을 바꿔요.
    //   2) 기본 라벨 다섯 개를 하나씩 봐요. 시험과 휴일은 이미 있어서 건너뛰어요.
    //   3) 면접, 서류, 스터디 세 개만 내 라벨 뒤에 더해요. 그래서 "더한 수 3, 못 더한 수 0"이 돌아가요.
    //
    // @Transactional 이 붙어 있어서 상황 바꾸기와 라벨 더하기가 한 묶음이에요.
    // 라벨을 넣다가 예외가 나면 상황 바꾸기도 함께 없던 일이 돼요.
    @Transactional
    public SituationChange changeSituation(Long userId, Situation situation, boolean addPresets) {
        // 1단계. 회원 줄을 잠그고 읽은 다음, 상황 칸을 새 상황으로 바꿔요.
        User user = lockUser(userId);
        user.changeSituation(situation);
        // 2단계. 기본 라벨을 더하지 않기로 했으면 여기서 끝내요.
        // (문법) !addPresets 는 "addPresets 가 아니면", 곧 false 일 때예요.
        if (!addPresets) {
            // 더한 수 0, 못 더한 수 0 으로 결과 상자를 만들어 돌려줘요.
            return new SituationChange(user, 0, 0);
        }

        // 3단계. 지금 내 라벨을 순서(sortOrder)가 작은 것부터 모두 꺼내 와요.
        // (문법) List<Label> 의 < > 는 상자에 무엇을 담는지 적는 표시예요. 이것은 "라벨들의 목록"이에요.
        List<Label> labels = labelRepository.findByUserIdOrderBySortOrderAsc(userId);
        // count 는 지금 내 라벨이 몇 개인지예요. 최대 개수를 넘지 않게 세려고 둬요.
        int count = labels.size();
        // nextOrder 는 새 라벨에 붙일 순서 번호예요. 내 라벨 중 가장 큰 순서 번호보다 1 큰 값으로 맞춰요.
        // 그래야 새 라벨이 맨 뒤에 붙어요. 라벨이 하나도 없으면 1 그대로예요.
        int nextOrder = 1;
        // (문법) for (Label label : labels) 는 "목록의 라벨을 하나씩 꺼내 label 이라 부르며 되풀이"예요.
        for (Label label : labels) {
            // (문법) Math.max(a, b) 는 둘 중 큰 쪽을 골라요. 더 큰 순서 번호를 만나면 그 값 + 1 로 올려요.
            nextOrder = Math.max(nextOrder, label.getSortOrder() + 1);
        }
        // added 는 이번에 더한 라벨 수예요.
        int added = 0;
        // skippedForLimit 는 최대 개수에 닿아서 못 더한 라벨 수예요. 화면이 이 수를 알려 줘요.
        int skippedForLimit = 0;
        // 4단계. 새 상황의 기본 라벨을 순서대로 꺼내서 하나씩 살펴봐요.
        // situation.name() 은 enum 값의 이름 글자예요. 기본 라벨 표에는 상황이 이 글자로 적혀 있어요.
        for (PresetLabel preset : presetLabelRepository.findBySituationOrderBySortOrderAsc(situation.name())) {
            // 같은 이름의 라벨이 이미 있으면 건너뛰어요. 두 군데에 물어봐요.
            // - hasName: 자바에서 비교해요. (맨 아래 메서드, 대소문자 무시)
            // - existsByUserIdAndName: DB 에도 물어봐요.
            // 둘 다 묻는 까닭은 자바와 DB 가 "같은 이름"을 다르게 볼 수 있기 때문이에요.
            // 운영 MySQL 은 악센트·보이지 않는 글자를 무시하고 비교해요. 그래서 자바는 다르다고 본 이름을
            // DB 는 "같은 이름 금지" 약속에 걸리는 이름으로 볼 수 있어요 (독립 리뷰 B6·E4).
            // 회원 줄을 잠근 뒤라 그사이 다른 요청이 라벨을 만들 수 없어요.
            // (문법) || 는 "또는"이에요. 왼쪽이나 오른쪽 중 하나라도 맞으면 전체가 맞아요.
            if (hasName(labels, preset.getName()) || labelRepository.existsByUserIdAndName(userId, preset.getName())) {
                // (문법) continue 는 "이번 것은 여기서 그만두고 다음 것으로 넘어가라"예요.
                continue;
            }
            // 내 라벨이 이미 최대 개수에 닿았으면 넣지 않아요.
            // (문법) >= 는 "크거나 같다"예요.
            if (count >= Label.MAX_PER_USER) {
                // 못 더한 수를 1 올리고 다음 기본 라벨로 넘어가요. (문법) ++ 는 "1 더하기"예요.
                skippedForLimit++;
                continue;
            }
            // 여기까지 왔으면 넣어도 되는 라벨이에요.
            // 기본 라벨의 이름과 색을 그대로 쓰고, 주인은 이 회원, 순서는 nextOrder 로 새 라벨을 만들어
            // DB 에 저장해요. save 는 저장된 라벨 카드를 돌려줘요.
            Label label = labelRepository.save(new Label(userId, preset.getName(), preset.getColor(), nextOrder));
            // 방금 만든 라벨을 목록에도 넣어요. 뒤에 오는 기본 라벨의 이름 비교에 포함하려는 거예요.
            labels.add(label);
            // 다음 라벨을 위해 순서 번호, 내 라벨 수, 더한 수를 각각 1씩 올려요.
            nextOrder++;
            count++;
            added++;
        }
        // 5단계. 바뀐 회원, 더한 수, 못 더한 수를 상자에 담아 돌려줘요.
        return new SituationChange(user, added, skippedForLimit);
    }

    // ------------------------------------------------------------------------------
    // changeUseType: 쓰는 방식(혼자 / 팀) 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 회원 줄을 잠그고 "쓰는 방식" 칸을 바꿔요. 칸에 기록만 하는 거예요.
    //   팀에 들어가거나 나가는 일은 여기서 하지 않아요.
    // [언제 불리나요] 설정 화면에서 쓰는 방식을 고르면 바로 화면이 PUT /api/settings/use-type 을 보내요.
    //   SettingsController 의 useType 메서드가 이 메서드를 불러요.
    // [받는 것] userId = 회원 번호, useType = 새로 고른 쓰는 방식
    // [돌려주는 것] 쓰는 방식이 바뀐 회원 카드(User)
    @Transactional
    public User changeUseType(Long userId, UseType useType) {
        // 닉네임 바꾸기와 같은 방식이에요. 줄을 잠그고 읽은 다음, 칸을 바꾸고, 바뀐 카드를 돌려줘요.
        // 저장은 트랜잭션이 끝날 때 JPA 가 알아서 해요.
        User user = lockUser(userId);
        user.changeUseType(useType);
        return user;
    }

    // ------------------------------------------------------------------------------
    // changeEmailNotify: 이메일 알림 켜기 / 끄기
    // ------------------------------------------------------------------------------
    // [하는 일] 회원 줄을 잠그고 "이메일 알림" 칸을 켜거나 꺼요.
    // [언제 불리나요] 설정 화면에서 이메일 알림을 켜거나 끄면 바로 화면이
    //   PUT /api/settings/email-notify 를 보내요. SettingsController 의 emailNotify 메서드가 불러요.
    // [받는 것] userId = 회원 번호, on = 켤지 끌지 (true 면 켜기, false 면 끄기)
    // [돌려주는 것] 이메일 알림 칸이 바뀐 회원 카드(User)
    @Transactional
    public User changeEmailNotify(Long userId, boolean on) {
        // 위와 같은 방식이에요. 줄을 잠그고 읽은 다음, 칸을 바꾸고, 바뀐 카드를 돌려줘요.
        User user = lockUser(userId);
        user.changeEmailNotify(on);
        return user;
    }

    @Transactional
    public void changeTimezone(Long userId, String zone) {
        lockUser(userId).changeTimezone(zone);
    }

    // ------------------------------------------------------------------------------
    // lockUser: 회원 줄을 잠그고 읽기
    // ------------------------------------------------------------------------------
    // [하는 일] 회원 줄을 잠그고 읽어요. 이 트랜잭션이 끝날 때까지 같은 회원 줄을 잠그려는
    //   다른 요청은 기다려요. 식당으로 치면 장부의 그 줄에 "지금 고치는 중" 팻말을 거는 거예요.
    // [언제 불리나요] 이 파일의 바꾸는 메서드들이 맨 처음에 불러요.
    //   private 이라서 이 클래스 안에서만 쓸 수 있어요.
    // [받는 것] userId = 회원 번호
    // [돌려주는 것] 잠근 회원의 카드(User). 그런 회원이 없으면 예외가 나요.
    private User lockUser(Long userId) {
        // UserRepository 의 findByIdForUpdate 메서드가 "잠그면서 읽기"를 해요.
        // 위의 findUser 가 쓰는 findById 는 잠그지 않고 읽기만 해요. 이 차이 하나예요.
        return userRepository.findByIdForUpdate(userId).orElseThrow();
    }

    // ------------------------------------------------------------------------------
    // hasName: 라벨 목록에 같은 이름이 있는지 보기
    // ------------------------------------------------------------------------------
    // [하는 일] 목록의 라벨 중에 이름이 같은 것(영어 대소문자는 무시)이 하나라도 있는지 알려 줘요.
    // [언제 불리나요] 위의 changeSituation 이 기본 라벨을 하나씩 볼 때마다 불러요.
    // [받는 것] labels = 내 라벨 목록, name = 찾을 이름 (예: "시험")
    // [돌려주는 것] 있으면 true, 없으면 false
    // (문법) static 은 객체를 만들지 않고도 쓸 수 있다는 표시예요.
    // 이 메서드는 위의 필드(창고 담당 등)를 하나도 쓰지 않고 받은 값만으로 일해서 static 이에요.
    private static boolean hasName(List<Label> labels, String name) {
        // 목록의 라벨을 하나씩 꺼내서 봐요.
        for (Label label : labels) {
            // (문법) equalsIgnoreCase 는 영어 대문자와 소문자를 같은 글자로 보고 비교해요.
            // "Study" 와 "study" 는 같은 이름으로 봐요.
            if (label.getName().equalsIgnoreCase(name)) {
                // 같은 이름을 찾았으면 더 볼 것 없이 true 로 끝내요.
                return true;
            }
        }
        // 끝까지 봤는데 없었으면 false 예요.
        return false;
    }

    // 상황을 바꾼 결과를 담는 작은 상자(record)예요. 칸이 세 개예요.
    // - user = 상황이 바뀐 회원 카드
    // - addedLabels = 이번에 더한 기본 라벨 수 (예: 3)
    // - skippedForLimit = 라벨이 최대 개수에 닿아서 못 더한 수 (예: 2)
    // 컨트롤러가 이 세 값을 꺼내서 화면에 보낼 답을 만들어요.
    public record SituationChange(User user, int addedLabels, int skippedForLimit) {
    }

}

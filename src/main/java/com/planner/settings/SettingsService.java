package com.planner.settings;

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

// 설정의 "내 정보", "내 상황과 쓰는 방식", "이메일 알림"에서 하는 실제 일.
// 모두 세션의 회원 번호를 받아서 그 회원 줄만 바꾼다.
//
// 바꾸는 메서드는 전부 회원 줄을 잠근 다음에 읽고 바꾼다(lockUser). 같은 회원의 다른 바꾸기는 이 일이 끝날 때까지 기다렸다가
// 바뀐 뒤의 줄을 새로 읽어서 시작한다. 잠그지 않으면 이런 일이 생긴다 (Codex 재현):
// - 비밀번호를 바꾸는 동안(BCrypt 계산 중) 닉네임을 바꾸면, 비밀번호 쪽이 처음에 읽어 둔 옛 닉네임으로 줄 전체를 다시 써서
//   닉네임 바꾸기가 사라진다 (DB 에 저장할 때 바뀐 칸만이 아니라 모든 칸을 쓰기 때문)
// - 같은 "지금 비밀번호"로 바꾸기를 동시에 두 번 보내면 둘 다 성공한다. 차례로 처리되면 두 번째는 "지금 비밀번호가 틀림"이어야 한다
// 비밀번호 바꾸기만은 무거운 BCrypt 계산을 잠그기 전에 하고, 잠근 뒤에는 "확인한 해시가 그대로인지"만 본다 (tryChangePassword)
@Service
public class SettingsService {

    private final UserRepository userRepository;
    private final LabelRepository labelRepository;
    private final PresetLabelRepository presetLabelRepository;
    private final PasswordEncoder passwordEncoder;
    // "이 안의 일은 전부 되거나 전부 안 된다"를 코드 안에서 직접 정할 때 쓰는 도구 (@Transactional 과 같은 일).
    // 비밀번호 바꾸기에서 BCrypt 계산은 트랜잭션 밖에서, 잠그고 저장하는 일만 트랜잭션 안에서 하려고 쓴다
    private final TransactionTemplate transaction;

    public SettingsService(UserRepository userRepository, LabelRepository labelRepository,
            PresetLabelRepository presetLabelRepository, PasswordEncoder passwordEncoder,
            TransactionTemplate transaction) {
        this.userRepository = userRepository;
        this.labelRepository = labelRepository;
        this.presetLabelRepository = presetLabelRepository;
        this.passwordEncoder = passwordEncoder;
        this.transaction = transaction;
    }

    public User findUser(Long userId) {
        return userRepository.findById(userId).orElseThrow();
    }

    @Transactional
    public User changeNickname(Long userId, String nickname) {
        User user = lockUser(userId);
        user.changeNickname(nickname);
        return user;
    }

    // 비밀번호 바꾸기의 결과
    // CHANGED = 바꿈, WRONG_PASSWORD = 지금 비밀번호가 틀림,
    // CHANGED_ELSEWHERE = 지금 비밀번호는 맞았는데, 확인하는 사이 다른 곳(다른 탭·기기)에서 비밀번호가 먼저 바뀜
    public enum PasswordChange {
        CHANGED, WRONG_PASSWORD, CHANGED_ELSEWHERE
    }

    // 결과와, 바꿨을 때의 새 로그인 판 번호 (바꾸지 않았으면 -1)
    public record PasswordResult(PasswordChange outcome, int sessionVersion) {
    }

    // 지금 비밀번호가 맞으면 새 비밀번호로 바꾼다.
    // BCrypt 계산(비교 0.1초쯤 + 새 해시 0.1초쯤)은 DB 연결과 회원 줄 잠금을 쥐지 않은 채로 먼저 한다 (독립 리뷰 B5·D11).
    // 예전에는 잠근 채로 계산해서, 한 계정이 동시에 몇 번만 보내도 DB 연결 5개가 모두 잠금을 기다리며 묶이고
    // 다른 사람들의 요청까지 몇 초씩 멈췄다.
    // 1. 회원 줄을 잠그지 않고 읽어서, 지금 비밀번호를 그 해시와 비교하고 새 해시를 만든다 (DB 연결은 읽는 순간에만 쓴다)
    // 2. 짧은 트랜잭션에서 회원 줄을 잠그고, 저장된 해시가 1에서 확인한 해시와 글자까지 같은지만 본다.
    //    다르면 그사이 다른 곳에서 비밀번호가 바뀐 것이므로 바꾸지 않는다 (같은 지금 비밀번호로 동시에 두 번 보내도 하나만 된다)
    // 3. 같으면 새 해시를 저장한다. 로그인 판 번호도 1 올라가서, 다른 곳에 남아 있던 로그인은 다음 요청에서 풀린다
    public PasswordResult tryChangePassword(Long userId, String currentPassword, String newPassword) {
        // 72바이트를 넘는 비밀번호는 가입 때 받지 않았으므로 맞을 수가 없다 (BCrypt 가 오류를 내지 않게 먼저 거른다)
        if (currentPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            return new PasswordResult(PasswordChange.WRONG_PASSWORD, -1);
        }
        String checkedHash = userRepository.findById(userId).orElseThrow().getPasswordHash();
        if (!passwordEncoder.matches(currentPassword, checkedHash)) {
            return new PasswordResult(PasswordChange.WRONG_PASSWORD, -1);
        }
        String newHash = passwordEncoder.encode(newPassword);

        return transaction.execute(status -> {
            User user = lockUser(userId);
            if (!user.getPasswordHash().equals(checkedHash)) {
                return new PasswordResult(PasswordChange.CHANGED_ELSEWHERE, -1);
            }
            user.changePasswordHash(newHash);
            return new PasswordResult(PasswordChange.CHANGED, user.getSessionVersion());
        });
    }

    // 바꿨으면 true. 결과의 까닭까지는 필요 없을 때 쓴다 (자동 테스트가 동시에 바꾸기를 확인할 때)
    public boolean changePassword(Long userId, String currentPassword, String newPassword) {
        return tryChangePassword(userId, currentPassword, newPassword).outcome() == PasswordChange.CHANGED;
    }

    // 상황을 바꾼다. addPresets 가 true 면 새 상황의 기본 라벨을 내 라벨 뒤에 더한다.
    // 이미 같은 이름(대소문자 무시)의 라벨이 있으면 건너뛰고, 라벨이 최대 개수에 닿으면 더 넣지 않는다.
    // 회원 줄을 잠그고 하므로 두 번 빠르게 눌러도 라벨이 두 번 들어가지 않는다
    @Transactional
    public SituationChange changeSituation(Long userId, Situation situation, boolean addPresets) {
        User user = lockUser(userId);
        user.changeSituation(situation);
        if (!addPresets) {
            return new SituationChange(user, 0, 0);
        }

        List<Label> labels = labelRepository.findByUserIdOrderBySortOrderAsc(userId);
        int count = labels.size();
        int nextOrder = 1;
        for (Label label : labels) {
            nextOrder = Math.max(nextOrder, label.getSortOrder() + 1);
        }
        int added = 0;
        int skippedForLimit = 0;
        for (PresetLabel preset : presetLabelRepository.findBySituationOrderBySortOrderAsc(situation.name())) {
            // 자바의 비교(대소문자 무시)에 더해 DB 에도 묻는다. 운영 MySQL 은 악센트·보이지 않는 글자를 무시하고 비교해서,
            // 자바는 다르다고 본 이름을 "같은 이름 금지" 약속에 걸리는 이름으로 볼 수 있다 (독립 리뷰 B6·E4).
            // 회원 줄을 잠근 뒤라 그사이 다른 요청이 라벨을 만들 수 없다
            if (hasName(labels, preset.getName()) || labelRepository.existsByUserIdAndName(userId, preset.getName())) {
                continue;
            }
            if (count >= Label.MAX_PER_USER) {
                skippedForLimit++;
                continue;
            }
            Label label = labelRepository.save(new Label(userId, preset.getName(), preset.getColor(), nextOrder));
            labels.add(label);
            nextOrder++;
            count++;
            added++;
        }
        return new SituationChange(user, added, skippedForLimit);
    }

    @Transactional
    public User changeUseType(Long userId, UseType useType) {
        User user = lockUser(userId);
        user.changeUseType(useType);
        return user;
    }

    @Transactional
    public User changeEmailNotify(Long userId, boolean on) {
        User user = lockUser(userId);
        user.changeEmailNotify(on);
        return user;
    }

    // 회원 줄을 잠그고 읽는다. 이 트랜잭션이 끝날 때까지 같은 회원 줄을 잠그려는 다른 요청은 기다린다
    private User lockUser(Long userId) {
        return userRepository.findByIdForUpdate(userId).orElseThrow();
    }

    private static boolean hasName(List<Label> labels, String name) {
        for (Label label : labels) {
            if (label.getName().equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    // 상황을 바꾼 결과
    public record SituationChange(User user, int addedLabels, int skippedForLimit) {
    }

}

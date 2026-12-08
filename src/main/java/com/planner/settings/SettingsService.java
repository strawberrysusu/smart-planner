package com.planner.settings;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
// 바꾸는 메서드는 전부 처음에 회원 줄을 잠근다(lockUser). 같은 회원의 다른 바꾸기는 이 일이 끝날 때까지 기다렸다가
// 바뀐 뒤의 줄을 새로 읽어서 시작한다. 잠그지 않으면 이런 일이 생긴다 (Codex 재현):
// - 비밀번호를 바꾸는 동안(BCrypt 계산 중) 닉네임을 바꾸면, 비밀번호 쪽이 처음에 읽어 둔 옛 닉네임으로 줄 전체를 다시 써서
//   닉네임 바꾸기가 사라진다 (DB 에 저장할 때 바뀐 칸만이 아니라 모든 칸을 쓰기 때문)
// - 같은 "지금 비밀번호"로 바꾸기를 동시에 두 번 보내면 둘 다 성공한다. 차례로 처리되면 두 번째는 "지금 비밀번호가 틀림"이어야 한다
@Service
public class SettingsService {

    private final UserRepository userRepository;
    private final LabelRepository labelRepository;
    private final PresetLabelRepository presetLabelRepository;
    private final PasswordEncoder passwordEncoder;

    public SettingsService(UserRepository userRepository, LabelRepository labelRepository,
            PresetLabelRepository presetLabelRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.labelRepository = labelRepository;
        this.presetLabelRepository = presetLabelRepository;
        this.passwordEncoder = passwordEncoder;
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

    // 현재 비밀번호가 맞으면 새 비밀번호로 바꾸고 true, 틀리면 아무것도 바꾸지 않고 false.
    // 잠근 뒤에 비밀번호를 비교하므로, 같은 비밀번호로 동시에 두 번 바꿔도 두 번째는 바뀐 비밀번호와 비교되어 false 가 된다
    @Transactional
    public boolean changePassword(Long userId, String currentPassword, String newPassword) {
        User user = lockUser(userId);
        // 72바이트를 넘는 비밀번호는 가입 때 받지 않았으므로 맞을 수가 없다 (BCrypt 가 오류를 내지 않게 먼저 거른다)
        if (currentPassword.getBytes(StandardCharsets.UTF_8).length > 72
                || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            return false;
        }
        user.changePasswordHash(passwordEncoder.encode(newPassword));
        return true;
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
            if (hasName(labels, preset.getName())) {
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

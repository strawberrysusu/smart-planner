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
// 모두 세션의 회원 번호를 받아서 그 회원 줄만 바꾼다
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
        User user = findUser(userId);
        user.changeNickname(nickname);
        return user;
    }

    // 현재 비밀번호가 맞으면 새 비밀번호로 바꾸고 true, 틀리면 아무것도 바꾸지 않고 false
    @Transactional
    public boolean changePassword(Long userId, String currentPassword, String newPassword) {
        User user = findUser(userId);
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
        User user = userRepository.findByIdForUpdate(userId).orElseThrow();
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
        User user = findUser(userId);
        user.changeUseType(useType);
        return user;
    }

    @Transactional
    public User changeEmailNotify(Long userId, boolean on) {
        User user = findUser(userId);
        user.changeEmailNotify(on);
        return user;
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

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

@Service
public class SettingsService {

    private final UserRepository userRepository;
    private final LabelRepository labelRepository;
    private final PresetLabelRepository presetLabelRepository;
    private final PasswordEncoder passwordEncoder;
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

    public enum PasswordChange {
        CHANGED, WRONG_PASSWORD, CHANGED_ELSEWHERE, SESSION_ENDED
    }

    public record PasswordResult(PasswordChange outcome, int sessionVersion) {
    }

    public PasswordResult tryChangePassword(Long userId, String currentPassword, String newPassword) {
        return tryChangePassword(userId, currentPassword, newPassword, null);
    }

    PasswordResult tryChangePassword(Long userId, String currentPassword, String newPassword, Integer expectedVersion) {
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
            if (expectedVersion != null && user.getSessionVersion() != expectedVersion) {
                return new PasswordResult(PasswordChange.SESSION_ENDED, -1);
            }
            user.changePasswordHash(newHash);
            return new PasswordResult(PasswordChange.CHANGED, user.getSessionVersion());
        });
    }

    public boolean changePassword(Long userId, String currentPassword, String newPassword) {
        return tryChangePassword(userId, currentPassword, newPassword).outcome() == PasswordChange.CHANGED;
    }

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

    @Transactional
    public void changeTimezone(Long userId, String zone) {
        lockUser(userId).changeTimezone(zone);
    }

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

    public record SituationChange(User user, int addedLabels, int skippedForLimit) {
    }

}

package com.planner.settings;

import java.util.List;

import com.planner.auth.UserResponse;
import com.planner.auth.SocialConnections;
import com.planner.label.LabelSettingResponses.LabelSetting;
import com.planner.survey.SurveyOptionsResponse.SituationOption;

public final class SettingsResponses {

    private SettingsResponses() {
    }

    public record SettingsResponse(UserResponse user, String timezone, boolean emailNotify, boolean mailAvailable,
            List<SituationOption> situations, List<LabelSetting> labels, LabelSetting otherLabel,
            int labelLimit, int labelNameMax, String teamName, SocialConnections.Links socialLogins) {
    }

    public record NicknameRequest(String nickname) {
    }

    public record PasswordRequest(String currentPassword, String newPassword) {
    }

    public record SituationRequest(String situation, Boolean addPresetLabels) {
    }

    public record SituationResponse(UserResponse user, int addedLabels, int skippedForLimit) {
    }

    public record EmailNotifyRequest(Boolean on) {
    }

    public record EmailNotifyResponse(boolean emailNotify, boolean mailAvailable) {
    }

}

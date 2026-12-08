package com.planner.settings;

import java.util.List;

import com.planner.auth.UserResponse;
import com.planner.label.LabelSettingResponses.LabelSetting;
import com.planner.survey.SurveyOptionsResponse.SituationOption;

// 설정 화면과 주고받는 값의 모양을 모아 둔 곳
public final class SettingsResponses {

    private SettingsResponses() {
    }

    // 설정 화면을 처음 열 때 한 번에 받아 가는 값.
    // mailAvailable = 지금 서버가 메일을 보낼 수 있는지 (false 면 이메일 알림을 켜도 메일이 가지 않는다)
    // situations = 고를 수 있는 상황과 상황마다의 기본 라벨 (설문 화면과 같은 모양)
    // teamName = 지금 들어가 있는 팀 이름 (없으면 null). 팀원에게 내 달력이 보이는지 알려 줄 때 쓴다
    public record SettingsResponse(UserResponse user, boolean emailNotify, boolean mailAvailable,
            List<SituationOption> situations, List<Option> useTypes, List<LabelSetting> labels, int labelLimit,
            int labelNameMax, String teamName) {
    }

    // 고르기 항목 하나. code = 저장할 때 보내는 영어 이름, name = 화면에 보이는 한국어 이름
    public record Option(String code, String name) {
    }

    public record NicknameRequest(String nickname) {
    }

    public record PasswordRequest(String currentPassword, String newPassword) {
    }

    // 상황 바꾸기. addPresetLabels = 새 상황의 기본 라벨을 내 라벨에 더할지
    public record SituationRequest(String situation, Boolean addPresetLabels) {
    }

    // 상황을 바꾼 결과. addedLabels = 새로 더한 라벨 수, skippedForLimit = 개수 제한 때문에 못 더한 수
    public record SituationResponse(UserResponse user, int addedLabels, int skippedForLimit) {
    }

    public record UseTypeRequest(String useType) {
    }

    public record EmailNotifyRequest(Boolean on) {
    }

    public record EmailNotifyResponse(boolean emailNotify, boolean mailAvailable) {
    }

}

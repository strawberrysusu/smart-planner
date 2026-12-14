// ====================================================================================
// 이 파일 한눈에 보기: SettingsResponses.java
// ====================================================================================
// [한마디로]
// 설정 화면과 서버가 주고받는 값의 모양(양식)을 모아 둔 곳이에요.
// 식당으로 치면 주문서 양식과 영수증 양식을 한 서랍에 모아 둔 것이에요.
// 예를 들어 닉네임 바꾸기 주문서에는 "nickname" 칸 하나가 있어요.
//
// [왜 필요한가요]
// 이 양식이 없으면 SettingsController 가 화면이 보낸 글자를 어떤 칸으로 읽고, 어떤 칸으로 답할지
// 알 수 없어요. 칸 이름이 정해져 있어서 화면과 서버가 같은 이름으로 말해요.
//
// [사이트에서 언제 실행되나요]
// 이 파일은 코드를 실행하는 곳이 아니라 양식만 있어요.
// 설정 화면(frontend/src/SettingsPage.tsx)이 요청을 보내거나 답을 받을 때마다 쓰여요.
//
// [앞뒤로 이어지는 파일]
// SettingsController.java 가 이 양식들을 가져다 써요. 이 파일은 다른 파일을 부르지 않고,
// 다른 폴더에서 만든 양식(UserResponse, LabelSetting, SituationOption)을 칸으로 가져다 써요.
//
// [이 파일에 나오는 낯선 말]
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"nickname":"새 이름"} 처럼 이름과 값을 짝지어 적어요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - 라벨: 달력의 날짜에 붙이는 이름표예요. (예: 수업, 시험, 휴일)
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/settings 폴더(패키지)에 속해요.
// 설정 화면과 관련된 서버 코드(주문 받는 직원, 주방, 양식)를 모아 둔 폴더예요.
package com.planner.settings;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - List: 여러 개를 순서대로 담는 목록 (자바 기본 도구)
// - UserResponse: 회원 정보를 화면에 돌려줄 때의 양식 (auth 폴더)
// - LabelSetting: 설정 화면에 보여 줄 라벨 한 개의 양식 (label 폴더)
// - SituationOption: 고를 수 있는 상황 하나와 그 기본 라벨의 양식 (survey 폴더)
import java.util.List;

import com.planner.auth.UserResponse;
import com.planner.label.LabelSettingResponses.LabelSetting;
import com.planner.survey.SurveyOptionsResponse.SituationOption;

// 설정 화면과 주고받는 값의 모양을 모아 둔 곳
//
// (문법) 이 클래스는 객체를 만들 일이 없어요. 양식들을 담는 서랍 역할만 해요.
// final 은 "이 클래스를 물려받아 다른 클래스를 만들 수 없다"는 표시예요.
public final class SettingsResponses {

    // 생성자를 private 으로 막아서 이 서랍으로 객체를 만들 수 없게 해요.
    private SettingsResponses() {
    }

    // 설정 화면을 처음 열 때 한 번에 받아 가는 값.
    // mailAvailable = 지금 서버가 메일을 보낼 수 있는지 (false 면 이메일 알림을 켜도 메일이 가지 않는다)
    // situations = 고를 수 있는 상황과 상황마다의 기본 라벨 (설문 화면과 같은 모양)
    // teamName = 지금 들어가 있는 팀 이름 (없으면 null). 팀원에게 내 달력이 보이는지 알려 줄 때 쓴다
    // 나머지 칸: user = 내 정보, emailNotify = 이메일 알림이 켜져 있는지, useTypes = 고를 수 있는
    // 쓰는 방식(혼자 / 팀), labels = 내 라벨들, labelLimit = 라벨을 만들 수 있는 최대 개수,
    // labelNameMax = 라벨 이름의 최대 글자 수
    public record SettingsResponse(UserResponse user, boolean emailNotify, boolean mailAvailable,
            List<SituationOption> situations, List<Option> useTypes, List<LabelSetting> labels, int labelLimit,
            int labelNameMax, String teamName) {
    }

    // 고르기 항목 하나. code = 저장할 때 보내는 영어 이름, name = 화면에 보이는 한국어 이름
    public record Option(String code, String name) {
    }

    // 닉네임 바꾸기 주문서. 화면이 {"nickname":"새 닉네임"} 을 보내요.
    public record NicknameRequest(String nickname) {
    }

    // 비밀번호 바꾸기 주문서. 지금 비밀번호와 새 비밀번호, 두 칸이에요.
    public record PasswordRequest(String currentPassword, String newPassword) {
    }

    // 상황 바꾸기. addPresetLabels = 새 상황의 기본 라벨을 내 라벨에 더할지
    public record SituationRequest(String situation, Boolean addPresetLabels) {
    }

    // 상황을 바꾼 결과. addedLabels = 새로 더한 라벨 수, skippedForLimit = 개수 제한 때문에 못 더한 수
    public record SituationResponse(UserResponse user, int addedLabels, int skippedForLimit) {
    }

    // 쓰는 방식 바꾸기 주문서. useType = 고른 쓰는 방식의 영어 이름
    public record UseTypeRequest(String useType) {
    }

    // 이메일 알림 켜기 / 끄기 주문서. on = true 면 켜기, false 면 끄기 (칸이 비면 null)
    public record EmailNotifyRequest(Boolean on) {
    }

    // 이메일 알림을 바꾼 결과. emailNotify = 지금 켜져 있는지, mailAvailable = 서버가 메일을 보낼 수 있는지
    public record EmailNotifyResponse(boolean emailNotify, boolean mailAvailable) {
    }

}

// ====================================================================================
// 이 파일 한눈에 보기: UseType.java
// ====================================================================================
// [한마디로]
// 설문에서 고르는 "어떻게 쓸지"의 목록이에요. 혼자 쓰기(SOLO)와 팀과 같이 쓰기(TEAM), 두 가지뿐이에요.
// 식당으로 치면 "혼자 왔어요 / 일행이 있어요" 중에 하나를 고르는 칸이에요.
//
// [왜 필요한가요]
// 정해진 값만 받게 해서 엉뚱한 글자가 회원 정보에 들어가는 것을 막아요.
//
// [사이트에서 언제 실행되나요]
// 가입 뒤의 설문(survey 폴더의 SurveyController)과, 설정에서 쓰는 방식을 고를 때
// (settings 폴더의 SettingsController)에 화면이 보낸 글자를 이 목록에서 찾아봐요.
//
// [앞뒤로 이어지는 파일]
// SurveyController, SettingsController 가 이 파일의 find 를 불러요 → 이 파일
// → User.java 가 고른 값의 영어 이름을 회원 줄에 적어 둬요. 이 파일은 다른 파일을 부르지 않아요.
//
// [이 파일에 나오는 낯선 말]
// - enum: 정해진 몇 가지 값만 가질 수 있는 종류예요. (예: 혼자 쓰기, 팀으로 쓰기)
// - 생성자: 객체를 만들 때 한 번 실행되는 코드예요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
//
// 같은 모양의 파일이 Situation.java 에 있어요. 거기에 더 자세한 풀이가 있어요.
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.user 폴더(패키지)에 있어요. 회원 한 명에 대한 것들을 모아 둔 곳이에요.
package com.planner.user;

// 설문에서 고르는 "어떻게 쓸지". 혼자 쓰거나, 팀과 같이 쓰거나
//
// (문법) enum 은 정해진 값들만 가질 수 있는 종류예요. 모양은 Situation.java 와 똑같아요.
public enum UseType {

    // 고를 수 있는 값 두 개예요. 영어 이름(SOLO)이 DB에 저장되고, 괄호 안이 화면에 보이는 이름이에요.
    SOLO("혼자 쓰기"),
    TEAM("팀과 같이 쓰기");

    // 값마다 따로 들고 있는 한국어 이름 칸이에요. 한 번 정하면 바뀌지 않아요.
    private final String koreanName;

    // 값을 만들 때 괄호 안의 한국어 이름을 받아서 칸에 넣는 생성자예요. 자바가 알아서 불러요.
    UseType(String koreanName) {
        this.koreanName = koreanName;
    }

    // 한국어 이름을 꺼내 가는 메서드예요.
    public String getKoreanName() {
        return koreanName;
    }

    // 화면이 보낸 글자가 목록에 있으면 그 값을, 없으면 null 을 돌려준다
    //
    // 예: "TEAM" 을 넣으면 TEAM 이 돌아오고, "GROUP" 을 넣으면 null 이 돌아와요.
    public static UseType find(String code) {
        // 두 값을 하나씩 꺼내 영어 이름이 받은 글자와 같은지 비교해요. (Situation.java 의 find 와 같아요.)
        for (UseType useType : values()) {
            if (useType.name().equals(code)) {
                return useType;
            }
        }
        // 같은 것이 없으면 "비어 있음"(null)을 돌려줘요.
        return null;
    }

}

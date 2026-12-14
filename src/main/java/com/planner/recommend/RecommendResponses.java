// ====================================================================================
// 이 파일 한눈에 보기: RecommendResponses.java
// ====================================================================================
// [한마디로]
// 추천 화면과 서버가 주고받는 값의 모양(양식)을 한곳에 모아 둔 파일이에요.
// 식당으로 치면 주문서 양식(ItemRequest)과 영수증 양식(나머지 셋)을 모아 둔 서랍이에요.
//
// [왜 필요한가요]
// 화면과 서버가 "어떤 칸에 무엇을 담아 보낼지" 미리 약속해 두어야 서로 알아볼 수 있어요.
// 이 파일이 없으면 컨트롤러와 서비스가 값을 어떤 모양으로 주고받을지 정해져 있지 않아요.
//
// [사이트에서 언제 실행되나요]
// - 추천 화면을 열 때: 서버가 RecommendResponse 모양의 JSON 으로 내 목록을 보내요.
// - 항목을 더할 때: 화면이 ItemRequest 모양의 JSON {"title":"마라탕"} 을 보내요.
//
// [앞뒤로 이어지는 파일]
// RecommendController 와 RecommendService 가 이 양식을 써요. 이 파일은 다른 파일을 부르지 않아요.
//
// [이 파일에 나오는 낯선 말]
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"title":"마라탕"} 처럼 이름과 값을 짝지어 적어요.
// - List<ItemResponse>: ItemResponse 들을 줄 세워 담은 목록이에요. < > 는 무엇을 담는지 적는 표시예요.
// - POST /api/recommend/start: "이 주소로 보내는 POST 요청"이에요. POST 는 "처리해 주세요"라는 종류예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.recommend 폴더(패키지)에 있어요. 추천 화면에 필요한 파일을 모아 둔 곳이에요.
package com.planner.recommend;

import java.util.List;

// 추천 화면과 주고받는 값의 모양을 모아 둔 곳이에요.
//
// (문법) final class 는 "이 클래스를 물려받아 확장할 수 없다"는 표시예요.
// 이 클래스는 아래 양식들을 담는 서랍일 뿐이라서, 객체를 만들 일이 없어요.
public final class RecommendResponses {

    // 생성자를 private 으로 막아서 "이 서랍은 객체로 만들 수 없다"고 못 박아 둔 거예요.
    // private 은 이 클래스 안에서만 쓸 수 있다는 표시예요.
    private RecommendResponses() {
    }

    // 항목 하나의 영수증 양식이에요. 번호(id)와 이름(title)만 담아요.
    // (문법) record ItemResponse(Long id, String title) 는 id 와 title 두 칸이 있는
    // 데이터 상자를 만들어요. 칸을 읽는 방법도 자바가 알아서 만들어 줘요.
    public record ItemResponse(Long id, String title) {
    }

    // 목록 하나와 그 안의 항목들 (넣은 순서대로)
    // 예: id 3, name "저녁 메뉴", items [김치볶음밥, 된장찌개 ...]
    public record CategoryResponse(Long id, String name, List<ItemResponse> items) {
    }

    // 추천 화면이 받는 값 전부예요.
    // - ready: 상황별 목록과 인기 메뉴를 모두 받았는지. false 면 화면이
    //   POST /api/recommend/start 로 받아 달라고 해요.
    // - categories: 내 목록들
    // - itemLimit: 한 목록의 최대 항목 수
    // - titleMax: 항목 이름 최대 글자 수
    public record RecommendResponse(boolean ready, List<CategoryResponse> categories, int itemLimit, int titleMax) {
    }

    // 항목을 더할 때 화면이 보내는 주문서 양식이에요. 칸은 항목 이름 하나뿐이에요.
    public record ItemRequest(String title) {
    }

}

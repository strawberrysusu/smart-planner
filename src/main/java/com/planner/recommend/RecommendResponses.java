package com.planner.recommend;

import java.util.List;

// 추천 화면과 주고받는 값의 모양을 모아 둔 곳
public final class RecommendResponses {

    private RecommendResponses() {
    }

    // 항목 하나
    public record ItemResponse(Long id, String title) {
    }

    // 목록 하나와 그 안의 항목들 (넣은 순서대로)
    public record CategoryResponse(Long id, String name, List<ItemResponse> items) {
    }

    // 추천 화면이 받는 값 전부.
    // ready = 내 상황의 기본 목록을 이미 받았는지. false 면 화면이 POST /api/recommend/start 로 받아 달라고 한다.
    // itemLimit = 한 목록의 최대 항목 수, titleMax = 항목 이름 최대 글자 수
    public record RecommendResponse(boolean ready, List<CategoryResponse> categories, int itemLimit, int titleMax) {
    }

    // 항목을 더할 때 화면이 보내는 값
    public record ItemRequest(String title) {
    }

}

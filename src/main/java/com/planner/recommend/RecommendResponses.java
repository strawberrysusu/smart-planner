package com.planner.recommend;

import java.util.List;

public final class RecommendResponses {

    private RecommendResponses() {
    }

    public record ItemResponse(Long id, String title) {
    }

    public record CategoryResponse(Long id, String name, List<ItemResponse> items) {
    }

    public record RecommendResponse(boolean ready, List<CategoryResponse> categories, int itemLimit, int titleMax) {
    }

    public record ItemRequest(String title, String requestId) {
    }

}

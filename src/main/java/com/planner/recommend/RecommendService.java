package com.planner.recommend;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.common.PresetCopy;
import com.planner.common.PresetCopyRepository;
import com.planner.common.RuleException;
import com.planner.recommend.RecommendResponses.CategoryResponse;
import com.planner.recommend.RecommendResponses.ItemResponse;
import com.planner.recommend.RecommendResponses.RecommendResponse;
import com.planner.user.User;
import com.planner.user.UserRepository;

// 추천 화면의 실제 일: 내 목록 읽기, 처음 한 번 기본 목록 복사하기, 항목 더하기·지우기.
// 룰렛 돌리기(무작위로 하나 고르기)는 화면이 한다. 서버는 목록만 지킨다.
//
// 바꾸는 일은 전부 먼저 회원 줄을 잠그고 시작한다 (LabelService 와 같은 방법).
// 같은 사람이 두 번 빠르게 누르거나 탭 두 개에서 동시에 보내도 하나씩 차례로 처리되어서,
// "한 목록에 30개까지", "같은 이름 금지", "기본 목록은 한 번만 복사" 검사를 둘 다 통과해 버리는 일이 없다
@Service
public class RecommendService {

    static final String SAME_TITLE = "이미 같은 항목이 있습니다.";

    private final RecommendCategoryRepository categoryRepository;
    private final RecommendItemRepository itemRepository;
    private final PresetRecommendItemRepository presetRepository;
    private final PresetCopyRepository presetCopyRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public RecommendService(RecommendCategoryRepository categoryRepository, RecommendItemRepository itemRepository,
            PresetRecommendItemRepository presetRepository, PresetCopyRepository presetCopyRepository,
            UserRepository userRepository, Clock clock) {
        this.categoryRepository = categoryRepository;
        this.itemRepository = itemRepository;
        this.presetRepository = presetRepository;
        this.presetCopyRepository = presetCopyRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    // 내 추천 목록 전부: 목록마다 그 안의 항목들. 읽기만 하고 아무것도 바꾸지 않는다 (GET 에서 부른다)
    public RecommendResponse list(Long userId) {
        boolean ready = presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.RECOMMEND);

        // 항목을 한 번에 읽어서 목록 번호별로 나눠 담는다
        Map<Long, List<ItemResponse>> itemsByCategory = new HashMap<>();
        for (RecommendItem item : itemRepository.findByUserIdOrderByIdAsc(userId)) {
            itemsByCategory.computeIfAbsent(item.getCategoryId(), id -> new ArrayList<>())
                    .add(new ItemResponse(item.getId(), item.getTitle()));
        }
        List<CategoryResponse> categories = new ArrayList<>();
        for (RecommendCategory category : categoryRepository.findByUserIdOrderBySortOrderAsc(userId)) {
            categories.add(new CategoryResponse(category.getId(), category.getName(),
                    itemsByCategory.getOrDefault(category.getId(), List.of())));
        }
        return new RecommendResponse(ready, categories, RecommendItem.MAX_PER_CATEGORY, RecommendItem.TITLE_MAX);
    }

    // 처음 한 번: 내 상황의 기본 목록을 "내 추천 목록"으로 복사한다.
    // 이미 받았으면 아무것도 하지 않는다. 그래서 몇 번을 불러도 결과가 같다 (탭 두 개가 동시에 불러도 한 번만 복사된다)
    @Transactional
    public void start(Long userId) {
        User user = lockUser(userId);
        if (user.getSituation() == null) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "설문을 먼저 마쳐 주세요.");
        }
        if (presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.RECOMMEND)) {
            return;
        }
        // 표시는 없는데 목록이 있는 경우(예전 데이터를 손으로 고친 경우 등)는 복사하지 않고 표시만 남긴다.
        // 견본 표가 비어 있어서 복사할 것이 없으면 표시를 남기지 않는다. 견본을 다시 채우는 동안(표를 비우고 서버를 다시 켜는 사이)
        // 처음 연 사람도 다음에 열 때 받을 수 있게 하려는 것이다
        if (!categoryRepository.existsByUserId(userId) && !copyPresets(userId, user.getSituation())) {
            return;
        }
        presetCopyRepository.save(new PresetCopy(userId, PresetCopy.RECOMMEND, LocalDateTime.now(clock)));
    }

    // 내 목록 하나에 항목을 더한다. 남의 목록 번호면 없는 것처럼 404
    @Transactional
    public void addItem(Long userId, Long categoryId, String title) {
        lockUser(userId);
        categoryRepository.findByIdAndUserId(categoryId, userId)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "추천 목록을 찾을 수 없습니다."));
        List<RecommendItem> items = itemRepository.findByCategoryIdOrderByIdAsc(categoryId);
        if (items.size() >= RecommendItem.MAX_PER_CATEGORY) {
            throw new RuleException(HttpStatus.CONFLICT,
                    "한 목록에는 항목을 " + RecommendItem.MAX_PER_CATEGORY + "개까지 넣을 수 있습니다.");
        }
        for (RecommendItem item : items) {
            // 대소문자만 다른 이름도 같은 것으로 본다 (MySQL 의 비교 방법과 맞춘다)
            if (item.getTitle().equalsIgnoreCase(title)) {
                throw new RuleException(HttpStatus.CONFLICT, SAME_TITLE);
            }
        }
        itemRepository.save(new RecommendItem(userId, categoryId, title));
    }

    // 내 항목을 지운다. 남의 항목이거나 이미 지워졌으면 404
    @Transactional
    public void deleteItem(Long userId, Long itemId) {
        lockUser(userId);
        RecommendItem item = itemRepository.findByIdAndUserId(itemId, userId)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "추천 항목을 찾을 수 없습니다."));
        itemRepository.delete(item);
    }

    // 상황의 기본 항목을 읽어 목록과 항목으로 복사한다. 목록은 처음 나온 순서대로 1, 2, ... 번이 된다.
    // 하나라도 복사했으면 true, 견본이 없어서 복사한 것이 없으면 false
    private boolean copyPresets(Long userId, String situation) {
        Map<String, RecommendCategory> categories = new HashMap<>();
        for (PresetRecommendItem preset : presetRepository.findBySituationOrderBySortOrderAsc(situation)) {
            RecommendCategory category = categories.get(preset.getCategory());
            if (category == null) {
                category = categoryRepository.save(
                        new RecommendCategory(userId, preset.getCategory(), categories.size() + 1));
                categories.put(preset.getCategory(), category);
            }
            itemRepository.save(new RecommendItem(userId, category.getId(), preset.getTitle()));
        }
        return !categories.isEmpty();
    }

    // 이 회원 줄을 잠그고 읽는다. 이 트랜잭션이 끝날 때까지 같은 회원의 다른 바꾸는 요청은 기다린다
    private User lockUser(Long userId) {
        return userRepository.findByIdForUpdate(userId).orElseThrow();
    }

}

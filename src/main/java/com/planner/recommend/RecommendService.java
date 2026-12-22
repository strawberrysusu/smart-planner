package com.planner.recommend;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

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

@Service
public class RecommendService {

    static final String SAME_TITLE = "이미 같은 항목이 있습니다.";

    private static final int DEFAULT_ACTIVE_MENUS = 10;

    private static final String MENU = "메뉴";
    private static final String POPULAR_CATEGORY = "인기 메뉴";
    private static final Set<String> MENU_NAMES = Set.of(MENU, POPULAR_CATEGORY,
            "근무 전후 식사", "오늘 뭐 먹지", "점심 메뉴", "저녁 메뉴");
    private static final List<String> POPULAR_ITEMS = List.of(
            "김치찌개", "돈가스", "비빔밥", "짜장면", "떡볶이", "제육볶음", "햄버거", "짬뽕", "김밥", "불고기");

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

    @Transactional(readOnly = true)
    public RecommendResponse list(Long userId) {
        boolean ready = presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.RECOMMEND)
                && presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.RECOMMEND_POPULAR);

        Map<Long, List<ItemResponse>> itemsByCategory = new HashMap<>();
        for (RecommendItem item : itemRepository.findByUserIdOrderByIdAsc(userId)) {
            itemsByCategory.computeIfAbsent(item.getCategoryId(), id -> new ArrayList<>())
                    .add(new ItemResponse(item.getId(), item.getTitle(), item.isDisabled()));
        }
        List<CategoryResponse> categories = new ArrayList<>();
        List<ItemResponse> menu = new ArrayList<>();
        Set<String> titles = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        Long menuId = null;
        for (RecommendCategory category : categoryRepository.findByUserIdOrderBySortOrderAsc(userId)) {
            List<ItemResponse> items = itemsByCategory.getOrDefault(category.getId(), List.of());
            if (!MENU_NAMES.contains(category.getName())) {
                categories.add(new CategoryResponse(category.getId(), category.getName(), items));
                continue;
            }
            if (menuId == null) menuId = category.getId();
            for (ItemResponse item : items) {
                if (titles.add(item.title())) menu.add(item);
            }
        }
        if (menuId != null) categories.add(0, new CategoryResponse(menuId, MENU, menu));
        return new RecommendResponse(ready, categories, RecommendItem.MAX_PER_CATEGORY, RecommendItem.TITLE_MAX);
    }

    @Transactional
    public void start(Long userId) {
        User user = lockUser(userId);
        if (user.getSituation() == null) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "설문을 먼저 마쳐 주세요.");
        }
        if (!presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.RECOMMEND)) {
            if (!categoryRepository.existsByUserId(userId) && !copyPresets(userId, user.getSituation())) {
                return;
            }
            presetCopyRepository.save(new PresetCopy(userId, PresetCopy.RECOMMEND, LocalDateTime.now(clock)));
        }
        if (!presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.RECOMMEND_POPULAR)) {
            copyPopularMenu(userId);
            presetCopyRepository.save(new PresetCopy(userId, PresetCopy.RECOMMEND_POPULAR, LocalDateTime.now(clock)));
        }
    }

    private void copyPopularMenu(Long userId) {
        List<RecommendCategory> categories = categoryRepository.findByUserIdOrderBySortOrderAsc(userId);
        if (categories.stream().anyMatch(category -> MENU.equals(category.getName()) || POPULAR_CATEGORY.equals(category.getName()))) {
            return;
        }
        int order = categories.isEmpty() ? 0 : Math.min(0, categories.get(0).getSortOrder() - 1);
        RecommendCategory popular = categoryRepository.save(new RecommendCategory(userId, MENU, order));
        int enabled = (int) menuItems(userId).stream().filter(item -> !item.isDisabled()).count();
        for (String title : POPULAR_ITEMS) {
            boolean disabled = enabled >= DEFAULT_ACTIVE_MENUS;
            if (!disabled) enabled++;
            itemRepository.save(new RecommendItem(userId, popular.getId(), title, disabled));
        }
    }

    @Transactional
    public void addItem(Long userId, Long categoryId, String title) {
        lockUser(userId);
        RecommendCategory category = categoryRepository.findByIdAndUserId(categoryId, userId)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "추천 목록을 찾을 수 없습니다."));
        List<RecommendItem> items = MENU_NAMES.contains(category.getName())
                ? menuItems(userId) : itemRepository.findByCategoryIdOrderByIdAsc(categoryId);
        Set<String> titles = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (RecommendItem item : items) titles.add(item.getTitle());
        if (titles.size() >= RecommendItem.MAX_PER_CATEGORY) {
            throw new RuleException(HttpStatus.CONFLICT,
                    "한 목록에는 항목을 " + RecommendItem.MAX_PER_CATEGORY + "개까지 넣을 수 있습니다.");
        }
        if (titles.contains(title)) {
            throw new RuleException(HttpStatus.CONFLICT, SAME_TITLE);
        }
        itemRepository.save(new RecommendItem(userId, categoryId, title));
    }

    @Transactional
    public void setDisabled(Long userId, Long itemId, boolean disabled) {
        lockUser(userId);
        RecommendItem item = itemRepository.findByIdAndUserId(itemId, userId)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "추천 항목을 찾을 수 없습니다."));
        item.setDisabled(disabled);
    }

    @Transactional
    public void deleteItem(Long userId, Long itemId) {
        lockUser(userId);
        RecommendItem item = itemRepository.findByIdAndUserId(itemId, userId)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "추천 항목을 찾을 수 없습니다."));
        List<RecommendItem> menu = menuItems(userId);
        if (menu.stream().anyMatch(entry -> entry.getId().equals(itemId))) {
            itemRepository.deleteAll(menu.stream()
                    .filter(entry -> entry.getTitle().equalsIgnoreCase(item.getTitle())).toList());
        } else {
            itemRepository.delete(item);
        }
    }

    private List<RecommendItem> menuItems(Long userId) {
        List<Long> ids = categoryRepository.findByUserIdOrderBySortOrderAsc(userId).stream()
                .filter(category -> MENU_NAMES.contains(category.getName()))
                .map(RecommendCategory::getId).toList();
        return itemRepository.findByUserIdOrderByIdAsc(userId).stream()
                .filter(item -> ids.contains(item.getCategoryId())).toList();
    }

    private boolean copyPresets(Long userId, String situation) {
        List<PresetRecommendItem> presets = presetRepository.findBySituationOrderBySortOrderAsc(situation);
        if (presets.isEmpty()) return false;
        Map<String, RecommendCategory> categories = new HashMap<>();
        Set<String> titles = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        int enabledMenus = 0;
        if (!presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.RECOMMEND_POPULAR)) {
            RecommendCategory menu = categoryRepository.save(new RecommendCategory(userId, MENU, 0));
            categories.put(MENU, menu);
            for (String title : POPULAR_ITEMS) {
                itemRepository.save(new RecommendItem(userId, menu.getId(), title));
                titles.add(title);
                enabledMenus++;
            }
        }
        for (PresetRecommendItem preset : presets) {
            String name = MENU_NAMES.contains(preset.getCategory()) ? MENU : preset.getCategory();
            boolean menu = MENU.equals(name);
            if (menu && !titles.add(preset.getTitle())) continue;
            RecommendCategory category = categories.computeIfAbsent(name, key -> categoryRepository.save(
                    new RecommendCategory(userId, key, categories.size() + 1)));
            boolean disabled = menu && enabledMenus >= DEFAULT_ACTIVE_MENUS;
            if (menu && !disabled) enabledMenus++;
            itemRepository.save(new RecommendItem(userId, category.getId(), preset.getTitle(), disabled));
        }
        return true;
    }

    private User lockUser(Long userId) {
        return userRepository.findByIdForUpdate(userId).orElseThrow();
    }

}

// ====================================================================================
// 이 파일 한눈에 보기: RecommendService.java
// ====================================================================================
// [한마디로]
// 추천 화면의 실제 일을 처리하는 서비스(주방)예요. 내 추천 목록 읽기, 처음 한 번 기본 목록
// 복사해 오기, 항목 더하기, 항목 지우기를 맡아요. 식당으로 치면 주문서(요청)를 받아 규칙대로
// 음식을 만들어 내는 주방이에요.
// 룰렛 돌리기(무작위로 하나 고르기)는 화면이 해요. 서버는 목록만 지켜요.
//
// [왜 필요한가요]
// 이 파일이 없으면 컨트롤러(직원)가 넘길 곳이 없어요. "한 목록에 30개까지", "같은 이름 금지",
// "남의 목록은 건드릴 수 없음" 같은 규칙을 지키는 곳이 바로 여기예요.
//
// [사이트에서 언제 실행되나요]
// 추천 화면이 목록을 불러올 때(list), 처음 시작할 때(start), 항목을 더하거나 지울 때
// (addItem, deleteItem)예요. 주소는 /api/recommend 로 시작해요.
//
// [앞뒤로 이어지는 파일]
// RecommendController(직원) → 이 파일 → 창고 담당들(RecommendCategoryRepository,
// RecommendItemRepository, PresetRecommendItemRepository, PresetCopyRepository, UserRepository)
// 규칙에 어긋나면 RuleException 을 던지고, 컨트롤러가 받아서 응답 번호와 문장으로 바꿔 줘요.
//
// [이 파일에 나오는 낯선 말]
// - 서비스(@Service): "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면
//   전부 없던 일이 돼요.
// - 잠금(lock): 한 사람의 장부 줄을 쓰는 동안 다른 요청이 같은 줄을 못 건드리고 기다리게 하는 거예요.
// - 기본 목록(견본, preset): 처음 쓰는 사람에게 복사해 주려고 미리 DB 에 넣어 둔 추천 목록이에요.
// - 404 / 409: 그런 것이 없어요 / 이미 있는 것과 부딪혀요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.recommend 폴더(패키지)에 있어요. 추천 화면에 필요한 코드를 모아 둔 곳이에요.
package com.planner.recommend;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock: 지금 시각을 알려 주는 시계예요. 테스트에서는 가짜 시계로 바꿔 끼울 수 있어요.
// - HttpStatus: 200, 404 같은 응답 번호에 이름을 붙여 둔 목록이에요.
// - PresetCopy: "이 회원은 기본 목록을 이미 받았다"는 표시 카드예요. (common 폴더)
// - RuleException: 규칙에 어긋났다는 신호(예외)예요. 응답 번호와 안내 문장을 함께 실어요.
// - RecommendResponses 안의 세 가지: 화면에 보낼 응답 양식(영수증 양식)이에요.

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

// 추천 화면의 실제 일: 내 목록 읽기, 처음 한 번 기본 목록 복사하기, 항목 더하기·지우기.
// 룰렛 돌리기(무작위로 하나 고르기)는 화면이 한다. 서버는 목록만 지킨다.
//
// 바꾸는 일은 전부 먼저 회원 줄을 잠그고 시작한다 (LabelService 와 같은 방법).
// 같은 사람이 두 번 빠르게 누르거나 탭 두 개에서 동시에 보내도 하나씩 차례로 처리되어서,
// "한 목록에 30개까지", "같은 이름 금지", "기본 목록은 한 번만 복사" 검사를 둘 다 통과해 버리는 일이 없다
//
// [쉽게 풀면] 같은 사람의 주문이 동시에 두 장 들어오면, 주방이 그 사람 장부 줄에 자물쇠를 걸고
// 한 장씩 차례로 처리해요. 둘 다 "아직 29개네, 넣어도 되겠다"라고 동시에 믿어 버려서
// 31개가 되는 일을 막으려는 거예요.
//
// @Service: 스프링이 이 표시를 보면 이 클래스의 객체(빈)를 하나 만들어 보관해 두고,
// 컨트롤러가 필요하다고 하면 넣어 줘요.
@Service
public class RecommendService {

    // 같은 이름의 항목이 이미 있을 때 화면에 보여 줄 안내 문장이에요.
    // static final 은 "객체 없이 쓸 수 있고, 한 번 정하면 바꿀 수 없다"는 뜻이에요.
    // 패키지 안(같은 폴더)의 다른 코드, 예를 들어 컨트롤러가 이 문장을 같이 쓸 수 있게 열어 뒀어요.
    static final String SAME_TITLE = "이미 같은 항목이 있습니다.";

    private static final String MENU = "메뉴";
    private static final String POPULAR_CATEGORY = "인기 메뉴";
    private static final Set<String> MENU_NAMES = Set.of(MENU, POPULAR_CATEGORY,
            "근무 전후 식사", "오늘 뭐 먹지", "점심 메뉴", "저녁 메뉴");
    private static final List<String> POPULAR_ITEMS = List.of(
            "김치찌개", "돈가스", "비빔밥", "짜장면", "떡볶이", "제육볶음", "햄버거", "짬뽕", "김밥", "불고기");

    // 아래 여섯 칸은 이 서비스가 일할 때 쓰는 도구들이에요. 스프링이 생성자를 통해 넣어 줘요.
    // 추천 목록(예: "점심 메뉴")을 DB 에서 꺼내고 넣는 창고 담당이에요.
    private final RecommendCategoryRepository categoryRepository;
    // 목록 안의 항목(예: "김치찌개")을 맡은 창고 담당이에요.
    private final RecommendItemRepository itemRepository;
    // 처음 복사해 줄 기본 항목(견본)을 맡은 창고 담당이에요.
    private final PresetRecommendItemRepository presetRepository;
    // "기본 목록을 이미 받았다"는 표시를 맡은 창고 담당이에요.
    private final PresetCopyRepository presetCopyRepository;
    // 회원 줄을 꺼내고 잠그는 창고 담당이에요.
    private final UserRepository userRepository;
    // 지금 시각을 알려 주는 시계예요. 표시를 남길 때 시각을 적으려고 써요.
    private final Clock clock;

    // 생성자: 스프링이 이 서비스를 만들 때 한 번 부르면서 위 도구들을 넣어 줘요(생성자 주입).
    // 받은 것을 그대로 위의 칸에 담아 둬요.
    public RecommendService(RecommendCategoryRepository categoryRepository, RecommendItemRepository itemRepository,
            PresetRecommendItemRepository presetRepository, PresetCopyRepository presetCopyRepository,
            UserRepository userRepository, Clock clock) {
        // (문법) this.칸 = 받은 값 은 "이 객체의 칸에 받은 값을 담는다"는 뜻이에요. 아래 여섯 줄이 모두 같아요.
        this.categoryRepository = categoryRepository;
        this.itemRepository = itemRepository;
        this.presetRepository = presetRepository;
        this.presetCopyRepository = presetCopyRepository;
        // 위와 같은 방식으로 나머지 도구도 담아요.
        this.userRepository = userRepository;
        this.clock = clock;
    }

    // ------------------------------------------------------------------------------
    // list: 내 추천 목록 읽기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 목록들과 그 안의 항목들을 한 상자에 담아 돌려줘요.
    // [언제 불리나요] 추천 화면을 열 때, 그리고 컨트롤러가 항목을 더하거나 지운 뒤 최신 상태를
    //   다시 보내 줄 때예요.
    // [받는 것] userId = 로그인한 회원의 번호
    // [돌려주는 것] 기본 목록을 받았는지, 목록들, 한 목록의 최대 항목 수, 항목 이름 최대 길이
    // [참고] 내 추천 목록 전부: 목록마다 그 안의 항목들. 읽기만 하고 아무것도 바꾸지 않는다 (GET 에서 부른다)
    @Transactional(readOnly = true)
    public RecommendResponse list(Long userId) {
        // 기존 회원도 인기 메뉴를 받기 전에는 화면에서 POST /start 를 호출해요.
        boolean ready = presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.RECOMMEND)
                && presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.RECOMMEND_POPULAR);

        // 항목을 한 번에 읽어서 목록 번호별로 나눠 담는다
        // (문법) Map<Long, List<ItemResponse>> 는 "번호(Long)마다 항목 목록 하나"를 짝지어 두는 표예요.
        Map<Long, List<ItemResponse>> itemsByCategory = new HashMap<>();
        // 2단계. 내 항목을 전부 읽어서(오래된 순), 목록 번호가 같은 것끼리 같은 칸에 모아요.
        // 목록마다 DB 에 따로 물어보지 않고 한 번에 읽는 이유는 물어보는 횟수를 줄이려는 거예요.
        for (RecommendItem item : itemRepository.findByUserIdOrderByIdAsc(userId)) {
            // computeIfAbsent: 이 번호의 칸이 아직 없으면 빈 목록을 새로 만들어 넣고, 있으면 그대로 써요.
            // 그다음 줄의 add 로 항목(번호와 이름만 담은 응답 양식)을 그 칸에 더해요.
            itemsByCategory.computeIfAbsent(item.getCategoryId(), id -> new ArrayList<>())
                    .add(new ItemResponse(item.getId(), item.getTitle()));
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
        // 4단계. 상한값(30개, 30자)도 같이 보내요. 화면이 같은 숫자로 미리 안내할 수 있어요.
        return new RecommendResponse(ready, categories, RecommendItem.MAX_PER_CATEGORY, RecommendItem.TITLE_MAX);
    }

    // ------------------------------------------------------------------------------
    // start: 기본 목록 복사해 오기
    // ------------------------------------------------------------------------------
    // [하는 일] 상황별 기본 목록과 공통 인기 메뉴를 각각 한 번만 복사해요.
    // [언제 불리나요] 추천 화면에서 아직 받지 않은 목록이 있을 때예요.
    // [받는 것] userId = 로그인한 회원의 번호
    // [돌려주는 것] 없어요(void). 규칙에 어긋나면 예외를 던져요.
    // @Transactional: 복사 도중 하나라도 실패하면 지금까지 한 일을 전부 없던 일로 돌려요.
    // [참고] 처음 한 번: 내 상황의 기본 목록을 "내 추천 목록"으로 복사한다.
    // 이미 받았으면 아무것도 하지 않는다. 그래서 몇 번을 불러도 결과가 같다 (탭 두 개가 동시에 불러도 한 번만 복사된다)
    @Transactional
    public void start(Long userId) {
        // 1단계. 먼저 내 회원 줄을 잠가요. 탭 두 개가 동시에 와도 한 번에 하나씩만 처리돼요.
        User user = lockUser(userId);
        // 2단계. 설문을 안 마쳤으면 어떤 기본 목록을 줄지 몰라요. 그래서 400(보낸 내용이 잘못됐다는 번호)으로 막아요.
        if (user.getSituation() == null) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "설문을 먼저 마쳐 주세요.");
        }
        if (!presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.RECOMMEND)) {
            // 기존 목록은 보존하고, 첫 방문에 견본이 비어 있으면 다음 방문에 다시 시도해요.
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
        for (String title : POPULAR_ITEMS) {
            itemRepository.save(new RecommendItem(userId, popular.getId(), title));
        }
    }

    // ------------------------------------------------------------------------------
    // addItem: 항목 더하기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 목록 하나에 새 항목을 더해요.
    // [언제 불리나요] 추천 화면에서 항목을 추가할 때예요. 컨트롤러의 항목 추가가 불러요.
    // [받는 것] userId = 내 번호, categoryId = 어느 목록인지, title = 새 항목 이름
    // [돌려주는 것] 없어요(void). 안 되면 404(없는 목록) 또는 409(30개 초과, 같은 이름)예요.
    // [참고] 내 목록 하나에 항목을 더한다. 남의 목록 번호면 없는 것처럼 404
    @Transactional
    public void addItem(Long userId, Long categoryId, String title) {
        // 1단계. 회원 줄을 잠가서 같은 사람의 요청을 한 번에 하나씩 처리해요.
        lockUser(userId);
        // 2단계. 이 목록이 정말 내 것인지 확인해요. "번호 + 내 번호"로 찾기 때문에 남의 목록은
        // 없는 것처럼 나와요. 남의 목록이 있다는 사실조차 알려 주지 않으려고 403 이 아니라 404 를 써요.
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
        // 5단계. 모든 검사를 통과했으니 새 항목 카드를 만들어 저장해요.
        itemRepository.save(new RecommendItem(userId, categoryId, title));
    }

    // ------------------------------------------------------------------------------
    // deleteItem: 항목 지우기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 항목 하나를 지워요.
    // [언제 불리나요] 추천 화면에서 항목을 지울 때예요. 컨트롤러의 항목 삭제가 불러요.
    // [받는 것] userId = 내 번호, itemId = 지울 항목 번호
    // [돌려주는 것] 없어요(void). 남의 항목이거나 이미 지워졌으면 404 예요.
    // [참고] 내 항목을 지운다. 남의 항목이거나 이미 지워졌으면 404
    @Transactional
    public void deleteItem(Long userId, Long itemId) {
        // 먼저 회원 줄을 잠그고, "번호 + 내 번호"로 항목을 찾아요. 남의 것이면 못 찾아서 404 가 돼요.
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

    // ------------------------------------------------------------------------------
    // copyPresets: 견본을 내 목록과 항목으로 복사하기 (start 안에서만 써요)
    // ------------------------------------------------------------------------------
    // [하는 일] 내 상황의 견본 항목을 읽어서 내 목록과 내 항목 카드로 만들어 저장해요.
    // [참고] 상황의 기본 항목을 읽어 목록과 항목으로 복사한다. 목록은 처음 나온 순서대로 1, 2, ... 번이 된다.
    // 하나라도 복사했으면 true, 견본이 없어서 복사한 것이 없으면 false
    private boolean copyPresets(Long userId, String situation) {
        List<PresetRecommendItem> presets = presetRepository.findBySituationOrderBySortOrderAsc(situation);
        if (presets.isEmpty()) return false;
        Map<String, RecommendCategory> categories = new HashMap<>();
        Set<String> titles = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if (!presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.RECOMMEND_POPULAR)) {
            RecommendCategory menu = categoryRepository.save(new RecommendCategory(userId, MENU, 0));
            categories.put(MENU, menu);
            for (String title : POPULAR_ITEMS) {
                itemRepository.save(new RecommendItem(userId, menu.getId(), title));
                titles.add(title);
            }
        }
        for (PresetRecommendItem preset : presets) {
            String name = MENU_NAMES.contains(preset.getCategory()) ? MENU : preset.getCategory();
            if (MENU.equals(name) && !titles.add(preset.getTitle())) continue;
            RecommendCategory category = categories.computeIfAbsent(name, key -> categoryRepository.save(
                    new RecommendCategory(userId, key, categories.size() + 1)));
            itemRepository.save(new RecommendItem(userId, category.getId(), preset.getTitle()));
        }
        return true;
    }

    // ------------------------------------------------------------------------------
    // lockUser: 회원 줄 잠그고 읽기
    // ------------------------------------------------------------------------------
    // 위의 start, addItem, deleteItem 이 시작할 때 불러요.
    // orElseThrow() 는 회원이 없으면 예외로 멈춰요. 로그인한 사람의 번호라서 없을 일은 거의 없어요.
    // [참고] 이 회원 줄을 잠그고 읽는다. 이 트랜잭션이 끝날 때까지 같은 회원의 다른 바꾸는 요청은 기다린다
    private User lockUser(Long userId) {
        return userRepository.findByIdForUpdate(userId).orElseThrow();
    }

}

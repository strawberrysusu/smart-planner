package com.planner.recommend;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.planner.common.Letters;
import com.planner.common.PresetCopy;
import com.planner.common.PresetCopyRepository;
import com.planner.common.RuleException;
import com.planner.support.TestAccounts;
import com.planner.support.Together;
import com.planner.user.Situation;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class RecommendApiTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private RecommendService recommendService;

    @Autowired
    private RecommendItemRepository itemRepository;

    @Autowired
    private RecommendCategoryRepository categoryRepository;

    @Autowired
    private PresetRecommendItemRepository presetRepository;

    @Autowired
    private PresetRecommendSeeder seeder;

    @Autowired
    private PresetCopyRepository presetCopyRepository;

    private ResultActions send(MockHttpServletRequestBuilder request, MockHttpSession session, String body)
            throws Exception {
        return mvc.perform(request.session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String start(MockHttpSession session) throws Exception {
        return send(post("/api/recommend/start"), session, "")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    private ResultActions addItem(MockHttpSession session, long categoryId, String title) throws Exception {
        return send(post("/api/recommend/categories/" + categoryId + "/items"), session,
                "{\"title\":\"" + title + "\"}");
    }

    private ResultActions deleteItem(MockHttpSession session, long itemId) throws Exception {
        return mvc.perform(delete("/api/recommend/items/" + itemId).session(session).header(HEADER, "fetch"));
    }

    private ResultActions setDisabled(MockHttpSession session, long itemId, Boolean disabled) throws Exception {
        String body = disabled == null ? "{}" : "{\"disabled\":" + disabled + "}";
        return send(put("/api/recommend/items/" + itemId + "/disabled"), session, body);
    }

    private long idAt(String body, String path) {
        return ((Number) JsonPath.read(body, path)).longValue();
    }

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    @Test
    void everySituationHasItsOwnPresetLists() {
        for (Situation situation : Situation.values()) {
            List<PresetRecommendItem> rows = presetRepository.findBySituationOrderBySortOrderAsc(situation.name());
            Set<String> categories = new HashSet<>();
            Set<String> seen = new HashSet<>();
            for (PresetRecommendItem row : rows) {
                categories.add(row.getCategory());
                assertThat(Letters.count(row.getTitle())).isBetween(1, RecommendItem.TITLE_MAX);
                assertThat(Letters.hasLetterOrDigit(row.getTitle())).isTrue();
                assertThat(seen.add(row.getCategory() + "/" + row.getTitle().toLowerCase())).isTrue();
            }
            assertThat(categories).hasSize(2);
            assertThat(rows).hasSize(20);
        }

        long before = presetRepository.count();
        seeder.run(null);
        assertThat(presetRepository.count()).isEqualTo(before);
    }

    @Test
    void firstUseCopiesTheListsOfMySituationOnce() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-first@example.com", "추천", "SHIFT_WORKER", "SOLO");

        mvc.perform(get("/api/recommend").session(me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(false))
                .andExpect(jsonPath("$.categories.length()").value(0))
                .andExpect(jsonPath("$.itemLimit").value(30))
                .andExpect(jsonPath("$.titleMax").value(30));
        mvc.perform(get("/api/recommend").session(me)).andExpect(jsonPath("$.ready").value(false));

        String first = start(me);
        assertThat((Boolean) JsonPath.read(first, "$.ready")).isTrue();
        assertMenu(first, "쉬는 날 할 일", "나이트 전 든든한 비빔밥", "퇴근 후 따뜻한 야채죽", "계란말이 김밥",
                "닭가슴살 샐러드", "고구마와 우유", "바나나와 그릭요거트", "소고기 미역국 정식", "따뜻한 우동 한 그릇",
                "두부조림 도시락", "오트밀 한 그릇");
        assertThat((Integer) JsonPath.read(first, "$.categories[1].items.length()")).isEqualTo(10);

        assertThat(start(me)).isEqualTo(first);
        assertThat(mvc.perform(get("/api/recommend").session(me)).andReturn().getResponse().getContentAsString())
                .isEqualTo(first);

        MockHttpSession seeker = TestAccounts.surveyed(mvc, "rec-first2@example.com", "취준", "JOB_SEEKER", "SOLO");
        String other = start(seeker);
        assertMenu(other, "오늘 할 일", "김치볶음밥", "된장찌개", "닭가슴살 덮밥", "계란 넣은 라면", "참치마요 덮밥",
                "카레라이스", "순댓국", "제육덮밥", "편의점 김밥과 컵라면");
    }

    private void assertMenu(String body, String todoName, String... additionalTitles) {
        assertThat((Integer) JsonPath.read(body, "$.categories.length()")).isEqualTo(2);
        assertThat((String) JsonPath.read(body, "$.categories[0].name")).isEqualTo("메뉴");
        assertThat((String) JsonPath.read(body, "$.categories[1].name")).isEqualTo(todoName);
        List<String> expected = new ArrayList<>(List.of("김치찌개", "돈가스", "비빔밥", "짜장면", "떡볶이",
                "제육볶음", "햄버거", "짬뽕", "김밥", "불고기"));
        expected.addAll(List.of(additionalTitles));
        List<String> titles = JsonPath.read(body, "$.categories[0].items[*].title");
        assertThat(titles).containsExactlyElementsOf(expected);
    }

    @Test
    void existingMemberGetsPopularItemsWithoutChangingEditedOrEmptiedLists() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-existing@example.com", "기존", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        presetCopyRepository.save(new PresetCopy(userId, PresetCopy.RECOMMEND, LocalDateTime.now()));
        RecommendCategory food = categoryRepository.save(new RecommendCategory(userId, "오늘 뭐 먹지", 1));
        itemRepository.save(new RecommendItem(userId, food.getId(), "김치찌개"));
        itemRepository.save(new RecommendItem(userId, food.getId(), "내가 추가한 야식"));
        categoryRepository.save(new RecommendCategory(userId, "공강 시간 할 일", 2));

        String before = mvc.perform(get("/api/recommend").session(me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[0].name").value("메뉴"))
                .andExpect(jsonPath("$.ready").value(false))
                .andExpect(jsonPath("$.categories.length()").value(2))
                .andReturn().getResponse().getContentAsString();
        assertThat(presetCopyRepository.countByUserIdAndKind(userId, PresetCopy.RECOMMEND_POPULAR)).isZero();
        assertThat(categoryRepository.findByUserIdOrderBySortOrderAsc(userId)).hasSize(2);

        String after = start(me);
        assertThat((Boolean) JsonPath.read(after, "$.ready")).isTrue();
        assertMenu(after, "공강 시간 할 일", "내가 추가한 야식");
        assertThat(idAt(after, "$.categories[0].items[10].id"))
                .isEqualTo(idAt(before, "$.categories[0].items[1].id"));
        assertThat(idAt(after, "$.categories[1].id")).isEqualTo(idAt(before, "$.categories[1].id"));
        assertThat((Integer) JsonPath.read(after, "$.categories[1].items.length()")).isZero();
        assertThat(itemRepository.findByCategoryIdOrderByIdAsc(food.getId())).extracting(RecommendItem::getId)
                .containsExactly(idAt(before, "$.categories[0].items[0].id"), idAt(before, "$.categories[0].items[1].id"));
        assertThat(start(me)).isEqualTo(after);
    }

    @Test
    void legacyMenuKeepsOriginalRowsUntilDeletingDuplicatesAndPersonalItems() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-legacy@example.com", "보존", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        presetCopyRepository.save(new PresetCopy(userId, PresetCopy.RECOMMEND, LocalDateTime.now()));
        presetCopyRepository.save(new PresetCopy(userId, PresetCopy.RECOMMEND_POPULAR, LocalDateTime.now()));
        RecommendCategory food = categoryRepository.save(new RecommendCategory(userId, "오늘 뭐 먹지", 1));
        RecommendCategory todo = categoryRepository.save(new RecommendCategory(userId, "공강 시간 할 일", 2));
        RecommendCategory popular = categoryRepository.save(new RecommendCategory(userId, "인기 메뉴", 0));
        RecommendItem hidden = itemRepository.save(new RecommendItem(userId, food.getId(), "pho"));
        RecommendItem personal = itemRepository.save(new RecommendItem(userId, food.getId(), "My Pasta"));
        RecommendItem shown = itemRepository.save(new RecommendItem(userId, popular.getId(), "Pho"));
        RecommendItem task = itemRepository.save(new RecommendItem(userId, todo.getId(), "PHO"));

        String body = mvc.perform(get("/api/recommend").session(me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(true))
                .andExpect(jsonPath("$.categories.length()").value(2))
                .andExpect(jsonPath("$.categories[0].name").value("메뉴"))
                .andExpect(jsonPath("$.categories[0].items.length()").value(2))
                .andExpect(jsonPath("$.categories[0].items[0].title").value("Pho"))
                .andExpect(jsonPath("$.categories[0].items[1].title").value("My Pasta"))
                .andExpect(jsonPath("$.categories[1].name").value("공강 시간 할 일"))
                .andReturn().getResponse().getContentAsString();
        assertThat(idAt(body, "$.categories[0].id")).isEqualTo(popular.getId());
        assertThat(idAt(body, "$.categories[0].items[0].id")).isEqualTo(shown.getId());
        assertThat(idAt(body, "$.categories[0].items[1].id")).isEqualTo(personal.getId());
        assertThat(start(me)).isEqualTo(body);
        assertThat(categoryRepository.findByUserIdOrderBySortOrderAsc(userId)).extracting(RecommendCategory::getName)
                .containsExactly("인기 메뉴", "오늘 뭐 먹지", "공강 시간 할 일");
        assertThat(itemRepository.findByCategoryIdOrderByIdAsc(food.getId())).extracting(RecommendItem::getId)
                .containsExactly(hidden.getId(), personal.getId());
        assertThat(itemRepository.findByCategoryIdOrderByIdAsc(popular.getId())).extracting(RecommendItem::getId)
                .containsExactly(shown.getId());
        addItem(me, popular.getId(), " my pasta ").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 같은 항목이 있습니다."));

        deleteItem(me, shown.getId()).andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[0].items.length()").value(1))
                .andExpect(jsonPath("$.categories[0].items[0].title").value("My Pasta"))
                .andExpect(jsonPath("$.categories[1].items[0].title").value("PHO"));
        assertThat(itemRepository.existsById(shown.getId())).isFalse();
        assertThat(itemRepository.existsById(hidden.getId())).isFalse();
        deleteItem(me, personal.getId()).andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[0].items.length()").value(0));
        assertThat((Integer) JsonPath.read(start(me), "$.categories[0].items.length()")).isZero();
        assertThat(itemRepository.findByUserIdOrderByIdAsc(userId)).extracting(RecommendItem::getId)
                .containsExactly(task.getId());
        assertThat(categoryRepository.findByUserIdOrderBySortOrderAsc(userId)).extracting(RecommendCategory::getId)
                .containsExactly(popular.getId(), food.getId(), todo.getId());
    }

    @Test
    void legacyFoodListsShareOneLimitOfThirtyDistinctTitles() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-shared-limit@example.com", "합산", "OFFICE_WORKER", "SOLO");
        long userId = userIdOf(me);
        RecommendCategory popular = categoryRepository.save(new RecommendCategory(userId, "인기 메뉴", 0));
        RecommendCategory food = categoryRepository.save(new RecommendCategory(userId, "점심 메뉴", 1));
        categoryRepository.save(new RecommendCategory(userId, "퇴근 후 할 일", 2));
        itemRepository.save(new RecommendItem(userId, popular.getId(), "Pho"));
        itemRepository.save(new RecommendItem(userId, food.getId(), "PHO"));
        for (int i = 1; i <= 28; i++) {
            long categoryId = i <= 14 ? popular.getId() : food.getId();
            itemRepository.save(new RecommendItem(userId, categoryId, "메뉴" + i));
        }
        assertThat((Integer) JsonPath.read(start(me), "$.categories[0].items.length()")).isEqualTo(29);
        addItem(me, food.getId(), "메뉴1").andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 같은 항목이 있습니다."));
        addItem(me, popular.getId(), "서른번째").andExpect(status().isCreated())
                .andExpect(jsonPath("$.categories[0].items.length()").value(30));
        for (long categoryId : List.of(popular.getId(), food.getId())) {
            addItem(me, categoryId, "서른한번째").andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("한 목록에는 항목을 30개까지 넣을 수 있습니다."));
        }

        RecommendItem extra = itemRepository.save(new RecommendItem(userId, food.getId(), "기존 개인 메뉴"));
        List<String> preserved = JsonPath.read(start(me), "$.categories[0].items[*].title");
        assertThat(preserved).hasSize(31).contains("기존 개인 메뉴", "서른번째");
        addItem(me, food.getId(), "새 메뉴").andExpect(status().isConflict());
        deleteItem(me, extra.getId()).andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[0].items.length()").value(30));
    }

    @Test
    void missingCopyMarksDoNotRefillAnExistingEmptyPopularMenu() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-unmarked@example.com", "기록", "STUDENT", "SOLO");
        long userId = userIdOf(me);
        RecommendCategory popular = categoryRepository.save(new RecommendCategory(userId, "인기 메뉴", 0));
        categoryRepository.save(new RecommendCategory(userId, "내 목록", 1));

        String body = start(me);
        assertThat((Boolean) JsonPath.read(body, "$.ready")).isTrue();
        assertThat((Integer) JsonPath.read(body, "$.categories.length()")).isEqualTo(2);
        assertThat(idAt(body, "$.categories[0].id")).isEqualTo(popular.getId());
        assertThat((Integer) JsonPath.read(body, "$.categories[0].items.length()")).isZero();
        assertThat(start(me)).isEqualTo(body);
    }

    @Test
    void nothingToCopyLeavesNoMarkSoALaterVisitStillGetsThePresets() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-empty@example.com", "빈견본", "OFFICE_WORKER", "SOLO");
        long userId = userIdOf(me);
        List<PresetRecommendItem> rows = presetRepository.findBySituationOrderBySortOrderAsc("OFFICE_WORKER");
        List<PresetRecommendItem> copies = new ArrayList<>();
        for (PresetRecommendItem row : rows) {
            copies.add(new PresetRecommendItem(row.getSituation(), row.getCategory(), row.getTitle(), row.getSortOrder()));
        }
        presetRepository.deleteAll(rows);
        try {
            String empty = start(me);
            assertThat((Boolean) JsonPath.read(empty, "$.ready")).isFalse();
            assertThat((Integer) JsonPath.read(empty, "$.categories.length()")).isZero();
            assertThat(presetCopyRepository.countByUserIdAndKind(userId, PresetCopy.RECOMMEND)).isZero();
            assertThat(presetCopyRepository.countByUserIdAndKind(userId, PresetCopy.RECOMMEND_POPULAR)).isZero();
        } finally {
            presetRepository.saveAll(copies);
        }
        String later = start(me);
        assertThat((Boolean) JsonPath.read(later, "$.ready")).isTrue();
        assertMenu(later, "퇴근 후 할 일", "김치찌개 백반", "순두부찌개", "칼국수", "쌀국수", "초밥", "샐러드 도시락", "부대찌개");
        assertThat((Integer) JsonPath.read(later, "$.categories[1].items.length()")).isEqualTo(10);
    }

    @Test
    void startNeedsTheSurvey() throws Exception {
        MockHttpSession me = TestAccounts.signUpAndLogin(mvc, "rec-nosurvey@example.com", "설문전");
        send(post("/api/recommend/start"), me, "")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("설문을 먼저 마쳐 주세요."));
    }

    @Test
    void menuDefaultsToTenEnabledItemsAndTheRestDisabledAndCanBeToggled() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-disabled@example.com", "비활성", "STUDENT", "SOLO");
        String body = start(me);
        List<Boolean> flags = JsonPath.read(body, "$.categories[0].items[*].disabled");
        assertThat(flags).hasSizeGreaterThan(10);
        assertThat(flags.subList(0, 10)).doesNotContain(true);
        assertThat(flags.subList(10, flags.size())).doesNotContain(false);
        assertThat(JsonPath.<List<Boolean>>read(body, "$.categories[1].items[*].disabled")).doesNotContain(true);

        long firstId = idAt(body, "$.categories[0].items[0].id");
        long otherId = idAt(body, "$.categories[0].items[10].id");
        String toggled = setDisabled(me, firstId, true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[0].items[0].disabled").value(true))
                .andReturn().getResponse().getContentAsString();
        assertThat(start(me)).isEqualTo(toggled);
        setDisabled(me, firstId, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[0].items[0].disabled").value(false));
        setDisabled(me, otherId, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[0].items[10].disabled").value(false));
        setDisabled(me, otherId, null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("사용 여부를 정해 주세요."));

        MockHttpSession other = TestAccounts.surveyed(mvc, "rec-disabled-other@example.com", "남", "STUDENT", "SOLO");
        start(other);
        setDisabled(other, otherId, true).andExpect(status().isNotFound());
        assertThat(JsonPath.<Boolean>read(start(me), "$.categories[0].items[10].disabled")).isFalse();
    }

    @Test
    void addAndDeleteItems() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-crud@example.com", "고치기", "STUDENT", "SOLO");
        long categoryId = idAt(start(me), "$.categories[0].id");

        String added = addItem(me, categoryId, "　 야식 라면  ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.categories[0].items.length()").value(18))
                .andExpect(jsonPath("$.categories[0].items[17].title").value("야식 라면"))
                .andReturn().getResponse().getContentAsString();
        long itemId = idAt(added, "$.categories[0].items[17].id");

        deleteItem(me, itemId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[0].items.length()").value(17));
        deleteItem(me, itemId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("추천 항목을 찾을 수 없습니다."));

        List<Number> ids = JsonPath.read(start(me), "$.categories[0].items[*].id");
        for (Number id : ids) {
            deleteItem(me, id.longValue()).andExpect(status().isOk());
        }
        start(me);
        mvc.perform(get("/api/recommend").session(me))
                .andExpect(jsonPath("$.ready").value(true))
                .andExpect(jsonPath("$.categories.length()").value(2))
                .andExpect(jsonPath("$.categories[0].name").value("메뉴"))
                .andExpect(jsonPath("$.categories[0].items.length()").value(0))
                .andExpect(jsonPath("$.categories[1].items.length()").value(10));
        addItem(me, categoryId, "김밥").andExpect(status().isCreated());
    }

    @Test
    void rejectsBadTitles() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-bad@example.com", "검사", "OFFICE_WORKER", "SOLO");
        long categoryId = idAt(start(me), "$.categories[0].id");
        String[][] cases = {
                { "{\"title\":\"   \"}", "추천 항목을 입력해 주세요." },
                { "{}", "추천 항목을 입력해 주세요." },
                { "{\"title\":\"" + "가".repeat(31) + "\"}", "추천 항목은 30자 이하여야 합니다." },
                { "{\"title\":\"!!!\"}", "추천 항목에는 글자나 숫자가 하나 이상 있어야 합니다." },
                { "{\"title\":\"ㅤㅤ\"}", "추천 항목에는 글자나 숫자가 하나 이상 있어야 합니다." },
        };
        for (String[] c : cases) {
            send(post("/api/recommend/categories/" + categoryId + "/items"), me, c[0])
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(c[1]));
        }
        addItem(me, categoryId, "피자" + "🍕".repeat(28)).andExpect(status().isCreated());
    }

    @Test
    void sameTitleTwiceInOneListIsRejected() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-same@example.com", "같은", "OFFICE_WORKER", "SOLO");
        String body = start(me);
        long menu = idAt(body, "$.categories[0].id");
        long todo = idAt(body, "$.categories[1].id");

        addItem(me, menu, "Pho").andExpect(status().isCreated());
        addItem(me, menu, " pho ")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 같은 항목이 있습니다."));
        addItem(me, menu, "칼국수").andExpect(status().isConflict());
        addItem(me, todo, "Pho").andExpect(status().isCreated());
    }

    @Test
    void atMostThirtyItemsPerList() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-max@example.com", "최대", "JOB_SEEKER", "SOLO");
        long categoryId = idAt(start(me), "$.categories[0].id");
        for (int i = 1; i <= 11; i++) {
            addItem(me, categoryId, "메뉴" + i).andExpect(status().isCreated());
        }
        addItem(me, categoryId, "서른한번째")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("한 목록에는 항목을 30개까지 넣을 수 있습니다."));
    }

    @Test
    void cannotTouchSomeoneElsesLists() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "rec-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "rec-other@example.com", "남", "STUDENT", "SOLO");
        String ownerBody = start(owner);
        start(other);
        long ownersCategory = idAt(ownerBody, "$.categories[0].id");
        long ownersItem = idAt(ownerBody, "$.categories[0].items[0].id");

        addItem(other, ownersCategory, "끼워 넣기")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("추천 목록을 찾을 수 없습니다."));
        deleteItem(other, ownersItem).andExpect(status().isNotFound());
        addItem(other, 99_999_999L, "없음").andExpect(status().isNotFound());
        deleteItem(other, 99_999_999L).andExpect(status().isNotFound());

        assertThat(mvc.perform(get("/api/recommend").session(owner)).andReturn().getResponse().getContentAsString())
                .isEqualTo(ownerBody);
    }

    @Test
    void requestsAtTheSameMomentKeepTheRules() throws Exception {
        long userId = userIdOf(TestAccounts.surveyed(mvc, "rec-race@example.com", "동시", "STUDENT", "SOLO"));

        List<Callable<Object>> starts = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            starts.add(() -> {
                recommendService.start(userId);
                return "ok";
            });
        }
        assertThat(Together.run(starts)).containsOnly("ok");
        assertThat(categoryRepository.findByUserIdOrderBySortOrderAsc(userId))
                .extracting(RecommendCategory::getName).containsExactly("메뉴", "공강 시간 할 일");
        assertThat(itemRepository.findByUserIdOrderByIdAsc(userId)).hasSize(27);
        assertThat(presetCopyRepository.countByUserIdAndKind(userId, PresetCopy.RECOMMEND)).isEqualTo(1);
        assertThat(presetCopyRepository.countByUserIdAndKind(userId, PresetCopy.RECOMMEND_POPULAR)).isEqualTo(1);

        long categoryId = categoryRepository.findByUserIdOrderBySortOrderAsc(userId).get(0).getId();
        assertThat(itemRepository.findByCategoryIdOrderByIdAsc(categoryId)).extracting(RecommendItem::getTitle)
                .containsExactly("김치찌개", "돈가스", "비빔밥", "짜장면", "떡볶이", "제육볶음", "햄버거", "짬뽕", "김밥", "불고기",
                        "학식 오늘의 메뉴", "제육덮밥", "마라탕", "떡볶이와 순대", "쌀국수", "편의점 도시락", "햄버거 세트");
        for (int i = 1; i <= 11; i++) {
            recommendService.addItem(userId, categoryId, "메뉴" + i);
        }
        List<Object> results = Together.run(List.of(
                () -> add(userId, categoryId, "가"),
                () -> add(userId, categoryId, "나"),
                () -> add(userId, categoryId, "다"),
                () -> add(userId, categoryId, "라")));
        assertThat(itemRepository.findByCategoryIdOrderByIdAsc(categoryId)).hasSize(30);
        assertThat(results.stream().filter("ok"::equals).count()).isEqualTo(2);
        assertThat(results.stream().filter(r -> r instanceof RuleException).count()).isEqualTo(2);

        long secondId = categoryRepository.findByUserIdOrderBySortOrderAsc(userId).get(1).getId();
        Together.run(List.of(
                () -> add(userId, secondId, "같은이름"),
                () -> add(userId, secondId, "같은이름")));
        long same = itemRepository.findByCategoryIdOrderByIdAsc(secondId).stream()
                .filter(item -> item.getTitle().equals("같은이름")).count();
        assertThat(same).isEqualTo(1);
    }

    private Object add(long userId, long categoryId, String title) {
        recommendService.addItem(userId, categoryId, title);
        return "ok";
    }

    @Test
    void needsLoginAndHeader() throws Exception {
        mvc.perform(get("/api/recommend")).andExpect(status().isUnauthorized());

        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-guard@example.com", "문지기", "STUDENT", "SOLO");
        mvc.perform(post("/api/recommend/start").session(me)).andExpect(status().isForbidden());
        mvc.perform(get("/api/recommend").session(me)).andExpect(jsonPath("$.ready").value(false));
    }


    @Test
    void retriesCreationOnce() throws Exception {
        var me = TestAccounts.surveyed(mvc, "recommend-retry@example.com", "회원", "JOB_SEEKER", "SOLO");
        long category = idAt(start(me), "$.categories[0].id");
        String path = "/api/recommend/categories/" + category + "/items";
        String body = "{\"title\":\"재시도 예시\",\"requestId\":\"retry-1\"}";
        send(post(path), me, body).andExpect(status().isCreated());
        send(post(path), me, body).andExpect(status().isOk());
        send(post(path), me, body.replace("예시", "수정")).andExpect(status().isConflict());
    }
}

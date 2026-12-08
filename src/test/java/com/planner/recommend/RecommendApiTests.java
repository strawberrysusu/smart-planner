package com.planner.recommend;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

    // 처음 쓰기(기본 목록 복사)를 하고 받은 몸통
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
                // 화면 규칙(30자, 글자나 숫자 하나 이상)에 맞고, 한 목록 안에 같은 이름이 없다
                assertThat(Letters.count(row.getTitle())).isBetween(1, RecommendItem.TITLE_MAX);
                assertThat(Letters.hasLetterOrDigit(row.getTitle())).isTrue();
                assertThat(seen.add(row.getCategory() + "/" + row.getTitle().toLowerCase())).isTrue();
            }
            assertThat(categories).hasSize(2);
            assertThat(rows).hasSize(20);
        }

        // 표에 이미 줄이 있으면 서버를 다시 켜도(시더를 다시 돌려도) 더 넣지 않는다
        long before = presetRepository.count();
        seeder.run(null);
        assertThat(presetRepository.count()).isEqualTo(before);
    }

    @Test
    void firstUseCopiesTheListsOfMySituationOnce() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-first@example.com", "추천", "SHIFT_WORKER", "SOLO");

        // 화면을 처음 열 때는 아직 받은 목록이 없다. GET 은 아무것도 바꾸지 않는다
        mvc.perform(get("/api/recommend").session(me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(false))
                .andExpect(jsonPath("$.categories.length()").value(0))
                .andExpect(jsonPath("$.itemLimit").value(30))
                .andExpect(jsonPath("$.titleMax").value(30));
        mvc.perform(get("/api/recommend").session(me)).andExpect(jsonPath("$.ready").value(false));

        String first = start(me);
        assertThat((Boolean) JsonPath.read(first, "$.ready")).isTrue();
        assertThat((Integer) JsonPath.read(first, "$.categories.length()")).isEqualTo(2);
        assertThat((String) JsonPath.read(first, "$.categories[0].name")).isEqualTo("근무 전후 식사");
        assertThat((String) JsonPath.read(first, "$.categories[0].items[0].title")).isEqualTo("나이트 전 든든한 비빔밥");
        assertThat((Integer) JsonPath.read(first, "$.categories[0].items.length()")).isEqualTo(10);
        assertThat((String) JsonPath.read(first, "$.categories[1].name")).isEqualTo("쉬는 날 할 일");

        // 한 번 더 불러도 그대로 (두 번 복사되지 않는다)
        assertThat(start(me)).isEqualTo(first);
        assertThat(mvc.perform(get("/api/recommend").session(me)).andReturn().getResponse().getContentAsString())
                .isEqualTo(first);

        // 상황이 다르면 목록도 다르다
        MockHttpSession seeker = TestAccounts.surveyed(mvc, "rec-first2@example.com", "취준", "JOB_SEEKER", "SOLO");
        String other = start(seeker);
        assertThat((String) JsonPath.read(other, "$.categories[0].name")).isEqualTo("저녁 메뉴");
        assertThat((String) JsonPath.read(other, "$.categories[1].name")).isEqualTo("오늘 할 일");
    }

    // 견본 표를 비우고 서버를 다시 켜는 사이(견본 다시 채우기)에 처음 연 사람: 복사할 것이 없으면 "받았다" 표시를 남기지 않아서,
    // 견본이 다시 채워진 뒤에 열면 받을 수 있다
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
        } finally {
            presetRepository.saveAll(copies);
        }
        String later = start(me);
        assertThat((Boolean) JsonPath.read(later, "$.ready")).isTrue();
        assertThat((String) JsonPath.read(later, "$.categories[0].name")).isEqualTo("점심 메뉴");
        assertThat((Integer) JsonPath.read(later, "$.categories[0].items.length()")).isEqualTo(10);
    }

    @Test
    void startNeedsTheSurvey() throws Exception {
        MockHttpSession me = TestAccounts.signUpAndLogin(mvc, "rec-nosurvey@example.com", "설문전");
        send(post("/api/recommend/start"), me, "")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("설문을 먼저 마쳐 주세요."));
    }

    @Test
    void addAndDeleteItems() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-crud@example.com", "고치기", "STUDENT", "SOLO");
        long categoryId = idAt(start(me), "$.categories[0].id");

        // 앞뒤 빈칸(전각 빈칸 포함)은 떼고 맨 뒤에 들어간다
        String added = addItem(me, categoryId, "　 야식 라면  ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.categories[0].items.length()").value(11))
                .andExpect(jsonPath("$.categories[0].items[10].title").value("야식 라면"))
                .andReturn().getResponse().getContentAsString();
        long itemId = idAt(added, "$.categories[0].items[10].id");

        deleteItem(me, itemId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[0].items.length()").value(10));
        // 이미 지운 항목을 또 지우면 (다른 탭에서 지운 경우) 404
        deleteItem(me, itemId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("추천 항목을 찾을 수 없습니다."));

        // 다 지워도 목록은 남고, 처음 쓰기를 다시 불러도 기본 항목이 되살아나지 않는다
        List<Number> ids = JsonPath.read(start(me), "$.categories[0].items[*].id");
        for (Number id : ids) {
            deleteItem(me, id.longValue()).andExpect(status().isOk());
        }
        start(me);
        mvc.perform(get("/api/recommend").session(me))
                .andExpect(jsonPath("$.categories.length()").value(2))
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
                // 화면에 빈칸처럼 보이는 한글 채움 문자만으로 된 이름
                { "{\"title\":\"ㅤㅤ\"}", "추천 항목에는 글자나 숫자가 하나 이상 있어야 합니다." },
        };
        for (String[] c : cases) {
            send(post("/api/recommend/categories/" + categoryId + "/items"), me, c[0])
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(c[1]));
        }
        // 글자 수는 사람이 보는 글자로 센다: 이모지가 섞인 30자는 된다
        addItem(me, categoryId, "피자" + "🍕".repeat(28)).andExpect(status().isCreated());
    }

    @Test
    void sameTitleTwiceInOneListIsRejected() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-same@example.com", "같은", "OFFICE_WORKER", "SOLO");
        String body = start(me);
        long lunch = idAt(body, "$.categories[0].id");
        long evening = idAt(body, "$.categories[1].id");

        addItem(me, lunch, "Pho").andExpect(status().isCreated());
        // 대소문자, 앞뒤 빈칸만 다른 이름도 같은 것으로 본다
        addItem(me, lunch, " pho ")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 같은 항목이 있습니다."));
        // 기본 항목과 같은 이름
        addItem(me, lunch, "칼국수").andExpect(status().isConflict());
        // 다른 목록에는 같은 이름을 넣을 수 있다
        addItem(me, evening, "Pho").andExpect(status().isCreated());
    }

    @Test
    void atMostThirtyItemsPerList() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-max@example.com", "최대", "JOB_SEEKER", "SOLO");
        long categoryId = idAt(start(me), "$.categories[0].id");
        // 기본 10개 + 20개 = 30개
        for (int i = 1; i <= 20; i++) {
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
        // 없는 번호도 같은 404
        addItem(other, 99_999_999L, "없음").andExpect(status().isNotFound());
        deleteItem(other, 99_999_999L).andExpect(status().isNotFound());

        // 주인의 목록은 그대로
        assertThat(mvc.perform(get("/api/recommend").session(owner)).andReturn().getResponse().getContentAsString())
                .isEqualTo(ownerBody);
    }

    @Test
    void requestsAtTheSameMomentKeepTheRules() throws Exception {
        long userId = userIdOf(TestAccounts.surveyed(mvc, "rec-race@example.com", "동시", "STUDENT", "SOLO"));

        // 처음 쓰기를 같은 순간에 4번 (탭 4개를 동시에 연 경우) -> 한 번만 복사된다
        List<Callable<Object>> starts = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            starts.add(() -> {
                recommendService.start(userId);
                return "ok";
            });
        }
        assertThat(Together.run(starts)).containsOnly("ok");
        assertThat(categoryRepository.findByUserIdOrderBySortOrderAsc(userId)).hasSize(2);
        assertThat(itemRepository.findByUserIdOrderByIdAsc(userId)).hasSize(20);
        assertThat(presetCopyRepository.countByUserIdAndKind(userId, PresetCopy.RECOMMEND)).isEqualTo(1);

        // 28개인 목록에 서로 다른 항목 4개를 같은 순간에 -> 30개에서 멈춘다
        long categoryId = categoryRepository.findByUserIdOrderBySortOrderAsc(userId).get(0).getId();
        for (int i = 1; i <= 18; i++) {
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

        // 같은 이름을 같은 순간에 두 번 -> 하나만 들어간다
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

}

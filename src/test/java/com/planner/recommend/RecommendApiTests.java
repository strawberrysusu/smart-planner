// ====================================================================================
// 이 파일 한눈에 보기: RecommendApiTests.java
// ====================================================================================
// [한마디로]
// 추천 화면(오늘 뭐 먹지, 오늘 할 일 같은 목록 고르기)이 약속대로 움직이는지 자동으로
// 확인하는 테스트 모음이에요. 서버 쪽의 RecommendController 와 RecommendService 에
// 가짜 손님을 보내서 응답을 살펴봐요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 모든 상황(Situation)에 기본 추천 목록(견본)이 들어 있고, 서버를 다시 켜도 또 들어가지 않아요.
// - 처음 쓸 때 내 상황에 맞는 목록을 딱 한 번만 복사해 와요. 상황이 다르면 목록도 달라요.
// - 설문을 마치지 않았으면 처음 쓰기가 막혀요. 견본이 비어 있을 때의 처리도 확인해요.
// - 항목 더하기와 지우기, 잘못된 이름 거절, 같은 이름 거절, 목록당 30개 제한
// - 남의 목록은 건드릴 수 없어요.
// - 같은 순간에 여러 요청이 와도 규칙이 지켜져요.
// - 로그인하지 않았거나 확인용 머리글이 없으면 막혀요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(가짜 요청을 보냄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [이 파일에 나오는 낯선 말]
// - MockMvc: 서버를 실제로 켜지 않고 가짜 요청을 보내 보는 도구예요.
// - `andExpect(...)`, `assertThat(...)`: "결과가 이래야 한다"고 확인하는 줄이에요. 다르면
//   테스트가 실패(빨간색)해요.
// - 견본(preset): 처음 쓰는 사람에게 복사해 주려고 미리 DB 에 넣어 둔 추천 목록이에요.
// - JSON: 데이터를 글자로 적는 양식이에요. `{"email":"a@example.com"}` 처럼 이름과 값을
//   짝지어 적어요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.recommend 폴더(패키지)에 있어요. 추천 화면의 코드와 그 테스트를 모아 둔 곳이에요.
package com.planner.recommend;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - 맨 위의 static import 들: get, post, delete 는 가짜 요청의 종류, status 와 jsonPath 는
//   응답을 확인하는 도구예요. assertThat 은 "값이 이래야 한다"고 확인하는 도구예요.
// - HEADER: 요청마다 붙여야 하는 확인용 머리글의 이름(X-Requested-With)이에요.
// - TestAccounts: 테스트용 회원을 가입, 로그인, 설문까지 만들어 주는 도우미예요.
// - Together: 여러 일을 같은 순간에 시작시켜 주는 도우미예요.
// - JsonPath: 응답 JSON 에서 "$.categories[0].name" 처럼 원하는 자리의 값을 꺼내 주는 도구예요.
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

// 클래스 위의 이름표 세 개예요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요. 끝나면 사라져요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class RecommendApiTests {

    // 아래 필드들은 스프링이 만들어 둔 것을 이 테스트에 넣어 달라는 표시(@Autowired)가 붙어 있어요.
    // mvc 는 가짜 요청을 보내는 도구예요.
    @Autowired
    private MockMvc mvc;

    // 추천 화면의 실제 규칙을 처리하는 서비스(주방)예요. 같은 순간 테스트에서는 요청을 거치지 않고
    // 이 서비스를 바로 불러요.
    @Autowired
    private RecommendService recommendService;

    // 추천 항목(예: "김밥") 줄들을 DB 에서 꺼내 보는 창고 담당이에요.
    @Autowired
    private RecommendItemRepository itemRepository;

    // 추천 목록(예: "점심 메뉴") 줄들을 DB 에서 꺼내 보는 창고 담당이에요.
    @Autowired
    private RecommendCategoryRepository categoryRepository;

    // 처음 쓰는 사람에게 복사해 주는 견본 항목을 담은 표의 창고 담당이에요.
    @Autowired
    private PresetRecommendItemRepository presetRepository;

    // 서버를 켤 때 견본 표를 채우는 일꾼이에요. 테스트에서 "다시 켠 것처럼" 돌려 보는 데 써요.
    @Autowired
    private PresetRecommendSeeder seeder;

    // "이 사람은 견본을 이미 받았다"는 표시를 담은 표의 창고 담당이에요.
    @Autowired
    private PresetCopyRepository presetCopyRepository;

    // 도우미: 로그인한 사람(session)으로 JSON 내용(body)을 담아 가짜 요청을 보내요.
    // 확인용 머리글을 붙이는 까닭: 서버의 CsrfHeaderInterceptor 가 이 머리글이 없는 바꾸는
    // 요청(POST 등)을 403 으로 막기 때문이에요. 화면(브라우저)도 같은 머리글을 붙여서 보내요.
    private ResultActions send(MockHttpServletRequestBuilder request, MockHttpSession session, String body)
            throws Exception {
        // perform 은 가짜 요청을 서버에 보내는 줄이에요. 번호표(session), 머리글, 내용을 차례로 붙여요.
        return mvc.perform(request.session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    // 도우미: 처음 쓰기(기본 목록 복사) 요청을 보내고, 200(잘 됐어요)인지 확인한 뒤
    // 돌아온 응답 JSON 글자를 그대로 돌려줘요.
    private String start(MockHttpSession session) throws Exception {
        return send(post("/api/recommend/start"), session, "")
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    // 도우미: 목록(categoryId)에 항목 하나를 더해 달라는 요청을 보내요. 결과 확인은 부른 쪽이 해요.
    private ResultActions addItem(MockHttpSession session, long categoryId, String title) throws Exception {
        return send(post("/api/recommend/categories/" + categoryId + "/items"), session,
                "{\"title\":\"" + title + "\"}");
    }

    // 도우미: 항목(itemId) 하나를 지워 달라는 요청을 보내요. 지우기는 내용이 없어서 send 를 쓰지 않아요.
    private ResultActions deleteItem(MockHttpSession session, long itemId) throws Exception {
        return mvc.perform(delete("/api/recommend/items/" + itemId).session(session).header(HEADER, "fetch"));
    }

    // 도우미: 응답 JSON(body)의 path 자리에 있는 번호를 꺼내요. 예: "$.categories[0].id" 는
    // 첫 번째 목록의 번호예요.
    private long idAt(String body, String path) {
        return ((Number) JsonPath.read(body, path)).longValue();
    }

    // 도우미: 이 로그인 번호표의 주인이 누구인지(회원 번호)를 서버에 물어서 알아내요.
    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    // ------------------------------------------------------------------------------
    // 테스트: 모든 상황에 자기 견본 목록이 있고, 서버를 다시 켜도 더 들어가지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 상황(Situation)마다 목록 2개, 항목 20개의 견본이 들어 있어요. 항목 이름은
    //   30자 이하이고 글자나 숫자가 있으며, 한 목록 안에서 겹치지 않아요. 표에 줄이 이미 있으면
    //   PresetRecommendSeeder 가 다시 돌아도 더 넣지 않아요.
    // [왜 이 테스트가 있나요] 견본에 빈 이름이나 겹치는 이름이 섞이면, 처음 쓰는 사람이 복사할 때
    //   이상한 목록을 받거나 복사가 깨져요. 서버를 켤 때마다 견본이 불어나는 실수도 여기서 잡아요.
    @Test
    void everySituationHasItsOwnPresetLists() {
        // 1단계. (문법) for 는 상황 값을 하나씩 꺼내 같은 확인을 되풀이해요. values() 는 모든 값의 목록이에요.
        for (Situation situation : Situation.values()) {
            // 이 상황의 견본 줄들을 순서대로 DB 에서 꺼내요.
            List<PresetRecommendItem> rows = presetRepository.findBySituationOrderBySortOrderAsc(situation.name());
            // categories 는 만난 목록 이름을, seen 은 "목록/항목 이름" 짝을 모아 두는 바구니예요.
            Set<String> categories = new HashSet<>();
            Set<String> seen = new HashSet<>();
            for (PresetRecommendItem row : rows) {
                categories.add(row.getCategory());
                // 화면 규칙(30자, 글자나 숫자 하나 이상)에 맞고, 한 목록 안에 같은 이름이 없다
                // Letters.count 는 사람이 보는 글자 수예요. isBetween 은 1 이상 30 이하인지 봐요.
                assertThat(Letters.count(row.getTitle())).isBetween(1, RecommendItem.TITLE_MAX);
                assertThat(Letters.hasLetterOrDigit(row.getTitle())).isTrue();
                // (문법) Set.add 는 새로 넣으면 true, 이미 있으면 false 를 돌려줘요. 겹치면 실패해요.
                assertThat(seen.add(row.getCategory() + "/" + row.getTitle().toLowerCase())).isTrue();
            }
            // 2단계. 목록은 2개, 항목은 모두 20개여야 해요.
            assertThat(categories).hasSize(2);
            assertThat(rows).hasSize(20);
        }

        // 표에 이미 줄이 있으면 서버를 다시 켜도(시더를 다시 돌려도) 더 넣지 않는다
        // 3단계. 지금 줄 수를 적어 두고, 서버가 켜질 때 도는 seeder 를 한 번 더 돌려서 같은지 봐요.
        long before = presetRepository.count();
        seeder.run(null);
        assertThat(presetRepository.count()).isEqualTo(before);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 처음 쓰면 내 상황의 목록을 딱 한 번만 복사해 온다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 처음 열 때(GET)는 아직 받은 목록이 없고(ready=false) 아무것도 바뀌지 않아요.
    //   처음 쓰기(POST /api/recommend/start)를 하면 내 상황의 견본이 복사돼요. 또 불러도 두 번
    //   복사되지 않고, 상황이 다르면 받는 목록도 달라요.
    // [왜 이 테스트가 있나요] 불러올 때마다 복사되면 목록이 두 배로 불어나요. 상황과 상관없이
    //   같은 목록을 주는 실수도 놓치지 않게 해요.
    // [따라가 보기] 1) 교대 근무자로 가입과 설문  2) GET 으로 빈 상태 확인  3) start 로 복사
    //   4) start 와 GET 을 또 불러도 내용이 같음  5) 취준생은 다른 목록을 받음
    @Test
    void firstUseCopiesTheListsOfMySituationOnce() throws Exception {
        // 준비. 교대 근무자(SHIFT_WORKER)로 회원을 만들고 설문까지 마친 로그인 번호표예요.
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-first@example.com", "추천", "SHIFT_WORKER", "SOLO");

        // 화면을 처음 열 때는 아직 받은 목록이 없다. GET 은 아무것도 바꾸지 않는다
        // jsonPath("$.ready") 는 응답 JSON 의 ready 칸을 가리켜요. .value(false) 는 그 값이 false 여야 한다는 뜻이에요.
        // itemLimit 과 titleMax 는 화면에 알려 주는 규칙(목록당 30개, 이름 30자)이에요.
        mvc.perform(get("/api/recommend").session(me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ready").value(false))
                // 규칙 숫자도 응답에 실려 와요. 화면은 이 숫자로 "30개까지"를 안내해요.
                .andExpect(jsonPath("$.categories.length()").value(0))
                .andExpect(jsonPath("$.itemLimit").value(30))
                .andExpect(jsonPath("$.titleMax").value(30));
        // 한 번 더 불러도 여전히 ready=false 예요. GET 이 복사를 해 버리지 않았다는 증거예요.
        mvc.perform(get("/api/recommend").session(me)).andExpect(jsonPath("$.ready").value(false));

        // 처음 쓰기를 하면 복사가 되고, 받은 JSON 의 칸마다 예상한 값과 같은지 봐요.
        String first = start(me);
        assertThat((Boolean) JsonPath.read(first, "$.ready")).isTrue();
        assertMenu(first, "쉬는 날 할 일", "나이트 전 든든한 비빔밥", "퇴근 후 따뜻한 야채죽", "계란말이 김밥",
                "닭가슴살 샐러드", "고구마와 우유", "바나나와 그릭요거트", "소고기 미역국 정식", "따뜻한 우동 한 그릇",
                "두부조림 도시락", "오트밀 한 그릇");
        assertThat((Integer) JsonPath.read(first, "$.categories[1].items.length()")).isEqualTo(10);

        // 한 번 더 불러도 그대로 (두 번 복사되지 않는다)
        // 두 번째 start 의 응답과, 그냥 GET 으로 본 목록이 첫 응답과 글자까지 같아야 해요.
        assertThat(start(me)).isEqualTo(first);
        assertThat(mvc.perform(get("/api/recommend").session(me)).andReturn().getResponse().getContentAsString())
                .isEqualTo(first);

        // 상황이 다르면 목록도 다르다
        // 취업 준비생(JOB_SEEKER)은 저녁 음식과 "오늘 할 일" 목록을 받아요.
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

    // ------------------------------------------------------------------------------
    // 테스트: 복사할 견본이 없으면 "받았다" 표시를 남기지 않고, 나중에 다시 받을 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 견본 표를 비우고 서버를 다시 켜는 사이(견본이 다시 채워지기 전)에 처음 연
    //   사람은 복사할 것이 없어요. 이때는 "받았다" 표시를 남기지 않아서, 견본이 다시 채워진 뒤에
    //   열면 그제서야 받을 수 있어요.
    // [왜 이 테스트가 있나요] 빈 표인데도 표시를 남기면, 그 사람은 영영 빈 목록만 보게 돼요.
    // [따라가 보기] 1) 견본을 복사해 두고 표를 비움  2) start 를 불러도 ready=false, 표시 없음
    //   3) 견본을 되돌림  4) start 를 다시 부르면 복사가 됨
    @Test
    void nothingToCopyLeavesNoMarkSoALaterVisitStillGetsThePresets() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-empty@example.com", "빈견본", "OFFICE_WORKER", "SOLO");
        long userId = userIdOf(me);
        // 직장인 견본 줄들을 꺼내서, 나중에 되돌릴 복사본(copies)을 따로 만들어 둬요.
        List<PresetRecommendItem> rows = presetRepository.findBySituationOrderBySortOrderAsc("OFFICE_WORKER");
        List<PresetRecommendItem> copies = new ArrayList<>();
        for (PresetRecommendItem row : rows) {
            copies.add(new PresetRecommendItem(row.getSituation(), row.getCategory(), row.getTitle(), row.getSortOrder()));
        }
        // 견본 표에서 직장인 줄들을 지워 "비어 있는 상태"를 만들어요.
        presetRepository.deleteAll(rows);
        // (문법) try ~ finally 는 중간에 테스트가 실패해도 finally 안의 줄이 꼭 실행돼요.
        // 다른 테스트가 쓸 견본을 지운 채로 두지 않으려고 꼭 되돌려요.
        try {
            String empty = start(me);
            // 복사할 것이 없으니 ready=false, 목록 0개, 그리고 "받았다" 표시도 0개여야 해요.
            assertThat((Boolean) JsonPath.read(empty, "$.ready")).isFalse();
            assertThat((Integer) JsonPath.read(empty, "$.categories.length()")).isZero();
            // 복사할 것이 없었으니 "받았다" 표시도 남지 않아야 해요.
            assertThat(presetCopyRepository.countByUserIdAndKind(userId, PresetCopy.RECOMMEND)).isZero();
            assertThat(presetCopyRepository.countByUserIdAndKind(userId, PresetCopy.RECOMMEND_POPULAR)).isZero();
        } finally {
            presetRepository.saveAll(copies);
        }
        // 견본이 돌아온 뒤에 다시 열면 이번에는 복사가 돼요.
        String later = start(me);
        assertThat((Boolean) JsonPath.read(later, "$.ready")).isTrue();
        assertMenu(later, "퇴근 후 할 일", "김치찌개 백반", "순두부찌개", "칼국수", "쌀국수", "초밥", "샐러드 도시락", "부대찌개");
        assertThat((Integer) JsonPath.read(later, "$.categories[1].items.length()")).isEqualTo(10);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 설문을 마치지 않았으면 처음 쓰기가 400 으로 막힌다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 상황을 아직 고르지 않은 사람이 start 를 부르면 400(보낸 내용이 잘못됐어요)과
    //   "설문을 먼저 마쳐 주세요." 가 돌아와요.
    // [왜 이 테스트가 있나요] 상황을 모르면 어느 견본을 줄지 정할 수 없어요. 이 검사가 없으면
    //   서버 안에서 고장(500)이 날 수 있어요.
    @Test
    void startNeedsTheSurvey() throws Exception {
        // 가입과 로그인만 하고 설문은 하지 않은 사람이에요.
        MockHttpSession me = TestAccounts.signUpAndLogin(mvc, "rec-nosurvey@example.com", "설문전");
        send(post("/api/recommend/start"), me, "")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("설문을 먼저 마쳐 주세요."));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 항목을 더하고 지울 수 있고, 지운 항목은 되살아나지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 더한 항목은 앞뒤 빈칸을 떼고 맨 뒤에 들어가요(201, 새로 만들었어요). 지우면
    //   200 이고, 이미 지운 항목을 또 지우면 404(그런 것이 없어요)예요. 목록을 다 비워도 목록은
    //   남고, 처음 쓰기를 다시 불러도 기본 항목이 되살아나지 않아요.
    // [왜 이 테스트가 있나요] 지웠는데 처음 쓰기 때마다 기본 항목이 다시 생기면 사람이 만든
    //   목록을 믿고 쓸 수 없어요. 다른 탭에서 먼저 지운 경우의 응답도 확인해 둬요.
    @Test
    void addAndDeleteItems() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-crud@example.com", "고치기", "STUDENT", "SOLO");
        // 첫 번째 목록의 번호를 꺼내 둬요. 항목을 더할 때 "어느 목록에"를 알려야 해서예요.
        long categoryId = idAt(start(me), "$.categories[0].id");

        // 앞뒤 빈칸(전각 빈칸 포함)은 떼고 맨 뒤에 들어간다
        // 기본 17개 뒤에 들어가니 18개가 되고, 새 항목은 17번 칸(0부터 세요)에 있어요.
        String added = addItem(me, categoryId, "　 야식 라면  ")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.categories[0].items.length()").value(18))
                // 새 항목의 이름은 앞뒤 빈칸이 떼어진 "야식 라면" 이에요.
                .andExpect(jsonPath("$.categories[0].items[17].title").value("야식 라면"))
                .andReturn().getResponse().getContentAsString();
        long itemId = idAt(added, "$.categories[0].items[17].id");

        // 방금 더한 항목을 지우면 다시 17개예요.
        deleteItem(me, itemId)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[0].items.length()").value(17));
        // 이미 지운 항목을 또 지우면 (다른 탭에서 지운 경우) 404
        deleteItem(me, itemId)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("추천 항목을 찾을 수 없습니다."));

        // 다 지워도 목록은 남고, 처음 쓰기를 다시 불러도 기본 항목이 되살아나지 않는다
        // 첫 목록의 항목 번호를 모두 꺼내서(`[*]` 는 "전부"), 하나씩 지워요.
        List<Number> ids = JsonPath.read(start(me), "$.categories[0].items[*].id");
        for (Number id : ids) {
            deleteItem(me, id.longValue()).andExpect(status().isOk());
        }
        // start 를 다시 불러도 이미 "받았다" 표시가 있어서 복사가 일어나지 않아요.
        start(me);
        mvc.perform(get("/api/recommend").session(me))
                .andExpect(jsonPath("$.ready").value(true))
                .andExpect(jsonPath("$.categories.length()").value(2))
                .andExpect(jsonPath("$.categories[0].name").value("메뉴"))
                .andExpect(jsonPath("$.categories[0].items.length()").value(0))
                .andExpect(jsonPath("$.categories[1].items.length()").value(10));
        // 비워진 목록에도 새 항목을 더할 수 있어요.
        addItem(me, categoryId, "김밥").andExpect(status().isCreated());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 잘못된 이름은 400 과 알맞은 문장으로 거절한다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 빈칸뿐인 이름, 이름이 아예 없는 요청, 30자를 넘는 이름, 글자나 숫자가 하나도
    //   없는 이름은 400 과 각각 정해진 문장으로 거절해요. 글자 수는 사람이 보는 글자로 세서,
    //   이모지가 섞인 30자는 통과해요.
    // [왜 이 테스트가 있나요] 눈에 안 보이는 글자(한글 채움 문자)로 빈 이름을 만들거나, 이모지를
    //   두 글자로 세어 억울하게 거절하는 실수를 막아요.
    @Test
    void rejectsBadTitles() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-bad@example.com", "검사", "OFFICE_WORKER", "SOLO");
        long categoryId = idAt(start(me), "$.categories[0].id");
        // 시험할 요청 내용(첫 칸)과, 돌아와야 하는 문장(둘째 칸)을 짝지어 표로 만들어 둬요.
        String[][] cases = {
                { "{\"title\":\"   \"}", "추천 항목을 입력해 주세요." },
                { "{}", "추천 항목을 입력해 주세요." },
                { "{\"title\":\"" + "가".repeat(31) + "\"}", "추천 항목은 30자 이하여야 합니다." },
                { "{\"title\":\"!!!\"}", "추천 항목에는 글자나 숫자가 하나 이상 있어야 합니다." },
                // 화면에 빈칸처럼 보이는 한글 채움 문자만으로 된 이름
                { "{\"title\":\"ㅤㅤ\"}", "추천 항목에는 글자나 숫자가 하나 이상 있어야 합니다." },
        };
        // 표의 줄마다 요청을 보내서 400 과 정해진 문장이 오는지 확인해요.
        for (String[] c : cases) {
            send(post("/api/recommend/categories/" + categoryId + "/items"), me, c[0])
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(c[1]));
        }
        // 글자 수는 사람이 보는 글자로 센다: 이모지가 섞인 30자는 된다
        // "피자" 2글자 + 이모지 28개 = 30글자라서 통과해요.
        addItem(me, categoryId, "피자" + "🍕".repeat(28)).andExpect(status().isCreated());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 한 목록 안에서는 같은 이름을 두 번 넣을 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 같은 목록에 같은 이름을 또 넣으면 409(이미 있는 것과 부딪혀요)와
    //   "이미 같은 항목이 있습니다." 가 돌아와요. 영어 대소문자나 앞뒤 빈칸만 달라도 같은 이름으로
    //   봐요. 기본 항목과 같은 이름도 안 돼요. 다른 목록에는 같은 이름을 넣을 수 있어요.
    // [왜 이 테스트가 있나요] 겹침 검사가 빠지면 같은 항목이 여러 줄 쌓여서 룰렛에서 그 항목만
    //   자주 나와요. 목록마다 따로 센다는 것도 함께 확인해요.
    @Test
    void sameTitleTwiceInOneListIsRejected() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-same@example.com", "같은", "OFFICE_WORKER", "SOLO");
        String body = start(me);
        long menu = idAt(body, "$.categories[0].id");
        long todo = idAt(body, "$.categories[1].id");

        addItem(me, menu, "Pho").andExpect(status().isCreated());
        // 대소문자, 앞뒤 빈칸만 다른 이름도 같은 것으로 본다
        addItem(me, menu, " pho ")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이미 같은 항목이 있습니다."));
        // 기본 항목과 같은 이름
        addItem(me, menu, "칼국수").andExpect(status().isConflict());
        // 다른 목록에는 같은 이름을 넣을 수 있다
        addItem(me, todo, "Pho").andExpect(status().isCreated());
    }

    // ------------------------------------------------------------------------------
    // 테스트: 한 목록에는 항목을 30개까지만 넣을 수 있다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 기본 19개에 11개를 더해 30개가 되면, 31번째는 409 와
    //   "한 목록에는 항목을 30개까지 넣을 수 있습니다." 로 거절해요.
    // [왜 이 테스트가 있나요] 제한이 없으면 목록이 끝없이 길어져서 화면과 서버가 느려져요.
    //   경계(30번째는 되고 31번째는 안 됨)가 정확한지 확인해요.
    @Test
    void atMostThirtyItemsPerList() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-max@example.com", "최대", "JOB_SEEKER", "SOLO");
        long categoryId = idAt(start(me), "$.categories[0].id");
        // 기본 19개 + 11개 = 30개
        // 서로 다른 이름("메뉴1" ~ "메뉴11")을 11번 더해요. 모두 201 이어야 해요.
        for (int i = 1; i <= 11; i++) {
            addItem(me, categoryId, "메뉴" + i).andExpect(status().isCreated());
        }
        // 31번째 항목은 거절돼요. 서버가 항목 수가 30개 이상인지 먼저 보기 때문이에요.
        addItem(me, categoryId, "서른한번째")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("한 목록에는 항목을 30개까지 넣을 수 있습니다."));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 남의 목록과 항목은 건드릴 수 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 다른 사람의 목록에 항목을 더하거나 다른 사람의 항목을 지우려 하면 404 가
    //   돌아오고, 주인의 목록은 그대로예요. 없는 번호도 같은 404 라서, 번호가 남의 것인지 아예
    //   없는 것인지 겉으로는 구별되지 않아요.
    // [왜 이 테스트가 있나요] 번호만 바꿔 보내면 남의 목록을 고칠 수 있는 구멍을 막아요.
    //   서버는 "내 것만" 찾기 때문에, 남의 번호는 없는 번호와 똑같이 취급돼요.
    @Test
    void cannotTouchSomeoneElsesLists() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "rec-owner@example.com", "주인", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "rec-other@example.com", "남", "STUDENT", "SOLO");
        // 두 사람 모두 처음 쓰기를 해서 각자의 목록을 가져요. 주인 쪽 번호를 적어 둬요.
        String ownerBody = start(owner);
        start(other);
        long ownersCategory = idAt(ownerBody, "$.categories[0].id");
        long ownersItem = idAt(ownerBody, "$.categories[0].items[0].id");

        // 남(other)이 주인의 목록 번호와 항목 번호를 대고 요청을 보내 봐요. 둘 다 404 여야 해요.
        addItem(other, ownersCategory, "끼워 넣기")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("추천 목록을 찾을 수 없습니다."));
        deleteItem(other, ownersItem).andExpect(status().isNotFound());
        // 없는 번호도 같은 404
        addItem(other, 99_999_999L, "없음").andExpect(status().isNotFound());
        deleteItem(other, 99_999_999L).andExpect(status().isNotFound());

        // 주인의 목록은 그대로
        // 주인이 지금 목록을 다시 불러 보면, 처음에 받은 것과 글자까지 같아야 해요.
        assertThat(mvc.perform(get("/api/recommend").session(owner)).andReturn().getResponse().getContentAsString())
                .isEqualTo(ownerBody);
    }

    // ------------------------------------------------------------------------------
    // 테스트: 같은 순간에 여러 요청이 와도 규칙이 깨지지 않는다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 처음 쓰기를 같은 순간에 4번 불러도 한 번만 복사돼요. 28개인 목록에 서로 다른
    //   항목 4개를 같은 순간에 더하면 30개에서 멈추고 2개만 들어가요(나머지는 RuleException).
    //   같은 이름을 같은 순간에 두 번 더하면 하나만 들어가요.
    // [왜 이 테스트가 있나요] 탭을 여러 개 열었거나 버튼을 빠르게 두 번 누르면 요청이 겹쳐요.
    //   서비스가 회원 한 줄을 잠그고 일하는지(lockUser)를 이 테스트가 지켜 줘요.
    //   잠금이 빠지면 30개 제한이 깨지거나 같은 이름이 둘 생겨요.
    @Test
    void requestsAtTheSameMomentKeepTheRules() throws Exception {
        long userId = userIdOf(TestAccounts.surveyed(mvc, "rec-race@example.com", "동시", "STUDENT", "SOLO"));

        // 처음 쓰기를 같은 순간에 4번 (탭 4개를 동시에 연 경우) -> 한 번만 복사된다
        // (문법) Callable 은 "해야 할 일 하나"를 담은 상자예요. () -> { ... } 는 이름 없이 짧게 쓴 메서드(람다)예요.
        List<Callable<Object>> starts = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            starts.add(() -> {
                // 서비스를 직접 불러요. 같은 순간에 4번 불리니 잠금이 없으면 4번 복사돼요.
                recommendService.start(userId);
                return "ok";
            });
        }
        // Together.run 은 상자 4개를 같은 순간에 시작시키고, 결과를 모아 줘요. 모두 "ok" 여야 해요.
        assertThat(Together.run(starts)).containsOnly("ok");
        assertThat(categoryRepository.findByUserIdOrderBySortOrderAsc(userId))
                .extracting(RecommendCategory::getName).containsExactly("메뉴", "공강 시간 할 일");
        assertThat(itemRepository.findByUserIdOrderByIdAsc(userId)).hasSize(27);
        assertThat(presetCopyRepository.countByUserIdAndKind(userId, PresetCopy.RECOMMEND)).isEqualTo(1);
        assertThat(presetCopyRepository.countByUserIdAndKind(userId, PresetCopy.RECOMMEND_POPULAR)).isEqualTo(1);

        // 28개인 목록에 서로 다른 항목 4개를 같은 순간에 -> 30개에서 멈춘다
        // 기본 17개에 11개를 하나씩 더해 28개를 만들어요.
        long categoryId = categoryRepository.findByUserIdOrderBySortOrderAsc(userId).get(0).getId();
        assertThat(itemRepository.findByCategoryIdOrderByIdAsc(categoryId)).extracting(RecommendItem::getTitle)
                .containsExactly("김치찌개", "돈가스", "비빔밥", "짜장면", "떡볶이", "제육볶음", "햄버거", "짬뽕", "김밥", "불고기",
                        "학식 오늘의 메뉴", "제육덮밥", "마라탕", "떡볶이와 순대", "쌀국수", "편의점 도시락", "햄버거 세트");
        for (int i = 1; i <= 11; i++) {
            recommendService.addItem(userId, categoryId, "메뉴" + i);
        }
        // "가", "나", "다", "라"를 같은 순간에 더해요. 실패한 일은 던져진 예외가 결과로 돌아와요.
        List<Object> results = Together.run(List.of(
                () -> add(userId, categoryId, "가"),
                () -> add(userId, categoryId, "나"),
                () -> add(userId, categoryId, "다"),
                () -> add(userId, categoryId, "라")));
        // 30개에서 멈추고, 성공 2개 + 거절(RuleException) 2개여야 해요.
        assertThat(itemRepository.findByCategoryIdOrderByIdAsc(categoryId)).hasSize(30);
        assertThat(results.stream().filter("ok"::equals).count()).isEqualTo(2);
        assertThat(results.stream().filter(r -> r instanceof RuleException).count()).isEqualTo(2);

        // 같은 이름을 같은 순간에 두 번 -> 하나만 들어간다
        // 둘째 목록에 "같은이름"을 두 번 같은 순간에 더한 뒤, 실제로 몇 줄 생겼는지 세요.
        long secondId = categoryRepository.findByUserIdOrderBySortOrderAsc(userId).get(1).getId();
        Together.run(List.of(
                () -> add(userId, secondId, "같은이름"),
        // 둘 중 하나만 들어갔는지 "같은이름" 줄을 세어 봐요.
                () -> add(userId, secondId, "같은이름")));
        long same = itemRepository.findByCategoryIdOrderByIdAsc(secondId).stream()
                .filter(item -> item.getTitle().equals("같은이름")).count();
        assertThat(same).isEqualTo(1);
    }

    // 도우미: 서비스에 항목 하나를 더해 달라고 하고, 성공하면 "ok" 를 돌려줘요. 위의 같은 순간
    // 테스트에서 일 하나로 쓰려고 만들었어요. 규칙에 걸리면 RuleException 이 그대로 던져져요.
    private Object add(long userId, long categoryId, String title) {
        recommendService.addItem(userId, categoryId, title);
        return "ok";
    }

    // ------------------------------------------------------------------------------
    // 테스트: 로그인하지 않으면 401, 확인용 머리글이 없으면 403 으로 막힌다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 로그인 없이 추천 목록을 부르면 401(로그인이 필요해요)이에요. 로그인했어도
    //   바꾸는 요청(POST)에 확인용 머리글이 없으면 403(허용되지 않는 요청이에요)이에요.
    //   머리글이 필요 없는 GET 은 로그인만 했으면 통과해요.
    // [왜 이 테스트가 있나요] 문지기(인터셉터)들이 추천 주소에도 제대로 서 있는지 확인해요.
    //   없으면 로그인 안 한 사람이나 다른 사이트가 보낸 요청이 목록을 바꿀 수 있어요.
    @Test
    void needsLoginAndHeader() throws Exception {
        // 번호표(세션) 없이 부르니 401 이에요.
        mvc.perform(get("/api/recommend")).andExpect(status().isUnauthorized());

        MockHttpSession me = TestAccounts.surveyed(mvc, "rec-guard@example.com", "문지기", "STUDENT", "SOLO");
        // 로그인은 했지만 .header(HEADER, ...) 를 붙이지 않은 POST 라서 403 이에요.
        mvc.perform(post("/api/recommend/start").session(me)).andExpect(status().isForbidden());
        // GET 은 머리글이 없어도 되고, 위의 막힌 POST 는 복사를 하지 않았으니 ready 는 false 예요.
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

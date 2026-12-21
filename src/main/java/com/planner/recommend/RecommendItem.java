// ====================================================================================
// 이 파일 한눈에 보기: RecommendItem.java
// ====================================================================================
// [한마디로]
// 한 회원의 추천 목록에 든 항목 하나를 담는 카드예요. (recommend_items 표의 한 줄)
// 예: "저녁 메뉴" 목록에 든 "김치볶음밥". 식당으로 치면 "내 단골 메뉴 수첩"의 한 줄이에요.
//
// [왜 필요한가요]
// 기본 항목(PresetRecommendItem)은 모두에게 똑같은 원본이에요. 사람마다 항목을 더하고 지울 수
// 있으려면 사람마다 자기 몫의 사본이 따로 있어야 해요. 그 사본의 한 줄이 이 카드예요.
// 이 파일이 없으면 내가 더한 항목을 기억해 둘 곳이 없어요.
//
// [사이트에서 언제 실행되나요]
// - 추천 화면을 처음 열면 내 상황의 기본 항목이 이 표로 복사돼 들어와요.
// - 추천 화면에서 항목을 더하면 줄이 하나 늘고, 지우면 줄이 하나 사라져요.
//
// [앞뒤로 이어지는 파일]
// RecommendService 가 만들고 지움 → 이 파일(표의 한 줄) ← RecommendItemRepository 가 읽고 씀
//
// [이 파일에 나오는 낯선 말]
// - 엔티티(Entity): 장부(DB)의 한 줄을 자바로 옮겨 적은 카드예요.
// - 외래 키: 다른 표의 줄을 가리키는 번호예요. 여기서는 categoryId 가 목록을 가리켜요.
// - 색인(index): 책 뒤의 찾아보기처럼, 특정 칸으로 빨리 찾게 해 주는 장치예요.
// - UniqueConstraint: "이 칸들의 조합은 겹칠 수 없다"는 DB 의 규칙이에요.
// - static final: 한 번 정하면 바꿀 수 없는, 모두가 함께 쓰는 값(상수)이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.recommend 폴더(패키지)에 있어요.
// 추천 화면에 필요한 파일을 모아 둔 곳이에요.
package com.planner.recommend;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// 모두 자바 객체를 DB 표와 이어 주는 이름표들이에요.
// - Entity, Table: 이 클래스가 DB 표와 이어진다는 표시와, 표 이름을 정하는 표시
// - Id, GeneratedValue, GenerationType: 기본 키 표시와 번호 붙이는 방식
// - Column: 열의 조건을 적는 표시
// - Index, UniqueConstraint: 색인을 거는 표시와 "겹칠 수 없음" 규칙을 거는 표시
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 한 회원의 추천 목록에 든 항목 하나 (recommend_items 표의 한 줄).
// 예: "저녁 메뉴" 목록의 "김치볶음밥".
// 처음에는 내 상황의 기본 항목(preset_recommend_items)이 복사되어 들어오고,
// 추천 화면에서 더하거나 지울 수 있어요.
//
// 한 목록 안에 같은 이름이 두 개 생기지 않게 DB 가 막아요.
// (MySQL 에서는 대소문자도 같은 것으로 봐요.)
// 회원 번호로 빨리 찾도록 색인도 걸었어요.
//
// @Entity: 스프링이 이 클래스를 DB 표의 한 줄로 다루게 하는 이름표예요.
// @Table 안의 내용은 세 가지예요.
// - name: 이어질 표의 이름 (recommend_items)
// - uniqueConstraints: category_id 와 title 의 짝이 겹치는 줄은 넣을 수 없다는 규칙이에요.
//   "저녁 메뉴" 목록에 "김치볶음밥"이 이미 있으면 같은 것을 또 넣지 못해요.
// - indexes: user_id 칸에 색인을 걸어요. 한 회원의 항목을 찾을 때 표 전체를 훑지 않아도 돼요.
@Entity
@Table(name = "recommend_items",
        uniqueConstraints = @UniqueConstraint(columnNames = { "category_id", "title" }),
        indexes = @Index(name = "idx_recommend_items_user", columnList = "user_id"))
public class RecommendItem {

    // 한 목록에 넣을 수 있는 항목 수예요. 서비스가 항목을 더할 때 이 수를 넘는지 확인해요.
    public static final int MAX_PER_CATEGORY = 30;

    // 항목 이름 최대 글자 수예요. 사람이 보는 글자로 세요. (Letters 참고)
    // 검사는 컨트롤러가 해요.
    public static final int TITLE_MAX = 30;

    // 줄마다 붙는 번호예요. 번호는 DB 가 알아서 붙여요(IDENTITY).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 몇 번 회원의 항목인지
    @Column(nullable = false)
    private Long userId;

    // 어느 목록(recommend_categories 의 번호)에 들었는지
    @Column(nullable = false)
    private Long categoryId;

    // 항목 이름. 글자 수 검사(30자)는 컨트롤러가 하고, 칸은 넉넉히 둬요(60).
    @Column(nullable = false, length = 60)
    private String title;

    // 비어 있는 생성자예요. 스프링(JPA)이 DB 에서 줄을 읽어 와서 객체로 만들 때 써요.
    protected RecommendItem() {
    }

    // 새 항목 카드를 만들 때 쓰는 생성자예요. RecommendService 가 불러요.
    // 받은 회원 번호, 목록 번호, 이름을 위의 칸에 넣어요. id 는 저장할 때 DB 가 붙여요.
    public RecommendItem(Long userId, Long categoryId, String title) {
        this.userId = userId;
        this.categoryId = categoryId;
        this.title = title;
    }

    // 아래 getXxx 메서드들은 private 칸의 값을 밖에서 읽을 수 있게 돌려줘요.
    public Long getId() {
        return id;
    }

    // 주인 회원 번호를 돌려줘요.
    public Long getUserId() {
        return userId;
    }

    public Long getCategoryId() {
        return categoryId;
    }

    // 항목 이름을 돌려줘요.
    public String getTitle() {
        return title;
    }

}

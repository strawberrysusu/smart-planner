// ====================================================================================
// 이 파일 한눈에 보기: PresetRecommendItem.java
// ====================================================================================
// [한마디로]
// "처음 가입한 사람에게 기본으로 보여 줄 추천 항목" 하나를 담는 카드예요.
// 식당으로 치면, 새 손님에게 처음 내드리는 "기본 메뉴판"의 한 줄이에요.
// 예: 상황 SHIFT_WORKER(교대 근무), 목록 "근무 전후 식사", 항목 "따뜻한 우동 한 그릇".
//
// [왜 필요한가요]
// 추천 화면을 처음 연 사람에게 빈 화면을 보여 주면 막막해요. 그래서 상황(학생, 직장인...)마다
// 미리 준비해 둔 목록이 있고, 그것을 담아 두는 곳이 이 카드예요.
// 이 카드가 없으면 처음 연 사람은 항목을 하나씩 직접 다 적어야 해요.
//
// [사이트에서 언제 실행되나요]
// 추천 화면을 처음 열 때 RecommendService 의 start 메서드가 이 표를 읽어요.
// 내 상황의 줄들을 "내 추천 목록"(recommend_categories, recommend_items 표)으로 복사해 줘요.
// 이 표에 줄을 채워 넣는 일은 PresetRecommendSeeder 가 서버가 켜질 때 해요.
//
// [앞뒤로 이어지는 파일]
// PresetRecommendSeeder 가 만들어서 저장 → 이 파일(표의 한 줄) → PresetRecommendItemRepository 가
// 읽어서 RecommendService 에 넘겨줘요.
//
// [이 파일에 나오는 낯선 말]
// - 엔티티(Entity): 장부(DB)의 한 줄을 자바로 옮겨 적은 카드예요.
// - @Entity: "이 클래스는 DB 표와 이어진다"는 이름표예요. 객체 하나가 표의 한 줄이에요.
// - @Id, @GeneratedValue: 기본 키라는 표시와, 번호를 DB 가 알아서 붙인다는 표시예요.
// - @Column: 열의 조건을 적는 표시예요. nullable = false 는 "비워 둘 수 없음"이에요.
// - 기본 키(id): 줄마다 하나씩 붙는, 서로 겹치지 않는 번호예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.recommend 폴더(패키지)에 있어요.
// 추천 화면에 필요한 파일(목록, 항목, 기본 항목, 컨트롤러, 서비스)을 모아 둔 곳이에요.
package com.planner.recommend;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// 모두 jakarta.persistence 에서 왔고, 자바 객체를 DB 표와 이어 주는 이름표들이에요.
// - Entity, Table: 이 클래스가 DB 표와 이어진다는 표시와, 표 이름을 정하는 표시
// - Id, GeneratedValue, GenerationType: 기본 키 표시와 번호 붙이는 방식
// - Column: 열의 조건을 적는 표시
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// 상황마다 처음에 주는 추천 항목 하나 (preset_recommend_items 표의 한 줄).
// 예: 상황 SHIFT_WORKER(교대 근무), 목록 "근무 전후 식사", 항목 "따뜻한 우동 한 그릇".
// 추천 화면을 처음 열면 이 표에서 내 상황의 줄들을 읽어
// "내 추천 목록"(recommend_categories, recommend_items)으로 복사해요.
//
// @Entity: 스프링이 이 표시를 보면 이 클래스를 DB 표의 한 줄로 다뤄요.
// 이 이름표를 떼면 DB 에 저장하고 꺼내는 일을 할 수 없어요.
// @Table(name = ...): 이어질 표의 이름이에요. 여기서는 preset_recommend_items 표예요.
@Entity
@Table(name = "preset_recommend_items")
public class PresetRecommendItem {

    // 줄마다 붙는 번호예요. 서로 겹치지 않아요.
    // IDENTITY 는 "번호는 DB 가 1, 2, 3... 순서로 알아서 붙여 달라"는 뜻이에요.
    // 그래서 우리가 번호를 직접 정하지 않아요.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 어느 상황의 항목인지 (Situation 의 영어 이름). 예: "STUDENT", "OFFICE_WORKER"
    // length = 30 은 최대 30글자까지라는 뜻이에요.
    @Column(nullable = false, length = 30)
    private String situation;

    // 어느 목록에 드는지. 화면 위쪽의 목록 고르기에 보이는 이름이에요.
    // 예: "저녁 메뉴", "오늘 할 일"
    @Column(nullable = false, length = 40)
    private String category;

    // 항목 이름. 룰렛을 돌리면 이 글자가 나오고, "오늘 일정에 넣기"를 하면 일정 제목이 돼요.
    @Column(nullable = false, length = 60)
    private String title;

    // 보여 줄 순서. 작은 숫자가 앞이에요.
    // 목록의 순서도 이 순서를 따라요. (그 목록의 첫 항목이 앞에 있는 목록이 앞에 와요.)
    @Column(nullable = false)
    private int sortOrder;

    // 비어 있는 생성자예요. 스프링(JPA)이 DB 에서 줄을 읽어 와서 객체로 만들 때 써요.
    // protected 라서 우리 코드가 직접 부르지 못하게 막아 둬요.
    protected PresetRecommendItem() {
    }

    // 우리 코드(PresetRecommendSeeder)가 새 카드를 만들 때 쓰는 생성자예요.
    // 받은 네 값을 위의 칸에 그대로 넣어요. id 는 저장할 때 DB 가 붙여요.
    public PresetRecommendItem(String situation, String category, String title, int sortOrder) {
        this.situation = situation;
        this.category = category;
        this.title = title;
        this.sortOrder = sortOrder;
    }

    // 아래 getXxx 메서드들은 칸에 든 값을 밖에서 읽을 수 있게 돌려줘요.
    // 칸이 private 라서 이렇게 열어 둔 창구로만 읽을 수 있어요.
    public Long getId() {
        return id;
    }

    // 어느 상황의 항목인지 돌려줘요.
    public String getSituation() {
        return situation;
    }

    public String getCategory() {
        return category;
    }

    // 항목 이름을 돌려줘요.
    public String getTitle() {
        return title;
    }

    public int getSortOrder() {
        return sortOrder;
    }

}

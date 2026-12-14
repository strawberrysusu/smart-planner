// ====================================================================================
// 이 파일 한눈에 보기: PresetLabel.java
// ====================================================================================
// [한마디로]
// "이 상황이면 처음에 이런 라벨을 줄게요"라는 기본 라벨 하나를 담는 카드예요.
// 식당으로 치면 메뉴판에 미리 적어 둔 기본 세트 한 줄이에요. 장부(DB)의 preset_labels 표
// 한 줄을 자바로 옮겨 적은 카드(엔티티)예요.
//
// [왜 필요한가요]
// 새 회원이 설문에서 상황(대학생, 직장인 등)을 고르면, 빈 달력 대신 그 상황에 맞는 라벨을
// 바로 받아요. 그 "처음 주는 라벨"이 어디에 적혀 있느냐 하면 이 카드의 표예요.
// 이 카드가 없으면 모든 회원이 라벨을 하나도 없이 시작해서 직접 다 만들어야 해요.
//
// [사이트에서 언제 실행되나요]
// - 설문 화면: 상황마다 기본 라벨을 미리 보여 줘요.
// - 설문 저장: 고른 상황의 기본 라벨이 "내 라벨"(Label)로 복사돼요.
// - 서버가 켜질 때: 표가 비어 있으면 PresetLabelSeeder 가 기본 라벨을 채워 넣어요.
//
// [앞뒤로 이어지는 파일]
// PresetLabelSeeder 가 만들어 넣고, PresetLabelRepository 가 꺼내요.
// SurveyService, SettingsService 가 읽어서 Label 로 복사해요. → 이 파일 → preset_labels 표
//
// [이 파일에 나오는 낯선 말]
// - 엔티티(Entity): 장부의 한 줄을 자바로 옮겨 적은 카드예요. 객체 하나가 표의 한 줄이에요.
// - 기본 키(id): 줄마다 하나씩 붙는, 서로 겹치지 않는 번호예요.
// - 필드: 객체가 가진 칸(데이터)이에요.
// - 생성자: 객체를 만들 때 한 번 실행되는 코드예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/label 폴더(패키지)에 있어요. 라벨에 관한 코드를 모아 둔 곳이에요.
package com.planner.label;

// [가져오기(import)]
// 이 카드를 DB 표와 이어 주는 이름표들이에요. (Entity, Table, Id, GeneratedValue, Column)
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// 상황마다 처음에 주는 기본 라벨 (preset_labels 표의 한 줄).
// 예: 상황이 SHIFT_WORKER(교대 근무)인 줄들 = 데이, 이브닝, 나이트, 오프, 휴가, 교육
// 설문을 마치면 이 표에서 내 상황의 줄들을 읽어 "내 라벨"(labels 표)로 복사한다
//
// @Entity: "이 클래스는 DB 표와 이어진다"는 이름표예요. 객체 하나가 표의 한 줄이에요.
// @Table(name = "preset_labels"): 이어질 표의 이름이 preset_labels 라는 뜻이에요.
@Entity
@Table(name = "preset_labels")
public class PresetLabel {

    // @Id: 줄마다 붙는 번호(기본 키)라는 표시예요.
    // @GeneratedValue: 번호를 DB 가 저장할 때 알아서 붙인다는 표시예요.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 어느 상황의 라벨인지 (Situation 의 영어 이름)
    // 예: "STUDENT"(대학생). @Column(nullable = false) 는 비워 둘 수 없다는 뜻이고,
    // length = 30 은 DB 에 최대 30글자까지 넣을 수 있다는 뜻이에요.
    @Column(nullable = false, length = 30)
    private String situation;

    // 라벨 이름. 달력 칸에 보이는 글자
    @Column(nullable = false, length = 20)
    private String name;

    // 색 이름 (blue, purple, green, orange, teal, yellow, gray). 실제 색은 화면 코드가 정한다
    @Column(nullable = false, length = 20)
    private String color;

    // 보여 줄 순서. 작은 숫자가 앞
    @Column(nullable = false)
    private int sortOrder;

    // 스프링(JPA)이 DB 에서 줄을 읽어 카드를 만들 때 쓰는, 아무것도 안 받는 생성자예요.
    // protected 라서 우리 코드에서는 부르지 않아요.
    protected PresetLabel() {
    }

    // 기본 라벨 카드를 만드는 생성자예요. PresetLabelSeeder 가 서버를 켤 때 불러요.
    // 받은 네 값을 위의 칸에 하나씩 넣어요. (문법) this.name 은 "이 객체의 name 칸"이에요.
    public PresetLabel(String situation, String name, String color, int sortOrder) {
        this.situation = situation;
        this.name = name;
        this.color = color;
        this.sortOrder = sortOrder;
    }

    // 아래 get 메서드들은 칸의 값을 꺼내 주기만 해요. 칸이 private 이라 밖에서 바로 못 보기 때문이에요.
    public Long getId() {
        return id;
    }

    // 어느 상황의 라벨인지 꺼내요.
    public String getSituation() {
        return situation;
    }

    // 라벨 이름을 꺼내요.
    public String getName() {
        return name;
    }

    // 색 이름을 꺼내요.
    public String getColor() {
        return color;
    }

    // 순서 번호를 꺼내요.
    public int getSortOrder() {
        return sortOrder;
    }

}

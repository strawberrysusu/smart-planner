// ====================================================================================
// 이 파일 한눈에 보기: Label.java
// ====================================================================================
// [한마디로]
// 한 회원이 가진 라벨 하나를 담는 카드예요. 라벨은 달력의 날짜 칸에 붙이는 "데이", "수업" 같은
// 색깔 이름표예요. 식당으로 치면 창고 장부(DB)의 한 줄을 자바로 옮겨 적은 카드(엔티티)예요.
//
// [왜 필요한가요]
// 이 카드가 없으면 자바 코드가 labels 표의 줄을 읽거나 적을 방법이 없어요.
// 라벨 개수 제한(20개), 이름 길이 제한(10자), 고를 수 있는 색 목록도 여기 모여 있어서
// 컨트롤러와 서비스가 같은 기준을 써요.
//
// [사이트에서 언제 실행되나요]
// - 설문을 마칠 때: 내 상황의 기본 라벨(PresetLabel)이 이 카드로 복사돼요 (SurveyService).
// - 설정의 "라벨 관리"에서 만들기, 고치기, 순서 바꾸기, 지우기를 할 때 (LabelService).
// - 달력에서 날짜에 라벨을 붙일 때 내 라벨 목록을 읽어요.
//
// [앞뒤로 이어지는 파일]
// LabelRepository 가 이 카드를 꺼내고 저장해요. → 이 파일 → labels 표
// PresetLabel 은 이 카드의 "처음 주는 기본 버전"이에요.
//
// [이 파일에 나오는 낯선 말]
// - 엔티티(Entity): 장부의 한 줄을 자바로 옮겨 적은 카드예요. 객체 하나가 표의 한 줄이에요.
// - JPA(하이버네이트): 자바 객체와 DB 표를 이어 주는 도구예요. SQL 을 직접 쓰지 않아도 돼요.
// - 기본 키(id): 줄마다 하나씩 붙는, 서로 겹치지 않는 번호예요.
// - 필드: 객체가 가진 칸(데이터)이에요.
// - 생성자: 객체를 만들 때 한 번 실행되는 코드예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/label 폴더(패키지)에 있어요. 라벨에 관한 코드를 모아 둔 곳이에요.
package com.planner.label;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - List: 목록이라는 약속 (자바 기본 도구)
// - jakarta.persistence 아래의 것들: 이 카드를 DB 표와 이어 주는 이름표들이에요.
//   (Entity, Table, Id, GeneratedValue, Column, UniqueConstraint)
import java.util.List;

import com.planner.spoon.SpoonPolicy;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 한 회원이 가진 라벨 (labels 표의 한 줄). 날짜 칸에 채우는 "데이", "수업" 같은 것.
// 설문을 마치면 내 상황의 기본 라벨(preset_labels)이 여기로 복사되고, 설정에서 고치거나 새로 만들 수 있다.
// 한 사람의 라벨 중에 같은 이름이 두 개 생기지 않게 DB가 막는다 (MySQL 에서는 대소문자도 같은 것으로 본다)
//
// @Entity: "이 클래스는 DB 표와 이어진다"는 이름표예요. 이 클래스로 만든 객체 하나가 표의 한 줄이에요.
// @Table(name = "labels", ...): 이어질 표의 이름이 labels 라는 뜻이에요.
// uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "name" }) 는
// "user_id 와 name 을 합친 값은 겹칠 수 없다"는 약속이에요. 같은 회원이 같은 이름의 라벨을
// 두 개 만들려고 하면 DB 가 막아요. 컨트롤러가 이 막힘을 받아서 409 로 답해요.
// (문법) { "user_id", "name" } 은 글자 두 개를 담은 목록이에요.
@Entity
@Table(name = "labels", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "name" }))
public class Label {

    // 고를 수 있는 색 이름. 실제 색은 화면의 labelColors.ts 가 정하므로 두 곳을 같이 고쳐야 한다
    // (문법) public static final 은 "어디서나 쓸 수 있고, 객체 없이도 쓰고, 값을 바꿀 수 없다"예요.
    // List.of(...) 는 괄호 안의 글자들로 목록을 만드는 자바 기본 도구예요.
    // 컨트롤러가 화면이 보낸 색이 이 목록에 있는지 확인할 때 써요.
    public static final List<String> COLORS = List.of("blue", "purple", "green", "orange", "teal", "yellow", "gray");

    // 한 사람이 가질 수 있는 라벨 수
    public static final int MAX_PER_USER = 20;

    // 라벨 이름 최대 글자 수. 달력 칸이 좁아서 짧게 둔다
    public static final int NAME_MAX = 10;

    // @Id: 이 칸이 줄마다 붙는 번호(기본 키)라는 표시예요.
    // @GeneratedValue(strategy = GenerationType.IDENTITY): 번호는 우리가 정하지 않고 DB 가
    // 줄을 저장할 때 1, 2, 3 ... 순서로 알아서 붙인다는 표시예요. 그래서 새 카드의 id 는 처음에 null 이에요.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 이 라벨이 몇 번 회원의 것인지
    // @Column(nullable = false): 이 열은 비워 둘 수 없어요. 라벨은 반드시 주인이 있어야 해요.
    @Column(nullable = false)
    private Long userId;

    // 라벨 이름 (예: "수업"). DB 에는 최대 20글자까지 들어가요. 화면과 서버의 제한(NAME_MAX)은 10자예요.
    @Column(nullable = false, length = 20)
    private String name;

    // 색 이름 (blue, purple ...). 실제 색은 화면 코드가 정한다
    @Column(nullable = false, length = 20)
    private String color;

    // 보여 줄 순서. 작은 숫자가 앞
    @Column(nullable = false)
    private int sortOrder;

    // 사용자가 고친 보상 스푼. 비어 있으면(null) 이름에 맞는 기본값을 쓴다 (spoon/SpoonPolicy)
    private Integer spoonReward;

    // 아무것도 안 받는 생성자예요. 스프링(JPA)이 DB 에서 줄을 읽어 카드를 만들 때 쓰는 것이라
    // protected(같은 폴더와 물려받은 클래스에서만 쓸 수 있음)로 막아 두었어요. 우리 코드는 아래 것을 써요.
    protected Label() {
    }

    // 새 라벨 카드를 만드는 생성자예요. LabelService 의 create 나 SurveyService 가 불러요.
    // 받은 네 값을 위의 칸에 하나씩 넣어요. id 는 저장할 때 DB 가 붙여 줘요.
    // (문법) this.name 은 "이 객체의 name 칸", 오른쪽의 name 은 "방금 받은 값"이에요.
    public Label(Long userId, String name, String color, int sortOrder) {
        this.userId = userId;
        this.name = name;
        this.color = color;
        this.sortOrder = sortOrder;
    }

    // 아래 get 으로 시작하는 메서드 다섯 개는 칸의 값을 꺼내 주는 일만 해요.
    // 칸이 private 이라 밖에서 바로 볼 수 없어서, 이렇게 꺼내 주는 메서드를 따로 둬요.
    public Long getId() {
        return id;
    }

    // 이 라벨의 주인 회원 번호를 꺼내요.
    public Long getUserId() {
        return userId;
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

    // 이 라벨의 일정을 완료하면 받을 스푼
    public int getSpoonReward() {
        return SpoonPolicy.ruleOf(name).rewardOf(spoonReward);
    }

    // 보상 스푼을 바꾼다. 범위 검사는 LabelService 가 먼저 한다
    public void changeSpoonReward(int spoonReward) {
        this.spoonReward = spoonReward;
    }

    // 이름과 색을 바꾼다 (설정)
    // LabelService 의 update 가 불러요. 받은 이름과 색을 이 카드의 칸에 넣어요.
    // 카드가 DB 에서 읽어 온 것이라, 서비스가 저장하면 labels 표의 그 줄도 바뀌어요.
    public void change(String name, String color) {
        this.name = name;
        this.color = color;
    }

    // 순서를 바꾼다 (설정)
    // LabelService 의 reorder 가 라벨마다 1, 2, 3 ... 순서 번호를 새로 넣을 때 불러요.
    public void changeSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

}

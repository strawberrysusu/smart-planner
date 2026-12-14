// ====================================================================================
// 이 파일 한눈에 보기: PresetCopy.java
// ====================================================================================
// [한마디로]
// "이 회원은 OO 기본 목록을 이미 받았다"는 도장을 DB 에 남기는 카드예요.
// 식당으로 치면, 첫 방문 손님에게 기본 세트를 한 번 내드리고 장부에 "세트 드림"이라고 적어 두는 것과 같아요.
//
// [왜 필요한가요]
// 추천 목록과 면접 질문은 화면을 처음 열 때 내 상황에 맞는 기본 목록을 한 번 복사해 줘요.
// 이 도장이 없으면 화면을 열 때마다 복사하게 돼요. 그러면 손님이 기본 항목을 다 지워도 다시 살아나요.
//
// [사이트에서 언제 실행되나요]
// 추천 화면이나 면접 연습 화면을 처음 열 때 기본 목록을 복사하고 이 도장을 한 줄 찍어요.
// (RecommendService, InterviewService 가 찍어요.)
//
// [앞뒤로 이어지는 파일]
// RecommendService, InterviewService → PresetCopyRepository → 이 카드(DB 의 preset_copies 표)
//
// [이 파일에 나오는 낯선 말]
// - 엔티티(@Entity): "이 클래스는 DB 표와 이어진다"는 이름표예요. 객체 하나가 표의 한 줄이에요.
// - 기본 키(id): 줄마다 하나씩 붙는, 서로 겹치지 않는 번호예요.
// - @Column: 열의 조건을 적는 표시예요. nullable = false 는 "비워 둘 수 없음"이에요.
// - 표(table): DB 안의 엑셀 시트 한 장 같은 거예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.common 폴더(패키지)에 있어요. 여러 기능이 같이 쓰는 도구를 모아 둔 곳이에요.
package com.planner.common;

// [가져오기(import)]
// - LocalDateTime: 날짜와 시각을 함께 담는 자바 기본 도구
// - jakarta.persistence 아래의 것들: 이 카드를 DB 표와 이어 주는 이름표들(@Entity, @Table, @Id 등)
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// "이 회원은 OO 기본 목록을 이미 받았다"는 표시 (preset_copies 표의 한 줄).
// 추천 목록과 면접 질문은 그 화면을 처음 열 때 내 상황의 기본 목록을 한 번 복사해 준다.
// 이 표시가 있으면 다시 복사하지 않는다. 그래서 받은 항목을 다 지워도 기본 항목이 저절로 되살아나지 않는다.
// 같은 회원, 같은 종류의 줄은 하나만 있을 수 있다 (DB가 막는다)
//
// @Entity: 이 카드 한 장이 preset_copies 표의 한 줄이라는 이름표예요.
// @Table(...): 표 이름을 정하고, user_id 와 kind 가 둘 다 같은 줄은 두 개 만들 수 없다고 DB 에 알려요.
// (그래서 같은 회원에게 같은 종류의 도장이 두 번 찍히지 않아요.)
@Entity
@Table(name = "preset_copies", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "kind" }))
public class PresetCopy {

    // 종류: 추천 목록
    // (문법) static final 은 "객체 없이 쓸 수 있고 값을 바꿀 수 없는 상수"예요. PresetCopy.RECOMMEND 로 써요.
    public static final String RECOMMEND = "RECOMMEND";
    public static final String RECOMMEND_POPULAR = "RECOMMEND_POPULAR";

    // 종류: 면접 질문
    public static final String INTERVIEW = "INTERVIEW";

    // 줄마다 붙는 번호예요. @GeneratedValue 는 번호를 DB 가 알아서 붙인다는 뜻이에요.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 몇 번 회원의 표시인지
    @Column(nullable = false)
    private Long userId;

    // 무엇을 받았는지 (상황별 추천, 인기 메뉴, 면접 질문)
    @Column(nullable = false, length = 20)
    private String kind;

    // 복사한 시각 (한국 시간)
    @Column(nullable = false)
    private LocalDateTime copiedAt;

    // 비어 있는 생성자예요. DB 에서 줄을 꺼내 카드로 만들 때 하이버네이트(JPA)가 이것을 써요.
    // protected 라서 우리 코드는 부를 수 없어요.
    protected PresetCopy() {
    }

    // 새 도장을 찍을 때 쓰는 생성자예요. 받은 세 값을 각 칸에 넣어요.
    // id 는 넣지 않아요. 저장할 때 DB 가 붙여 줘요.
    public PresetCopy(Long userId, String kind, LocalDateTime copiedAt) {
        this.userId = userId;
        this.kind = kind;
        this.copiedAt = copiedAt;
    }

    // 아래 네 개는 칸의 값을 꺼내 보는 메서드예요. 값을 바꾸는 메서드는 없어서 한 번 찍힌 도장은 그대로예요.
    public Long getId() {
        return id;
    }

    // 몇 번 회원의 도장인지 돌려줘요.
    public Long getUserId() {
        return userId;
    }

    // 어떤 종류인지 돌려줘요.
    public String getKind() {
        return kind;
    }

    // 복사한 시각을 돌려줘요.
    public LocalDateTime getCopiedAt() {
        return copiedAt;
    }

}

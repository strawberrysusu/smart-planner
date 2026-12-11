// ====================================================================================
// 이 파일 한눈에 보기: PresetInterviewQuestion.java
// ====================================================================================
// [한마디로]
// "상황마다 처음에 드리는 기본 면접 질문 한 개"를 담는 카드예요.
// 식당으로 치면, 첫 방문 손님에게 내드리는 기본 세트 메뉴판의 한 줄이에요.
//
// [왜 필요한가요]
// 면접 연습 화면을 처음 연 사람에게 빈 화면만 보여 주면 무엇을 연습할지 막막해요.
// 그래서 상황별(취업 준비, 직장인 등) 질문을 미리 DB 에 넣어 두고, 처음 한 번 "내 질문"으로 복사해 줘요.
//
// [사이트에서 언제 실행되나요]
// 면접 연습 화면을 처음 열면 InterviewService 의 start 메서드가 이 카드들을 읽어 가요.
// 카드를 채워 넣는 일은 서버가 켜질 때 PresetInterviewSeeder 가 해요.
//
// [앞뒤로 이어지는 파일]
// PresetInterviewSeeder(채움) → 이 카드(DB 의 preset_interview_questions 표)
// → PresetInterviewQuestionRepository 가 꺼내 옴 → InterviewService 가 InterviewQuestion 으로 복사
//
// [이 파일에 나오는 낯선 말]
// - 엔티티(@Entity): "이 클래스는 DB 표와 이어진다"는 이름표예요. 객체 하나가 표의 한 줄이에요.
// - 기본 키(id): 줄마다 하나씩 붙는, 서로 겹치지 않는 번호예요.
// - @Column: 열의 조건을 적는 표시예요. nullable = false 는 "비워 둘 수 없음"이에요.
// - 표(table): DB 안의 엑셀 시트 한 장 같은 거예요.
// - 생성자: 객체를 만들 때 한 번 실행되는 코드예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.interview 폴더(패키지)에 있어요. 면접 연습에 쓰는 코드를 모아 둔 곳이에요.
package com.planner.interview;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Entity, Table, Id, Column: DB 표와 이어 주는 이름표들(@Entity, @Table, @Id, @Column)
// - GeneratedValue, GenerationType: 번호(id)를 DB 가 알아서 붙이게 하는 표시(@GeneratedValue)와 그 방식
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// 상황마다 처음에 주는 면접 질문 하나 (preset_interview_questions 표의 한 줄).
// 예: 상황 JOB_SEEKER(취업 준비 중), 질문 "1분 동안 자기소개를 해 주세요."
// 면접 연습 화면을 처음 열면 이 표에서 내 상황의 줄들을 읽어 "내 질문"(interview_questions)으로 복사한다
//
// @Entity: 이 클래스의 객체 하나가 DB 표의 한 줄이 된다는 이름표예요.
// @Table(name = ...): 이어질 표의 이름이에요. 이 이름이 DB 에 실제로 만들어지는 표 이름이에요.
@Entity
@Table(name = "preset_interview_questions")
public class PresetInterviewQuestion {

    // @Id: 이 칸이 줄마다 붙는 번호(기본 키)라는 표시예요.
    // @GeneratedValue(IDENTITY): 번호를 우리가 정하지 않고 DB 가 1, 2, 3 ... 으로 알아서 붙여요.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 어느 상황의 질문인지 (Situation 의 영어 이름)
    // 예: "SHIFT_WORKER"(교대 근무), "STUDENT"(대학생), "OFFICE_WORKER"(직장인), "JOB_SEEKER"(취업 준비 중)
    // length = 30 은 최대 30글자까지 담는다는 뜻이에요.
    @Column(nullable = false, length = 30)
    private String situation;

    // 질문 글
    // 비워 둘 수 없고(nullable = false) 최대 200글자예요.
    @Column(nullable = false, length = 200)
    private String question;

    // 보여 줄 순서. 작은 숫자가 앞
    // 예: 1 이면 목록의 맨 앞 질문이에요.
    @Column(nullable = false)
    private int sortOrder;

    // JPA(자바 객체와 DB 표를 이어 주는 도구)가 DB 에서 줄을 읽어 객체로 만들 때 쓰는 빈 생성자예요.
    // protected 라서 우리 코드는 부를 수 없고, JPA 만 불러요.
    protected PresetInterviewQuestion() {
    }

    // 새 기본 질문 카드를 만들 때 쓰는 생성자예요. PresetInterviewSeeder 가 질문마다 하나씩 불러요.
    // 받은 값 세 개를 위의 칸에 그대로 넣어요. id 는 저장할 때 DB 가 붙여 줘요.
    public PresetInterviewQuestion(String situation, String question, int sortOrder) {
        this.situation = situation;
        this.question = question;
        this.sortOrder = sortOrder;
    }

    // 아래 get 으로 시작하는 메서드들은 칸의 값을 밖에서 읽게 해 줘요.
    // 칸이 private 이라 이 메서드를 거쳐야만 읽을 수 있어요.
    public Long getId() {
        return id;
    }

    public String getSituation() {
        return situation;
    }

    // InterviewService 의 start 가 이 값을 읽어서 "내 질문"으로 복사해요.
    public String getQuestion() {
        return question;
    }

    public int getSortOrder() {
        return sortOrder;
    }

}

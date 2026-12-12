// ====================================================================================
// 이 파일 한눈에 보기: InterviewQuestion.java
// ====================================================================================
// [한마디로]
// 면접 질문 하나와 그 질문에 내가 적은 답, 연습한 기록을 담는 카드예요.
// 엔티티(Entity)는 DB 장부의 한 줄을 자바로 옮겨 적은 카드예요. 이 카드 한 장이 장부의 한 줄이에요.
//
// [왜 필요한가요]
// 이 카드가 없으면 서버가 면접 질문과 답을 DB 에 적어 둘 수 없어요. 서버를 껐다 켜면 다 사라져요.
//
// [사이트에서 언제 실행되나요]
// 면접 연습 화면에서 질문을 보거나 더하거나, 답을 저장하거나, 연습을 마칠 때마다
// InterviewService 가 이 카드를 만들고 고쳐요.
//
// [앞뒤로 이어지는 파일]
// InterviewService → InterviewQuestionRepository(창고 담당) → 이 파일 ↔ DB 의 interview_questions 표
// InterviewController 는 이 파일의 글자 수 제한(QUESTION_MAX, ANSWER_MAX)을 가져다 써요.
//
// [이 파일에 나오는 낯선 말]
// - 엔티티(@Entity): "이 클래스는 DB 표와 이어진다"는 이름표예요. 객체 하나가 표의 한 줄이에요.
// - 표(table): DB 안의 엑셀 시트 한 장 같은 거예요.
// - 기본 키(@Id): 줄마다 하나씩 붙는, 서로 겹치지 않는 번호예요.
// - @Column: 열의 조건을 적는 표시예요. nullable = false 는 "비워 둘 수 없음"이에요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - static final: 객체를 만들지 않고도 쓸 수 있고, 값을 바꿀 수 없다는 표시예요.
// ====================================================================================

// 이 파일은 com.planner.interview 폴더(패키지)에 있어요. 면접 연습에 관한 코드를 모아 둔 곳이에요.
package com.planner.interview;

// [가져오기(import)]
// - LocalDate: "2026-12-09" 처럼 날짜만 담는 자바 기본 도구
// - jakarta.persistence 아래 것들: 이 클래스를 DB 표와 이어 주는 이름표(@Entity, @Table, @Id 등)
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 한 회원의 면접 질문 하나와 그 답, 연습 기록 (interview_questions 표의 한 줄).
// 처음에는 내 상황의 기본 질문(preset_interview_questions)이 복사되어 들어오고, 면접 연습 화면에서 더하거나 지울 수 있다.
// 한 사람의 질문 중에 같은 글이 두 개 생기지 않게 DB가 막는다 (MySQL 에서는 대소문자도 같은 것으로 본다)
//
// @Entity: 이 클래스가 DB 표와 이어진다는 이름표예요. 스프링(JPA)이 이 클래스를 보고 표를 다뤄요.
// @Table: 이어질 표의 이름이 interview_questions 라는 뜻이에요.
//   uniqueConstraints 는 "user_id 와 question 두 칸의 짝이 같은 줄은 둘 이상 못 만든다"는 약속이에요.
//   같은 사람이 같은 질문을 두 번 넣으면 DB 가 거절해요.
@Entity
@Table(name = "interview_questions", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "question" }))
public class InterviewQuestion {

    // 한 사람이 가질 수 있는 질문 수
    // (문법) public static final int 는 어디서나 쓸 수 있고 바뀌지 않는 정수예요.
    public static final int MAX_PER_USER = 50;

    // 질문 최대 글자 수 (사람이 보는 글자로 센다. Letters 참고)
    public static final int QUESTION_MAX = 100;

    // 답 최대 글자 수
    public static final int ANSWER_MAX = 2000;

    // 이 질문의 번호예요. 줄마다 하나씩 겹치지 않게 붙어요.
    // @Id 는 "이 칸이 기본 키"라는 표시, @GeneratedValue 는 "번호는 DB 가 알아서 붙인다"는 표시예요.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 몇 번 회원의 질문인지
    @Column(nullable = false)
    private Long userId;

    // 질문 글. 글자 수 검사(100자)는 컨트롤러가 하고, 칸은 넉넉히 둔다
    @Column(nullable = false, length = 200)
    private String question;

    // 내가 적어 둔 답. 아직 안 적었으면 비어 있다(null). 글자 수 검사(2000자)는 컨트롤러가 하고, 칸은 넉넉히 둔다
    @Column(length = 4000)
    private String answer;

    // 답을 몇 번 저장했는지 (처음 0). 화면은 답을 받을 때 이 번호도 같이 받아 두었다가, 저장할 때 다시 보낸다.
    // 그사이 다른 탭에서 답을 저장해서 번호가 달라졌으면 서버가 409 로 거절한다 (새 답을 모르고 덮어쓰지 않게)
    @Column(nullable = false)
    private int answerRevision;

    // 시간을 재며 연습한 횟수. 연습을 마칠 때마다 1 늘어요
    @Column(nullable = false)
    private int practiceCount;

    // 마지막으로 연습한 날 (한국 날짜). 아직 연습 안 했으면 비어 있다(null)
    private LocalDate lastPracticedOn;

    // 아무것도 안 받는 생성자예요. 스프링(JPA)이 DB 에서 줄을 읽어 카드를 만들 때 써요.
    // protected 라서 우리 코드가 실수로 빈 카드를 만들지 못해요.
    protected InterviewQuestion() {
    }

    // 새 질문 카드를 만들 때 쓰는 생성자예요. 누구의 질문인지와 질문 글을 받아요.
    // 답과 판 번호와 연습 횟수는 비어 있는 채(0 또는 null)로 시작해요.
    public InterviewQuestion(Long userId, String question) {
        this.userId = userId;
        this.question = question;
    }

    // 아래 get 으로 시작하는 메서드들은 카드의 칸 값을 밖에서 읽게 해 주는 창이에요(값만 돌려줘요).
    // (문법) return 은 "이 값을 돌려주고 메서드를 끝낸다"예요.
    // 질문 번호
    public Long getId() {
        return id;
    }

    // 이 질문의 주인 회원 번호
    public Long getUserId() {
        return userId;
    }

    // 질문 글
    public String getQuestion() {
        return question;
    }

    // 답 (안 적었으면 빈 글자)
    public String getAnswer() {
        return answer == null ? "" : answer;
    }

    // 답을 저장한 횟수 (판 번호)
    public int getAnswerRevision() {
        return answerRevision;
    }

    // 연습한 횟수
    public int getPracticeCount() {
        return practiceCount;
    }

    // 마지막으로 연습한 날 (연습한 적이 없으면 null)
    public LocalDate getLastPracticedOn() {
        return lastPracticedOn;
    }

    // 답을 저장한다. 저장할 때마다 번호가 1 늘어난다
    // (문법) answerRevision++ 는 값을 1 늘리라는 뜻이에요.
    public void saveAnswer(String answer) {
        this.answer = answer;
        this.answerRevision++;
    }

    // 연습을 한 번 했다고 적는다
    public void practiced(LocalDate today) {
        this.practiceCount++;
        this.lastPracticedOn = today;
    }

}

package com.planner.interview;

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
@Entity
@Table(name = "interview_questions", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "question" }))
public class InterviewQuestion {

    // 한 사람이 가질 수 있는 질문 수
    public static final int MAX_PER_USER = 50;

    // 질문 최대 글자 수 (사람이 보는 글자로 센다. Letters 참고)
    public static final int QUESTION_MAX = 100;

    // 답 최대 글자 수
    public static final int ANSWER_MAX = 2000;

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

    // 시간을 재며 연습한 횟수
    @Column(nullable = false)
    private int practiceCount;

    // 마지막으로 연습한 날 (한국 날짜). 아직 연습 안 했으면 비어 있다(null)
    private LocalDate lastPracticedOn;

    protected InterviewQuestion() {
    }

    public InterviewQuestion(Long userId, String question) {
        this.userId = userId;
        this.question = question;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getQuestion() {
        return question;
    }

    // 답 (안 적었으면 빈 글자)
    public String getAnswer() {
        return answer == null ? "" : answer;
    }

    public int getAnswerRevision() {
        return answerRevision;
    }

    public int getPracticeCount() {
        return practiceCount;
    }

    public LocalDate getLastPracticedOn() {
        return lastPracticedOn;
    }

    // 답을 저장한다. 저장할 때마다 번호가 1 늘어난다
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

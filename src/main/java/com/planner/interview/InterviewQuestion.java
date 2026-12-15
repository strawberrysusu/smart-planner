package com.planner.interview;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "interview_questions", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "question" }))
public class InterviewQuestion {

    public static final int MAX_PER_USER = 50;

    public static final int QUESTION_MAX = 100;

    public static final int ANSWER_MAX = 2000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 200)
    private String question;

    @Column(length = 4000)
    private String answer;

    @Column(nullable = false)
    private int answerRevision;

    @Column(nullable = false)
    private int practiceCount;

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

    public void saveAnswer(String answer) {
        this.answer = answer;
        this.answerRevision++;
    }

    public void practiced(LocalDate today) {
        this.practiceCount++;
        this.lastPracticedOn = today;
    }

}

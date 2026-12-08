package com.planner.interview;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// 상황마다 처음에 주는 면접 질문 하나 (preset_interview_questions 표의 한 줄).
// 예: 상황 JOB_SEEKER(취업 준비 중), 질문 "1분 동안 자기소개를 해 주세요."
// 면접 연습 화면을 처음 열면 이 표에서 내 상황의 줄들을 읽어 "내 질문"(interview_questions)으로 복사한다
@Entity
@Table(name = "preset_interview_questions")
public class PresetInterviewQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 어느 상황의 질문인지 (Situation 의 영어 이름)
    @Column(nullable = false, length = 30)
    private String situation;

    // 질문 글
    @Column(nullable = false, length = 200)
    private String question;

    // 보여 줄 순서. 작은 숫자가 앞
    @Column(nullable = false)
    private int sortOrder;

    protected PresetInterviewQuestion() {
    }

    public PresetInterviewQuestion(String situation, String question, int sortOrder) {
        this.situation = situation;
        this.question = question;
        this.sortOrder = sortOrder;
    }

    public Long getId() {
        return id;
    }

    public String getSituation() {
        return situation;
    }

    public String getQuestion() {
        return question;
    }

    public int getSortOrder() {
        return sortOrder;
    }

}

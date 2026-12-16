package com.planner.interview;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "preset_interview_questions")
public class PresetInterviewQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 30)
    private String situation;

    @Column(nullable = false, length = 200)
    private String question;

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

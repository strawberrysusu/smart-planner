package com.planner.task;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 할 일 목록 하나 (task_lists 표의 한 줄). 예: "내 업무", "프로덕트 팀".
// 화면이 예전부터 쓰던 글자 번호(list-focus 같은 것)를 client_key 에 그대로 담아서,
// 브라우저에 저장돼 있던 할 일을 서버로 옮길 때 번호를 다시 맞출 필요가 없다.
@Entity
@Table(name = "task_lists", indexes = @Index(name = "idx_task_lists_user", columnList = "user_id, id"),
        uniqueConstraints = @UniqueConstraint(name = "uk_task_lists_user_key", columnNames = { "user_id", "client_key" }))
public class TaskList {

    // 목록 번호(화면이 쓰는 글자)의 최대 길이. 화면은 list-1699999999999 처럼 만든다
    public static final int KEY_MAX = 64;
    // 목록 이름의 최대 글자 수
    public static final int TITLE_MAX = 50;
    // 한 회원이 만들 수 있는 목록 수 (끝없이 늘려 DB 를 채우는 일을 막는다)
    public static final int MAX_PER_USER = 50;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 몇 번 회원의 목록인지
    @Column(name = "user_id", nullable = false)
    private Long userId;

    // 화면이 쓰는 목록 번호. 같은 회원 안에서만 겹치지 않으면 된다
    @Column(name = "client_key", nullable = false, length = KEY_MAX)
    private String clientKey;

    @Column(nullable = false, length = TITLE_MAX)
    private String title;

    // primary, secondary, tertiary 중 하나
    @Column(nullable = false, length = 20)
    private String color;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    protected TaskList() {
    }

    public TaskList(Long userId, String clientKey, String title, String color) {
        this.userId = userId;
        this.clientKey = clientKey;
        this.title = title;
        this.color = color;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public String getClientKey() {
        return clientKey;
    }

    public String getTitle() {
        return title;
    }

    public String getColor() {
        return color;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

}

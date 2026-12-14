// ====================================================================================
// 이 파일 한눈에 보기: PersistentLogin.java
// ====================================================================================
// [한마디로]
// "이 기기에서 로그인 유지"를 켠 기기 하나를 DB 의 persistent_logins 표 한 줄로 옮겨 적은 카드예요.
// 식당으로 치면, 단골 손님에게 내준 회원 열쇠 하나마다 장부에 한 줄 적어 두는 거예요.
//
// [왜 필요한가요]
// 브라우저를 닫거나 서버가 다시 켜져도 로그인이 풀리지 않으려면, 서버가 "이 열쇠는 이 회원 것이고
// 아직 유효하다"를 장부에 남겨 둬야 해요. 번호표(세션)는 서버를 끄면 사라지지만 DB 는 남아요.
//
// [사이트에서 언제 실행되나요]
// 로그인 화면에서 "로그인 유지"를 켠 채 로그인하면 한 줄이 생겨요. 그 뒤 그 기기가 요청을 보낼 때마다
// 문지기가 이 표를 찾아봐요. 로그아웃하거나 비밀번호를 바꾸면 줄이 지워져요.
//
// [앞뒤로 이어지는 파일]
// PersistentLoginService(만들고 지움), PersistentLoginRepository(DB 에서 꺼냄) → 이 파일
//
// [이 파일에 나오는 낯선 말]
// - 엔티티(@Entity): "이 클래스는 DB 표와 이어진다"는 이름표예요. 객체 하나가 표의 한 줄이에요.
// - 해시(hash): 원래 값으로 되돌릴 수 없게 바꾼 값이에요.
// - 기본 키(@Id): 줄마다 하나씩 붙는, 서로 겹치지 않는 번호예요. 여기서는 열쇠의 해시가 그 역할이에요.
// - 인덱스(@Index): 표에서 특정 칸 값으로 줄을 빨리 찾게 만들어 두는 색인이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입, 로그인, 로그아웃에 관한 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// - Instant: "언제"를 나타내는 시각을 담는 자바 기본 도구
// - Column, Entity, Id, Index, Table: DB 표와 이어 주는 이름표들(아래 클래스 위에서 하나씩 풀어요)
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

// 기기 하나의 로그인 유지 열쇠를 적어 둔 카드예요.
// 원래 영어 주석의 뜻: 열쇠 원본(남이 알면 로그인할 수 있는 비밀 문자열)은 이 표에도, 번호표(세션)에도
// 들어 있지 않아요. 브라우저에 있는 쪽지(쿠키)에만 원본이 있고, 서버에는 해시만 남아요.
// 그래서 DB 가 새어 나가도 그 값으로는 바로 로그인할 수 없어요.
//
// @Entity: 스프링(JPA)이 이 클래스를 DB 표와 이어 주는 이름표예요. 객체 하나가 표의 한 줄이에요.
// @Table(name = "persistent_logins", indexes = ...): 표 이름을 정하고, expires_at(만료 시각) 칸에
//   색인(idx_persistent_logins_expiry)을 만들어요. 만료된 줄을 지울 때 빨리 찾게 하려는 거예요.
/** One device credential. Neither this table nor an HttpSession contains the bearer secret. */
@Entity
@Table(name = "persistent_logins", indexes = @Index(name = "idx_persistent_logins_expiry", columnList = "expires_at"))
public class PersistentLogin {
    // 열쇠의 해시예요(64글자). 줄마다 겹치지 않는 번호(@Id, 기본 키)로 써요.
    // nullable = false 는 "비워 둘 수 없음", updatable = false 는 "한 번 적으면 고칠 수 없음"이에요.
    @Id
    @Column(name = "token_hash", length = 64, nullable = false, updatable = false)
    private String tokenHash;
    // 이 열쇠의 주인인 회원 번호예요. 한 번 적으면 못 바꿔요.
    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;
    // 열쇠를 만들 때의 로그인 판 번호예요. 비밀번호를 바꾸면 회원의 판 번호가 올라가서, 이 값과 달라진
    // 열쇠는 쓸 수 없어요 (PersistentLoginRepository 의 valid 를 보세요).
    @Column(name = "session_version", nullable = false, updatable = false)
    private int sessionVersion;
    // 이 열쇠가 언제까지 유효한지예요. 이 칸만 고칠 수 있어요(updatable 을 막지 않았어요).
    // 쓰는 동안 만료일을 뒤로 미루기 때문이에요 (PersistentLoginService 의 renew).
    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    // JPA 가 DB 에서 꺼낸 줄을 객체로 만들 때 쓰는 빈 생성자예요. 우리 코드는 부르지 않아요.
    // protected 는 "같은 폴더나 물려받은 클래스에서만"이라는 뜻이에요.
    protected PersistentLogin() {}

    // 새 열쇠 한 줄을 만들 때 쓰는 생성자예요. PersistentLoginService 의 replace 가 불러요.
    // 받은 네 값을 위의 칸에 그대로 넣어요. (문법) this.x = x 는 "이 객체의 x 칸에 받은 x 를 넣는다"예요.
    PersistentLogin(String tokenHash, Long userId, int sessionVersion, Instant expiresAt) {
        this.tokenHash = tokenHash;
        this.userId = userId;
        this.sessionVersion = sessionVersion;
        this.expiresAt = expiresAt;
    }

    // 칸 값을 꺼내 보는 메서드들이에요. 이름 앞에 get 을 붙이지 않는 방식이에요.
    // 값을 바꾸는 메서드는 없어요. 만료일은 DB 에서 직접 고쳐요(PersistentLoginRepository 의 renew).
    public Instant expiresAt() { return expiresAt; }
    public Long userId() { return userId; }
    public int sessionVersion() { return sessionVersion; }
}

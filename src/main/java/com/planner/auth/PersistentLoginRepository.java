// ====================================================================================
// 이 파일 한눈에 보기: PersistentLoginRepository.java
// ====================================================================================
// [한마디로]
// persistent_logins 표(로그인 유지 열쇠 장부)에서 열쇠를 찾고, 만료일을 미루고, 지우는 일을 맡은
// 창고 담당이에요. 설명만 적어 두면 스프링이 실제 동작 코드를 만들어 줘요.
//
// [왜 필요한가요]
// 열쇠가 아직 유효한지 묻는 규칙(만료 전, 회원이 비밀번호를 바꾸지 않았음)을 한 곳에 모아 두려는
// 거예요. 규칙이 여러 곳에 흩어지면 한 곳만 느슨해져서 만료된 열쇠가 통과할 수 있어요.
//
// [사이트에서 언제 실행되나요]
// 로그인 유지를 켠 기기가 요청을 보낼 때(valid), 요청이 계속 오는 동안(renew), 로그아웃이나
// 로그인을 새로 할 때(revoke), 서버가 밤마다 정리할 때(purge)예요.
//
// [앞뒤로 이어지는 파일]
// PersistentLoginService → 이 파일 → DB 의 persistent_logins 표(PersistentLogin 카드)
//
// [이 파일에 나오는 낯선 말]
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요.
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 스프링이 만들어요.
// - @Query: 쓸 DB 질의문을 직접 적는 이름표예요(JPQL: 표 대신 자바 클래스 이름으로 쓰는 SQL).
// - @Modifying: 이 질의는 값을 읽는 게 아니라 고치거나 지운다는 표시예요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.auth 폴더(패키지)에 있어요. 가입, 로그인, 로그아웃에 관한 코드를 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// - Instant: 시각을 담는 자바 기본 도구. Optional: 있을 수도 없을 수도 있는 값을 담는 상자
// - JpaRepository, Modifying, Query: 위에서 풀이한 스프링의 DB 도구들
import java.time.Instant;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

// PersistentLogin 줄을 다루는 창구예요. <PersistentLogin, String> 은 "다루는 카드는
// PersistentLogin 이고, 줄을 찾는 번호(기본 키)는 글자(String, 열쇠의 해시)"라는 뜻이에요.
// 앞에 public 이 없어서 같은 폴더(auth) 안에서만 쓸 수 있어요.
interface PersistentLoginRepository extends JpaRepository<PersistentLogin, String> {
    // ------------------------------------------------------------------------------
    // valid: 쓸 수 있는 열쇠 찾기
    // ------------------------------------------------------------------------------
    // [하는 일] 해시가 hash 이고 아직 만료되지 않았으며, 주인이 비밀번호를 바꾸지 않은 열쇠를 찾아요.
    // [언제 불리나요] PersistentLoginService 의 valid 가 불러요. 문지기가 요청마다 쓰는 길이에요.
    // [받는 것] hash = 열쇠의 해시, now = 지금 시각
    // [돌려주는 것] 조건에 맞는 줄이 있으면 그 카드, 없으면 빈 상자(Optional.empty)예요.
    //
    // 질의문 읽는 법: 열쇠 표(p)와 회원 표(u)를 같이 보면서 아래 네 조건을 모두 만족하는 줄만 가져와요.
    // 1) p.tokenHash = :hash  해시가 같고 2) p.expiresAt > :now  만료 시각이 지금보다 뒤이고
    // 3) u.id = p.userId  열쇠의 주인 회원을 찾아서 4) 그 회원의 로그인 판 번호가 열쇠에 적힌 번호와 같다.
    // coalesce(값, 0) 은 값이 비어 있으면 0 으로 보라는 뜻이에요(옛 회원은 판 번호가 비어 있을 수 있어요).
    // 4)가 있어서, 비밀번호를 바꾸면 그 회원의 모든 기기 열쇠가 한꺼번에 쓸 수 없게 돼요.
    // :hash 와 :now 는 아래 메서드가 받는 값이 들어갈 자리예요.
    @Query("""
            select p from PersistentLogin p, User u where p.tokenHash = :hash and p.expiresAt > :now
            and u.id = p.userId and coalesce(u.sessionVersion, 0) = p.sessionVersion
            and u.deletionRequestedAt is null
            """)
    Optional<PersistentLogin> valid(String hash, Instant now);

    // UPDATE only. A late activity request can never reinsert a revoked credential or shorten its life.
    // ------------------------------------------------------------------------------
    // renew: 만료일 뒤로 미루기
    // ------------------------------------------------------------------------------
    // [하는 일] 열쇠의 만료 시각을 deadline 으로 바꿔요. 조건에 맞는 줄이 있으면 1, 없으면 0 을 돌려줘요.
    // [언제 불리나요] PersistentLoginService 의 renew 가 불러요. 사람이 직접 쓰는 요청 중에 만료일을
    //   미룰 때가 됐을 때만 불러요.
    // [받는 것] hash = 열쇠의 해시, now = 지금, deadline = 새 만료 시각,
    //   renewBefore = 이 시각 이전에 만료되는 열쇠만 미룬다는 기준(너무 자주 고쳐 쓰지 않으려는 거예요)
    //
    // 원래 영어 주석의 뜻: 고치기(UPDATE)만 해요. 그래서 늦게 도착한 요청이 이미 지운 열쇠를 다시
    // 만들어 내거나, 만료일을 오히려 앞당길 수는 없어요. (저장(save)을 쓰지 않은 이유예요.)
    // 질의문은 이미 만료된 열쇠(p.expiresAt > :now 가 아님), 기준보다 늦게 만료되는 열쇠, 주인의
    // 판 번호가 달라진 열쇠를 건드리지 않아요. exists(...) 는 "그런 회원 줄이 있다면"이에요.
    // UPDATE only. A late activity request can never reinsert a revoked credential or shorten its life.
    @Modifying
    // 아래 질의문이 위에서 풀이한 바로 그 고치기 명령이에요: set 뒤가 바뀔 값, where 뒤가 조건이에요.
    @Query("""
            update PersistentLogin p set p.expiresAt = :deadline where p.tokenHash = :hash
            and p.expiresAt > :now and p.expiresAt <= :renewBefore and exists
            (select u.id from User u where u.id = p.userId and coalesce(u.sessionVersion, 0) = p.sessionVersion
            and u.deletionRequestedAt is null)
            """)
    // 돌려주는 숫자는 실제로 고쳐진 줄 수예요.
    int renew(String hash, Instant now, Instant deadline, Instant renewBefore);

    // ------------------------------------------------------------------------------
    // revoke: 열쇠 지우기
    // ------------------------------------------------------------------------------
    // [하는 일] 해시가 hash 인 줄을 지워요. 이미 없으면 아무 일도 없어요.
    // [언제 불리나요] 로그아웃하거나, 새로 로그인하면서 옛 열쇠를 버릴 때 PersistentLoginService 가 불러요.
    @Modifying
    @Query("delete from PersistentLogin p where p.tokenHash = :hash")
    void revoke(String hash);

    // ------------------------------------------------------------------------------
    // purge: 만료된 열쇠 청소하기
    // ------------------------------------------------------------------------------
    // [하는 일] 만료 시각이 지금 이전인 줄을 모두 지우고, 지운 줄 수를 돌려줘요.
    // [언제 불리나요] PersistentLoginService 의 purgeExpired 가 매일 새벽(서울 시각 3시 23분)에 불러요.
    @Modifying
    @Query("delete from PersistentLogin p where p.expiresAt <= :now")
    int purge(Instant now);
}

// ====================================================================================
// 이 파일 한눈에 보기: GoogleIdentityRepository.java
// ====================================================================================
// [한마디로]
// 구글 연결 장부(google_identities 표)에서 꺼내고 적는 일을 맡는 창고 담당이에요.
// 코드는 "이런 질문을 할 수 있다"는 목록만 적어 두고, 실제 일은 스프링이 만들어 줘요.
//
// [왜 필요한가요]
// "이 구글 번호의 주인이 누구지?", "이 회원은 이미 구글을 연결했나?"를 알려면 장부를 읽어야 해요.
//
// [사이트에서 언제 실행되나요]
// 구글 로그인, 구글 연결, 설정 화면에서 "구글 연결됨" 표시를 확인할 때 GoogleAccountService 가 불러요.
//
// [앞뒤로 이어지는 파일]
// GoogleAccountService → 이 파일 → GoogleIdentity(장부 카드), User(회원)
//
// [이 파일에 나오는 낯선 말]
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요.
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 스프링이 만들어요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
// ====================================================================================

// 이 파일은 com/planner/auth 폴더에 속해요. 가입, 로그인처럼 "누구인지 확인하는 일"을 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// - Optional: 값이 있을 수도 없을 수도 있는 상자 (자바 기본 도구)
// - User: 회원 카드
// - JpaRepository: 기본 저장, 조회 기능을 물려받는 약속
// - Query, Param: 직접 적은 질문(@Query)과 그 질문에 값을 끼워 넣는 표시(@Param)
import java.util.Optional;

import com.planner.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

// JpaRepository<GoogleIdentity, Long> 은 "GoogleIdentity 카드를 다루고, 카드 번호(id)의 종류는 Long 이에요"라는 뜻이에요.
// 이렇게 쓰면 저장하기(save), 번호로 찾기(findById) 같은 기본 일은 따로 안 적어도 돼요.
public interface GoogleIdentityRepository extends JpaRepository<GoogleIdentity, Long> {
    // 구글 번호(subject)의 주인인 회원을 찾아요. 연결이 없으면 빈 상자(Optional.empty)가 돌아와요.
    // @Query 안의 글은 JPA 가 알아듣는 질문 문장이에요. 뜻은 "GoogleIdentity 중에서 subject 가
    // :subject 와 같은 것의 user 를 달라"예요. 구글 로그인 때 "이 구글 계정은 누구?"를 알아내는 데 써요.
    // @Param("subject") 는 문장 속 :subject 자리에 아래 괄호의 subject 값을 끼우라는 표시예요.
    @Query("select g.user from GoogleIdentity g where g.subject = :subject")
    Optional<User> findOwner(@Param("subject") byte[] subject);

    // 이 회원 번호로 된 연결이 장부에 있으면 true 예요. 이름만 규칙대로 지으면 스프링이 질문을 만들어 줘요.
    // existsBy 는 "있나요?", User_Id 는 "연결된 회원(User)의 id"라는 뜻이에요.
    // 설정 화면의 연결 여부 표시와, 이미 다른 구글을 연결했는지 확인할 때 써요.
    boolean existsByUser_Id(long userId);
}

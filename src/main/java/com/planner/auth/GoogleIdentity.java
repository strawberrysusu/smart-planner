// ====================================================================================
// 이 파일 한눈에 보기: GoogleIdentity.java
// ====================================================================================
// [한마디로]
// "이 구글 계정은 이 플래너 회원이에요"라는 연결 한 건을 적어 두는 장부의 한 줄이에요.
// 식당으로 치면, 구글이라는 다른 가게의 회원증 번호와 우리 가게 회원 번호를 짝지어 적어 둔
// 장부 카드예요. (이 카드를 엔티티라고 불러요.)
//
// [왜 필요한가요]
// 구글로 로그인한 사람이 우리 서비스의 누구인지 알려면 짝지은 기록이 있어야 해요.
// 이 카드가 없으면 구글로 들어올 때마다 "처음 보는 사람"이 되어 버려요.
// 짝을 지을 때 이메일이 아니라 구글이 정해 준 고유 번호(sub, 코드에서는 subject)를 써요.
// 이메일은 나중에 바뀔 수 있기 때문이에요.
//
// [사이트에서 언제 실행되나요]
// 두 경우에 한 줄이 새로 적혀요. 구글 계정으로 처음 로그인해서 새 회원이 만들어질 때,
// 그리고 이미 가입한 회원이 설정 화면에서 구글 계정을 연결할 때예요.
//
// [앞뒤로 이어지는 파일]
// GoogleAccountService 의 login, link → 이 파일(new GoogleIdentity(...))
// GoogleIdentityRepository 가 이 카드를 DB 에 넣고 꺼내요. 회원 쪽은 user 폴더의 User 예요.
//
// [이 파일에 나오는 낯선 말]
// - 엔티티(@Entity): DB 표와 이어지는 클래스예요. 객체 하나가 표의 한 줄이에요.
// - 기본 키(id): 줄마다 하나씩 붙는, 서로 겹치지 않는 번호예요.
// - 외래 키: 다른 표의 줄을 가리키는 번호예요. 여기서는 user_id 가 회원을 가리켜요.
// - sub(subject): 구글이 계정마다 붙여 주는 고유 번호예요. 이메일과 따로 정해져요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/auth 폴더에 속해요. 가입, 로그인처럼 "누구인지 확인하는 일"을 모아 둔 곳이에요.
package com.planner.auth;

// [가져오기(import)]
// - User: 회원 한 명을 나타내는 카드 (user 폴더)
// - jakarta.persistence.*: @Entity, @Table, @Id 처럼 "DB 표와 어떻게 이어지는지" 적는 이름표들
import com.planner.user.User;
import jakarta.persistence.*;

// Google 이 서명해 준 고유 번호(sub)와 플래너 회원을 이어 주는 카드예요.
// 이메일은 이어 주는 열쇠로 쓰지 않아요. 이메일은 바뀔 수 있기 때문이에요.
//
// @Entity: "이 클래스는 DB 표와 이어진다"는 이름표예요.
// @Table: 표 이름과 규칙을 적어요. 표 이름은 google_identities 예요.
// uniqueConstraints 는 "겹치면 안 된다"는 규칙이에요. 규칙이 둘이에요.
// - google_subject 가 겹치면 안 돼요. 한 구글 계정은 한 회원에게만 이어져요.
// - user_id 가 겹치면 안 돼요. 한 회원은 구글 계정을 하나만 이을 수 있어요.
// 이 규칙은 DB 가 직접 지켜 줘서, 두 요청이 동시에 같은 연결을 만들려 해도 한쪽만 들어가요.
@Entity
@Table(name = "google_identities", uniqueConstraints = {
        @UniqueConstraint(name = "uk_google_identity_subject", columnNames = "google_subject"),
        @UniqueConstraint(name = "uk_google_identity_user", columnNames = "user_id")})
public class GoogleIdentity {
    // 줄마다 붙는 번호예요. @Id 는 기본 키라는 표시, @GeneratedValue 는 번호를 DB 가 알아서 붙인다는 표시예요.
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 구글 고유 번호(sub)를 담는 칸이에요. 글자가 아니라 바이트 덩어리(byte[])로 담아요.
    // 이렇게 한 까닭: 글자 칸은 MySQL 이 정한 비교 규칙에 따라 대문자와 소문자를 같은 것으로
    // 볼 수 있어요. 바이트 칸(VARBINARY)은 그 규칙과 관계없이 sub 의 대소문자까지 구분해서 비교해요.
    // nullable = false 는 비워 둘 수 없음, updatable = false 는 한 번 적으면 고칠 수 없음이에요.
    @Column(name = "google_subject", nullable = false, updatable = false, length = 255)
    private byte[] subject;

    // 이 구글 계정이 이어진 회원이에요. 표에는 회원 번호(user_id)로 저장돼요.
    // @ManyToOne: 여러 줄이 한 회원을 가리킬 수 있는 모양이에요. 위의 규칙 때문에 실제로는 한 줄뿐이에요.
    // LAZY 는 이 칸을 실제로 쓸 때까지 회원을 DB 에서 꺼내지 않는다는 뜻이고,
    // optional = false 는 회원 없이는 만들 수 없다는 뜻이에요.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    // 스프링(JPA)이 DB 에서 줄을 꺼내 객체로 만들 때 쓰는 빈 생성자예요. 우리 코드는 부르지 않아요.
    protected GoogleIdentity() {}

    // 새 연결 카드를 만드는 생성자예요. GoogleAccountService 의 login, link 가 불러요.
    // subject.clone() 은 바이트 덩어리를 복사해서 넣는 거예요. 밖에서 원본을 나중에 고쳐도
    // 이 카드의 번호가 같이 바뀌지 않게 하려는 거예요.
    GoogleIdentity(byte[] subject, User user) {
        this.subject = subject.clone();
        this.user = user;
    }
}

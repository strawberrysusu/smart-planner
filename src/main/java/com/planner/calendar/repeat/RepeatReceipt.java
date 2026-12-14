// ====================================================================================
// 이 파일 한눈에 보기: RepeatReceipt.java
// ====================================================================================
// [한마디로]
// 반복 일정을 바꾼 뒤 남기는 처리 기록 한 줄이에요. 식당의 주문 영수증을 생각해 보세요.
// "이번 주문은 이미 세 건 처리했어요"라고 알아볼 수 있게 번호와 결과를 적어 둬요.
//
// [왜 필요한가요]
// 서버가 일정을 만든 뒤 답이 가는 도중 인터넷이 끊기면 화면은 성공했는지 몰라요.
// 같은 요청을 다시 보냈을 때 영수증이 남아 있으면 똑같은 작업을 또 하지 않아도 돼요.
//
// [사이트에서 언제 실행되나요]
// "반복 적용"이나 회차 수정·삭제를 마칠 때 RepeatService.finish 가 이 객체를 만들어요.
// 다시 시도하면 RepeatService.earlier 가 RepeatReceipts 를 통해 지난 결과를 찾아요.
//
// [이 파일에 나오는 낯선 말]
// - DB(데이터베이스)는 껐다 켜도 남는 장부예요. 표 한 줄이 처리 기록 한 건이에요.
// - 엔티티(Entity)는 장부의 한 줄을 자바 안에서 다룰 수 있게 만든 객체예요.
// - 요청 번호는 화면이 한 번의 작업에 붙인 번호예요. 한 회원의 최근 100건만 보관해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 반복 일정을 담당하는 repeat 묶음에 있어요.
package com.planner.calendar.repeat;

// JPA 는 자바 객체와 장부의 표를 연결하는 약속이에요. Hibernate 는 이 약속에 따라 일해요.
// 여기서 User 는 이 요청을 보낸 회원 한 명을 가리켜요.
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import com.planner.user.User;

// @Table 에 repeat_receipts 라는 표 이름을 적어요. @UniqueConstraint 는 중복을 막는 약속이에요.
// 회원과 요청 번호의 조합은 한 번만 저장해요. 서로 다른 회원은 같은 번호를 써도 별개예요.
// @Index 는 장부의 색인처럼 회원별로 기록을 번호순으로 찾기 쉽게 해요.
/** Only the last 100 commands per account are retained; never store a title or body in the ledger. */
@Entity
@Table(name="repeat_receipts", uniqueConstraints=@UniqueConstraint(columnNames={"owner_id","request_key"}),
        indexes=@Index(columnList="owner_id,id"))
class RepeatReceipt {
    // id 는 기록 자체의 번호예요. @Id 는 한 줄을 찾아낼 기준, IDENTITY 는 DB 가 번호를 매긴다는 뜻이에요.
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    // 한 회원에게 영수증이 여러 장 생겨요(@ManyToOne). owner_id 칸에 그 회원의 번호를 적어요.
    // LAZY 는 회원의 상세 정보가 필요할 때 읽는 방식이에요. nullable=false 는 빈 값 금지예요.
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="owner_id", nullable=false)
    // 회원을 장부에서 지우면 그 사람의 기록도 DB 가 함께 지워요(CASCADE).
    @OnDelete(action=OnDeleteAction.CASCADE) User owner;
    // requestKey 는 화면이 보낸 요청 번호예요. 다시 보낼 때도 같아야 지난 영수증을 찾을 수 있어요.
    @Column(name="request_key",nullable=false,length=36) String requestKey;
    // digest 는 작업 내용을 계산해 얻은 64글자 요약값이에요. 제목 원문은 여기에 저장하지 않아요.
    // 같은 번호로 "세 건 수정"을 보낸 뒤 "전부 삭제"로 바꾸면 요약값이 달라서 서비스가 거절해요.
    @Column(nullable=false,length=64) String digest;
    // affected 는 처리한 회차 수예요. 원본을 포함해 3회로 설정했다면 3을 적어요.
    @Column(nullable=false) int affected;

    // 괄호 안이 빈 생성자는 JPA 가 DB 에서 기록을 읽어 객체를 만들 때 써요.
    protected RepeatReceipt() {}
    // 서비스가 새 기록을 남길 때는 네 값을 받는 두 번째 생성자를 써요.
    // this.owner 는 지금 만드는 영수증의 칸이고 오른쪽 owner 는 전달받은 회원이에요.
    RepeatReceipt(User owner,String key,String digest,int affected) {
        this.owner=owner; this.requestKey=key; this.digest=digest; this.affected=affected;
    }
}

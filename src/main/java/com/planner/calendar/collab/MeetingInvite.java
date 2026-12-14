// ====================================================================================
// 이 파일 한눈에 보기: MeetingInvite.java
// ====================================================================================
// [한마디로]
// "이 팀원이 이 일정에 초대받았고, 지금 이렇게 답했어요"를 적어 두는 초대장 한 장이에요.
// 장부(DB)의 meeting_invites 표에 한 줄씩 들어가요. 초대장 한 장 = 줄 하나예요.
//
// [왜 필요한가요]
// 팀 약속을 잡으려면 누가 누구를 어느 일정에 불렀는지, 그 사람이 참석한다고 했는지를 기억해야 해요.
// 이 표가 없으면 초대를 보내도 받는 사람 화면에 나타나지 않고, 답장도 남길 곳이 없어요.
//
// [사이트에서 언제 실행되나요]
// "팀 약속·부재중" 도구(frontend/src/review/TeamToolsPanel.tsx)에서
// - "선택한 팀원 초대"를 누르면 초대장이 만들어지고(CollabService 의 invite 메서드),
// - 받은 초대에서 "참석", "거절", "미정"을 누르면 reply 칸이 바뀌어요(reply 메서드).
//
// [앞뒤로 이어지는 파일]
// CollabController → CollabService → 이 파일. 일정은 Schedule, 초대한 사람과 받은 사람은 TeamMember 예요.
//
// [이 파일에 나오는 낯선 말]
// - 엔티티(@Entity): "이 클래스는 DB 표와 이어진다"는 이름표예요. 객체 하나가 표의 한 줄이에요.
// - 외래 키: 다른 표의 줄을 가리키는 번호예요. 여기서는 schedule_id, host_id, guest_id 가 그래요.
// - 기본 키(id): 줄마다 하나씩 붙는, 서로 겹치지 않는 번호예요.
// - JPA 는 자바 객체와 DB 표를 잇는 약속이에요. 하이버네이트가 이 약속에 따라 장부를 읽고 써요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.calendar.collab 폴더(패키지)에 있어요.
// 일정 위에서 팀원과 약속을 잡고 시간을 맞추는 일(팀 일정 도구)을 모아 둔 폴더예요.
package com.planner.calendar.collab;

// [가져오기(import)]
// - Schedule: 일정 카드 한 장(일정 표의 한 줄). 초대가 어느 일정에 대한 것인지 가리켜요.
// - TeamMember: "어느 회원이 어느 팀에 들어와 있다"를 적은 팀원 줄. 초대한 사람과 받은 사람을 가리켜요.
// - jakarta.persistence 의 것들: 클래스를 DB 표와 이어 주는 이름표들(@Entity, @Id, @Column 등)
// - OnDelete, OnDeleteAction: 가리키던 줄이 지워질 때 DB 가 따라서 처리하는 방법을 정하는 도구
import com.planner.calendar.Schedule;
import com.planner.team.TeamMember;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

// 이 초대장의 host(초대한 사람)와 guest(받은 사람) 칸에는 회원 번호가 아니라 팀원 줄의 번호가 들어가요.
// 팀원 줄은 "그 회원이 팀에 들어와 있는 한 번의 소속"을 뜻해요. 그래서 이 번호는 회원이 평생 갖는
// 번호가 아니라 그 소속에만 통하는 통행증이에요. 팀을 나가면 팀원 줄이 지워지고(아래 CASCADE),
// 다시 들어오면 새 줄과 새 번호가 생겨서 예전 초대장의 번호는 더 이상 그 사람을 가리키지 못해요.
// @Entity: 이 클래스의 객체 하나가 DB 표의 한 줄이라는 이름표예요.
@Entity
// @Table: 이 클래스가 meeting_invites 표와 이어진다는 뜻이에요. 두 가지 설정이 붙어 있어요.
// - uniqueConstraints: schedule_id 와 guest_id 의 짝이 같은 줄이 두 번 생길 수 없다는 약속이에요.
//   같은 사람을 같은 일정에 두 번 초대해도 초대장은 한 장만 남아요.
// - indexes: guest_id 와 id 로 찾아보기(색인)를 만들어요. 책 뒤의 찾아보기처럼, 내가 받은 초대를
//   최신순으로 한 쪽씩 꺼내는 일(CollabService 의 inbox 메서드)을 빠르게 해 줘요.
@Table(name="meeting_invites", uniqueConstraints=@UniqueConstraint(columnNames={"schedule_id","guest_id"}),
        indexes=@Index(name="idx_invite_guest_page", columnList="guest_id,id"))
// (문법) class MeetingInvite 는 설계도예요. public 이 없어서 같은 폴더의 파일들만 쓸 수 있어요.
// 아래 칸들도 private 이 아니라서 같은 폴더의 CollabService 가 바로 읽고 써요.
class MeetingInvite {
    // 줄 번호예요. 직접 넣지 않고 DB 가 저장할 때 알아서 붙여요(@Id: 기본 키, IDENTITY: 자동 번호).
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    // 어느 일정에 대한 초대인지예요.
    // - @ManyToOne: 초대장 여러 장이 일정 하나를 가리킬 수 있다는 뜻이에요. (한 일정에 여러 명 초대)
    // - LAZY: 초대장을 읽을 때 일정까지 바로 꺼내지 않고 필요할 때 꺼내라는 뜻이에요.
    // - optional=false: 비워 둘 수 없어요. @JoinColumn: 표의 열 이름이 schedule_id 라는 뜻이에요.
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="schedule_id")
    // @OnDelete(CASCADE): 일정이 DB 에서 완전히 지워질 때 연결된 초대장도 같이 지워요. 휴지통에 있는 동안은 줄이 남아요.
    // 아래 host 와 guest 도 같은 방식이에요. 팀원 줄이 지워지면(팀을 나가면) 그 사람의 초대장이 같이 지워져요.
    @OnDelete(action=OnDeleteAction.CASCADE) Schedule schedule;
    // 초대한 사람(일정 주인)의 팀원 줄이에요. 위의 일정 칸과 같은 방식으로 이어져요(열 이름 host_id).
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="host_id")
    @OnDelete(action=OnDeleteAction.CASCADE) TeamMember host;
    // 초대받은 사람의 팀원 줄이에요. 같은 방식으로 이어져요(열 이름 guest_id).
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="guest_id")
    @OnDelete(action=OnDeleteAction.CASCADE) TeamMember guest;
    // 받은 사람의 답이에요. 비워 둘 수 없고 16글자까지예요.
    // 값은 PENDING(응답 전), ACCEPTED(참석), DECLINED(거절), TENTATIVE(미정) 중 하나예요.
    @Column(nullable=false,length=16) String reply;
    // 빈 생성자예요. 장부에서 줄을 꺼내 객체로 만들 때 JPA 가 불러요. 우리 코드는 부르지 않아요.
    protected MeetingInvite() {}
    // 새 초대장을 만드는 생성자예요. CollabService 의 invite 메서드가 일정, 초대한 사람, 받은 사람을
    // 넘겨 불러요. 처음에는 답이 없으므로 reply 를 PENDING(응답 전)으로 시작해요.
    MeetingInvite(Schedule schedule, TeamMember host, TeamMember guest) {
        this.schedule=schedule; this.host=host; this.guest=guest; this.reply="PENDING";
    }
}

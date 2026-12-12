// ====================================================================================
// 이 파일 한눈에 보기: AwayMarker.java
// ====================================================================================
// [한마디로]
// "이 일정이 잡혀 있는 동안 나는 자리에 없어요(부재중)"라고 일정에 붙이는 작은 꼬리표예요.
// 장부(DB)의 schedule_away_markers 표에 한 줄씩 들어가요. 일정 카드에 붙이는 스티커 같은 거예요.
//
// [왜 필요한가요]
// 팀원과 시간을 맞출 때, 그냥 바쁜 시간과 아예 자리를 비운 시간을 구분해서 알려 주려고 있어요.
// 이 꼬리표가 없으면 겹친 일정이 부재중인지 알 수 없어서 "부재중 일정이 겹쳐요" 안내를 못 해요.
// 팀원에게는 제목이나 사유가 아니라 꼬리표가 있는지 없는지만 CollabService 가 써요.
//
// [사이트에서 언제 실행되나요]
// 화면의 "팀 약속·부재중" 도구(frontend/src/review/TeamToolsPanel.tsx)에서 내 일정을 고르고
// "부재중" 칸을 누르면 꼬리표가 생기거나 없어져요. 그 요청은 CollabController 의 away 메서드가 받아요.
//
// [앞뒤로 이어지는 파일]
// CollabController → CollabService(away, owner, busy 메서드) → 이 파일
// 일정 카드(calendar 폴더의 Schedule)와 한 장에 한 줄씩 짝이 돼요.
//
// [이 파일에 나오는 낯선 말]
// - 엔티티(@Entity): "이 클래스는 DB 표와 이어진다"는 이름표예요. 객체 하나가 표의 한 줄이에요.
// - 외래 키: 다른 표의 줄을 가리키는 번호예요. 여기서는 schedule_id 가 그 일정의 번호예요.
// - 표(table): DB 안의 엑셀 시트 한 장 같은 거예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.calendar.collab 폴더(패키지)에 있어요.
// 일정 위에서 팀원과 약속을 잡고 시간을 맞추는 일(팀 일정 도구)을 모아 둔 폴더예요.
package com.planner.calendar.collab;

// [가져오기(import)]
// - Schedule: 일정 카드 한 장(일정 표의 한 줄). 이 꼬리표가 어느 일정에 붙는지 가리킬 때 써요.
// - jakarta.persistence 의 것들: 이 클래스를 DB 표와 이어 주는 이름표들(@Entity, @Id 등)
// - OnDelete, OnDeleteAction: 가리키던 줄이 지워질 때 DB 가 따라서 처리하는 방법을 정하는 도구
import com.planner.calendar.Schedule;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

// @Entity: 이 클래스의 객체 하나가 DB 표의 한 줄이라는 이름표예요.
// @Table(name="schedule_away_markers"): 그 표의 이름이 schedule_away_markers 라는 뜻이에요.
@Entity @Table(name="schedule_away_markers")
// (문법) class AwayMarker 는 설계도예요. public 이 없어서 같은 폴더의 파일들만 쓸 수 있어요.
class AwayMarker {
    // 줄 번호예요. 직접 넣지 않고 DB 가 저장할 때 알아서 붙여요(@Id: 기본 키, IDENTITY: 자동 번호).
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    // 이 꼬리표가 붙은 일정이에요. 일정 하나에 꼬리표는 한 장만 붙어요.
    // - @OneToOne: 일정과 꼬리표가 한 장 대 한 장으로 짝이라는 뜻이에요.
    // - LAZY: 꼬리표를 읽을 때 일정까지 바로 꺼내지 않고, 필요할 때 꺼내라는 뜻이에요.
    // - optional=false: 일정 없이 꼬리표만 있을 수는 없어요.
    // - @JoinColumn(unique=true): schedule_id 열에 같은 번호가 두 번 들어갈 수 없어요.
    //   그래서 같은 일정에 꼬리표가 두 장 붙는 일을 DB 가 막아 줘요.
    @OneToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="schedule_id",unique=true)
    // @OnDelete(CASCADE): 일정 줄이 지워지면 DB 가 이 꼬리표 줄도 같이 지워요.
    // 휴지통에 넣을 때는 표시가 남아요. 보관 기한이 끝나 실제 일정 줄이 지워질 때 함께 사라져요.
    @OnDelete(action=OnDeleteAction.CASCADE) Schedule schedule;
    // 빈 생성자예요. 장부에서 줄을 꺼내 객체로 만들 때 JPA(자바 객체와 DB 표를 이어 주는 도구)가 불러요.
    // 우리 코드는 부르지 않아서 protected(같은 폴더나 물려받은 곳에서만 부를 수 있음)로 막아 뒀어요.
    protected AwayMarker() {}
    // 새 꼬리표를 만드는 생성자예요. CollabService 의 away 메서드가 부재중을 켤 때 일정을 넘겨 불러요.
    AwayMarker(Schedule schedule) { this.schedule=schedule; }
}

// ====================================================================================
// 이 파일 한눈에 보기: RepeatSlot.java
// ====================================================================================
// [한마디로]
// 반복 일정에서 한 회차의 자리를 기억해요. 식당에서 매주 예약한 손님이 둘째 주에만
// 방문일을 바꿔도, 직원이 "원래 둘째 주 예약"이라고 알아볼 수 있게 적어 둔 표예요.
//
// [왜 필요한가요]
// 1일, 2일, 3일 세 회차 중 2일 것만 7일로 옮긴 뒤 그 회차부터 수정한다면
// 원래 순서대로 2일 것과 3일 것이 대상이에요. 현재 날짜만 보고 고르면 3일 것을 놓쳐요.
//
// [사이트에서 언제 실행되나요]
// "반복 적용"을 누르면 RepeatService.create 가 원본을 포함해 날짜마다 이 객체를 만들어요.
// "반복 회차 관리"에서 RepeatSlots.members 로 읽고, RepeatService.change 가 적용 범위를 정해요.
//
// [이 파일에 나오는 낯선 말]
// - Schedule 은 제목과 실제 시간을 담은 일정 한 건, RepeatSlot 은 그 일정의 원래 차례를 담은 한 건이에요.
// - 묶음 번호(seriesKey)는 한 번에 만든 회차끼리 같아요. 원래 날짜(slotDate)로 각 차례를 구분해요.
// - @ 로 시작하는 이름표는 자바 객체와 DB(장부)의 칸을 어떻게 연결할지 알려 줘요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// package 는 같은 기능의 코드를 모아 두는 이름이에요.
package com.planner.calendar.repeat;

// LocalDate 는 시각 없는 날짜예요. persistence 와 Hibernate 도구는 장부에 넣고 읽는 일을 도와줘요.
import java.time.LocalDate;
import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import com.planner.calendar.Schedule;

// @Entity 는 한 객체를 표 한 줄과 연결해요. 표 이름은 repeat_slots 예요.
// 같은 묶음의 같은 날짜가 두 번 들어오는 것을 DB 에서 막아요(@UniqueConstraint).
/** No reference to a master schedule: deleting the first occurrence never deletes its siblings. */
@Entity
@Table(name="repeat_slots", uniqueConstraints=@UniqueConstraint(columnNames={"series_key","slot_date"}))
class RepeatSlot {
    // id 는 회차 기록의 고유 번호예요. @GeneratedValue 는 번호를 자동으로 매겨 달라는 뜻이에요.
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    // 일정 한 건과 회차 한 건을 일대일로 연결해요. schedule_id 는 비워 두거나 중복할 수 없어요.
    // LAZY 는 실제 일정 내용이 필요해질 때 읽는 방식이에요.
    @OneToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="schedule_id", unique=true, nullable=false)
    // 일정이 DB 에서 완전히 지워지면 연결된 이 줄도 지워요. 휴지통에 넣는 동안은 일정 줄이 남아 있어요.
    @OnDelete(action=OnDeleteAction.CASCADE) Schedule schedule;
    // 맨 처음 일정의 번호를 숫자로만 적어 둬요. 첫 일정을 지워도 다른 회차는 각자 자기 일정과 연결돼 있어요.
    @Column(name="series_key", nullable=false) Long seriesKey;
    // 이 회차가 처음 만들어진 날짜예요. 일정의 실제 날짜가 바뀌어도 여기는 그대로 둬요.
    @Column(name="slot_date", nullable=false) LocalDate slotDate;
    // 주기는 DAILY, WEEKLY, MONTHLY 같은 이름을 글자로 저장해요. @Enumerated 가 저장 방식을 알려 줘요.
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=8) RepeatRule.Frequency frequency;
    // 반복을 끝낼 기준 날짜예요. 매월 31일처럼 조건이 맞는 날만 만들어져 마지막 회차와 다를 수 있어요.
    @Column(nullable=false) LocalDate untilDate;
    // 매주라면 월·수는 "1,3"이에요. 일곱 요일과 쉼표 여섯 개를 합쳐 최대 13글자예요.
    @Column(nullable=false, length=13) String weekdays;

    // 클래스와 같은 이름을 가진 생성자예요. 인자가 없는 쪽은 JPA 가 저장된 줄을 읽을 때 써요.
    protected RepeatSlot() {}
    // 새 회차를 만들 때는 일정, 묶음 번호, 원래 날짜, 주기와 날짜 계산 결과(Plan)를 받아요.
    RepeatSlot(Schedule s, Long series, LocalDate date, RepeatRule.Frequency freq, RepeatRule.Plan plan) {
        // 이번 날짜는 date 로 받았고, 모든 회차에 공통인 종료일과 요일은 plan 에서 꺼내요.
        schedule=s; seriesKey=series; slotDate=date; frequency=freq; untilDate=plan.until(); weekdays=plan.weekdayText();
    }
}

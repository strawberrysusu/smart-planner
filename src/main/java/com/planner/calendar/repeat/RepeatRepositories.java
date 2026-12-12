// ====================================================================================
// 이 파일 한눈에 보기: RepeatRepositories.java
// ====================================================================================
// [한마디로]
// 반복 회차 목록과 처리 기록을 장부에서 찾는 두 창구예요. 식당의 창고 담당에게
// "이 예약과 한 묶음인 날들을 찾아주세요", "이 주문은 처리했나요?"라고 묻는 곳이에요.
//
// [사이트에서 언제 실행되나요]
// 일정 도구에서 반복 회차를 고르면 RepeatService.load 가 위쪽 RepeatSlots 를 불러요.
// 반복 적용·수정·삭제 때는 earlier 와 finish 가 아래쪽 RepeatReceipts 도 사용해요.
//
// [앞뒤로 이어지는 파일]
// RepeatService → 이 파일 → RepeatSlot(회차와 실제 일정의 연결), RepeatReceipt(처리 기록).
// 예를 들어 1일·2일·3일 중 2일을 눌러도 묶음 번호를 거쳐 세 일정을 함께 찾아요.
//
// [이 파일에 나오는 낯선 말]
// - interface 는 어떤 일을 어떤 입력으로 부탁할 수 있는지 적은 약속이에요.
// - Spring Data JPA 가 이 약속을 읽고 실제로 DB(데이터베이스)와 대화할 코드를 준비해요.
// - List 는 순서가 있는 목록, Optional 은 값이 하나 있거나 비어 있는 상자예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// package 가 같아서 repeat 안의 두 창구를 RepeatService 에서 이름으로 가져다 쓸 수 있어요.
package com.planner.calendar.repeat;

// import 는 필요한 도구를 불러와요. @Query 는 찾는 조건, @Param 은 그 조건에 넣을 값의 이름을 표시해요.
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

// extends 로 저장·삭제 같은 기본 기능을 물려받아요. <RepeatSlot,Long> 은 회차를 저장하고
// 그 회차 한 줄의 번호로 큰 정수(Long)를 쓴다는 뜻이에요.
interface RepeatSlots extends JpaRepository<RepeatSlot,Long> {
    // series 는 일정 번호와 소유자 번호로 묶음 번호 하나를 찾아요. :id 자리에 @Param("id") 값이 들어가요.
    // 예를 들어 12번 일정이 10번 묶음이면 10이 나와요. 아직 반복을 설정하지 않았다면 빈 상자예요.
    // x.schedule.userId 까지 검사하므로 다른 사람 일정에 속한 연결은 가져오지 않아요.
    @Query("select x.seriesKey from RepeatSlot x where x.schedule.id=:id and x.schedule.userId=:owner")
    Optional<Long> series(@Param("id") Long id,@Param("owner") Long owner);

    // members 는 그 묶음에서 내 회차를 전부 찾아요. join fetch 는 연결된 일정 내용도 한 번에 읽는다는 뜻이에요.
    // order by x.slotDate 는 처음 배정한 날 순서예요. 2일 일정을 7일로 옮겨도 2번째라는 사실이 남아요.
    @Query("select x from RepeatSlot x join fetch x.schedule where x.seriesKey=:series and x.schedule.userId=:owner order by x.slotDate")
    List<RepeatSlot> members(@Param("series") Long series,@Param("owner") Long owner);
}

// 아래 창구는 기록을 다뤄요. 메서드(일을 부탁하는 이름)의 By 뒤를 보고 스프링이 검색 조건을 만들어요.
interface RepeatReceipts extends JpaRepository<RepeatReceipt,Long> {
    // 회원 번호와 요청 번호가 둘 다 맞는 처리 기록을 찾아요. 없으면 처음 받는 요청으로 처리할 수 있어요.
    Optional<RepeatReceipt> findByOwnerIdAndRequestKey(Long owner,String key);
    // 이 회원이 가진 기록의 수를 세요. 서비스는 새 기록을 쓰기 전에 이미 100건인지 살펴봐요.
    long countByOwnerId(Long owner);
    // OrderByIdAsc 는 번호가 작은 순서, First 는 그중 맨 앞이에요. 한도에 닿으면 이 가장 오래된 기록을 비워요.
    Optional<RepeatReceipt> findFirstByOwnerIdOrderByIdAsc(Long owner);
}

// ====================================================================================
// 이 파일 한눈에 보기: NotificationRepository.java
// ====================================================================================
// [한마디로]
// notifications 표(알림 장부)에서 알림을 꺼내고 읽음 표시를 하는 창구예요. 리포지토리는 식당의
// 창고 담당 같은 거예요. 주방(서비스)이나 직원(컨트롤러)이 "이 회원의 알림 주세요" 하면 장부에서
// 찾아 줘요.
//
// [왜 필요한가요]
// 이 창구가 없으면 알림을 장부에서 꺼내 종 버튼에 보여 줄 수 없고, 읽음 표시도 남길 수 없어요.
//
// [사이트에서 언제 실행되나요]
// 종 버튼 목록이 열릴 때와, 화면이 1분마다 "안 읽은 알림이 몇 개인지" 물을 때 실행돼요.
// 목록을 열면 화면이 읽음 표시를 요청해서 markRead 도 불려요.
//
// [앞뒤로 이어지는 파일]
// NotificationController, ReminderService → 이 파일 → Notification(장부의 한 줄)
//
// [이 파일에 나오는 낯선 말]
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요. 메서드 이름을
//   규칙대로 지으면 스프링이 SQL 을 대신 만들어 줘요.
// - 인터페이스: "이런 일을 할 수 있어야 한다"는 약속 목록이에요. 실제 코드는 스프링이 만들어 줘요.
// - SQL: DB 에 "꺼내 줘", "넣어 줘"라고 말할 때 쓰는 언어예요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면
//   전부 없던 일이 돼요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.notification 폴더(패키지)에 있어요. 알림에 관한 파일을 모아 둔 곳이에요.
package com.planner.notification;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Collection: 여러 값을 담는 상자 (자바 기본 도구). 아래 ids 가 이 모양이에요.
// - Pageable: "몇 개만 가져와 주세요"를 담은 값. 목록의 개수 제한에 써요.
// - JpaRepository: 기본 꺼내기·저장하기가 미리 갖춰진 창구 틀
// - Modifying: "이 질의는 꺼내는 것이 아니라 장부를 고친다"는 이름표
// - Query: 메서드에 SQL 비슷한 질의를 직접 적는 이름표
// - Param: 메서드가 받은 값을 질의 안의 :이름 자리에 넣는 이름표
// - Transactional: 위에서 말한 "한 묶음" 이름표
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

// notifications 표에서 읽고 쓰는 창구. 모든 메서드가 회원 번호를 받아서 그 회원의 알림만 다룬다
//
// (문법) JpaRepository<Notification, Long> 은 "다루는 카드는 Notification 이고, 기본 키(번호)의
// 종류는 Long(큰 정수)"이라는 뜻이에요. 이렇게 적기만 해도 저장(save)과 번호로 찾기(findById)
// 같은 기본 일이 자동으로 생겨요. 그래서 이 파일에는 메서드 이름만 있고 몸통({ })이 없어요.
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    // 한 회원의 알림 최근 30개 (새것부터). 자동 테스트가 알림을 확인할 때 쓴다
    //
    // 이름이 곧 질의예요. 스프링이 이름을 읽어서 SQL 을 만들어요.
    // Top30 = 위에서 30개, ByUserId = 회원 번호가 같은 것, OrderByIdDesc = 번호가 큰 것(새것)부터.
    List<Notification> findTop30ByUserIdOrderByIdDesc(Long userId);

    // 종 버튼 목록에 보여 줄 알림: 안 읽은 것을 먼저(새것부터), 그다음 읽은 것(새것부터). 개수는 pageable 이 정한다.
    // 안 읽은 알림이 30개를 넘어도, 목록을 열 때마다 아직 못 본 것부터 보인다
    //
    // @Query 안의 글은 SQL 과 비슷한 질의예요. 읽는 법은 이래요.
    // - n 은 알림 카드 하나를 가리키는 이름이에요.
    // - where n.userId = :userId : 내 회원 번호의 알림만 골라요. :userId 자리에는 아래 @Param 으로
    //   받은 값이 들어가요.
    // - order by case when n.readAt is null then 0 else 1 end : 안 읽은 것(읽은 시각이 비어 있음)에
    //   0, 읽은 것에 1 을 붙여서 0 이 먼저 오게 정렬해요.
    // - n.id desc : 같은 0 끼리, 1 끼리는 번호가 큰(새) 것부터 정렬해요.
    // (문법) 큰따옴표 두 덩어리를 + 로 이은 것은 긴 글을 두 줄로 나눠 적은 것뿐이에요.
    @Query("select n from Notification n where n.userId = :userId"
            + " order by case when n.readAt is null then 0 else 1 end, n.id desc")
    List<Notification> findForBell(@Param("userId") Long userId, Pageable pageable);

    // 한 회원의 안 읽은 알림 수
    //
    // 이름 읽기: countBy = 개수를 세요 / UserId = 회원 번호가 같고 / ReadAtIsNull = 읽은 시각이 비어 있는 것.
    // 이 질의가 위 Notification.java 의 idx_notifications_user_read 색인을 써서 빨리 세요.
    long countByUserIdAndReadAtIsNull(Long userId);

    // 화면이 실제로 받아서 보여 준 알림(ids)만 읽음으로 바꾼다. 남의 알림 번호가 섞여 있어도 내 것만 바뀐다.
    // 목록에 들지 못해 보지 못한 알림이나, 목록을 받아 간 뒤에 새로 생긴 알림은 그대로 "안 읽음"으로 남는다
    //
    // @Modifying: 이 질의는 꺼내기가 아니라 장부의 내용을 고친다는 표시예요. 이게 없으면 스프링이
    // 고치는 질의를 받아들이지 않아요.
    // @Transactional: 고치는 일을 한 묶음으로 처리해요. 중간에 실패하면 없던 일이 돼요.
    // 질의 읽기: update 는 "고쳐요", set n.readAt = :now 는 "읽은 시각을 지금으로"예요.
    // 조건 세 가지가 모두 맞는 줄만 고쳐요.
    // - n.userId = :userId : 내 알림일 것 (남의 알림 번호가 섞여도 여기서 걸러져요)
    // - n.readAt is null : 아직 안 읽은 것일 것 (이미 읽은 시각을 덮어쓰지 않아요)
    // - n.id in :ids : 화면이 보내 준 번호 목록 안에 있을 것
    @Modifying
    @Transactional
    @Query("update Notification n set n.readAt = :now"
            + " where n.userId = :userId and n.readAt is null and n.id in :ids")
    // 돌려주는 int 는 실제로 읽음으로 바뀐 줄 수예요.
    int markRead(@Param("userId") Long userId, @Param("ids") Collection<Long> ids, @Param("now") LocalDateTime now);

}

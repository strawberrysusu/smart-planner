package com.planner.notification;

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
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    // 한 회원의 알림 최근 30개 (새것부터). 자동 테스트가 알림을 확인할 때 쓴다
    List<Notification> findTop30ByUserIdOrderByIdDesc(Long userId);

    // 종 버튼 목록에 보여 줄 알림: 안 읽은 것을 먼저(새것부터), 그다음 읽은 것(새것부터). 개수는 pageable 이 정한다.
    // 안 읽은 알림이 30개를 넘어도, 목록을 열 때마다 아직 못 본 것부터 보인다
    @Query("select n from Notification n where n.userId = :userId"
            + " order by case when n.readAt is null then 0 else 1 end, n.id desc")
    List<Notification> findForBell(@Param("userId") Long userId, Pageable pageable);

    // 한 회원의 안 읽은 알림 수
    long countByUserIdAndReadAtIsNull(Long userId);

    // 화면이 실제로 받아서 보여 준 알림(ids)만 읽음으로 바꾼다. 남의 알림 번호가 섞여 있어도 내 것만 바뀐다.
    // 목록에 들지 못해 보지 못한 알림이나, 목록을 받아 간 뒤에 새로 생긴 알림은 그대로 "안 읽음"으로 남는다
    @Modifying
    @Transactional
    @Query("update Notification n set n.readAt = :now"
            + " where n.userId = :userId and n.readAt is null and n.id in :ids")
    int markRead(@Param("userId") Long userId, @Param("ids") Collection<Long> ids, @Param("now") LocalDateTime now);

}

package com.planner.notification;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

// notifications 표에서 읽고 쓰는 창구. 모든 메서드가 회원 번호를 받아서 그 회원의 알림만 다룬다
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    // 한 회원의 알림 최근 30개 (새것부터)
    List<Notification> findTop30ByUserIdOrderByIdDesc(Long userId);

    // 한 회원의 안 읽은 알림 수
    long countByUserIdAndReadAtIsNull(Long userId);

    // 한 회원의 안 읽은 알림 중 번호가 upToId 이하인 것을 전부 읽음으로 바꾼다.
    // 화면이 목록을 받아 간 뒤에 새로 생긴 알림까지 읽음이 되지 않도록 "어디까지 봤는지"를 같이 받는다
    @Modifying
    @Transactional
    @Query("update Notification n set n.readAt = :now"
            + " where n.userId = :userId and n.readAt is null and n.id <= :upToId")
    int markRead(@Param("userId") Long userId, @Param("upToId") Long upToId, @Param("now") LocalDateTime now);

}

package com.planner.calendar.repeat;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface RepeatSlots extends JpaRepository<RepeatSlot,Long> {
    @Query("select x.seriesKey from RepeatSlot x where x.schedule.id=:id and x.schedule.userId=:owner")
    Optional<Long> series(@Param("id") Long id,@Param("owner") Long owner);

    @Query("select x from RepeatSlot x join fetch x.schedule where x.seriesKey=:series and x.schedule.userId=:owner order by x.slotDate")
    List<RepeatSlot> members(@Param("series") Long series,@Param("owner") Long owner);
}

interface RepeatReceipts extends JpaRepository<RepeatReceipt,Long> {
    Optional<RepeatReceipt> findByOwnerIdAndRequestKey(Long owner,String key);
    long countByOwnerId(Long owner);
    Optional<RepeatReceipt> findFirstByOwnerIdOrderByIdAsc(Long owner);
}

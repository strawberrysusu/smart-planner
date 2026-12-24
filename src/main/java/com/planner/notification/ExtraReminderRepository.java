package com.planner.notification;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ExtraReminderRepository extends JpaRepository<ExtraReminder, Long> {
    List<ExtraReminder> findByScheduleIdOrderByMinutesDesc(Long scheduleId);

    java.util.Optional<ExtraReminder> findByScheduleIdAndMinutes(Long scheduleId, int minutes);

    boolean existsByScheduleIdAndMinutes(Long scheduleId, int minutes);

    void deleteByScheduleIdAndMinutes(Long scheduleId, int minutes);

    interface Candidate {
        Long getId();
        Long getUserId();
        Long getScheduleId();
    }

    // Split date/time comparisons are portable across MySQL and H2. Query only the
    // rolling delivery window (now, now + lead], and skip receipts already in the bell.
    @Query("""
        select r.id as id, s.userId as userId, s.id as scheduleId
        from ExtraReminder r join r.schedule s
        where r.minutes = :minutes and r.id > :after
          and exists (select u.id from User u where u.id = s.userId and u.deletionRequestedAt is null)
          and (s.remindMinutes is null or s.remindMinutes <> r.minutes)
          and (r.skippedDate is null or r.skippedDate <> s.scheduleDate or r.skippedTime <> s.startTime)
          and s.scheduleDate between :today and :last
          and (r.minutes = com.planner.calendar.Schedule.MIDNIGHT or
               ((s.scheduleDate > :today or s.startTime > :time)
                and (s.scheduleDate < :last or s.startTime <= :through)))
          and not exists (select n.id from Notification n where n.scheduleId = s.id
                  and n.occurrenceDate = s.scheduleDate and n.occurrenceTime = s.startTime and n.leadMinutes = r.minutes)
        order by r.id
        """)
    List<Candidate> candidates(int minutes, long after, LocalDate today, LocalTime time,
            LocalDate last, LocalTime through, Pageable limit);
}

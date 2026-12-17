package com.planner.maintenance;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.account.AccountDeletionService;
import com.planner.auth.PersistentLoginService;
import com.planner.calendar.trash.TrashService;

// 보관 기간이 지난 자료를 작은 묶음으로 지운다. 오늘 해야 할 일은 먼저 끝내고 오래된 것만 정리한다.
@Service
public class RetentionService {

    private static final Logger log = LoggerFactory.getLogger(RetentionService.class);
    public static final int BATCH_SIZE = 500;

    private final AccountDeletionService accounts;
    private final TrashService trash;
    private final PersistentLoginService devices;
    private final JdbcTemplate db;
    private final Clock clock;
    private final int readNotificationDays;
    private final int unreadNotificationDays;
    private final int activityDays;

    public RetentionService(AccountDeletionService accounts, TrashService trash, PersistentLoginService devices,
            JdbcTemplate db, Clock clock,
            @Value("${planner.retention.read-notifications-days:90}") int readNotificationDays,
            @Value("${planner.retention.unread-notifications-days:180}") int unreadNotificationDays,
            @Value("${planner.retention.activity-days:365}") int activityDays) {
        this.accounts = accounts;
        this.trash = trash;
        this.devices = devices;
        this.db = db;
        this.clock = clock;
        this.readNotificationDays = Math.max(0, readNotificationDays);
        this.unreadNotificationDays = Math.max(0, unreadNotificationDays);
        this.activityDays = Math.max(0, activityDays);
    }

    public record Report(int accounts, int trashSchedules, int notifications, int activityLogs, int expiredDevices) {
    }

    @Scheduled(cron = "${planner.retention.cron:0 30 4 * * *}", zone = "Asia/Seoul")
    @Transactional
    public Report run() {
        LocalDateTime now = LocalDateTime.now(clock);
        int purgedAccounts = accounts.purgeDue();
        int purgedTrash = trash.purgeExpired();
        int purgedNotifications = purgeNotifications(now);
        int purgedActivity = purgeActivity(now);
        int expiredDevices = devices.purgeExpired();
        Report report = new Report(purgedAccounts, purgedTrash, purgedNotifications, purgedActivity, expiredDevices);
        if (purgedAccounts + purgedTrash + purgedNotifications + purgedActivity + expiredDevices > 0) {
            log.info("보관 기간 정리: 계정 {}개, 휴지통 일정 {}개, 알림 {}개, 활동 기록 {}개, 만료 기기 {}개",
                    purgedAccounts, purgedTrash, purgedNotifications, purgedActivity, expiredDevices);
        }
        return report;
    }

    int purgeNotifications(LocalDateTime now) {
        LocalDateTime readCutoff = now.minusDays(readNotificationDays);
        LocalDateTime unreadCutoff = now.minusDays(unreadNotificationDays);
        List<Long> old = db.queryForList("""
                select id from notifications
                 where (read_at is not null and created_at < ?)
                    or (read_at is null and created_at < ?)
                 order by id limit ?
                """, Long.class, readCutoff, unreadCutoff, BATCH_SIZE);
        int removed = deleteByIds("delete from notifications where id = ?", old);
        List<Long> orphans = db.queryForList("""
                select n.id from notifications n
                 where (n.task_id is not null and not exists (select 1 from tasks t where t.id = n.task_id))
                    or (n.schedule_id is not null and not exists (select 1 from schedules s where s.id = n.schedule_id))
                 order by n.id limit ?
                """, Long.class, BATCH_SIZE);
        return removed + deleteByIds("delete from notifications where id = ?", orphans);
    }

    int purgeActivity(LocalDateTime now) {
        LocalDateTime cutoff = now.minusDays(activityDays);
        List<Long> old = db.queryForList(
                "select id from activity_logs where created_at < ? order by id limit ?",
                Long.class, cutoff, BATCH_SIZE);
        return deleteByIds("delete from activity_logs where id = ?", old);
    }

    private int deleteByIds(String sql, List<Long> ids) {
        int removed = 0;
        for (Long id : ids) {
            removed += db.update(sql, id);
        }
        return removed;
    }

}

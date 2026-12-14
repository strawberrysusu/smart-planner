package com.planner.notification;

import java.time.Clock;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 1분마다 알림을 처리하는 작업. 서버가 켜져 있는 동안 매 분 0초에 실행된다.
// 실제 일은 ReminderService 가 하고, 여기는 "지금 시각"을 재서 넘겨 주기만 한다.
// 서버 설정 planner.reminders.enabled=false 면 이 작업이 아예 만들어지지 않는다 (자동 테스트에서 끄려고 둔 스위치)
@Component
@ConditionalOnProperty(name = "planner.reminders.enabled", havingValue = "true", matchIfMissing = true)
public class ReminderJob {

    private static final Logger log = LoggerFactory.getLogger(ReminderJob.class);

    private final ReminderService reminderService;
    private final TaskReminderService taskReminderService;
    private final Clock clock;

    public ReminderJob(ReminderService reminderService, TaskReminderService taskReminderService, Clock clock) {
        this.reminderService = reminderService;
        this.taskReminderService = taskReminderService;
        this.clock = clock;
    }

    // "0 * * * * *" = 초 0, 매 분, 매 시, 매일, 매월, 모든 요일
    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void run() {
        LocalDateTime now = LocalDateTime.now(clock);
        // 한쪽이 크게 실패해도 다른 쪽 알림은 이번 분에 그대로 나가게 따로 부른다.
        // (한 할 일·일정에서 생긴 문제는 각 서비스가 스스로 건너뛰고, 여기까지 오는 것은 DB 같은 큰 문제다)
        try {
            reminderService.sendDueReminders(now);
        } catch (RuntimeException e) {
            log.warn("일정 알림을 처리하지 못했습니다.", e);
        }
        try {
            taskReminderService.sendDueTaskReminders(now);
        } catch (RuntimeException e) {
            log.warn("할 일 마감 알림을 처리하지 못했습니다.", e);
        }
    }

}

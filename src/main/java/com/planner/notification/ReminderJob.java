package com.planner.notification;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// 1분마다 알림을 처리하는 작업. 서버가 켜져 있는 동안 매 분 0초에 실행된다.
// 실제 일은 ReminderService 가 하고, 여기는 "지금 시각"을 재서 넘겨 주기만 한다.
// 서버 설정 planner.reminders.enabled=false 면 이 작업이 아예 만들어지지 않는다 (자동 테스트에서 끄려고 둔 스위치)
@Component
@ConditionalOnProperty(name = "planner.reminders.enabled", havingValue = "true", matchIfMissing = true)
public class ReminderJob {

    private final ReminderService reminderService;
    private final Clock clock;

    public ReminderJob(ReminderService reminderService, Clock clock) {
        this.reminderService = reminderService;
        this.clock = clock;
    }

    // "0 * * * * *" = 초 0, 매 분, 매 시, 매일, 매월, 모든 요일
    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void run() {
        reminderService.sendDueReminders(LocalDateTime.now(clock));
    }

}

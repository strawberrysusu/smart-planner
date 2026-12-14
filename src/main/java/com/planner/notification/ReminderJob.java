// ====================================================================================
// 이 파일 한눈에 보기: ReminderJob.java
// ====================================================================================
// [한마디로]
// 1분마다 저절로 깨어나서 "알릴 때가 된 일정 있나요?" 하고 확인을 시작시키는 알람 시계예요.
// 식당으로 치면 1분마다 울리는 타이머예요. 타이머는 울리기만 하고, 실제 확인은 주방(ReminderService)이 해요.
//
// [왜 필요한가요]
// 서버는 시키지 않으면 아무것도 하지 않아요. 이 시계가 없으면 일정 시작이 다가와도 알림이
// 만들어지지 않아요.
//
// [사이트에서 언제 실행되나요]
// 사용자가 무엇을 누르지 않아도, 서버가 켜져 있는 동안 매 분 0초에 저절로 실행돼요.
//
// [앞뒤로 이어지는 파일]
// 스프링의 시간 알림 기능(config 폴더의 TimeConfig 가 켬) → 이 파일의 run 메서드
// → ReminderService 의 sendDueReminders
//
// [이 파일에 나오는 낯선 말]
// - 스프링: 자바로 서버를 만들 때 쓰는 프레임워크예요. 공통 일을 대신 해 줘요.
// - 어노테이션: @ 로 시작하는 이름표예요. 붙이면 스프링이 보고 알아서 처리해 줘요.
// - @Component: "이 클래스의 객체를 스프링이 하나 만들어서 보관해 달라"는 이름표예요.
// - 주입(생성자 주입): 필요한 객체를 우리가 new 로 만들지 않고, 스프링이 생성자에 넣어 주는 것이에요.
// - 프로퍼티(설정): application.properties 같은 설정 파일에 적는 "이름=값" 한 줄이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.notification 폴더(패키지)에 있어요. 알림에 관한 파일을 모아 둔 곳이에요.
package com.planner.notification;

// [가져오기(import)]
// - Clock: "지금 몇 시인가"를 알려 주는 시계 (자바 기본 도구)
// - LocalDateTime: 날짜와 시각을 함께 담는 자바 기본 도구
// - ConditionalOnProperty: "설정이 이럴 때만 만들어라"는 이름표
// - Scheduled: "정해진 때마다 이 메서드를 실행해라"는 이름표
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
//
// @Component: 스프링이 서버를 켤 때 이 클래스의 객체를 하나 만들어 보관해요.
// @ConditionalOnProperty(...): "설정 planner.reminders.enabled 가 true 일 때만 만들어라"는 뜻이에요.
// - matchIfMissing = true : 그 설정이 아예 없으면 true 로 보고 만들어요. 평소에는 켜져 있어요.
// 자동 테스트에서는 설정에 false 를 적어 두는데, 안 그러면 테스트 중에 1분마다 알림 작업이
// 혼자 끼어들어서 결과가 흔들리기 때문이에요.
@Component
@ConditionalOnProperty(name = "planner.reminders.enabled", havingValue = "true", matchIfMissing = true)
public class ReminderJob {

    private static final Logger log = LoggerFactory.getLogger(ReminderJob.class);

    // 실제 일을 하는 주방(서비스)이에요. 이 시계는 주방을 깨우기만 해요.
    private final ReminderService reminderService;
    // 마감이 가까운 할 일의 알림을 만드는 곳이에요. 일정 알림과 따로 불러요.
    private final TaskReminderService taskReminderService;
    // 지금이 몇 시인지 알려 주는 시계예요. 직접 시스템 시간을 읽지 않고 이 시계를 받아 쓰면
    // 테스트에서 가짜 시각을 끼울 수 있어요.
    private final Clock clock;

    // 스프링이 세 객체를 찾아서 넣어 줘요(생성자 주입). 받은 것을 위의 칸에 보관해요.
    public ReminderJob(ReminderService reminderService, TaskReminderService taskReminderService, Clock clock) {
        this.reminderService = reminderService;
        this.taskReminderService = taskReminderService;
        this.clock = clock;
    }

    // "0 * * * * *" = 초 0, 매 분, 매 시, 매일, 매월, 모든 요일
    //
    // @Scheduled: 스프링이 이 표시를 보고 정해진 때마다 아래 메서드를 대신 불러 줘요.
    // cron 은 시각을 적는 약속된 글이에요. 여섯 칸이 초, 분, 시, 일, 월, 요일이고 * 는 "아무 때나"예요.
    // 그래서 초만 0 으로 정하고 나머지는 모두 *, 곧 "매 분 0초마다"예요.
    // zone = "Asia/Seoul" 은 한국 시간 기준으로 재라는 뜻이에요.
    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void run() {
        // 지금 시각(한국 시간)을 한 번만 재서 두 서비스에 넘겨요.
        LocalDateTime now = LocalDateTime.now(clock);
        // 한쪽이 크게 실패해도 다른 쪽 알림은 이번 분에 그대로 나가게 따로 불러요.
        // (한 할 일·일정에서 생긴 문제는 각 서비스가 스스로 건너뛰고, 여기까지 오는 것은 DB 같은 큰 문제예요)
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

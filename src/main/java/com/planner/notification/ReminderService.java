package com.planner.notification;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.planner.user.UserRepository;
import com.planner.config.TimeConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;

@Service
public class ReminderService {

    // M과 d는 월과 일, HH는 24시간제 시, mm은 분이에요. 1월 2일 오전 9시면 1월 2일 09:00이 돼요.
    private static final DateTimeFormatter SCHEDULE_TIME = DateTimeFormatter.ofPattern("M월 d일 HH:mm", Locale.ROOT);

    // 서버 기록(로그)을 남기는 도구예요. 이 클래스 이름으로 남겨서 어디서 쓴 기록인지 알 수 있어요.
    // (문법) static final 은 객체마다 따로 만들지 않고 하나만 두며, 한 번 정하면 바꿀 수 없다는 뜻이에요.
    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);

    // 한 번에 읽어 오는 일정 수예요. 더 있으면 같은 차례 안에서 이어서 읽어요.
    // 한꺼번에 다 읽으면 서버가 무거워지니 200개씩 끊어 읽어요.
    static final int BATCH_SIZE = 200;
    // 기본 알림을 최대 50번, 추가 알림은 분 수별로 각각 최대 50번 읽어요. 한 묶음이 200건이니
    // 각각 최대 1만 건을 살펴봐요. 한 번 실행한 작업이 끝없이 반복되지 않도록 한도를 둬요.
    private static final int MAX_ROUNDS = 50;

    // 일정 표(schedules)를 읽고 고치는 창고 담당이에요.
    private final ScheduleRepository scheduleRepository;
    // 알림 표(notifications)에 알림을 적어 넣는 창고 담당이에요.
    private final NotificationRepository notificationRepository;
    private final ReminderDeliveryService delivery;
    // 일정마다 여러 개를 고를 수 있는 추가 알림 설정을 읽어요.
    private final ExtraReminderRepository extras;
    // "이 안의 일은 전부 되거나 전부 안 된다"를 코드 안에서 직접 정할 때 쓰는 도구예요 (@Transactional 과 같은 일).
    private final TransactionTemplate transaction;

    private final UserRepository users;

    public ReminderService(UserRepository users, ScheduleRepository scheduleRepository, NotificationRepository notificationRepository,
            ReminderDeliveryService delivery, TransactionTemplate transaction,
            ExtraReminderRepository extras) {
        this.users = users;
        // (문법) this.칸 = 받은 값; 은 "받은 값을 이 객체의 칸에 넣는다"예요.
        this.extras = extras;
        this.scheduleRepository = scheduleRepository;
        this.notificationRepository = notificationRepository;
        this.delivery = delivery;
        this.transaction = transaction;
    }

    // ------------------------------------------------------------------------------
    // sendDueReminders: 알릴 때가 된 일정들을 처리하기
    // ------------------------------------------------------------------------------
    // [하는 일] 알릴 때가 된 일정마다 알림을 만들어 저장하고, 그다음 메일을 보내요.
    // [언제 불리나요] 서버가 켜져 있는 동안 ReminderJob 이 1분마다 불러요.
    //   테스트는 now 에 정해 둔 시각을 넣어서 불러요.
    // [받는 것] now = 지금으로 볼 시각 (예: 2026-12-11 13:50)
    // [돌려주는 것] 새로 만든 알림 수 (정수)
    // [예로 따라가 보기]
    //   14:00 치과 일정의 알릴 시각이 13:50 이고, 지금이 13:50 이라면
    //   1) 이미 시작한 일정의 밀린 알림부터 "처리했다"고 표시해서 치워요.
    //   2) 알릴 때가 된 일정으로 치과가 읽혀요.
    //   3) 치과 일정에 표시를 남기고 알림("일정 알림 · 12월 9일 14:00 치과")을 저장해요.
    //   4) 추가 알림도 확인해요. 같은 회의의 '10분 전'이 기본과 겹쳐도 하나만 남아요.
    //   5) 메일을 켜 둔 회원이라면 발송 조건을 한 번 더 확인하고 메일도 보내요.
    public int sendDueReminders(LocalDateTime now) {
        // 0단계. 이미 시작한 일정의 밀린 알림은 알리지 않고 한 문장으로 "처리했다"고 표시해요.
        // 예전에는 한 차례에 200개만, 알릴 시각이 이른 것부터 처리했어요. 그래서 지난 알림이
        // 쌓이면(일부러 많이 넣으면) 작업이 그것만 처리하다가 다른 사람의 알림이 늦거나
        // 시작 시각을 넘겨 빠졌어요 (독립 리뷰 E3). 지금 방식은 DB 에 한 번 말하는 것으로 끝나요.
        // 세 값은 "지금 시각", "오늘 날짜", "지금 시각(시분초)"이에요. 돌려주는 값은 표시를 남긴 일정 수예요.
        int skipped = scheduleRepository.markStartedAsReminded(now, now.toLocalDate(), now.toLocalTime());
        // 표시를 남긴 일정이 있을 때만 서버 기록(로그)에 한 줄 남겨요. {} 자리에 숫자가 들어가요.
        if (skipped > 0) {
            log.info("이미 시작한 일정의 알림 {}개는 알리지 않고 처리했습니다.", skipped);
        }

        int created = 0;
        Set<Long> seen = new HashSet<>();
        // 최대 MAX_ROUNDS 번까지 반복해요. 한 바퀴(round)마다 일정을 BATCH_SIZE 개씩 읽어요.
        for (int round = 0; round < MAX_ROUNDS; round++) {
            // 아직 처리하지 않았고 알릴 시각이 now 이하인 일정을 알릴 시각이 이른 것부터 200개 가져와요.
            List<Schedule> due = scheduleRepository.findDueReminders(now, PageRequest.of(0, BATCH_SIZE));
            // 처리하다 오류가 난 일정은 표시가 남지 않아 다시 읽히므로, 이번 차례에 이미 본 것은 건너뛰어요.
            // (문법) .stream().filter(...) 는 목록에서 조건에 맞는 것만 남겨요. schedule -> ... 는 이름 없는 짧은 메서드(람다)예요.
            // seen.add(번호) 는 처음 보는 번호면 적어 두고 true, 이미 있으면 false 를 돌려줘요.
            List<Schedule> fresh = due.stream().filter(schedule -> seen.add(schedule.getId())).toList();
            // 새로 볼 일정이 하나도 없으면 더 할 일이 없으니 반복을 끝내요.
            if (fresh.isEmpty()) {
                break;
            }
            // 새로 본 일정을 하나씩 처리해요.
            for (Schedule schedule : fresh) {
                try {
                    Notification one = remindOne(schedule, now);
                    if (one != null) {
                        created++;
                    }
                } catch (RuntimeException e) {
                    // 한 일정에서 문제가 생겨도 나머지 일정은 계속 처리해요.
                    log.warn("일정 {}번의 알림을 처리하지 못했습니다.", schedule.getId(), e);
                }
            }
            // 읽어 온 것이 200개보다 적으면 더 남은 일정이 없다는 뜻이니 반복을 끝내요.
            if (due.size() < BATCH_SIZE) {
                break;
            }
        }
        created += collectExtraReminders(now);
        if (created > 0) {
            log.info("알림 {}개를 만들었습니다.", created);
        }

        delivery.sendDue(now);
        return created;
    }

    private Notification remindOne(Schedule schedule, LocalDateTime now) {
        // 아래 묶음 안의 일은 전부 되거나 전부 안 돼요. 중간에 문제가 나면 표시도 알림도 없던 일이 돼요.
        // (문법) status -> { ... } 는 람다예요. 묶음 안에서 할 일을 적고, return 한 값이 execute 의 결과로 나와요.
        return transaction.execute(status -> {
            // 먼저 일정 한 줄을 잠근 채 다시 읽어요. 수정, 휴지통 이동, 설정 변경, 기본·추가 알림이
            // 같은 줄을 잠가서 앞 작업이 끝난 뒤의 상태를 봐요. 처음 후보를 읽고 회원이 제목만
            // 고쳤다면 여기서 최신 제목으로 바꿔 읽게 돼요. 일정이 없어졌다면 orElse(null)이 null을 줘요.
            Schedule current = scheduleRepository.findByIdAndUserIdForUpdate(schedule.getId(), schedule.getUserId())
                    .orElse(null);
            // 없거나, 이미 처리했거나, 기본을 껐거나, 알릴 시각을 바꿨다면 이 후보는 건너뛰어요.
            // ||는 '또는'이에요. 첫 조건이 참이면 나머지를 안 보므로 null에서 값을 꺼내지 않아요.
            if (current == null || current.getRemindedAt() != null || current.getRemindMinutes() == null
                    || !schedule.getRemindAt().equals(current.getRemindAt())) {
                return null;
            }
            // 표시를 남기는 데 성공한 쪽(1)만 다음으로 가요.
            // 0이면 다른 쪽이 이미 처리했거나 일정 시각이 바뀐 것이에요.
            if (scheduleRepository.markReminded(schedule.getId(), schedule.getRemindAt(), now) == 0) {
                return null;
            }
            // 기본 알림이므로 마지막에 false를 넘겨요. 실제 종에 넣는 일은 추가 알림과 공유해요.
            return record(current, current.getRemindMinutes(), now, false);
        });
    }

    private int collectExtraReminders(LocalDateTime now) {
        int created = 0;
        for (int minutes : Schedule.REMIND_CHOICES) {
            LocalDateTime until = now.plusMinutes(minutes);
            // after는 마지막으로 읽은 추가 설정 번호예요. 분 수가 바뀔 때마다 0부터 시작해요.
            long after = 0;
            for (int round = 0; round < MAX_ROUNDS; round++) {
                // var는 오른쪽 결과를 보고 자바가 값의 종류를 알아내게 해요. 여기서는 후보 목록이에요.
                // 처리한 건은 다음 조회에서 사라져요. '두 번째 200건'을 달라고 하면 중간 200건이 빠질 수 있어요.
                // 그래서 after보다 큰 번호 중 첫 묶음(PageRequest.of의 0)을 달라고 해요.
                var batch = extras.candidates(minutes, after, now.toLocalDate(), now.toLocalTime(),
                        until.toLocalDate(), until.toLocalTime(), PageRequest.of(0, BATCH_SIZE));
                for (var item : batch) {
                    // 성공 여부와 상관없이 읽은 번호를 기억해요. 한 건에 문제가 있어도 뒤로 갈 수 있어요.
                    after = item.getId();
                    try {
                        Notification one = transaction.execute(status -> {
                            // 한 건마다 따로 DB 작업을 묶어요. 기본 알림을 만들 때와 같은 일정 줄을 잠가요.
                            Schedule current = scheduleRepository.findByIdAndUserIdForUpdate(
                                    item.getScheduleId(), item.getUserId()).orElse(null);
                            // 후보를 읽은 뒤 삭제됐거나 기본 알림과 겹치거나 알릴 때가 뒤로 밀렸다면 멈춰요.
                            // 마지막 조건은 그 설정이 아직 있고 복원 때 건너뛰지 않기로 한 경우만 통과시켜요.
                            // map은 값이 있을 때만 괄호 안을 계산하고, 없으면 orElse(false)가 false를 줘요.
                            // 그 앞의 !가 결과를 뒤집어, 통과하지 못한 경우 아래 return null로 가게 해요.
                            if (current == null || Integer.valueOf(minutes).equals(current.getRemindMinutes())
                                    || current.getStartAt().minusMinutes(minutes).isAfter(now)
                                    || !extras.findByScheduleIdAndMinutes(current.getId(), minutes)
                                            .map(rule -> !rule.skipped(current)).orElse(false)) {
                                return null;
                            }
                            // 마지막 true는 '이번 것은 추가 알림'이라는 표시예요.
                            return record(current, minutes, now, true);
                        });
                        if (one != null) created++;
                    } catch (RuntimeException e) {
                        // 이 한 건의 실패만 기록해요. 처리 기록이 없다면 다음 실행 때 다시 후보가 될 수 있어요.
                        log.warn("일정 {}번의 추가 알림을 처리하지 못했습니다.", item.getScheduleId(), e);
                    }
                }
                // 한 묶음을 다 채우지 못했다면 이 분 수에서 더 읽을 것이 없으니 다음 분 수로 넘어가요.
                if (batch.size() < BATCH_SIZE) break;
            }
        }
        return created;
    }

    private Notification record(Schedule current, int minutes, LocalDateTime now, boolean extra) {
        // 이미 시작했거나 같은 일정·시작일·시각·분 수로 알렸다면 새로 만들지 않아요.
        // 예를 들어 이미 하루 전 추가 알림을 받은 뒤 기본값을 하루 전으로 고쳐도 한 건만 남아요.
        if (!now.isBefore(current.getStartAt()) || notificationRepository
                .existsByScheduleIdAndOccurrenceDateAndOccurrenceTimeAndLeadMinutes(current.getId(),
                        current.getScheduleDate(), current.getStartTime(), minutes)) {
            return null;
        }
        String message = messageOf(current);
        // 같은 일정에 하루 전과 10분 전 알림을 둘 다 신청할 수 있어요.
        // 추가 알림에는 처음 선택한 설정을 붙여요. 늦게 도착해도 원래 어떤 알림인지 알 수 있어요.
        if (extra) {
            // 조건 ? A : B로 1440이면 하루, 아니면 60인지 한 번 더 확인해 1시간 또는 분으로 적어요.
            String lead = minutes == 1440 ? "하루" : minutes == 60 ? "1시간" : minutes + "분";
            message += " (" + lead + " 전 알림)";
        }
        return delivery.save(Notification.reminder(current, minutes, message, now), null);
    }

    private String messageOf(Schedule schedule) {
        var zone = users.findById(schedule.getUserId()).orElseThrow().zone();
        return "일정 알림 · " + schedule.getStartAt().atZone(TimeConfig.ZONE).withZoneSameInstant(zone).format(SCHEDULE_TIME) + " " + schedule.getTitle();
    }

}

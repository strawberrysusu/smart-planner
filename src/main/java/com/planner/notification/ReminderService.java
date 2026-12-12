// ====================================================================================
// 이 파일 한눈에 보기: ReminderService.java
// ====================================================================================
// [한마디로]
// "곧 시작하는 일정이 있어요"라고 알려 줄 때가 된 일정을 찾아서 알림을 만들고, 켜 둔 사람에게는
// 메일도 보내는 곳이에요. 식당으로 치면 주방에서 "예약 손님 곧 도착해요" 쪽지를 챙겨서
// 돌리는 직원이에요. 알림 문장을 어떻게 쓰는지도 여기서 정해요.
//
// [왜 필요한가요]
// 9시 회의에 '하루 전'과 '10분 전'을 고르면 종에는 두 건이 생겨야 해요. 하지만 자동 작업이
// 두 번 겹친다고 해서 같은 10분 전 알림이 두 개 오면 안 돼요. 그래서 언제 누구에게 어떤
// 알림을 만들었는지 DB에 남기고, 알림을 만들기 직전에 일정이 바뀌지 않았는지도 확인해요.
//
// [사이트에서 언제 실행되나요]
// 사용자가 무엇을 눌러서 도는 코드가 아니에요. 서버가 켜져 있는 동안 ReminderJob 이
// 1분마다 sendDueReminders를 불러요. 기본 알림은 일정 자체에 저장해 둔 시각을 보고,
// 추가 알림은 ExtraReminderRepository에서 '시작 몇 분 전' 설정에 맞는 일정을 찾아요.
//
// [앞뒤로 이어지는 파일]
// ReminderJob(1분마다 부름) → 이 파일 → ScheduleRepository(알릴 일정 찾기, 처리 표시),
// NotificationRepository(알림 저장), UserRepository(회원 찾기), ReminderMailer(메일 보내기)
//
// [이 파일에 나오는 낯선 말]
// - 서비스(Service): 주방이에요. 실제 규칙대로 일을 처리해요.
// - 리포지토리(Repository): 창고 담당이에요. DB(창고의 장부)에서 꺼내 오고 적어 넣어요.
// - 트랜잭션: 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면 전부 없던 일이 돼요.
// - 로그(log): 서버가 일하면서 남기는 기록이에요.
// - 예외(exception): "문제가 생겼다"는 신호예요. throw 로 보내고 try ~ catch 로 받아요.
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.notification 폴더(패키지)에 있어요. 알림을 만들고 보내는 코드를 모아 둔 곳이에요.
package com.planner.notification;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock: "지금 몇 시인가"를 알려 주는 시계예요. Duration: "10분" 같은 시간의 길이예요. (자바 기본 도구)
// - PageRequest: "한 번에 몇 개만 가져오기"를 정하는 도구예요.
// - MailException: 메일을 보내다 문제가 났을 때 나오는 예외예요.
// - TransactionTemplate: 코드 안에서 "전부 되거나 전부 안 되는 묶음"을 만드는 도구예요.
// - Logger: 서버 기록(로그)을 남기는 도구예요.
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.user.User;
import com.planner.user.UserRepository;

// 알릴 때가 된 일정을 찾아 알림을 만드는 곳이에요. ReminderJob 이 1분마다 sendDueReminders 를 불러요.
//
// 이 클래스가 지키는 규칙
// - 기본 알림은 일정에 '처리했다'는 표시(reminded_at)를 남겨요. 예전 방식으로 이미 처리한
//   일정에도 이 표시가 남아 있어요. 추가 알림은 한 일정에 여러 건이라 이 칸을 쓰지 않아요.
// - 두 경로 모두 일정 번호, 시작 날짜, 시작 시각, 몇 분 전인지를 알림에 기록해요.
//   이미 이 네 값이 같은 기록이 있으면 건너뛰어요. 제목만 바뀌어도 중복해서 울리지 않아요.
// - 서버가 늦게 켜지면 아직 시작 전인 일정에는 늦게라도 알려요. 이미 시작한 일정의
//   기본 알림은 처리 표시만 하고, 추가 알림은 처음부터 조회 대상에서 빼요.
// - 메일은 이번 차례의 알림을 DB 에 모두 저장한 다음에 보내요. 메일이 실패해도 화면 안 알림은
//   남고, 메일을 다시 보내지는 않아요.
// - 메일 한 통은 메일 서버가 느리면 몇 초씩 걸릴 수 있어요. 그래서 메일마다 보내기 직전에 시계를
//   다시 보고, 그사이 일정이 이미 시작했으면 그 메일은 보내지 않아요 (화면 안 알림은 남아요).
//
// @Service: "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요.
// 스프링이 켜질 때 이 클래스의 객체를 하나 만들어 두고, ReminderJob 이 달라고 하면 넣어 줘요.
@Service
public class ReminderService {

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
    // 회원 표에서 회원을 찾는 창고 담당이에요. 메일 주소와 메일 알림을 켰는지 볼 때 써요.
    private final UserRepository userRepository;
    // 메일을 실제로 보내는 도구예요.
    private final ReminderMailer mailer;
    // 일정마다 여러 개를 고를 수 있는 추가 알림 설정을 읽어요.
    private final ExtraReminderRepository extras;
    // "이 안의 일은 전부 되거나 전부 안 된다"를 코드 안에서 직접 정할 때 쓰는 도구예요 (@Transactional 과 같은 일).
    private final TransactionTemplate transaction;
    // 메일을 보내기 직전에 "지금"을 다시 잴 때 쓰는 시계예요 (한국 시간).
    private final Clock clock;

    // 생성자예요. 스프링이 이 클래스의 객체를 만들 때 한 번 불러요.
    // 필요한 도구들을 스프링이 찾아서 넣어 주고(주입), 아래에서 각 칸에 하나씩 넣어 둬요.
    public ReminderService(ScheduleRepository scheduleRepository, NotificationRepository notificationRepository,
            UserRepository userRepository, ReminderMailer mailer, TransactionTemplate transaction, Clock clock,
            ExtraReminderRepository extras) {
        // (문법) this.칸 = 받은 값; 은 "받은 값을 이 객체의 칸에 넣는다"예요.
        this.extras = extras;
        this.scheduleRepository = scheduleRepository;
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        // 아래도 같은 방식으로 나머지 도구를 칸에 넣어요.
        this.mailer = mailer;
        this.transaction = transaction;
        this.clock = clock;
    }

    // 알림 하나를 만든 결과예요. 메일을 보낼 때 쓰려고 필요한 것만 묶어 둔 작은 클래스(record)예요.
    // userId = 알림 받을 회원 번호, message = 알림 문장, startAt = 일정이 시작하는 시각이에요.
    // scheduleId와 lead는 메일 보내기 전 '그 일정에 그 분 수의 알림이 아직 유효한가'를 다시 볼 때 써요.
    private record Created(Long userId, Long scheduleId, int lead, String message, LocalDateTime startAt) {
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
    //   3) 치과 일정에 표시를 남기고 알림("10분 뒤 일정: ...")을 저장해요.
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

        // 1단계. 기본 알림을 200개씩 여러 번 읽어요. 이번에 보낼 화면 안 알림을 먼저 만들어요.
        // created 는 이번 차례에 만든 알림들을 모으는 목록이고, seen 은 이미 본 일정 번호를 적어 두는 메모예요.
        // (문법) List<Created> 의 < > 는 "Created 들의 목록"이라는 뜻이에요. Set 은 같은 값이 두 번 못 들어가는 모음이에요.
        List<Created> created = new ArrayList<>();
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
                // try 안에서 문제가 나면 아래 catch 가 받아요. 그래서 한 일정의 문제가 다른 일정을 막지 않아요.
                try {
                    // 일정 하나를 처리해요. 알림을 새로 만들었으면 그 내용이, 아니면 null(비어 있음)이 와요.
                    Created one = remindOne(schedule, now);
                    if (one != null) {
                        created.add(one);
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
        // 같은 목록에 추가 알림도 모아요. 여기서 created를 넘기면 아래 메서드에서 추가한 결과가
        // 바로 이 목록에 남아요. 아직 메일을 보내기 전이라 메일 서버가 느려도 종에는 알림이 들어가요.
        collectExtraReminders(now, created);
        // 알림을 하나라도 만들었으면 몇 개인지 기록해요.
        if (!created.isEmpty()) {
            log.info("알림 {}개를 만들었습니다.", created.size());
        }

        // 2단계. 그다음 메일을 보내요. 만든 알림마다 한 통씩 시도해요.
        for (Created one : created) {
            sendMail(one, now);
        }
        // 이번에 만든 알림 수를 돌려줘요.
        return created.size();
    }

    // ------------------------------------------------------------------------------
    // remindOne: 일정 하나 처리하기
    // ------------------------------------------------------------------------------
    // [하는 일] 일정 하나에 "처리했다" 표시를 남기고, 아직 시작 전이면 알림을 저장해요.
    //   알림을 새로 만들었으면 그 내용을, 아니면 null 을 돌려줘요.
    // [언제 불리나요] sendDueReminders 가 일정마다 한 번씩 불러요.
    // [받는 것] schedule = 처리할 일정, now = 지금으로 볼 시각
    private Created remindOne(Schedule schedule, LocalDateTime now) {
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

    // 추가 알림은 '몇 분 전'별로 차례를 나눠요. 예를 들어 08시 50분에 10분 전을 확인할 때는
    // 이미 시작한 일정은 빼고 09시 00분까지 시작할 일정이 대상이에요. 08시 59분 회의도 포함해요.
    // 잠깐 서버가 꺼져 있어 08시 49분에 알리지 못했을 수 있으니까요.
    private void collectExtraReminders(LocalDateTime now, List<Created> created) {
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
                        Created one = transaction.execute(status -> {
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
                        if (one != null) created.add(one);
                    } catch (RuntimeException e) {
                        // 이 한 건의 실패만 기록해요. 처리 기록이 없다면 다음 실행 때 다시 후보가 될 수 있어요.
                        log.warn("일정 {}번의 추가 알림을 처리하지 못했습니다.", item.getScheduleId(), e);
                    }
                }
                // 한 묶음을 다 채우지 못했다면 이 분 수에서 더 읽을 것이 없으니 다음 분 수로 넘어가요.
                if (batch.size() < BATCH_SIZE) break;
            }
        }
    }

    // 기본과 추가가 함께 쓰는 저장 단계예요. 위의 record Created는 자료를 묶는 자바 문법이고
    // 여기의 record(...)는 '기록한다'는 뜻으로 지은 메서드 이름이에요. 만든 결과 또는 null을 돌려줘요.
    private Created record(Schedule current, int minutes, LocalDateTime now, boolean extra) {
        // 이미 시작했거나 같은 일정·시작일·시각·분 수로 알렸다면 새로 만들지 않아요.
        // 예를 들어 이미 하루 전 추가 알림을 받은 뒤 기본값을 하루 전으로 고쳐도 한 건만 남아요.
        if (!now.isBefore(current.getStartAt()) || notificationRepository
                .existsByScheduleIdAndOccurrenceDateAndOccurrenceTimeAndLeadMinutes(current.getId(),
                        current.getScheduleDate(), current.getStartTime(), minutes)) {
            return null;
        }
        String message = messageOf(current, now);
        // 서버가 늦게 켜져 '하루 전'과 '10분 전'이 동시에 밀려 있을 수 있어요.
        // 추가 알림이 원래 시각보다 1분 이상 늦으면 '3분 뒤 일정 … (하루 전 알림)'처럼
        // 실제로 남은 시간과 처음에 고른 시간을 함께 써요. 두 건이 왜 왔는지 구별할 수 있어요.
        if (extra && !now.isBefore(current.getStartAt().minusMinutes(minutes).plusMinutes(1))) {
            // 조건 ? A : B로 1440이면 하루, 아니면 60인지 한 번 더 확인해 1시간 또는 분으로 적어요.
            String lead = minutes == 1440 ? "하루" : minutes == 60 ? "1시간" : minutes + "분";
            message += " (" + lead + " 전 알림)";
        }
        // DB에 저장할 카드와 이따가 메일을 보낼 때 쓸 묶음을 각각 만들어요.
        notificationRepository.save(Notification.reminder(current, minutes, message, now));
        return new Created(current.getUserId(), current.getId(), minutes, message, current.getStartAt());
    }

    // ------------------------------------------------------------------------------
    // sendMail: 알림 메일 보내기
    // ------------------------------------------------------------------------------
    // [하는 일] 회원이 이메일 알림을 켰고 서버가 메일을 보낼 수 있으면 메일도 보내요.
    // [언제 불리나요] sendDueReminders 의 2단계에서, 만든 알림마다 한 번씩 불러요.
    // [받는 것] one = 방금 만든 알림의 내용, now = 이번 차례의 "지금" 시각
    private void sendMail(Created one, LocalDateTime now) {
        // 서버가 메일을 보낼 수 없는 상태(설정이 없는 경우 등)면 바로 끝내요.
        if (!mailer.isAvailable()) {
            return;
        }
        // 보내기 직전에 시계를 다시 봐요. 앞의 메일들이 오래 걸려서 그사이 일정이 시작했으면
        // 이 메일은 보내지 않아요.
        LocalDateTime sendingAt = LocalDateTime.now(clock);
        // 시계가 now 보다 앞서 있으면(테스트처럼 now 를 직접 넣은 경우) now 를 기준으로 삼아요.
        if (sendingAt.isBefore(now)) {
            sendingAt = now;
        }
        // 이미 일정이 시작했으면 메일을 보내지 않아요. 화면 안 알림은 이미 저장돼 있어요.
        if (!sendingAt.isBefore(one.startAt())) {
            log.info("회원 {}번의 일정이 이미 시작해서 알림 메일은 보내지 않았습니다.", one.userId());
            return;
        }
        // 회원을 찾아서, 없거나 이메일 알림을 꺼 둔 회원이면 보내지 않아요.
        User user = userRepository.findById(one.userId()).orElse(null);
        if (user == null || !user.isEmailNotify()) {
            return;
        }
        // 앞선 메일이 늦어지는 동안 일정을 지웠거나 시작 시각을 바꿨다면 여기서 멈춰요.
        // 기본과 추가 중 한쪽에라도 이 분 수가 남아 있어야 해요. 예를 들어 10분 전이
        // 기본에도 없고 추가에서도 해제됐다면 이미 모아 둔 메일도 보내지 않아요.
        Schedule current = scheduleRepository.findByIdAndUserId(one.scheduleId(), one.userId()).orElse(null);
        if (current == null || !current.getStartAt().equals(one.startAt())
                || (!Integer.valueOf(one.lead()).equals(current.getRemindMinutes())
                    && !extras.existsByScheduleIdAndMinutes(current.getId(), one.lead()))) {
            return;
        }
        // 메일 보내기를 시도해요. 메일 서버가 거절하거나 연결이 안 되면 MailException 이 나는데,
        // 여기서 받아서 기록만 남겨요. 메일이 실패해도 화면 안 알림은 남고, 메일을 다시 보내지는 않아요.
        try {
            mailer.send(user.getEmail(), one.message());
        } catch (MailException e) {
            log.warn("회원 {}번에게 알림 메일을 보내지 못했습니다: {}", one.userId(), e.getMessage());
        }
    }

    // ------------------------------------------------------------------------------
    // messageOf: 알림 문장 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 알림 문장을 만들어요. 예: "10분 뒤 일정: 12월 9일 14:00 치과"
    //   "몇 분 뒤"는 알림을 만드는 지금부터 일정 시작까지 남은 시간이에요 (늦게 알릴 때도 맞는 말이 되게).
    // [언제 불리나요] record가 종에 알림을 저장하기 전에 불러요. 테스트에서도 바로 불러요.
    // [받는 것] schedule = 알릴 일정, now = 지금으로 볼 시각
    // [돌려주는 것] 알림 문장 (글자)
    static String messageOf(Schedule schedule, LocalDateTime now) {
        // 지금부터 일정 시작까지 남은 시간을 초로 재요.
        long seconds = Duration.between(now, schedule.getStartAt()).getSeconds();
        // 초를 분으로 바꾸되 올림해요. 59를 더하고 60으로 나누면 1초만 남아도 1분으로 세어요.
        long minutes = (seconds + 59) / 60;
        // "남은 시간 말" + " 일정: " + "월 일 시:분 제목" 순서로 글자를 이어 붙여요.
        // %02d 는 숫자를 두 자리로 맞추는 서식이에요 (9 는 09).
        return leftText(minutes) + " 일정: " + schedule.getScheduleDate().getMonthValue() + "월 "
                + schedule.getScheduleDate().getDayOfMonth() + "일 "
                + String.format("%02d:%02d", schedule.getStartTime().getHour(), schedule.getStartTime().getMinute())
                + " " + schedule.getTitle();
    }

    // ------------------------------------------------------------------------------
    // leftText: 남은 분을 말로 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 남은 분을 사람이 읽는 말로 바꿔요. 10 -> "10분 뒤", 90 -> "1시간 30분 뒤", 1440 -> "하루 뒤"
    // [언제 불리나요] messageOf 가 알림 문장 맨 앞을 만들 때 불러요.
    // [받는 것] minutes = 남은 분
    static String leftText(long minutes) {
        // 1시간이 안 되면 분만 말해요.
        if (minutes < 60) {
            return minutes + "분 뒤";
        }
        // 하루(1440분) 이상이면 "하루 뒤"로 뭉뚱그려요.
        if (minutes >= 1440) {
            return "하루 뒤";
        }
        // 시간과 남는 분으로 나눠요. 예: 90분이면 hours 는 1, rest 는 30이에요 (% 는 나눈 나머지).
        long hours = minutes / 60;
        long rest = minutes % 60;
        // 남는 분이 0이면 "2시간 뒤", 아니면 "1시간 30분 뒤"처럼 말해요.
        // (문법) 조건 ? 값A : 값B 는 "조건이 맞으면 A, 아니면 B"예요.
        return rest == 0 ? hours + "시간 뒤" : hours + "시간 " + rest + "분 뒤";
    }

}

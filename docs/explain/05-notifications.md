# 05. 일정 알림 (종 버튼과 이메일)

> 이 글의 `CalendarPage.tsx`·`MonthGrid.tsx`·`MonthNav.tsx`·`Schedule*.tsx`·`addForm.ts` 와 `src/` 바로 아래의 `DayLabelPicker.tsx` 는 앱에서 쓰지 않는 예전 화면이라 지웠어요(`ui/components/DayLabelPicker.tsx` 는 지금 화면의 다른 부품이에요). [CalendarPage.tsx 의 마지막 코드](https://github.com/strawberrysusu/smart-planner/blob/0e5e334b6517eaaacf4a6c8cf1729e7e2ff7d9cf/frontend/src/CalendarPage.tsx)에서 시작해 볼 수 있고, 아래 개발 기록의 줄 번호 링크는 각 설명을 쓸 때의 코드를 가리켜요. 지금 달력은 `PlannerApp.tsx` 에서 시작해요.

## 회의 하나에 알림을 두 번 받고 싶어요

내 달력에서 **내일 오전 9시 팀 회의**를 만들고 알림을 **10분 전**으로 골랐다고 해요.
그다음 **일정 도구 → 추가 알림**을 열고 같은 회의에 **1시간 전**도 체크해요.
그럼 내일 오전 8시와 8시 50분에 한 번씩, 같은 회의로 종에 두 건이 생겨야 해요.

먼저 두 일을 구별해 봐요. 서버는 때가 된 알림을 기록하고, 브라우저는 그 기록을 읽어 숫자를 보여 줘요.
두 쪽이 따로 움직이니까 기록을 만든 순간과 브라우저에서 숫자가 바뀌는 순간에 차이가 날 수 있어요.

### 버튼에서 자바 코드까지 찾아가요

링크로 파일을 열고 Windows는 `Ctrl+F`, Mac은 `⌘F`로 가운데 칸의 이름을 찾아보세요.

| 궁금한 것 | 찾을 이름 | 코드를 읽는 방법 |
| --- | --- | --- |
| [일정 입력 창](../../frontend/src/ui/components/EventModal.tsx)에서 고른 기본 알림 | `remindMinutes` | 화면에서 고른 ‘10분 전’을 숫자 `10`으로 바꿔요. 알림 없음은 값이 비었다는 뜻의 `null`이에요. |
| [추가 알림 화면](../../frontend/src/review/RemindersPanel.tsx)에서 누른 체크박스 | `toggle` | 1시간 전이면 주소 끝에 `60`이 붙어요. 켤 때는 `PUT`, 해제할 때는 `DELETE`를 보내요. |
| [추가 알림 설정 담당](../../src/main/java/com/planner/notification/ExtraReminderSettings.java) | `set` | 로그인한 사람의 일정인지, 새로 고른 시각이 아직 남아 있는지 확인해요. |
| [서버에서 자동으로 하는 일](../../src/main/java/com/planner/notification/ReminderJob.java) | `run` | 알림 작업이 켜져 있으면 매분 0초에 한국 시각을 읽어 알림 담당자에게 넘겨요. |
| [알림을 만드는 곳](../../src/main/java/com/planner/notification/ReminderService.java) | `sendDueReminders` | 기본 알림을 먼저 처리하고 `collectExtraReminders`에서 추가 알림도 찾아요. |
| [종 버튼](../../frontend/src/NotificationBell.tsx) | `toggle`, `showList` | 목록을 읽고 실제로 펼쳐 보인 새 알림의 번호만 모아 읽음으로 바꿔 달라고 해요. |

### 오전 8시에 어떤 값이 바뀌나요?

1. 9시에서 60분을 빼면 8시예요. 이때 10분 전 알림은 아직 기다려야 해요.
2. `record`는 일정 번호, 시작 날짜, 시작 시각, 몇 분 전인지를 대조해요. 네 값이 같은 기록이 이미 있다면 한 장 더 만들지 않아요.
3. 처음이면 [Notification](../../src/main/java/com/planner/notification/Notification.java) 한 건을 만들어요. 알림 내용과 만든 시각을 저장하고 읽은 시각은 비워 둬요.
4. 브라우저는 종을 열거나 화면이 보이는 동안 주기적으로 `GET /api/notifications`로 목록을 받아요. `GET`은 있는 정보를 읽어 달라는 요청이에요.
5. 종을 열었을 때 12번과 14번만 새 알림이었다면 읽음 요청에 그 두 번호만 담아요. [알림 창구](../../src/main/java/com/planner/notification/NotificationController.java)의 `read`는 로그인한 회원의 해당 기록만 바꾸고 남은 개수를 돌려줘요.
6. 8시 50분에는 ‘몇 분 전’이 `10`이라 8시의 `60`과 달라요. 같은 일정이어도 두 번째 기록을 만들 수 있어요.

### 알림이 예상과 다르면

- 지금이 8시 20분인데 9시 회의에 1시간 전을 새로 추가하면 이미 시간이 지났어요. `400`은 이 선택으로는 저장할 수 없다는 답이에요. 30분 전이라면 8시 30분이라 아직 가능해요.
- 종에는 왔는데 메일이 없다면 내 설정의 이메일 알림과 [메일 담당](../../src/main/java/com/planner/notification/ReminderMailer.java)의 `isAvailable`을 따로 봐요. 서버에 발송 설정이 필요해요. 메일 전송이 실패해도 종 기록은 남아요.
- 휴지통의 일정은 종 목록과 안 읽은 개수에서 빠져요. 복원하면 남은 기록은 다시 보이지만 이미 알린 시간을 새로 보내지 않아요.

### 하루를 기다리지 않고 확인해요

1. IntelliJ에서 [MultiReminderTests](../../src/test/java/com/planner/notification/MultiReminderTests.java)를 열고 `primaryAndExtrasReachExistingBellOnceEvenAcrossConcurrentRuns`를 찾아요.
2. 이 시험은 기본 10분 전과 추가 하루 전을 써요. 하루는 `1440`분이에요. `minusSeconds(1)`은 알릴 시각보다 딱 1초 앞선 때예요.
3. 메서드 옆 ▶를 눌러요. 1초 전에는 0건, 정각에 자동 작업을 두 번 같이 실행해도 1건, 기본 알림 때까지 합쳐 2건인지 확인해요.
4. [ReminderMailTests](../../src/test/java/com/planner/notification/ReminderMailTests.java)의 `failedMailKeepsTheNotificationAndIsNotRetried`는 메일 실패를 흉내 내요. 실제 받은편지함 도착 여부는 따로 확인해야 해요.

<details><summary>처음 구현할 때의 기록 펼치기</summary>

> 아래는 개발 당시의 기록이에요. 예전 화면과 줄 번호가 포함돼 있어요. 지금 코드를 찾을 때는 위의 파일과 함수 이름을 기준으로 보세요.

> **로그인 유지 업데이트:** 아래의 30분 만료 설명은 일반 세션 기준입니다. 새 로그인 화면에서 ‘이 기기에서 로그인 유지’를 켜면 일반 세션이 끝나더라도 같은 기기의 유효한 로그인 유지 쿠키로 복원합니다. 알림의 자동 조회만으로 장기 유효기간이 늘어나지는 않습니다. [현재 사용자 동작](../../README.md#로그인-유지)

일정을 넣을 때 "10분 전"처럼 알림을 고르면, 그 시각에 화면 오른쪽 위 종 버튼에 빨간 숫자가 뜹니다. 종을 누르면 "일정 알림 · 12월 9일 14:00 치과" 같은 알림 목록이 열리고, 연 순간 읽은 것으로 바뀝니다. 서버에서 메일을 켜 두었고 회원이 이메일 알림을 켰다면 같은 문장이 메일로도 갑니다.

지금까지의 기능은 전부 "사람이 버튼을 누르면 서버가 대답한다"였습니다. 알림은 다릅니다. 아무도 버튼을 누르지 않아도 서버가 스스로 1분마다 일어나서 "알릴 때가 된 일정이 있나?"를 찾아야 합니다. 이 글은 그 부분을 중심으로 설명합니다.

파일 이름과 줄 번호를 함께 누르면 그 설명을 작성할 때의 코드를 볼 수 있습니다. 같은 파일도 설명마다 버전이 다를 수 있습니다.

## 저장된 일정에 알림 여러 개 설정하기

내 일정의 **일정 도구 → 추가 알림**에서 저장한 일정을 선택합니다. 5분 전, 10분 전, 30분 전, 1시간 전, 하루 전을 조합할 수 있습니다. 예를 들어 기본 알림이 10분 전이면 하루 전만 추가하면 됩니다. 기본 알림 자체는 기존 일정 수정 화면에서 바꿉니다.

- `GET /api/schedules/{id}/extra-reminders`는 로그인한 소유자에게 `{primaryMinutes, extraMinutes}`를 돌려줍니다. `PUT` 또는 `DELETE`로 같은 경로 뒤에 `/{minutes}`를 붙이면 그 시간 하나만 추가하거나 해제합니다. 같은 요청을 재시도해도 중복 설정되지 않습니다.
- 추가 설정은 `schedule_extra_reminders`에 시작 몇 분 전인지 저장합니다. 알림 시각은 현재 일정 시작을 기준으로 판단하므로 시간 변경이 반영됩니다. 새로 생성하는 알림에는 일정 번호·시작 날짜·시각·몇 분 전인지를 함께 기록해, 같은 시각이 기본/추가에 겹치거나 서버 작업이 재실행돼도 한 번만 알립니다. 이전 버전의 기본 알림 처리 표시도 그대로 인정합니다.
- 서버가 꺼져 있었으면 시작 전인 일정만 밀린 시간을 알려 줍니다. 휴지통에 있는 동안은 발송하지 않고 이전 알림도 종 목록과 안 읽은 수에서 숨깁니다. 복원하면 이전 이력이 다시 보이지만 이미 지난 알림은 재발송하지 않습니다. 30일이 지나 일정이 영구 삭제되면 추가 설정과 해당 일정의 알림 이력도 정리합니다.

아래 흐름은 기존 **기본 알림**을 중심으로 설명합니다.

## 흐름 한눈에 보기

1. 일정을 저장할 때 "알릴 시각"을 미리 계산해서 `schedules` 표에 같이 적어 둡니다. 14:00 일정에 10분 전이면 13:50입니다.
2. 서버 안의 알림 작업이 매 분 0초에 일어나서, 알릴 시각이 지났는데 아직 처리하지 않은 일정을 찾습니다.
3. 찾은 일정마다 `notifications` 표에 알림 한 줄을 넣고, 일정에는 "처리했다"는 표시를 남깁니다.
4. 화면의 종 버튼은 1분마다 서버에 "안 읽은 알림 몇 개야?"를 묻고 숫자를 바꿉니다.

서버가 화면에 먼저 말을 걸 수는 없어서(웹은 화면이 물어야 서버가 대답하는 구조입니다), 화면이 1분마다 물어보는 방식을 썼습니다.

## 새로 생긴 표와 열

`schedules` 표에 열 세 개가 붙었습니다(`calendar/Schedule.java`).

| 열 | 뜻 | 줄 |
|---|---|---|
| `remind_minutes` | 시작 몇 분 전에 알릴지. 5, 10, 30, 60, 1440 중 하나, 비어 있으면 알림 없음 | 48 |
| `remind_at` | 알릴 시각. 날짜와 시작 시각에서 위의 분을 뺀 값 | 51 |
| `reminded_at` | 알림을 처리한 시각. 비어 있으면 아직 처리 전 | 54 |

고를 수 있는 값은 35줄의 `REMIND_CHOICES` 한 곳에만 적어 두었고, 화면 쪽 `frontend/src/reminders.ts`에도 같은 목록이 있습니다. 둘 중 하나를 바꾸면 다른 쪽도 같이 바꿔야 합니다.

`notifications` 표는 새로 생겼습니다(`notification/Notification.java`). 한 줄이 알림 하나입니다.

| 열 | 뜻 |
|---|---|
| `user_id` | 누구의 알림인지 |
| `schedule_id` | 어느 일정의 알림인지. 휴지통에서는 숨기고 복원 시 다시 보여 줍니다 |
| `message` | 화면과 메일에 보여 줄 문장 |
| `created_at` | 알림을 만든 시각 |
| `read_at` | 읽은 시각. 비어 있으면 안 읽은 알림 |

`users` 표에는 `email_notify` 열이 붙었습니다. 이메일 알림을 켰는지 적는 칸이고, 비어 있으면 꺼진 것으로 봅니다. 켜고 끄는 화면은 설정(06번 글)에 있습니다.

운영 MySQL의 알림 열은 [Flyway V1](../../src/main/resources/db/migration/V1__planner_schema.sql)에 포함됩니다. 로컬 개발에서는 Hibernate가 열을 만듭니다. 알림 시각이 비어 있는 일정은 알림이 없습니다.

## 색인(index)

알림 작업은 1분마다 `schedules` 표에서 "처리 전이고 알릴 시각이 지난 줄"을 찾습니다. 일정이 수천 개로 늘어도 빨리 찾도록 [`Schedule.java` 26줄](https://github.com/strawberrysusu/smart-planner/blob/079303d3f8ab8acd773662a09cb814611eb3e08c/src/main/java/com/planner/calendar/Schedule.java#L26)에서 `reminded_at`, `remind_at` 두 열에 색인을 걸었습니다. 책 뒤의 찾아보기처럼, 표 전체를 넘겨 보지 않고 해당하는 줄로 바로 가게 해 주는 것입니다. 종 버튼이 1분마다 묻는 "내 알림"도 `Notification.java`의 색인(`user_id, id`)으로 찾고, "안 읽은 알림 수"는 `user_id, read_at` 색인으로 셉니다. 내 캘린더·팀 캘린더가 "이 회원의 이 달 일정"을 찾는 색인(`user_id, schedule_date`)과 팀원 목록을 찾는 색인(`team_members.team_id`)은 처음에 없어서 표 전체를 읽었습니다(독립 리뷰 F6). 일정이 많아지면 MySQL이 느려질 수 있어서 나중에 더했습니다(04번 글).

## 1단계: 일정을 넣을 때 알림 고르기

1. 일정 추가 칸에 "알림" 고르기가 있습니다([`ScheduleForm.tsx` 54줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/ScheduleForm.tsx#L54), 고르기 칸의 모양은 [`ScheduleFields.tsx` 23줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/ScheduleFields.tsx#L23)의 `RemindSelect`). 고른 값은 일정 추가 칸의 값([`addForm.ts` 10줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/frontend/src/addForm.ts#L10)의 `remindMinutes`)에 들어가고, "알림 없음"이면 `null`입니다.
2. "일정 추가"를 누르면 [`CalendarPage.tsx` 181줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/frontend/src/CalendarPage.tsx#L181)에서 다른 값과 함께 `remindMinutes: 10`을 보냅니다.
3. 서버의 [`CalendarController.java` 220줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/calendar/CalendarController.java#L220)이 값을 검사합니다. 비어 있거나 정해 둔 다섯 값 중 하나가 아니면 "알림 시각을 다시 골라 주세요."로 400을 돌려줍니다.
4. [`Schedule.java` 193줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/calendar/Schedule.java#L193)의 `changeReminder`가 알릴 시각을 계산합니다. "시작 시각에서 몇 분 빼기"는 108줄의 `remindAtOf`입니다.
5. 알릴 시각이 이미 지났으면 저장하지 않고 400("알림 시각(12월 9일 13:50)이 이미 지났어요. 알림을 더 짧게 고르거나 '알림 없음'으로 해 주세요.")입니다([`CalendarService.java` 204줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/calendar/CalendarService.java#L204)). 예를 들어 13:55에 14:00 일정을 넣으면서 "10분 전"을 고르면 13:50은 이미 지났으므로 "5분 전"이나 "알림 없음"을 골라야 합니다. 예전에는 받아 두었다가 다음 1분 작업이 늦게라도 알렸는데, 이렇게 지난 시각의 알림을 일부러 많이 넣으면 작업이 그것부터 처리하느라 다른 사람의 알림이 늦거나 빠졌습니다(독립 리뷰 E3, 아래 "밀린 알림").

일정을 고칠 때도 같은 `changeReminder`를 지납니다. 여기서 224줄이 중요합니다. 알릴 시각이나 시작 시각이 바뀌었으면 225줄에서 "처리했다"는 표시를 지웁니다. 그래서 이미 알림이 간 일정이라도 시작 시각을 옮기면 새 시각에 다시 알립니다. 14:00 "10분 전"을 14:20 "30분 전"으로 바꾸는 것처럼 알릴 시각(13:50)이 그대로여도 시작 시각이 바뀌었으면 다시 알립니다(예전에는 알릴 시각만 봐서 이때 알리지 않았습니다, 독립 리뷰 E7). 반대로 제목만 고쳐서 둘 다 그대로면 표시를 남겨 둡니다. 이미 받은 알림을 또 받지 않게 하려는 것입니다. 이렇게 알림이 새로 걸리는 고치기만 "알릴 시각이 이미 지났는지" 검사합니다([`CalendarService.java` 183줄](https://github.com/strawberrysusu/smart-planner/blob/44af2730262c400d07cbb9a18ddc2d0f01144459/src/main/java/com/planner/calendar/CalendarService.java#L183)). 지난 일정의 제목만 고치는 것은 그대로 됩니다.

화면의 일정 목록에는 제목 아래에 "알림 10분 전"이 작게 보입니다([`ScheduleList.tsx` 40줄](https://github.com/strawberrysusu/smart-planner/blob/9040c63b0bdc6a412e85339e2529bfb080ceb596/frontend/src/ScheduleList.tsx#L40)).

## 2단계: 서버가 1분마다 일어나기

스스로 일어나는 일을 맡은 것은 `notification/ReminderJob.java`입니다.

```java
@Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
public void run() {
    reminderService.sendDueReminders(LocalDateTime.now(clock));
}
```

26줄의 `@Scheduled`가 "이 메서드를 정해진 때마다 실행하라"는 표시입니다. `cron` 글자 여섯 칸은 앞에서부터 초, 분, 시, 일, 월, 요일이고, `0 * * * * *`은 "매 분 0초"라는 뜻입니다. 이 표시가 실제로 움직이려면 스프링에 "정해진 때 실행하는 기능을 켠다"고 알려야 하는데, 그것이 [`config/TimeConfig.java` 16줄](https://github.com/strawberrysusu/smart-planner/blob/9040c63b0bdc6a412e85339e2529bfb080ceb596/src/main/java/com/planner/config/TimeConfig.java#L16)의 `@EnableScheduling`입니다.

`ReminderJob`은 지금 시각만 재고, 실제 일은 `ReminderService`에 맡깁니다. 이렇게 나눈 이유는 테스트 때문입니다. 테스트에서는 1분을 기다릴 수 없으니 `sendDueReminders`에 "지금은 2031년 3월 10일 13:50"처럼 정해 둔 시각을 직접 넣어서 부릅니다.

## 한국 시간으로 재기

[`TimeConfig.java` 31줄](https://github.com/strawberrysusu/smart-planner/blob/11f2e24eb400873d11bb643898786d565918d449/src/main/java/com/planner/config/TimeConfig.java#L31)에서 "한국 시간으로 지금을 알려 주는 시계(`Clock`)"를 하나 만들어 두었고, 알림 작업은 이 시계로 지금 시각을 잽니다. 일정의 날짜와 시각은 사람들이 한국 시간으로 넣은 값이기 때문입니다.

나중에 서버를 빌린 컴퓨터에 올리면 그 컴퓨터는 영국 기준 시간(UTC)으로 맞춰져 있는 경우가 많습니다. 그때 그냥 `LocalDateTime.now()`를 쓰면 9시간이 어긋나서 14:00 일정 알림이 23:00에 가게 됩니다. 시계를 한 곳에서 한국 시간으로 정해 두면 서버 컴퓨터의 시간대와 상관없이 맞습니다. 9단계에서는 프로그램 전체의 기본 시간대도 켜질 때 한국 시간으로 고정했습니다(`SmartPlannerApplication.java`의 `main`, [07번 글](07-deploy.md)).

## 3단계: 알릴 일정 찾고 알림 만들기

[`notification/ReminderService.java` 70줄](https://github.com/strawberrysusu/smart-planner/blob/90f6e9effc5f86c449810e7c30f4e50bcb64d0c1/src/main/java/com/planner/notification/ReminderService.java#L70)의 `sendDueReminders`가 하는 일입니다.

1. 74줄: 처리 전인데 알릴 시각이 지났고 일정까지 이미 시작한 줄을 한 문장으로 "처리했다"고 표시합니다([`ScheduleRepository.java` 62줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/calendar/ScheduleRepository.java#L62)). 알림은 만들지 않습니다. 서버가 오래 꺼져 있었더라도 한 번에 끝납니다.
2. 83줄: [`ScheduleRepository.java` 52줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/calendar/ScheduleRepository.java#L52)의 질문으로 "처리 전이고 알릴 시각이 지금 이전인 일정"을 알릴 시각이 이른 것부터 200개씩 가져옵니다. 200개가 다 차면 같은 차례 안에서 다음 200개를 또 가져와서(82줄부터), 알릴 때가 된 것을 이번 차례에 모두 처리합니다. 처리하다 오류가 난 일정은 다시 읽혀도 이번 차례에는 건너뜁니다(85줄).
3. 일정마다 116줄의 `remindOne`을 부릅니다(91줄). 한 일정에서 문제가 생겨도 나머지는 계속 처리합니다.
4. 120줄: 일정에 "처리했다"는 표시를 남깁니다. 바뀐 줄 수가 0이면 다른 쪽이 먼저 처리했거나 회원이 시각을 바꾼 것이므로 여기서 멈춥니다.
5. 124줄: 표시를 남긴 뒤 일정을 다시 읽습니다. 처음 목록을 읽은 뒤 회원이 제목을 고쳤어도 지금 제목으로 알리기 위해서입니다.
6. 126줄: 일정이 이미 시작했는지 봅니다. 시작했으면 "너무 늦음"이라 알림은 만들지 않습니다(아래 "서버가 꺼져 있었다면" 참고).
7. 130줄: 알림 한 줄을 `notifications` 표에 저장합니다. 4번부터 7번까지는 하나로 묶여 있어서(117줄의 `transaction.execute`) 둘 다 되거나 둘 다 안 됩니다. 표시만 남고 알림은 없는 일이 생기지 않습니다.
8. 109줄: 이번 차례의 알림을 다 만든 뒤에 메일을 보냅니다(아래 "이메일" 참고).

알림 문장은 `ReminderService.java`의 `messageOf`가 만들어요. 12월 9일 14:00에 치과 예약이 있고 기본 알림은 10분 전, 추가 알림은 하루 전으로 골랐다고 해 볼게요.

| 종에 기록할 예정 시각 | 새 알림에 적는 문장 |
| --- | --- |
| 12월 8일 14:00 | 일정 알림 · 12월 9일 14:00 치과 (하루 전 알림) |
| 12월 9일 13:50 | 일정 알림 · 12월 9일 14:00 치과 |

14:05에 종을 열어도 14:00에 시작한 일정이라는 걸 바로 알 수 있어요. 괄호 안에는 추가 알림을 신청할 때 고른 값을 적어요. 서버가 늦게 알린 경우에도 이 설정을 알 수 있어요. 예전에 저장된 문장은 그대로 남아요.

## 같은 일정을 두 번 알리지 않게

3번의 "처리했다는 표시를 남기기"가 핵심입니다. [`ScheduleRepository.java` 71줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/calendar/ScheduleRepository.java#L71)의 SQL은 이런 뜻입니다.

```sql
UPDATE schedules SET reminded_at = 지금
WHERE id = 이 일정 AND reminded_at IS NULL AND remind_at = 읽었을 때의 알릴 시각
```

"아직 표시가 없을 때만" 표시를 남깁니다. 같은 줄을 두 곳에서 동시에 고치려 하면 DB가 한 쪽을 기다리게 하고, 먼저 끝난 쪽이 표시를 남긴 뒤라 기다린 쪽은 바뀐 줄이 0이 됩니다. 그래서 다음 경우에도 알림은 한 번뿐입니다.

| 경우 | 왜 한 번뿐인가 |
|---|---|
| 1분 뒤 작업이 또 돌 때 | 표시가 이미 있어서 52줄의 질문에 다시 걸리지 않음 |
| 서버를 껐다 켰을 때 | 표시가 DB에 남아 있음 |
| 서버 두 대가 같은 순간에 돌 때 | 표시를 남기는 데 성공하는 쪽이 한 대뿐 |
| 작업이 일정을 읽은 뒤, 알림을 만들기 직전에 회원이 시각을 고쳤을 때 | 알릴 시각이 달라져서 0이 되고, 새 시각에 다시 처리됨 |
| 작업이 표시를 남기는 순간에 회원이 제목을 고치고 있을 때 | 고치기가 그 일정 줄을 잠그고 하므로([`ScheduleRepository.java` 48줄](https://github.com/strawberrysusu/smart-planner/blob/8f8697ba766ec0f427982b5a491aa03b41a7bc7f/src/main/java/com/planner/calendar/ScheduleRepository.java#L48)) 작업의 UPDATE 는 고치기가 끝날 때까지 기다렸다가 바뀐 뒤의 값으로 판단함. 고치기도 표시를 옛 값(비어 있음)으로 덮어쓰지 않음 |

마지막 줄은 Codex 검산에서 찾은 문제입니다. 예전에는 고치기가 일정을 읽은 다음, 저장하기 전에 작업이 표시를 남기면, 고치기가 처음 읽어 둔 "표시 없음"으로 줄 전체를 다시 써서 표시가 지워졌습니다. 그러면 1분 뒤 작업이 같은 일정을 또 알렸습니다(테스트에서 40번 중 28번). 지금은 40번 모두 한 번만 알립니다(08번 글).

진짜 MySQL에서 서버 두 대를 같이 켜 두고 같은 분에 알릴 일정 200개를 만들어 확인했습니다. 한 대가 196개, 다른 한 대가 4개를 만들어서 합이 정확히 200개였고, 같은 일정의 알림이 두 개인 경우는 없었습니다.

## 서버가 꺼져 있었다면

서버가 꺼져 있는 동안에는 알림 작업도 멈춥니다. 다시 켜지면 그동안 밀린 일정이 한꺼번에 잡히는데, 이때 규칙을 이렇게 정했습니다.

일정이 아직 시작 전이면 늦게라도 알립니다. 5월 10일 13:00에 알렸어야 할 14:00 면접을 13:30에 켜진 서버가 찾으면 "일정 알림 · 5월 10일 14:00 면접"을 보냅니다. 아직 쓸모 있는 알림이기 때문입니다.

일정이 이미 시작했으면 알리지 않고 "처리했다"는 표시만 남깁니다. 지난 일정 알림이 한꺼번에 쏟아지면 오히려 방해가 되기 때문입니다. 이것은 한 문장으로 한꺼번에 합니다(3단계의 1번).

일정을 넣는 순간에는 다릅니다. 지금이 13:30인데 14:00 일정에 "1시간 전"을 고르면 알릴 시각(13:00)이 이미 지났으므로 저장하지 않고 400으로 알려 줍니다(1단계의 5번). 예전에는 받아 두었다가 다음 분에 바로 "30분 뒤 일정"을 보냈습니다.

### 밀린 알림 (독립 리뷰 E3)

예전 작업은 한 차례에 알릴 시각이 이른 것부터 200개만 처리하고 나머지는 1분 뒤로 넘겼습니다. 그리고 알릴 시각이 이미 지난 알림도 받아 주었습니다. 그래서 누가 1900년 일정에 알림을 걸어 1분에 200개 넘게 계속 넣으면, 작업이 매번 그 줄만 처리하다가 다른 사람의 14:00 면접 알림(13:50)이 차례를 못 받고, 14:00이 지나서야 읽혀 "너무 늦음"으로 빠졌습니다. 자동 테스트로 그대로 해 보니 밀린 줄 200개가 있으면 다른 사람의 알림이 0개였습니다.

지금은 세 겹으로 막습니다. 지난 시각의 알림은 저장할 때 받지 않고(1단계의 5번), 이미 시작한 일정의 밀린 알림은 한 문장으로 처리하고(3단계의 1번), 알릴 때가 된 것은 한 차례에 모두 처리합니다(3단계의 2번). 같은 테스트(시작한 일정 250개, 시작 전이지만 알릴 때가 지난 일정 210개가 밀려 있음)에서 다른 사람의 알림이 첫 차례에 생기고, 밀린 줄도 한 차례에 모두 처리됩니다(`ReminderServiceTests`의 `aBacklogDoesNotDelayOtherPeoplesReminders`). 한 차례에 많이 처리하면 그만큼 오래 걸리므로, 한 사람이 하루에 넣을 수 있는 일정 수도 정해 두었습니다(04번 글).

## 4단계: 종 버튼

종 버튼은 `frontend/src/NotificationBell.tsx` 한 파일이고, [`App.tsx` 382줄](https://github.com/strawberrysusu/smart-planner/blob/1a34fb11520af2fc872be97c8f030670034d62aa/frontend/src/App.tsx#L382)에서 메뉴 화면들 위에 한 번만 그립니다. 그래서 내 캘린더, 팀, 메뉴를 오가도 종은 그대로 있고 숫자도 유지됩니다.

1. 73줄: 60초마다(8줄의 `REFRESH_MS`, 99줄) `GET /api/notifications`로 안 읽은 수를 받아 옵니다. 이 조회는 사람이 누른 것이 아니라서 `X-Planner-Background` 머리글을 붙여 보냅니다(83줄). 서버는 이 머리글이 붙은 요청으로는 "마지막으로 쓴 시각"을 늘리지 않습니다. 예전에는 1분마다 오는 이 조회 때문에 창을 띄워 두기만 해도 로그인이 영영 풀리지 않았습니다(02번 글 "로그인이 풀리는 때").
2. 76줄: 다른 탭을 보고 있거나 창을 내려 두었으면 묻지 않습니다. 101줄 덕분에 다시 돌아오면 1분을 기다리지 않고 바로 묻습니다.
3. 종을 누르면 140줄의 `toggle`이 목록을 새로 받아 와 보여 줍니다. 목록은 안 읽은 알림이 먼저(새것부터), 그다음 읽은 알림이고 모두 30개까지입니다.
4. 48줄: 받아 온 목록에서 안 읽은 알림의 번호만 모아, 54줄에서 `POST /api/notifications/read`로 "이 알림들을 봤다"고 알립니다. 화면에 보여 준 것만 읽음이 됩니다. 목록을 받은 직후에 새로 생긴 알림이나, 안 읽은 알림이 30개를 넘어서 목록에 들지 못한 알림은 그대로 "안 읽음"으로 남습니다. 남은 것이 있으면 목록 위에 "아직 못 본 알림이 5개 더 있어요. 닫았다가 다시 열면 보여요."가 뜹니다(210줄).
5. 이번에 처음 보는 알림은 바탕색과 굵은 글씨로 보입니다. 바깥을 누르거나 Esc를 누르면 닫힙니다.
6. 목록이 열려 있는 동안 1분 조회가 "안 읽은 수가 바뀌었다"는 답을 받아 오면(새 알림이 생겼거나 다른 탭에서 읽음), 그 답으로 열린 목록도 바꿉니다(88~95줄). 새 알림은 굵은 글씨로 맨 위에 보이고, 화면에 보여 준 것이므로 4번처럼 읽음으로 알립니다. 이때의 읽음 처리도 사람이 누른 것이 아니라서 `background`로 보냅니다(54줄). 예전에는 종 위의 숫자만 바뀌어서, 열린 목록은 "아직 알림이 없어요."인데 종에는 1이 떠 있었습니다(Codex 3차 검토, 브라우저에서 재현). 열었을 때 목록 받기가 실패해서 오류만 보이던 목록도 다음 조회가 성공하면 목록으로 바뀝니다. 조회를 보낸 뒤 답이 오기 전에 목록을 닫았거나 다시 열었으면 목록은 건드리지 않고 숫자만 바꿉니다. 그래서 보지 않은 알림을 읽음으로 바꾸는 일은 없습니다.

예전에는 "받아 온 알림 중 가장 큰 번호까지 전부 읽음"으로 처리해서, 안 읽은 알림이 35개일 때 목록에 든 30개를 열면 보지 못한 5개까지 읽음이 됐습니다(Codex 검산). 지금은 5개가 남고, 다시 열면 그 5개가 맨 위에 나옵니다.

종 위의 숫자를 바꾸는 요청은 1분 조회, 목록 받기, 읽음 처리 세 가지인데, 보낸 순서와 답이 오는 순서가 다를 수 있습니다. 예전에는 1분 조회를 보낸 직후 종을 눌러 읽음 처리까지 끝났는데 1분 조회의 답(안 읽음 3)이 늦게 오면, 0이 된 숫자가 다시 3으로 돌아가 1분 동안 남았습니다(독립 리뷰 C13). 지금은 `latest.ts`의 순서표([`NotificationBell.tsx` 25줄](https://github.com/strawberrysusu/smart-planner/blob/1a34fb11520af2fc872be97c8f030670034d62aa/frontend/src/NotificationBell.tsx#L25))로 요청마다 번호를 받아 두고, 나중에 보낸 요청의 답을 이미 반영했으면 늦게 온 앞 요청의 답은 버립니다(85줄, 168줄, 57줄). 열린 목록의 내용도 같은 모양의 순서표(27줄)로 늦게 온 예전 목록이 새 목록을 덮지 않게 합니다. 그리고 종을 열었다가 읽음 처리의 답이 오기 전에 닫아도 종 위의 숫자는 바꿉니다(57~59줄). 서버는 이미 읽음으로 바꿨는데, 예전에는 닫으면 그 답을 통째로 버려서 읽기 전 숫자가 1분 동안 남았습니다.

서버 쪽은 `notification/NotificationController.java`입니다.

| 주소 | 하는 일 |
|---|---|
| `GET /api/notifications` | 내 알림 30개(안 읽은 것 먼저)와 안 읽은 수 |
| `POST /api/notifications/read` | `{"ids":[12,11]}` 로 보낸 내 알림만 읽음으로 바꾸고, 바뀐 목록을 돌려줌 (번호는 100개까지) |

두 주소 모두 회원 번호를 세션에서 꺼내고, `NotificationRepository.java`의 메서드가 전부 회원 번호를 조건에 넣습니다(24, 27, 35줄). 그래서 남의 알림은 볼 수도, 읽음으로 바꿀 수도 없습니다. 남의 알림 번호를 섞어 보내도 내 것만 바뀝니다. 자동 테스트 `NotificationApiTests`가 이것을 실제로 시도해 봅니다.

한 가지 알아 둘 점이 있습니다. 02번 글에서 "30분 동안 요청이 없으면 로그인이 풀린다"고 했는데, 예전에는 종 버튼이 화면을 켜 둔 동안 1분마다 묻기 때문에 화면을 띄워 놓기만 하면 로그인이 풀리지 않았습니다(독립 리뷰 A4·C2). 지금은 종 버튼의 조회에 `X-Planner-Background` 머리글이 붙고, 서버는 이런 요청으로는 "마지막으로 쓴 시각"을 늘리지 않습니다. 그래서 화면을 띄워 놓아도 사람이 30분 동안 아무것도 누르지 않으면 다음 조회에서 로그인이 풀리고 "30분 동안 쓰지 않아서 로그아웃되었습니다."가 뜹니다. 종을 눌러 목록을 여는 것은 사람이 한 일이라 시각을 늘립니다.

## 이메일

메일은 세 가지가 모두 맞을 때만 나갑니다.

1. 서버 설정 `planner.mail.enabled=true` (기본은 `false`, [`application.properties` 43줄](https://github.com/strawberrysusu/smart-planner/blob/ca69262eaf70079087b90a63dbff6a77faeb5424/src/main/resources/application.properties#L43))
2. 메일 서버 설정(`spring.mail.host` 등)이 있어서 스프링이 메일 보내는 객체를 만들어 둠
3. 그 회원이 설정에서 이메일 알림을 켬

보내는 코드는 `notification/ReminderMailer.java`입니다. 메일 서버 설정이 없으면 스프링은 메일 보내는 객체(`JavaMailSender`)를 아예 만들지 않습니다. 그런데 보통처럼 생성자로 받으면 "필요한 것이 없다"며 서버가 켜지지 않습니다. 그래서 19줄처럼 `ObjectProvider`라는 "있으면 꺼내 쓰는 상자"로 받았고, 34줄에서 상자가 비어 있으면 메일을 보내지 않습니다. 덕분에 메일 설정이 없는 지금도 서버는 그대로 켜집니다.

서버와 회원이 이메일 알림을 켜 두면 일정·추가 알림·할 일 알림을 저장할 때 같은 `notifications` 행에 메일 발송 상태도 기록합니다. 기존 알림의 새 열은 비어 있어 배포 전에 만든 알림은 발송하지 않습니다. 화면 안 알림은 메일 발송 결과와 관계없이 남습니다.

매분 `ReminderDeliveryService`가 발송 시각이 된 행을 확인합니다. 실패하면 1분, 2분, 4분, 8분 간격으로 다시 시도하고 총 5회 실패하면 중단합니다. 매번 수신 설정과 대상 일정을 확인합니다. 시작했거나 시간이 바뀐 일정, 해제된 알림, 완료·보관했거나 마감일이 바뀐 할 일은 건너뜁니다. 할 일 메일은 알림을 만든 날에만 보냅니다.

발송 직전에 행을 잠가 처리할 작업을 정한 뒤 잠금을 풀고 메일을 보냅니다. 발송 도중 서버가 멈추면 5분 뒤부터 다시 처리할 수 있습니다. 메일 서버가 수락한 직후 성공 기록을 저장하기 전에 서버가 멈추면 같은 메일이 두 번 갈 수 있습니다.

메일을 켜기 전에 알아 둘 것이 있습니다. 가입할 때 이메일이 정말 그 사람 것인지 확인하지 않습니다. 남의 주소로 가입하고 이메일 알림을 켜면 그 주소로 일정 제목과 시간이 갑니다. 그래서 설정 화면의 이메일 알림 칸에 이 내용을 적어 두었고, 운영 서버에서는 팀이 관리하는 주소로 가입한 계정만 쓰는 동안에만 메일을 켜기로 했습니다. 2026-12-16부터는 메일로 받은 인증번호를 입력해야 가입할 수 있어서 설정 화면의 안내는 뺐습니다. 그 전에 만든 계정은 주소를 확인하지 않았습니다(`docs/deploy.md`).

메일을 켜는 법은 `config/secret.properties.example` 아래쪽에 적어 두었습니다. Gmail이라면 보낼 계정에서 2단계 인증을 켜고 "앱 비밀번호"(16자리)를 만든 뒤, `config/secret.properties`에 `planner.mail.enabled=true`와 `spring.mail.*` 여러 줄을 적고 서버를 다시 켜면 됩니다. 이 파일은 깃허브에 올라가지 않으므로 앱 비밀번호가 새어 나가지 않습니다.

아직 실제 메일 계정으로 보내 본 적은 없습니다. 자동 테스트(`ReminderMailTests`)는 진짜 메일 서버 대신 "보낸 메일을 목록에 모아 두기만 하는 가짜 발송기"를 넣어서, 켠 사람에게만 메일이 가는지와 메일이 실패해도 화면 알림이 남는지를 확인합니다.

## 할 일 마감 알림

할 일도 일정과 같은 방식으로 서버에 저장합니다(`tasks`, `task_lists` 표). 예전에는 브라우저(localStorage)에만 있어서 서버가 마감을 알 수 없었습니다.

- 화면은 `GET /api/tasks`로 목록과 할 일을 한 번에 받고, 만들기·고치기·지우기는 `POST/PUT/DELETE /api/tasks`와 `/api/tasks/lists`를 씁니다. 번호는 화면이 예전부터 쓰던 글자 번호(`task-...`, `list-focus`)를 그대로 씁니다.
- 처음 서버로 옮길 때 기기에 남아 있던 할 일을 한 번 올립니다. 같은 번호는 서버가 새로 만들지 않으므로 중간에 실패해 다시 해도 두 개가 생기지 않습니다.
- `TaskReminderService`가 1분마다 `ReminderJob`에서 불립니다. 아침 9시 이후에, 마감이 3일 안으로 다가온 할 일을 찾아 세 단계로 한 번씩 알립니다: 곧 마감(soon), 오늘(today), 지남(overdue). `tasks.reminded_tone`에 마지막 단계를 적어 두어 같은 단계에서는 다시 알리지 않습니다.
- 마감일이 바뀌면 표시를 지워 새 날짜에 다시 알립니다. 마감이 지난 지 7일이 넘으면 조용히 합니다.
- 다 한 할 일과 마감이 지난 할 일은 지우지 않고 `archived_at`/`archive_reason`으로 보관함에 옮깁니다. 화면 목록에서는 빠지지만 보관함에서 언제든 복원할 수 있고, 보관한 할 일에는 마감 알림을 보내지 않습니다.
- 마감이 부담스러운 사용자는 화면에서 D-DAY 배지와 마감 임박 요약을 숨길 수 있습니다(`hideDDay`). 마감일 날짜 글자는 그대로 보여 줍니다.
- 화면 안 알림은 `notifications` 표에 `task_id`와 함께 저장되고, 이메일을 켠 회원에게는 `[스마트 플래너] 할 일 마감 알림` 제목으로 메일도 갑니다. 메일은 화면 안 알림을 모두 저장한 뒤에 보냅니다.
- 서버 알림을 받지 못하는 동안에만 종 버튼이 기기에 남아 있는 대비본으로 마감을 대신 보여 줍니다.

## 자동 테스트

| 테스트 | 확인하는 것 |
|---|---|
| `ReminderServiceTests` | 알릴 시각 1분 전에는 안 생기고 그 분에 하나 생김, 다시 돌아도 하나, 알림 없는 일정, 늦었지만 시작 전이면 알림, 시작 뒤면 건너뜀, 시각을 고치면 다시 알림(제목만 고치면 안 함), 작업 두 개가 동시에 돌아도 일정마다 하나, 제목 고치기와 작업이 같은 순간에 돌아도 한 번만(40번), 밀린 줄 460개가 있어도 다른 사람의 알림이 첫 차례에 생기고 밀린 줄도 한 차례에 끝남, 알릴 시각이 지난 알림은 저장할 때 400, 지난 일정도 알림을 건드리지 않으면 고칠 수 있음, 알릴 시각이 같아도 시작 시각을 옮기면 다시 알림, 한국 시간 시계 |
| `MultiReminderTests` / `multiRemindersPanel.test.ts` | 기본·추가 동시 사용과 중복 방지, 재시작·수정·삭제·복원, 소유권·입력 검사, 패널 설정·해제·실패 복구 |
| `NotificationApiTests` | 내 알림만 보임, 보여 준 번호만 읽음(남의 번호는 안 바뀜), 안 읽은 것이 30개를 넘으면 두 번에 나눠 읽음, 잘못된 번호 목록은 400, 로그인·헤더 검사 |
| `ReminderMailTests` | 켠 사람에게만 메일, 메일 실패 시 화면 알림 유지와 재시도, 수신 해제와 재시도 횟수 제한, 보내기 직전에 이미 시작한 일정이면 메일은 건너뜀 |
| `TaskApiTests` | 할 일·하위 할 일·목록이 서버에 저장됨, 같은 번호는 한 줄만, 남의 목록·할 일은 못 건드림, 목록을 지우면 할 일도 지워짐, 빈 제목은 400 |
| `TaskReminderServiceTests` | 9시 전에는 안 알림, 3일 안이면 한 번, 같은 단계는 다시 안 알림, 당일·지남에 다시 알림, 7일 넘게 지나면 안 알림, 마감일을 바꾸면 다시 알림, 종 API에 보임 |
| `CalendarApiTests`의 `reminderChoices` | 정해 둔 값이 아니면 400, 고칠 때 알림을 빼면 꺼짐 |

테스트에서는 1분마다 도는 진짜 작업을 꺼 두었습니다(`src/test/resources/config/application.properties`). 테스트가 정해 둔 시각으로 직접 부를 때 진짜 작업이 끼어들지 않게 하려는 것입니다.

## 직접 해 보기

1. 내 캘린더에서 오늘을 고르고, 시작 시각을 지금부터 7분 뒤로, 알림을 "5분 전"으로 해서 일정을 넣습니다.
2. 2분쯤 지나면 종 버튼에 빨간 1이 뜹니다. 알림이 만들어진 뒤 화면이 다음에 물어볼 때까지 최대 1분 더 걸릴 수 있습니다.
3. 종을 누르면 "일정 알림 · " 뒤에 시작 날짜, 시각과 제목이 보이고 숫자가 사라집니다.
4. Workbench에서 `SELECT * FROM smart_planner.notifications;`로 알림 줄을, `SELECT title, remind_at, reminded_at FROM smart_planner.schedules;`로 처리 표시를 볼 수 있습니다.

IntelliJ 콘솔에 1분마다 `select ... from schedules ...` SQL이 찍히는 것은 알림 작업이 도는 모습입니다. 오류가 아닙니다.

## 아직 없는 것

브라우저 자체의 알림(화면을 닫아 두어도 뜨는 것)은 없습니다. 지금은 화면을 열어 두었을 때의 종 버튼과 이메일 두 가지입니다. 오래된 알림을 지우는 기능도 아직 없어서 `notifications` 표의 줄은 계속 쌓입니다. 화면에는 30개까지(안 읽은 것 먼저) 보입니다.

</details>

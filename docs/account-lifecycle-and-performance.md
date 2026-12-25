# 활동 기록, 계정 수명 주기, 자동 정리와 목록 나누기

이 문서는 백엔드의 계정·보관·성능 기능의 계약을 정리합니다. 운영 MySQL의 표와 열은 [Flyway](../deploy/README.md)로 관리하며 DB 초기화는 필요하지 않습니다.

## 활동 기록

회원의 중요한 변경을 `activity_logs`에 짧게 남기고 `GET /api/activity`로 본인 기록만 읽습니다.

- 기록 대상: 일정 추가·수정·휴지통 이동·복원, 할 일 목록/할 일 추가·수정·삭제, 팀 만들기·가입·나가기.
- 반복 일정을 만들 때 원본 회차는 한 번 기록하고, 한 요청에서 함께 만들어지는 나머지 회차는 따로 남기지 않습니다. 실패하거나 롤백된 요청, 멱등 재시도로 기존 행을 돌려준 경우에는 기록하지 않습니다.
- 요청: `GET /api/activity?before=<id>&limit=20&category=SCHEDULE|TASK|TEAM`
  - `limit`은 1~100, 기본 20입니다.
  - `category`는 생략할 수 있습니다.
  - 응답은 `{items, hasMore, nextBefore}`이며 `before`에 직전 응답의 `nextBefore`를 넣어 다음 쪽을 읽습니다.
- 기록은 소유자에게만 보이고 다른 회원의 기록에는 섞이지 않습니다. 보관 기간은 기본 365일이며 자동 정리가 지웁니다.

## 계정 자료 내보내기

`GET /api/account/export?format=json` 또는 `format=csv`는 로그인한 회원의 자료만 내려줍니다. 설정 변경과 같은 민감한 경로이므로 `SettingsProof`의 `X-Settings-Proof`, 현재 탭을 확인하는 `X-Planner-User`, `X-Requested-With`가 필요합니다. 응답은 `Cache-Control: no-store`와 `Content-Disposition: attachment`로 나갑니다.

- `json`(기본, 현재 `formatVersion`은 `2`): `formatVersion`, `exportedAt`, `account`, `settings`(시간대·알림 설정·라벨·날짜 라벨), `schedules`, `taskLists`, `tasks`, `goals`를 담습니다. `account`와 `settings`에는 목표 공유 설정 `goalsShared`가, `taskLists`에는 목록 공유 설정 `shared`가 들어갑니다.
- `csv`: UTF-8 CSV 파일들을 담은 ZIP을 내려줍니다. 안에는 `account.csv`, `settings.csv`, `labels.csv`, `day-labels.csv`, `schedules.csv`, `task-lists.csv`, `tasks.csv`, `goals.csv`가 들어 있습니다. `account.csv`·`settings.csv`에는 `goalsShared`, `task-lists.csv`에는 `shared` 칸이 있습니다. 쉼표·따옴표·줄바꿈은 CSV 규칙대로 따옴표로 감쌉니다.
- 휴지통에 있는 일정도 `deletedAt`과 함께 포함합니다. 비밀번호 해시, 로컬 키, 토큰, Google 연결 식별자, 다른 회원의 자료는 내보내지 않습니다.
- 일정만 `.ics`로 내보내려면 기존 `GET /api/calendar/ical`을 사용합니다.

## 계정 삭제 수명 주기

`DELETE /api/account`(또는 `POST /api/account/deletion`)는 본인 확인 후 계정 삭제를 시작합니다. 요청과 응답은 `PENDING_DELETION`, `requestedAt`, `scheduledFor`, `graceDays`를 돌려줍니다.

### 즉시 하는 일

- 회원의 `deletion_requested_at`, `deletion_scheduled_for`를 기록하고 `session_version`을 올려 모든 세션을 끝냅니다. 현재 요청의 세션도 응답 전에 종료하고 기기 기억 쿠키를 지웁니다.
- 기기 기억 토큰, 다른 펜타스크 계정과의 연결, 생성 요청 기록을 지웁니다. 복구 확인에 필요한 직접 연결된 Google·카카오·네이버 식별자는 유예 기간 동안 보관합니다. 발송 대기 중인 알림 메일을 취소합니다.
- 팀 소속을 바로 뺍니다. 남은 팀원이 있으면 팀과 그들의 일정은 그대로 두고, 마지막 팀원이었다면 팀을 지웁니다. 삭제 회원이 포함된 약속 초대도 정리합니다.
- 기존 일정·메모·할 일 목록·목표 공유를 끕니다. 복구해도 팀에는 다시 가입해야 하며 초대는 복구되지 않습니다. 팀 재가입 시 날짜 라벨은 기존 규칙을 따릅니다.
- `account_deletions`에 `user_id`, `requested_at`, `scheduled_for`, `completed_at`만 남깁니다. 이메일·닉네임·비밀번호는 이 감사 기록에 넣지 않습니다.

### 유예 기간과 자동 삭제

- 신청 후 15일 동안 개인 자료 접근을 막습니다. 기존 신청 건은 신청 당시의 기한을 유지합니다. 로그인 유지와 비밀번호 재설정으로는 복구할 수 없습니다.
- 비밀번호, 새로 발급받은 이메일 인증번호, 직접 연결된 Google·카카오·네이버 계정으로 인증하면 로그인 대신 HTTP 409 `ACCOUNT_RECOVERY_REQUIRED`와 한국 시간 기준 기한, 5분짜리 일회용 확인값을 돌려줍니다. 확인값은 해당 브라우저 세션과 회원의 세션 버전에 묶이고, 화면 메모리에만 둡니다.
- 사용자가 복구를 선택하면 `POST /api/auth/recover`에 `recoveryTicket`을 보냅니다. 서버는 회원과 삭제 예약을 차례로 잠그고 기한과 버전을 확인한 뒤 같은 트랜잭션에서 삭제 예약과 탈퇴 표시를 지웁니다. 새 세션으로 로그인하며 이전 기기의 세션은 계속 무효입니다.
- 기한이 되는 즉시 복구가 차단됩니다. 매일 한국 시간 04:30에 실행하는 자동 정리가 다시 회원과 예약을 잠그고 만료를 확인한 뒤 회원과 개인 자료, Google·카카오·네이버 연결을 지웁니다. 카카오 연결이 남아 있으면 카카오에도 연결 해제를 요청합니다. 영구 삭제 후에는 `account_deletions`의 최소 감사 행만 남고 `completed_at`이 채워집니다.

## 자동 자료 정리

`RetentionService.run()`이 매일 오전 4시 30분(서울)에 돌며 보관 기간이 지난 자료를 작은 묶음으로 지웁니다. 테스트에서는 빈을 직접 불러 `Report`를 확인할 수 있습니다.

| 대상 | 기본 보관 기간 / 조건 | 설정 |
| --- | --- | --- |
| 삭제 유예가 끝난 계정 | 유예 15일 | `planner.account.deletion-grace-days` |
| 휴지통 일정 | 삭제 후 30일 | 기존 `TrashService` |
| 읽은 알림 | 만든 뒤 90일 | `planner.retention.read-notifications-days` |
| 읽지 않은 알림 | 만든 뒤 180일 | `planner.retention.unread-notifications-days` |
| 지워진 할 일·일정을 가리키는 알림 | 나이와 관계없이 정리 | - |
| 활동 기록 | 만든 뒤 365일 | `planner.retention.activity-days` |
| 만료된 기기 기억 토큰 | 만료 시각이 지난 것 | 기존 `PersistentLoginService` |

한 번에 계정 100개, 일정·알림·활동 500개까지 처리합니다. 정리 작업은 `planner.retention.cron`으로 실행 시각을 바꿀 수 있습니다.

## 목록 나누기와 조회 최적화

기존 화면의 응답 모양은 유지하고 필요한 화면만 페이지를 나눠 읽을 수 있습니다. 범위를 벗어난 페이지 값은 `400`입니다.

### 알림

- 종 아이콘 조회 `GET /api/notifications?limit=30`: 1~100개, 응답에 `hasMore`가 추가됩니다.
- 오래된 기록 `GET /api/notifications/history?before=<id>&limit=30`: 번호 커서 방식이라 중간에 알림을 읽음 처리해도 다음 쪽과 겹치거나 건너뛰지 않습니다. 응답은 `{items, hasMore, nextBefore}`입니다.
- 알림 삭제·활동 정리를 위해 `created_at`, `task_id` 색인을 추가했습니다. 기존 `(user_id, id)` 색인이 기록 조회를 받칩니다.

### 할 일 보드

- `GET /api/tasks?page=0&size=100`: 페이지는 0 이상, 크기는 1~200입니다. 응답에 `page`, `size`, `hasMore`가 추가됩니다.
- `page`와 `size`를 모두 생략한 기존 요청은 지금처럼 보드 전체를 돌려줍니다.
- `(user_id, id)`와 `(user_id, list_key)` 색인을 추가해 보드 나누기와 목록 삭제를 빠르게 합니다.

### 달력

- `GET /api/calendar?month=2026-12&page=0&size=200`: 페이지는 0 이상, 크기는 1~500입니다. 응답에 `page`, `size`, `hasMore`가 추가되고, 이전 페이지 조회는 DB의 `limit/offset`으로 일정을 덜 읽습니다.
- `page`와 `size`를 모두 생략한 기존 요청은 그 달 전체를 돌려줍니다. 증분 조회(`cursor`)와 페이지 나누기는 함께 쓸 수 없습니다.
- `(user_id, deleted_at, schedule_date)`, `(user_id, deleted_at, end_date)` 색인을 추가했습니다. 기존 `(user_id, schedule_date)`, `(user_id, end_date)` 색인과 함께 겹치는 기간 조회를 받칩니다.
- 반복 일정 번호 조회와 시작일 라벨 조회는 500개씩 나눠 `IN` 목록이 지나치게 길어지지 않게 했습니다.

### 기타

- 페이지 번호 방식인 활동·할 일·달력 응답은 `nextBefore`(활동) 또는 `page/size/hasMore`를 함께 보내 화면이 다음 쪽 존재를 알 수 있습니다.
- 활동 기록은 최신 번호 내림차순 `(user_id, id)`, 라벨은 `(user_id, sort_order)`, 목표는 `(user_id, id)` 색인을 사용합니다.

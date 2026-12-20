-- 이전 jar로 돌아가서 새로 쓰는 행은 NULL로 두어 구버전 시간 규칙을 적용한다.
ALTER TABLE schedules ADD COLUMN all_day BIT(1) NULL;

-- 휴지통과 반복 회차도 함께 옮긴다. 종료 미정은 시간 일정이다.
UPDATE schedules
SET all_day = CASE WHEN start_time = '00:00:00' AND end_time = '23:59:00' THEN 1 ELSE 0 END
WHERE all_day IS NULL;

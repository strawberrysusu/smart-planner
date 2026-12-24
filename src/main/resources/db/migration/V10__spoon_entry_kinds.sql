-- 일정 생성·완료와 상점 구매가 기록하는 새 종류까지 허용한다.
-- 기존 EARN/SPEND 행의 잔액 규칙은 그대로 두고, 새 종류는 요청 값만 양수로 유지한다.
ALTER TABLE spoon_entries
    DROP CHECK ck_spoon_amount,
    ADD CONSTRAINT ck_spoon_amount CHECK (
        (kind = 'EARN' AND requested_amount > 0 AND amount BETWEEN 0 AND requested_amount)
        OR (kind IN ('SPEND', 'PURCHASE') AND requested_amount > 0 AND amount = -requested_amount)
        OR (kind = 'START' AND requested_amount >= 0 AND amount = requested_amount)
        OR (kind IN ('ACTIVITY', 'GAUGE', 'PACE', 'WEEKPACE', 'TARGET', 'EVENT', 'TEAM', 'CHECKIN')
            AND requested_amount >= 0 AND amount = 0)
    );

-- 이끼풀 경제 개편으로 spoon_entries 에 EARN·SPEND 말고도 START·GAUGE·CHECKIN·EVENT·TEAM·ACTIVITY·PURCHASE 기록이 들어간다.
-- V4 의 검사 조건이 이 기록들을 모두 거절해 일정 추가 같은 저장이 실패했으므로 조건을 지운다.
ALTER TABLE spoon_entries DROP CHECK ck_spoon_amount;

-- 목록과 목표를 팀원에게 공유할지 회원이 직접 고른다. 기존 자료는 공유하지 않은 상태로 둔다.
ALTER TABLE task_lists
    ADD COLUMN shared bit(1) DEFAULT NULL;

ALTER TABLE users
    ADD COLUMN goals_shared bit(1) DEFAULT NULL;

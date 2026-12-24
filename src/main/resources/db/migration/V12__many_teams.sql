-- 한 회원이 여러 팀에 들어갈 수 있게 하고, 일정·할 일 목록·목표를 팀마다 따로 공유한다.
-- 회원당 한 팀만 허용하던 중복 금지 키는 이름이 다르게 만들어진 DB도 있을 수 있어 이름을 찾아서 지운다.
SET @old_unique = (SELECT GROUP_CONCAT(CONCAT('DROP INDEX `', found.name, '`, ') SEPARATOR '')
    FROM (SELECT INDEX_NAME AS name FROM information_schema.STATISTICS
           WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'team_members' AND NON_UNIQUE = 0
           GROUP BY INDEX_NAME
          HAVING COUNT(*) = 1 AND MAX(LOWER(COLUMN_NAME)) = 'user_id') found);
SET @many_teams = CONCAT('ALTER TABLE team_members ', COALESCE(@old_unique, ''),
    'ADD COLUMN goals_shared bit(1) DEFAULT NULL, ',
    'ADD KEY idx_team_members_user (user_id), ',
    'ADD CONSTRAINT uk_team_members_team_user UNIQUE (team_id, user_id)');
PREPARE many_teams FROM @many_teams;
EXECUTE many_teams;
DEALLOCATE PREPARE many_teams;

CREATE TABLE schedule_teams (
    schedule_id bigint NOT NULL,
    team_id bigint NOT NULL,
    PRIMARY KEY (schedule_id, team_id),
    KEY idx_schedule_teams_team (team_id),
    CONSTRAINT fk_schedule_teams_schedule FOREIGN KEY (schedule_id) REFERENCES schedules (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE task_list_teams (
    task_list_id bigint NOT NULL,
    team_id bigint NOT NULL,
    PRIMARY KEY (task_list_id, team_id),
    KEY idx_task_list_teams_team (team_id),
    CONSTRAINT fk_task_list_teams_list FOREIGN KEY (task_list_id) REFERENCES task_lists (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- 지금까지 팀에 보이던 자료는 그 팀에 계속 보인다. 휴지통 일정도 복원하면 그대로 보이도록 함께 옮긴다.
INSERT INTO schedule_teams (schedule_id, team_id)
SELECT s.id, m.team_id FROM schedules s JOIN team_members m ON m.user_id = s.user_id
 WHERE s.private_to_me IS NULL OR s.private_to_me = 0;

INSERT INTO task_list_teams (task_list_id, team_id)
SELECT l.id, m.team_id FROM task_lists l JOIN team_members m ON m.user_id = l.user_id
 WHERE l.shared = 1;

UPDATE team_members m JOIN users u ON u.id = m.user_id SET m.goals_shared = u.goals_shared;

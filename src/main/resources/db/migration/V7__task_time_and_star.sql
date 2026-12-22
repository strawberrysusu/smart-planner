ALTER TABLE tasks ADD COLUMN due_time varchar(5) DEFAULT NULL;
ALTER TABLE tasks ADD COLUMN starred_at bigint DEFAULT NULL;

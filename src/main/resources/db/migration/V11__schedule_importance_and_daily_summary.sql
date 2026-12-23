ALTER TABLE schedules ADD COLUMN important bit(1) NULL;
ALTER TABLE users ADD COLUMN summary_enabled bit(1) NULL,
    ADD COLUMN summary_previous_day bit(1) NULL,
    ADD COLUMN summary_minute int NULL;
ALTER TABLE notifications ADD COLUMN summary_date date NULL,
    ADD CONSTRAINT uk_daily_summary UNIQUE (user_id, summary_date);

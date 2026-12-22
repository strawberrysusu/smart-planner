ALTER TABLE repeat_slots MODIFY COLUMN frequency enum('DAILY','MONTHLY','WEEKLY','YEARLY','CUSTOM') NOT NULL;
ALTER TABLE repeat_slots ADD COLUMN interval_count int NOT NULL DEFAULT 1;
ALTER TABLE repeat_slots ADD COLUMN month_day int DEFAULT NULL;
ALTER TABLE repeat_slots ADD COLUMN custom_dates varchar(1200) DEFAULT NULL;

-- MySQL 8, origin/main 0e5e334. 참조되는 표부터 만든다. 기본 데이터는 앱에서 채운다.
CREATE TABLE `users` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `deletion_requested_at` datetime(6) DEFAULT NULL,
  `deletion_scheduled_for` datetime(6) DEFAULT NULL,
  `email` varchar(255) NOT NULL,
  `email_notify` bit(1) DEFAULT NULL,
  `email_verified` bit(1) DEFAULT NULL,
  `local_key` varchar(44) DEFAULT NULL,
  `nickname` varchar(255) NOT NULL,
  `other_spoon_reward` int DEFAULT NULL,
  `password_hash` varchar(255) NOT NULL,
  `session_version` int DEFAULT NULL,
  `situation` varchar(30) DEFAULT NULL,
  `timezone` varchar(64) DEFAULT NULL,
  `use_type` varchar(10) DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK6dotkott2kjsp8vw4d0m25fb7` (`email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `teams` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `invite_code` varchar(10) NOT NULL,
  `name` varchar(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK9in08syd61oyydey3f63ai6x9` (`invite_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `team_members` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `joined_at` datetime(6) NOT NULL,
  `team_id` bigint NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKss8g7hvd0mhl5vshblbnd7qpt` (`user_id`),
  KEY `idx_team_members_team` (`team_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `schedules` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `address` varchar(300) DEFAULT NULL,
  `completed_at` datetime(6) DEFAULT NULL,
  `deleted_at` datetime(6) DEFAULT NULL,
  `end_date` date DEFAULT NULL,
  `end_time` time DEFAULT NULL,
  `event_color` varchar(10) DEFAULT NULL,
  `meeting_url` varchar(2048) DEFAULT NULL,
  `memo` varchar(2000) DEFAULT NULL,
  `memo_shared` bit(1) DEFAULT NULL,
  `occurrence_label_color` varchar(20) DEFAULT NULL,
  `occurrence_label_id` bigint DEFAULT NULL,
  `occurrence_label_name` varchar(20) DEFAULT NULL,
  `private_to_me` bit(1) DEFAULT NULL,
  `remind_at` datetime(6) DEFAULT NULL,
  `remind_minutes` int DEFAULT NULL,
  `reminded_at` datetime(6) DEFAULT NULL,
  `request_id` varchar(64) DEFAULT NULL,
  `revision` bigint DEFAULT NULL,
  `schedule_date` date NOT NULL,
  `spoon_label_id` bigint DEFAULT NULL,
  `spoon_reward` int DEFAULT NULL,
  `start_time` time NOT NULL,
  `title` varchar(50) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_schedules_user_request` (`user_id`,`request_id`),
  KEY `idx_schedules_trash_expiry` (`deleted_at`,`id`),
  KEY `idx_schedules_remind` (`reminded_at`,`remind_at`),
  KEY `idx_schedules_user_date` (`user_id`,`schedule_date`),
  KEY `idx_schedules_user_end` (`user_id`,`end_date`),
  KEY `idx_schedules_user_active_date` (`user_id`,`deleted_at`,`schedule_date`),
  KEY `idx_schedules_user_active_end` (`user_id`,`deleted_at`,`end_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `account_deletions` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `completed_at` datetime(6) DEFAULT NULL,
  `requested_at` datetime(6) NOT NULL,
  `scheduled_for` datetime(6) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_account_deletions_user` (`user_id`),
  KEY `idx_account_deletions_due` (`completed_at`,`scheduled_for`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `activity_logs` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `action` enum('CREATED','DELETED','JOINED','LEFT','RESTORED','UPDATED') NOT NULL,
  `category` enum('SCHEDULE','TASK','TEAM') NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `entity_id` varchar(64) DEFAULT NULL,
  `summary` varchar(200) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_activity_user_id` (`user_id`,`id`),
  KEY `idx_activity_created` (`created_at`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `creation_receipts` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `digest` varchar(64) NOT NULL,
  `request_key` varchar(64) NOT NULL,
  `owner_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK8542v1pyk9kr2acd3ekroaq7h` (`owner_id`,`request_key`),
  CONSTRAINT `FKr7eg0mb92mr1xfj4qbq6uc8lj` FOREIGN KEY (`owner_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `day_labels` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `custom_color` varchar(20) DEFAULT NULL,
  `custom_name` varchar(20) DEFAULT NULL,
  `custom_revision` varchar(36) DEFAULT NULL,
  `label_date` date NOT NULL,
  `label_id` bigint NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKky7al9mhwn917m13ldv1v01af` (`user_id`,`label_date`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `goals` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `done_at` datetime(6) DEFAULT NULL,
  `target_date` date DEFAULT NULL,
  `title` varchar(60) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKbhdkutvqu63oamtwkalebud7w` (`user_id`,`title`),
  KEY `idx_goals_user_id` (`user_id`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `google_account_pairs` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `alternate_user_id` bigint NOT NULL,
  `primary_user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_google_pair_primary` (`primary_user_id`),
  UNIQUE KEY `uk_google_pair_alternate` (`alternate_user_id`),
  CONSTRAINT `FK1n6yjgatcqy7xbi4ufjomoyp6` FOREIGN KEY (`alternate_user_id`) REFERENCES `users` (`id`),
  CONSTRAINT `FKof6xsg4h59rhgnm4q9fw90303` FOREIGN KEY (`primary_user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `google_identities` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `google_subject` varbinary(255) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_google_identity_subject` (`google_subject`),
  UNIQUE KEY `uk_google_identity_user` (`user_id`),
  CONSTRAINT `FKdbvrx90o4pv53ayqi7uw4a6u9` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `interview_questions` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `answer` varchar(4000) DEFAULT NULL,
  `answer_revision` int NOT NULL,
  `last_practiced_on` date DEFAULT NULL,
  `practice_count` int NOT NULL,
  `question` varchar(200) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK4h3fnedw2sokfsbbgynkvosjc` (`user_id`,`question`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `kokedamas` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `color` varchar(20) NOT NULL,
  `flower` varchar(20) DEFAULT NULL,
  `month_key` varchar(7) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_kokedamas_month` (`user_id`,`month_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `labels` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `color` varchar(20) NOT NULL,
  `name` varchar(20) NOT NULL,
  `sort_order` int NOT NULL,
  `spoon_reward` int DEFAULT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKp2n61kfysel15yn4podjowjlh` (`user_id`,`name`),
  KEY `idx_labels_user_order` (`user_id`,`sort_order`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `meeting_invites` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `reply` varchar(16) NOT NULL,
  `guest_id` bigint NOT NULL,
  `host_id` bigint NOT NULL,
  `schedule_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKis1yhvoswm5ed0gchic33vn2b` (`schedule_id`,`guest_id`),
  KEY `idx_invite_guest_page` (`guest_id`,`id`),
  KEY `FKfkonmb4ut3moaws70pjql3yq` (`host_id`),
  CONSTRAINT `FKejy36x5wag6ox424jq8tdn67s` FOREIGN KEY (`guest_id`) REFERENCES `team_members` (`id`) ON DELETE CASCADE,
  CONSTRAINT `FKfkonmb4ut3moaws70pjql3yq` FOREIGN KEY (`host_id`) REFERENCES `team_members` (`id`) ON DELETE CASCADE,
  CONSTRAINT `FKwy4pls9yfghajxm3xx8naj69` FOREIGN KEY (`schedule_id`) REFERENCES `schedules` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `notifications` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `created_at` datetime(6) NOT NULL,
  `lead_minutes` int DEFAULT NULL,
  `mail_attempts` int DEFAULT NULL,
  `mail_next_at` datetime(6) DEFAULT NULL,
  `mail_sent_at` datetime(6) DEFAULT NULL,
  `mail_state` enum('CANCELLED','FAILED','PENDING','RETRY','SENDING','SENT') DEFAULT NULL,
  `mail_task_due_date` date DEFAULT NULL,
  `message` varchar(200) NOT NULL,
  `occurrence_date` date DEFAULT NULL,
  `occurrence_time` time DEFAULT NULL,
  `read_at` datetime(6) DEFAULT NULL,
  `schedule_id` bigint DEFAULT NULL,
  `task_id` bigint DEFAULT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_notification_occurrence_lead` (`schedule_id`,`occurrence_date`,`occurrence_time`,`lead_minutes`),
  KEY `idx_notification_mail_due` (`mail_next_at`,`id`),
  KEY `idx_notifications_user` (`user_id`,`id`),
  KEY `idx_notifications_user_read` (`user_id`,`read_at`),
  KEY `idx_notifications_created` (`created_at`,`id`),
  KEY `idx_notifications_task` (`task_id`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `persistent_logins` (
  `token_hash` varchar(64) NOT NULL,
  `expires_at` datetime(6) NOT NULL,
  `session_version` int NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`token_hash`),
  KEY `idx_persistent_logins_expiry` (`expires_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `preset_copies` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `copied_at` datetime(6) NOT NULL,
  `kind` varchar(20) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UK9un4g51fvs0cvgeuc18dgc4pq` (`user_id`,`kind`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `preset_interview_questions` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `question` varchar(200) NOT NULL,
  `situation` varchar(30) NOT NULL,
  `sort_order` int NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `preset_labels` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `color` varchar(20) NOT NULL,
  `name` varchar(20) NOT NULL,
  `situation` varchar(30) NOT NULL,
  `sort_order` int NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `preset_recommend_items` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `category` varchar(40) NOT NULL,
  `situation` varchar(30) NOT NULL,
  `sort_order` int NOT NULL,
  `title` varchar(60) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `recommend_categories` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `name` varchar(40) NOT NULL,
  `sort_order` int NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKk4tjgv5sw3ff4reatgg9b9pt3` (`user_id`,`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `recommend_items` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `category_id` bigint NOT NULL,
  `title` varchar(60) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKgb295ommidbnt9aiungt5dql2` (`category_id`,`title`),
  KEY `idx_recommend_items_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `repeat_receipts` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `affected` int NOT NULL,
  `digest` varchar(64) NOT NULL,
  `request_key` varchar(36) NOT NULL,
  `owner_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKc5ilwlq9c0a3pk2el559y7ao4` (`owner_id`,`request_key`),
  KEY `IDXicnipwvkjgckxdkb9oiux1p5m` (`owner_id`,`id`),
  CONSTRAINT `FKm6c62t1gepnosvhienh6xufq5` FOREIGN KEY (`owner_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `repeat_slots` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `frequency` enum('DAILY','MONTHLY','WEEKLY') NOT NULL,
  `series_key` bigint NOT NULL,
  `slot_date` date NOT NULL,
  `until_date` date NOT NULL,
  `weekdays` varchar(13) NOT NULL,
  `schedule_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKc0cdvj7si14v3ltbiowssg5qv` (`series_key`,`slot_date`),
  UNIQUE KEY `UK332427r2pr87bp4mslax49kyp` (`schedule_id`),
  CONSTRAINT `FKbcfpeuru5io1e995j5d9b19pv` FOREIGN KEY (`schedule_id`) REFERENCES `schedules` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `schedule_away_markers` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `schedule_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `UKeojwwh077eis31rm7df7ne7m5` (`schedule_id`),
  CONSTRAINT `FKrillrbes4c3t6utiwhy983r8e` FOREIGN KEY (`schedule_id`) REFERENCES `schedules` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `schedule_extra_reminders` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `minutes_before` int NOT NULL,
  `skipped_date` date DEFAULT NULL,
  `skipped_time` time DEFAULT NULL,
  `schedule_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_extra_schedule_lead` (`schedule_id`,`minutes_before`),
  KEY `idx_extra_lead_cursor` (`minutes_before`,`id`),
  CONSTRAINT `FKiy2iw5qpjj2nq7lwdhtopk1of` FOREIGN KEY (`schedule_id`) REFERENCES `schedules` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `spoon_entries` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `amount` int NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `kind` varchar(10) NOT NULL,
  `month_key` varchar(7) NOT NULL,
  `requested_amount` int NOT NULL,
  `source_key` varchar(100) NOT NULL,
  `user_id` bigint NOT NULL,
  `week_start` date NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_spoon_entries_source` (`user_id`,`source_key`),
  KEY `idx_spoon_entries_month` (`user_id`,`month_key`,`kind`),
  KEY `idx_spoon_entries_week` (`user_id`,`week_start`,`kind`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `spoon_items` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `color` varchar(20) DEFAULT NULL,
  `created_at` datetime(6) NOT NULL,
  `entry_id` bigint NOT NULL,
  `item` varchar(30) NOT NULL,
  `month_key` varchar(7) NOT NULL,
  `used_at` datetime(6) DEFAULT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_spoon_items_entry` (`entry_id`),
  KEY `idx_spoon_items_month` (`user_id`,`month_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `task_lists` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `client_key` varchar(64) NOT NULL,
  `color` varchar(20) NOT NULL,
  `created_at` datetime(6) NOT NULL,
  `title` varchar(50) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_task_lists_user_key` (`user_id`,`client_key`),
  KEY `idx_task_lists_user` (`user_id`,`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE `tasks` (
  `id` bigint NOT NULL AUTO_INCREMENT,
  `archive_reason` varchar(20) DEFAULT NULL,
  `archived_at` bigint DEFAULT NULL,
  `client_key` varchar(64) NOT NULL,
  `completed` bit(1) NOT NULL,
  `created_at` bigint NOT NULL,
  `due_date` date DEFAULT NULL,
  `layer` varchar(20) NOT NULL,
  `list_key` varchar(64) NOT NULL,
  `notes` varchar(2000) NOT NULL,
  `reminded_tone` varchar(20) DEFAULT NULL,
  `revision` bigint DEFAULT NULL,
  `spoons` double NOT NULL,
  `starred` bit(1) NOT NULL,
  `subtasks` text,
  `title` varchar(200) NOT NULL,
  `user_id` bigint NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tasks_user_key` (`user_id`,`client_key`),
  KEY `idx_tasks_user_due` (`user_id`,`due_date`,`completed`),
  KEY `idx_tasks_remind` (`completed`,`due_date`,`reminded_tone`),
  KEY `idx_tasks_user_id` (`user_id`,`id`),
  KEY `idx_tasks_user_list` (`user_id`,`list_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

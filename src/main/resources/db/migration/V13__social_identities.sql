CREATE TABLE social_identities (
    id BIGINT NOT NULL AUTO_INCREMENT,
    provider VARCHAR(8) NOT NULL,
    provider_subject VARBINARY(255) NOT NULL,
    user_id BIGINT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_social_subject (provider, provider_subject),
    UNIQUE KEY uk_social_user (user_id, provider),
    CONSTRAINT fk_social_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

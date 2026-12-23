# PlayWithMyServer — MySQL 8 / MariaDB schema for alwaysdata.com
# Note: SQLAlchemy also creates these tables automatically on startup if missing.

CREATE TABLE IF NOT EXISTS users (
    id VARCHAR(12) NOT NULL PRIMARY KEY,
    display_name VARCHAR(64) NOT NULL,
    auth_token VARCHAR(64) NOT NULL UNIQUE,
    fcm_token VARCHAR(255) NULL,
    avatar_b64 MEDIUMTEXT NULL,
    avatar_version INT NOT NULL DEFAULT 0,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    created_at DATETIME NOT NULL,
    INDEX idx_users_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS friendships (
    id INT AUTO_INCREMENT PRIMARY KEY,
    user_id VARCHAR(12) NOT NULL,
    friend_id VARCHAR(12) NOT NULL,
    created_at DATETIME NOT NULL,
    UNIQUE KEY uq_user_friend (user_id, friend_id),
    CONSTRAINT fk_friendships_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_friendships_friend FOREIGN KEY (friend_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS invites (
    id VARCHAR(36) NOT NULL PRIMARY KEY,
    from_user_id VARCHAR(12) NOT NULL,
    to_user_id VARCHAR(12) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    created_at DATETIME NOT NULL,
    expires_at DATETIME NOT NULL,
    INDEX idx_invites_to_status (to_user_id, status),
    INDEX idx_invites_expires (expires_at),
    CONSTRAINT fk_invites_from FOREIGN KEY (from_user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_invites_to FOREIGN KEY (to_user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS pending_chat_flags (
    id INT AUTO_INCREMENT PRIMARY KEY,
    from_user_id VARCHAR(12) NOT NULL,
    to_user_id VARCHAR(12) NOT NULL,
    pending_count INT NOT NULL DEFAULT 1,
    latest_seq BIGINT NOT NULL DEFAULT 0,
    acked_seq BIGINT NOT NULL DEFAULT 0,
    updated_at DATETIME NOT NULL,
    UNIQUE KEY uq_pending_chat_pair (from_user_id, to_user_id),
    INDEX idx_pending_to (to_user_id),
    CONSTRAINT fk_pending_from FOREIGN KEY (from_user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_pending_to FOREIGN KEY (to_user_id) REFERENCES users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

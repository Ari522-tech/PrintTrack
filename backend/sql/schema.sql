-- PrintTrack MySQL Schema & Initial Seed Data
-- Engine: InnoDB, Charset: utf8mb4
-- Note: Hard deletes and cascading deletes are prohibited by design.

CREATE TABLE IF NOT EXISTS users (
    user_id INT NOT NULL AUTO_INCREMENT,
    full_name VARCHAR(100) NOT NULL,
    username VARCHAR(50) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role ENUM('staff_requester', 'print_operator') NOT NULL,
    PRIMARY KEY (user_id),
    UNIQUE KEY uk_users_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS print_requests (
    request_id INT NOT NULL AUTO_INCREMENT,
    requester_id INT NOT NULL,
    document_title VARCHAR(255) NOT NULL,
    page_count INT NOT NULL,
    copies INT NOT NULL,
    print_mode ENUM('black_and_white', 'color') NOT NULL,
    file_path VARCHAR(255) NOT NULL,
    status ENUM('pending', 'in_progress', 'ready') NOT NULL DEFAULT 'pending',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at DATETIME NULL DEFAULT NULL,
    PRIMARY KEY (request_id),
    KEY idx_print_requests_requester (requester_id),
    KEY idx_print_requests_active_status (deleted_at, status),
    CONSTRAINT fk_print_requests_requester
        FOREIGN KEY (requester_id)
        REFERENCES users (user_id)
        ON DELETE RESTRICT
        ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Seed exactly two preconfigured accounts (one per role).
-- staff1    -> StaffPass123!
-- operator1 -> OperatorPass123!
INSERT INTO users (full_name, username, password_hash, role)
SELECT 'Campus Staff', 'staff1', '$2y$10$9HTyGU18g7maG213t8ZDX.lKH0gIG9n0SB1tlqz81PfNXuShqzNSC', 'staff_requester'
WHERE NOT EXISTS (SELECT 1 FROM users WHERE username = 'staff1');

INSERT INTO users (full_name, username, password_hash, role)
SELECT 'Print Operator', 'operator1', '$2y$10$Jzvn0YywE2Ztx9Sj.ldpsOcvxdfQUmT7LYCy./xphYe.FXaTK8lBy', 'print_operator'
WHERE NOT EXISTS (SELECT 1 FROM users WHERE username = 'operator1');

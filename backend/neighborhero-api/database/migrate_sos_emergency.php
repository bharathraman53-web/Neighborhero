<?php
declare(strict_types=1);

require_once __DIR__ . '/../bootstrap.php';

use NeighborHero\Services\Database;

try {
    $pdo = Database::getConnection();
    echo "Connected to neighborhero_db successfully.\n";

    // 1. Add fcm_token column to users table if not exists
    $stmt = $pdo->prepare("SHOW COLUMNS FROM users LIKE 'fcm_token'");
    $stmt->execute();
    if ($stmt->rowCount() === 0) {
        $pdo->exec("ALTER TABLE users ADD COLUMN fcm_token VARCHAR(255) NULL AFTER avatar_url");
        echo "Added 'fcm_token' column to 'users' table.\n";
    } else {
        echo "'fcm_token' column already exists on 'users'.\n";
    }

    // 2. Create user_device_tokens table
    $pdo->exec("CREATE TABLE IF NOT EXISTS user_device_tokens (
        id VARCHAR(64) NOT NULL PRIMARY KEY,
        user_id VARCHAR(64) NOT NULL,
        fcm_token VARCHAR(255) NOT NULL,
        device_type VARCHAR(32) NOT NULL DEFAULT 'android',
        device_name VARCHAR(128) NULL,
        updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
        created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
        UNIQUE KEY uq_user_fcm (user_id, fcm_token),
        INDEX idx_user_tokens (user_id),
        CONSTRAINT fk_user_tokens_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
    echo "Verified 'user_device_tokens' table.\n";

    // 3. Create emergencies table
    $pdo->exec("CREATE TABLE IF NOT EXISTS emergencies (
        id VARCHAR(64) NOT NULL PRIMARY KEY,
        requester_id VARCHAR(64) NOT NULL,
        description TEXT NOT NULL,
        latitude DECIMAL(10, 7) NOT NULL,
        longitude DECIMAL(10, 7) NOT NULL,
        address VARCHAR(255) NULL,
        status ENUM('ACTIVE', 'RESPONDING', 'RESOLVED', 'CANCELLED') NOT NULL DEFAULT 'ACTIVE',
        responding_helper_id VARCHAR(64) NULL,
        responding_at TIMESTAMP NULL,
        resolved_at TIMESTAMP NULL,
        cancelled_at TIMESTAMP NULL,
        notified_helpers_count INT NOT NULL DEFAULT 0,
        created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
        updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
        INDEX idx_emergencies_status (status),
        INDEX idx_emergencies_requester (requester_id),
        INDEX idx_emergencies_helper (responding_helper_id),
        INDEX idx_emergencies_created (created_at DESC),
        CONSTRAINT fk_emergencies_requester FOREIGN KEY (requester_id) REFERENCES users(id) ON DELETE CASCADE,
        CONSTRAINT fk_emergencies_helper FOREIGN KEY (responding_helper_id) REFERENCES users(id) ON DELETE SET NULL
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
    echo "Verified 'emergencies' table.\n";

    // 4. Create emergency_responses table
    $pdo->exec("CREATE TABLE IF NOT EXISTS emergency_responses (
        id VARCHAR(64) NOT NULL PRIMARY KEY,
        emergency_id VARCHAR(64) NOT NULL,
        helper_id VARCHAR(64) NOT NULL,
        action ENUM('RESPOND', 'CANCEL_RESPONSE', 'ARRIVED') NOT NULL,
        created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
        INDEX idx_resp_emergency (emergency_id),
        INDEX idx_resp_helper (helper_id),
        CONSTRAINT fk_resp_emergency FOREIGN KEY (emergency_id) REFERENCES emergencies(id) ON DELETE CASCADE,
        CONSTRAINT fk_resp_helper FOREIGN KEY (helper_id) REFERENCES users(id) ON DELETE CASCADE
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
    echo "Verified 'emergency_responses' table.\n";

    echo "SOS Emergency migration completed successfully.\n";
} catch (\Throwable $e) {
    echo "Migration failed: " . $e->getMessage() . "\n";
    exit(1);
}

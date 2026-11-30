<?php
declare(strict_types=1);

require_once __DIR__ . '/../bootstrap.php';

use NeighborHero\Services\Database;

try {
    $pdo = Database::getConnection();
    echo "Connected to neighborhero_db for SOS V2 migration.\n";

    // 1. Expand emergencies.status ENUM non-destructively
    $pdo->exec("ALTER TABLE emergencies MODIFY COLUMN status ENUM(
        'ACTIVE',
        'RESPONDING',
        'ON_THE_WAY',
        'ARRIVED',
        'HELP_COMPLETED_PENDING_CONFIRMATION',
        'COMPLETED',
        'RESOLVED',
        'CANCELLED',
        'REPORTED'
    ) NOT NULL DEFAULT 'ACTIVE'");
    echo "Updated emergencies.status ENUM values.\n";

    // 2. Add lifecycle timestamp & problem reason columns safely if missing
    $columnsToAdd = [
        'on_the_way_at' => "ALTER TABLE emergencies ADD COLUMN on_the_way_at TIMESTAMP NULL AFTER responding_at",
        'arrived_at' => "ALTER TABLE emergencies ADD COLUMN arrived_at TIMESTAMP NULL AFTER on_the_way_at",
        'helper_completed_at' => "ALTER TABLE emergencies ADD COLUMN helper_completed_at TIMESTAMP NULL AFTER arrived_at",
        'requester_confirmed_at' => "ALTER TABLE emergencies ADD COLUMN requester_confirmed_at TIMESTAMP NULL AFTER helper_completed_at",
        'problem_reason' => "ALTER TABLE emergencies ADD COLUMN problem_reason TEXT NULL AFTER cancelled_at",
        'reported_at' => "ALTER TABLE emergencies ADD COLUMN reported_at TIMESTAMP NULL AFTER problem_reason",
    ];

    $dbName = (string)$pdo->query("SELECT DATABASE()")->fetchColumn();

    foreach ($columnsToAdd as $col => $sql) {
        $check = $pdo->prepare(
            "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS 
             WHERE TABLE_SCHEMA = :db AND TABLE_NAME = 'emergencies' AND COLUMN_NAME = :col"
        );
        $check->execute([':db' => $dbName, ':col' => $col]);
        if ((int)$check->fetchColumn() === 0) {
            $pdo->exec($sql);
            echo "Added column '{$col}' to emergencies.\n";
        } else {
            echo "Column '{$col}' already exists on emergencies.\n";
        }
    }

    // 3. Expand emergency_responses.action to VARCHAR(48) and add optional notes column
    $pdo->exec("ALTER TABLE emergency_responses MODIFY COLUMN action VARCHAR(48) NOT NULL");
    $notesCheck = $pdo->prepare(
        "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS 
         WHERE TABLE_SCHEMA = :db AND TABLE_NAME = 'emergency_responses' AND COLUMN_NAME = 'notes'"
    );
    $notesCheck->execute([':db' => $dbName]);
    if ((int)$notesCheck->fetchColumn() === 0) {
        $pdo->exec("ALTER TABLE emergency_responses ADD COLUMN notes TEXT NULL AFTER action");
        echo "Added 'notes' column to emergency_responses.\n";
    }

    // 4. Create sos_live_locations table
    $pdo->exec("CREATE TABLE IF NOT EXISTS sos_live_locations (
        emergency_id VARCHAR(64) NOT NULL PRIMARY KEY,
        helper_id VARCHAR(64) NOT NULL,
        latitude DECIMAL(10, 7) NOT NULL,
        longitude DECIMAL(10, 7) NOT NULL,
        heading DECIMAL(6, 2) NULL,
        accuracy DECIMAL(6, 2) NULL,
        speed DECIMAL(6, 2) NULL,
        is_active TINYINT(1) NOT NULL DEFAULT 1,
        updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
        INDEX idx_sos_ll_helper (helper_id),
        CONSTRAINT fk_sos_ll_emergency FOREIGN KEY (emergency_id) REFERENCES emergencies(id) ON DELETE CASCADE,
        CONSTRAINT fk_sos_ll_helper FOREIGN KEY (helper_id) REFERENCES users(id) ON DELETE CASCADE
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci");
    echo "Verified 'sos_live_locations' table.\n";

    echo "SOS V2 migration completed successfully.\n";
} catch (\Throwable $e) {
    echo "SOS V2 migration failed: " . $e->getMessage() . "\n";
    exit(1);
}

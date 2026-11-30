<?php
/**
 * Migration: Points System V2
 *
 * Adds:
 *   1. users.sos_completed_count     (INT NOT NULL DEFAULT 0)
 *   2. users.sos_bonus_points_earned (INT NOT NULL DEFAULT 0)
 *   3. community_points_ledger.sos_id (VARCHAR(64) NULL, FK -> emergencies.id ON DELETE SET NULL)
 *   4. community_points_ledger.reward_type (VARCHAR(32) NOT NULL DEFAULT 'TASK_COMPLETION')
 *   5. UNIQUE KEY uq_ledger_sos_reward (sos_id, reward_type)
 *      to enforce idempotent duplicate-prevention per SOS ID + reward type at DB level.
 *   6. Drops redundant uq_ledger_user_req_reason if created by an earlier draft.
 *
 * Safe for existing data — only adds columns/indexes, never resets balances.
 */

declare(strict_types=1);

$host   = '127.0.0.1';
$dbname = 'neighborhero_db';
$user   = 'root';
$pass   = '';

try {
    $pdo = new PDO("mysql:host=$host;dbname=$dbname;charset=utf8mb4", $user, $pass, [
        PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
    ]);
    echo "[OK] Connected to neighborhero_db\n";
} catch (Exception $e) {
    echo "[FAIL] DB connection failed: " . $e->getMessage() . "\n";
    exit(1);
}

$steps = [];

// 1. Add sos_completed_count column to users
$steps[] = [
    'desc' => "Add users.sos_completed_count",
    'sql'  => "ALTER TABLE users ADD COLUMN sos_completed_count INT NOT NULL DEFAULT 0 AFTER completed_tasks_count",
    'run_when' => 'zero',
    'check' => "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = :db AND TABLE_NAME = 'users' AND COLUMN_NAME = 'sos_completed_count'",
];

// 2. Add sos_bonus_points_earned column to users
$steps[] = [
    'desc' => "Add users.sos_bonus_points_earned",
    'sql'  => "ALTER TABLE users ADD COLUMN sos_bonus_points_earned INT NOT NULL DEFAULT 0 AFTER sos_completed_count",
    'run_when' => 'zero',
    'check' => "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = :db AND TABLE_NAME = 'users' AND COLUMN_NAME = 'sos_bonus_points_earned'",
];

// 3. Drop redundant uq_ledger_user_req_reason if present (uq_user_request_reason already exists)
$steps[] = [
    'desc' => "Drop redundant index uq_ledger_user_req_reason if present",
    'sql'  => "ALTER TABLE community_points_ledger DROP INDEX uq_ledger_user_req_reason",
    'run_when' => 'positive',
    'check' => "SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = :db AND TABLE_NAME = 'community_points_ledger' AND INDEX_NAME = 'uq_ledger_user_req_reason'",
];

// 4. Add sos_id column to community_points_ledger
$steps[] = [
    'desc' => "Add community_points_ledger.sos_id",
    'sql'  => "ALTER TABLE community_points_ledger ADD COLUMN sos_id VARCHAR(64) NULL AFTER request_id",
    'run_when' => 'zero',
    'check' => "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = :db AND TABLE_NAME = 'community_points_ledger' AND COLUMN_NAME = 'sos_id'",
];

// 5. Add reward_type column to community_points_ledger
$steps[] = [
    'desc' => "Add community_points_ledger.reward_type",
    'sql'  => "ALTER TABLE community_points_ledger ADD COLUMN reward_type VARCHAR(32) NOT NULL DEFAULT 'TASK_COMPLETION' AFTER points",
    'run_when' => 'zero',
    'check' => "SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = :db AND TABLE_NAME = 'community_points_ledger' AND COLUMN_NAME = 'reward_type'",
];

// 6. Add UNIQUE KEY uq_ledger_sos_reward (sos_id, reward_type)
//    Note: MySQL allows multiple rows where sos_id IS NULL (normal tasks),
//    while strictly preventing duplicate SOS_COMPLETION or SOS_BONUS rewards per SOS ID.
$steps[] = [
    'desc' => "Add UNIQUE KEY uq_ledger_sos_reward (sos_id, reward_type)",
    'sql'  => "ALTER TABLE community_points_ledger ADD UNIQUE KEY uq_ledger_sos_reward (sos_id, reward_type)",
    'run_when' => 'zero',
    'check' => "SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS WHERE TABLE_SCHEMA = :db AND TABLE_NAME = 'community_points_ledger' AND INDEX_NAME = 'uq_ledger_sos_reward'",
];

// 7. Add FK constraint fk_ledger_sos referencing emergencies(id) ON DELETE SET NULL
$steps[] = [
    'desc' => "Add FK constraint fk_ledger_sos",
    'sql'  => "ALTER TABLE community_points_ledger ADD CONSTRAINT fk_ledger_sos FOREIGN KEY (sos_id) REFERENCES emergencies(id) ON DELETE SET NULL",
    'run_when' => 'zero',
    'check' => "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS WHERE TABLE_SCHEMA = :db AND TABLE_NAME = 'community_points_ledger' AND CONSTRAINT_NAME = 'fk_ledger_sos'",
];

foreach ($steps as $step) {
    echo "\n[STEP] {$step['desc']}...\n";

    $checkStmt = $pdo->prepare($step['check']);
    $checkStmt->execute([':db' => $dbname]);
    $count = (int)$checkStmt->fetchColumn();

    $shouldRun = ($step['run_when'] === 'zero' && $count === 0)
              || ($step['run_when'] === 'positive' && $count > 0);

    if (!$shouldRun) {
        echo "  [SKIP] Already up to date.\n";
        continue;
    }

    try {
        $pdo->exec($step['sql']);
        echo "  [OK] Done.\n";
    } catch (Exception $e) {
        echo "  [FAIL] " . $e->getMessage() . "\n";
        exit(1);
    }
}

echo "\n[DONE] migrate_points_v2.php completed successfully.\n";

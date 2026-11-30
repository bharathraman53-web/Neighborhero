<?php
declare(strict_types=1);

namespace NeighborHero\Repositories;

use PDO;

class DeviceTokenRepository {
    private PDO $pdo;

    public function __construct(PDO $pdo) {
        $this->pdo = $pdo;
    }

    public static function maskToken(string $token): string {
        $token = trim($token);
        if (strlen($token) <= 10) {
            return substr($token, 0, 2) . '***';
        }
        return substr($token, 0, 6) . '...' . substr($token, -4);
    }

    public static function isDevFallbackToken(string $token): bool {
        $trimmed = trim($token);
        return strpos($trimmed, 'fcm_dev_') === 0 && strlen($trimmed) < 40;
    }

    public static function isNonProductionToken(string $token): bool {
        $trimmed = trim($token);
        return strpos($trimmed, 'fcm_dev_') === 0 || strpos($trimmed, 'fcm_test_') === 0;
    }

    /**
     * Upsert a device FCM token for a user.
     * Deactivates superseded active tokens on the SAME device while preserving valid tokens
     * on other devices belonging to the same user, and detaches this token from any previous user.
     */
    public function upsertToken(string $userId, string $fcmToken, string $deviceType = 'android', ?string $deviceName = null): bool {
        $fcmToken = trim($fcmToken);
        if ($fcmToken === '') {
            return false;
        }

        $cleanDeviceType = trim($deviceType) !== '' ? trim($deviceType) : 'android';
        $cleanDeviceName = ($deviceName !== null && trim($deviceName) !== '') ? trim($deviceName) : null;

        // 1. Deactivate this same token if it was previously active on another user (account switch)
        $switchStmt = $this->pdo->prepare(
            "UPDATE user_device_tokens
             SET is_active = 0
             WHERE fcm_token = :token AND user_id != :uid AND is_active = 1"
        );
        $switchStmt->execute([':token' => $fcmToken, ':uid' => $userId]);
        try {
            $clearPrevUserCol = $this->pdo->prepare(
                "UPDATE users SET fcm_token = NULL WHERE fcm_token = :token AND id != :uid"
            );
            $clearPrevUserCol->execute([':token' => $fcmToken, ':uid' => $userId]);
        } catch (\Throwable $e) {
            error_log("[DeviceTokenRepository] Failed clearing previous user fcm_token: " . $e->getMessage());
        }

        // 2. If a real replacement token arrives for a known device, deactivate superseded tokens on THAT same device only
        if ($cleanDeviceName !== null) {
            $deactivateSameDevice = $this->pdo->prepare(
                "UPDATE user_device_tokens
                 SET is_active = 0
                 WHERE user_id = :uid
                   AND device_type = :dtype
                   AND device_name = :dname
                   AND fcm_token != :token
                   AND is_active = 1"
            );
            $deactivateSameDevice->execute([
                ':uid' => $userId,
                ':dtype' => $cleanDeviceType,
                ':dname' => $cleanDeviceName,
                ':token' => $fcmToken,
            ]);
        }

        // 3. Remove obsolete non-genuine fcm_dev_ fallback entries for this user when a non-fallback token is registered
        if (!self::isNonProductionToken($fcmToken)) {
            $pruneFallback = $this->pdo->prepare(
                "DELETE FROM user_device_tokens
                 WHERE user_id = :uid AND fcm_token LIKE 'fcm_dev_%' AND CHAR_LENGTH(fcm_token) < 40"
            );
            $pruneFallback->execute([':uid' => $userId]);
        }

        // 4. Update latest token summary on users table
        try {
            $userStmt = $this->pdo->prepare("UPDATE users SET fcm_token = :token WHERE id = :uid");
            $userStmt->execute([':token' => $fcmToken, ':uid' => $userId]);
        } catch (\Throwable $e) {
            error_log("[DeviceTokenRepository] Failed updating users.fcm_token: " . $e->getMessage());
        }

        // 5. Insert or reactivate this token row cleanly
        $id = 'tok_' . bin2hex(random_bytes(10));
        $stmt = $this->pdo->prepare(
            "INSERT INTO user_device_tokens (id, user_id, fcm_token, device_type, device_name, is_active, last_seen_at, updated_at, created_at)
             VALUES (:id, :user_id, :fcm_token, :device_type, :device_name, 1, NOW(), NOW(), NOW())
             ON DUPLICATE KEY UPDATE
                device_type = VALUES(device_type),
                device_name = COALESCE(VALUES(device_name), device_name),
                is_active = 1,
                last_seen_at = NOW(),
                updated_at = NOW()"
        );

        return $stmt->execute([
            ':id' => $id,
            ':user_id' => $userId,
            ':fcm_token' => $fcmToken,
            ':device_type' => $cleanDeviceType,
            ':device_name' => $cleanDeviceName,
        ]);
    }

    /**
     * Get active device tokens for a list of user IDs.
     * Targets active rows in user_device_tokens per user; falls back to users.fcm_token only when
     * a user has no active entries in user_device_tokens.
     *
     * @param array<string> $userIds
     * @return array<string>
     */
    public function getTokensForUsers(array $userIds): array {
        $cleanIds = array_values(array_unique(array_filter(array_map('strval', $userIds), fn($id) => trim($id) !== '')));
        if (empty($cleanIds)) {
            return [];
        }

        $placeholders = implode(',', array_fill(0, count($cleanIds), '?'));

        $stmt = $this->pdo->prepare(
            "SELECT user_id, fcm_token
             FROM user_device_tokens
             WHERE user_id IN ($placeholders)
               AND is_active = 1
               AND fcm_token IS NOT NULL
               AND fcm_token != ''"
        );
        $stmt->execute($cleanIds);
        $rows = $stmt->fetchAll(PDO::FETCH_ASSOC) ?: [];

        $byUser = [];
        foreach ($rows as $row) {
            $uid = (string)$row['user_id'];
            $tok = trim((string)$row['fcm_token']);
            if ($tok !== '') {
                $byUser[$uid][] = $tok;
            }
        }

        // Only query legacy users.fcm_token for users who had zero active user_device_tokens rows
        $missingUsers = array_values(array_diff($cleanIds, array_keys($byUser)));
        if (!empty($missingUsers)) {
            $mPlaceholders = implode(',', array_fill(0, count($missingUsers), '?'));
            $stmt2 = $this->pdo->prepare(
                "SELECT id AS user_id, fcm_token
                 FROM users
                 WHERE id IN ($mPlaceholders)
                   AND fcm_token IS NOT NULL
                   AND fcm_token != ''"
            );
            $stmt2->execute($missingUsers);
            foreach ($stmt2->fetchAll(PDO::FETCH_ASSOC) ?: [] as $row) {
                $uid = (string)$row['user_id'];
                $tok = trim((string)$row['fcm_token']);
                if ($tok !== '' && !self::isDevFallbackToken($tok)) {
                    $byUser[$uid][] = $tok;
                }
            }
        }

        $selected = [];
        foreach ($byUser as $tokens) {
            $unique = array_values(array_unique($tokens));
            // Exclude dev fallback tokens completely when genuine or test tokens exist
            $nonDev = array_values(array_filter($unique, fn($t) => !self::isDevFallbackToken($t)));
            $genuine = array_values(array_filter($nonDev, fn($t) => !self::isNonProductionToken($t)));

            if (!empty($genuine)) {
                $selected = array_merge($selected, $genuine);
            } elseif (!empty($nonDev)) {
                $selected = array_merge($selected, $nonDev);
            }
        }

        return array_values(array_unique($selected));
    }

    /**
     * Get active tokens for a single user.
     */
    public function getTokensForUser(string $userId): array {
        return $this->getTokensForUsers([$userId]);
    }

    /**
     * Remove a stale/unregistered token completely.
     */
    public function removeToken(string $fcmToken): bool {
        $stmt = $this->pdo->prepare("DELETE FROM user_device_tokens WHERE fcm_token = :token");
        $stmt->execute([':token' => $fcmToken]);

        $stmt2 = $this->pdo->prepare("UPDATE users SET fcm_token = NULL WHERE fcm_token = :token");
        $stmt2->execute([':token' => $fcmToken]);

        return true;
    }

    /**
     * Deactivate ONLY the logged-out device's FCM token for a user, preserving tokens
     * registered to other devices belonging to the same user.
     */
    public function deactivateDeviceToken(string $userId, ?string $fcmToken = null, ?string $deviceName = null): bool {
        $cleanToken = $fcmToken !== null ? trim($fcmToken) : '';
        $cleanDevice = $deviceName !== null ? trim($deviceName) : '';

        if ($cleanToken !== '') {
            $stmt = $this->pdo->prepare(
                "UPDATE user_device_tokens
                 SET is_active = 0, updated_at = NOW()
                 WHERE user_id = :uid AND fcm_token = :token"
            );
            $stmt->execute([':uid' => $userId, ':token' => $cleanToken]);

            // Clear legacy users.fcm_token only if it holds this device's token
            try {
                $clr = $this->pdo->prepare(
                    "UPDATE users SET fcm_token = NULL WHERE id = :uid AND fcm_token = :token"
                );
                $clr->execute([':uid' => $userId, ':token' => $cleanToken]);
            } catch (\Throwable $e) {
                error_log("[DeviceTokenRepository] Failed clearing legacy users.fcm_token for logout: " . $e->getMessage());
            }
            return true;
        }

        if ($cleanDevice !== '') {
            $findStmt = $this->pdo->prepare(
                "SELECT fcm_token FROM user_device_tokens WHERE user_id = :uid AND device_name = :dname"
            );
            $findStmt->execute([':uid' => $userId, ':dname' => $cleanDevice]);
            $deviceTokens = $findStmt->fetchAll(PDO::FETCH_COLUMN) ?: [];

            $stmt = $this->pdo->prepare(
                "UPDATE user_device_tokens
                 SET is_active = 0, updated_at = NOW()
                 WHERE user_id = :uid AND device_name = :dname"
            );
            $stmt->execute([':uid' => $userId, ':dname' => $cleanDevice]);

            if (!empty($deviceTokens)) {
                try {
                    $placeholders = implode(',', array_fill(0, count($deviceTokens), '?'));
                    $clr = $this->pdo->prepare(
                        "UPDATE users SET fcm_token = NULL WHERE id = ? AND fcm_token IN ($placeholders)"
                    );
                    $clr->execute(array_merge([$userId], array_values($deviceTokens)));
                } catch (\Throwable $e) {
                    error_log("[DeviceTokenRepository] Failed clearing device legacy fcm_token: " . $e->getMessage());
                }
            }
            return true;
        }

        return false;
    }

    /**
     * Deactivate active tokens for a user (or specific device) on logout/unregistration.
     */
    public function deactivateUserTokens(string $userId, ?string $deviceName = null): void {
        if ($deviceName !== null && trim($deviceName) !== '') {
            $this->deactivateDeviceToken($userId, null, $deviceName);
            return;
        }
        $stmt = $this->pdo->prepare("UPDATE user_device_tokens SET is_active = 0 WHERE user_id = :uid");
        $stmt->execute([':uid' => $userId]);
        try {
            $clr = $this->pdo->prepare("UPDATE users SET fcm_token = NULL WHERE id = :uid");
            $clr->execute([':uid' => $userId]);
        } catch (\Throwable $_) {}
    }
}

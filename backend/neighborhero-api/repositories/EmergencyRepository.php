<?php
declare(strict_types=1);

namespace NeighborHero\Repositories;

use NeighborHero\Services\FcmService;
use PDO;

class EmergencyRepository {
    private PDO $pdo;
    private int $expirationMinutes;
    private int $locationStaleSeconds;

    // Approximate coordinates for known neighborhoods if GPS is not set
    private const NEIGHBORHOOD_COORDS = [
        'maplewood'   => ['lat' => 37.7749, 'lng' => -122.4194],
        'oakridge'    => ['lat' => 37.7833, 'lng' => -122.4167],
        'greenwood'   => ['lat' => 37.7690, 'lng' => -122.4467],
        'downtown'    => ['lat' => 37.7879, 'lng' => -122.4075],
        'riverside'   => ['lat' => 37.7550, 'lng' => -122.4200],
        'pinecrest'   => ['lat' => 37.7950, 'lng' => -122.3950],
        'cedar grove' => ['lat' => 37.7620, 'lng' => -122.4350],
        'west end'    => ['lat' => 37.7700, 'lng' => -122.4500],
    ];

    public function __construct(PDO $pdo, ?int $expirationMinutes = null, ?int $locationStaleSeconds = null) {
        $this->pdo = $pdo;
        $cfgFile = __DIR__ . '/../config/sos.php';
        $cfg = file_exists($cfgFile) ? require $cfgFile : [];
        $this->expirationMinutes = max(1, (int)($expirationMinutes ?? ($cfg['expiration_minutes'] ?? 60)));
        $this->locationStaleSeconds = max(10, (int)($locationStaleSeconds ?? ($cfg['location_stale_seconds'] ?? 180)));
    }

    public function setExpirationMinutes(int $minutes): void {
        $this->expirationMinutes = max(1, $minutes);
    }

    public function setLocationStaleSeconds(int $seconds): void {
        $this->locationStaleSeconds = max(10, $seconds);
    }

    public const ACTIVE_STATUSES = [
        'ACTIVE',
        'RESPONDING',
        'ON_THE_WAY',
        'ARRIVED',
        'HELP_COMPLETED_PENDING_CONFIRMATION',
    ];

    /**
     * Atomically expire unanswered, unassigned ACTIVE SOS emergencies past the configured duration.
     * Never expires emergencies that have an assigned helper or are already being handled.
     *
     * @return array<array> Newly expired emergencies (for single-shot requester notification)
     */
    public function expireStaleActiveEmergencies(): array {
        $expired = [];
        try {
            $findStmt = $this->pdo->prepare(
                "SELECT id, requester_id
                 FROM emergencies
                 WHERE status = 'ACTIVE'
                   AND responding_helper_id IS NULL
                   AND created_at <= (NOW() - INTERVAL :mins MINUTE)"
            );
            $findStmt->bindValue(':mins', $this->expirationMinutes, PDO::PARAM_INT);
            $findStmt->execute();
            $candidates = $findStmt->fetchAll(PDO::FETCH_ASSOC) ?: [];

            foreach ($candidates as $cand) {
                $eid = (string)$cand['id'];
                $reqId = (string)$cand['requester_id'];

                $updStmt = $this->pdo->prepare(
                    "UPDATE emergencies
                     SET status = 'EXPIRED',
                         expired_at = COALESCE(expired_at, NOW())
                     WHERE id = :id
                       AND status = 'ACTIVE'
                       AND responding_helper_id IS NULL
                       AND created_at <= (NOW() - INTERVAL :mins MINUTE)"
                );
                $updStmt->bindValue(':id', $eid);
                $updStmt->bindValue(':mins', $this->expirationMinutes, PDO::PARAM_INT);
                $updStmt->execute();

                // Atomic lock check: only the winning concurrent request records audit and notifies requester
                if ($updStmt->rowCount() === 1) {
                    $this->deactivateLocationSharing($eid);
                    $this->recordAudit($eid, $reqId, 'EXPIRE', 'Expired automatically after no helper accepted.');
                    $em = $this->findById($eid);
                    if ($em) {
                        $this->notifyRequesterOfExpiration($em);
                        $expired[] = $em;
                    }
                }
            }
        } catch (\Throwable $e) {
            error_log("[EmergencyRepository] Expiration sweep error: " . $e->getMessage());
        }
        return $expired;
    }

    private function notifyRequesterOfExpiration(array $emergency): void {
        try {
            $reqId = (string)$emergency['requester_id'];
            $eid = (string)$emergency['id'];
            $notifRepo = new NotificationRepository($this->pdo);
            $notifRepo->create([
                'user_id' => $reqId,
                'title' => 'SOS Alert Expired',
                'message' => 'Your unanswered SOS emergency alert has expired. Open NeighborHero if you still need assistance.',
                'type' => 'SOS_RESPONDING',
                'related_request_id' => $eid,
            ]);

            $tokenRepo = new DeviceTokenRepository($this->pdo);
            $tokens = $tokenRepo->getTokensForUser($reqId);
            if (!empty($tokens)) {
                $fcm = new FcmService();
                $fcm->sendSosExpiredAlert($tokens, $emergency);
            }
        } catch (\Throwable $e) {
            error_log("[EmergencyRepository] Failed notifying requester of SOS expiration: " . $e->getMessage());
        }
    }

    /**
     * Check whether the requester already has any non-terminal SOS emergency in progress.
     * Expires stale unanswered ACTIVE emergencies first so legitimately expired alerts do not block new SOS creation.
     */
    public function hasActiveNonTerminalEmergency(string $requesterId): bool {
        $this->expireStaleActiveEmergencies();
        $stmt = $this->pdo->prepare(
            "SELECT id FROM emergencies
             WHERE requester_id = :requester_id
               AND status IN ('ACTIVE', 'RESPONDING', 'ON_THE_WAY', 'ARRIVED', 'HELP_COMPLETED_PENDING_CONFIRMATION')
             LIMIT 1"
        );
        $stmt->execute([':requester_id' => $requesterId]);

        return (bool)$stmt->fetchColumn();
    }

    /**
     * Backward-compatible alias delegating to non-terminal check.
     */
    public function hasRecentActiveEmergency(string $requesterId, int $minutes = 15): bool {
        return $this->hasActiveNonTerminalEmergency($requesterId);
    }

    /**
     * Create a new SOS emergency.
     */
    public function createEmergency(
        string $requesterId,
        string $description,
        float $latitude,
        float $longitude,
        ?string $address = null
    ): array {
        $id = 'sos_' . bin2hex(random_bytes(10));

        $stmt = $this->pdo->prepare(
            "INSERT INTO emergencies (
                id, requester_id, description, latitude, longitude, address, 
                status, notified_helpers_count, created_at, updated_at
            ) VALUES (
                :id, :requester_id, :description, :latitude, :longitude, :address,
                'ACTIVE', 0, NOW(), NOW()
            )"
        );

        $stmt->execute([
            ':id' => $id,
            ':requester_id' => $requesterId,
            ':description' => $description,
            ':latitude' => $latitude,
            ':longitude' => $longitude,
            ':address' => $address ?: 'Current GPS Location',
        ]);

        return $this->findById($id) ?? [
            'id' => $id,
            'requester_id' => $requesterId,
            'description' => $description,
            'latitude' => $latitude,
            'longitude' => $longitude,
            'address' => $address,
            'status' => 'ACTIVE',
            'notified_helpers_count' => 0,
            'created_at' => date('Y-m-d H:i:s'),
        ];
    }

    /**
     * Find verified helpers within specified radius (default 5.0 km) using Haversine distance formula.
     * Excludes requester. Requires helper to be verified and available today.
     *
     * @return array<array{id: string, name: string, distance_km: float, fcm_token: ?string}>
     */
    public function findNearbyVerifiedHelpers(
        float $targetLat,
        float $targetLng,
        string $excludeRequesterId,
        float $radiusKm = 5.0
    ): array {
        // Query verified, available helper accounts with stored GPS coordinates (exclude requester accounts and users without GPS)
        $sql = "SELECT DISTINCT u.id, u.full_name AS name, u.phone, u.neighborhood,
                       u.latitude, u.longitude, u.fcm_token, u.avatar_url
                FROM users u
                LEFT JOIN helper_skills hs ON u.id = hs.user_id
                WHERE u.is_verified = 1
                  AND COALESCE(u.is_available_today, 1) = 1
                  AND (u.role IN ('helper', 'both') OR (COALESCE(u.role, '') != 'requester' AND hs.skill_name IS NOT NULL))
                  AND u.latitude IS NOT NULL
                  AND u.longitude IS NOT NULL
                  AND u.id != :exclude_id";

        $stmt = $this->pdo->prepare($sql);
        $stmt->execute([':exclude_id' => $excludeRequesterId]);
        $candidates = $stmt->fetchAll(PDO::FETCH_ASSOC);

        $nearbyHelpers = [];
        $earthRadiusKm = 6371.0;

        foreach ($candidates as $candidate) {
            if ($candidate['latitude'] === null || $candidate['longitude'] === null) {
                continue;
            }
            $hLat = (float)$candidate['latitude'];
            $hLng = (float)$candidate['longitude'];

            // Haversine formula calculation
            $dLat = deg2rad($targetLat - $hLat);
            $dLng = deg2rad($targetLng - $hLng);
            $a = sin($dLat / 2) * sin($dLat / 2) +
                 cos(deg2rad($hLat)) * cos(deg2rad($targetLat)) *
                 sin($dLng / 2) * sin($dLng / 2);
            $c = 2 * atan2(sqrt($a), sqrt(1 - $a));
            $distanceKm = $earthRadiusKm * $c;

            if ($distanceKm <= $radiusKm) {
                $nearbyHelpers[] = [
                    'id' => (string)$candidate['id'],
                    'name' => (string)$candidate['name'],
                    'phone_number' => (string)($candidate['phone'] ?? ''),
                    'neighborhood' => (string)($candidate['neighborhood'] ?? ''),
                    'distance_km' => round($distanceKm, 2),
                    'fcm_token' => $candidate['fcm_token'] ?: null,
                    'avatar_url' => $candidate['avatar_url'] ?: null,
                ];
            }
        }

        // Sort by nearest distance first
        usort($nearbyHelpers, fn($a, $b) => $a['distance_km'] <=> $b['distance_km']);

        return $nearbyHelpers;
    }

    /**
     * Update count of notified helpers for an emergency.
     */
    public function updateNotifiedCount(string $emergencyId, int $count): void {
        $stmt = $this->pdo->prepare("UPDATE emergencies SET notified_helpers_count = :count WHERE id = :id");
        $stmt->execute([':count' => $count, ':id' => $emergencyId]);
    }

    /**
     * Find emergency by ID with full requester and helper details.
     */
    public function findById(string $emergencyId): ?array {
        $stmt = $this->pdo->prepare(
            "SELECT e.*,
                    req.full_name AS requester_name,
                    req.phone AS requester_phone,
                    req.avatar_url AS requester_avatar,
                    hlp.full_name AS helper_name,
                    hlp.phone AS helper_phone,
                    hlp.avatar_url AS helper_avatar,
                    ll.latitude AS live_helper_lat,
                    ll.longitude AS live_helper_lng,
                    ll.is_active AS live_is_active,
                    ll.updated_at AS live_updated_at
             FROM emergencies e
             LEFT JOIN users req ON e.requester_id = req.id
             LEFT JOIN users hlp ON e.responding_helper_id = hlp.id
             LEFT JOIN sos_live_locations ll ON e.id = ll.emergency_id
             WHERE e.id = :id
             LIMIT 1"
        );
        $stmt->execute([':id' => $emergencyId]);
        $row = $stmt->fetch(PDO::FETCH_ASSOC);

        if (!$row) {
            return null;
        }

        return $this->formatEmergency($row);
    }

    /**
     * Get the latest ongoing SOS emergency where the user is either the requester or assigned helper.
     */
    public function getMyActiveEmergency(string $userId): ?array {
        $this->expireStaleActiveEmergencies();
        $stmt = $this->pdo->prepare(
            "SELECT e.*,
                    req.full_name AS requester_name,
                    req.phone AS requester_phone,
                    req.avatar_url AS requester_avatar,
                    hlp.full_name AS helper_name,
                    hlp.phone AS helper_phone,
                    hlp.avatar_url AS helper_avatar,
                    ll.latitude AS live_helper_lat,
                    ll.longitude AS live_helper_lng,
                    ll.is_active AS live_is_active,
                    ll.updated_at AS live_updated_at
             FROM emergencies e
             LEFT JOIN users req ON e.requester_id = req.id
             LEFT JOIN users hlp ON e.responding_helper_id = hlp.id
             LEFT JOIN sos_live_locations ll ON e.id = ll.emergency_id
             WHERE (e.requester_id = :uid1 OR e.responding_helper_id = :uid2)
               AND e.status IN ('ACTIVE', 'RESPONDING', 'ON_THE_WAY', 'ARRIVED', 'HELP_COMPLETED_PENDING_CONFIRMATION')
             ORDER BY e.created_at DESC
             LIMIT 1"
        );
        $stmt->execute([':uid1' => $userId, ':uid2' => $userId]);
        $row = $stmt->fetch(PDO::FETCH_ASSOC);

        if (!$row) {
            return null;
        }

        return $this->formatEmergency($row);
    }

    /**
     * List active and in-progress emergencies, optionally sorted by distance.
     */
    public function getActiveEmergencies(?float $lat = null, ?float $lng = null, float $radiusKm = 20.0): array {
        $this->expireStaleActiveEmergencies();
        $stmt = $this->pdo->prepare(
            "SELECT e.*,
                    req.full_name AS requester_name,
                    req.phone AS requester_phone,
                    req.avatar_url AS requester_avatar,
                    hlp.full_name AS helper_name,
                    hlp.phone AS helper_phone,
                    hlp.avatar_url AS helper_avatar
             FROM emergencies e
             LEFT JOIN users req ON e.requester_id = req.id
             LEFT JOIN users hlp ON e.responding_helper_id = hlp.id
             WHERE e.status IN ('ACTIVE', 'RESPONDING', 'ON_THE_WAY', 'ARRIVED')
             ORDER BY e.created_at DESC"
        );
        $stmt->execute();
        $rows = $stmt->fetchAll(PDO::FETCH_ASSOC);

        $results = [];
        $earthRadiusKm = 6371.0;

        foreach ($rows as $row) {
            $formatted = $this->formatEmergency($row);

            if ($lat !== null && $lng !== null) {
                $eLat = (float)$row['latitude'];
                $eLng = (float)$row['longitude'];
                $dLat = deg2rad($lat - $eLat);
                $dLng = deg2rad($lng - $eLng);
                $a = sin($dLat / 2) * sin($dLat / 2) +
                     cos(deg2rad($eLat)) * cos(deg2rad($lat)) *
                     sin($dLng / 2) * sin($dLng / 2);
                $c = 2 * atan2(sqrt($a), sqrt(1 - $a));
                $distanceKm = $earthRadiusKm * $c;
                $formatted['distance_km'] = round($distanceKm, 2);

                if ($distanceKm <= $radiusKm) {
                    $results[] = $formatted;
                }
            } else {
                $results[] = $formatted;
            }
        }

        if ($lat !== null && $lng !== null) {
            usort($results, fn($a, $b) => ($a['distance_km'] ?? 0) <=> ($b['distance_km'] ?? 0));
        }

        return $results;
    }

    /**
     * Atomic helper acceptance: prevents requester from accepting own SOS and prevents duplicate claims.
     */
    public function respondToEmergency(string $emergencyId, string $helperId): array {
        $this->expireStaleActiveEmergencies();
        // Atomic update only when status is strictly ACTIVE and actor is not the requester
        $stmt = $this->pdo->prepare(
            "UPDATE emergencies 
             SET status = 'RESPONDING',
                 responding_helper_id = :helper_id,
                 responding_at = NOW()
             WHERE id = :id AND status = 'ACTIVE' AND requester_id != :req_check"
        );
        $stmt->execute([':helper_id' => $helperId, ':id' => $emergencyId, ':req_check' => $helperId]);

        if ($stmt->rowCount() === 0) {
            // Determine reason for failure
            $current = $this->findById($emergencyId);
            if (!$current) {
                return ['success' => false, 'code' => 404, 'message' => 'Emergency alert not found'];
            }
            if ($current['requester_id'] === $helperId) {
                return ['success' => false, 'code' => 403, 'message' => 'You cannot accept your own SOS emergency.'];
            }
            if (in_array($current['status'], ['RESPONDING', 'ON_THE_WAY', 'ARRIVED'], true)) {
                return [
                    'success' => false,
                    'code' => 409,
                    'message' => 'This emergency has already been claimed by another helper.',
                    'emergency' => $current,
                ];
            }
            if ($current['status'] === 'EXPIRED') {
                return [
                    'success' => false,
                    'code' => 400,
                    'message' => 'This SOS emergency alert has expired.',
                    'emergency' => $current,
                ];
            }
            return [
                'success' => false,
                'code' => 400,
                'message' => "Emergency is already {$current['status']}.",
                'emergency' => $current,
            ];
        }

        $this->recordAudit($emergencyId, $helperId, 'RESPOND');

        $updated = $this->findById($emergencyId);
        return [
            'success' => true,
            'code' => 200,
            'message' => 'You are now responding to this emergency.',
            'emergency' => $updated,
        ];
    }

    /**
     * Assigned helper marks status as ON_THE_WAY.
     */
    public function markOnTheWay(string $emergencyId, string $helperId): array {
        $stmt = $this->pdo->prepare(
            "UPDATE emergencies
             SET status = 'ON_THE_WAY',
                 on_the_way_at = COALESCE(on_the_way_at, NOW())
             WHERE id = :id
               AND responding_helper_id = :helper_id
               AND status = 'RESPONDING'"
        );
        $stmt->execute([':id' => $emergencyId, ':helper_id' => $helperId]);

        if ($stmt->rowCount() === 0) {
            $current = $this->findById($emergencyId);
            if (!$current) {
                return ['success' => false, 'code' => 404, 'message' => 'Emergency alert not found'];
            }
            if (($current['responding_helper_id'] ?? '') !== $helperId) {
                return ['success' => false, 'code' => 403, 'message' => 'Only the assigned helper can update travel status.'];
            }
            if ($current['status'] === 'ON_THE_WAY') {
                return ['success' => false, 'code' => 409, 'message' => 'Emergency is already marked as ON_THE_WAY.', 'emergency' => $current];
            }
            return ['success' => false, 'code' => 400, 'message' => "Cannot mark On The Way when status is {$current['status']}.", 'emergency' => $current];
        }

        $this->recordAudit($emergencyId, $helperId, 'ON_THE_WAY');

        return [
            'success' => true,
            'code' => 200,
            'message' => 'Status updated to On The Way.',
            'emergency' => $this->findById($emergencyId),
        ];
    }

    /**
     * Assigned helper marks status as ARRIVED.
     */
    public function markArrived(string $emergencyId, string $helperId): array {
        $stmt = $this->pdo->prepare(
            "UPDATE emergencies
             SET status = 'ARRIVED',
                 arrived_at = COALESCE(arrived_at, NOW())
             WHERE id = :id
               AND responding_helper_id = :helper_id
               AND status IN ('RESPONDING', 'ON_THE_WAY')"
        );
        $stmt->execute([':id' => $emergencyId, ':helper_id' => $helperId]);

        if ($stmt->rowCount() === 0) {
            $current = $this->findById($emergencyId);
            if (!$current) {
                return ['success' => false, 'code' => 404, 'message' => 'Emergency alert not found'];
            }
            if (($current['responding_helper_id'] ?? '') !== $helperId) {
                return ['success' => false, 'code' => 403, 'message' => 'Only the assigned helper can mark arrival.'];
            }
            if ($current['status'] === 'ARRIVED') {
                return ['success' => false, 'code' => 409, 'message' => 'Emergency is already marked as ARRIVED.', 'emergency' => $current];
            }
            return ['success' => false, 'code' => 400, 'message' => "Cannot mark Arrived when status is {$current['status']}.", 'emergency' => $current];
        }

        $this->recordAudit($emergencyId, $helperId, 'ARRIVED');

        return [
            'success' => true,
            'code' => 200,
            'message' => 'Status updated to Arrived.',
            'emergency' => $this->findById($emergencyId),
        ];
    }

    /**
     * Assigned helper marks help as completed (pending requester confirmation).
     * Automatically stops active SOS live location sharing.
     */
    public function markHelperCompleted(string $emergencyId, string $helperId): array {
        $stmt = $this->pdo->prepare(
            "UPDATE emergencies
             SET status = 'HELP_COMPLETED_PENDING_CONFIRMATION',
                 helper_completed_at = COALESCE(helper_completed_at, NOW())
             WHERE id = :id
               AND responding_helper_id = :helper_id
               AND status IN ('RESPONDING', 'ON_THE_WAY', 'ARRIVED')"
        );
        $stmt->execute([':id' => $emergencyId, ':helper_id' => $helperId]);

        if ($stmt->rowCount() === 0) {
            $current = $this->findById($emergencyId);
            if (!$current) {
                return ['success' => false, 'code' => 404, 'message' => 'Emergency alert not found'];
            }
            if (($current['responding_helper_id'] ?? '') !== $helperId) {
                return ['success' => false, 'code' => 403, 'message' => 'Only the assigned helper can mark this SOS as completed.'];
            }
            if ($current['status'] === 'HELP_COMPLETED_PENDING_CONFIRMATION') {
                return ['success' => false, 'code' => 409, 'message' => 'Completion has already been submitted and awaits requester confirmation.', 'emergency' => $current];
            }
            return ['success' => false, 'code' => 400, 'message' => "Cannot complete emergency when status is {$current['status']}.", 'emergency' => $current];
        }

        $this->deactivateLocationSharing($emergencyId);
        $this->recordAudit($emergencyId, $helperId, 'COMPLETE');

        return [
            'success' => true,
            'code' => 200,
            'message' => 'Marked as completed. Waiting for requester confirmation.',
            'emergency' => $this->findById($emergencyId),
        ];
    }

    /**
     * Requester confirms help was received -> transitions to terminal COMPLETED.
     * Helper is strictly forbidden from confirming their own completion.
     * Awards 250 SOS points (150 base + 100 bonus) to the helper in an atomic transaction.
     * Requester receives ZERO points.
     */
    public function confirmCompletion(string $emergencyId, string $requesterId): array {
        $startedTx = false;
        if (!$this->pdo->inTransaction()) {
            $this->pdo->beginTransaction();
            $startedTx = true;
        }

        try {
            $stmt = $this->pdo->prepare(
                "UPDATE emergencies
                 SET status = 'COMPLETED',
                     requester_confirmed_at = COALESCE(requester_confirmed_at, NOW()),
                     resolved_at = COALESCE(resolved_at, NOW())
                 WHERE id = :id
                   AND requester_id = :uid
                   AND status = 'HELP_COMPLETED_PENDING_CONFIRMATION'"
            );
            $stmt->execute([':id' => $emergencyId, ':uid' => $requesterId]);

            if ($stmt->rowCount() === 0) {
                if ($startedTx && $this->pdo->inTransaction()) {
                    $this->pdo->rollBack();
                }
                $current = $this->findById($emergencyId);
                if (!$current) {
                    return ['success' => false, 'code' => 404, 'message' => 'Emergency alert not found'];
                }
                if ($current['requester_id'] !== $requesterId) {
                    return ['success' => false, 'code' => 403, 'message' => 'Only the requester can confirm that help was received.'];
                }
                if ($current['status'] === 'COMPLETED') {
                    return ['success' => false, 'code' => 409, 'message' => 'Help completion has already been confirmed.', 'emergency' => $current];
                }
                return ['success' => false, 'code' => 400, 'message' => "Cannot confirm completion when status is {$current['status']}.", 'emergency' => $current];
            }

            $this->deactivateLocationSharing($emergencyId);
            $this->recordAudit($emergencyId, $requesterId, 'CONFIRM');

            // Award helper 250 SOS points (150 base + 100 bonus), idempotent & atomic
            $emergency = $this->findById($emergencyId);
            $helperId = $emergency['responding_helper_id'] ?? null;
            if ($helperId && $helperId !== $requesterId) {
                $this->awardSosPoints($helperId, $emergencyId);
            }

            if ($startedTx && $this->pdo->inTransaction()) {
                $this->pdo->commit();
            }

            return [
                'success'   => true,
                'code'      => 200,
                'message'   => 'Help completion confirmed. Thank you for staying safe!',
                'emergency' => $this->findById($emergencyId),
            ];
        } catch (\Throwable $e) {
            if ($startedTx && $this->pdo->inTransaction()) {
                $this->pdo->rollBack();
            }
            throw $e;
        }
    }

    /**
     * Award 150 base ('SOS_COMPLETION') + 100 SOS bonus ('SOS_BONUS') points to the helper.
     * Uses sos_id + reward_type with UNIQUE KEY uq_ledger_sos_reward to guarantee idempotency.
     * Requester receives ZERO points from this method.
     */
    private function awardSosPoints(string $helperId, string $emergencyId): void {
        $baseAwarded = false;
        try {
            $baseStmt = $this->pdo->prepare(
                "INSERT INTO community_points_ledger (id, user_id, request_id, sos_id, points, reward_type, reason)
                 VALUES (:id, :user_id, NULL, :sos_id, 150, 'SOS_COMPLETION', 'SOS base completion award')"
            );
            $baseStmt->execute([
                ':id'      => 'led_' . bin2hex(random_bytes(12)),
                ':user_id' => $helperId,
                ':sos_id'  => $emergencyId,
            ]);
            $baseAwarded = $baseStmt->rowCount() > 0;
        } catch (\Throwable $e) {
            // Duplicate SOS_COMPLETION reward blocked by unique constraint
            $baseAwarded = false;
        }

        $bonusAwarded = false;
        try {
            $bonusStmt = $this->pdo->prepare(
                "INSERT INTO community_points_ledger (id, user_id, request_id, sos_id, points, reward_type, reason)
                 VALUES (:id, :user_id, NULL, :sos_id, 100, 'SOS_BONUS', 'SOS emergency bonus award')"
            );
            $bonusStmt->execute([
                ':id'      => 'led_' . bin2hex(random_bytes(12)),
                ':user_id' => $helperId,
                ':sos_id'  => $emergencyId,
            ]);
            $bonusAwarded = $bonusStmt->rowCount() > 0;
        } catch (\Throwable $e) {
            // Duplicate SOS_BONUS reward blocked by unique constraint
            $bonusAwarded = false;
        }

        $addPoints = ($baseAwarded ? 150 : 0) + ($bonusAwarded ? 100 : 0);
        $sosInc    = $baseAwarded ? 1 : 0;
        $bonusInc  = $bonusAwarded ? 100 : 0;

        if ($addPoints > 0) {
            $uStmt = $this->pdo->prepare(
                "UPDATE users SET
                    points = points + :pts,
                    sos_completed_count = sos_completed_count + :sos_inc,
                    sos_bonus_points_earned = sos_bonus_points_earned + :bonus_inc
                 WHERE id = :id"
            );
            $uStmt->execute([
                ':pts'       => $addPoints,
                ':sos_inc'   => $sosInc,
                ':bonus_inc' => $bonusInc,
                ':id'        => $helperId,
            ]);

            // Notify helper of their reward
            $nStmt = $this->pdo->prepare(
                "INSERT INTO notifications (id, user_id, title, message, type, related_request_id)
                 VALUES (:id, :user_id, :title, :message, 'TASK_UPDATE', :req_id)"
            );
            $nStmt->execute([
                ':id'      => 'notif_' . bin2hex(random_bytes(10)),
                ':user_id' => $helperId,
                ':title'   => 'SOS Completed! +250 Points',
                ':message' => 'The requester confirmed you saved the day! You earned 150 community points + 100 SOS emergency bonus = 250 points total.',
                ':req_id'  => $emergencyId,
            ]);
        }
    }

    /**
     * Requester reports a problem -> transitions to terminal REPORTED (does NOT mark COMPLETED).
     */
    public function reportProblem(string $emergencyId, string $requesterId, string $reason): array {
        $cleanReason = trim($reason);
        if ($cleanReason === '') {
            return ['success' => false, 'code' => 422, 'message' => 'Please describe the problem you encountered.'];
        }

        $stmt = $this->pdo->prepare(
            "UPDATE emergencies
             SET status = 'REPORTED',
                 problem_reason = :reason,
                 reported_at = COALESCE(reported_at, NOW())
             WHERE id = :id
               AND requester_id = :uid
               AND status IN ('RESPONDING', 'ON_THE_WAY', 'ARRIVED', 'HELP_COMPLETED_PENDING_CONFIRMATION')"
        );
        $stmt->execute([':reason' => $cleanReason, ':id' => $emergencyId, ':uid' => $requesterId]);

        if ($stmt->rowCount() === 0) {
            $current = $this->findById($emergencyId);
            if (!$current) {
                return ['success' => false, 'code' => 404, 'message' => 'Emergency alert not found'];
            }
            if ($current['requester_id'] !== $requesterId) {
                return ['success' => false, 'code' => 403, 'message' => 'Only the requester can report a problem for this SOS.'];
            }
            if ($current['status'] === 'REPORTED') {
                return ['success' => false, 'code' => 409, 'message' => 'An issue has already been reported for this emergency.', 'emergency' => $current];
            }
            return ['success' => false, 'code' => 400, 'message' => "Cannot report a problem when status is {$current['status']}.", 'emergency' => $current];
        }

        $this->deactivateLocationSharing($emergencyId);
        $this->recordAudit($emergencyId, $requesterId, 'REPORT', $cleanReason);

        return [
            'success' => true,
            'code' => 200,
            'message' => 'Your issue report has been saved for follow-up review.',
            'emergency' => $this->findById($emergencyId),
        ];
    }

    /**
     * Resolve an emergency (legacy compatibility endpoint).
     */
    public function resolveEmergency(string $emergencyId, string $userId): array {
        $stmt = $this->pdo->prepare(
            "UPDATE emergencies 
             SET status = 'RESOLVED',
                 resolved_at = NOW()
             WHERE id = :id 
               AND status IN ('ACTIVE', 'RESPONDING', 'ON_THE_WAY', 'ARRIVED', 'HELP_COMPLETED_PENDING_CONFIRMATION')
               AND (requester_id = :uid1 OR responding_helper_id = :uid2)"
        );
        $stmt->execute([':id' => $emergencyId, ':uid1' => $userId, ':uid2' => $userId]);

        if ($stmt->rowCount() === 0) {
            $current = $this->findById($emergencyId);
            if (!$current) {
                return ['success' => false, 'code' => 404, 'message' => 'Emergency not found'];
            }
            if ($current['requester_id'] !== $userId && ($current['responding_helper_id'] ?? '') !== $userId) {
                return ['success' => false, 'code' => 403, 'message' => 'Only the requester or responding helper can resolve this alert.'];
            }
            return ['success' => false, 'code' => 400, 'message' => "Emergency is already {$current['status']}."];
        }

        $this->deactivateLocationSharing($emergencyId);
        $this->recordAudit($emergencyId, $userId, 'RESOLVE');

        $updated = $this->findById($emergencyId);
        return [
            'success' => true,
            'code' => 200,
            'message' => 'Emergency has been marked as resolved.',
            'emergency' => $updated,
        ];
    }

    /**
     * Cancel an emergency (only requester can cancel). Stops any live tracking.
     */
    public function cancelEmergency(string $emergencyId, string $requesterId): array {
        $stmt = $this->pdo->prepare(
            "UPDATE emergencies 
             SET status = 'CANCELLED',
                 cancelled_at = NOW()
             WHERE id = :id 
               AND status IN ('ACTIVE', 'RESPONDING', 'ON_THE_WAY', 'ARRIVED')
               AND requester_id = :uid"
        );
        $stmt->execute([':id' => $emergencyId, ':uid' => $requesterId]);

        if ($stmt->rowCount() === 0) {
            $current = $this->findById($emergencyId);
            if (!$current) {
                return ['success' => false, 'code' => 404, 'message' => 'Emergency not found'];
            }
            if ($current['requester_id'] !== $requesterId) {
                return ['success' => false, 'code' => 403, 'message' => 'Only the requester who created the SOS can cancel it.'];
            }
            return ['success' => false, 'code' => 400, 'message' => "Emergency is already {$current['status']}."];
        }

        $this->deactivateLocationSharing($emergencyId);
        $this->recordAudit($emergencyId, $requesterId, 'CANCEL');

        $updated = $this->findById($emergencyId);
        return [
            'success' => true,
            'code' => 200,
            'message' => 'Emergency alert has been cancelled.',
            'emergency' => $updated,
        ];
    }

    /**
     * Assigned helper updates live GPS coordinates for an active SOS.
     */
    public function updateLiveLocation(
        string $emergencyId,
        string $helperId,
        float $latitude,
        float $longitude,
        ?float $heading = null,
        ?float $accuracy = null,
        ?float $speed = null
    ): array {
        $emergency = $this->findById($emergencyId);
        if (!$emergency) {
            return ['success' => false, 'code' => 404, 'message' => 'Emergency alert not found'];
        }
        if (($emergency['responding_helper_id'] ?? '') !== $helperId) {
            return ['success' => false, 'code' => 403, 'message' => 'Only the assigned helper can share location for this SOS.'];
        }
        if (!in_array($emergency['status'], ['RESPONDING', 'ON_THE_WAY', 'ARRIVED'], true)) {
            $this->deactivateLocationSharing($emergencyId);
            return ['success' => false, 'code' => 400, 'message' => "Location sharing ended because SOS status is {$emergency['status']}."];
        }

        $stmt = $this->pdo->prepare(
            "INSERT INTO sos_live_locations (emergency_id, helper_id, latitude, longitude, heading, accuracy, speed, is_active, updated_at)
             VALUES (:eid, :hid, :lat, :lng, :heading, :accuracy, :speed, 1, NOW())
             ON DUPLICATE KEY UPDATE
                helper_id = VALUES(helper_id),
                latitude = VALUES(latitude),
                longitude = VALUES(longitude),
                heading = VALUES(heading),
                accuracy = VALUES(accuracy),
                speed = VALUES(speed),
                is_active = 1,
                updated_at = NOW()"
        );
        $stmt->execute([
            ':eid' => $emergencyId,
            ':hid' => $helperId,
            ':lat' => $latitude,
            ':lng' => $longitude,
            ':heading' => $heading,
            ':accuracy' => $accuracy,
            ':speed' => $speed,
        ]);

        return $this->getLiveLocation($emergencyId, $helperId);
    }

    /**
     * Requester or assigned helper retrieves live tracking coordinates & distance/ETA.
     * Unauthorized users are strictly denied (403).
     */
    public function getLiveLocation(string $emergencyId, string $actorUserId): array {
        $emergency = $this->findById($emergencyId);
        if (!$emergency) {
            return ['success' => false, 'code' => 404, 'message' => 'Emergency alert not found'];
        }

        if ($emergency['requester_id'] !== $actorUserId && ($emergency['responding_helper_id'] ?? '') !== $actorUserId) {
            return ['success' => false, 'code' => 403, 'message' => 'Access denied. Only the requester and assigned helper can view SOS live location.'];
        }

        $trackableStatuses = ['ACTIVE', 'RESPONDING', 'ON_THE_WAY', 'ARRIVED'];
        if (!in_array($emergency['status'], $trackableStatuses, true)) {
            $this->deactivateLocationSharing($emergencyId);
            return [
                'success' => true,
                'code' => 200,
                'data' => [
                    'emergency_id' => $emergencyId,
                    'status' => $emergency['status'],
                    'is_active' => false,
                    'is_stale' => false,
                    'helper_id' => $emergency['responding_helper_id'],
                    'helper_name' => $emergency['responding_helper_name'],
                    'helper_avatar' => $emergency['responding_helper_avatar'],
                    'requester_latitude' => $emergency['latitude'],
                    'requester_longitude' => $emergency['longitude'],
                    'requester_address' => $emergency['address'],
                    'message' => 'SOS tracking has ended.',
                ],
            ];
        }

        $stmt = $this->pdo->prepare(
            "SELECT l.*,
                    TIMESTAMPDIFF(SECOND, l.updated_at, NOW()) AS age_seconds,
                    u.full_name AS helper_name,
                    u.avatar_url AS helper_avatar
             FROM sos_live_locations l
             JOIN users u ON u.id = l.helper_id
             WHERE l.emergency_id = :eid
             LIMIT 1"
        );
        $stmt->execute([':eid' => $emergencyId]);
        $loc = $stmt->fetch(PDO::FETCH_ASSOC);

        if (!$loc || empty($loc['is_active'])) {
            return [
                'success' => true,
                'code' => 200,
                'data' => [
                    'emergency_id' => $emergencyId,
                    'status' => $emergency['status'],
                    'is_active' => false,
                    'is_stale' => false,
                    'helper_id' => $emergency['responding_helper_id'],
                    'helper_name' => $emergency['responding_helper_name'],
                    'helper_avatar' => $emergency['responding_helper_avatar'],
                    'requester_latitude' => $emergency['latitude'],
                    'requester_longitude' => $emergency['longitude'],
                    'requester_address' => $emergency['address'],
                    'message' => 'Waiting for helper live location.',
                ],
            ];
        }

        $helperLat = (float)$loc['latitude'];
        $helperLng = (float)$loc['longitude'];
        $reqLat = (float)$emergency['latitude'];
        $reqLng = (float)$emergency['longitude'];
        $ageSeconds = max(0, (int)($loc['age_seconds'] ?? 0));
        $isStale = $ageSeconds > $this->locationStaleSeconds;

        // If location update is stale (> configured threshold), preserve context without treating it as current live tracking
        if ($isStale) {
            return [
                'success' => true,
                'code' => 200,
                'data' => [
                    'emergency_id' => $emergencyId,
                    'status' => $emergency['status'],
                    'is_active' => false,
                    'is_stale' => true,
                    'helper_id' => (string)$loc['helper_id'],
                    'helper_name' => (string)($loc['helper_name'] ?? $emergency['responding_helper_name']),
                    'helper_avatar' => $loc['helper_avatar'] ?: $emergency['responding_helper_avatar'],
                    'latitude' => $helperLat,
                    'longitude' => $helperLng,
                    'heading' => $loc['heading'] !== null ? (float)$loc['heading'] : null,
                    'accuracy' => $loc['accuracy'] !== null ? (float)$loc['accuracy'] : null,
                    'speed' => $loc['speed'] !== null ? (float)$loc['speed'] : null,
                    'requester_latitude' => $reqLat,
                    'requester_longitude' => $reqLng,
                    'requester_address' => $emergency['address'],
                    'distance_km' => null,
                    'distance_miles' => null,
                    'eta_minutes' => null,
                    'updated_at' => (string)$loc['updated_at'],
                    'message' => "Waiting for helper's latest location...",
                ],
            ];
        }

        $earthRadiusKm = 6371.0;
        $dLat = deg2rad($reqLat - $helperLat);
        $dLng = deg2rad($reqLng - $helperLng);
        $a = sin($dLat / 2) * sin($dLat / 2) +
             cos(deg2rad($helperLat)) * cos(deg2rad($reqLat)) *
             sin($dLng / 2) * sin($dLng / 2);
        $c = 2 * atan2(sqrt($a), sqrt(1 - $a));
        $distKm = round($earthRadiusKm * $c, 2);
        $distMiles = round($distKm * 0.621371, 2);

        $speedKmh = ($loc['speed'] !== null && (float)$loc['speed'] > 2.0) ? ((float)$loc['speed'] * 3.6) : 20.0;
        $etaMinutes = ($distKm <= 0.05) ? 0 : max(1, (int)round(($distKm / $speedKmh) * 60));

        return [
            'success' => true,
            'code' => 200,
            'data' => [
                'emergency_id' => $emergencyId,
                'status' => $emergency['status'],
                'is_active' => true,
                'is_stale' => false,
                'helper_id' => (string)$loc['helper_id'],
                'helper_name' => (string)($loc['helper_name'] ?? $emergency['responding_helper_name']),
                'helper_avatar' => $loc['helper_avatar'] ?: $emergency['responding_helper_avatar'],
                'latitude' => $helperLat,
                'longitude' => $helperLng,
                'heading' => $loc['heading'] !== null ? (float)$loc['heading'] : null,
                'accuracy' => $loc['accuracy'] !== null ? (float)$loc['accuracy'] : null,
                'speed' => $loc['speed'] !== null ? (float)$loc['speed'] : null,
                'requester_latitude' => $reqLat,
                'requester_longitude' => $reqLng,
                'requester_address' => $emergency['address'],
                'distance_km' => $distKm,
                'distance_miles' => $distMiles,
                'eta_minutes' => $etaMinutes,
                'updated_at' => (string)$loc['updated_at'],
            ],
        ];
    }

    public function stopLiveLocation(string $emergencyId, string $actorUserId): array {
        $emergency = $this->findById($emergencyId);
        if (!$emergency) {
            return ['success' => false, 'code' => 404, 'message' => 'Emergency alert not found'];
        }
        if ($emergency['requester_id'] !== $actorUserId && ($emergency['responding_helper_id'] ?? '') !== $actorUserId) {
            return ['success' => false, 'code' => 403, 'message' => 'Access denied'];
        }
        $this->deactivateLocationSharing($emergencyId);
        return ['success' => true, 'code' => 200, 'message' => 'SOS live location sharing stopped.'];
    }

    private function deactivateLocationSharing(string $emergencyId): void {
        try {
            $stmt = $this->pdo->prepare("UPDATE sos_live_locations SET is_active = 0 WHERE emergency_id = :eid");
            $stmt->execute([':eid' => $emergencyId]);
        } catch (\Throwable $e) {
            error_log("Failed to deactivate SOS live location: " . $e->getMessage());
        }
    }

    private function recordAudit(string $emergencyId, string $actorId, string $action, ?string $notes = null): void {
        try {
            $respId = 'resp_' . bin2hex(random_bytes(10));
            $auditStmt = $this->pdo->prepare(
                "INSERT INTO emergency_responses (id, emergency_id, helper_id, action, notes, created_at)
                 VALUES (:id, :emergency_id, :helper_id, :action, :notes, NOW())"
            );
            $auditStmt->execute([
                ':id' => $respId,
                ':emergency_id' => $emergencyId,
                ':helper_id' => $actorId,
                ':action' => $action,
                ':notes' => $notes,
            ]);
        } catch (\Throwable $e) {
            error_log("Failed to record emergency_response audit: " . $e->getMessage());
        }
    }

    private function formatEmergency(array $row): array {
        return [
            'id' => (string)$row['id'],
            'requester_id' => (string)$row['requester_id'],
            'requester_name' => (string)($row['requester_name'] ?? 'Anonymous Neighbor'),
            'requester_phone' => (string)($row['requester_phone'] ?? ''),
            'requester_avatar' => $row['requester_avatar'] ?: null,
            'description' => (string)$row['description'],
            'latitude' => (float)$row['latitude'],
            'longitude' => (float)$row['longitude'],
            'address' => (string)($row['address'] ?? 'Current GPS Location'),
            'status' => (string)$row['status'],
            'responding_helper_id' => $row['responding_helper_id'] ? (string)$row['responding_helper_id'] : null,
            'responding_helper_name' => $row['helper_name'] ? (string)$row['helper_name'] : null,
            'responding_helper_phone' => $row['helper_phone'] ? (string)$row['helper_phone'] : null,
            'responding_helper_avatar' => $row['helper_avatar'] ?: null,
            'responding_at' => $row['responding_at'] ?: null,
            'on_the_way_at' => $row['on_the_way_at'] ?? null,
            'arrived_at' => $row['arrived_at'] ?? null,
            'helper_completed_at' => $row['helper_completed_at'] ?? null,
            'requester_confirmed_at' => $row['requester_confirmed_at'] ?? null,
            'resolved_at' => $row['resolved_at'] ?: null,
            'cancelled_at' => $row['cancelled_at'] ?: null,
            'expired_at' => $row['expired_at'] ?? null,
            'problem_reason' => $row['problem_reason'] ?? null,
            'reported_at' => $row['reported_at'] ?? null,
            'notified_helpers_count' => (int)($row['notified_helpers_count'] ?? 0),
            'created_at' => (string)$row['created_at'],
            'updated_at' => (string)$row['updated_at'],
            'time_ago' => $this->timeAgo((string)$row['created_at']),
        ];
    }

    private function timeAgo(string $datetime): string {
        $time = strtotime($datetime);
        $diff = max(0, time() - $time);
        if ($diff < 60) return "Just now";
        if ($diff < 3600) return floor($diff / 60) . " mins ago";
        if ($diff < 86400) return floor($diff / 3600) . " hours ago";
        return date('M d, Y', $time);
    }
}

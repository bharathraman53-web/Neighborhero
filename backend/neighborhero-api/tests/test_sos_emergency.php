<?php
declare(strict_types=1);

require_once __DIR__ . '/../bootstrap.php';

use NeighborHero\Services\Database;
use NeighborHero\Repositories\UserRepository;
use NeighborHero\Repositories\EmergencyRepository;
use NeighborHero\Repositories\DeviceTokenRepository;

$pdo = Database::getConnection();
$userRepo = new UserRepository($pdo);
$emergencyRepo = new EmergencyRepository($pdo);
$tokenRepo = new DeviceTokenRepository($pdo);

echo "=================================================================\n";
echo "NeighborHero — SOS Emergency & Push Notification Automated Test Suite\n";
echo "=================================================================\n\n";

function apiRequest(string $method, string $path, ?array $body = null, ?string $token = null): array {
    $url = 'http://127.0.0.1/neighborhero-api/public' . $path;
    $ch = curl_init($url);
    curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
    curl_setopt($ch, CURLOPT_CUSTOMREQUEST, $method);

    $headers = ['Content-Type: application/json', 'Accept: application/json'];
    if ($token) {
        $headers[] = 'Authorization: Bearer ' . $token;
    }
    curl_setopt($ch, CURLOPT_HTTPHEADER, $headers);

    if ($body !== null) {
        curl_setopt($ch, CURLOPT_POSTFIELDS, json_encode($body));
    }

    $response = curl_exec($ch);
    $httpCode = curl_getinfo($ch, CURLINFO_HTTP_CODE);
    $error = curl_error($ch);
    curl_close($ch);

    if ($response === false) {
        throw new RuntimeException("cURL error: " . $error);
    }

    $json = json_decode($response, true);
    return [
        'code' => $httpCode,
        'body' => $json,
        'raw' => $response
    ];
}

function getOrCreateUser(PDO $pdo, UserRepository $userRepo, string $phone, string $email, string $name, string $role, float $lat, float $lng): array {
    $existing = $pdo->prepare("SELECT * FROM users WHERE phone = :phone OR email = :email LIMIT 1");
    $existing->execute([':phone' => $phone, ':email' => $email]);
    $u = $existing->fetch();
    if ($u) {
        $up = $pdo->prepare("UPDATE users SET latitude = :lat, longitude = :lng, is_verified = 1, is_available_today = 1 WHERE id = :id");
        $up->execute([':lat' => $lat, ':lng' => $lng, ':id' => $u['id']]);
        return $userRepo->findById($u['id']);
    }
    $created = $userRepo->create([
        'phone' => $phone,
        'email' => $email,
        'full_name' => $name,
        'password_hash' => password_hash('Password123!', PASSWORD_BCRYPT),
        'role' => $role,
        'neighborhood' => 'Maplewood',
        'is_verified' => 1,
    ]);
    $up = $pdo->prepare("UPDATE users SET latitude = :lat, longitude = :lng, is_verified = 1, is_available_today = 1 WHERE id = :id");
    $up->execute([':lat' => $lat, ':lng' => $lng, ':id' => $created['id']]);
    return $userRepo->findById($created['id']);
}

// 1. Setup Test Users with controlled coordinates
// Requester located at (37.7749, -122.4194)
$requester = getOrCreateUser($pdo, $userRepo, '+15559990001', 'sos_requester@neighborhero.com', 'Sarah Emergency Requester', 'requester', 37.7749, -122.4194);
// Helper A: nearby ~0.2 km away (37.7760, -122.4180)
$helperA = getOrCreateUser($pdo, $userRepo, '+15559990002', 'sos_helper_a@neighborhero.com', 'Alex Nearby Hero', 'helper', 37.7760, -122.4180);
// Helper B: nearby ~1.2 km away (37.7840, -122.4150)
$helperB = getOrCreateUser($pdo, $userRepo, '+15559990003', 'sos_helper_b@neighborhero.com', 'Brian Fast Responder', 'helper', 37.7840, -122.4150);
// Helper C: FAR away > 25 km away (37.9500, -122.1500)
$helperC = getOrCreateUser($pdo, $userRepo, '+15559990004', 'sos_helper_far@neighborhero.com', 'Faraway Frank', 'helper', 37.9500, -122.1500);

// Log in all users
$reqLogin = apiRequest('POST', '/api/auth/login', ['email' => 'sos_requester@neighborhero.com', 'password' => 'Password123!']);
$requesterToken = $reqLogin['body']['data']['token'] ?? null;

$helperALogin = apiRequest('POST', '/api/auth/login', ['email' => 'sos_helper_a@neighborhero.com', 'password' => 'Password123!']);
$helperAToken = $helperALogin['body']['data']['token'] ?? null;

$helperBLogin = apiRequest('POST', '/api/auth/login', ['email' => 'sos_helper_b@neighborhero.com', 'password' => 'Password123!']);
$helperBToken = $helperBLogin['body']['data']['token'] ?? null;

$helperCLogin = apiRequest('POST', '/api/auth/login', ['email' => 'sos_helper_far@neighborhero.com', 'password' => 'Password123!']);
$helperCToken = $helperCLogin['body']['data']['token'] ?? null;

if (!$requesterToken || !$helperAToken || !$helperBToken || !$helperCToken) {
    echo "❌ Authentication failed during test setup.\n";
    print_r(['req' => $reqLogin, 'hA' => $helperALogin]);
    exit(1);
}
echo "✅ Test accounts authenticated successfully.\n\n";

// Clean any previous active emergencies for clean test run
$pdo->prepare("UPDATE emergencies SET status = 'RESOLVED' WHERE requester_id = :uid AND status IN ('ACTIVE', 'RESPONDING', 'ON_THE_WAY', 'ARRIVED', 'HELP_COMPLETED_PENDING_CONFIRMATION')")
    ->execute([':uid' => $requester['id']]);

// -------------------------------------------------------------
// TEST 1: Register FCM Device Tokens
// -------------------------------------------------------------
echo "--- TEST 1: Register FCM Device Tokens ---\n";
$fcmResA = apiRequest('POST', '/api/users/fcm-token', [
    'fcm_token' => 'fcm_test_token_helper_a_device_123',
    'device_type' => 'android',
    'device_name' => 'Pixel 7'
], $helperAToken);

$fcmResB = apiRequest('POST', '/api/users/fcm-token', [
    'fcm_token' => 'fcm_test_token_helper_b_device_456',
    'device_type' => 'android',
    'device_name' => 'Galaxy S23'
], $helperBToken);

assert($fcmResA['code'] === 200, "Helper A FCM registration should succeed (got {$fcmResA['code']})");
assert($fcmResB['code'] === 200, "Helper B FCM registration should succeed (got {$fcmResB['code']})");
echo "✅ Helper A and Helper B FCM device tokens registered successfully.\n\n";

// -------------------------------------------------------------
// TEST 2: Activate SOS Emergency & Verify Haversine Distance Filter (<= 5km)
// -------------------------------------------------------------
echo "--- TEST 2: Activate SOS Emergency & Verify 5km Haversine Filter ---\n";
$sosCreate = apiRequest('POST', '/api/sos', [
    'description' => 'Medical assistance needed immediately near Market St!',
    'latitude' => 37.7749,
    'longitude' => -122.4194,
    'address' => '789 Market St, San Francisco, CA'
], $requesterToken);

assert($sosCreate['code'] === 201, "SOS creation should return 201 Created (got {$sosCreate['code']}: {$sosCreate['raw']})");
$sosData = $sosCreate['body']['data'];
$emergencyId = $sosData['id'];

assert(!empty($emergencyId), "SOS Emergency ID should be present");
assert($sosData['status'] === 'ACTIVE', "Initial status must be ACTIVE");
assert($sosData['notified_helpers_count'] >= 2, "Should notify at least Helper A and Helper B within 5km");
echo "✅ SOS created with ID: {$emergencyId}\n";
echo "   Status: {$sosData['status']}\n";
echo "   Notified helpers count: {$sosData['notified_helpers_count']}\n\n";

// Verify direct Haversine repository calculation
$nearby = $emergencyRepo->findNearbyVerifiedHelpers(37.7749, -122.4194, $requester['id'], 5.0);
$nearbyIds = array_column($nearby, 'id');
assert(in_array($helperA['id'], $nearbyIds, true), "Helper A (0.2 km) must be in nearby helpers");
assert(in_array($helperB['id'], $nearbyIds, true), "Helper B (1.2 km) must be in nearby helpers");
assert(!in_array($helperC['id'], $nearbyIds, true), "Helper C (>25 km) must NOT be in nearby helpers");
assert(!in_array($requester['id'], $nearbyIds, true), "Requester must NEVER be in notified helpers list");
echo "✅ Haversine filter verified: Helper A & B included, Faraway Helper C and Requester excluded.\n\n";

// -------------------------------------------------------------
// TEST 3: Duplicate Alert Prevention (15-min Window)
// -------------------------------------------------------------
echo "--- TEST 3: Duplicate Alert Prevention ---\n";
$duplicateSos = apiRequest('POST', '/api/sos', [
    'description' => 'Second duplicate alert should be blocked',
    'latitude' => 37.7749,
    'longitude' => -122.4194,
], $requesterToken);

assert($duplicateSos['code'] === 409, "Duplicate SOS creation within 15 min must return 409 Conflict (got {$duplicateSos['code']})");
echo "✅ Duplicate SOS correctly blocked with 409 Conflict: '{$duplicateSos['body']['message']}'\n\n";

// -------------------------------------------------------------
// TEST 4: Get Active Emergencies & Emergency Details
// -------------------------------------------------------------
echo "--- TEST 4: Get Active Emergencies & Details ---\n";
$activeList = apiRequest('GET', '/api/sos/active', null, $helperAToken);
assert($activeList['code'] === 200, "Active list query should succeed");
$activeIds = array_column($activeList['body']['data'], 'id');
assert(in_array($emergencyId, $activeIds, true), "Active list should contain emergency {$emergencyId}");

$details = apiRequest('GET', "/api/sos/{$emergencyId}", null, $helperAToken);
assert($details['code'] === 200, "Details query should succeed");
assert($details['body']['data']['requester_name'] === 'Sarah Emergency Requester', "Requester name must match");
echo "✅ Active emergencies and details verified.\n\n";

// -------------------------------------------------------------
// TEST 5: Single-Responder Concurrency Protection
// -------------------------------------------------------------
echo "--- TEST 5: Single-Responder Concurrency Protection ---\n";
// Helper A responds first
$respA = apiRequest('POST', "/api/sos/{$emergencyId}/respond", null, $helperAToken);
assert($respA['code'] === 200, "Helper A response should succeed with 200 OK (got {$respA['code']})");
assert($respA['body']['data']['status'] === 'RESPONDING', "Emergency status must transition to RESPONDING");
assert($respA['body']['data']['responding_helper_id'] === $helperA['id'], "Responding helper must be Helper A");
echo "✅ Helper A responded first: Status transitioned to RESPONDING.\n";

// Helper B tries to respond to the same emergency -> must return 409 Conflict
$respB = apiRequest('POST', "/api/sos/{$emergencyId}/respond", null, $helperBToken);
assert($respB['code'] === 409, "Helper B response to claimed emergency must return 409 Conflict (got {$respB['code']})");
echo "✅ Helper B response blocked with 409 Conflict: '{$respB['body']['message']}'\n\n";

// -------------------------------------------------------------
// TEST 6: Emergency Resolution
// -------------------------------------------------------------
echo "--- TEST 6: Emergency Resolution ---\n";
// Helper A marks as resolved
$resolveRes = apiRequest('POST', "/api/sos/{$emergencyId}/resolve", null, $helperAToken);
if ($resolveRes['code'] !== 200) {
    echo "Resolution failed with: " . $resolveRes['raw'] . "\n";
}
assert($resolveRes['code'] === 200, "Resolution should return 200 OK (got {$resolveRes['code']})");
assert($resolveRes['body']['data']['status'] === 'RESOLVED', "Emergency status must transition to RESOLVED");
assert(!empty($resolveRes['body']['data']['resolved_at']), "resolved_at must be populated");
echo "✅ Emergency {$emergencyId} successfully resolved.\n\n";

// -------------------------------------------------------------
// TEST 7: Emergency Cancellation by Requester
// -------------------------------------------------------------
echo "--- TEST 7: Emergency Cancellation by Requester ---\n";
// Now that first emergency is resolved, requester can create another one
$sos2 = apiRequest('POST', '/api/sos', [
    'description' => 'Test emergency for cancellation',
    'latitude' => 37.7749,
    'longitude' => -122.4194,
], $requesterToken);
assert($sos2['code'] === 201, "Second SOS creation should succeed after resolution of first");
$emergencyId2 = $sos2['body']['data']['id'];

// Helper tries to cancel -> must return 403 Forbidden
$helperCancel = apiRequest('POST', "/api/sos/{$emergencyId2}/cancel", null, $helperAToken);
assert($helperCancel['code'] === 403, "Helper should not be allowed to cancel emergency (got {$helperCancel['code']})");
echo "✅ Helper cancelled rejected with 403 Forbidden.\n";

// Requester cancels -> 200 OK
$reqCancel = apiRequest('POST', "/api/sos/{$emergencyId2}/cancel", null, $requesterToken);
assert($reqCancel['code'] === 200, "Requester cancellation should succeed with 200 OK");
assert($reqCancel['body']['data']['status'] === 'CANCELLED', "Status must transition to CANCELLED");
echo "✅ Requester cancelled emergency: Status transitioned to CANCELLED.\n\n";

// -------------------------------------------------------------
// TEST 8: Full SOS Lifecycle (ON_THE_WAY -> Location -> ARRIVED -> COMPLETE -> CONFIRM)
// -------------------------------------------------------------
echo "--- TEST 8: Full SOS Lifecycle & Live Tracking Authorization ---\n";
$sos3 = apiRequest('POST', '/api/sos', [
    'description' => 'Full lifecycle tracking test',
    'latitude' => 37.7749,
    'longitude' => -122.4194,
    'address' => '789 Market St, SF',
], $requesterToken);
assert($sos3['code'] === 201, "Third SOS creation should succeed");
$eid3 = $sos3['body']['data']['id'];

// Verify my-active returns this emergency for requester
$myActiveReq = apiRequest('GET', '/api/sos/my-active', null, $requesterToken);
assert($myActiveReq['code'] === 200 && ($myActiveReq['body']['data']['id'] ?? '') === $eid3, "my-active should return requester's active SOS");

// Helper A claims
$claim3 = apiRequest('POST', "/api/sos/{$eid3}/respond", null, $helperAToken);
assert($claim3['code'] === 200 && $claim3['body']['data']['status'] === 'RESPONDING', "Helper A claim must transition to RESPONDING");

// Requester or unauthorized Helper B cannot trigger ON_THE_WAY
$unauthOtw = apiRequest('POST', "/api/sos/{$eid3}/on-the-way", null, $helperBToken);
assert($unauthOtw['code'] === 403, "Non-assigned Helper B must be blocked from ON_THE_WAY (got {$unauthOtw['code']})");

// Helper A marks ON_THE_WAY
$otw = apiRequest('POST', "/api/sos/{$eid3}/on-the-way", null, $helperAToken);
assert($otw['code'] === 200 && $otw['body']['data']['status'] === 'ON_THE_WAY', "Helper A must transition to ON_THE_WAY");
assert(!empty($otw['body']['data']['on_the_way_at']), "on_the_way_at timestamp must be set");

// Duplicate ON_THE_WAY rejected safely
$dupOtw = apiRequest('POST', "/api/sos/{$eid3}/on-the-way", null, $helperAToken);
assert($dupOtw['code'] === 409, "Duplicate ON_THE_WAY must return 409 Conflict (got {$dupOtw['code']})");

// Helper A updates live coordinates
$locPost = apiRequest('POST', "/api/sos/{$eid3}/location", [
    'latitude' => 37.7765,
    'longitude' => -122.4175,
    'accuracy' => 6.0,
    'speed' => 5.0,
], $helperAToken);
assert($locPost['code'] === 200 && ($locPost['body']['data']['is_active'] ?? false) === true, "Helper live location update must succeed");

// Unauthorized Helper B tries to read location -> 403
$unauthLoc = apiRequest('GET', "/api/sos/{$eid3}/location", null, $helperBToken);
assert($unauthLoc['code'] === 403, "Unauthorized user must be blocked from viewing SOS live location (got {$unauthLoc['code']})");

// Requester reads live location -> 200 with coordinates & distance
$reqLoc = apiRequest('GET', "/api/sos/{$eid3}/location", null, $requesterToken);
assert($reqLoc['code'] === 200 && ($reqLoc['body']['data']['is_active'] ?? false) === true, "Requester must receive live helper coordinates");
assert(abs((float)$reqLoc['body']['data']['latitude'] - 37.7765) < 0.0001, "Helper latitude must match latest update");
assert(isset($reqLoc['body']['data']['distance_km']), "Haversine distance_km must be calculated");

// Helper A marks ARRIVED
$arrived = apiRequest('POST', "/api/sos/{$eid3}/arrived", null, $helperAToken);
assert($arrived['code'] === 200 && $arrived['body']['data']['status'] === 'ARRIVED', "Helper A must transition to ARRIVED");

// Helper A marks COMPLETED -> HELP_COMPLETED_PENDING_CONFIRMATION & stops live location
$complete = apiRequest('POST', "/api/sos/{$eid3}/complete", null, $helperAToken);
assert($complete['code'] === 200 && $complete['body']['data']['status'] === 'HELP_COMPLETED_PENDING_CONFIRMATION', "Helper complete must transition to HELP_COMPLETED_PENDING_CONFIRMATION");
$locAfterComplete = apiRequest('GET', "/api/sos/{$eid3}/location", null, $requesterToken);
assert($locAfterComplete['code'] === 200 && ($locAfterComplete['body']['data']['is_active'] ?? true) === false, "Location sharing must stop after helper marks completed");

// Helper A MUST NOT be able to confirm own completion -> 403
$helperConfirm = apiRequest('POST', "/api/sos/{$eid3}/confirm-completion", null, $helperAToken);
assert($helperConfirm['code'] === 403, "Helper must be blocked from confirming own completion (got {$helperConfirm['code']})");

// Requester confirms completion -> COMPLETED
$reqConfirm = apiRequest('POST', "/api/sos/{$eid3}/confirm-completion", null, $requesterToken);
assert($reqConfirm['code'] === 200 && $reqConfirm['body']['data']['status'] === 'COMPLETED', "Requester confirm must transition to COMPLETED");
assert(!empty($reqConfirm['body']['data']['requester_confirmed_at']), "requester_confirmed_at must be set");

// Further updates after COMPLETED blocked
$postCompleteLoc = apiRequest('POST', "/api/sos/{$eid3}/location", ['latitude' => 37.77, 'longitude' => -122.41], $helperAToken);
assert($postCompleteLoc['code'] === 400, "Location updates after COMPLETED must be blocked");
echo "✅ Full lifecycle + live location security + completion confirmation verified.\n\n";

// -------------------------------------------------------------
// TEST 9: Requester Problem Reporting
// -------------------------------------------------------------
echo "--- TEST 9: Requester Problem Reporting ---\n";
$sos4 = apiRequest('POST', '/api/sos', [
    'description' => 'Problem reporting test SOS',
    'latitude' => 37.7749,
    'longitude' => -122.4194,
], $requesterToken);
assert($sos4['code'] === 201, "Fourth SOS creation should succeed");
$eid4 = $sos4['body']['data']['id'];
apiRequest('POST', "/api/sos/{$eid4}/respond", null, $helperAToken);
apiRequest('POST', "/api/sos/{$eid4}/complete", null, $helperAToken);

$report = apiRequest('POST', "/api/sos/{$eid4}/report-problem", [
    'reason' => 'Helper left before assistance finished',
], $requesterToken);
assert($report['code'] === 200 && $report['body']['data']['status'] === 'REPORTED', "Problem report must set status to REPORTED (not COMPLETED)");
assert($report['body']['data']['problem_reason'] === 'Helper left before assistance finished', "Problem reason must be persisted");
echo "✅ Problem reporting verified (status = REPORTED).\n\n";

// -------------------------------------------------------------
// TEST 10: Unanswered SOS Expiration & Requester Single Notification
// -------------------------------------------------------------
echo "--- TEST 10: Unanswered SOS Expiration ---\n";
$sosExp = apiRequest('POST', '/api/sos', [
    'description' => 'Unanswered SOS expiration test',
    'latitude' => 37.7749,
    'longitude' => -122.4194,
], $requesterToken);
assert($sosExp['code'] === 201, "Expiration test SOS creation should succeed");
$eidExp = $sosExp['body']['data']['id'];

// Backdate created_at beyond 60-minute expiration window while still unassigned ACTIVE
$pdo->prepare("UPDATE emergencies SET created_at = NOW() - INTERVAL 90 MINUTE WHERE id = :id")
    ->execute([':id' => $eidExp]);

// Trigger active list (fires atomic expiration sweep)
$activeAfterExp = apiRequest('GET', '/api/sos/active', null, $helperAToken);
assert($activeAfterExp['code'] === 200, "Active SOS query should succeed");
$activeIdsAfterExp = array_column($activeAfterExp['body']['data'], 'id');
assert(!in_array($eidExp, $activeIdsAfterExp, true), "Expired SOS must no longer appear in active list");

// Second sweep should be idempotent (no duplicate notifications/audits)
$secondSweep = $emergencyRepo->expireStaleActiveEmergencies();
$secondIds = array_column($secondSweep, 'id');
assert(!in_array($eidExp, $secondIds, true), "Concurrent/repeat expiration sweep must not re-expire already expired SOS");

$expDetails = apiRequest('GET', "/api/sos/{$eidExp}", null, $requesterToken);
assert($expDetails['code'] === 200 && $expDetails['body']['data']['status'] === 'EXPIRED', "Expired SOS must be preserved in DB with status = EXPIRED");
assert(!empty($expDetails['body']['data']['expired_at']), "expired_at timestamp must be populated");

// Accepting an expired SOS must be rejected
$respondExpired = apiRequest('POST', "/api/sos/{$eidExp}/respond", null, $helperAToken);
assert($respondExpired['code'] === 400, "Helper cannot accept expired SOS (got {$respondExpired['code']})");

// Requester received exactly 1 expiration notification for this emergency
$expNotifStmt = $pdo->prepare("SELECT COUNT(*) FROM notifications WHERE user_id = :uid AND related_request_id = :eid AND title = 'SOS Alert Expired'");
$expNotifStmt->execute([':uid' => $requester['id'], ':eid' => $eidExp]);
assert((int)$expNotifStmt->fetchColumn() === 1, "Requester must receive exactly one SOS expiration notification");
echo "✅ Unanswered SOS expiration, history preservation & single requester notification verified.\n\n";

// -------------------------------------------------------------
// TEST 11: Accepted SOS Never Auto-Expires + Duplicate Check Beyond 15 Mins
// -------------------------------------------------------------
echo "--- TEST 11: Accepted SOS Protected & Duplicate Blocked Beyond 15m ---\n";
$sosAcc = apiRequest('POST', '/api/sos', [
    'description' => 'Accepted SOS must never auto-expire',
    'latitude' => 37.7749,
    'longitude' => -122.4194,
], $requesterToken);
assert($sosAcc['code'] === 201, "SOS creation after expiration must succeed");
$eidAcc = $sosAcc['body']['data']['id'];

$claimAcc = apiRequest('POST', "/api/sos/{$eidAcc}/respond", null, $helperAToken);
assert($claimAcc['code'] === 200 && $claimAcc['body']['data']['status'] === 'RESPONDING', "Claim must set RESPONDING");

// Backdate created_at by 90 minutes -> because status is RESPONDING with helper assigned, must NEVER expire
$pdo->prepare("UPDATE emergencies SET created_at = NOW() - INTERVAL 90 MINUTE WHERE id = :id")
    ->execute([':id' => $eidAcc]);
$emergencyRepo->expireStaleActiveEmergencies();

$accCheck = apiRequest('GET', "/api/sos/{$eidAcc}", null, $requesterToken);
assert($accCheck['code'] === 200 && $accCheck['body']['data']['status'] === 'RESPONDING', "Accepted SOS must remain RESPONDING even after expiration window");
assert(empty($accCheck['body']['data']['expired_at']), "Accepted SOS must have null expired_at");

// Duplicate SOS creation beyond 15 min window must STILL be blocked while SOS is non-terminal
$dupBeyond15 = apiRequest('POST', '/api/sos', [
    'description' => 'Duplicate SOS after 15 minutes must be blocked',
    'latitude' => 37.7749,
    'longitude' => -122.4194,
], $requesterToken);
assert($dupBeyond15['code'] === 409, "Non-terminal SOS > 15m old must still block duplicate SOS (got {$dupBeyond15['code']})");
echo "✅ Accepted SOS immune to auto-expiry & duplicate SOS blocked beyond 15m.\n\n";

// -------------------------------------------------------------
// TEST 12: Stale Location Detection & Fresh Coordinate Recovery
// -------------------------------------------------------------
echo "--- TEST 12: Stale Location Detection & Recovery ---\n";
$otwAcc = apiRequest('POST', "/api/sos/{$eidAcc}/on-the-way", null, $helperAToken);
assert($otwAcc['code'] === 200, "Transition to ON_THE_WAY should succeed");

$pushFresh = apiRequest('POST', "/api/sos/{$eidAcc}/location", [
    'latitude' => 37.7755,
    'longitude' => -122.4188,
    'accuracy' => 6.0,
    'speed' => 5.0,
], $helperAToken);
assert($pushFresh['code'] === 200 && ($pushFresh['body']['data']['is_active'] ?? false) === true && ($pushFresh['body']['data']['is_stale'] ?? true) === false, "Fresh coordinate upload must be active and not stale");

// Backdate updated_at by 4 minutes (exceeds 3-minute = 180s staleness threshold)
$pdo->prepare("UPDATE sos_live_locations SET updated_at = NOW() - INTERVAL 240 SECOND WHERE emergency_id = :eid")
    ->execute([':eid' => $eidAcc]);

$staleRead = apiRequest('GET', "/api/sos/{$eidAcc}/location", null, $requesterToken);
assert($staleRead['code'] === 200, "Stale location read should succeed");
assert(($staleRead['body']['data']['is_stale'] ?? false) === true, "Location older than 3 min must return is_stale = true");
assert(($staleRead['body']['data']['is_active'] ?? true) === false, "Stale location must NOT return is_active = true");
assert(($staleRead['body']['data']['latitude'] ?? null) !== null && !empty($staleRead['body']['data']['updated_at']), "Stale payload must preserve last known coordinates & timestamp");
assert(strpos((string)($staleRead['body']['data']['message'] ?? ''), "Waiting for helper's latest location") !== false, "Stale payload message must match UI expectation");

// SOS itself MUST remain ON_THE_WAY (never completed/cancelled/expired when location is stale)
$statusCheck = apiRequest('GET', "/api/sos/{$eidAcc}", null, $requesterToken);
assert($statusCheck['body']['data']['status'] === 'ON_THE_WAY', "Stale GPS must NOT terminate/cancel/expire the SOS");

// Push fresh coordinate -> live tracking resumes immediately
$pushRecovered = apiRequest('POST', "/api/sos/{$eidAcc}/location", [
    'latitude' => 37.7751,
    'longitude' => -122.4191,
    'accuracy' => 4.0,
    'speed' => 4.5,
], $helperAToken);
assert($pushRecovered['code'] === 200 && ($pushRecovered['body']['data']['is_active'] ?? false) === true && ($pushRecovered['body']['data']['is_stale'] ?? true) === false, "Fresh upload must immediately restore live non-stale state");

// Clean up test emergency
apiRequest('POST', "/api/sos/{$eidAcc}/resolve", null, $requesterToken);
echo "✅ Stale location detection & fresh coordinate recovery verified.\n\n";

echo "=================================================================\n";
echo "🎉 ALL SOS EMERGENCY BACKEND TESTS PASSED (12/12 Scenarios Succeeded)!\n";
echo "=================================================================\n";

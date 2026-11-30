<?php
/**
 * test_points_system.php
 *
 * Tests the Points System, SOS Bonus, and Profile SOS Stats.
 *
 * Scenarios:
 *   1. Normal task: helper gets +150, requester gets +0
 *   2. Normal task duplicate: no additional points on second completion
 *   3. SOS confirmed: helper gets +250 (150 base + 100 bonus), requester gets +0
 *   4. SOS duplicate confirmation: no additional points on second confirm
 *   5. SOS partial (helper marks complete, not requester confirmed): no points
 *   6. SOS cancelled: no points
 *   7. Helper profile shows correct sos_completed_count and sos_bonus_points_earned
 *   8. Existing point balances are not reset by any of these changes
 */

declare(strict_types=1);

require_once __DIR__ . '/../bootstrap.php';

use NeighborHero\Services\Database;
use NeighborHero\Repositories\UserRepository;
use NeighborHero\Repositories\EmergencyRepository;

$pdo = Database::getConnection();
$userRepo = new UserRepository($pdo);
$emergencyRepo = new EmergencyRepository($pdo);

echo "=================================================\n";
echo "NeighborHero — Points System & SOS Bonus Tests\n";
echo "=================================================\n\n";

$passed = 0;
$failed = 0;

function assertTest(bool $condition, string $label): void {
    global $passed, $failed;
    if ($condition) {
        echo "  [PASS] $label\n";
        $passed++;
    } else {
        echo "  [FAIL] $label\n";
        $failed++;
    }
}

function apiRequest(string $method, string $path, ?array $body = null, ?string $token = null): array {
    $url = 'http://127.0.0.1/neighborhero-api/public' . $path;
    $ch = curl_init($url);
    curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
    curl_setopt($ch, CURLOPT_CUSTOMREQUEST, $method);
    $headers = ['Content-Type: application/json', 'Accept: application/json'];
    if ($token) $headers[] = 'Authorization: Bearer ' . $token;
    curl_setopt($ch, CURLOPT_HTTPHEADER, $headers);
    if ($body !== null) curl_setopt($ch, CURLOPT_POSTFIELDS, json_encode($body));
    $response = curl_exec($ch);
    $httpCode = curl_getinfo($ch, CURLINFO_HTTP_CODE);
    curl_close($ch);
    return ['code' => $httpCode, 'body' => json_decode($response ?? '', true)];
}

// ─────────────────────────────────────────────────────────────────────────────
// SETUP: Create unique test users for this test run
// ─────────────────────────────────────────────────────────────────────────────
$suffix = bin2hex(random_bytes(4));
$randDigits = str_pad((string)random_int(1000000, 9999999), 7, '0', STR_PAD_LEFT);
$helperPhone = '911' . $randDigits;
$requesterPhone = '922' . $randDigits;

// Register test users
$helperReg = apiRequest('POST', '/api/auth/register', [
    'full_name' => "PTS Helper $suffix",
    'email' => "pts_helper_$suffix@test.com",
    'phone' => $helperPhone,
    'password' => 'Password123!',
    'neighborhood' => 'Greenwood',
    'role' => 'helper',
    'skills' => ['Repairs'],
    'latitude' => 37.769,
    'longitude' => -122.447,
]);
$helperToken = $helperReg['body']['data']['token'] ?? null;
$helperId = $helperReg['body']['data']['user']['id'] ?? null;

$requesterReg = apiRequest('POST', '/api/auth/register', [
    'full_name' => "PTS Requester $suffix",
    'email' => "pts_req_$suffix@test.com",
    'phone' => $requesterPhone,
    'password' => 'Password123!',
    'neighborhood' => 'Greenwood',
    'role' => 'requester',
    'latitude' => 37.769,
    'longitude' => -122.447,
]);
$requesterToken = $requesterReg['body']['data']['token'] ?? null;
$requesterId = $requesterReg['body']['data']['user']['id'] ?? null;

if (!$helperToken || !$requesterToken) {
    echo "[FAIL] Could not register test users. Aborting.\n";
    echo "Helper response: " . json_encode($helperReg['body']) . "\n";
    echo "Requester response: " . json_encode($requesterReg['body']) . "\n";
    exit(1);
}

echo "[SETUP] Helper ID: $helperId\n";
echo "[SETUP] Requester ID: $requesterId\n\n";

// ─────────────────────────────────────────────────────────────────────────────
// SCENARIO 1: Normal task completion — helper +150, requester +0
// ─────────────────────────────────────────────────────────────────────────────
echo "--- Scenario 1: Normal task completion points ---\n";

$helperBefore = $userRepo->findById($helperId);
$requesterBefore = $userRepo->findById($requesterId);
$helperPointsBefore = $helperBefore['points'];
$requesterPointsBefore = $requesterBefore['points'];
$helperTasksBefore = $helperBefore['completed_tasks_count'];

// Create a task as requester
$createTask = apiRequest('POST', '/api/requests', [
    'title' => "PTS Test Task $suffix",
    'description' => 'Points test task description',
    'category' => 'Repairs',
    'location' => 'Greenwood',
    'is_urgent' => false,
], $requesterToken);
$taskId = $createTask['body']['data']['id'] ?? null;
assertTest($taskId !== null, "Task created: $taskId");

// Helper accepts the task
if ($taskId) {
    $accept = apiRequest('POST', "/api/tasks/$taskId/assign", ['helper_id' => $helperId], $helperToken);
    assertTest(($accept['code'] === 200 || $accept['code'] === 201), "Helper assigned to task (HTTP {$accept['code']})");

    $start = apiRequest('POST', "/api/tasks/$taskId/confirm-start", null, $helperToken);
    assertTest(($start['code'] === 200 || $start['code'] === 201), "Helper confirmed task start (HTTP {$start['code']})");

    // Helper submits completion
    $evidence = apiRequest('POST', "/api/tasks/$taskId/submit-completion", [
        'notes' => 'Task done cleanly',
    ], $helperToken);
    assertTest($evidence['code'] === 200 || $evidence['code'] === 201, "Helper submitted completion (HTTP {$evidence['code']})");

    // Requester verifies completion
    $verify = apiRequest('POST', "/api/tasks/$taskId/verify-completion", [
        'rating' => 5,
        'feedback' => 'Great work!',
    ], $requesterToken);
    assertTest($verify['code'] === 200, "Requester verified completion (HTTP {$verify['code']})");

    $helperAfter = $userRepo->findById($helperId);
    $requesterAfter = $userRepo->findById($requesterId);

    assertTest(
        $helperAfter['points'] === $helperPointsBefore + 150,
        "Helper earned exactly 150 points (before: $helperPointsBefore, after: {$helperAfter['points']})"
    );
    assertTest(
        $requesterAfter['points'] === $requesterPointsBefore,
        "Requester earned 0 points (before: $requesterPointsBefore, after: {$requesterAfter['points']})"
    );
    assertTest(
        $helperAfter['completed_tasks_count'] === $helperTasksBefore + 1,
        "Helper completed_tasks_count incremented by 1"
    );
}

// ─────────────────────────────────────────────────────────────────────────────
// SCENARIO 2: Normal task duplicate — no extra points on second verify-completion
// ─────────────────────────────────────────────────────────────────────────────
echo "\n--- Scenario 2: Duplicate task completion (idempotency) ---\n";

$helperBefore2 = $userRepo->findById($helperId);

if ($taskId) {
    $verify2 = apiRequest('POST', "/api/tasks/$taskId/verify-completion", [
        'rating' => 5,
        'feedback' => 'Trying again',
    ], $requesterToken);

    // Should be rejected (task already COMPLETED) or at minimum points unchanged
    $helperAfter2 = $userRepo->findById($helperId);
    assertTest(
        $helperAfter2['points'] === $helperBefore2['points'],
        "No duplicate points on second verify (before: {$helperBefore2['points']}, after: {$helperAfter2['points']}, HTTP: {$verify2['code']})"
    );
}

// ─────────────────────────────────────────────────────────────────────────────
// SCENARIO 3: SOS confirmed — helper +250 (150 base + 100 bonus), requester +0
// ─────────────────────────────────────────────────────────────────────────────
echo "\n--- Scenario 3: SOS completion — helper +250, requester +0 ---\n";

$helperBeforeSos = $userRepo->findById($helperId);
$requesterBeforeSos = $userRepo->findById($requesterId);
$helperPointsBeforeSos = $helperBeforeSos['points'];
$requesterPointsBeforeSos = $requesterBeforeSos['points'];
$helperSosCountBefore = $helperBeforeSos['sos_completed_count'];
$helperSosBonusBefore = $helperBeforeSos['sos_bonus_points_earned'];

// Create SOS as requester
$createSos = apiRequest('POST', '/api/sos', [
    'description' => 'Points test SOS',
    'latitude' => 37.769,
    'longitude' => -122.447,
], $requesterToken);
$sosId = $createSos['body']['data']['id'] ?? null;
assertTest($sosId !== null, "SOS created: $sosId");

if ($sosId) {
    // Helper responds
    $respond = apiRequest('POST', "/api/sos/$sosId/respond", null, $helperToken);
    assertTest(in_array($respond['code'], [200, 201]), "Helper responded to SOS");

    // Helper marks on the way, arrived, complete
    apiRequest('POST', "/api/sos/$sosId/on-the-way", null, $helperToken);
    apiRequest('POST', "/api/sos/$sosId/arrived", null, $helperToken);
    $helperComplete = apiRequest('POST', "/api/sos/$sosId/complete", null, $helperToken);
    assertTest(in_array($helperComplete['code'], [200, 201]), "Helper marked complete (HELP_COMPLETED_PENDING_CONFIRMATION) (HTTP {$helperComplete['code']})");

    // Check no points yet (before requester confirms)
    $helperMidSos = $userRepo->findById($helperId);
    assertTest(
        $helperMidSos['points'] === $helperPointsBeforeSos,
        "No points before requester confirms SOS (points: {$helperMidSos['points']})"
    );

    // Requester confirms completion
    $confirm = apiRequest('POST', "/api/sos/$sosId/confirm-completion", null, $requesterToken);
    assertTest($confirm['code'] === 200, "Requester confirmed SOS completion (HTTP {$confirm['code']})");

    $helperAfterSos = $userRepo->findById($helperId);
    $requesterAfterSos = $userRepo->findById($requesterId);

    assertTest(
        $helperAfterSos['points'] === $helperPointsBeforeSos + 250,
        "Helper earned exactly 250 SOS points (before: $helperPointsBeforeSos, after: {$helperAfterSos['points']})"
    );
    assertTest(
        $requesterAfterSos['points'] === $requesterPointsBeforeSos,
        "Requester earned 0 points from SOS (before: $requesterPointsBeforeSos, after: {$requesterAfterSos['points']})"
    );
    assertTest(
        $helperAfterSos['sos_completed_count'] === $helperSosCountBefore + 1,
        "Helper sos_completed_count incremented by 1"
    );
    assertTest(
        $helperAfterSos['sos_bonus_points_earned'] === $helperSosBonusBefore + 100,
        "Helper sos_bonus_points_earned incremented by 100"
    );

    // Verify identifiable SOS base (150) + SOS bonus (100) ledger records
    $ledgerStmt = $pdo->prepare(
        "SELECT reward_type, points FROM community_points_ledger WHERE sos_id = :sos_id AND user_id = :uid ORDER BY points DESC"
    );
    $ledgerStmt->execute([':sos_id' => $sosId, ':uid' => $helperId]);
    $ledgerRows = $ledgerStmt->fetchAll(PDO::FETCH_ASSOC);
    assertTest(count($ledgerRows) === 2, "Two distinct ledger rows created for SOS ($sosId): base + bonus");
    $byType = [];
    foreach ($ledgerRows as $row) $byType[$row['reward_type']] = (int)$row['points'];
    assertTest(($byType['SOS_COMPLETION'] ?? 0) === 150, "Ledger has SOS_COMPLETION = 150");
    assertTest(($byType['SOS_BONUS'] ?? 0) === 100, "Ledger has SOS_BONUS = 100");
}

// ─────────────────────────────────────────────────────────────────────────────
// SCENARIO 4: SOS duplicate confirmation — no extra points
// ─────────────────────────────────────────────────────────────────────────────
echo "\n--- Scenario 4: SOS duplicate confirmation (idempotency) ---\n";

if ($sosId) {
    $helperBeforeDup = $userRepo->findById($helperId);
    $confirm2 = apiRequest('POST', "/api/sos/$sosId/confirm-completion", null, $requesterToken);
    $helperAfterDup = $userRepo->findById($helperId);
    // Should be 409 or return error since already COMPLETED; either way points unchanged
    assertTest(
        $helperAfterDup['points'] === $helperBeforeDup['points'],
        "No duplicate SOS points on second confirm (before: {$helperBeforeDup['points']}, after: {$helperAfterDup['points']}, HTTP: {$confirm2['code']})"
    );
}

// ─────────────────────────────────────────────────────────────────────────────
// SCENARIO 5: SOS cancelled — no points
// ─────────────────────────────────────────────────────────────────────────────
echo "\n--- Scenario 5: SOS cancelled — helper gets 0 points ---\n";

$helperBeforeCancel = $userRepo->findById($helperId);
$helperPtsBeforeCancel = $helperBeforeCancel['points'];

$createSos2 = apiRequest('POST', '/api/sos', [
    'description' => 'Points cancel test SOS',
    'latitude' => 37.769,
    'longitude' => -122.447,
], $requesterToken);
$sosId2 = $createSos2['body']['data']['id'] ?? null;

if ($sosId2) {
    $respond2 = apiRequest('POST', "/api/sos/$sosId2/respond", null, $helperToken);
    $cancel = apiRequest('POST', "/api/sos/$sosId2/cancel", null, $requesterToken);
    assertTest(in_array($cancel['code'], [200, 201]), "SOS cancelled");

    $helperAfterCancel = $userRepo->findById($helperId);
    assertTest(
        $helperAfterCancel['points'] === $helperPtsBeforeCancel,
        "No points after SOS cancel (before: $helperPtsBeforeCancel, after: {$helperAfterCancel['points']})"
    );
} else {
    assertTest(false, "Could not create second SOS for cancel test");
}

// ─────────────────────────────────────────────────────────────────────────────
// SCENARIO 6: SOS partial — helper marks complete but requester does NOT confirm
// ─────────────────────────────────────────────────────────────────────────────
echo "\n--- Scenario 6: SOS partial — no points before requester confirms ---\n";

$helperBeforePartial = $userRepo->findById($helperId);
$helperPtsBeforePartial = $helperBeforePartial['points'];

$createSos3 = apiRequest('POST', '/api/sos', [
    'description' => 'Points partial test SOS',
    'latitude' => 37.769,
    'longitude' => -122.447,
], $requesterToken);
$sosId3 = $createSos3['body']['data']['id'] ?? null;

if ($sosId3) {
    apiRequest('POST', "/api/sos/$sosId3/respond", null, $helperToken);
    apiRequest('POST', "/api/sos/$sosId3/on-the-way", null, $helperToken);
    apiRequest('POST', "/api/sos/$sosId3/arrived", null, $helperToken);
    $helperComplete3 = apiRequest('POST', "/api/sos/$sosId3/complete", null, $helperToken);
    assertTest(in_array($helperComplete3['code'], [200, 201]), "Helper marked partial complete (HTTP {$helperComplete3['code']})");

    // Do NOT call confirm-completion — check no points were given
    $helperAfterPartial = $userRepo->findById($helperId);
    assertTest(
        $helperAfterPartial['points'] === $helperPtsBeforePartial,
        "No points when only helper marks complete, requester hasn't confirmed yet"
    );
} else {
    assertTest(false, "Could not create third SOS for partial test");
}

// ─────────────────────────────────────────────────────────────────────────────
// SCENARIO 7: Profile API returns sos_completed_count and sos_bonus_points_earned
// ─────────────────────────────────────────────────────────────────────────────
echo "\n--- Scenario 7: Profile API returns SOS stats ---\n";

$me = apiRequest('GET', '/api/auth/me', null, $helperToken);
assertTest($me['code'] === 200, "GET /api/auth/me returns 200");

$userData = $me['body']['data'] ?? [];
assertTest(array_key_exists('sos_completed_count', $userData), "Profile response includes sos_completed_count");
assertTest(array_key_exists('sos_bonus_points_earned', $userData), "Profile response includes sos_bonus_points_earned");
assertTest(
    (int)($userData['sos_completed_count'] ?? -1) >= 1,
    "sos_completed_count >= 1 after confirmed SOS (got: " . ($userData['sos_completed_count'] ?? 'missing') . ")"
);
assertTest(
    (int)($userData['sos_bonus_points_earned'] ?? -1) >= 100,
    "sos_bonus_points_earned >= 100 after confirmed SOS (got: " . ($userData['sos_bonus_points_earned'] ?? 'missing') . ")"
);

// ─────────────────────────────────────────────────────────────────────────────
// SCENARIO 8: Existing balances not reset
// ─────────────────────────────────────────────────────────────────────────────
echo "\n--- Scenario 8: Existing point balances preserved ---\n";

// Helper was at $helperPointsBefore at start, should now be +150 (task) +250 (SOS) = +400 more
$helperFinal = $userRepo->findById($helperId);
$expectedMin = $helperPointsBefore + 150 + 250; // at minimum earned from these two
assertTest(
    $helperFinal['points'] >= $expectedMin,
    "Helper final points ($helperFinal[points]) >= expected minimum ($expectedMin)"
);

// ─────────────────────────────────────────────────────────────────────────────
// CLEANUP: Remove test users and test records
// ─────────────────────────────────────────────────────────────────────────────
$pdo->exec("DELETE FROM community_points_ledger WHERE user_id IN ('$helperId', '$requesterId')");
$pdo->exec("DELETE FROM notifications WHERE user_id IN ('$helperId', '$requesterId')");
$pdo->exec("DELETE FROM sos_live_locations WHERE emergency_id IN (SELECT id FROM emergencies WHERE requester_id = '$requesterId')");
$pdo->exec("DELETE FROM emergency_responses WHERE emergency_id IN (SELECT id FROM emergencies WHERE requester_id = '$requesterId')");
$pdo->exec("DELETE FROM emergencies WHERE requester_id = '$requesterId'");
$pdo->exec("DELETE FROM help_requests WHERE requester_id = '$requesterId'");
$pdo->exec("DELETE FROM auth_tokens WHERE user_id IN ('$helperId', '$requesterId')");
$pdo->exec("DELETE FROM user_profiles WHERE user_id IN ('$helperId', '$requesterId')");
$pdo->exec("DELETE FROM users WHERE id IN ('$helperId', '$requesterId')");

// ─────────────────────────────────────────────────────────────────────────────
// RESULTS
// ─────────────────────────────────────────────────────────────────────────────
echo "\n=================================================\n";
echo "RESULTS: $passed passed, $failed failed\n";
echo "=================================================\n";

exit($failed > 0 ? 1 : 0);

<?php
/**
 * test_phase2_reliability.php
 *
 * Automated verification of Phase 2 Backend Functional Reliability fixes:
 *   1. Chat NEW_MESSAGE notification carries conversationId (`conv_...`), recipient can fetch/reply & list inbox, non-participants blocked (403)
 *   2. Help request exposes assigned_helper_phone & requester_phone to task participants and redacts both for non-participants
 *   3. GET /api/tasks/history returns all completed and cancelled tasks for the authenticated user without 20-item silent truncation and isolates other users
 *   4. EmergencyRepository::findNearbyVerifiedHelpers() excludes requester accounts and users without GPS coordinates (no invented coordinates)
 *   5. FCM logout hygiene: POST /api/auth/logout and POST /api/users/fcm-token/deactivate deactivate only the current device's token,
 *      preserve other devices of the same user, clear legacy users.fcm_token fallback on that device, and reassign cleanly on account switch.
 */

declare(strict_types=1);

require_once __DIR__ . '/../bootstrap.php';

use NeighborHero\Repositories\DeviceTokenRepository;
use NeighborHero\Repositories\EmergencyRepository;
use NeighborHero\Repositories\HelpRequestRepository;
use NeighborHero\Repositories\TaskRepository;
use NeighborHero\Repositories\UserRepository;
use NeighborHero\Services\Database;

$pdo = Database::getConnection();
$passed = 0;
$failed = 0;

function assertP2(bool $cond, string $label): void {
    global $passed, $failed;
    if ($cond) {
        echo "  [PASS] $label\n";
        $passed++;
    } else {
        echo "  [FAIL] $label\n";
        $failed++;
    }
}

function p2Http(string $method, string $path, ?array $body = null, ?string $token = null): array {
    $url = 'http://127.0.0.1/neighborhero-api/public' . $path;
    $ch = curl_init($url);
    curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
    curl_setopt($ch, CURLOPT_CUSTOMREQUEST, $method);
    $headers = ['Accept: application/json'];
    if ($body !== null) {
        $headers[] = 'Content-Type: application/json';
        curl_setopt($ch, CURLOPT_POSTFIELDS, json_encode($body));
    }
    if ($token !== null) {
        $headers[] = 'Authorization: Bearer ' . $token;
    }
    curl_setopt($ch, CURLOPT_HTTPHEADER, $headers);
    $raw = curl_exec($ch);
    $code = curl_getinfo($ch, CURLINFO_HTTP_CODE);
    curl_close($ch);
    return [
        'code' => $code,
        'body' => json_decode((string)$raw, true),
        'raw'  => (string)$raw,
    ];
}

$tag = bin2hex(random_bytes(4));
$userRepo = new UserRepository($pdo);
$reqRepo = new HelpRequestRepository($pdo);
$taskRepo = new TaskRepository($pdo);
$emergencyRepo = new EmergencyRepository($pdo);
$tokenRepo = new DeviceTokenRepository($pdo);

$createdUserIds = [];
$createdRequestIds = [];
$createdConvIds = [];
$createdTokens = [];

try {
    $passHash = password_hash('Phase2Pass123!', PASSWORD_BCRYPT);

    $reqUser = $userRepo->create([
        'full_name' => "P2 Requester $tag",
        'email' => "p2_req_$tag@example.com",
        'phone' => '9876501111',
        'password_hash' => $passHash,
        'neighborhood' => 'Maplewood',
        'role' => 'requester',
    ]);
    $createdUserIds[] = $reqUser['id'];

    $helperGpsUser = $userRepo->create([
        'full_name' => "P2 Helper GPS $tag",
        'email' => "p2_hlp_gps_$tag@example.com",
        'phone' => '9876502222',
        'password_hash' => $passHash,
        'neighborhood' => 'Maplewood',
        'skills' => ['Groceries', 'Repairs'],
        'role' => 'helper',
    ]);
    $createdUserIds[] = $helperGpsUser['id'];
    $pdo->prepare("UPDATE users SET latitude = 37.7755, longitude = -122.4190, is_verified = 1, is_available_today = 1 WHERE id = :id")
        ->execute([':id' => $helperGpsUser['id']]);

    $helperNoGpsUser = $userRepo->create([
        'full_name' => "P2 Helper NoGPS $tag",
        'email' => "p2_hlp_nogps_$tag@example.com",
        'phone' => '9876503333',
        'password_hash' => $passHash,
        'neighborhood' => 'Maplewood',
        'skills' => ['Repairs'],
        'role' => 'helper',
    ]);
    $createdUserIds[] = $helperNoGpsUser['id'];
    $pdo->prepare("UPDATE users SET latitude = NULL, longitude = NULL, is_verified = 1, is_available_today = 1 WHERE id = :id")
        ->execute([':id' => $helperNoGpsUser['id']]);

    $nearbyRequesterOnly = $userRepo->create([
        'full_name' => "P2 Nearby Requester $tag",
        'email' => "p2_req_only_$tag@example.com",
        'phone' => '9876504444',
        'password_hash' => $passHash,
        'neighborhood' => 'Maplewood',
        'role' => 'requester',
    ]);
    $createdUserIds[] = $nearbyRequesterOnly['id'];
    $pdo->prepare("UPDATE users SET latitude = 37.7750, longitude = -122.4191, is_verified = 1, is_available_today = 1 WHERE id = :id")
        ->execute([':id' => $nearbyRequesterOnly['id']]);

    $outsiderUser = $userRepo->create([
        'full_name' => "P2 Outsider $tag",
        'email' => "p2_out_$tag@example.com",
        'phone' => '9876505555',
        'password_hash' => $passHash,
        'neighborhood' => 'Oakridge',
        'role' => 'helper',
        'skills' => ['Other'],
    ]);
    $createdUserIds[] = $outsiderUser['id'];

    $reqToken = p2Http('POST', '/api/auth/login', ['email' => $reqUser['email'], 'password' => 'Phase2Pass123!'])['body']['data']['token'] ?? '';
    $helperToken = p2Http('POST', '/api/auth/login', ['email' => $helperGpsUser['email'], 'password' => 'Phase2Pass123!'])['body']['data']['token'] ?? '';
    $outsiderToken = p2Http('POST', '/api/auth/login', ['email' => $outsiderUser['email'], 'password' => 'Phase2Pass123!'])['body']['data']['token'] ?? '';

    assertP2($reqToken !== '' && $helperToken !== '' && $outsiderToken !== '', "Test accounts authenticated via /api/auth/login");

    // -----------------------------------------------------------------
    // 1. Notification & Chat Navigation + Privacy
    // -----------------------------------------------------------------
    echo "\n--- 1. Chat NEW_MESSAGE Notification & Conversation Privacy ---\n";
    $sendRes = p2Http('POST', '/api/chat/messages', [
        'recipient_id' => $helperGpsUser['id'],
        'message_text' => "Hello helper $tag, can you pick up milk?",
    ], $reqToken);
    assertP2($sendRes['code'] === 201, "Requester sent private message via API");
    $convId = (string)($sendRes['body']['data']['conversation_id'] ?? '');
    if ($convId !== '') $createdConvIds[] = $convId;
    assertP2(strpos($convId, 'conv_') === 0, "Conversation ID starts with conv_ ($convId)");

    $helperNotifs = p2Http('GET', '/api/notifications', null, $helperToken);
    assertP2($helperNotifs['code'] === 200, "Helper fetched notifications");
    $msgNotifs = array_values(array_filter($helperNotifs['body']['data'] ?? [], fn($n) => ($n['type'] ?? '') === 'NEW_MESSAGE'));
    assertP2(count($msgNotifs) >= 1, "Helper received NEW_MESSAGE notification");
    assertP2(($msgNotifs[0]['related_request_id'] ?? '') === $convId, "NEW_MESSAGE notification carries exact conversation_id ($convId)");

    $convsRes = p2Http('GET', '/api/chat/conversations', null, $helperToken);
    assertP2($convsRes['code'] === 200, "Helper fetched conversation inbox via /api/chat/conversations");
    $inboxIds = array_column($convsRes['body']['data'] ?? [], 'id');
    assertP2(in_array($convId, $inboxIds, true), "Conversation appears in helper inbox");

    $threadRes = p2Http('GET', "/api/chat/messages?conversation_id=$convId", null, $helperToken);
    assertP2($threadRes['code'] === 200 && count($threadRes['body']['data'] ?? []) === 1, "Helper opens exact conversation using conversation_id");

    $replyRes = p2Http('POST', '/api/chat/messages', [
        'conversation_id' => $convId,
        'message_text' => "Sure thing, on my way!",
    ], $helperToken);
    assertP2($replyRes['code'] === 201 && ($replyRes['body']['data']['conversation_id'] ?? '') === $convId, "Helper replies successfully in opened conversation");

    $outsiderRead = p2Http('GET', "/api/chat/messages?conversation_id=$convId", null, $outsiderToken);
    assertP2($outsiderRead['code'] === 403, "Non-participant reading conversation blocked with HTTP 403");
    $outsiderReply = p2Http('POST', '/api/chat/messages', [
        'conversation_id' => $convId,
        'message_text' => "Intruder reply",
    ], $outsiderToken);
    assertP2($outsiderReply['code'] === 403, "Non-participant sending into conversation blocked with HTTP 403");

    // -----------------------------------------------------------------
    // 2. Role-Aware Phone Calling & Privacy Redaction
    // -----------------------------------------------------------------
    echo "\n--- 2. Participant Phone Fields & Redaction ---\n";
    $taskCreated = $reqRepo->create([
        'requester_id' => $reqUser['id'],
        'title' => "P2 Phone Check $tag",
        'category' => 'Groceries',
        'description' => 'Testing participant phones',
        'location' => 'Maplewood',
        'requested_time' => 'Today 4 PM',
    ]);
    $createdRequestIds[] = $taskCreated['id'];
    $taskRepo->assignHelper($taskCreated['id'], $helperGpsUser['id'], $helperGpsUser['id']);

    $reqView = p2Http('GET', "/api/requests/{$taskCreated['id']}", null, $reqToken);
    assertP2(($reqView['body']['data']['assigned_helper_phone'] ?? '') === '9876502222', "Requester receives assigned helper's actual phone");
    assertP2(($reqView['body']['data']['requester_phone'] ?? '') === '9876501111', "Requester receives own phone");

    $helperView = p2Http('GET', "/api/requests/{$taskCreated['id']}", null, $helperToken);
    assertP2(($helperView['body']['data']['requester_phone'] ?? '') === '9876501111', "Assigned helper receives requester's actual phone");

    $outsiderView = p2Http('GET', "/api/requests/{$taskCreated['id']}", null, $outsiderToken);
    assertP2(
        ($outsiderView['body']['data']['requester_phone'] ?? '') === ''
        && ($outsiderView['body']['data']['assigned_helper_phone'] ?? '') === '',
        "Non-participant has both requester_phone and assigned_helper_phone redacted"
    );

    // -----------------------------------------------------------------
    // 3. Task History (>20 items, Completed & Cancelled, User Isolation)
    // -----------------------------------------------------------------
    echo "\n--- 3. Task History Completeness & Isolation ---\n";
    for ($i = 1; $i <= 22; $i++) {
        $st = ($i % 2 === 0) ? 'CANCELLED' : 'COMPLETED';
        $hr = $reqRepo->create([
            'requester_id' => $reqUser['id'],
            'title' => "P2 History #$i $tag",
            'category' => 'Other',
            'description' => "Hist item $i",
            'location' => 'Maplewood',
            'requested_time' => 'Past',
            'status' => $st,
            'assigned_helper_id' => ($st === 'COMPLETED') ? $helperGpsUser['id'] : null,
        ]);
        $createdRequestIds[] = $hr['id'];
    }
    $outHistReq = $reqRepo->create([
        'requester_id' => $outsiderUser['id'],
        'title' => "Outsider Secret History $tag",
        'category' => 'Other',
        'description' => 'Should never appear for reqUser',
        'location' => 'Oakridge',
        'requested_time' => 'Past',
        'status' => 'COMPLETED',
    ]);
    $createdRequestIds[] = $outHistReq['id'];

    $histRes = p2Http('GET', '/api/tasks/history', null, $reqToken);
    assertP2($histRes['code'] === 200, "GET /api/tasks/history succeeds");
    $histItems = $histRes['body']['data'] ?? [];
    $histTitles = array_column($histItems, 'title');
    assertP2(count($histItems) >= 22, "GET /api/tasks/history returns all 22+ completed/cancelled items without 20-item limit (got " . count($histItems) . ")");
    assertP2(in_array("P2 History #1 $tag", $histTitles, true) && in_array("P2 History #2 $tag", $histTitles, true), "Both Completed and Cancelled user tasks included");
    assertP2(!in_array("Outsider Secret History $tag", $histTitles, true), "Other users' history tasks are isolated and excluded");

    $helperHistRes = p2Http('GET', '/api/tasks/history', null, $helperToken);
    $helperHistIds = array_column($helperHistRes['body']['data'] ?? [], 'id');
    assertP2(count($helperHistIds) >= 11, "Assigned helper sees all 11+ completed tasks they helped with");

    // -----------------------------------------------------------------
    // 4. SOS Helper Targeting (Excludes Requester & Missing GPS)
    // -----------------------------------------------------------------
    echo "\n--- 4. SOS Helper Targeting Exclusions ---\n";
    $nearby = $emergencyRepo->findNearbyVerifiedHelpers(37.7749, -122.4194, $reqUser['id'], 5.0);
    $nearbyIds = array_column($nearby, 'id');
    assertP2(in_array($helperGpsUser['id'], $nearbyIds, true), "Verified helper with nearby GPS included in SOS alerts");
    assertP2(!in_array($helperNoGpsUser['id'], $nearbyIds, true), "Verified helper WITHOUT GPS coordinates excluded (no fake location invented)");
    assertP2(!in_array($nearbyRequesterOnly['id'], $nearbyIds, true), "Requester account even with nearby GPS excluded from SOS helper alerts");
    assertP2(!in_array($reqUser['id'], $nearbyIds, true), "Triggering requester excluded from own SOS alert");

    // -----------------------------------------------------------------
    // 5. FCM Logout Hygiene (Single-Device Deactivation & Account Switch)
    // -----------------------------------------------------------------
    echo "\n--- 5. FCM Logout Hygiene & Multi-Device Preservation ---\n";
    $tokDev1 = "fcm_phase2_dev1_" . bin2hex(random_bytes(8));
    $tokDev2 = "fcm_phase2_dev2_" . bin2hex(random_bytes(8));
    $createdTokens[] = $tokDev1;
    $createdTokens[] = $tokDev2;

    p2Http('POST', '/api/users/fcm-token', [
        'fcm_token' => $tokDev1,
        'device_type' => 'android',
        'device_name' => 'PhoneA',
    ], $helperToken);
    p2Http('POST', '/api/users/fcm-token', [
        'fcm_token' => $tokDev2,
        'device_type' => 'android',
        'device_name' => 'TabletB',
    ], $helperToken);

    $helperTokensBefore = $tokenRepo->getTokensForUser($helperGpsUser['id']);
    assertP2(in_array($tokDev1, $helperTokensBefore, true) && in_array($tokDev2, $helperTokensBefore, true), "Both helper devices active before logout");

    // Logout Device1 only
    $logoutRes = p2Http('POST', '/api/auth/logout', [
        'fcm_token' => $tokDev1,
        'device_name' => 'PhoneA',
    ], $helperToken);
    assertP2($logoutRes['code'] === 200, "POST /api/auth/logout with device FCM token succeeds");

    $meAfterLogout = p2Http('GET', '/api/auth/me', null, $helperToken);
    assertP2($meAfterLogout['code'] === 401, "Revoked bearer session cannot access /api/auth/me");

    $helperTokensAfterLogout = $tokenRepo->getTokensForUser($helperGpsUser['id']);
    assertP2(!in_array($tokDev1, $helperTokensAfterLogout, true), "Logged-out Device1 token deactivated for helper");
    assertP2(in_array($tokDev2, $helperTokensAfterLogout, true), "Other device (TabletB) token for same helper remains active");

    // Account switch: Requester logs in on Device1 and registers tokDev1
    $regSwitch = p2Http('POST', '/api/users/fcm-token', [
        'fcm_token' => $tokDev1,
        'device_type' => 'android',
        'device_name' => 'PhoneA',
    ], $reqToken);
    assertP2($regSwitch['code'] === 200, "Second account registers Device1 token after login");
    $reqTokens = $tokenRepo->getTokensForUser($reqUser['id']);
    $helperTokensPostSwitch = $tokenRepo->getTokensForUser($helperGpsUser['id']);
    assertP2(in_array($tokDev1, $reqTokens, true), "Device1 token active for new logged-in account");
    assertP2(!in_array($tokDev1, $helperTokensPostSwitch, true), "Previous user cannot receive notifications on Device1 after account switch");

    // Biometric-session-preserved FCM deactivation endpoint
    $deactRes = p2Http('POST', '/api/users/fcm-token/deactivate', [
        'fcm_token' => $tokDev1,
        'device_name' => 'PhoneA',
    ], $reqToken);
    assertP2($deactRes['code'] === 200, "POST /api/users/fcm-token/deactivate succeeds");
    $reqTokensAfterDeact = $tokenRepo->getTokensForUser($reqUser['id']);
    assertP2(!in_array($tokDev1, $reqTokensAfterDeact, true), "Legacy users.fcm_token fallback cleared too; user has 0 active tokens on logged-out device");
} finally {
    // Cleanup temporary test rows
    foreach ($createdTokens as $t) {
        try { $tokenRepo->removeToken($t); } catch (\Throwable $_) {}
    }
    if (!empty($createdConvIds)) {
        $in = implode(',', array_fill(0, count($createdConvIds), '?'));
        $pdo->prepare("DELETE FROM chat_messages WHERE conversation_id IN ($in)")->execute($createdConvIds);
        $pdo->prepare("DELETE FROM chat_conversations WHERE id IN ($in)")->execute($createdConvIds);
    }
    if (!empty($createdRequestIds)) {
        $in = implode(',', array_fill(0, count($createdRequestIds), '?'));
        $pdo->prepare("DELETE FROM request_assignments WHERE request_id IN ($in)")->execute($createdRequestIds);
        $pdo->prepare("DELETE FROM task_status_history WHERE request_id IN ($in)")->execute($createdRequestIds);
        $pdo->prepare("DELETE FROM notifications WHERE related_request_id IN ($in)")->execute($createdRequestIds);
        $pdo->prepare("DELETE FROM help_requests WHERE id IN ($in)")->execute($createdRequestIds);
    }
    if (!empty($createdUserIds)) {
        $in = implode(',', array_fill(0, count($createdUserIds), '?'));
        $pdo->prepare("DELETE FROM notifications WHERE user_id IN ($in)")->execute($createdUserIds);
        $pdo->prepare("DELETE FROM user_device_tokens WHERE user_id IN ($in)")->execute($createdUserIds);
        $pdo->prepare("DELETE FROM auth_tokens WHERE user_id IN ($in)")->execute($createdUserIds);
        $pdo->prepare("DELETE FROM helper_skills WHERE user_id IN ($in)")->execute($createdUserIds);
        $pdo->prepare("DELETE FROM user_profiles WHERE user_id IN ($in)")->execute($createdUserIds);
        $pdo->prepare("DELETE FROM users WHERE id IN ($in)")->execute($createdUserIds);
    }
}

echo "\n=================================================================\n";
echo "Phase 2 Reliability Suite: Passed=$passed | Failed=$failed\n";
echo "=================================================================\n";
exit($failed > 0 ? 1 : 0);

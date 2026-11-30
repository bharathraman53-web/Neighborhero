<?php
/**
 * test_security_privacy.php
 *
 * Verifies Phase 1 Security & Privacy fixes across authenticated and unauthenticated calls:
 *   1. GET /api/users/{id} requires auth (401 unauthenticated); cross-user returns public fields only (no email/phone/coords); self returns full profile
 *   2. GET /api/requests and GET /api/requests/{id} require auth (401 unauthenticated)
 *   3. Request phone/coordinates redacted for non-participants; private targeted requests return 403 to third parties
 *   4. Helper endpoints (/api/helpers, /api/helpers/{id}, /api/helpers/recommendations, /api/requests/{id}/recommended-helpers, /api/helpers/leaderboard) require auth (401 unauthenticated) and omit private PII
 *   5. POST /api/auth/forgot-password never returns debug_otp on normal requests
 *   6. Direct HTTP access to /uploads/evidence/* is denied (403 Forbidden) while authorized participant access to /api/tasks/{id}/evidence/photo returns 200 and unauthorized returns 401/403
 *   7. Release config enforcement (APP_ENV=production forces debug=false, allow_dev_otp=false, cors.allowed_origins=[])
 */

declare(strict_types=1);

require_once __DIR__ . '/../bootstrap.php';

use NeighborHero\Services\Database;

$pdo = Database::getConnection();

$passed = 0;
$failed = 0;

function assertSec(bool $cond, string $label): void {
    global $passed, $failed;
    if ($cond) {
        echo "  [PASS] $label\n";
        $passed++;
    } else {
        echo "  [FAIL] $label\n";
        $failed++;
    }
}

function httpCall(string $method, string $path, ?array $body = null, ?string $token = null): array {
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

echo "=================================================\n";
echo "NeighborHero — Phase 1 Security & Privacy Suite\n";
echo "=================================================\n\n";

$suffix = bin2hex(random_bytes(4));
$digits = str_pad((string)random_int(1000000, 9999999), 7, '0', STR_PAD_LEFT);

$reqReg = httpCall('POST', '/api/auth/register', [
    'full_name' => "Sec Req $suffix",
    'email' => "sec_req_$suffix@test.local",
    'phone' => "941$digits",
    'password' => 'Password123!',
    'neighborhood' => 'Maplewood District',
    'role' => 'requester',
]);
$reqToken = $reqReg['body']['data']['token'] ?? null;
$reqId = $reqReg['body']['data']['user']['id'] ?? null;

$hlpReg = httpCall('POST', '/api/auth/register', [
    'full_name' => "Sec Helper $suffix",
    'email' => "sec_hlp_$suffix@test.local",
    'phone' => "942$digits",
    'password' => 'Password123!',
    'neighborhood' => 'Maplewood District',
    'role' => 'helper',
    'skills' => ['Groceries', 'Repairs'],
]);
$hlpToken = $hlpReg['body']['data']['token'] ?? null;
$hlpId = $hlpReg['body']['data']['user']['id'] ?? null;

$otherReg = httpCall('POST', '/api/auth/register', [
    'full_name' => "Sec Other $suffix",
    'email' => "sec_oth_$suffix@test.local",
    'phone' => "943$digits",
    'password' => 'Password123!',
    'neighborhood' => 'Oakridge',
    'role' => 'helper',
    'skills' => ['Groceries'],
]);
$otherToken = $otherReg['body']['data']['token'] ?? null;
$otherId = $otherReg['body']['data']['user']['id'] ?? null;

if (!$reqToken || !$hlpToken || !$otherToken) {
    echo "[FAIL] Failed to create temporary test users.\n";
    exit(1);
}

// Seed requester coordinates to verify redaction
$pdo->prepare("UPDATE users SET latitude = 37.7749, longitude = -122.4194 WHERE id = :id")->execute([':id' => $reqId]);

// 1. User profile auth & PII isolation
echo "--- 1. User Profile Endpoint Protection ---\n";
$unauthUser = httpCall('GET', "/api/users/$reqId");
assertSec($unauthUser['code'] === 401, "Unauthenticated GET /api/users/{id} returns 401");

$crossUser = httpCall('GET', "/api/users/$reqId", null, $otherToken);
assertSec($crossUser['code'] === 200, "Authenticated GET /api/users/{otherId} returns 200");
$crossData = $crossUser['body']['data'] ?? [];
assertSec(!array_key_exists('email', $crossData), "Cross-user profile omits email");
assertSec(!array_key_exists('phone', $crossData), "Cross-user profile omits phone");
assertSec(!array_key_exists('latitude', $crossData), "Cross-user profile omits latitude");
assertSec(!array_key_exists('longitude', $crossData), "Cross-user profile omits longitude");

$selfUser = httpCall('GET', "/api/users/$reqId", null, $reqToken);
assertSec($selfUser['code'] === 200 && ($selfUser['body']['data']['email'] ?? '') === "sec_req_$suffix@test.local", "Self GET /api/users/{selfId} returns full self profile");

// 2. Help Requests auth & PII redaction
echo "\n--- 2. Help Request Privacy & Access Control ---\n";
assertSec(httpCall('GET', '/api/requests')['code'] === 401, "Unauthenticated GET /api/requests returns 401");

$openCreate = httpCall('POST', '/api/requests', [
    'title' => "Sec Public Task $suffix",
    'category' => 'Groceries',
    'description' => 'Need milk and bread from market.',
    'location' => 'Maplewood District',
    'latitude' => 37.7751,
    'longitude' => -122.4189,
], $reqToken);
$openTaskId = $openCreate['body']['data']['id'] ?? null;
assertSec($openTaskId !== null, "Created open help request with GPS");

assertSec(httpCall('GET', "/api/requests/$openTaskId")['code'] === 401, "Unauthenticated GET /api/requests/{id} returns 401");

$nonPartShow = httpCall('GET', "/api/requests/$openTaskId", null, $otherToken);
assertSec($nonPartShow['code'] === 200, "Authenticated user can view general open request");
assertSec(($nonPartShow['body']['data']['requester_phone'] ?? 'x') === '', "Open request hides requester_phone from non-participants");
assertSec(($nonPartShow['body']['data']['latitude'] ?? null) === null, "Open request hides exact latitude from non-participants");
assertSec(($nonPartShow['body']['data']['longitude'] ?? null) === null, "Open request hides exact longitude from non-participants");

$privCreate = httpCall('POST', '/api/requests', [
    'title' => "Sec Private Task $suffix",
    'category' => 'Repairs',
    'description' => 'Private targeted repair task.',
    'location' => 'Maplewood District',
    'target_helper_id' => $hlpId,
    'latitude' => 37.7752,
    'longitude' => -122.4190,
], $reqToken);
$privTaskId = $privCreate['body']['data']['id'] ?? null;
assertSec(httpCall('GET', "/api/requests/$privTaskId", null, $otherToken)['code'] === 403, "Third party blocked from viewing targeted private request (403)");
assertSec(httpCall('GET', "/api/requests/$privTaskId", null, $hlpToken)['code'] === 200, "Target helper allowed to view targeted private request (200)");

// Assign helper -> participant can now see phone & GPS
httpCall('POST', "/api/tasks/$openTaskId/assign", ['helper_id' => $hlpId], $hlpToken);
$assignedShow = httpCall('GET', "/api/requests/$openTaskId", null, $hlpToken);
assertSec(($assignedShow['body']['data']['requester_phone'] ?? '') === "941$digits", "Assigned helper sees requester_phone");
assertSec(isset($assignedShow['body']['data']['latitude']), "Assigned helper sees task coordinates for navigation");

// 3. Helper endpoints auth & field filtering
echo "\n--- 3. Helper Endpoints Authentication & PII Filtering ---\n";
assertSec(httpCall('GET', '/api/helpers')['code'] === 401, "Unauthenticated GET /api/helpers returns 401");
assertSec(httpCall('GET', "/api/helpers/$hlpId")['code'] === 401, "Unauthenticated GET /api/helpers/{id} returns 401");
assertSec(httpCall('GET', '/api/helpers/recommendations?category=Groceries')['code'] === 401, "Unauthenticated GET /api/helpers/recommendations returns 401");
assertSec(httpCall('GET', "/api/requests/$openTaskId/recommended-helpers")['code'] === 401, "Unauthenticated GET /api/requests/{id}/recommended-helpers returns 401");
assertSec(httpCall('GET', '/api/helpers/leaderboard')['code'] === 401, "Unauthenticated GET /api/helpers/leaderboard returns 401");
assertSec(httpCall('GET', "/api/requests/$openTaskId/recommended-helpers", null, $otherToken)['code'] === 403, "Non-owner blocked from viewing request-specific recommendations (403)");

$authLeaderboard = httpCall('GET', '/api/helpers/leaderboard', null, $reqToken);
assertSec($authLeaderboard['code'] === 200, "Authenticated GET /api/helpers/leaderboard returns 200");
$firstLeader = $authLeaderboard['body']['data'][0] ?? [];
assertSec(!array_key_exists('email', $firstLeader) && !array_key_exists('phone', $firstLeader) && !array_key_exists('latitude', $firstLeader), "Leaderboard omits private PII");

// 4. Forgot password debug_otp removal
echo "\n--- 4. Password Reset OTP Non-Exposure ---\n";
$forgotRes = httpCall('POST', '/api/auth/forgot-password', ['email_or_phone' => "sec_req_$suffix@test.local"]);
assertSec($forgotRes['code'] === 200, "POST /api/auth/forgot-password returns 200");
assertSec(!array_key_exists('debug_otp', $forgotRes['body']['data'] ?? []), "Normal forgot-password response omits debug_otp");

// 5. Evidence direct access blocked & authorized streaming works
echo "\n--- 5. Completion Evidence Access Control ---\n";
$tmpImgName = "evidence_sec_test_{$suffix}.png";
$evidenceDir = __DIR__ . '/../public/uploads/evidence';
if (!is_dir($evidenceDir)) mkdir($evidenceDir, 0755, true);
// Tiny valid 1x1 PNG
$pngBytes = base64_decode('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=');
file_put_contents($evidenceDir . '/' . $tmpImgName, $pngBytes);
httpCall('POST', "/api/tasks/$openTaskId/confirm-start", null, $hlpToken);
httpCall('POST', "/api/tasks/$openTaskId/submit-completion", [
    'notes' => 'Delivered safely for security verification',
    'proof_photo_url' => "uploads/evidence/$tmpImgName",
], $hlpToken);

$directHttp = httpCall('GET', "/uploads/evidence/$tmpImgName");
assertSec($directHttp['code'] === 403, "Direct HTTP GET /uploads/evidence/$tmpImgName blocked with 403 Forbidden (got {$directHttp['code']})");
assertSec(httpCall('GET', "/api/tasks/$openTaskId/evidence/photo")['code'] === 401, "Unauthenticated GET /api/tasks/{id}/evidence/photo returns 401");
assertSec(httpCall('GET', "/api/tasks/$openTaskId/evidence/photo", null, $otherToken)['code'] === 403, "Unauthorized third party GET /api/tasks/{id}/evidence/photo returns 403");
assertSec(httpCall('GET', "/api/tasks/$openTaskId/evidence/photo", null, $reqToken)['code'] === 200, "Requester GET /api/tasks/{id}/evidence/photo returns 200");
assertSec(httpCall('GET', "/api/tasks/$openTaskId/evidence/photo", null, $hlpToken)['code'] === 200, "Assigned helper GET /api/tasks/{id}/evidence/photo returns 200");

// 6. Release configuration safety test (in isolated child PHP process with production env)
echo "\n--- 6. Release Configuration Hardening ---\n";
$appFile = addslashes(realpath(__DIR__ . '/../config/app.php'));
$phpBin = escapeshellarg(PHP_BINARY);
$cmd = $phpBin . ' -r "putenv(\'APP_ENV=production\'); putenv(\'APP_DEBUG=true\'); putenv(\'NEIGHBORHERO_ALLOW_DEV_OTP=true\'); $c = require \'' . $appFile . '\'; echo json_encode([\'env\'=>$c[\'env\'],\'debug\'=>$c[\'debug\'],\'otp\'=>$c[\'allow_dev_otp\'],\'cors\'=>$c[\'cors\'][\'allowed_origins\']]);"';
$releaseOut = shell_exec($cmd);
$releaseCfg = json_decode((string)$releaseOut, true);
assertSec(is_array($releaseCfg) && $releaseCfg['debug'] === false, "Release config forces debug=false even if APP_DEBUG=true");
assertSec(is_array($releaseCfg) && $releaseCfg['otp'] === false, "Release config forces allow_dev_otp=false even if NEIGHBORHERO_ALLOW_DEV_OTP=true");
assertSec(is_array($releaseCfg) && $releaseCfg['cors'] === [], "Release config disables wildcard CORS (allowed_origins=[])");

// Cleanup temporary test files & DB records
@unlink($evidenceDir . '/' . $tmpImgName);
$pdo->exec("DELETE FROM notifications WHERE user_id IN ('$reqId', '$hlpId', '$otherId')");
$pdo->exec("DELETE FROM password_resets WHERE user_id IN ('$reqId', '$hlpId', '$otherId')");
$pdo->exec("DELETE FROM help_requests WHERE requester_id = '$reqId'");
$pdo->exec("DELETE FROM users WHERE id IN ('$reqId', '$hlpId', '$otherId')");

echo "\n=================================================\n";
echo "RESULTS: $passed passed, $failed failed\n";
echo "=================================================\n";
exit($failed > 0 ? 1 : 0);

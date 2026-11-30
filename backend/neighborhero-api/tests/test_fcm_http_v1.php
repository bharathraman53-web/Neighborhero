<?php
declare(strict_types=1);

require_once __DIR__ . '/../bootstrap.php';

use NeighborHero\Services\GoogleOAuthService;
use NeighborHero\Services\FcmService;
use NeighborHero\Repositories\DeviceTokenRepository;
use NeighborHero\Services\Database;

echo "=================================================================\n";
echo "NeighborHero — Firebase Cloud Messaging HTTP v1 Test Suite\n";
echo "=================================================================\n\n";

$passed = 0;
$failed = 0;

function assertCondition(bool $cond, string $msg): void {
    global $passed, $failed;
    if ($cond) {
        $passed++;
        echo "  [PASS] {$msg}\n";
    } else {
        $failed++;
        echo "  [FAIL] {$msg}\n";
    }
}

// -----------------------------------------------------------------
// TEST 1: GoogleOAuthService - Unconfigured Graceful State
// -----------------------------------------------------------------
echo "--- 1. Google OAuth Service: Unconfigured State & Safety ---\n";
$unconfiguredOAuth = new GoogleOAuthService('non_existent_file.json', null);
assertCondition(!$unconfiguredOAuth->isConfigured(), "Detects missing service account and reports isConfigured = false");
assertCondition($unconfiguredOAuth->getAccessToken() === null, "Returns null access token gracefully without fatal errors");
assertCondition($unconfiguredOAuth->createRs256Jwt() === null, "Returns null JWT when credentials are not loaded");

// -----------------------------------------------------------------
// TEST 2: GoogleOAuthService - Real RS256 JWT Generation & Verification
// -----------------------------------------------------------------
echo "\n--- 2. Google OAuth Service: RS256 JWT Generation & Verification ---\n";
// Generate ephemeral RSA 2048 key pair to test real OpenSSL RS256 signature
$cnfPath = 'C:/xampp/php/extras/ssl/openssl.cnf';
$sslConfig = [
    'private_key_bits' => 2048,
    'private_key_type' => OPENSSL_KEYTYPE_RSA,
];
if (file_exists($cnfPath)) {
    $sslConfig['config'] = $cnfPath;
}
$keyRes = openssl_pkey_new($sslConfig);
openssl_pkey_export($keyRes, $privKey, null, $sslConfig);
$pubKeyDetails = openssl_pkey_get_details($keyRes);
$pubKey = $pubKeyDetails['key'];

$mockServiceAccountJson = json_encode([
    'type' => 'service_account',
    'project_id' => 'neighborhero-b8889',
    'private_key_id' => 'test_key_id_123',
    'private_key' => $privKey,
    'client_email' => 'firebase-adminsdk@neighborhero-b8889.iam.gserviceaccount.com',
    'client_id' => '811241078937',
    'auth_uri' => 'https://accounts.google.com/o/oauth2/auth',
    'token_uri' => 'https://oauth2.googleapis.com/token',
]);

$testOAuth = new GoogleOAuthService(null, $mockServiceAccountJson);
assertCondition($testOAuth->isConfigured(), "Service account loaded from JSON configuration");
assertCondition($testOAuth->getClientEmail() === 'firebase-adminsdk@neighborhero-b8889.iam.gserviceaccount.com', "Extracted client_email correctly");
assertCondition($testOAuth->getProjectId() === 'neighborhero-b8889', "Extracted project_id = neighborhero-b8889");

$jwt = $testOAuth->createRs256Jwt(3600);
assertCondition(!empty($jwt), "Successfully generated RS256 signed JWT string");

$jwtParts = explode('.', (string)$jwt);
assertCondition(count($jwtParts) === 3, "JWT has exactly 3 segments (Header.Payload.Signature)");

$header = json_decode(base64_decode(strtr($jwtParts[0], '-_', '+/')), true);
$payload = json_decode(base64_decode(strtr($jwtParts[1], '-_', '+/')), true);
$signature = base64_decode(strtr($jwtParts[2], '-_', '+/'));

assertCondition($header['alg'] === 'RS256', "JWT header algorithm is RS256");
assertCondition($header['typ'] === 'JWT', "JWT header type is JWT");
assertCondition($payload['iss'] === 'firebase-adminsdk@neighborhero-b8889.iam.gserviceaccount.com', "JWT payload issuer matches client_email");
assertCondition($payload['aud'] === 'https://oauth2.googleapis.com/token', "JWT payload audience is Google token endpoint");
assertCondition($payload['scope'] === 'https://www.googleapis.com/auth/firebase.messaging', "JWT payload scope is FCM scope");
assertCondition(($payload['exp'] - $payload['iat']) === 3600, "JWT expiry is set to 3600 seconds");

// Cryptographically verify RS256 signature using OpenSSL and public key
$verifyData = "{$jwtParts[0]}.{$jwtParts[1]}";
$verifyResult = openssl_verify($verifyData, $signature, $pubKey, OPENSSL_ALGO_SHA256);
assertCondition($verifyResult === 1, "Cryptographic verification of RS256 signature against public key PASSED");

// -----------------------------------------------------------------
// TEST 3: FCM Service - HTTP v1 Project Configuration & Schema
// -----------------------------------------------------------------
echo "\n--- 3. FCM Service: HTTP v1 Project ID & Payload Formatting ---\n";
$fcm = new FcmService();
assertCondition($fcm->getProjectId() === 'neighborhero-b8889', "FcmService default project_id is neighborhero-b8889");

if ($fcm->isHttpV1Configured()) {
    // Service account is live and active on this host
    assertCondition($fcm->isHttpV1Configured() === true, "FcmService detects live Google service account key");
    $oauthService = new GoogleOAuthService();
    $token = $oauthService->getAccessToken();
    assertCondition(!empty($token) && strpos($token, 'ya29.') === 0, "Google OAuth 2.0 generates live Bearer token (ya29...)");

    // Live endpoint send with sample tokens correctly reports live mode and captures Google validation response
    $res = $fcm->sendSosAlert(
        ['sample_device_token_abc_123'],
        [
            'id' => 'sos_test_v1_001',
            'latitude' => 37.7749,
            'longitude' => -122.4194,
            'address' => '789 Market St, SF',
            'description' => 'Urgent assistance needed',
        ],
        'Sarah Requester'
    );
    assertCondition($res['mode'] === 'http_v1', "Reports mode = http_v1 when service account private key is present");
    assertCondition($res['project_id'] === 'neighborhero-b8889', "Response confirms project_id = neighborhero-b8889");
    assertCondition(isset($res['failed_count']), "Captures failed_count for invalid test tokens");
} else {
    // Fallback simulated dispatch when credentials are not yet on host
    $res = $fcm->sendSosAlert(
        ['sample_device_token_abc_123', 'sample_device_token_def_456'],
        [
            'id' => 'sos_test_v1_001',
            'latitude' => 37.7749,
            'longitude' => -122.4194,
            'address' => '789 Market St, SF',
            'description' => 'Urgent assistance needed',
        ],
        'Sarah Requester'
    );
    assertCondition($res['success'] === true, "Simulated dispatch returns success");
    assertCondition($res['sent_count'] === 2, "Sent count matches token count (2)");
    assertCondition($res['project_id'] === 'neighborhero-b8889', "Response confirms project_id = neighborhero-b8889");
    assertCondition($res['mode'] === 'simulated', "Reports mode = simulated when service account private key is pending");
}

// -----------------------------------------------------------------
// TEST 4: Device Token Upsert & Invalidation
// -----------------------------------------------------------------
echo "\n--- 4. Device Token Repository Persistence ---\n";
$pdo = Database::getConnection();
$tokenRepo = new DeviceTokenRepository($pdo);

// Prefer dedicated test user so real user tokens are never altered
$stmt = $pdo->query("SELECT id FROM users WHERE email = 'sos_helper_a@neighborhero.com' LIMIT 1");
$testUid = $stmt->fetchColumn();
if (!$testUid) {
    $stmt = $pdo->query("SELECT id FROM users LIMIT 1");
    $testUid = $stmt->fetchColumn();
}

if ($testUid) {
    $testToken = 'fcm_v1_token_test_' . bin2hex(random_bytes(8));
    $upsertSuccess = $tokenRepo->upsertToken($testUid, $testToken, 'android', 'Pixel 8 Pro');
    assertCondition($upsertSuccess === true, "DeviceTokenRepository::upsertToken succeeded");

    $retrieved = $tokenRepo->getTokensForUser($testUid);
    assertCondition(in_array($testToken, $retrieved, true), "Device token retrievable from repository for user");

    // Re-upsert with same token (idempotent / duplicate-proof)
    $reUpsert = $tokenRepo->upsertToken($testUid, $testToken, 'android', 'Pixel 8 Pro');
    assertCondition($reUpsert === true, "Repeated upsert is idempotent");

    $tokenRepo->removeToken($testToken);
    $afterRemove = $tokenRepo->getTokensForUser($testUid);
    assertCondition(!in_array($testToken, $afterRemove, true), "Device token removed upon cleanup");

    // -----------------------------------------------------------------
    // TEST 5: Same-Device Superseded Token Deactivation & Multi-Device Preservation
    // -----------------------------------------------------------------
    echo "\n--- 5. Token Hygiene: Same-Device Replacement vs Other-Device Preservation ---\n";
    $dev1Old = 'fcm_prod_dev1_old_' . bin2hex(random_bytes(8));
    $dev2Valid = 'fcm_prod_dev2_valid_' . bin2hex(random_bytes(8));
    $dev1New = 'fcm_prod_dev1_new_' . bin2hex(random_bytes(8));
    $devFallback = 'fcm_dev_obsolete_1234';

    $tokenRepo->upsertToken($testUid, $devFallback, 'android', 'Pixel 8 Pro');
    $tokenRepo->upsertToken($testUid, $dev1Old, 'android', 'Pixel 8 Pro');
    $tokenRepo->upsertToken($testUid, $dev2Valid, 'android', 'Galaxy Tab S9');
    $tokenRepo->upsertToken($testUid, $dev1New, 'android', 'Pixel 8 Pro');

    $activeTokens = $tokenRepo->getTokensForUser($testUid);
    assertCondition(!in_array($dev1Old, $activeTokens, true), "Superseded token on same device (Pixel 8 Pro) must be deactivated");
    assertCondition(in_array($dev1New, $activeTokens, true), "New replacement token on Pixel 8 Pro must be active");
    assertCondition(in_array($dev2Valid, $activeTokens, true), "Valid token on other device (Galaxy Tab S9) must be preserved");
    assertCondition(!in_array($devFallback, $activeTokens, true), "Obsolete fcm_dev_ fallback token must not appear in active fan-out");

    // Verify masking helper never exposes full tokens
    $masked = DeviceTokenRepository::maskToken($dev1New);
    assertCondition(strpos($masked, $dev1New) === false && strpos($masked, '...') !== false, "maskToken masks sensitive FCM registration token");

    // Clean up test tokens
    $tokenRepo->removeToken($dev1Old);
    $tokenRepo->removeToken($dev1New);
    $tokenRepo->removeToken($dev2Valid);
    $tokenRepo->removeToken($devFallback);
}

echo "\n=================================================================\n";
echo "Total Tests Run: " . ($passed + $failed) . "\n";
echo "Passed: {$passed} | Failed: {$failed}\n";
echo "=================================================================\n";

if ($failed > 0) {
    exit(1);
}

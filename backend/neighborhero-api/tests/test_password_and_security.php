<?php
declare(strict_types=1);

require_once __DIR__ . '/../bootstrap.php';

use NeighborHero\Services\Database;
use NeighborHero\Services\AuthService;
use NeighborHero\Repositories\UserRepository;

$pdo = Database::getConnection();
$authService = new AuthService($pdo);
$userRepo = new UserRepository($pdo);

$testCount = 0;
$passCount = 0;
$failCount = 0;

function assertCondition(bool $condition, string $description): void {
    global $testCount, $passCount, $failCount;
    $testCount++;
    if ($condition) {
        $passCount++;
        echo "  [PASS] $description\n";
    } else {
        $failCount++;
        echo "  [FAIL] $description\n";
    }
}

function requestJson(string $method, string $uri, array $body = [], ?string $token = null): array {
    $baseUrl = 'http://127.0.0.1/neighborhero-api/public';
    $ch = curl_init($baseUrl . $uri);
    curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
    curl_setopt($ch, CURLOPT_CUSTOMREQUEST, $method);

    $headers = ['Accept: application/json', 'Content-Type: application/json'];
    if ($token !== null) {
        $headers[] = 'Authorization: Bearer ' . $token;
    }
    curl_setopt($ch, CURLOPT_HTTPHEADER, $headers);

    if (!empty($body)) {
        curl_setopt($ch, CURLOPT_POSTFIELDS, json_encode($body));
    }

    $response = curl_exec($ch);
    $status = curl_getinfo($ch, CURLINFO_HTTP_CODE);
    curl_close($ch);

    return [
        'status' => $status,
        'body' => json_decode((string)$response, true) ?: [],
        'raw' => (string)$response
    ];
}

echo "=== NeighborHero Password Reset & Security Test Suite ===\n\n";

$ts = time();
$email = "sec_test_{$ts}@neighborhero.local";
$phone = "9" . substr((string)$ts, -9);
$initialPassword = "OriginalPassword123!";

// Create test user
$user = $userRepo->create([
    'full_name' => "Security Test User {$ts}",
    'email' => $email,
    'phone' => $phone,
    'password_hash' => $authService->hashPassword($initialPassword),
    'neighborhood' => 'Maplewood District',
    'role' => 'requester'
]);
$userId = $user['id'];
$initialToken = $authService->createToken($userId);

// --- 1. Forgot Password & Account Enumeration Prevention ---
echo "--- 1. Forgot Password & Account Enumeration Prevention ---\n";
// Nonexistent email
$resNonexistent = requestJson('POST', '/api/auth/forgot-password', [
    'email_or_phone' => 'nonexistent_account_9999999@neighborhero.local'
]);
assertCondition($resNonexistent['status'] === 200, "Nonexistent account request returns HTTP 200 (prevents enumeration)");
assertCondition(
    str_contains($resNonexistent['body']['message'] ?? '', 'verification code has been dispatched'),
    "Generic response message does not disclose account non-existence"
);

// Valid user email
$resForgotEmail = requestJson('POST', '/api/auth/forgot-password', [
    'email_or_phone' => $email
]);
assertCondition($resForgotEmail['status'] === 200, "Valid email request returns HTTP 200");
assertCondition(
    !array_key_exists('debug_otp', $resForgotEmail['body']['data'] ?? []),
    "Normal forgot-password response does NOT expose debug_otp"
);

// Check DB entry created by forgot-password
$stmt = $pdo->prepare("SELECT * FROM password_resets WHERE identifier = :ident AND is_used = 0 ORDER BY created_at DESC LIMIT 1");
$stmt->execute([':ident' => $email]);
$resetRow = $stmt->fetch();
assertCondition(!empty($resetRow), "Password reset record stored in MySQL password_resets table");
assertCondition(!empty($resetRow['otp_hash']) && str_starts_with($resetRow['otp_hash'], '$2'), "OTP is securely hashed in database with password_hash()");

// Set a known 6-digit test OTP hash in the DB record so the test can exercise verify-otp without debug_otp leakage
$otp = '482913';
$pdo->prepare("UPDATE password_resets SET otp_hash = :hash WHERE id = :id")
    ->execute([':hash' => password_hash($otp, PASSWORD_DEFAULT), ':id' => $resetRow['id']]);

// --- 2. OTP Verification & Rate-Limiting ---
echo "\n--- 2. OTP Verification & Rate-Limiting ---\n";
// Wrong OTP
$resWrongOtp = requestJson('POST', '/api/auth/verify-otp', [
    'email_or_phone' => $email,
    'otp' => '000000'
]);
assertCondition($resWrongOtp['status'] === 422, "Incorrect OTP returns HTTP 422 Unprocessable");
assertCondition(str_contains($resWrongOtp['body']['message'] ?? '', 'remaining'), "Error message states remaining attempts");

// Verify attempt counter incremented in DB
$stmtAttempts = $pdo->prepare("SELECT attempts FROM password_resets WHERE id = :id");
$stmtAttempts->execute([':id' => $resetRow['id']]);
$currAttempts = (int)$stmtAttempts->fetchColumn();
assertCondition($currAttempts === 1, "Attempt counter in DB incremented to 1");

// Correct OTP
$resCorrectOtp = requestJson('POST', '/api/auth/verify-otp', [
    'email_or_phone' => $email,
    'otp' => $otp
]);
assertCondition($resCorrectOtp['status'] === 200, "Correct OTP returns HTTP 200");
$resetToken = $resCorrectOtp['body']['data']['reset_token'] ?? '';
assertCondition(!empty($resetToken) && str_starts_with($resetToken, 'rst_'), "Issued one-time reset token starting with rst_");

// Re-verifying with same OTP fails (already marked verified / used)
$resReverify = requestJson('POST', '/api/auth/verify-otp', [
    'email_or_phone' => $email,
    'otp' => $otp
]);
assertCondition($resReverify['status'] === 400, "Re-verifying with same OTP is rejected (single-use)");

// --- 3. Password Reset Execution & Session Invalidation ---
echo "\n--- 3. Password Reset Execution & Session Invalidation ---\n";
// Mismatched confirmation
$resMismatch = requestJson('POST', '/api/auth/reset-password', [
    'reset_token' => $resetToken,
    'new_password' => 'NewPassword123!',
    'confirm_password' => 'DifferentPassword123!'
]);
assertCondition($resMismatch['status'] === 422, "Mismatched passwords rejected with HTTP 422");

// Short password
$resShort = requestJson('POST', '/api/auth/reset-password', [
    'reset_token' => $resetToken,
    'new_password' => '123',
    'confirm_password' => '123'
]);
assertCondition($resShort['status'] === 422, "Short password (<6 chars) rejected with HTTP 422");

// Successful reset
$newPassword = "BrandNewSecurePassword456!";
$resReset = requestJson('POST', '/api/auth/reset-password', [
    'reset_token' => $resetToken,
    'new_password' => $newPassword,
    'confirm_password' => $newPassword
]);
assertCondition($resReset['status'] === 200, "Valid password reset returns HTTP 200");
assertCondition(
    str_contains($resReset['body']['message'] ?? '', 'reset successfully'),
    "Confirmation message returned to user"
);

// Reset token cannot be reused
$resReuseToken = requestJson('POST', '/api/auth/reset-password', [
    'reset_token' => $resetToken,
    'new_password' => 'AnotherPassword789!',
    'confirm_password' => 'AnotherPassword789!'
]);
assertCondition($resReuseToken['status'] === 400, "Reused reset token rejected with HTTP 400");

// Session invalidation: Old bearer token MUST be revoked
$resOldToken = requestJson('GET', '/api/auth/me', [], $initialToken);
assertCondition($resOldToken['status'] === 401, "All older bearer tokens revoked after password reset (HTTP 401)");

// Login with OLD password must fail
$resOldLogin = requestJson('POST', '/api/auth/login', [
    'email_or_phone' => $email,
    'password' => $initialPassword
]);
assertCondition($resOldLogin['status'] === 401, "Login with old password fails (HTTP 401)");

// Login with NEW password must succeed
$resNewLogin = requestJson('POST', '/api/auth/login', [
    'email_or_phone' => $email,
    'password' => $newPassword
]);
assertCondition($resNewLogin['status'] === 200, "Login with new reset password succeeds (HTTP 200)");
$activeToken = $resNewLogin['body']['data']['token'] ?? '';
assertCondition(!empty($activeToken), "New session bearer token issued upon login");

// --- 4. Change Password in Settings ---
echo "\n--- 4. Change Password in Settings ---\n";
// Unauthenticated request
$resUnauthChange = requestJson('POST', '/api/auth/change-password', [
    'current_password' => $newPassword,
    'new_password' => 'ThirdPassword789!',
    'confirm_password' => 'ThirdPassword789!'
]);
assertCondition($resUnauthChange['status'] === 401, "Unauthenticated change-password request returns HTTP 401");

// Incorrect current password
$resWrongCurrent = requestJson('POST', '/api/auth/change-password', [
    'current_password' => 'WrongCurrentPassword!',
    'new_password' => 'ThirdPassword789!',
    'confirm_password' => 'ThirdPassword789!'
], $activeToken);
assertCondition($resWrongCurrent['status'] === 401, "Incorrect current password rejected with HTTP 401");
assertCondition(
    str_contains($resWrongCurrent['body']['message'] ?? '', 'Current password is incorrect'),
    "Accurate error message explains current password mismatch"
);

// Reusing current password
$resReuseCurrent = requestJson('POST', '/api/auth/change-password', [
    'current_password' => $newPassword,
    'new_password' => $newPassword,
    'confirm_password' => $newPassword
], $activeToken);
assertCondition($resReuseCurrent['status'] === 422, "Reusing identical password rejected with HTTP 422");

// Mismatched confirmation
$resMismatchChange = requestJson('POST', '/api/auth/change-password', [
    'current_password' => $newPassword,
    'new_password' => 'ThirdPassword789!',
    'confirm_password' => 'DifferentPassword!'
], $activeToken);
assertCondition($resMismatchChange['status'] === 422, "Mismatched confirmation rejected with HTTP 422");

// Successful change password
$thirdPassword = "FinalUpdatedPassword999!";
$resSuccessChange = requestJson('POST', '/api/auth/change-password', [
    'current_password' => $newPassword,
    'new_password' => $thirdPassword,
    'confirm_password' => $thirdPassword
], $activeToken);
assertCondition($resSuccessChange['status'] === 200, "Valid change-password returns HTTP 200");
$rotatedToken = $resSuccessChange['body']['data']['token'] ?? '';
assertCondition(!empty($rotatedToken), "Fresh rotated session token returned after password update");

// Login with updated third password succeeds
$resThirdLogin = requestJson('POST', '/api/auth/login', [
    'email_or_phone' => $phone, // Test phone login identifier as well
    'password' => $thirdPassword
]);
assertCondition($resThirdLogin['status'] === 200, "Login using phone number identifier with updated password succeeds");

echo "\n==================================================\n";
echo "Total Tests: $testCount | Passed: $passCount | Failed: $failCount\n";
echo "==================================================\n";

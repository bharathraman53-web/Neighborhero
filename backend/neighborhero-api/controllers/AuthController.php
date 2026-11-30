<?php
declare(strict_types=1);

namespace NeighborHero\Controllers;

use NeighborHero\Middleware\AuthMiddleware;
use NeighborHero\Repositories\DeviceTokenRepository;
use NeighborHero\Repositories\UserRepository;
use NeighborHero\Services\AuthService;
use NeighborHero\Services\Database;
use NeighborHero\Services\Response;
use NeighborHero\Validators\Validator;

class AuthController {
    private UserRepository $userRepository;
    private DeviceTokenRepository $deviceTokenRepository;
    private AuthService $authService;

    public function __construct() {
        $pdo = Database::getConnection();
        $this->userRepository = new UserRepository($pdo);
        $this->deviceTokenRepository = new DeviceTokenRepository($pdo);
        $this->authService = new AuthService($pdo);
    }

    public function register(): void {
        $input = json_decode(file_get_contents('php://input'), true) ?: $_POST;

        $validator = Validator::make($input)
            ->required('full_name')
            ->minLength('full_name', 2)
            ->required('email')
            ->email('email')
            ->required('password')
            ->minLength('password', 6)
            ->required('phone')
            ->phone10('phone');

        if (!$validator->passes()) {
            Response::error($validator->firstError() ?: 'Validation failed', 422, $validator->errors());
        }

        $email = strtolower(trim($input['email']));
        if ($this->userRepository->findByEmail($email)) {
            Response::error('An account with this email address already exists.', 409);
        }

        $phone = trim((string)$input['phone']);
        if ($this->userRepository->findByPhone($phone)) {
            Response::error('An account with this phone number already exists.', 409);
        }

        $passwordHash = $this->authService->hashPassword((string)$input['password']);

        $user = $this->userRepository->create([
            'full_name' => trim($input['full_name']),
            'email' => $email,
            'phone' => $phone,
            'password_hash' => $passwordHash,
            'role' => $input['role'] ?? (!empty($input['skills']) ? 'helper' : 'requester'),
            'neighborhood' => $input['neighborhood'] ?? 'Maplewood District',
            'bio' => $input['bio'] ?? '',
            'avatar_url' => $input['avatar_url'] ?? '',
            'skills' => $input['skills'] ?? ['Groceries', 'Repairs'],
        ]);

        $token = $this->authService->createToken($user['id']);

        Response::success([
            'token' => $token,
            'user' => $user,
        ], 'Registration successful', 201);
    }

    public function login(): void {
        $input = json_decode(file_get_contents('php://input'), true) ?: $_POST;

        // Allow either 'email_or_phone' or 'email'
        if (empty($input['email_or_phone']) && !empty($input['email'])) {
            $input['email_or_phone'] = $input['email'];
        }

        $validator = Validator::make($input)
            ->required('email_or_phone', 'Email or Phone')
            ->required('password', 'Password');

        if (!$validator->passes()) {
            Response::error($validator->firstError() ?: 'Validation failed', 422, $validator->errors());
        }

        // Normalize email or phone input
        $identifier = trim((string)$input['email_or_phone']);
        $password = (string)$input['password'];
        $isEmail = str_contains($identifier, '@');

        $user = $isEmail
            ? $this->userRepository->findByEmail($identifier)
            : $this->userRepository->findByPhone($identifier);

        // Fallback for legacy accounts from userdb if not yet in neighborhero_db
        if (!$user && $isEmail) {
            $legacy = $this->userRepository->findLegacyUserByEmail($identifier);
            if ($legacy && $this->authService->verifyPassword($password, $legacy['password'])) {
                // Seamlessly migrate legacy account into neighborhero_db
                $newHash = $this->authService->hashPassword($password);
                $user = $this->userRepository->create([
                    'full_name' => trim($legacy['name'] ?: 'Neighbor'),
                    'email' => strtolower(trim($legacy['email'])),
                    'password_hash' => $newHash,
                    'role' => 'requester',
                    'neighborhood' => 'Maplewood District',
                    'bio' => 'Community neighbor.',
                    'skills' => ['Groceries', 'Repairs'],
                    'created_at' => $legacy['created_at'] ?? date('Y-m-d H:i:s'),
                ]);
            }
        }

        if (!$user) {
            Response::error('Incorrect email or phone number, or password. Please try again.', 401);
        }

        // Verify password against current password_hash (supports bcrypt and legacy formats)
        $authenticated = $this->authService->verifyPassword($password, $user['password_hash']);

        // If primary verification failed, check if user has an older legacy password in userdb
        if (!$authenticated && !empty($user['email'])) {
            $legacy = $this->userRepository->findLegacyUserByEmail($user['email']);
            if ($legacy && $this->authService->verifyPassword($password, $legacy['password'])) {
                $authenticated = true;
                // Seamlessly upgrade to modern bcrypt hash
                $newHash = $this->authService->hashPassword($password);
                $this->userRepository->updatePassword($user['id'], $newHash);
                $user['password_hash'] = $newHash;
            }
        }

        if (!$authenticated) {
            Response::error('Incorrect email or phone number, or password. Please try again.', 401);
        }

        // Automatically re-hash legacy/plain-text passwords to bcrypt upon successful login
        if ($this->authService->needsRehash($user['password_hash'])) {
            $newHash = $this->authService->hashPassword($password);
            $this->userRepository->updatePassword($user['id'], $newHash);
        }

        $token = $this->authService->createToken($user['id']);
        $profile = $this->userRepository->findById($user['id']);

        Response::success([
            'token' => $token,
            'user' => $profile,
        ], 'Login successful');
    }

    public function logout(): void {
        $headers = getallheaders();
        $authHeader = $headers['Authorization'] ?? $headers['authorization'] ?? '';
        $input = json_decode(file_get_contents('php://input'), true) ?: $_POST;

        $fcmToken = !empty($input['fcm_token']) ? trim((string)$input['fcm_token']) : null;
        $deviceName = !empty($input['device_name']) ? trim((string)$input['device_name']) : null;

        if (preg_match('/Bearer\s+(\S+)/i', $authHeader, $matches)) {
            $bearerToken = $matches[1];
            $authenticatedUser = $this->authService->authenticateToken($bearerToken);
            if ($authenticatedUser && ($fcmToken !== null || $deviceName !== null)) {
                try {
                    $this->deviceTokenRepository->deactivateDeviceToken(
                        (string)$authenticatedUser['id'],
                        $fcmToken,
                        $deviceName
                    );
                } catch (\Throwable $e) {
                    error_log("[AuthController] Failed to deactivate device FCM token on logout: " . $e->getMessage());
                }
            }
            $this->authService->revokeToken($bearerToken);
        }

        Response::success(null, 'Logged out successfully');
    }

    public function me(): void {
        $currentUser = AuthMiddleware::authenticate(true);
        $fullUser = $this->userRepository->findById($currentUser['id']);
        Response::success($fullUser);
    }

    public function updateProfile(): void {
        $currentUser = AuthMiddleware::authenticate(true);
        $input = json_decode(file_get_contents('php://input'), true) ?: $_POST;

        if (isset($input['phone'])) {
            $phone = trim((string)$input['phone']);
            if (!preg_match('/^\d{10}$/', $phone)) {
                Response::error('Phone number must be exactly 10 digits.', 422, [
                    'phone' => ['Phone number must be exactly 10 digits.']
                ]);
            }
            $existing = $this->userRepository->findByPhone($phone);
            if ($existing && $existing['id'] !== $currentUser['id']) {
                Response::error('An account with this phone number already exists.', 409);
            }
        }

        $this->userRepository->updateProfile($currentUser['id'], $input);
        $updated = $this->userRepository->findById($currentUser['id']);

        Response::success($updated, 'Profile updated successfully');
    }

    public function uploadPhoto(): void {
        $currentUser = AuthMiddleware::authenticate(true);

        if (empty($_FILES['photo']) || !isset($_FILES['photo']['error'])) {
            Response::error('No photo file uploaded.', 400);
        }

        $file = $_FILES['photo'];
        if ($file['error'] !== UPLOAD_ERR_OK) {
            Response::error('File upload failed with error code: ' . $file['error'], 400);
        }

        $maxBytes = 5 * 1024 * 1024; // 5 MB
        if ($file['size'] > $maxBytes) {
            Response::error('File size exceeds the 5 MB limit.', 422);
        }

        $finfo = new \finfo(FILEINFO_MIME_TYPE);
        $mime = $finfo->file($file['tmp_name']);

        $allowedMimes = [
            'image/jpeg' => 'jpg',
            'image/png'  => 'png',
            'image/webp' => 'webp',
        ];

        if (!isset($allowedMimes[$mime])) {
            Response::error('Invalid file type. Supported formats: JPEG, PNG, WebP.', 422);
        }

        $imageInfo = @getimagesize($file['tmp_name']);
        if ($imageInfo === false) {
            Response::error('Invalid or corrupt image file.', 422);
        }

        $extension = $allowedMimes[$mime];
        $safeName = 'avatar_' . bin2hex(random_bytes(16)) . '.' . $extension;

        $targetDir = realpath(__DIR__ . '/../public/uploads/avatars');
        if (!$targetDir) {
            $targetDir = __DIR__ . '/../public/uploads/avatars';
            if (!is_dir($targetDir)) {
                mkdir($targetDir, 0755, true);
            }
        }

        $targetPath = $targetDir . DIRECTORY_SEPARATOR . $safeName;

        if (!move_uploaded_file($file['tmp_name'], $targetPath)) {
            Response::error('Failed to save uploaded image.', 500);
        }

        $avatarUrl = 'uploads/avatars/' . $safeName;
        $this->userRepository->updateProfile($currentUser['id'], ['avatar_url' => $avatarUrl]);
        $updated = $this->userRepository->findById($currentUser['id']);

        Response::success($updated, 'Profile photo uploaded successfully');
    }

    public function getUserProfile(string $id): void {
        $currentUser = AuthMiddleware::authenticate(true);
        $isSelf = ($currentUser['id'] === $id);
        $user = $isSelf
            ? $this->userRepository->findById($id)
            : $this->userRepository->findPublicById($id);
        if (!$user) {
            Response::notFound("User '{$id}' not found.");
            return;
        }
        Response::success($user);
    }

    public function streamAvatar(string $id): void {
        $user = $this->userRepository->findById($id);
        if (!$user || empty($user['avatar_url'])) {
            http_response_code(404);
            header('Content-Type: application/json');
            echo json_encode(['status' => 'error', 'message' => 'Avatar not found']);
            return;
        }

        $avatarPath = $user['avatar_url'];
        $cleanPath = ltrim($avatarPath, '/');
        $fullPath = realpath(__DIR__ . '/../public/' . $cleanPath);
        if (!$fullPath || !file_exists($fullPath)) {
            // Also check directly without public prefix
            $altPath = realpath(__DIR__ . '/../' . $cleanPath);
            if ($altPath && file_exists($altPath)) {
                $fullPath = $altPath;
            } else {
                http_response_code(404);
                header('Content-Type: application/json');
                echo json_encode(['status' => 'error', 'message' => 'Avatar file not found on disk']);
                return;
            }
        }

        $finfo = new \finfo(FILEINFO_MIME_TYPE);
        $mime = $finfo->file($fullPath) ?: 'image/jpeg';

        header('Content-Type: ' . $mime);
        header('Content-Length: ' . filesize($fullPath));
        header('Cache-Control: public, max-age=86400');
        readfile($fullPath);
        exit;
    }

    /**
     * Initiates the password-reset flow by generating a secure, time-limited OTP.
     * Prevents account enumeration by returning a generic success response regardless
     * of whether the identifier exists in the database.
     */
    public function forgotPassword(): void {
        $input = json_decode(file_get_contents('php://input'), true) ?: $_POST;

        $identifier = trim((string)($input['email_or_phone'] ?? $input['email'] ?? $input['phone'] ?? ''));
        if ($identifier === '') {
            Response::error('Please enter your registered email address or phone number.', 422, [
                'email_or_phone' => ['Identifier is required.']
            ]);
        }

        $isEmail = str_contains($identifier, '@');
        $user = $isEmail
            ? $this->userRepository->findByEmail(strtolower($identifier))
            : $this->userRepository->findByPhone($identifier);

        // Security requirement: Never reveal whether an unverified account exists through error messages
        $genericMessage = 'If your account is registered, a 6-digit verification code has been dispatched.';

        if (!$user) {
            // Return identical generic success response without leaking user existence
            Response::success([
                'identifier' => $identifier,
                'expires_in_minutes' => 10,
            ], $genericMessage);
            return;
        }

        // Generate cryptographic 6-digit OTP
        $otp = sprintf('%06d', random_int(100000, 999999));
        $otpHash = password_hash($otp, PASSWORD_DEFAULT);
        $resetId = 'rst_req_' . bin2hex(random_bytes(16));
        $expiresAt = date('Y-m-d H:i:s', time() + 600); // 10 minutes

        $pdo = Database::getConnection();

        // Invalidate older pending resets for this identifier
        $invalidateStmt = $pdo->prepare(
            "UPDATE password_resets SET is_used = 1 WHERE identifier = :ident AND is_used = 0"
        );
        $invalidateStmt->execute([':ident' => $identifier]);

        // Insert new reset record
        $insertStmt = $pdo->prepare(
            "INSERT INTO password_resets (id, user_id, identifier, otp_hash, expires_at, attempts, max_attempts, is_verified, is_used)
             VALUES (:id, :user_id, :identifier, :otp_hash, :expires_at, 0, 5, 0, 0)"
        );
        $insertStmt->execute([
            ':id' => $resetId,
            ':user_id' => $user['id'],
            ':identifier' => $identifier,
            ':otp_hash' => $otpHash,
            ':expires_at' => $expiresAt,
        ]);

        $appConfig = require __DIR__ . '/../config/app.php';
        $isDev = in_array($appConfig['env'] ?? 'production', ['development', 'local', 'testing'], true);

        if ($isDev) {
            error_log("[NeighborHero Password Reset] OTP generated for user {$user['id']} ($identifier), expires at $expiresAt");
        }

        $payload = [
            'identifier' => $identifier,
            'expires_in_minutes' => 10,
        ];

        // Normal password-reset API responses never include debug_otp.
        // Only expose debug_otp when explicitly enabled in local development via env + header.
        $headers = function_exists('getallheaders') ? getallheaders() : [];
        $devOtpHeader = $headers['X-NeighborHero-Dev-Otp'] ?? $headers['x-neighborhero-dev-otp'] ?? '';
        if (!empty($appConfig['allow_dev_otp']) && $devOtpHeader === '1') {
            $payload['debug_otp'] = $otp;
        }

        Response::success($payload, $genericMessage);
    }

    /**
     * Verifies the 6-digit OTP entered by the user.
     * Enforces expiration (10 min) and maximum attempt limits (5) to mitigate brute-forcing.
     * On success, issues a secure one-time reset token.
     */
    public function verifyOtp(): void {
        $input = json_decode(file_get_contents('php://input'), true) ?: $_POST;

        $identifier = trim((string)($input['email_or_phone'] ?? $input['email'] ?? $input['phone'] ?? ''));
        $otp = trim((string)($input['otp'] ?? ''));

        if ($identifier === '') {
            Response::error('Identifier (email or phone) is required.', 422);
        }
        if ($otp === '' || !preg_match('/^\d{6}$/', $otp)) {
            Response::error('Please enter a valid 6-digit verification code.', 422);
        }

        $pdo = Database::getConnection();
        $stmt = $pdo->prepare(
            "SELECT * FROM password_resets 
             WHERE identifier = :ident AND is_used = 0 AND is_verified = 0 
             ORDER BY created_at DESC LIMIT 1"
        );
        $stmt->execute([':ident' => $identifier]);
        $record = $stmt->fetch();

        if (!$record) {
            Response::error('No active password reset request found. Please request a new verification code.', 400);
        }

        // Check expiration
        if (strtotime($record['expires_at']) < time()) {
            Response::error('This verification code has expired. Please request a new code.', 400);
        }

        // Check attempt limits
        if ((int)$record['attempts'] >= (int)$record['max_attempts']) {
            Response::error('Maximum verification attempts exceeded. For security, this code is invalidated. Please request a new code.', 429);
        }

        // Verify OTP against password_hash
        if (!password_verify($otp, $record['otp_hash'])) {
            $newAttempts = (int)$record['attempts'] + 1;
            $updateAttempts = $pdo->prepare("UPDATE password_resets SET attempts = :attempts WHERE id = :id");
            $updateAttempts->execute([':attempts' => $newAttempts, ':id' => $record['id']]);

            $remaining = max(0, (int)$record['max_attempts'] - $newAttempts);
            if ($remaining === 0) {
                Response::error('Invalid code. Maximum attempts reached. Please request a new code.', 429);
            }
            Response::error("Invalid verification code. You have {$remaining} attempt(s) remaining.", 422);
        }

        // OTP is correct -> Generate secure one-time reset token valid for 15 minutes
        $resetToken = 'rst_' . bin2hex(random_bytes(32));
        $tokenExpiresAt = date('Y-m-d H:i:s', time() + 900); // 15 minutes to set new password

        $updateStmt = $pdo->prepare(
            "UPDATE password_resets 
             SET is_verified = 1, reset_token = :token, expires_at = :expires_at 
             WHERE id = :id"
        );
        $updateStmt->execute([
            ':token' => $resetToken,
            ':expires_at' => $tokenExpiresAt,
            ':id' => $record['id'],
        ]);

        Response::success([
            'reset_token' => $resetToken,
            'message' => 'Verification successful. You may now create a new password.',
        ], 'Verification code confirmed');
    }

    /**
     * Resets the user's password using the verified one-time reset token.
     * Enforces length >= 6, password matching, password_hash(), and revokes all active session tokens.
     */
    public function resetPassword(): void {
        $input = json_decode(file_get_contents('php://input'), true) ?: $_POST;

        $resetToken = trim((string)($input['reset_token'] ?? ''));
        $newPassword = (string)($input['new_password'] ?? $input['password'] ?? '');
        $confirmPassword = (string)($input['confirm_password'] ?? $input['password_confirmation'] ?? '');

        if ($resetToken === '') {
            Response::error('Reset token is required.', 422);
        }
        if (strlen($newPassword) < 6) {
            Response::error('New password must be at least 6 characters.', 422);
        }
        if ($newPassword !== $confirmPassword) {
            Response::error('New password and confirmation do not match.', 422);
        }

        $pdo = Database::getConnection();
        $stmt = $pdo->prepare(
            "SELECT * FROM password_resets 
             WHERE reset_token = :token AND is_verified = 1 AND is_used = 0 
             LIMIT 1"
        );
        $stmt->execute([':token' => $resetToken]);
        $record = $stmt->fetch();

        if (!$record) {
            Response::error('Invalid or already used reset session. Please restart the password reset process.', 400);
        }

        if (strtotime($record['expires_at']) < time()) {
            Response::error('Password reset session has expired. Please request a new verification code.', 400);
        }

        // Hash new password using PHP password_hash()
        $newHash = $this->authService->hashPassword($newPassword);

        // Update password in users table
        $this->userRepository->updatePassword($record['user_id'], $newHash);

        // Invalidate the reset token
        $pdo->prepare("UPDATE password_resets SET is_used = 1 WHERE id = :id")->execute([':id' => $record['id']]);

        // Security requirement: Revoke all existing session tokens so stolen tokens cannot persist
        $this->authService->revokeAllUserTokens($record['user_id']);

        Response::success(null, 'Your password has been reset successfully. Please log in with your new password.');
    }

    /**
     * Updates an authenticated user's password from Settings.
     * Validates current password with password_verify(), ensures new password is not reused,
     * updates hash, and rotates/refreshes the session token.
     */
    public function changePassword(): void {
        $currentUser = AuthMiddleware::authenticate(true);
        $input = json_decode(file_get_contents('php://input'), true) ?: $_POST;

        $currentPassword = (string)($input['current_password'] ?? '');
        $newPassword = (string)($input['new_password'] ?? '');
        $confirmPassword = (string)($input['confirm_password'] ?? '');

        if ($currentPassword === '') {
            Response::error('Please enter your current password.', 422);
        }
        if (strlen($newPassword) < 6) {
            Response::error('New password must be at least 6 characters.', 422);
        }
        if ($newPassword !== $confirmPassword) {
            Response::error('New password and confirmation do not match.', 422);
        }

        // Fetch fresh user record including password_hash
        $pdo = Database::getConnection();
        $stmt = $pdo->prepare("SELECT password_hash FROM users WHERE id = :id LIMIT 1");
        $stmt->execute([':id' => $currentUser['id']]);
        $currentHash = $stmt->fetchColumn();

        if (!$currentHash) {
            Response::error('User account not found.', 404);
        }

        // Verify current password against current hash
        if (!$this->authService->verifyPassword($currentPassword, (string)$currentHash)) {
            Response::error('Current password is incorrect. Please verify your current password.', 401);
        }

        // Prevent reusing current password
        if ($this->authService->verifyPassword($newPassword, (string)$currentHash)) {
            Response::error('New password cannot be the same as your current password.', 422);
        }

        // Hash new password using password_hash()
        $newHash = $this->authService->hashPassword($newPassword);
        $this->userRepository->updatePassword($currentUser['id'], $newHash);

        // Rotate token: create fresh token for the user
        $newToken = $this->authService->createToken($currentUser['id']);

        Response::success([
            'token' => $newToken,
            'message' => 'Password updated successfully.',
        ], 'Password updated successfully.');
    }
}


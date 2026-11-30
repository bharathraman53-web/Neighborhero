<?php
declare(strict_types=1);

namespace NeighborHero\Controllers;

use NeighborHero\Middleware\AuthMiddleware;
use NeighborHero\Repositories\DeviceTokenRepository;
use NeighborHero\Services\Database;
use NeighborHero\Services\Response;
use NeighborHero\Validators\Validator;

class DeviceTokenController {
    private DeviceTokenRepository $tokenRepository;

    public function __construct() {
        $pdo = Database::getConnection();
        $this->tokenRepository = new DeviceTokenRepository($pdo);
    }

    public function store(): void {
        $user = AuthMiddleware::authenticate(true);
        $input = json_decode(file_get_contents('php://input'), true) ?: $_POST;

        $validator = Validator::make($input)
            ->required('fcm_token');

        if (!$validator->passes()) {
            Response::error($validator->firstError() ?: 'Invalid input data', 422, $validator->errors());
        }

        $fcmToken = trim((string)$input['fcm_token']);
        $deviceType = !empty($input['device_type']) ? trim((string)$input['device_type']) : 'android';
        $deviceName = !empty($input['device_name']) ? trim((string)$input['device_name']) : null;

        $success = $this->tokenRepository->upsertToken($user['id'], $fcmToken, $deviceType, $deviceName);

        if (!$success) {
            Response::error('Failed to register device token', 500);
        }

        Response::success([
            'user_id' => $user['id'],
            'token_masked' => DeviceTokenRepository::maskToken($fcmToken),
            'device_type' => $deviceType,
            'registered' => true,
        ], 'Device token registered successfully');
    }

    public function deactivate(): void {
        $user = AuthMiddleware::authenticate(true);
        $input = json_decode(file_get_contents('php://input'), true) ?: $_POST;

        $fcmToken = !empty($input['fcm_token']) ? trim((string)$input['fcm_token']) : null;
        $deviceName = !empty($input['device_name']) ? trim((string)$input['device_name']) : null;

        if ($fcmToken === null && $deviceName === null) {
            Response::error('fcm_token or device_name is required to deactivate device notifications', 422);
        }

        $deactivated = $this->tokenRepository->deactivateDeviceToken($user['id'], $fcmToken, $deviceName);

        Response::success([
            'user_id' => $user['id'],
            'deactivated' => $deactivated,
        ], 'Device token deactivated for current device');
    }
}

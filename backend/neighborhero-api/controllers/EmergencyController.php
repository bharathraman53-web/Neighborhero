<?php
declare(strict_types=1);

namespace NeighborHero\Controllers;

use NeighborHero\Middleware\AuthMiddleware;
use NeighborHero\Repositories\DeviceTokenRepository;
use NeighborHero\Repositories\EmergencyRepository;
use NeighborHero\Repositories\NotificationRepository;
use NeighborHero\Services\Database;
use NeighborHero\Services\FcmService;
use NeighborHero\Services\Response;
use NeighborHero\Validators\Validator;

class EmergencyController {
    private EmergencyRepository $emergencyRepo;
    private DeviceTokenRepository $tokenRepo;
    private NotificationRepository $notifRepo;
    private FcmService $fcmService;

    public function __construct() {
        $pdo = Database::getConnection();
        $this->emergencyRepo = new EmergencyRepository($pdo);
        $this->tokenRepo = new DeviceTokenRepository($pdo);
        $this->notifRepo = new NotificationRepository($pdo);
        $this->fcmService = new FcmService();
    }

    /**
     * POST /api/sos
     * Activate a new SOS Emergency.
     */
    public function store(): void {
        $user = AuthMiddleware::authenticate(true);
        $input = json_decode(file_get_contents('php://input'), true) ?: $_POST;

        $validator = Validator::make($input)
            ->required('description')
            ->minLength('description', 3)
            ->required('latitude')
            ->required('longitude');

        if (!$validator->passes()) {
            Response::error($validator->firstError() ?: 'Validation failed', 422, $validator->errors());
        }

        $lat = (float)$input['latitude'];
        $lng = (float)$input['longitude'];
        $description = trim((string)$input['description']);
        $address = !empty($input['address']) ? trim((string)$input['address']) : 'Current GPS Location';

        // 1. Duplicate alert prevention: block while requester already has any non-terminal SOS in progress
        if ($this->emergencyRepo->hasActiveNonTerminalEmergency($user['id'])) {
            Response::error('You already have an active SOS emergency alert in progress.', 409);
        }

        // 2. Create SOS record
        $emergency = $this->emergencyRepo->createEmergency(
            $user['id'],
            $description,
            $lat,
            $lng,
            $address
        );

        // 3. Find nearby verified helpers within 5.0 km
        $nearbyHelpers = $this->emergencyRepo->findNearbyVerifiedHelpers($lat, $lng, $user['id'], 5.0);
        $helperIds = array_column($nearbyHelpers, 'id');

        // 4. Send FCM Push Notification & In-App Notifications
        if (!empty($helperIds)) {
            // Gather only active valid FCM tokens per helper
            $tokens = $this->tokenRepo->getTokensForUsers($helperIds);

            $requesterName = $user['full_name'] ?? 'A neighbor';
            $title = "SOS Emergency Nearby!";
            $body = "Someone nearby urgently needs assistance. Open NeighborHero to view the alert.";

            $pushData = [
                'sos_id' => (string)$emergency['id'],
                'emergency_id' => (string)$emergency['id'],
                'type' => 'SOS_EMERGENCY',
                'latitude' => (string)$lat,
                'longitude' => (string)$lng,
                'requester_name' => $requesterName,
                'description' => $description,
            ];

            // Send push via FcmService (handles mock mode gracefully if unconfigured)
            try {
                $this->fcmService->sendPushNotification($tokens, $title, $body, $pushData);
            } catch (\Throwable $e) {
                error_log("Failed sending FCM push for SOS: " . $e->getMessage());
            }

            // Create in-app notifications for nearby helpers
            foreach ($helperIds as $hId) {
                try {
                    $this->notifRepo->create([
                        'user_id' => (string)$hId,
                        'title' => $title,
                        'message' => "Emergency alert from {$requesterName}: {$description}",
                        'type' => 'SOS_EMERGENCY',
                        'related_request_id' => $emergency['id'],
                    ]);
                } catch (\Throwable $e) {
                    error_log("Failed creating in-app notification for helper {$hId}: " . $e->getMessage());
                }
            }

            $this->emergencyRepo->updateNotifiedCount($emergency['id'], count($nearbyHelpers));
            $emergency['notified_helpers_count'] = count($nearbyHelpers);
        }

        Response::success(
            $emergency,
            'SOS Emergency alert dispatched to nearby verified helpers.',
            201
        );
    }

    /**
     * GET /api/sos/active
     * List active and responding emergencies.
     */
    public function active(): void {
        AuthMiddleware::authenticate(true);
        $lat = isset($_GET['lat']) ? (float)$_GET['lat'] : null;
        $lng = isset($_GET['lng']) ? (float)$_GET['lng'] : null;
        $radius = isset($_GET['radius']) ? (float)$_GET['radius'] : 20.0;

        $emergencies = $this->emergencyRepo->getActiveEmergencies($lat, $lng, $radius);
        Response::success($emergencies);
    }

    /**
     * GET /api/sos/my-active
     * Get the authenticated user's currently active or pending-confirmation SOS (as requester or assigned helper).
     */
    public function myActive(): void {
        $user = AuthMiddleware::authenticate(true);
        $emergency = $this->emergencyRepo->getMyActiveEmergency($user['id']);
        Response::success($emergency);
    }

    /**
     * GET /api/sos/{id}
     * Get details of a specific emergency.
     */
    public function show(string $id): void {
        $user = AuthMiddleware::authenticate(true);
        $this->emergencyRepo->expireStaleActiveEmergencies();
        $emergency = $this->emergencyRepo->findById($id);

        if (!$emergency) {
            Response::notFound("Emergency alert '{$id}' not found.");
        }

        $isParticipant = ($emergency['requester_id'] === $user['id']) ||
            (($emergency['responding_helper_id'] ?? '') === $user['id']);

        // Protect personal info if non-participant fetches a claimed/closed SOS
        if (!$isParticipant && $emergency['status'] !== 'ACTIVE') {
            $emergency['requester_phone'] = '';
            $emergency['responding_helper_phone'] = null;
            $emergency['problem_reason'] = null;
        }

        Response::success($emergency);
    }

    /**
     * POST /api/sos/{id}/respond
     * Helper responds to an emergency (concurrency protected single-responder).
     */
    public function respond(string $id): void {
        $user = AuthMiddleware::authenticate(true);
        $result = $this->emergencyRepo->respondToEmergency($id, $user['id']);

        if (!$result['success']) {
            Response::error(
                $result['message'],
                $result['code'] ?? 400,
                ['status' => $result['code'] === 409 ? 'ALREADY_CLAIMED' : 'FAILED']
            );
        }

        $emergency = $result['emergency'];

        // Notify requester that helper is responding
        try {
            $reqId = $emergency['requester_id'];
            $reqTokens = $this->tokenRepo->getTokensForUser($reqId);
            $helperName = $user['full_name'] ?? 'A verified helper';

            $title = "A Helper is Responding!";
            $body = "{$helperName} is responding to your SOS alert.";

            $this->fcmService->sendPushNotification(
                $reqTokens,
                $title,
                $body,
                [
                    'sos_id' => $id,
                    'emergency_id' => $id,
                    'type' => 'SOS_RESPONDING',
                    'helper_name' => $helperName,
                    'helper_id' => $user['id'],
                ]
            );

            $this->notifRepo->create([
                'user_id' => $reqId,
                'title' => $title,
                'message' => "{$helperName} has accepted your emergency alert and is responding.",
                'type' => 'SOS_RESPONDING',
                'related_request_id' => $id,
            ]);
        } catch (\Throwable $e) {
            error_log("Failed to notify requester of response: " . $e->getMessage());
        }

        Response::success($emergency, 'You are now responding to this emergency.');
    }

    /**
     * POST /api/sos/{id}/on-the-way
     */
    public function onTheWay(string $id): void {
        $user = AuthMiddleware::authenticate(true);
        $result = $this->emergencyRepo->markOnTheWay($id, $user['id']);

        if (!$result['success']) {
            Response::error($result['message'], $result['code'] ?? 400);
        }

        $emergency = $result['emergency'];
        $helperName = $user['full_name'] ?? 'Your helper';

        try {
            $reqId = $emergency['requester_id'];
            $reqTokens = $this->tokenRepo->getTokensForUser($reqId);
            $this->fcmService->sendOnTheWayAlert($reqTokens, $emergency, $helperName);
            $this->notifRepo->create([
                'user_id' => $reqId,
                'title' => 'Your helper is on the way!',
                'message' => "{$helperName} is travelling to your location now.",
                'type' => 'SOS_RESPONDING',
                'related_request_id' => $id,
            ]);
        } catch (\Throwable $e) {
            error_log("Failed sending ON_THE_WAY push: " . $e->getMessage());
        }

        Response::success($emergency, 'Status updated to On The Way.');
    }

    /**
     * POST /api/sos/{id}/arrived
     */
    public function arrived(string $id): void {
        $user = AuthMiddleware::authenticate(true);
        $result = $this->emergencyRepo->markArrived($id, $user['id']);

        if (!$result['success']) {
            Response::error($result['message'], $result['code'] ?? 400);
        }

        $emergency = $result['emergency'];
        $helperName = $user['full_name'] ?? 'Your helper';

        try {
            $reqId = $emergency['requester_id'];
            $reqTokens = $this->tokenRepo->getTokensForUser($reqId);
            $this->fcmService->sendArrivedAlert($reqTokens, $emergency, $helperName);
            $this->notifRepo->create([
                'user_id' => $reqId,
                'title' => 'Your helper has arrived!',
                'message' => "{$helperName} has arrived at your emergency location.",
                'type' => 'SOS_RESPONDING',
                'related_request_id' => $id,
            ]);
        } catch (\Throwable $e) {
            error_log("Failed sending ARRIVED push: " . $e->getMessage());
        }

        Response::success($emergency, 'Status updated to Arrived.');
    }

    /**
     * POST /api/sos/{id}/complete
     * Assigned helper marks help as completed; transitions to HELP_COMPLETED_PENDING_CONFIRMATION.
     */
    public function complete(string $id): void {
        $user = AuthMiddleware::authenticate(true);
        $result = $this->emergencyRepo->markHelperCompleted($id, $user['id']);

        if (!$result['success']) {
            Response::error($result['message'], $result['code'] ?? 400);
        }

        $emergency = $result['emergency'];
        $helperName = $user['full_name'] ?? 'Your helper';

        try {
            $reqId = $emergency['requester_id'];
            $reqTokens = $this->tokenRepo->getTokensForUser($reqId);
            $this->fcmService->sendCompletionPendingAlert($reqTokens, $emergency, $helperName);
            $this->notifRepo->create([
                'user_id' => $reqId,
                'title' => 'Did the helper successfully help you?',
                'message' => "{$helperName} marked your SOS help as completed. Open to confirm or report an issue.",
                'type' => 'SOS_RESPONDING',
                'related_request_id' => $id,
            ]);
        } catch (\Throwable $e) {
            error_log("Failed sending COMPLETION_PENDING push: " . $e->getMessage());
        }

        Response::success($emergency, 'Marked as completed. Waiting for requester confirmation.');
    }

    /**
     * POST /api/sos/{id}/confirm-completion
     * Requester confirms help was received -> COMPLETED.
     */
    public function confirmCompletion(string $id): void {
        $user = AuthMiddleware::authenticate(true);
        $result = $this->emergencyRepo->confirmCompletion($id, $user['id']);

        if (!$result['success']) {
            Response::error($result['message'], $result['code'] ?? 400);
        }

        $emergency = $result['emergency'];
        $requesterName = $user['full_name'] ?? 'The requester';

        if (!empty($emergency['responding_helper_id'])) {
            try {
                $helperId = $emergency['responding_helper_id'];
                $helperTokens = $this->tokenRepo->getTokensForUser($helperId);
                $this->fcmService->sendSosCompletedAlert($helperTokens, $emergency, $requesterName);
                $this->notifRepo->create([
                    'user_id' => $helperId,
                    'title' => 'SOS Help Confirmed!',
                    'message' => "{$requesterName} confirmed that your emergency assistance was received.",
                    'type' => 'SOS_RESPONDING',
                    'related_request_id' => $id,
                ]);
            } catch (\Throwable $e) {
                error_log("Failed sending SOS_COMPLETED push: " . $e->getMessage());
            }
        }

        Response::success($emergency, 'Help completion confirmed. Thank you!');
    }

    /**
     * POST /api/sos/{id}/report-problem
     * Requester reports a problem -> REPORTED.
     */
    public function reportProblem(string $id): void {
        $user = AuthMiddleware::authenticate(true);
        $input = json_decode(file_get_contents('php://input'), true) ?: $_POST;
        $reason = trim((string)($input['reason'] ?? ($input['problem'] ?? '')));

        $result = $this->emergencyRepo->reportProblem($id, $user['id'], $reason);

        if (!$result['success']) {
            Response::error($result['message'], $result['code'] ?? 400);
        }

        $emergency = $result['emergency'];

        if (!empty($emergency['responding_helper_id'])) {
            try {
                $helperId = $emergency['responding_helper_id'];
                $helperTokens = $this->tokenRepo->getTokensForUser($helperId);
                $this->fcmService->sendSosProblemReportedAlert($helperTokens, $emergency, $reason);
                $this->notifRepo->create([
                    'user_id' => $helperId,
                    'title' => 'SOS Issue Reported',
                    'message' => "The requester reported a problem with the SOS assistance: {$reason}",
                    'type' => 'SOS_RESPONDING',
                    'related_request_id' => $id,
                ]);
            } catch (\Throwable $e) {
                error_log("Failed sending SOS_REPORTED push: " . $e->getMessage());
            }
        }

        Response::success($emergency, 'Your issue report has been saved for follow-up.');
    }

    /**
     * POST /api/sos/{id}/resolve
     * Mark emergency as resolved (requester or responding helper - legacy compatibility).
     */
    public function resolve(string $id): void {
        $user = AuthMiddleware::authenticate(true);
        $result = $this->emergencyRepo->resolveEmergency($id, $user['id']);

        if (!$result['success']) {
            Response::error($result['message'], $result['code'] ?? 400);
        }

        Response::success($result['emergency'], 'Emergency resolved successfully.');
    }

    /**
     * POST /api/sos/{id}/cancel
     * Cancel active emergency (requester only).
     */
    public function cancel(string $id): void {
        $user = AuthMiddleware::authenticate(true);
        $result = $this->emergencyRepo->cancelEmergency($id, $user['id']);

        if (!$result['success']) {
            Response::error($result['message'], $result['code'] ?? 400);
        }

        $emergency = $result['emergency'];
        if (!empty($emergency['responding_helper_id'])) {
            try {
                $helperId = $emergency['responding_helper_id'];
                $helperTokens = $this->tokenRepo->getTokensForUser($helperId);
                $this->fcmService->sendSosCancelledAlert($helperTokens, $emergency);
                $this->notifRepo->create([
                    'user_id' => $helperId,
                    'title' => 'SOS Alert Cancelled',
                    'message' => 'The requester has cancelled the SOS emergency alert.',
                    'type' => 'SOS_RESPONDING',
                    'related_request_id' => $id,
                ]);
            } catch (\Throwable $e) {
                error_log("Failed sending SOS_CANCELLED push: " . $e->getMessage());
            }
        }

        Response::success($result['emergency'], 'Emergency cancelled successfully.');
    }

    /**
     * POST /api/sos/{id}/location
     * Assigned helper shares live coordinates.
     */
    public function updateLocation(string $id): void {
        $user = AuthMiddleware::authenticate(true);
        $input = json_decode(file_get_contents('php://input'), true) ?: $_POST;

        $validator = Validator::make($input)
            ->required('latitude')
            ->required('longitude');
        if (!$validator->passes()) {
            Response::error($validator->firstError() ?: 'Latitude and longitude are required', 422, $validator->errors());
        }

        $lat = (float)$input['latitude'];
        $lng = (float)$input['longitude'];
        $heading = isset($input['heading']) ? (float)$input['heading'] : null;
        $accuracy = isset($input['accuracy']) ? (float)$input['accuracy'] : null;
        $speed = isset($input['speed']) ? (float)$input['speed'] : null;

        $result = $this->emergencyRepo->updateLiveLocation($id, $user['id'], $lat, $lng, $heading, $accuracy, $speed);
        if (!$result['success']) {
            Response::error($result['message'], $result['code'] ?? 400);
        }

        Response::success($result['data']);
    }

    /**
     * GET /api/sos/{id}/location
     * Requester or assigned helper polls latest coordinates & distance/ETA.
     */
    public function getLocation(string $id): void {
        $user = AuthMiddleware::authenticate(true);
        $result = $this->emergencyRepo->getLiveLocation($id, $user['id']);
        if (!$result['success']) {
            Response::error($result['message'], $result['code'] ?? 400);
        }

        Response::success($result['data']);
    }

    /**
     * POST /api/sos/{id}/stop-location
     */
    public function stopLocation(string $id): void {
        $user = AuthMiddleware::authenticate(true);
        $result = $this->emergencyRepo->stopLiveLocation($id, $user['id']);
        if (!$result['success']) {
            Response::error($result['message'], $result['code'] ?? 400);
        }

        Response::success(null, $result['message']);
    }
}

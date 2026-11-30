<?php
declare(strict_types=1);

namespace NeighborHero\Services;

class FcmService {
    private string $projectId;
    private int $timeout;
    private bool $mockMode;
    private GoogleOAuthService $oauthService;

    public function __construct(?array $config = null, ?GoogleOAuthService $oauthService = null) {
        if ($config === null) {
            $configFile = __DIR__ . '/../config/fcm.php';
            $config = file_exists($configFile) ? require $configFile : [];
        }
        $this->projectId = (string)($config['project_id'] ?? 'neighborhero-b8889');
        $this->timeout = (int)($config['timeout_seconds'] ?? 5);
        $this->mockMode = (bool)($config['mock_mode_when_unconfigured'] ?? true);

        if ($oauthService !== null) {
            $this->oauthService = $oauthService;
        } else {
            $saPath = $config['service_account_path'] ?? null;
            $saJson = $config['service_account_json'] ?? null;
            $this->oauthService = new GoogleOAuthService($saPath, $saJson, $this->timeout);
        }
    }

    public function getProjectId(): string {
        return $this->projectId;
    }

    public function isHttpV1Configured(): bool {
        return $this->oauthService->isConfigured();
    }

    /**
     * Send push notification to a list of device FCM tokens via FCM HTTP v1 API.
     *
     * @param array<string> $deviceTokens
     * @param string $title
     * @param string $message
     * @param array<string, mixed> $data
     * @return array
     */
    public function sendPushNotification(array $deviceTokens, string $title, string $message, array $data = []): array {
        $deviceTokens = array_values(array_unique(array_filter($deviceTokens, fn($t) => is_string($t) && trim($t) !== '')));
        if (empty($deviceTokens)) {
            return [
                'success' => true,
                'sent_count' => 0,
                'failed_count' => 0,
                'mode' => 'http_v1',
                'message' => 'No device tokens provided.',
            ];
        }

        // Ensure all data payload values are strings (required by FCM HTTP v1)
        $stringData = [];
        foreach ($data as $k => $v) {
            $stringData[(string)$k] = is_scalar($v) ? (string)$v : json_encode($v);
        }
        // Always include both sos_id and emergency_id for reliable intent extraction
        if (!empty($stringData['emergency_id']) && empty($stringData['sos_id'])) {
            $stringData['sos_id'] = $stringData['emergency_id'];
        } elseif (!empty($stringData['sos_id']) && empty($stringData['emergency_id'])) {
            $stringData['emergency_id'] = $stringData['sos_id'];
        }
        $stringData['title'] = $title;
        $stringData['message'] = $message;
        $stringData['click_action'] = 'com.neighborhero.neighborhero.OPEN_SOS_DETAIL';
        $stringData['timestamp'] = (string)time();

        // If service account is not yet configured on disk, execute simulated delivery
        if (!$this->oauthService->isConfigured()) {
            if ($this->mockMode) {
                $maskedTokens = array_map(fn($t) => substr($t, 0, 8) . '...' . substr($t, -4), array_slice($deviceTokens, 0, 5));
                $logMsg = sprintf(
                    "[%s] [FCM HTTP v1 SIMULATED] Project '%s' sent '%s' to %d device(s): %s | Data: %s\n",
                    date('Y-m-d H:i:s'),
                    $this->projectId,
                    $title,
                    count($deviceTokens),
                    implode(', ', $maskedTokens),
                    json_encode($stringData)
                );
                error_log($logMsg);

                return [
                    'success' => true,
                    'sent_count' => count($deviceTokens),
                    'failed_count' => 0,
                    'mode' => 'simulated',
                    'project_id' => $this->projectId,
                    'message' => 'FCM HTTP v1 simulated successfully (Service account key pending download).',
                ];
            }

            return [
                'success' => false,
                'sent_count' => 0,
                'failed_count' => count($deviceTokens),
                'error' => 'FCM HTTP v1 requires Google Service Account private key credentials.',
            ];
        }

        // Live FCM HTTP v1 token retrieval
        $accessToken = $this->oauthService->getAccessToken();
        if ($accessToken === null) {
            error_log("[FcmService] Unable to obtain OAuth 2.0 access token for project {$this->projectId}.");
            return [
                'success' => false,
                'sent_count' => 0,
                'failed_count' => count($deviceTokens),
                'error' => 'Failed to obtain OAuth 2.0 access token from Google.',
            ];
        }

        $url = "https://fcm.googleapis.com/v1/projects/{$this->projectId}/messages:send";
        $headers = [
            'Authorization: Bearer ' . $accessToken,
            'Content-Type: application/json; UTF-8',
        ];

        $sentCount = 0;
        $failedCount = 0;
        $errors = [];

        // FCM HTTP v1 sends per token
        foreach ($deviceTokens as $token) {
            $v1Payload = [
                'message' => [
                    'token' => $token,
                    'notification' => [
                        'title' => $title,
                        'body' => $message,
                    ],
                    'data' => $stringData,
                    'android' => [
                        'priority' => 'HIGH',
                        'notification' => [
                            'channel_id' => 'sos_emergency_channel',
                            'notification_priority' => 'PRIORITY_MAX',
                            'sound' => 'default',
                            'click_action' => 'com.neighborhero.neighborhero.OPEN_SOS_DETAIL',
                        ],
                    ],
                ],
            ];

            $ch = curl_init($url);
            curl_setopt($ch, CURLOPT_POST, true);
            curl_setopt($ch, CURLOPT_HTTPHEADER, $headers);
            curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
            curl_setopt($ch, CURLOPT_POSTFIELDS, json_encode($v1Payload));
            curl_setopt($ch, CURLOPT_TIMEOUT, $this->timeout);

            $response = curl_exec($ch);
            $httpCode = curl_getinfo($ch, CURLINFO_HTTP_CODE);
            $curlError = curl_error($ch);
            curl_close($ch);

            if ($response === false) {
                $failedCount++;
                $errors[] = "cURL error for token: {$curlError}";
            } elseif ($httpCode === 200) {
                $sentCount++;
            } else {
                $failedCount++;
                $decoded = @json_decode($response, true) ?: [];
                $errMsg = $decoded['error']['message'] ?? "HTTP {$httpCode}";
                $status = $decoded['error']['status'] ?? 'ERROR';
                $errors[] = "FCM v1 rejected token ({$status}): {$errMsg}";
                error_log("[FcmService] Push error to device: {$status} - {$errMsg}");
            }
        }

        return [
            'success' => $sentCount > 0 || ($failedCount === 0 && count($deviceTokens) === 0),
            'http_code' => $sentCount > 0 ? 200 : ($failedCount > 0 ? 400 : 200),
            'sent_count' => $sentCount,
            'failed_count' => $failedCount,
            'mode' => 'http_v1',
            'project_id' => $this->projectId,
            'errors' => $errors,
        ];
    }

    /**
     * Send SOS alert to nearby helpers
     */
    public function sendSosAlert(array $deviceTokens, array $emergency, string $requesterName): array {
        $title = "SOS Emergency Nearby!";
        $message = "Someone nearby urgently needs assistance. Open NeighborHero to view the alert.";

        $data = [
            'type' => 'SOS_EMERGENCY',
            'emergency_id' => (string)$emergency['id'],
            'requester_name' => $requesterName,
            'latitude' => (string)$emergency['latitude'],
            'longitude' => (string)$emergency['longitude'],
            'address' => (string)($emergency['address'] ?? 'Nearby'),
            'description' => (string)($emergency['description'] ?? 'Urgent assistance requested'),
        ];

        return $this->sendPushNotification($deviceTokens, $title, $message, $data);
    }

    /**
     * Send notification to requester that helper is responding
     */
    public function sendHelperRespondingAlert(array $deviceTokens, array $emergency, string $helperName): array {
        $title = "A Helper is Responding!";
        $message = "{$helperName} is responding to your SOS alert.";

        $data = [
            'type' => 'SOS_RESPONDING',
            'emergency_id' => (string)$emergency['id'],
            'helper_name' => $helperName,
        ];

        return $this->sendPushNotification($deviceTokens, $title, $message, $data);
    }

    /**
     * Send notification that SOS is resolved
     */
    public function sendEmergencyResolvedAlert(array $deviceTokens, array $emergency): array {
        $title = "SOS Emergency Resolved";
        $message = "The emergency alert has been resolved.";

        $data = [
            'type' => 'SOS_RESOLVED',
            'sos_id' => (string)$emergency['id'],
            'emergency_id' => (string)$emergency['id'],
        ];

        return $this->sendPushNotification($deviceTokens, $title, $message, $data);
    }

    public function sendOnTheWayAlert(array $deviceTokens, array $emergency, string $helperName): array {
        $title = "Your helper is on the way!";
        $message = "{$helperName} is travelling to your location now. Tap to track live.";
        return $this->sendPushNotification($deviceTokens, $title, $message, [
            'type' => 'SOS_ON_THE_WAY',
            'sos_id' => (string)$emergency['id'],
            'emergency_id' => (string)$emergency['id'],
            'helper_name' => $helperName,
        ]);
    }

    public function sendArrivedAlert(array $deviceTokens, array $emergency, string $helperName): array {
        $title = "Your helper has arrived!";
        $message = "{$helperName} has arrived at your emergency location.";
        return $this->sendPushNotification($deviceTokens, $title, $message, [
            'type' => 'SOS_ARRIVED',
            'sos_id' => (string)$emergency['id'],
            'emergency_id' => (string)$emergency['id'],
            'helper_name' => $helperName,
        ]);
    }

    public function sendCompletionPendingAlert(array $deviceTokens, array $emergency, string $helperName): array {
        $title = "Did the helper successfully help you?";
        $message = "{$helperName} marked your SOS help as completed. Tap to confirm help received.";
        return $this->sendPushNotification($deviceTokens, $title, $message, [
            'type' => 'SOS_COMPLETION_PENDING',
            'sos_id' => (string)$emergency['id'],
            'emergency_id' => (string)$emergency['id'],
            'helper_name' => $helperName,
        ]);
    }

    public function sendSosCompletedAlert(array $deviceTokens, array $emergency, string $requesterName): array {
        $title = "SOS Help Confirmed!";
        $message = "{$requesterName} confirmed that your emergency assistance was received.";
        return $this->sendPushNotification($deviceTokens, $title, $message, [
            'type' => 'SOS_COMPLETED',
            'sos_id' => (string)$emergency['id'],
            'emergency_id' => (string)$emergency['id'],
            'requester_name' => $requesterName,
        ]);
    }

    public function sendSosProblemReportedAlert(array $deviceTokens, array $emergency, string $reason): array {
        $title = "SOS Issue Reported";
        $message = "The requester reported a problem with the SOS assistance: {$reason}";
        return $this->sendPushNotification($deviceTokens, $title, $message, [
            'type' => 'SOS_REPORTED',
            'sos_id' => (string)$emergency['id'],
            'emergency_id' => (string)$emergency['id'],
        ]);
    }

    public function sendSosCancelledAlert(array $deviceTokens, array $emergency): array {
        $title = "SOS Alert Cancelled";
        $message = "The requester has cancelled the SOS emergency alert.";
        return $this->sendPushNotification($deviceTokens, $title, $message, [
            'type' => 'SOS_CANCELLED',
            'sos_id' => (string)$emergency['id'],
            'emergency_id' => (string)$emergency['id'],
        ]);
    }

    public function sendSosExpiredAlert(array $deviceTokens, array $emergency): array {
        $title = "SOS Alert Expired";
        $message = "No helper accepted your SOS alert in time. Open NeighborHero if you still need urgent help.";
        return $this->sendPushNotification($deviceTokens, $title, $message, [
            'type' => 'SOS_EXPIRED',
            'sos_id' => (string)$emergency['id'],
            'emergency_id' => (string)$emergency['id'],
        ]);
    }
}

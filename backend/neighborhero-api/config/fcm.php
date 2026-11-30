<?php
declare(strict_types=1);

return [
    /*
    |--------------------------------------------------------------------------
    | Firebase Cloud Messaging (FCM) HTTP v1 Configuration
    |--------------------------------------------------------------------------
    | The HTTP v1 API uses OAuth 2.0 access tokens minted from a Google
    | Service Account private key (RS256 JWT).
    |
    | Project ID: neighborhero-b8889
    | Endpoint: https://fcm.googleapis.com/v1/projects/{project_id}/messages:send
    |
    | Credentials:
    | Set FCM_SERVICE_ACCOUNT_PATH to point to your downloaded JSON key, or
    | place the JSON file in backend/neighborhero-api/credentials/firebase_service_account.json
    */
    'project_id' => getenv('FCM_PROJECT_ID') ?: 'neighborhero-b8889',
    'service_account_path' => getenv('FCM_SERVICE_ACCOUNT_PATH') ?: __DIR__ . '/../credentials/firebase_service_account.json',
    'service_account_json' => getenv('FCM_SERVICE_ACCOUNT_JSON') ?: null,
    'timeout_seconds' => 5,
    'mock_mode_when_unconfigured' => true,
];

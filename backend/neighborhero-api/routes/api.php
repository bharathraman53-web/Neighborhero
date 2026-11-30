<?php
declare(strict_types=1);

use NeighborHero\Controllers\AuthController;
use NeighborHero\Controllers\ChatController;
use NeighborHero\Controllers\DeviceTokenController;
use NeighborHero\Controllers\EmergencyController;
use NeighborHero\Controllers\HealthController;
use NeighborHero\Controllers\HelperController;
use NeighborHero\Controllers\HelpRequestController;
use NeighborHero\Controllers\NotificationController;
use NeighborHero\Controllers\TaskController;
use NeighborHero\Routes\Router;

return function(Router $router): void {
    // Health & Status
    $router->get('/api/health', [HealthController::class, 'check']);
    $router->get('/', [HealthController::class, 'check']);

    // Authentication
    $router->post('/api/auth/register', [AuthController::class, 'register']);
    $router->post('/api/auth/login', [AuthController::class, 'login']);
    $router->post('/api/auth/logout', [AuthController::class, 'logout']);
    $router->get('/api/auth/me', [AuthController::class, 'me']);
    $router->put('/api/auth/profile', [AuthController::class, 'updateProfile']);
    $router->post('/api/auth/profile/photo', [AuthController::class, 'uploadPhoto']);
    $router->post('/api/auth/forgot-password', [AuthController::class, 'forgotPassword']);
    $router->post('/api/auth/verify-otp', [AuthController::class, 'verifyOtp']);
    $router->post('/api/auth/reset-password', [AuthController::class, 'resetPassword']);
    $router->post('/api/auth/change-password', [AuthController::class, 'changePassword']);
    $router->get('/api/users/{id}', [AuthController::class, 'getUserProfile']);
    $router->get('/api/users/{id}/avatar', [AuthController::class, 'streamAvatar']);

    // Help Requests
    $router->get('/api/requests', [HelpRequestController::class, 'index']);
    $router->get('/api/requests/my/posted', [HelpRequestController::class, 'myPosted']);
    $router->get('/api/requests/my/accepted', [HelpRequestController::class, 'myAccepted']);
    $router->get('/api/requests/{id}', [HelpRequestController::class, 'show']);
    $router->get('/api/requests/{id}/recommended-helpers', [HelperController::class, 'recommendationsForRequest']);
    $router->post('/api/requests', [HelpRequestController::class, 'store']);
    $router->post('/api/requests/{id}/target', [HelpRequestController::class, 'setTarget']);
    $router->post('/api/requests/{id}/cancel', [HelpRequestController::class, 'cancel']);

    // Helper Discovery, AI Matching & Leaderboard
    $router->get('/api/helpers/recommendations', [HelperController::class, 'recommendations']);
    $router->get('/api/helpers/leaderboard', [HelperController::class, 'leaderboard']);
    $router->get('/api/helpers', [HelperController::class, 'index']);
    $router->get('/api/helpers/{id}', [HelperController::class, 'show']);

    // Task Lifecycle
    $router->post('/api/tasks/{id}/assign', [TaskController::class, 'assign']);
    $router->post('/api/tasks/{id}/decline', [TaskController::class, 'decline']);
    $router->post('/api/tasks/{id}/confirm-start', [TaskController::class, 'confirmStart']);
    $router->post('/api/tasks/{id}/evidence/photo', [TaskController::class, 'uploadEvidencePhoto']);
    $router->get('/api/tasks/{id}/evidence', [TaskController::class, 'getEvidence']);
    $router->get('/api/tasks/{id}/evidence/photo', [TaskController::class, 'streamEvidencePhoto']);
    $router->post('/api/tasks/{id}/submit-completion', [TaskController::class, 'submitCompletion']);
    $router->post('/api/tasks/{id}/verify-completion', [TaskController::class, 'verifyCompletion']);
    $router->post('/api/tasks/{id}/location', [TaskController::class, 'updateLocation']);
    $router->get('/api/tasks/{id}/location', [TaskController::class, 'getLocation']);
    $router->post('/api/tasks/{id}/stop-tracking', [TaskController::class, 'stopTracking']);

    // Chat
    $router->get('/api/chat/conversations', [ChatController::class, 'getConversations']);
    $router->get('/api/chat/messages', [ChatController::class, 'getMessages']);
    $router->post('/api/chat/messages', [ChatController::class, 'sendMessage']);

    // Notifications
    $router->get('/api/notifications', [NotificationController::class, 'index']);
    $router->post('/api/notifications/read-all', [NotificationController::class, 'markAllRead']);
    $router->post('/api/notifications/{id}/read', [NotificationController::class, 'markAsRead']);
    $router->delete('/api/notifications', [NotificationController::class, 'clearAll']);
    $router->post('/api/notifications/clear', [NotificationController::class, 'clearAll']);

    // Task History
    $router->get('/api/tasks/history', [TaskController::class, 'history']);
    $router->get('/api/safety/task-history', [TaskController::class, 'history']); // backward compatibility alias

    // Device Tokens / Push Notifications
    $router->post('/api/users/fcm-token', [DeviceTokenController::class, 'store']);
    $router->post('/api/users/fcm-token/deactivate', [DeviceTokenController::class, 'deactivate']);

    // SOS Emergency Alerts & Live Tracking
    $router->post('/api/sos', [EmergencyController::class, 'store']);
    $router->get('/api/sos/active', [EmergencyController::class, 'active']);
    $router->get('/api/sos/my-active', [EmergencyController::class, 'myActive']);
    $router->get('/api/sos/{id}', [EmergencyController::class, 'show']);
    $router->post('/api/sos/{id}/respond', [EmergencyController::class, 'respond']);
    $router->post('/api/sos/{id}/on-the-way', [EmergencyController::class, 'onTheWay']);
    $router->post('/api/sos/{id}/arrived', [EmergencyController::class, 'arrived']);
    $router->post('/api/sos/{id}/complete', [EmergencyController::class, 'complete']);
    $router->post('/api/sos/{id}/confirm-completion', [EmergencyController::class, 'confirmCompletion']);
    $router->post('/api/sos/{id}/report-problem', [EmergencyController::class, 'reportProblem']);
    $router->post('/api/sos/{id}/resolve', [EmergencyController::class, 'resolve']);
    $router->post('/api/sos/{id}/cancel', [EmergencyController::class, 'cancel']);
    $router->post('/api/sos/{id}/location', [EmergencyController::class, 'updateLocation']);
    $router->get('/api/sos/{id}/location', [EmergencyController::class, 'getLocation']);
    $router->post('/api/sos/{id}/stop-location', [EmergencyController::class, 'stopLocation']);
};


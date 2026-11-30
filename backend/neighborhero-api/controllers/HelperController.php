<?php
declare(strict_types=1);

namespace NeighborHero\Controllers;

use NeighborHero\Middleware\AuthMiddleware;
use NeighborHero\Repositories\HelperRepository;
use NeighborHero\Repositories\UserRepository;
use NeighborHero\Services\Database;
use NeighborHero\Services\Response;

class HelperController {
    private HelperRepository $helperRepository;
    private UserRepository $userRepository;

    public function __construct() {
        $pdo = Database::getConnection();
        $this->helperRepository = new HelperRepository($pdo);
        $this->userRepository = new UserRepository($pdo);
    }

    public function index(): void {
        $user = AuthMiddleware::authenticate(true);
        $skill = $_GET['skill'] ?? $_GET['category'] ?? null;
        $location = $_GET['location'] ?? null;
        $requestedTime = $_GET['requested_time'] ?? null;
        $limit = isset($_GET['limit']) ? (int)$_GET['limit'] : 20;

        $helpers = $this->helperRepository->getRecommendations($skill, $limit, $location, $requestedTime, $user['id']);
        Response::success($this->stripPrivateHelperFields($helpers));
    }

    public function recommendations(): void {
        $user = AuthMiddleware::authenticate(true);
        $requestId = $_GET['request_id'] ?? null;
        $limit = isset($_GET['limit']) ? (int)$_GET['limit'] : 10;

        if (!empty($requestId)) {
            $reqRepo = new \NeighborHero\Repositories\HelpRequestRepository(\NeighborHero\Services\Database::getConnection());
            $req = $reqRepo->findById($requestId);
            if (!$req) {
                Response::notFound("Help request '{$requestId}' not found.");
            }
            if ($req['requester_id'] !== $user['id']) {
                Response::forbidden("Only the request owner can view helper recommendations for this request.");
            }
            $helpers = $this->helperRepository->getRecommendationsForRequest($requestId, [], $limit);
            Response::success($this->stripPrivateHelperFields($helpers));
            return;
        }

        $skill = $_GET['category'] ?? $_GET['skill'] ?? 'Other';
        $location = $_GET['location'] ?? 'Maplewood';
        $requestedTime = $_GET['requested_time'] ?? 'Today';

        $helpers = $this->helperRepository->getRecommendations($skill, $limit, $location, $requestedTime, $user['id']);
        Response::success($this->stripPrivateHelperFields($helpers));
    }

    public function recommendationsForRequest(string $requestId): void {
        $user = AuthMiddleware::authenticate(true);
        $reqRepo = new \NeighborHero\Repositories\HelpRequestRepository(\NeighborHero\Services\Database::getConnection());
        $req = $reqRepo->findById($requestId);
        if (!$req) {
            Response::notFound("Help request '{$requestId}' not found.");
        }
        if ($req['requester_id'] !== $user['id']) {
            Response::forbidden("Only the request owner can view helper recommendations for this request.");
        }
        $limit = isset($_GET['limit']) ? (int)$_GET['limit'] : 10;
        $helpers = $this->helperRepository->getRecommendationsForRequest($requestId, [], $limit);
        Response::success($this->stripPrivateHelperFields($helpers));
    }

    public function show(string $id): void {
        AuthMiddleware::authenticate(true);
        $helper = $this->helperRepository->findById($id);
        if (!$helper) {
            Response::notFound("Helper '{$id}' not found.");
        }
        $cleaned = $this->stripPrivateHelperFields([$helper]);
        Response::success($cleaned[0]);
    }

    public function leaderboard(): void {
        AuthMiddleware::authenticate(true);
        $limit = isset($_GET['limit']) ? (int)$_GET['limit'] : 50;
        $champions = $this->userRepository->getLeaderboard($limit);
        Response::success($this->stripPrivateHelperFields($champions));
    }

    private function stripPrivateHelperFields(array $helpers): array {
        return array_map(static function (array $h): array {
            unset($h['email'], $h['phone'], $h['phone_number'], $h['password_hash'], $h['fcm_token'], $h['latitude'], $h['longitude']);
            return $h;
        }, $helpers);
    }
}

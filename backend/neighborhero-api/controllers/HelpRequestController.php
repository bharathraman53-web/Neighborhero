<?php
declare(strict_types=1);

namespace NeighborHero\Controllers;

use NeighborHero\Middleware\AuthMiddleware;
use NeighborHero\Repositories\HelpRequestRepository;
use NeighborHero\Services\Database;
use NeighborHero\Services\Response;
use NeighborHero\Validators\Validator;

class HelpRequestController {
    private HelpRequestRepository $repository;

    public function __construct() {
        $pdo = Database::getConnection();
        $this->repository = new HelpRequestRepository($pdo);
    }

    public function index(): void {
        $user = AuthMiddleware::authenticate(true);
        $category = $_GET['category'] ?? null;
        $status = $_GET['status'] ?? null;
        $page = isset($_GET['page']) ? (int)$_GET['page'] : 1;
        $limit = isset($_GET['limit']) ? (int)$_GET['limit'] : 20;

        $requests = $this->repository->listAll($category, $status, $page, $limit, $user['id']);
        $sanitized = array_map(
            fn(array $r) => $this->repository->sanitizeForViewer($r, $user['id']),
            $requests
        );
        Response::success($sanitized);
    }

    public function show(string $id): void {
        $user = AuthMiddleware::authenticate(true);
        $request = $this->repository->findById($id);
        if (!$request) {
            Response::notFound("Help request '{$id}' not found.");
        }

        $isParticipant = ($request['requester_id'] === $user['id'])
            || (!empty($request['assigned_helper_id']) && $request['assigned_helper_id'] === $user['id'])
            || (!empty($request['target_helper_id']) && $request['target_helper_id'] === $user['id']);

        if (!empty($request['target_helper_id']) && !$isParticipant) {
            Response::forbidden("You are not authorized to view this private help request.");
        }

        Response::success($this->repository->sanitizeForViewer($request, $user['id']));
    }

    public function store(): void {
        $user = AuthMiddleware::authenticate(true);
        $input = json_decode(file_get_contents('php://input'), true) ?: $_POST;

        $validator = Validator::make($input)
            ->required('title')
            ->minLength('title', 3)
            ->required('category')
            ->required('description')
            ->minLength('description', 5)
            ->required('location');

        if (!$validator->passes()) {
            Response::error($validator->firstError() ?: 'Validation failed', 422, $validator->errors());
        }

        $canonicalCategories = ['Groceries', 'Books', 'Repairs', 'Transport', 'Pet Help', 'Other'];
        $legacyCategories = ['Pet Care', 'Tutoring', 'Yardwork', 'Moving'];
        $allowedCategories = array_merge($canonicalCategories, $legacyCategories);
        $category = trim($input['category']);
        if (!in_array($category, $allowedCategories, true)) {
            $category = 'Other';
        }

        $targetHelperId = !empty($input['target_helper_id']) ? trim((string)$input['target_helper_id']) : null;
        $assignedHelperId = !empty($input['assigned_helper_id']) ? trim((string)$input['assigned_helper_id']) : null;
        $latitude = isset($input['latitude']) && is_numeric($input['latitude']) ? (float)$input['latitude'] : null;
        $longitude = isset($input['longitude']) && is_numeric($input['longitude']) ? (float)$input['longitude'] : null;

        if ($targetHelperId) {
            if ($targetHelperId === $user['id']) {
                Response::error("You cannot send a direct help request to yourself.", 422);
            }
            $userRepo = new \NeighborHero\Repositories\UserRepository(\NeighborHero\Services\Database::getConnection());
            $targetUser = $userRepo->findById($targetHelperId);
            if (!$targetUser) {
                Response::error("Selected helper not found.", 404);
            }
        }

        $created = $this->repository->create([
            'requester_id' => $user['id'],
            'title' => trim($input['title']),
            'category' => $category,
            'description' => trim($input['description']),
            'location' => trim($input['location']),
            'distance' => $input['distance'] ?? '0.4 mi away',
            'requested_time' => !empty($input['requested_time']) ? trim($input['requested_time']) : 'Due Today, 4:00 PM',
            'is_urgent' => !empty($input['is_urgent']),
            'assigned_helper_id' => $assignedHelperId,
            'target_helper_id' => $targetHelperId,
            'latitude' => $latitude,
            'longitude' => $longitude,
            'photo_url' => !empty($input['photo_url']) ? trim((string)$input['photo_url']) : null,
        ]);

        if ($targetHelperId) {
            $notifRepo = new \NeighborHero\Repositories\NotificationRepository(\NeighborHero\Services\Database::getConnection());
            $requesterName = $user['full_name'] ?? 'A neighbor';
            $notifRepo->create([
                'user_id' => $targetHelperId,
                'title' => 'New Direct Help Request',
                'message' => "{$requesterName} requested your help for: {$created['title']}",
                'type' => 'REQUEST_ASSIGNED',
                'related_request_id' => $created['id'],
            ]);
        } elseif ($assignedHelperId) {
            $notifRepo = new \NeighborHero\Repositories\NotificationRepository(\NeighborHero\Services\Database::getConnection());
            $requesterName = $user['full_name'] ?? 'A neighbor';
            $notifRepo->create([
                'user_id' => $assignedHelperId,
                'title' => 'New Direct Help Request',
                'message' => "{$requesterName} requested your help for: {$created['title']}",
                'type' => 'REQUEST_ASSIGNED',
                'related_request_id' => $created['id'],
            ]);
        } else {
            // Community Request: Notify eligible helpers in the community
            try {
                $db = \NeighborHero\Services\Database::getConnection();
                $notifRepo = new \NeighborHero\Repositories\NotificationRepository($db);
                $requesterName = $user['full_name'] ?? 'A neighbor';
                $stmt = $db->prepare(
                    "SELECT DISTINCT u.id FROM users u 
                     LEFT JOIN helper_skills hs ON u.id = hs.user_id 
                     WHERE u.id != :requester_id AND (u.role = 'helper' OR hs.skill_name IS NOT NULL)"
                );
                $stmt->execute([':requester_id' => $user['id']]);
                $helperIds = $stmt->fetchAll(\PDO::FETCH_COLUMN);
                foreach ($helperIds as $hId) {
                    $notifRepo->create([
                        'user_id' => (string)$hId,
                        'title' => 'New Community Help Request',
                        'message' => "{$requesterName} posted a request in your community: {$created['title']}",
                        'type' => 'NEW_REQUEST',
                        'related_request_id' => $created['id'],
                    ]);
                }
            } catch (\Throwable $e) {
                error_log("Failed to broadcast community request notifications: " . $e->getMessage());
            }
        }

        Response::success($created, 'Help request created successfully', 201);
    }

    public function setTarget(string $id): void {
        $user = AuthMiddleware::authenticate(true);
        $req = $this->repository->findById($id);

        if (!$req) {
            Response::notFound("Help request '{$id}' not found.");
        }

        if ($req['requester_id'] !== $user['id']) {
            Response::forbidden("Only the original requester can direct this request to a helper.");
        }

        if ($req['status'] !== 'OPEN') {
            Response::error("Only open requests can be directed to a helper.", 400);
        }

        $input = json_decode(file_get_contents('php://input'), true) ?: $_POST;
        $targetHelperId = !empty($input['target_helper_id']) ? trim((string)$input['target_helper_id']) : null;
        if (!$targetHelperId) {
            Response::error("target_helper_id is required.", 422);
        }
        if ($targetHelperId === $user['id']) {
            Response::error("You cannot direct a help request to yourself.", 422);
        }

        $userRepo = new \NeighborHero\Repositories\UserRepository(\NeighborHero\Services\Database::getConnection());
        $targetUser = $userRepo->findById($targetHelperId);
        if (!$targetUser) {
            Response::error("Selected helper not found.", 404);
        }

        $this->repository->setTargetHelper($id, $targetHelperId);

        // Notify only the selected helper
        $notifRepo = new \NeighborHero\Repositories\NotificationRepository(\NeighborHero\Services\Database::getConnection());
        $requesterName = $user['full_name'] ?? 'A neighbor';
        $notifRepo->create([
            'user_id' => $targetHelperId,
            'title' => 'New Direct Help Request',
            'message' => "{$requesterName} requested your help for: {$req['title']}",
            'type' => 'REQUEST_ASSIGNED',
            'related_request_id' => $id,
        ]);

        $updated = $this->repository->findById($id);
        Response::success($updated, 'Direct request sent to helper successfully.');
    }

    public function cancel(string $id): void {
        $user = AuthMiddleware::authenticate(true);
        $req = $this->repository->findById($id);

        if (!$req) {
            Response::notFound("Help request '{$id}' not found.");
        }

        // Server-enforced authorization: only the requester can cancel
        if ($req['requester_id'] !== $user['id']) {
            Response::forbidden("Only the original requester can cancel this request.");
        }

        if ($req['status'] === 'COMPLETED') {
            Response::error("Cannot cancel a completed request.", 400);
        }

        $this->repository->updateStatus($id, 'CANCELLED', null, $user['id']);
        $updated = $this->repository->findById($id);

        Response::success($updated, 'Request cancelled successfully');
    }

    public function myPosted(): void {
        $user = AuthMiddleware::authenticate(true);
        $requests = $this->repository->findByRequester($user['id']);
        Response::success($requests);
    }

    public function myAccepted(): void {
        $user = AuthMiddleware::authenticate(true);
        $requests = $this->repository->findByHelper($user['id']);
        Response::success($requests);
    }
}


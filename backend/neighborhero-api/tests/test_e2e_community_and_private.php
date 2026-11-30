<?php
declare(strict_types=1);

require_once __DIR__ . '/../bootstrap.php';

use NeighborHero\Services\Database;
use NeighborHero\Repositories\UserRepository;
use NeighborHero\Repositories\HelpRequestRepository;
use NeighborHero\Repositories\TaskRepository;
use NeighborHero\Repositories\NotificationRepository;

$pdo = Database::getConnection();
$userRepo = new UserRepository($pdo);
$requestRepo = new HelpRequestRepository($pdo);
$taskRepo = new TaskRepository($pdo);
$notifRepo = new NotificationRepository($pdo);

echo "=================================================================\n";
echo "NeighborHero — Verification: Community Requests & Private AI Requests\n";
echo "=================================================================\n\n";

function apiRequest(string $method, string $path, ?array $body = null, ?string $token = null): array {
    $url = 'http://127.0.0.1/neighborhero-api/public' . $path;
    $ch = curl_init($url);
    curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
    curl_setopt($ch, CURLOPT_CUSTOMREQUEST, $method);

    $headers = ['Content-Type: application/json', 'Accept: application/json'];
    if ($token) {
        $headers[] = 'Authorization: Bearer ' . $token;
    }
    curl_setopt($ch, CURLOPT_HTTPHEADER, $headers);

    if ($body !== null) {
        curl_setopt($ch, CURLOPT_POSTFIELDS, json_encode($body));
    }

    $response = curl_exec($ch);
    $httpCode = curl_getinfo($ch, CURLINFO_HTTP_CODE);
    $error = curl_error($ch);
    curl_close($ch);

    if ($response === false) {
        throw new RuntimeException("cURL error: " . $error);
    }

    $json = json_decode($response, true);
    return [
        'code' => $httpCode,
        'body' => $json,
        'raw' => $response
    ];
}

function getOrCreateUser(PDO $pdo, UserRepository $userRepo, string $phone, string $email, string $name, string $role): array {
    $existing = $pdo->prepare("SELECT * FROM users WHERE phone = :phone OR email = :email LIMIT 1");
    $existing->execute([':phone' => $phone, ':email' => $email]);
    $u = $existing->fetch();
    if ($u) {
        return $u;
    }
    $created = $userRepo->create([
        'phone' => $phone,
        'email' => $email,
        'full_name' => $name,
        'password_hash' => password_hash('Password123!', PASSWORD_BCRYPT),
        'role' => $role,
        'neighborhood' => 'Maplewood District',
        'is_verified' => 1,
    ]);
    return $userRepo->findById($created['id']);
}

$requester = getOrCreateUser($pdo, $userRepo, '+15550001111', 'comm_requester@neighborhero.com', 'Emily Requester', 'requester');
$helperA = getOrCreateUser($pdo, $userRepo, '+15550002222', 'comm_rohan@neighborhero.com', 'Rohan Helper', 'helper');
$helperB = getOrCreateUser($pdo, $userRepo, '+15550003333', 'comm_madhan@neighborhero.com', 'Madhan Helper', 'helper');

$userRepo->syncSkills($helperA['id'], ['Groceries', 'Transport']);
$userRepo->syncSkills($helperB['id'], ['Repairs', 'Books']);

$reqLogin = apiRequest('POST', '/api/auth/login', ['email' => 'comm_requester@neighborhero.com', 'password' => 'Password123!']);
$requesterToken = $reqLogin['body']['data']['token'] ?? null;

$helperALogin = apiRequest('POST', '/api/auth/login', ['email' => 'comm_rohan@neighborhero.com', 'password' => 'Password123!']);
$helperAToken = $helperALogin['body']['data']['token'] ?? null;

$helperBLogin = apiRequest('POST', '/api/auth/login', ['email' => 'comm_madhan@neighborhero.com', 'password' => 'Password123!']);
$helperBToken = $helperBLogin['body']['data']['token'] ?? null;

if (!$requesterToken || !$helperAToken || !$helperBToken) {
    die("FATAL: Failed to login test users.\n");
}

$passed = 0;
$total = 0;

function assertTest(bool $condition, string $description, ?string $details = null): void {
    global $passed, $total;
    $total++;
    if ($condition) {
        $passed++;
        echo "  [PASS] {$description}\n";
    } else {
        echo "  [FAIL] {$description}\n";
        if ($details) {
            echo "         Details: {$details}\n";
        }
    }
}

// -------------------------------------------------------------
// SCENARIO 1: Community Help Request (Publish to Community)
// -------------------------------------------------------------
echo "\n--- Scenario 1: Community Help Request (Publish to Community) ---\n";

// 1.1 Create Community Request (target_helper_id = NULL)
$commReqRes = apiRequest('POST', '/api/requests', [
    'title' => 'Community Lawn Mower Help',
    'category' => 'Repairs',
    'description' => 'Need help fixing the pull cord on my lawn mower.',
    'location' => 'Maplewood District',
    'target_helper_id' => null,
], $requesterToken);

assertTest($commReqRes['code'] === 201, "Community request created via POST /api/requests with HTTP 201");
$commReq = $commReqRes['body']['data'] ?? [];
$commReqId = $commReq['id'] ?? null;

assertTest($commReq['target_helper_id'] === null, "Community request has target_helper_id = NULL");
assertTest($commReq['status'] === 'OPEN', "Community request has status = 'OPEN'");

// 1.2 Both helpers should receive community notification
$helperANotifs = $notifRepo->getNotificationsForUser($helperA['id'], 1, 5);
$helperBNotifs = $notifRepo->getNotificationsForUser($helperB['id'], 1, 5);

$foundNotifA = false;
foreach ($helperANotifs as $n) {
    if ($n['related_request_id'] === $commReqId && $n['type'] === 'NEW_REQUEST') {
        $foundNotifA = true;
        break;
    }
}
$foundNotifB = false;
foreach ($helperBNotifs as $n) {
    if ($n['related_request_id'] === $commReqId && $n['type'] === 'NEW_REQUEST') {
        $foundNotifB = true;
        break;
    }
}
assertTest($foundNotifA, "Helper A received community broadcast notification");
assertTest($foundNotifB, "Helper B received community broadcast notification");

// 1.3 Visible to both Helper A and Helper B in listAll()
$listForA = apiRequest('GET', '/api/requests', null, $helperAToken);
$listForB = apiRequest('GET', '/api/requests', null, $helperBToken);

$visibleToA = false;
foreach ($listForA['body']['data'] ?? [] as $r) {
    if ($r['id'] === $commReqId) {
        $visibleToA = true;
        break;
    }
}
$visibleToB = false;
foreach ($listForB['body']['data'] ?? [] as $r) {
    if ($r['id'] === $commReqId) {
        $visibleToB = true;
        break;
    }
}
assertTest($visibleToA, "Community request is visible in Helper A's available feed");
assertTest($visibleToB, "Community request is visible in Helper B's available feed");

// 1.4 Any eligible helper can accept (Helper B accepts)
$acceptCommRes = apiRequest('POST', "/api/tasks/{$commReqId}/assign", [], $helperBToken);
assertTest($acceptCommRes['code'] === 200, "Helper B successfully accepted community request (HTTP 200)");
$acceptedReq = $requestRepo->findById($commReqId);
assertTest($acceptedReq['status'] === 'IN_PROGRESS', "Community request transitioned to IN_PROGRESS");
assertTest($acceptedReq['assigned_helper_id'] === $helperB['id'], "Community request assigned to Helper B");

// -------------------------------------------------------------
// SCENARIO 2: Private Request directly created for Helper A
// -------------------------------------------------------------
echo "\n--- Scenario 2: Private Request (Targeted Directly) ---\n";

$privReqRes = apiRequest('POST', '/api/requests', [
    'title' => 'Private Grocery Run for Rohan',
    'category' => 'Groceries',
    'description' => 'Need 2 gallons of whole milk and brown eggs.',
    'location' => 'Maplewood District',
    'target_helper_id' => $helperA['id'],
], $requesterToken);

assertTest($privReqRes['code'] === 201, "Private request created with HTTP 201");
$privReq = $privReqRes['body']['data'] ?? [];
$privReqId = $privReq['id'] ?? null;
assertTest($privReq['target_helper_id'] === $helperA['id'], "Private request target_helper_id matches Helper A ID");

// 2.2 Privacy isolation: Visible ONLY to Helper A and requester, NOT Helper B
$privListA = apiRequest('GET', '/api/requests', null, $helperAToken);
$privListB = apiRequest('GET', '/api/requests', null, $helperBToken);

$privVisibleToA = false;
foreach ($privListA['body']['data'] ?? [] as $r) {
    if ($r['id'] === $privReqId) {
        $privVisibleToA = true;
        break;
    }
}
$privVisibleToB = false;
foreach ($privListB['body']['data'] ?? [] as $r) {
    if ($r['id'] === $privReqId) {
        $privVisibleToB = true;
        break;
    }
}
assertTest($privVisibleToA, "Private request is visible to targeted Helper A");
assertTest(!$privVisibleToB, "Private request is HIDDEN from untargeted Helper B (privacy isolation)");

// 2.3 Helper B attempt to accept -> 403 Forbidden
$unauthAccept = apiRequest('POST', "/api/tasks/{$privReqId}/assign", [], $helperBToken);
assertTest($unauthAccept['code'] === 403, "Untargeted Helper B receives 403 Forbidden attempting to accept private request");

// 2.4 Targeted Helper A can Decline
$declineRes = apiRequest('POST', "/api/tasks/{$privReqId}/decline", null, $helperAToken);
assertTest($declineRes['code'] === 200, "Targeted Helper A successfully declined the private request");
$declinedReq = $requestRepo->findById($privReqId);
assertTest($declinedReq['status'] === 'DECLINED', "Request status changed to DECLINED (not auto-broadcasted to others)");

// -------------------------------------------------------------
// SCENARIO 3: Request Targeted via /api/requests/{id}/target
// -------------------------------------------------------------
echo "\n--- Scenario 3: Request Targeted via /api/requests/{id}/target ---\n";

// 3.1 Requester creates request without target
$reqToTargetRes = apiRequest('POST', '/api/requests', [
    'title' => 'Need Help Moving Bookshelf',
    'category' => 'Books',
    'description' => 'Heavy wooden bookshelf needs two people to move downstairs.',
    'location' => 'Maplewood District',
    'target_helper_id' => null,
], $requesterToken);
$reqToTargetId = $reqToTargetRes['body']['data']['id'];

// 3.2 Requester selects AI recommendation and targets Helper B
$targetActionRes = apiRequest('POST', "/api/requests/{$reqToTargetId}/target", [
    'target_helper_id' => $helperB['id']
], $requesterToken);
assertTest($targetActionRes['code'] === 200, "POST /api/requests/{id}/target returns HTTP 200");
$afterTarget = $requestRepo->findById($reqToTargetId);
assertTest($afterTarget['target_helper_id'] === $helperB['id'], "target_helper_id successfully updated to Helper B");

// 3.3 Isolation verified: Hidden from Helper A, visible to Helper B
$listA3 = apiRequest('GET', '/api/requests', null, $helperAToken);
$listB3 = apiRequest('GET', '/api/requests', null, $helperBToken);

$visA3 = false;
foreach ($listA3['body']['data'] ?? [] as $r) {
    if ($r['id'] === $reqToTargetId) { $visA3 = true; break; }
}
$visB3 = false;
foreach ($listB3['body']['data'] ?? [] as $r) {
    if ($r['id'] === $reqToTargetId) { $visB3 = true; break; }
}
assertTest(!$visA3, "Targeted request now hidden from non-targeted Helper A");
assertTest($visB3, "Targeted request visible to targeted Helper B");

// 3.4 Helper B accepts targeted request
$acceptTargetRes = apiRequest('POST', "/api/tasks/{$reqToTargetId}/assign", [], $helperBToken);
assertTest($acceptTargetRes['code'] === 200, "Helper B accepted targeted request (HTTP 200)");
$finalState = $requestRepo->findById($reqToTargetId);
assertTest($finalState['status'] === 'IN_PROGRESS', "Final request status is IN_PROGRESS");
assertTest($finalState['assigned_helper_id'] === $helperB['id'], "Assigned helper is Helper B");

echo "\n=================================================================\n";
echo "SUMMARY: {$passed} / {$total} tests passed.\n";
echo "=================================================================\n";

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
echo "NeighborHero — End-to-End Targeted AI Helper Request Verification\n";
echo "=================================================================\n\n";

// Helper to make local API requests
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

// 1. Create or ensure three distinct accounts: Requester, Rohan (Target Helper), Madhan (Other Helper)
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
        'points' => 50,
    ]);
    return $created;
}

$requester = getOrCreateUser($pdo, $userRepo, '+15550001111', 'priya@neighborhero.test', 'Priya Requester', 'requester');
$rohan = getOrCreateUser($pdo, $userRepo, '+15550002222', 'rohan@neighborhero.test', 'Rohan Sharma', 'helper');
$madhan = getOrCreateUser($pdo, $userRepo, '+15550003333', 'madhan@neighborhero.test', 'Madhan Kumar', 'helper');

echo "1. Test User Setup:\n";
echo "   Requester: {$requester['full_name']} (ID: {$requester['id']})\n";
echo "   Helper 1 (Target): {$rohan['full_name']} (ID: {$rohan['id']})\n";
echo "   Helper 2 (Other):  {$madhan['full_name']} (ID: {$madhan['id']})\n\n";

// 2. Log in each user via API to obtain authentic Bearer tokens
$reqLogin = apiRequest('POST', '/api/auth/login', ['email_or_phone' => '+15550001111', 'password' => 'Password123!']);
assert($reqLogin['code'] === 200, "Requester login failed: " . $reqLogin['raw']);
$reqToken = $reqLogin['body']['data']['token'];

$rohanLogin = apiRequest('POST', '/api/auth/login', ['email_or_phone' => '+15550002222', 'password' => 'Password123!']);
assert($rohanLogin['code'] === 200, "Rohan login failed: " . $rohanLogin['raw']);
$rohanToken = $rohanLogin['body']['data']['token'];

$madhanLogin = apiRequest('POST', '/api/auth/login', ['email_or_phone' => '+15550003333', 'password' => 'Password123!']);
assert($madhanLogin['code'] === 200, "Madhan login failed: " . $madhanLogin['raw']);
$madhanToken = $madhanLogin['body']['data']['token'];

echo "2. Authentication Tokens Acquired:\n";
echo "   Requester Token: " . substr($reqToken, 0, 15) . "...\n";
echo "   Rohan Token:     " . substr($rohanToken, 0, 15) . "...\n";
echo "   Madhan Token:    " . substr($madhanToken, 0, 15) . "...\n\n";

// 3. Requester posts a Targeted AI Help Request directly to Rohan
echo "3. Creating Targeted Request for Rohan:\n";
$createRes = apiRequest('POST', '/api/requests', [
    'title' => 'Need Help Fixing Water Filter',
    'category' => 'Repairs',
    'description' => 'Kitchen RO filter leaking. Need someone experienced with plumbing.',
    'location' => 'Maplewood District',
    'target_helper_id' => $rohan['id'],
], $reqToken);

assert($createRes['code'] === 201, "Targeted request creation failed: " . $createRes['raw']);
$targetReq = $createRes['body']['data'];
$targetReqId = $targetReq['id'];

assert($targetReq['status'] === 'OPEN', "Targeted request status must be OPEN, was: " . $targetReq['status']);
assert($targetReq['target_helper_id'] === $rohan['id'], "target_helper_id must match Rohan's user ID");
assert($targetReq['assigned_helper_id'] === null, "assigned_helper_id must be null initially");
echo "   PASS: Request {$targetReqId} created targeting Rohan.\n";
echo "   Status: {$targetReq['status']} | Target: {$targetReq['target_helper_id']} | Assigned: " . ($targetReq['assigned_helper_id'] ?? 'null') . "\n\n";

// 4. Verify Privacy & Isolation
echo "4. Verifying Privacy & Isolation across helpers:\n";

// Rohan queries /api/requests
$rohanRequests = apiRequest('GET', '/api/requests', null, $rohanToken);
assert($rohanRequests['code'] === 200);
$rohanSees = false;
foreach ($rohanRequests['body']['data'] as $r) {
    if ($r['id'] === $targetReqId) {
        $rohanSees = true;
        break;
    }
}
assert($rohanSees === true, "Rohan MUST see request targeted to him");
echo "   PASS: Rohan SEES the targeted request in his incoming requests feed.\n";

// Madhan queries /api/requests
$madhanRequests = apiRequest('GET', '/api/requests', null, $madhanToken);
assert($madhanRequests['code'] === 200);
$madhanSees = false;
foreach ($madhanRequests['body']['data'] as $r) {
    if ($r['id'] === $targetReqId) {
        $madhanSees = true;
        break;
    }
}
assert($madhanSees === false, "Madhan MUST NOT see request targeted to Rohan");
echo "   PASS: Madhan DOES NOT see the targeted request in his feed.\n";

// Public unauthenticated queries /api/requests must be rejected with 401
$publicRequests = apiRequest('GET', '/api/requests', null, null);
assert($publicRequests['code'] === 401, "Unauthenticated query to /api/requests MUST return HTTP 401, got: " . $publicRequests['code']);
echo "   PASS: Unauthenticated query to /api/requests blocked with HTTP 401.\n\n";

// 5. Unauthorized Acceptance Block (Madhan tries to accept)
echo "5. Testing Unauthorized Acceptance Prevention:\n";
$madhanAccept = apiRequest('POST', "/api/tasks/{$targetReqId}/assign", [], $madhanToken);
assert($madhanAccept['code'] === 403, "Madhan must receive HTTP 403 Forbidden, got: " . $madhanAccept['code']);
echo "   PASS: Madhan's attempt to accept Rohan's request was blocked with HTTP 403 Forbidden.\n";
echo "   Backend error message: " . $madhanAccept['body']['message'] . "\n\n";

// 6. Rohan Declines the Request
echo "6. Testing Decline Flow by Rohan:\n";
$rohanDecline = apiRequest('POST', "/api/tasks/{$targetReqId}/decline", [], $rohanToken);
assert($rohanDecline['code'] === 200, "Rohan decline failed: " . $rohanDecline['raw']);
assert($rohanDecline['body']['data']['status'] === 'DECLINED', "Status must transition to DECLINED");
echo "   PASS: Request {$targetReqId} successfully declined. Status: DECLINED.\n";

// Verify Requester receives decline notification
$reqNotifs = apiRequest('GET', '/api/notifications', null, $reqToken);
$foundDeclineNotif = false;
foreach ($reqNotifs['body']['data'] as $n) {
    if ($n['related_request_id'] === $targetReqId && $n['type'] === 'REQUEST_DECLINED') {
        $foundDeclineNotif = true;
        echo "   PASS: Requester received decline notification:\n";
        echo "         Title:   {$n['title']}\n";
        echo "         Message: {$n['message']}\n";
        break;
    }
}
assert($foundDeclineNotif === true, "Requester must receive decline notification");
echo "\n";

// 7. Testing Request Targeting via /api/requests/{id}/target and Accept Flow
echo "7. Requester creates a new request and targets Rohan:\n";
$createRes2 = apiRequest('POST', '/api/requests', [
    'title' => 'Need Help with Grocery Run',
    'category' => 'Groceries',
    'description' => 'Need someone to pick up groceries from local store.',
    'location' => 'Maplewood District',
    'target_helper_id' => $rohan['id'],
], $reqToken);
assert($createRes2['code'] === 201);
$targetReq2Id = $createRes2['body']['data']['id'];

// Rohan Accepts
$rohanAccept = apiRequest('POST', "/api/tasks/{$targetReq2Id}/assign", [], $rohanToken);
assert($rohanAccept['code'] === 200, "Rohan accept failed: " . $rohanAccept['raw']);
assert($rohanAccept['body']['data']['status'] === 'IN_PROGRESS', "Status must be IN_PROGRESS");
assert($rohanAccept['body']['data']['assigned_helper_id'] === $rohan['id'], "assigned_helper_id must match Rohan");
echo "   PASS: Rohan accepted request {$targetReq2Id}!\n";
echo "   Status: IN_PROGRESS | Assigned Helper: {$rohanAccept['body']['data']['assigned_helper_name']} ({$rohanAccept['body']['data']['assigned_helper_id']})\n";

// Verify Requester receives acceptance notification
$reqNotifs2 = apiRequest('GET', '/api/notifications', null, $reqToken);
$foundAcceptNotif = false;
foreach ($reqNotifs2['body']['data'] as $n) {
    if ($n['related_request_id'] === $targetReq2Id && $n['type'] === 'REQUEST_ACCEPTED') {
        $foundAcceptNotif = true;
        echo "   PASS: Requester received accept notification:\n";
        echo "         Title:   {$n['title']}\n";
        echo "         Message: {$n['message']}\n";
        break;
    }
}
assert($foundAcceptNotif === true, "Requester must receive acceptance notification");

// 8. Clean up test records
$pdo->exec("DELETE FROM notifications WHERE related_request_id IN ('{$targetReqId}', '{$targetReq2Id}')");
$pdo->exec("DELETE FROM request_assignments WHERE request_id IN ('{$targetReqId}', '{$targetReq2Id}')");
$pdo->exec("DELETE FROM task_status_history WHERE request_id IN ('{$targetReqId}', '{$targetReq2Id}')");
$pdo->exec("DELETE FROM help_requests WHERE id IN ('{$targetReqId}', '{$targetReq2Id}')");

echo "\n=================================================================\n";
echo "SUCCESS! ALL 7 END-TO-END TARGETED REQUEST SCENARIOS VERIFIED 100%!\n";
echo "=================================================================\n";

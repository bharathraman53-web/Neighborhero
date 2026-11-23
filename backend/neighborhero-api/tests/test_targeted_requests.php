<?php
declare(strict_types=1);

require_once __DIR__ . '/../bootstrap.php';

use NeighborHero\Services\Database;
use NeighborHero\Repositories\HelpRequestRepository;
use NeighborHero\Repositories\UserRepository;
use NeighborHero\Repositories\TaskRepository;
use NeighborHero\Repositories\NotificationRepository;

$pdo = Database::getConnection();
$userRepo = new UserRepository($pdo);
$requestRepo = new HelpRequestRepository($pdo);
$taskRepo = new TaskRepository($pdo);
$notifRepo = new NotificationRepository($pdo);

echo "=== NeighborHero Targeted Request Unit & Integration Test ===\n";

// 1. Fetch or create test users
$users = $pdo->query("SELECT id, full_name, role FROM users LIMIT 3")->fetchAll();
if (count($users) < 3) {
    echo "Need at least 3 users in database for test.\n";
    exit(1);
}

$requester = $users[0];
$helperB = $users[1];
$helperC = $users[2];

echo "Requester (User A): {$requester['full_name']} ({$requester['id']})\n";
echo "Target Helper (User B): {$helperB['full_name']} ({$helperB['id']})\n";
echo "Other Helper (User C): {$helperC['full_name']} ({$helperC['id']})\n";

// Test 1: Create Targeted Request
echo "\n--- Test 1: Create Targeted Request for Helper B ---\n";
$targetReq = $requestRepo->create([
    'requester_id' => $requester['id'],
    'title' => 'Test Private Request for ' . $helperB['full_name'],
    'category' => 'Groceries',
    'description' => 'Test private request details for AI recommendation',
    'location' => 'Maplewood District',
    'requested_time' => 'Today, 5:00 PM',
    'target_helper_id' => $helperB['id'],
]);

assert($targetReq['id'] !== null, "Request ID must not be null");
assert($targetReq['status'] === 'OPEN', "Targeted request initial status must be OPEN, was: " . $targetReq['status']);
assert($targetReq['target_helper_id'] === $helperB['id'], "target_helper_id must match Helper B");
assert($targetReq['assigned_helper_id'] === null, "assigned_helper_id must be null before acceptance");
echo "PASS: Targeted request created successfully with status OPEN and target_helper_id = {$helperB['id']}.\n";

// Test 2: Visibility filtering
echo "\n--- Test 2: Visibility Filtering in listAll ---\n";
$forHelperB = $requestRepo->listAll(null, null, 1, 50, $helperB['id']);
$foundB = false;
foreach ($forHelperB as $r) {
    if ($r['id'] === $targetReq['id']) {
        $foundB = true;
        break;
    }
}
assert($foundB === true, "Helper B must see the request targeted to them");
echo "PASS: Helper B sees targeted request.\n";

$forHelperC = $requestRepo->listAll(null, null, 1, 50, $helperC['id']);
$foundC = false;
foreach ($forHelperC as $r) {
    if ($r['id'] === $targetReq['id']) {
        $foundC = true;
        break;
    }
}
assert($foundC === false, "Helper C MUST NOT see the request targeted to Helper B");
echo "PASS: Helper C does NOT see the request targeted to Helper B.\n";

$forPublic = $requestRepo->listAll(null, null, 1, 50, null);
$foundPub = false;
foreach ($forPublic as $r) {
    if ($r['id'] === $targetReq['id']) {
        $foundPub = true;
        break;
    }
}
assert($foundPub === false, "Public unauthenticated query MUST NOT see private targeted request");
echo "PASS: Public unauthenticated query does NOT see private targeted request.\n";

// Test 3: Unauthorized helper trying to accept
echo "\n--- Test 3: Helper C attempts to accept targeted request ---\n";
$rejected = false;
try {
    $taskRepo->assignHelper($targetReq['id'], $helperC['id'], $helperC['id']);
} catch (Throwable $e) {
    $rejected = true;
    echo "Caught expected exception: {$e->getMessage()} (Code: {$e->getCode()})\n";
    assert($e->getCode() === 403, "Must return HTTP 403 Forbidden");
}
assert($rejected === true, "Helper C must be blocked from accepting targeted request");
echo "PASS: Helper C is blocked with 403 Forbidden.\n";

// Test 4: Helper B declines the request
echo "\n--- Test 4: Helper B declines the targeted request ---\n";
$declined = $taskRepo->declineHelper($targetReq['id'], $helperB['id']);
assert($declined['status'] === 'DECLINED', "Status must transition to DECLINED");
echo "PASS: Status successfully transitioned to DECLINED.\n";

// Check notification for requester
$notifs = $notifRepo->getNotificationsForUser($requester['id'], 1, 10);
$foundNotif = false;
foreach ($notifs as $n) {
    if ($n['related_request_id'] === $targetReq['id'] && $n['type'] === 'REQUEST_DECLINED') {
        $foundNotif = true;
        echo "Found decline notification: {$n['title']} - {$n['message']}\n";
        break;
    }
}
assert($foundNotif === true, "Requester must receive REQUEST_DECLINED notification");
echo "PASS: Requester received decline notification.\n";

// Test 5: Helper B accepts a new targeted request
echo "\n--- Test 5: Helper B accepts a targeted request ---\n";
$targetReq2 = $requestRepo->create([
    'requester_id' => $requester['id'],
    'title' => 'Second Private Request for ' . $helperB['full_name'],
    'category' => 'Books',
    'description' => 'Second test private request details',
    'location' => 'Maplewood District',
    'requested_time' => 'Today, 6:00 PM',
    'target_helper_id' => $helperB['id'],
]);

$accepted = $taskRepo->assignHelper($targetReq2['id'], $helperB['id'], $helperB['id']);
assert($accepted['status'] === 'IN_PROGRESS', "Status must transition to IN_PROGRESS upon acceptance");
assert($accepted['assigned_helper_id'] === $helperB['id'], "assigned_helper_id must match Helper B");
echo "PASS: Targeted request successfully accepted by Helper B! Status: {$accepted['status']}, assigned: {$accepted['assigned_helper_id']}.\n";

// Clean up test requests
$pdo->exec("DELETE FROM notifications WHERE related_request_id IN ('{$targetReq['id']}', '{$targetReq2['id']}')");
$pdo->exec("DELETE FROM request_assignments WHERE request_id IN ('{$targetReq['id']}', '{$targetReq2['id']}')");
$pdo->exec("DELETE FROM task_status_history WHERE request_id IN ('{$targetReq['id']}', '{$targetReq2['id']}')");
$pdo->exec("DELETE FROM help_requests WHERE id IN ('{$targetReq['id']}', '{$targetReq2['id']}')");

echo "\n=== ALL 5 BACKEND TESTS PASSED CLEANLY! ===\n";

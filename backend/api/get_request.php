<?php
require_once dirname(__DIR__) . '/includes/db.php';
require_once dirname(__DIR__) . '/includes/auth.php';
require_once dirname(__DIR__) . '/includes/request_helpers.php';

requireMethod('GET');

try {
    $pdo = getDbConnection();
    $authUser = requireAuthUser($pdo);

    $requestId = filter_var($_GET['request_id'] ?? null, FILTER_VALIDATE_INT, ['options' => ['min_range' => 1]]);
    if ($requestId === false) {
        sendJson(422, [
            'success' => false,
            'message' => 'A valid request_id is required.',
        ]);
    }

    $row = fetchPrintRequestById($pdo, (int)$requestId);
    if (!$row) {
        sendJson(404, [
            'success' => false,
            'message' => 'Print request not found.',
        ]);
    }

    if ($authUser['role'] === 'staff_requester' && (int)$row['requester_id'] !== $authUser['user_id']) {
        sendJson(403, [
            'success' => false,
            'message' => 'Forbidden: you can only view your own print requests.',
        ]);
    }

    sendJson(200, [
        'success' => true,
        'request' => formatPrintRequestRow($row),
    ]);
} catch (Throwable $e) {
    sendJson(500, [
        'success' => false,
        'message' => 'Server error while loading print request.',
    ]);
}

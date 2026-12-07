<?php
require_once dirname(__DIR__) . '/includes/db.php';
require_once dirname(__DIR__) . '/includes/auth.php';
require_once dirname(__DIR__) . '/includes/request_helpers.php';

requireMethod('POST');

try {
    $pdo = getDbConnection();
    $authUser = requireAuthUser($pdo);
    requireRole($authUser, 'staff_requester');

    $input = getRequestInput();
    $requestId = filter_var($input['request_id'] ?? null, FILTER_VALIDATE_INT, ['options' => ['min_range' => 1]]);
    if ($requestId === false) {
        sendJson(422, [
            'success' => false,
            'message' => 'A valid request_id is required.',
        ]);
    }

    $existing = fetchPrintRequestById($pdo, (int)$requestId);
    if (!$existing) {
        sendJson(404, [
            'success' => false,
            'message' => 'Print request not found.',
        ]);
    }

    if ((int)$existing['requester_id'] !== $authUser['user_id']) {
        sendJson(403, [
            'success' => false,
            'message' => 'Forbidden: you can only cancel your own print requests.',
        ]);
    }

    if ($existing['deleted_at'] !== null) {
        sendJson(409, [
            'success' => false,
            'message' => 'This print request is already cancelled.',
        ]);
    }

    if ($existing['status'] !== 'pending') {
        sendJson(409, [
            'success' => false,
            'message' => 'Only pending jobs can be cancelled.',
        ]);
    }

    // Soft-delete only: keep row, uploaded file, and requester_id intact.
    $stmt = $pdo->prepare(
        "UPDATE print_requests
         SET deleted_at = NOW()
         WHERE request_id = :request_id
           AND requester_id = :requester_id
           AND deleted_at IS NULL
           AND status = 'pending'"
    );
    $stmt->execute([
        ':request_id'   => (int)$requestId,
        ':requester_id' => $authUser['user_id'],
    ]);

    if ($stmt->rowCount() === 0) {
        sendJson(409, [
            'success' => false,
            'message' => 'Job could not be cancelled because it is no longer pending.',
        ]);
    }

    $updated = fetchPrintRequestById($pdo, (int)$requestId);

    sendJson(200, [
        'success' => true,
        'message' => 'Print request cancelled and moved to history.',
        'request' => $updated ? formatPrintRequestRow($updated) : null,
    ]);
} catch (Throwable $e) {
    sendJson(500, [
        'success' => false,
        'message' => 'Server error while cancelling print request.',
    ]);
}

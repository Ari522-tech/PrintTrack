<?php
require_once dirname(__DIR__) . '/includes/db.php';
require_once dirname(__DIR__) . '/includes/auth.php';
require_once dirname(__DIR__) . '/includes/request_helpers.php';

requireMethod('POST');

try {
    $pdo = getDbConnection();
    $authUser = requireAuthUser($pdo);
    requireRole($authUser, 'print_operator');

    $input = getRequestInput();
    $requestId = filter_var($input['request_id'] ?? null, FILTER_VALIDATE_INT, ['options' => ['min_range' => 1]]);
    $nextStatus = trim((string)($input['status'] ?? ''));

    if ($requestId === false) {
        sendJson(422, [
            'success' => false,
            'message' => 'A valid request_id is required.',
        ]);
    }

    if (!in_array($nextStatus, ['pending', 'in_progress', 'ready'], true)) {
        sendJson(422, [
            'success' => false,
            'message' => 'Invalid target status. Allowed values: in_progress, ready.',
        ]);
    }

    $existing = fetchPrintRequestById($pdo, (int)$requestId);
    if (!$existing) {
        sendJson(404, [
            'success' => false,
            'message' => 'Print request not found.',
        ]);
    }

    if ($existing['deleted_at'] !== null) {
        sendJson(409, [
            'success' => false,
            'message' => 'Cancelled jobs cannot change status.',
        ]);
    }

    $currentStatus = (string)$existing['status'];
    if (!isValidStatusTransition($currentStatus, $nextStatus)) {
        sendJson(409, [
            'success' => false,
            'message' => sprintf(
                'Invalid status transition from %s to %s. Jobs must move pending -> in_progress -> ready.',
                $currentStatus,
                $nextStatus
            ),
        ]);
    }

    $stmt = $pdo->prepare(
        'UPDATE print_requests
         SET status = :next_status
         WHERE request_id = :request_id
           AND status = :current_status
           AND deleted_at IS NULL'
    );
    $stmt->execute([
        ':next_status'    => $nextStatus,
        ':request_id'     => (int)$requestId,
        ':current_status' => $currentStatus,
    ]);

    if ($stmt->rowCount() === 0) {
        sendJson(409, [
            'success' => false,
            'message' => 'Job status changed concurrently; please refresh and try again.',
        ]);
    }

    $updated = fetchPrintRequestById($pdo, (int)$requestId);

    sendJson(200, [
        'success' => true,
        'message' => 'Job status updated to ' . $nextStatus . '.',
        'request' => $updated ? formatPrintRequestRow($updated) : null,
    ]);
} catch (Throwable $e) {
    sendJson(500, [
        'success' => false,
        'message' => 'Server error while updating job status.',
    ]);
}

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
            'message' => 'Forbidden: you can only edit your own print requests.',
        ]);
    }

    if ($existing['deleted_at'] !== null) {
        sendJson(409, [
            'success' => false,
            'message' => 'Cancelled jobs cannot be edited.',
        ]);
    }

    if ($existing['status'] !== 'pending') {
        sendJson(409, [
            'success' => false,
            'message' => 'Only pending jobs can be edited.',
        ]);
    }

    $fields = validatePrintRequestFields($input);

    $filePath = (string)$existing['file_path'];
    if (isset($_FILES['pdf_file']) && ($_FILES['pdf_file']['error'] ?? UPLOAD_ERR_NO_FILE) !== UPLOAD_ERR_NO_FILE) {
        $filePath = handlePdfUpload($_FILES['pdf_file']);
    }

    $stmt = $pdo->prepare(
        "UPDATE print_requests
         SET document_title = :document_title,
             page_count = :page_count,
             copies = :copies,
             print_mode = :print_mode,
             file_path = :file_path
         WHERE request_id = :request_id
           AND requester_id = :requester_id
           AND deleted_at IS NULL
           AND status = 'pending'"
    );
    $stmt->execute([
        ':document_title' => $fields['document_title'],
        ':page_count'     => $fields['page_count'],
        ':copies'         => $fields['copies'],
        ':print_mode'     => $fields['print_mode'],
        ':file_path'      => $filePath,
        ':request_id'     => (int)$requestId,
        ':requester_id'   => $authUser['user_id'],
    ]);

    if ($stmt->rowCount() === 0) {
        // Re-check whether the row is still pending & unchanged vs changed concurrently.
        $recheck = fetchPrintRequestById($pdo, (int)$requestId);
        if (!$recheck || $recheck['deleted_at'] !== null || $recheck['status'] !== 'pending') {
            sendJson(409, [
                'success' => false,
                'message' => 'Job can no longer be edited because its status changed.',
            ]);
        }
    }

    $updated = fetchPrintRequestById($pdo, (int)$requestId);

    sendJson(200, [
        'success' => true,
        'message' => 'Print request updated successfully.',
        'request' => $updated ? formatPrintRequestRow($updated) : null,
    ]);
} catch (Throwable $e) {
    sendJson(500, [
        'success' => false,
        'message' => 'Server error while updating print request.',
    ]);
}

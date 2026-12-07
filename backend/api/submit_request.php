<?php
require_once dirname(__DIR__) . '/includes/db.php';
require_once dirname(__DIR__) . '/includes/auth.php';
require_once dirname(__DIR__) . '/includes/request_helpers.php';

requireMethod('POST');

try {
    $pdo = getDbConnection();
    $authUser = requireAuthUser($pdo);
    requireRole($authUser, 'staff_requester');

    $fields = validatePrintRequestFields($_POST);

    if (!isset($_FILES['pdf_file'])) {
        sendJson(422, [
            'success' => false,
            'message' => 'A PDF file must be attached.',
        ]);
    }

    $filePath = handlePdfUpload($_FILES['pdf_file']);

    $stmt = $pdo->prepare(
        "INSERT INTO print_requests
            (requester_id, document_title, page_count, copies, print_mode, file_path, status, created_at, deleted_at)
         VALUES
            (:requester_id, :document_title, :page_count, :copies, :print_mode, :file_path, 'pending', NOW(), NULL)"
    );
    $stmt->execute([
        ':requester_id'   => $authUser['user_id'],
        ':document_title' => $fields['document_title'],
        ':page_count'     => $fields['page_count'],
        ':copies'         => $fields['copies'],
        ':print_mode'     => $fields['print_mode'],
        ':file_path'      => $filePath,
    ]);

    $newId = (int)$pdo->lastInsertId();
    $created = fetchPrintRequestById($pdo, $newId);

    sendJson(201, [
        'success' => true,
        'message' => 'Print request submitted successfully.',
        'request' => $created ? formatPrintRequestRow($created) : null,
    ]);
} catch (Throwable $e) {
    sendJson(500, [
        'success' => false,
        'message' => 'Server error while submitting print request.',
    ]);
}

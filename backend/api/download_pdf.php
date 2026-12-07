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

    // Print operator can access any job's PDF; staff requester can only access their own.
    if ($authUser['role'] === 'staff_requester' && (int)$row['requester_id'] !== $authUser['user_id']) {
        sendJson(403, [
            'success' => false,
            'message' => 'Forbidden: you do not have permission to access this file.',
        ]);
    }

    $relativePath = ltrim(str_replace('\\', '/', (string)$row['file_path']), '/');
    $baseUploadsDir = realpath(UPLOAD_DIR);
    $resolvedPath = realpath(dirname(__DIR__) . DIRECTORY_SEPARATOR . $relativePath);

    if ($baseUploadsDir === false || $resolvedPath === false || strpos($resolvedPath, $baseUploadsDir) !== 0 || !is_file($resolvedPath)) {
        sendJson(404, [
            'success' => false,
            'message' => 'Uploaded PDF file was not found on the server.',
        ]);
    }

    $downloadName = preg_replace('/[^A-Za-z0-9._-]/', '_', (string)$row['document_title']) ?: ('request_' . $requestId);
    if (strtolower(pathinfo($downloadName, PATHINFO_EXTENSION)) !== 'pdf') {
        $downloadName .= '.pdf';
    }

    header('Content-Type: application/pdf');
    header('Content-Length: ' . filesize($resolvedPath));
    header('Content-Disposition: inline; filename="' . $downloadName . '"');
    header('Cache-Control: private, no-store, max-age=0');
    readfile($resolvedPath);
    exit;
} catch (Throwable $e) {
    sendJson(500, [
        'success' => false,
        'message' => 'Server error while retrieving PDF.',
    ]);
}

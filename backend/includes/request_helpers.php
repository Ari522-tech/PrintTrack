<?php
require_once dirname(__DIR__) . '/config/config.php';
require_once __DIR__ . '/auth.php';

const MAX_PAGE_COUNT = 600;
const MAX_COPIES = 500;

/**
 * Validates common print request fields and returns normalized values or sends 422.
 */
function validatePrintRequestFields(array $input): array
{
    $title = trim((string)($input['document_title'] ?? ''));
    $pageCountRaw = $input['page_count'] ?? null;
    $copiesRaw = $input['copies'] ?? null;
    $printMode = trim((string)($input['print_mode'] ?? ''));

    if ($title === '' || mb_strlen($title) > 255) {
        sendJson(422, [
            'success' => false,
            'message' => 'Document title is required and must be 255 characters or fewer.',
        ]);
    }

    $pageCount = filter_var($pageCountRaw, FILTER_VALIDATE_INT, [
        'options' => ['min_range' => 1, 'max_range' => MAX_PAGE_COUNT],
    ]);
    if ($pageCount === false) {
        sendJson(422, [
            'success' => false,
            'message' => 'Page count must be a whole number between 1 and ' . MAX_PAGE_COUNT . '.',
        ]);
    }

    $copies = filter_var($copiesRaw, FILTER_VALIDATE_INT, [
        'options' => ['min_range' => 1, 'max_range' => MAX_COPIES],
    ]);
    if ($copies === false) {
        sendJson(422, [
            'success' => false,
            'message' => 'Copies must be a whole number between 1 and ' . MAX_COPIES . '.',
        ]);
    }

    if (!in_array($printMode, ['black_and_white', 'color'], true)) {
        sendJson(422, [
            'success' => false,
            'message' => 'Print mode must be either black_and_white or color.',
        ]);
    }

    return [
        'document_title' => $title,
        'page_count'     => (int)$pageCount,
        'copies'         => (int)$copies,
        'print_mode'     => $printMode,
    ];
}

/**
 * Validates and moves an uploaded PDF into UPLOAD_DIR, returning the relative file_path.
 */
function handlePdfUpload(array $file): string
{
    if (($file['error'] ?? UPLOAD_ERR_NO_FILE) !== UPLOAD_ERR_OK) {
        $message = 'PDF upload failed.';
        if (($file['error'] ?? null) === UPLOAD_ERR_INI_SIZE || ($file['error'] ?? null) === UPLOAD_ERR_FORM_SIZE) {
            $message = 'Uploaded PDF exceeds the server upload limit.';
        } elseif (($file['error'] ?? null) === UPLOAD_ERR_NO_FILE) {
            $message = 'A PDF file must be selected.';
        }
        sendJson(422, [
            'success' => false,
            'message' => $message,
        ]);
    }

    $size = (int)($file['size'] ?? 0);
    if ($size <= 0 || $size > MAX_PDF_BYTES) {
        sendJson(422, [
            'success' => false,
            'message' => 'PDF file must be non-empty and at most 15 MB.',
        ]);
    }

    $tmpPath = (string)($file['tmp_name'] ?? '');
    if ($tmpPath === '' || !is_uploaded_file($tmpPath)) {
        sendJson(400, [
            'success' => false,
            'message' => 'Invalid uploaded file payload.',
        ]);
    }

    $originalName = (string)($file['name'] ?? '');
    $ext = strtolower(pathinfo($originalName, PATHINFO_EXTENSION));
    if ($ext !== 'pdf') {
        sendJson(422, [
            'success' => false,
            'message' => 'Only .pdf files are allowed.',
        ]);
    }

    // Verify PDF magic header (%PDF-).
    $handle = fopen($tmpPath, 'rb');
    $header = $handle ? fread($handle, 5) : '';
    if ($handle) {
        fclose($handle);
    }
    if ($header !== '%PDF-') {
        sendJson(422, [
            'success' => false,
            'message' => 'Uploaded file is not a valid PDF document.',
        ]);
    }

    if (class_exists('finfo')) {
        $finfo = new finfo(FILEINFO_MIME_TYPE);
        $mime = $finfo->file($tmpPath);
        if (!in_array($mime, ['application/pdf', 'application/x-pdf', 'application/octet-stream'], true)) {
            sendJson(422, [
                'success' => false,
                'message' => 'Unsupported file MIME type: ' . $mime,
            ]);
        }
    }

    if (!is_dir(UPLOAD_DIR) && !mkdir(UPLOAD_DIR, 0755, true) && !is_dir(UPLOAD_DIR)) {
        sendJson(500, [
            'success' => false,
            'message' => 'Server upload directory is unavailable.',
        ]);
    }

    $safeFileName = sprintf('req_%s_%s.pdf', date('YmdHis'), bin2hex(random_bytes(8)));
    $destination = UPLOAD_DIR . DIRECTORY_SEPARATOR . $safeFileName;

    if (!move_uploaded_file($tmpPath, $destination)) {
        sendJson(500, [
            'success' => false,
            'message' => 'Failed to store uploaded PDF on server.',
        ]);
    }

    return 'uploads/' . $safeFileName;
}

/**
 * Validates operator status transitions: pending -> in_progress -> ready.
 */
function isValidStatusTransition(string $currentStatus, string $nextStatus): bool
{
    $allowed = [
        'pending'     => ['in_progress'],
        'in_progress' => ['ready'],
        'ready'       => [],
    ];

    return in_array($nextStatus, $allowed[$currentStatus] ?? [], true);
}

/**
 * Formats a database print_requests + users row for JSON output.
 */
function formatPrintRequestRow(array $row): array
{
    $isCancelled = $row['deleted_at'] !== null;
    return [
        'request_id'         => (int)$row['request_id'],
        'requester_id'       => (int)$row['requester_id'],
        'requester_name'     => (string)($row['requester_name'] ?? ''),
        'requester_username' => (string)($row['requester_username'] ?? ''),
        'document_title'     => (string)$row['document_title'],
        'page_count'         => (int)$row['page_count'],
        'copies'             => (int)$row['copies'],
        'print_mode'         => (string)$row['print_mode'],
        'file_path'          => (string)$row['file_path'],
        'file_name'          => basename((string)$row['file_path']),
        'status'             => (string)$row['status'],
        'display_status'     => $isCancelled ? 'cancelled' : (string)$row['status'],
        'is_cancelled'       => $isCancelled,
        'created_at'         => (string)$row['created_at'],
        'deleted_at'         => $row['deleted_at'] !== null ? (string)$row['deleted_at'] : null,
    ];
}

/**
 * Fetches one print request joined with its requester details.
 */
function fetchPrintRequestById(PDO $pdo, int $requestId): ?array
{
    $stmt = $pdo->prepare(
        'SELECT pr.request_id, pr.requester_id, u.full_name AS requester_name, u.username AS requester_username,
                pr.document_title, pr.page_count, pr.copies, pr.print_mode,
                pr.file_path, pr.status, pr.created_at, pr.deleted_at
         FROM print_requests pr
         INNER JOIN users u ON u.user_id = pr.requester_id
         WHERE pr.request_id = :request_id
         LIMIT 1'
    );
    $stmt->execute([':request_id' => $requestId]);
    $row = $stmt->fetch();
    return $row ?: null;
}

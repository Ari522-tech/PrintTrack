<?php
require_once dirname(__DIR__) . '/includes/db.php';
require_once dirname(__DIR__) . '/includes/auth.php';
require_once dirname(__DIR__) . '/includes/request_helpers.php';

requireMethod('GET');

try {
    $pdo = getDbConnection();
    $authUser = requireAuthUser($pdo);

    $view = trim((string)($_GET['view'] ?? 'active'));
    if (!in_array($view, ['active', 'cancelled', 'all'], true)) {
        sendJson(422, [
            'success' => false,
            'message' => 'Invalid view filter. Use active, cancelled, or all.',
        ]);
    }

    $conditions = [];
    $params = [];

    if ($authUser['role'] === 'staff_requester') {
        $conditions[] = 'pr.requester_id = :requester_id';
        $params[':requester_id'] = $authUser['user_id'];
    }

    if ($view === 'active') {
        $conditions[] = 'pr.deleted_at IS NULL';
    } elseif ($view === 'cancelled') {
        $conditions[] = 'pr.deleted_at IS NOT NULL';
    }

    $whereSql = $conditions ? ('WHERE ' . implode(' AND ', $conditions)) : '';
    $orderSql = $view === 'cancelled'
        ? 'ORDER BY pr.deleted_at DESC, pr.request_id DESC'
        : 'ORDER BY FIELD(pr.status, \'pending\', \'in_progress\', \'ready\'), pr.created_at DESC, pr.request_id DESC';

    $sql = "SELECT pr.request_id, pr.requester_id, u.full_name AS requester_name, u.username AS requester_username,
                   pr.document_title, pr.page_count, pr.copies, pr.print_mode,
                   pr.file_path, pr.status, pr.created_at, pr.deleted_at
            FROM print_requests pr
            INNER JOIN users u ON u.user_id = pr.requester_id
            $whereSql
            $orderSql";

    $stmt = $pdo->prepare($sql);
    $stmt->execute($params);
    $rows = $stmt->fetchAll();

    $requests = array_map('formatPrintRequestRow', $rows);

    sendJson(200, [
        'success'  => true,
        'view'     => $view,
        'count'    => count($requests),
        'requests' => $requests,
    ]);
} catch (Throwable $e) {
    sendJson(500, [
        'success' => false,
        'message' => 'Server error while loading print requests.',
    ]);
}

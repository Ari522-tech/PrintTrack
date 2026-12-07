<?php
require_once dirname(__DIR__) . '/includes/db.php';
require_once dirname(__DIR__) . '/includes/auth.php';

requireMethod('POST');

$input = getRequestInput();
$username = trim((string)($input['username'] ?? ''));
$setupCodeRaw = (string)($input['setup_code'] ?? '');
$newPassword = (string)($input['password'] ?? '');

$normalizedCode = strtoupper(preg_replace('/[\s-]+/', '', trim($setupCodeRaw)));

if ($username === '' || $normalizedCode === '') {
    sendJson(422, [
        'success' => false,
        'message' => 'Username and one-time setup code are required.',
    ]);
}

if (strlen($newPassword) < 6) {
    sendJson(422, [
        'success' => false,
        'message' => 'Password must be at least 6 characters long.',
    ]);
}

try {
    $pdo = getDbConnection();
    $stmt = $pdo->prepare(
        'SELECT user_id, full_name, username, password_hash, role
         FROM users
         WHERE username = :username
         LIMIT 1'
    );
    $stmt->execute([':username' => $username]);
    $user = $stmt->fetch();

    if (!$user) {
        sendJson(404, [
            'success' => false,
            'message' => 'Account not found.',
        ]);
    }

    if ((string)$user['role'] !== 'staff_requester') {
        sendJson(403, [
            'success' => false,
            'message' => 'Only staff requester accounts can be activated here.',
        ]);
    }

    $storedHash = (string)$user['password_hash'];
    if (strncmp($storedHash, 'PENDING:', 8) !== 0) {
        sendJson(409, [
            'success' => false,
            'message' => 'This account is already activated. Please sign in normally.',
        ]);
    }

    $setupCodeHash = substr($storedHash, strlen('PENDING:'));
    if (!password_verify($normalizedCode, $setupCodeHash)) {
        sendJson(401, [
            'success' => false,
            'message' => 'Invalid setup code.',
        ]);
    }

    $passwordHash = password_hash($newPassword, PASSWORD_BCRYPT);
    $updateStmt = $pdo->prepare(
        'UPDATE users
         SET password_hash = :password_hash
         WHERE user_id = :user_id
           AND password_hash = :expected_pending'
    );
    $updateStmt->execute([
        ':password_hash'    => $passwordHash,
        ':user_id'          => (int)$user['user_id'],
        ':expected_pending' => $storedHash,
    ]);

    if ($updateStmt->rowCount() === 0) {
        sendJson(409, [
            'success' => false,
            'message' => 'Account was already activated.',
        ]);
    }

    $token = createAuthToken($user);

    sendJson(200, [
        'success'                 => true,
        'requires_password_setup' => false,
        'message'                 => 'Password set successfully.',
        'token'                   => $token,
        'user'                    => [
            'user_id'   => (int)$user['user_id'],
            'full_name' => (string)$user['full_name'],
            'username'  => (string)$user['username'],
            'role'      => (string)$user['role'],
        ],
    ]);
} catch (Throwable $e) {
    sendJson(500, [
        'success' => false,
        'message' => 'Server error while activating account.',
    ]);
}

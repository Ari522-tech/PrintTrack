<?php
require_once dirname(__DIR__) . '/includes/db.php';
require_once dirname(__DIR__) . '/includes/auth.php';

requireMethod('POST');

$input = getRequestInput();
$username = trim((string)($input['username'] ?? ''));
$password = (string)($input['password'] ?? '');

if ($username === '' || $password === '') {
    sendJson(422, [
        'success' => false,
        'message' => 'Username and password are required.',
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
        sendJson(401, [
            'success' => false,
            'message' => 'Invalid username or password.',
        ]);
    }

    $storedHash = (string)$user['password_hash'];
    if (strncmp($storedHash, 'PENDING:', 8) === 0) {
        $normalizedCode = strtoupper(preg_replace('/[\s-]+/', '', trim($password)));
        $setupCodeHash = substr($storedHash, 8);
        if ($normalizedCode === '' || !password_verify($normalizedCode, $setupCodeHash)) {
            sendJson(401, [
                'success' => false,
                'message' => 'Invalid username or password.',
            ]);
        }

        sendJson(200, [
            'success'                 => true,
            'requires_password_setup' => true,
            'message'                 => 'First-time sign in verified. Choose your private password.',
            'user'                    => [
                'user_id'   => (int)$user['user_id'],
                'full_name' => (string)$user['full_name'],
                'username'  => (string)$user['username'],
                'role'      => (string)$user['role'],
            ],
        ]);
    }

    if (!password_verify($password, $storedHash)) {
        sendJson(401, [
            'success' => false,
            'message' => 'Invalid username or password.',
        ]);
    }

    $token = createAuthToken($user);

    sendJson(200, [
        'success'                 => true,
        'requires_password_setup' => false,
        'message'                 => 'Login successful.',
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
        'message' => 'Server error while signing in.',
    ]);
}

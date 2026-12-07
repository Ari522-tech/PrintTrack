<?php
require_once dirname(__DIR__) . '/includes/db.php';
require_once dirname(__DIR__) . '/includes/auth.php';

requireMethod('POST');

/**
 * Generates an unambiguous 8-character one-time setup code (XXXX-XXXX).
 */
function generateSetupCode(): string
{
    $alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
    $max = strlen($alphabet) - 1;
    $raw = '';
    for ($i = 0; $i < 8; $i++) {
        $raw .= $alphabet[random_int(0, $max)];
    }
    return substr($raw, 0, 4) . '-' . substr($raw, 4, 4);
}

try {
    $pdo = getDbConnection();
    $authUser = requireAuthUser($pdo);
    requireRole($authUser, 'print_operator');

    $input = getRequestInput();
    $fullName = trim((string)($input['full_name'] ?? ''));
    $username = trim((string)($input['username'] ?? ''));

    if ($fullName === '' || mb_strlen($fullName) > 100) {
        sendJson(422, [
            'success' => false,
            'message' => 'Full name is required and must be 100 characters or fewer.',
        ]);
    }

    if (!preg_match('/^[A-Za-z0-9_.-]{3,50}$/', $username)) {
        sendJson(422, [
            'success' => false,
            'message' => 'Username must be 3 to 50 characters (letters, numbers, _, ., -).',
        ]);
    }

    $checkStmt = $pdo->prepare('SELECT user_id FROM users WHERE username = :username LIMIT 1');
    $checkStmt->execute([':username' => $username]);
    if ($checkStmt->fetch()) {
        sendJson(409, [
            'success' => false,
            'message' => 'Username is already taken.',
        ]);
    }

    // Operator never sets or knows the staff requester's password.
    // Store a hashed one-time setup code with PENDING: prefix until the staff member activates the account.
    $setupCode = generateSetupCode();
    $normalizedCode = str_replace('-', '', $setupCode);
    $pendingHash = 'PENDING:' . password_hash($normalizedCode, PASSWORD_BCRYPT);

    $insertStmt = $pdo->prepare(
        "INSERT INTO users (full_name, username, password_hash, role)
         VALUES (:full_name, :username, :password_hash, 'staff_requester')"
    );
    $insertStmt->execute([
        ':full_name'     => $fullName,
        ':username'      => $username,
        ':password_hash' => $pendingHash,
    ]);

    $newUserId = (int)$pdo->lastInsertId();

    sendJson(201, [
        'success'    => true,
        'message'    => 'Staff requester registered. Share the one-time setup code so they can set their own password.',
        'setup_code' => $setupCode,
        'user'       => [
            'user_id'   => $newUserId,
            'full_name' => $fullName,
            'username'  => $username,
            'role'      => 'staff_requester',
        ],
    ]);
} catch (Throwable $e) {
    sendJson(500, [
        'success' => false,
        'message' => 'Server error while registering staff requester.',
    ]);
}

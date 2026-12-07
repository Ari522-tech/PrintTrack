<?php
require_once dirname(__DIR__) . '/config/config.php';

/**
 * Sends a JSON response and terminates execution.
 */
function sendJson(int $statusCode, array $payload): void
{
    http_response_code($statusCode);
    header('Content-Type: application/json; charset=utf-8');
    header('Cache-Control: no-store, no-cache, must-revalidate, max-age=0');
    echo json_encode($payload, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
    exit;
}

/**
 * Enforces an expected HTTP method (e.g. GET or POST).
 */
function requireMethod(string $expectedMethod): void
{
    $method = strtoupper($_SERVER['REQUEST_METHOD'] ?? 'GET');
    if ($method === 'OPTIONS') {
        http_response_code(204);
        exit;
    }
    if ($method !== strtoupper($expectedMethod)) {
        sendJson(405, [
            'success' => false,
            'message' => 'Method not allowed. Expected ' . strtoupper($expectedMethod) . '.',
        ]);
    }
}

/**
 * Reads JSON request body if Content-Type is application/json; otherwise falls back to $_POST.
 */
function getRequestInput(): array
{
    $contentType = $_SERVER['CONTENT_TYPE'] ?? $_SERVER['HTTP_CONTENT_TYPE'] ?? '';
    if (stripos($contentType, 'application/json') !== false) {
        $raw = file_get_contents('php://input');
        if ($raw === false || trim($raw) === '') {
            return [];
        }
        $decoded = json_decode($raw, true);
        if (!is_array($decoded)) {
            sendJson(400, [
                'success' => false,
                'message' => 'Invalid JSON request body.',
            ]);
        }
        return $decoded;
    }
    return $_POST;
}

function base64UrlEncode(string $data): string
{
    return rtrim(strtr(base64_encode($data), '+/', '-_'), '=');
}

function base64UrlDecode(string $data): ?string
{
    $remainder = strlen($data) % 4;
    if ($remainder !== 0) {
        $data .= str_repeat('=', 4 - $remainder);
    }
    $decoded = base64_decode(strtr($data, '-_', '+/'), true);
    return $decoded === false ? null : $decoded;
}

/**
 * Creates a signed HMAC-SHA256 bearer token for the authenticated user.
 */
function createAuthToken(array $user): string
{
    $now = time();
    $header = base64UrlEncode(json_encode(['alg' => 'HS256', 'typ' => 'JWT']));
    $payload = base64UrlEncode(json_encode([
        'user_id'   => (int)$user['user_id'],
        'username'  => (string)$user['username'],
        'full_name' => (string)$user['full_name'],
        'role'      => (string)$user['role'],
        'iat'       => $now,
        'exp'       => $now + TOKEN_TTL_SECONDS,
    ]));

    $signature = hash_hmac('sha256', $header . '.' . $payload, API_SECRET, true);
    return $header . '.' . $payload . '.' . base64UrlEncode($signature);
}

/**
 * Extracts Authorization Bearer token across Apache / CGI / FastCGI environments.
 */
function extractBearerToken(): ?string
{
    $authHeader = $_SERVER['HTTP_AUTHORIZATION']
        ?? $_SERVER['REDIRECT_HTTP_AUTHORIZATION']
        ?? null;

    if ($authHeader === null && function_exists('apache_request_headers')) {
        $headers = apache_request_headers();
        foreach ($headers as $key => $value) {
            if (strcasecmp($key, 'Authorization') === 0) {
                $authHeader = $value;
                break;
            }
        }
    }

    if (!is_string($authHeader)) {
        return null;
    }

    if (preg_match('/^\s*Bearer\s+(\S+)\s*$/i', $authHeader, $matches)) {
        return $matches[1];
    }

    return null;
}

/**
 * Verifies the bearer token and returns the authenticated user payload,
 * or sends 401 Unauthorized.
 */
function requireAuthUser(PDO $pdo): array
{
    $token = extractBearerToken();
    if ($token === null) {
        sendJson(401, [
            'success' => false,
            'message' => 'Authentication required. Missing Bearer token.',
        ]);
    }

    $parts = explode('.', $token);
    if (count($parts) !== 3) {
        sendJson(401, [
            'success' => false,
            'message' => 'Invalid authentication token format.',
        ]);
    }

    [$headerB64, $payloadB64, $sigB64] = $parts;
    $expectedSig = base64UrlEncode(hash_hmac('sha256', $headerB64 . '.' . $payloadB64, API_SECRET, true));
    if (!hash_equals($expectedSig, $sigB64)) {
        sendJson(401, [
            'success' => false,
            'message' => 'Invalid authentication token signature.',
        ]);
    }

    $payloadJson = base64UrlDecode($payloadB64);
    $payload = $payloadJson !== null ? json_decode($payloadJson, true) : null;
    if (!is_array($payload) || empty($payload['user_id']) || empty($payload['exp'])) {
        sendJson(401, [
            'success' => false,
            'message' => 'Malformed authentication token.',
        ]);
    }

    if (time() > (int)$payload['exp']) {
        sendJson(401, [
            'success' => false,
            'message' => 'Session expired. Please sign in again.',
        ]);
    }

    // Re-verify user exists in DB and fetch authoritative role.
    $stmt = $pdo->prepare('SELECT user_id, full_name, username, role FROM users WHERE user_id = :user_id LIMIT 1');
    $stmt->execute([':user_id' => (int)$payload['user_id']]);
    $user = $stmt->fetch();

    if (!$user) {
        sendJson(401, [
            'success' => false,
            'message' => 'User account no longer exists.',
        ]);
    }

    return [
        'user_id'   => (int)$user['user_id'],
        'full_name' => (string)$user['full_name'],
        'username'  => (string)$user['username'],
        'role'      => (string)$user['role'],
    ];
}

/**
 * Ensures the signed-in user holds the required role.
 */
function requireRole(array $authUser, string $expectedRole): void
{
    if (($authUser['role'] ?? '') !== $expectedRole) {
        sendJson(403, [
            'success' => false,
            'message' => 'Forbidden: this action requires the ' . $expectedRole . ' role.',
        ]);
    }
}

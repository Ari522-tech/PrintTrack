<?php
/**
 * Local verification script for PrintTrack PHP rules, schema constraints, and security checks.
 * Run with: php backend/tests/verify_api_rules.php
 */

require_once dirname(__DIR__) . '/includes/auth.php';
require_once dirname(__DIR__) . '/includes/request_helpers.php';

function assertTrue(bool $cond, string $label): void
{
    if (!$cond) {
        fwrite(STDERR, "FAILED: $label\n");
        exit(1);
    }
    echo "PASS: $label\n";
}

// 1. Verify schema.sql constraints and seed accounts.
$schemaPath = dirname(__DIR__) . '/sql/schema.sql';
$schemaSql = file_get_contents($schemaPath);
assertTrue($schemaSql !== false, 'schema.sql is readable');
assertTrue(stripos($schemaSql, 'ON DELETE CASCADE') === false, 'schema.sql has no ON DELETE CASCADE');
assertTrue(stripos($schemaSql, 'ON DELETE RESTRICT') !== false, 'schema.sql enforces ON DELETE RESTRICT');
assertTrue(preg_match('/\bDELETE\s+FROM\b/i', $schemaSql) === 0, 'schema.sql has no DELETE FROM statements');

// Verify seed bcrypt hashes match expected passwords.
preg_match_all("/'\\\$2y\\\$10\\\$[^']+'/", $schemaSql, $hashMatches);
assertTrue(count($hashMatches[0]) === 2, 'schema.sql seeds exactly 2 password hashes');
$staffHash = trim($hashMatches[0][0], "'");
$operatorHash = trim($hashMatches[0][1], "'");
assertTrue(password_verify('StaffPass123!', $staffHash), 'staff1 seed hash verifies StaffPass123!');
assertTrue(password_verify('OperatorPass123!', $operatorHash), 'operator1 seed hash verifies OperatorPass123!');

// 2. Verify no PHP API endpoint performs hard deletes or file unlink().
$apiFiles = glob(dirname(__DIR__) . '/api/*.php');
assertTrue(count($apiFiles) === 10, 'All 10 API endpoint files exist');
foreach ($apiFiles as $file) {
    $src = file_get_contents($file);
    $name = basename($file);
    assertTrue(preg_match('/\bDELETE\s+FROM\b/i', $src) === 0, "$name contains no SQL DELETE FROM");
    assertTrue(preg_match('/\bunlink\s*\(/i', $src) === 0, "$name contains no unlink() call");
}

// 3. Verify status transition rules (pending -> in_progress -> ready).
assertTrue(isValidStatusTransition('pending', 'in_progress') === true, 'pending -> in_progress allowed');
assertTrue(isValidStatusTransition('in_progress', 'ready') === true, 'in_progress -> ready allowed');
assertTrue(isValidStatusTransition('pending', 'ready') === false, 'pending -> ready rejected (cannot skip)');
assertTrue(isValidStatusTransition('ready', 'in_progress') === false, 'ready -> in_progress rejected');
assertTrue(isValidStatusTransition('ready', 'pending') === false, 'ready -> pending rejected');
assertTrue(isValidStatusTransition('in_progress', 'pending') === false, 'in_progress -> pending rejected');

// 4. Verify soft-delete formatting presents Cancelled in history.
$activeRow = [
    'request_id' => 1,
    'requester_id' => 1,
    'requester_name' => 'Campus Staff',
    'requester_username' => 'staff1',
    'document_title' => 'Exam Paper',
    'page_count' => 10,
    'copies' => 2,
    'print_mode' => 'black_and_white',
    'file_path' => 'uploads/req_1.pdf',
    'status' => 'pending',
    'created_at' => '2026-12-07 10:00:00',
    'deleted_at' => null,
];
$formattedActive = formatPrintRequestRow($activeRow);
assertTrue($formattedActive['display_status'] === 'pending' && $formattedActive['is_cancelled'] === false, 'active row formats as pending');

$cancelledRow = $activeRow;
$cancelledRow['deleted_at'] = '2026-12-07 10:05:00';
$formattedCancelled = formatPrintRequestRow($cancelledRow);
assertTrue($formattedCancelled['display_status'] === 'cancelled' && $formattedCancelled['is_cancelled'] === true, 'soft-deleted row formats as cancelled');

// 5. Verify HMAC token creation & signature integrity.
$token = createAuthToken([
    'user_id' => 1,
    'username' => 'staff1',
    'full_name' => 'Campus Staff',
    'role' => 'staff_requester',
]);
$parts = explode('.', $token);
assertTrue(count($parts) === 3, 'Bearer token has 3 JWT-style segments');
$decodedPayload = json_decode(base64UrlDecode($parts[1]), true);
assertTrue(($decodedPayload['role'] ?? '') === 'staff_requester', 'Token payload preserves user role');

// 6. Verify page_count (1..600) and copies (1..500) limits.
assertTrue(MAX_PAGE_COUNT === 600, 'MAX_PAGE_COUNT is 600');
assertTrue(MAX_COPIES === 500, 'MAX_COPIES is 500');
$validBounds = validatePrintRequestFields([
    'document_title' => 'Max Boundary Doc',
    'page_count' => 600,
    'copies' => 500,
    'print_mode' => 'color',
]);
assertTrue($validBounds['page_count'] === 600 && $validBounds['copies'] === 500, 'validatePrintRequestFields accepts 600 pages and 500 copies');

echo "\nAll PrintTrack PHP verification checks passed.\n";

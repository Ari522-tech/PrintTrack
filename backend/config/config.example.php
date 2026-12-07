<?php
// Copy this file to config.php and fill in your AwardSpace (or other host) MySQL credentials.
// Do NOT commit config.php with production credentials to a public repository.

if (is_file(__DIR__ . '/config.local.php')) {
    require_once __DIR__ . '/config.local.php';
}

$envHost = getenv('PRINTTRACK_DB_HOST');
$envPort = getenv('PRINTTRACK_DB_PORT');
$envName = getenv('PRINTTRACK_DB_NAME');
$envUser = getenv('PRINTTRACK_DB_USER');
$envPass = getenv('PRINTTRACK_DB_PASS');
$envSecret = getenv('PRINTTRACK_API_SECRET');

if (!defined('DB_HOST')) {
    define('DB_HOST', $envHost !== false ? $envHost : 'fdb1030.awardspace.net');
}
if (!defined('DB_PORT')) {
    define('DB_PORT', $envPort !== false ? $envPort : '3306');
}
if (!defined('DB_NAME')) {
    define('DB_NAME', $envName !== false ? $envName : 'your_database_name');
}
if (!defined('DB_USER')) {
    define('DB_USER', $envUser !== false ? $envUser : 'your_database_user');
}
if (!defined('DB_PASS')) {
    define('DB_PASS', $envPass !== false ? $envPass : ($envHost !== false ? '' : 'your_database_password'));
}

if (!defined('API_SECRET')) {
    define('API_SECRET', $envSecret !== false ? $envSecret : 'replace-with-a-secure-random-64-char-secret-key');
}
if (!defined('TOKEN_TTL_SECONDS')) {
    define('TOKEN_TTL_SECONDS', 86400);
}
if (!defined('UPLOAD_DIR')) {
    define('UPLOAD_DIR', dirname(__DIR__) . DIRECTORY_SEPARATOR . 'uploads');
}
if (!defined('MAX_PDF_BYTES')) {
    define('MAX_PDF_BYTES', 15 * 1024 * 1024);
}

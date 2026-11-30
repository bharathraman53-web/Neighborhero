<?php
declare(strict_types=1);

$rawEnv = strtolower(trim((string)(getenv('APP_ENV') ?: 'development')));
$env = in_array($rawEnv, ['development', 'local', 'testing'], true) ? $rawEnv : 'production';
$isDev = in_array($env, ['development', 'local', 'testing'], true);

// Debug mode and dev OTP echo are strictly disabled in non-development/release configurations
$debug = $isDev && (strtolower((string)(getenv('APP_DEBUG') ?: 'false')) === 'true');
$allowDevOtp = $isDev && (strtolower((string)(getenv('NEIGHBORHERO_ALLOW_DEV_OTP') ?: 'false')) === 'true');

$envCorsOrigins = trim((string)(getenv('CORS_ALLOWED_ORIGINS') ?: ''));
$allowedOrigins = [];
if ($envCorsOrigins !== '') {
    $allowedOrigins = array_values(array_filter(array_map('trim', explode(',', $envCorsOrigins))));
} elseif ($isDev) {
    $allowedOrigins = [
        'http://localhost',
        'http://127.0.0.1',
        'http://10.0.2.2',
    ];
}

return [
    'name' => 'NeighborHero API',
    'env' => $env,
    'debug' => $debug,
    'allow_dev_otp' => $allowDevOtp,
    'timezone' => 'UTC',
    'token_ttl_seconds' => 30 * 24 * 3600, // 30 days
    'rate_limit_per_minute' => 120,
    'cors' => [
        'allowed_origins' => $allowedOrigins,
        'allowed_methods' => ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'OPTIONS'],
        'allowed_headers' => ['Content-Type', 'Authorization', 'X-Requested-With', 'Accept'],
    ],
];

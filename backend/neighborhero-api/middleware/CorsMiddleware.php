<?php
declare(strict_types=1);

namespace NeighborHero\Middleware;

class CorsMiddleware {
    public static function handle(array $config = []): void {
        $allowedOrigins = array_values(array_filter(
            $config['allowed_origins'] ?? [],
            fn($o) => is_string($o) && trim($o) !== '' && trim($o) !== '*'
        ));
        $origin = $_SERVER['HTTP_ORIGIN'] ?? '';

        if ($origin !== '' && in_array($origin, $allowedOrigins, true)) {
            header("Access-Control-Allow-Origin: {$origin}");
            header('Vary: Origin');
        }

        header('Access-Control-Allow-Methods: GET, POST, PUT, PATCH, DELETE, OPTIONS');
        header('Access-Control-Allow-Headers: Content-Type, Authorization, X-Requested-With, Accept');
        header('Access-Control-Max-Age: 86400');

        if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') {
            http_response_code(200);
            exit;
        }
    }
}

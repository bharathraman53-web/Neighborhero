<?php
declare(strict_types=1);

namespace NeighborHero\Services;

class GoogleOAuthService {
    private ?array $serviceAccount = null;
    private ?string $credentialsSource = null;
    private string $tokenUri;
    private int $timeout;

    public function __construct(?string $path = null, ?string $rawJson = null, int $timeout = 5) {
        $this->timeout = $timeout;
        $this->loadCredentials($path, $rawJson);
    }

    private function loadCredentials(?string $path, ?string $rawJson): void {
        $jsonStr = null;

        if ($rawJson !== null && trim($rawJson) !== '') {
            $jsonStr = $rawJson;
            $this->credentialsSource = 'raw_json';
        } else {
            $configPath = $path ?: (getenv('FCM_SERVICE_ACCOUNT_PATH') ?: null);
            if ($configPath === null) {
                // Check default locations outside public web root
                $candidates = [
                    __DIR__ . '/../credentials/firebase_service_account.json',
                    __DIR__ . '/../credentials/firebase_service_account.json.json',
                    __DIR__ . '/../config/firebase_credentials.json',
                ];
                foreach ($candidates as $candidate) {
                    if (file_exists($candidate) && is_readable($candidate)) {
                        $configPath = $candidate;
                        break;
                    }
                }
            }

            if ($configPath && file_exists($configPath) && is_readable($configPath)) {
                $jsonStr = @file_get_contents($configPath) ?: null;
                $this->credentialsSource = realpath($configPath) ?: $configPath;
            }
        }

        if ($jsonStr) {
            $decoded = json_decode($jsonStr, true);
            if (is_array($decoded) && !empty($decoded['client_email']) && !empty($decoded['private_key'])) {
                $this->serviceAccount = $decoded;
            }
        }

        $this->tokenUri = $this->serviceAccount['token_uri'] ?? 'https://oauth2.googleapis.com/token';
    }

    /**
     * Check if a valid service account private key is configured.
     */
    public function isConfigured(): bool {
        return !empty($this->serviceAccount['client_email']) && !empty($this->serviceAccount['private_key']);
    }

    /**
     * Return the source location of credentials (for diagnostic auditing only, never outputs keys).
     */
    public function getCredentialsSource(): ?string {
        return $this->credentialsSource;
    }

    public function getClientEmail(): ?string {
        return $this->serviceAccount['client_email'] ?? null;
    }

    public function getProjectId(): ?string {
        return $this->serviceAccount['project_id'] ?? null;
    }

    /**
     * Retrieve a valid OAuth 2.0 Access Token.
     * Uses disk caching until 5 minutes before expiry.
     */
    public function getAccessToken(): ?string {
        if (!$this->isConfigured()) {
            return null;
        }

        $clientEmail = $this->serviceAccount['client_email'];
        $cacheFile = sys_get_temp_dir() . DIRECTORY_SEPARATOR . 'nh_oauth_' . md5($clientEmail) . '.json';

        // 1. Check cached token
        if (file_exists($cacheFile)) {
            $cached = @json_decode((string)@file_get_contents($cacheFile), true);
            if (is_array($cached) && !empty($cached['access_token']) && isset($cached['expires_at'])) {
                // Buffer of 300 seconds (5 mins) before expiry
                if (time() + 300 < (int)$cached['expires_at']) {
                    return (string)$cached['access_token'];
                }
            }
        }

        // 2. Mint a new RS256 JWT
        $jwt = $this->createRs256Jwt();
        if ($jwt === null) {
            error_log("[GoogleOAuthService] Failed to sign JWT with service account private key.");
            return null;
        }

        // 3. Exchange JWT with Google OAuth2 Token Endpoint
        $ch = curl_init($this->tokenUri);
        $postFields = http_build_query([
            'grant_type' => 'urn:ietf:params:oauth:grant-type:jwt-bearer',
            'assertion' => $jwt,
        ]);

        curl_setopt($ch, CURLOPT_POST, true);
        curl_setopt($ch, CURLOPT_POSTFIELDS, $postFields);
        curl_setopt($ch, CURLOPT_RETURNTRANSFER, true);
        curl_setopt($ch, CURLOPT_HTTPHEADER, ['Content-Type: application/x-www-form-urlencoded']);
        curl_setopt($ch, CURLOPT_TIMEOUT, $this->timeout);

        $response = curl_exec($ch);
        $httpCode = curl_getinfo($ch, CURLINFO_HTTP_CODE);
        $curlError = curl_error($ch);
        curl_close($ch);

        if ($response === false) {
            error_log("[GoogleOAuthService] cURL error exchanging OAuth2 token: " . $curlError);
            return null;
        }

        $decoded = @json_decode($response, true);
        if ($httpCode !== 200 || !is_array($decoded) || empty($decoded['access_token'])) {
            $errDesc = $decoded['error_description'] ?? ($decoded['error'] ?? 'Unknown OAuth error');
            error_log("[GoogleOAuthService] Token exchange returned HTTP {$httpCode}: {$errDesc}");
            return null;
        }

        $accessToken = (string)$decoded['access_token'];
        $expiresIn = (int)($decoded['expires_in'] ?? 3600);

        // Cache token safely
        $cacheData = [
            'access_token' => $accessToken,
            'expires_at' => time() + $expiresIn,
        ];
        @file_put_contents($cacheFile, json_encode($cacheData), LOCK_EX);

        return $accessToken;
    }

    /**
     * Create and sign an RS256 JWT assertion for Google OAuth 2.0.
     */
    public function createRs256Jwt(int $expiresInSeconds = 3600): ?string {
        if (!$this->isConfigured()) {
            return null;
        }

        $header = ['alg' => 'RS256', 'typ' => 'JWT'];
        $now = time();
        $claims = [
            'iss' => $this->serviceAccount['client_email'],
            'sub' => $this->serviceAccount['client_email'],
            'aud' => $this->tokenUri,
            'iat' => $now,
            'exp' => $now + $expiresInSeconds,
            'scope' => 'https://www.googleapis.com/auth/firebase.messaging',
        ];

        $encodedHeader = $this->base64UrlEncode((string)json_encode($header));
        $encodedClaims = $this->base64UrlEncode((string)json_encode($claims));
        $dataToSign = "{$encodedHeader}.{$encodedClaims}";

        $privateKey = $this->serviceAccount['private_key'];
        $signature = '';

        $success = openssl_sign($dataToSign, $signature, $privateKey, OPENSSL_ALGO_SHA256);
        if (!$success) {
            return null;
        }

        $encodedSignature = $this->base64UrlEncode($signature);
        return "{$dataToSign}.{$encodedSignature}";
    }

    public static function base64UrlEncode(string $data): string {
        return rtrim(strtr(base64_encode($data), '+/', '-_'), '=');
    }
}

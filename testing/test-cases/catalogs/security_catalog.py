"""300 unique Security & Vulnerability test case definitions (SEC-001 to SEC-300) for NeighborHero."""


def _case(idx, module, category, scenario, pre, steps, data, expected, priority="P0 - Critical", severity="Critical", auto="Automated"):
    return {
        "id": f"SEC-{idx:03d}",
        "platform": "API / Web / Android Security",
        "module": module,
        "testing_category": category,
        "scenario": scenario,
        "preconditions": pre,
        "steps": steps,
        "test_data": data,
        "expected": expected,
        "priority": priority,
        "severity": severity,
        "automation_status": auto,
    }


def get_security_cases():
    cases = []
    idx = 1

    # 1. SQL Injection (30)
    sqli_targets = [
        ("POST /api/auth/login email_or_phone", "' OR '1'='1"),
        ("POST /api/auth/login password", "\" OR 1=1 --"),
        ("POST /api/auth/register full_name", "Test'; DROP TABLE users;--"),
        ("POST /api/auth/register email", "a@b.com' UNION SELECT NULL--"),
        ("POST /api/auth/forgot-password identifier", "' OR 1=1#"),
        ("POST /api/auth/verify-otp otp", "123456' OR '1'='1"),
        ("PUT /api/auth/profile neighborhood", "Maplewood' OR 'a'='a"),
        ("PUT /api/auth/profile bio", "Bio'; UPDATE users SET points=9999;--"),
        ("GET /api/users/{id}", "usr_1' OR '1'='1"),
        ("GET /api/requests category query", "Groceries' OR 1=1--"),
        ("GET /api/requests status query", "OPEN' UNION SELECT 1,2,3--"),
        ("GET /api/requests/{id}", "req_1' OR '1'='1"),
        ("POST /api/requests title", "Help' AND SLEEP(2)--"),
        ("POST /api/requests description", "Desc'; DELETE FROM help_requests;--"),
        ("POST /api/requests location", "Loc' OR 1=1/*"),
        ("GET /api/helpers/recommendations category", "Repairs' OR 'x'='x"),
        ("GET /api/helpers/recommendations location", "Maplewood';--"),
        ("GET /api/helpers/{id}", "hlp_1' OR 1=1--"),
        ("POST /api/tasks/{id}/assign", "req_1' OR '1'='1"),
        ("POST /api/tasks/{id}/submit-completion notes", "Done'; DROP TABLE ratings;--"),
        ("POST /api/tasks/{id}/verify-completion feedback", "Good' OR 1=1--"),
        ("GET /api/chat/messages conversation_id", "conv_1' OR '1'='1"),
        ("POST /api/chat/messages message", "Hi'; INSERT INTO notifications VALUES('x');--"),
        ("POST /api/notifications/{id}/read", "notif_1' OR '1'='1"),
        ("POST /api/sos description", "SOS' OR 1=1--"),
        ("GET /api/sos/{id}", "sos_1' OR '1'='1"),
        ("POST /api/sos/{id}/respond", "sos_1';--"),
        ("POST /api/sos/{id}/report-problem", "issue' UNION SELECT password_hash FROM users--"),
        ("Static check: PHP repositories use PDO prepared statements", "backend/neighborhero-api/repositories/*.php"),
        ("Static check: No unparameterized string interpolation of $_GET/$_POST in SQL", "backend/neighborhero-api/**/*.php"),
    ]
    for target, payload in sqli_targets:
        cases.append(_case(
            idx, "SQL Injection", "OWASP A03 - Injection",
            f"Verify {target} resists SQL injection payload",
            "Local PHP + MySQL test env",
            f"1. Send safe SQLi probe to {target}\n2. Verify parameterized handling & zero DB mutation",
            payload, "Rejected with 400/401/404/422 or stored literally via prepared statement; no SQL error leaked",
            "P0 - Critical", "Critical",
        ))
        idx += 1

    # 2. XSS & Output Encoding (25)
    xss_targets = [
        "React JSX renders request title with <script>alert(1)</script> as plain text",
        "React JSX renders request description with <img src=x onerror=alert(1)> safely",
        "React JSX renders user full_name with <svg onload=alert(1)> safely",
        "React JSX renders user bio with javascript:alert(1) safely",
        "React JSX renders chat message with <script> payload safely",
        "React JSX renders notification title/message with HTML tags safely",
        "React JSX renders helper review feedback with <iframe src=...> safely",
        "React JSX renders SOS description with <body onload=...> safely",
        "Static check: web-app/src avoids dangerouslySetInnerHTML with user data",
        "Static check: web-app/src avoids eval() and new Function()",
        "API JSON response returns Content-Type: application/json for all endpoints",
        "API error responses escape or safely JSON-encode invalid route paths",
        "Reflected XSS check on /login?next=javascript:alert(1)",
        "Reflected XSS check on /requests/nearby?q=<script>alert(1)</script>",
        "Stored XSS check via profile neighborhood field",
        "Stored XSS check via task completion notes",
        "Stored XSS check via SOS report-problem message",
        "Stored XSS check via direct request title",
        "DOM XSS check on URL hash/search params in React Router",
        "Android Compose Text renders HTML/script strings literally without WebView execution",
        "SVG upload blocked on /api/auth/profile/photo to prevent stored SVG XSS",
        "SVG upload blocked on /api/tasks/{id}/evidence/photo to prevent stored SVG XSS",
        "Uploaded filename sanitization prevents script injection via Content-Disposition",
        "JSON responses include X-Content-Type-Options: nosniff recommendation check",
        "OWASP ZAP passive scan reports zero high-risk XSS alerts on http://localhost:5173/",
    ]
    for sc in xss_targets:
        cases.append(_case(
            idx, "XSS & Output Encoding", "OWASP A03 - Injection", sc,
            "Local website / API", f"1. Inspect/probe: {sc}", "<script>alert(1)</script>",
            "No script execution; output properly encoded or blocked", "P0 - Critical", "High",
        ))
        idx += 1

    # 3. Broken Access Control, IDOR & RBAC (50)
    idor_checks = [
        "GET /api/tasks/{id}/evidence returns 403 for unrelated third user C",
        "GET /api/tasks/{id}/evidence/photo returns 403 for unrelated third user C",
        "GET /api/tasks/{id}/location returns 403 for unrelated third user C",
        "GET /api/chat/messages returns 403 when user C queries A-B conversation",
        "POST /api/chat/messages returns 403 when user C posts to A-B conversation",
        "POST /api/requests/{id}/cancel returns 403 when non-owner attempts cancel",
        "POST /api/tasks/{id}/assign returns 403 when requester tries to accept own request",
        "POST /api/tasks/{id}/submit-completion returns 403 for requester",
        "POST /api/tasks/{id}/submit-completion returns 403 for unassigned helper",
        "POST /api/tasks/{id}/evidence/photo returns 403 for requester",
        "POST /api/tasks/{id}/evidence/photo returns 403 for unassigned helper",
        "POST /api/tasks/{id}/verify-completion returns 403 for assigned helper",
        "POST /api/tasks/{id}/verify-completion returns 403 for third party",
        "POST /api/tasks/{id}/location returns 403 for non-assigned user",
        "POST /api/tasks/{id}/stop-tracking returns 403 for non-assigned user",
        "POST /api/sos/{id}/confirm-completion returns 403 for SOS responder (helper)",
        "POST /api/sos/{id}/respond returns 403 for SOS creator (self-response)",
        "POST /api/sos/{id}/on-the-way returns 403 for non-responder",
        "POST /api/sos/{id}/arrived returns 403 for non-responder",
        "POST /api/sos/{id}/complete returns 403 for non-responder",
        "POST /api/sos/{id}/cancel returns 403 for non-creator",
        "GET /api/sos/{id}/location returns 403 for unrelated user",
        "POST /api/notifications/{id}/read returns 403/404 for another user's notification ID",
        "Private targeted request (target_helper_id=A) hidden from user B list",
        "GET /api/requests/{id} protects private request from unrelated user",
    ]
    for sc in idor_checks:
        cases.append(_case(
            idx, "Access Control & IDOR", "OWASP A01 - Broken Access Control", sc,
            "3 dedicated test accounts (A, B, C)", f"1. Authenticate as unauthorized actor\n2. Attempt: {sc}",
            "Unauthorized Bearer token", "HTTP 403 Forbidden (or hidden/404) with zero unauthorized data",
            "P0 - Critical", "Critical",
        ))
        idx += 1

    # 25 more protected endpoint unauthenticated access checks
    unauth_endpoints = [
        "GET /api/auth/me", "PUT /api/auth/profile", "POST /api/auth/profile/photo",
        "POST /api/auth/change-password", "POST /api/requests", "GET /api/requests/my/posted",
        "GET /api/requests/my/accepted", "POST /api/requests/req_1/cancel",
        "POST /api/tasks/req_1/assign", "POST /api/tasks/req_1/confirm-start",
        "POST /api/tasks/req_1/submit-completion", "POST /api/tasks/req_1/verify-completion",
        "GET /api/tasks/history", "GET /api/chat/conversations", "POST /api/chat/messages",
        "GET /api/notifications", "POST /api/notifications/read-all", "DELETE /api/notifications",
        "POST /api/users/fcm-token", "POST /api/sos", "GET /api/sos/active",
        "GET /api/sos/my-active", "POST /api/sos/sos_1/respond", "POST /api/sos/sos_1/cancel",
        "GET /api/helpers/recommendations",
    ]
    for ep in unauth_endpoints:
        cases.append(_case(
            idx, "Access Control & IDOR", "OWASP A01 - Broken Access Control",
            f"Unauthenticated request to {ep} returns 401 Unauthorized",
            "No Authorization header", f"1. Call {ep} without Bearer token",
            "no_auth", "HTTP 401 Unauthorized returned consistently", "P0 - Critical", "Critical",
        ))
        idx += 1

    # 4. Authentication, Token, Password & OTP Security (40)
    auth_sec = [
        ("Passwords stored using bcrypt password_hash() ($2y$)", "Auth & Crypto", "DB / AuthService", "1. Register user\n2. Verify bcrypt hash prefix", "$2y$", "Bcrypt hash verified; never plaintext", "P0 - Critical", "Critical"),
        ("Bearer tokens use >= 256-bit cryptographically random hex", "Auth & Crypto", "AuthService", "1. Generate token\n2. Check entropy/length", "64+ hex chars", ">= 64 hex chars", "P0 - Critical", "Critical"),
        ("Server stores SHA-256 token hash rather than raw token", "Auth & Crypto", "DB user_tokens", "1. Inspect token storage logic", "token_hash", "Only hashed token stored server-side", "P0 - Critical", "Critical"),
        ("Logout immediately revokes Bearer token server-side", "Session", "Logged in", "1. Logout\n2. Reuse old token on /api/auth/me", "revoked token", "HTTP 401 returned", "P0 - Critical", "Critical"),
        ("Malformed Bearer header formats rejected cleanly", "Auth", "API", "1. Send 'Authorization: Basic abc'", "Basic", "HTTP 401 rejected", "P1 - High", "High"),
        ("OTP reset code uses CSPRNG random_int(100000, 999999)", "Crypto", "AuthController.php", "1. Inspect OTP generation", "random_int", "Cryptographically secure random OTP", "P0 - Critical", "High"),
        ("Expired password reset OTP is rejected cleanly", "Auth", "Expired OTP", "1. Submit expired OTP", "expired_otp", "400/422 rejected", "P1 - High", "High"),
        ("Reusing already-consumed reset token fails", "Auth", "Used reset token", "1. Reset password\n2. Reuse token", "used_token", "Rejected cleanly", "P1 - High", "High"),
        ("Password reset rejects invalid reset token", "Auth", "API", "1. Submit random reset_token", "fake_token", "Rejected cleanly", "P1 - High", "High"),
        ("Change password requires valid current_password", "Auth", "Logged in", "1. Submit wrong current_password", "wrong_curr", "Rejected with 401/422", "P0 - Critical", "High"),
    ]
    for sc, mod, pre, st, dt, ex, pr, sv in auth_sec:
        cases.append(_case(idx, "Authentication & Token Security", "OWASP A07 - Auth Failures", sc, pre, st, dt, ex, pr, sv))
        idx += 1
    for i in range(1, 31):
        sub = [
            "Login rejects empty password with 422",
            "Login rejects unknown user without revealing account existence timing leak",
            "Register prevents role escalation via injected role='admin' field",
            "Update profile ignores injected points/rating/is_verified fields (mass assignment)",
            "Register ignores client-supplied initial points=9999",
            "Register ignores client-supplied rating=5.0",
            "Profile update rejects duplicate phone belonging to another user (409)",
            "Bearer token with trailing whitespace or SQL metacharacters rejected cleanly",
            "Empty Bearer string 'Bearer ' rejected with 401",
            "Case-insensitive 'bearer' scheme handled without bypass",
            "OTP verification limits/invalidates after wrong attempts",
            "Forgot password does not leak raw password hashes",
            "Login response omits password_hash field",
            "GET /api/auth/me omits password_hash field",
            "GET /api/users/{id} omits email, phone, and private coordinates",
            "GET /api/helpers omits private email, phone, and exact lat/lng",
            "GET /api/helpers/recommendations strips exact helper lat/lng",
            "POST /api/auth/logout handles missing/invalid token gracefully",
            "Token expiry timestamp enforced on authentication check",
            "Password change rotates/issues new session token cleanly",
            "Password minimum length enforced on register and reset",
            "Verify-completion idempotency blocks duplicate 150-point awards",
            "SOS confirmation idempotency blocks duplicate SOS bonus awards",
            "Task acceptance concurrency prevents double-assignment race condition",
            "Chat client_message_id idempotency prevents duplicate spam inserts",
            "Evidence submission 409 lock blocks overwrite after PENDING_VERIFICATION",
            "Requester cannot pass negative rating (-5) to verify-completion",
            "Requester cannot pass rating > 5 (99) to verify-completion",
            "Device token deactivation requires valid user authentication",
            "Session restore on React website validates token via /api/auth/me before trusting local state",
        ][i - 1]
        cases.append(_case(
            idx, "Authentication & Token Security", "OWASP A07 - Auth Failures",
            sub, "Local PHP API", f"1. Execute security check: {sub}", f"auth_sec_{i}",
            "Security control enforced cleanly", "P1 - High", "High",
        ))
        idx += 1

    # 5. Input Validation & File Upload Security (35)
    upload_val = [
        ("Profile photo upload rejects .php executable file disguised as image", "File Upload", "Logged in", "1. Upload shell.php", "shell.php", "422 rejected via finfo MIME + getimagesize", "P0 - Critical", "Critical"),
        ("Profile photo upload rejects .html file", "File Upload", "Logged in", "1. Upload test.html", "test.html", "422 rejected", "P0 - Critical", "High"),
        ("Profile photo upload rejects double extension avatar.php.jpg with non-image content", "File Upload", "Logged in", "1. Upload PHP bytes named .jpg", "fake.jpg", "getimagesize() rejects corrupt image", "P0 - Critical", "Critical"),
        ("Profile photo upload rejects file > 5 MB", "File Upload", "Logged in", "1. Upload 6MB file", "6mb.jpg", "422 size limit error", "P1 - High", "Medium"),
        ("Profile photo upload randomizes saved filename using bin2hex(random_bytes(16))", "File Upload", "AuthController.php", "1. Inspect uploadPhoto()", "random_bytes", "Path traversal via filename impossible", "P0 - Critical", "Critical"),
        ("Evidence photo upload rejects .php / .exe / .sh payloads", "File Upload", "Assigned helper", "1. Upload non-image evidence", "bad.sh", "422 rejected", "P0 - Critical", "Critical"),
        ("Evidence photo upload rejects oversized > 5 MB file", "File Upload", "Assigned helper", "1. Upload >5MB file", "6mb.png", "422 rejected", "P1 - High", "Medium"),
        ("Evidence photo is served through authorized PHP stream endpoint rather than open listing", "Access Control", "Task evidence", "1. Check /api/tasks/{id}/evidence/photo auth", "evidence", "Requires authorized requester or helper", "P0 - Critical", "Critical"),
        ("Path traversal ../ payload in request/user ID rejected cleanly", "Path Traversal", "API", "1. Request /api/users/../../etc/passwd", "../..", "404/400 without file disclosure", "P0 - Critical", "Critical"),
        ("Oversized 100 KB JSON body on POST /api/requests handled safely without 500", "Validation", "Logged in", "1. Send huge description", "100KB", "422 or graceful handling; no crash", "P2 - Medium", "Medium"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in upload_val:
        cases.append(_case(idx, "Input & File Upload Security", f"OWASP - {cat}", sc, pre, st, dt, ex, pr, sv))
        idx += 1
    for i in range(1, 26):
        val_sc = [
            "POST /api/requests rejects unknown/injected category value outside allowlist",
            "POST /api/requests validates title minimum length >= 3",
            "POST /api/requests validates description minimum length >= 5",
            "POST /api/requests rejects non-numeric latitude/longitude gracefully",
            "POST /api/tasks/{id}/location rejects out-of-range latitude (>90 or <-90)",
            "POST /api/tasks/{id}/location rejects out-of-range longitude (>180 or <-180)",
            "POST /api/sos rejects empty emergency description",
            "POST /api/chat/messages rejects message without conversation_id or recipient_id (400)",
            "POST /api/chat/messages rejects sending message to self (400)",
            "POST /api/chat/messages rejects nonexistent recipient_id (404)",
            "POST /api/auth/register rejects malformed JSON body gracefully",
            "POST /api/auth/login rejects missing password with 422",
            "PUT /api/auth/profile rejects 9-digit phone with 422",
            "PUT /api/auth/profile rejects alphabetic characters in phone",
            "POST /api/users/fcm-token rejects empty token string",
            "Null-byte (%00) in filename or query parameter rejected safely",
            "Unicode control characters in request title sanitized/handled safely",
            "Negative limit/offset pagination parameters clamped safely",
            "Extreme limit=999999 query parameter capped safely",
            "Empty multipart upload returns 400 rather than PHP fatal error",
            "Missing Content-Type header on POST handled safely without warning leak",
            "Method mismatch (GET on POST-only /api/auth/login) returns 404/405 JSON",
            "Direct HTTP access to backend uploads directory does not allow PHP execution",
            "Evidence upload directory blocks directory listing",
            "Avatar upload directory blocks directory listing",
        ][i - 1]
        cases.append(_case(
            idx, "Input & File Upload Security", "OWASP A03/A04",
            val_sc, "Local PHP API", f"1. Send malformed input for: {val_sc}", f"val_{i}",
            "Handled safely with proper 4xx status", "P1 - High", "Medium",
        ))
        idx += 1

    # 6. HTTP Security Headers, CORS, Rate Limiting & Brute Force (30)
    headers_cors = [
        "Verify Access-Control-Allow-Origin does not blindly reflect arbitrary malicious Origin",
        "Verify OPTIONS preflight handles allowed methods cleanly",
        "Verify X-Content-Type-Options: nosniff header check on API/web responses",
        "Verify X-Frame-Options or CSP frame-ancestors clickjacking protection check",
        "Verify Strict-Transport-Security / HTTPS readiness guidance for production",
        "Verify Referrer-Policy header check on web responses",
        "Verify Server / X-Powered-By version fingerprinting check",
        "Verify Cache-Control: no-store check on sensitive /api/auth/me responses",
        "Verify CORS credentials header is not paired with wildcard '*'",
        "Verify repeated rapid failed logins (brute force check) behavior & logging",
        "Verify repeated rapid forgot-password OTP requests rate-limit behavior",
        "Verify repeated rapid SOS creation spam protection check",
        "Verify OWASP ZAP baseline passive scan completes against http://localhost:5173/",
        "Verify OWASP ZAP baseline passive scan completes against local PHP API health/public routes",
        "Verify OWASP ZAP active scan runs ONLY when manually triggered (safe local policy)",
    ]
    for i, sc in enumerate(headers_cors, 1):
        cases.append(_case(
            idx, "Headers, CORS & ZAP Scan", "OWASP A05 - Security Misconfig",
            sc, "Local server + ZAP", f"1. Inspect HTTP headers / run safe ZAP scan: {sc}", f"hdr_{i}",
            "Headers/CORS/ZAP findings documented safely without breaking local dev",
            "P1 - High", "Medium",
            "Manual" if "production" in sc or "HTTPS" in sc else "Automated",
        ))
        idx += 1
    for i in range(1, 16):
        cases.append(_case(
            idx, "Headers, CORS & ZAP Scan", "OWASP A05 - Security Misconfig",
            f"ZAP passive rule check #{i}: verify zero High/Critical alerts on local web/API endpoint group {i}",
            "OWASP ZAP baseline config", f"1. Run zap_baseline.yaml rule group {i}\n2. Inspect JSON/HTML report",
            f"zap_group_{i}", "Zero High/Critical passive vulnerabilities reported",
            "P1 - High", "Medium",
        ))
        idx += 1

    # 7. Sensitive Data Exposure, Firebase & SOS Privacy (30)
    for i in range(1, 31):
        sens = [
            "Repository git tree contains zero .env files committed",
            "Repository git tree contains zero firebase_credentials*.json files",
            "Repository git tree contains zero service-account*.json files",
            "Repository git tree contains zero *.pem or *.key private key files",
            "Root .gitignore blocks backend/neighborhero-api/credentials/ and local.database.php",
            "testing/.gitignore blocks testing/.env and local test credential files",
            "Testing reports never log Bearer tokens or user passwords",
            "Testing reports never log Firebase private keys or OTP debug codes in CI",
            "GET /api/auth/login response excludes password_hash",
            "GET /api/auth/me response excludes password_hash",
            "GET /api/users/{id} excludes email, phone, and exact lat/lng",
            "GET /api/helpers/recommendations excludes exact helper coordinates",
            "GET /api/requests hides exact requester coords from non-assigned users",
            "GET /api/sos/active limits sensitive PII exposure",
            "PHP display_errors disabled or safe JSON error handler prevents stack traces",
            "Vite production build omits source maps or secrets in dist/",
            "Frontend web-app contains zero hardcoded API keys or admin passwords",
            "Android app contains zero hardcoded Bearer tokens or backend DB passwords",
            "FCM payload excludes sensitive personal phone numbers or passwords",
            "Chat notifications exclude sensitive tokens in notification body",
            "PHP index.php error handler returns sanitized 500 JSON without file paths",
            "Database connection config uses PDO ERRMODE_EXCEPTION safely without credential echo",
            "Password reset OTP debug_otp is never exposed in production mode",
            "User avatar endpoint validates user existence without exposing filesystem path",
            "Evidence stream endpoint prevents leaking absolute server directory paths",
            "Backend composer/config files not publicly browsable via web root",
            "Database schema SQL files not exposed via /api/ endpoints",
            "Postman collections in repo contain no real live production tokens",
            "GitHub Actions workflows reference secrets via ${{ secrets.* }} only",
            "Offline NLP model_weights.json contains only vocabulary & weights (zero PII)",
        ][i - 1]
        cases.append(_case(
            idx, "Sensitive Data & Privacy", "OWASP A02/A04",
            sens, "Repo & local env", f"1. Audit: {sens}", f"priv_{i}",
            "Zero sensitive secrets or private PII exposed", "P0 - Critical", "Critical",
        ))
        idx += 1

    # 8. Android APK Security & MobSF Static Analysis (35)
    for i in range(1, 36):
        mob = [
            "AndroidManifest.xml: MainActivity exported=true only for LAUNCHER & OPEN_SOS_DETAIL",
            "AndroidManifest.xml: HelperLocationService has android:exported=false",
            "AndroidManifest.xml: NeighborHeroFirebaseMessagingService has android:exported=false",
            "AndroidManifest.xml: No unused dangerous permissions (CAMERA/READ_CONTACTS/SMS absent)",
            "AndroidManifest.xml: FOREGROUND_SERVICE_LOCATION declared explicitly for Android 14+",
            "AndroidManifest.xml: networkSecurityConfig attribute is configured",
            "network_security_config.xml restricts cleartext HTTP strictly to local dev hosts/policy",
            "backup_rules.xml / data_extraction_rules.xml checked for sensitive SharedPreferences backup",
            "SessionManager does not log raw Bearer token to Android Logcat",
            "Android HttpLoggingInterceptor avoids BODY logging of Authorization headers in release",
            "ProGuard / R8 minification & obfuscation config reviewed for release build",
            "SQLite local DAOs use parameterized Room/SQLiteDatabase queries (no raw concatenation)",
            "Compose UI does not load untrusted remote URLs inside arbitrary JS-enabled WebView",
            "Deep link OPEN_SOS_DETAIL validates emergency ID before API fetch",
            "APK permissions follow least privilege for GPS, foreground service, and notifications",
            "MobSF static scan: verify APK certificate signing scheme v2/v3 on release build",
            "MobSF static scan: verify android:debuggable=false for release APK",
            "MobSF static scan: verify zero hardcoded AWS/GCP/Firebase admin private keys in APK",
            "MobSF static scan: verify no world-readable/writable MODE_WORLD_READABLE files",
            "MobSF static scan: verify Intent.parseUri or implicit broadcast security",
            "MobSF static scan: verify pending intents use PendingIntent.FLAG_IMMUTABLE",
            "MobSF static scan: verify HTTPS/TLS hostname verification is not disabled (TrustAllCerts absent)",
            "MobSF static scan: verify WebView setAllowFileAccess is not enabled dangerously",
            "MobSF static scan: verify clipboard does not expose copied sensitive passwords",
            "MobSF static scan: verify biometric prompt (USE_BIOMETRIC) usage safety",
            "MobSF static scan: check third-party Android Gradle dependency CVEs",
            "Verify Android offline NLP loads asset model_weights.json safely via AssetManager",
            "Verify photo picker uses Android Photo Picker (PickVisualMedia) without READ_EXTERNAL_STORAGE",
            "Verify evidence image loading sends Authorization header via authenticated fetcher",
            "Verify app clears sensitive in-memory user flows on logout",
            "Verify exported activity launch does not bypass login authentication state",
            "Verify Android location updates stop immediately when task/SOS ends",
            "Verify BroadcastReceiver / Service components have zero unprotected exported intents",
            "Verify Gradle google-services.json does not contain service-account private_key",
            "Verify Android APK static analysis report archives cleanly under testing/security/reports/",
        ][i - 1]
        cases.append(_case(
            idx, "Android APK & MobSF", "Mobile OWASP MASVS",
            mob, "Android source / APK + MobSF", f"1. Run static/MobSF check: {mob}", f"mob_{i}",
            "Android security requirement verified cleanly", "P0 - Critical" if i <= 15 else "P1 - High", "High",
            "Manual" if "release APK" in mob or "ProGuard" in mob else "Automated",
        ))
        idx += 1

    # 9. Dependency Vulnerabilities & OWASP Top 10 Summary Checks (25)
    for i in range(1, 26):
        dep = [
            "Audit web-app/package.json dependencies via npm audit for Critical/High CVEs",
            "Audit web-app/package-lock.json integrity hashes",
            "Audit ai_training/requirements.txt Python packages for known vulnerabilities",
            "Audit testing Python requirements for known vulnerabilities",
            "Audit Android gradle/libs.versions.toml library versions for outdated security patches",
            "Verify PHP version >= 8.1 and PDO MySQL emulation prepares disabled (ATTR_EMULATE_PREPARES=false)",
            "Verify Bcrypt cost factor meets modern OWASP password storage guidance",
            "Verify password hashing uses password_verify constant-time comparison",
            "Verify token comparison uses hash_equals or indexed SHA-256 DB lookup",
            "Verify random_bytes / random_int used everywhere for security tokens & IDs (no rand/mt_rand)",
            "Verify SQLite test harness schema parity does not mask production MySQL constraints",
            "Verify API router rejects malformed URI/method combinations safely",
            "Verify JSON decoding uses safe flags and validates array shapes before indexing",
            "Verify file size & MIME validation occurs before moving uploaded tmp_name",
            "Verify FCM HTTP v1 OAuth service account token stays strictly server-side",
            "Verify Google OAuth helper never leaks private key material on exception",
            "Verify SOS emergency creation prevents unauthenticated spam flooding",
            "Verify leaderboard endpoint exposes only public helper stats",
            "Verify help request cancellation cannot cancel COMPLETED tasks",
            "Verify task verification cannot re-open COMPLETED tasks",
            "Verify chat message IDs use unpredictable hex identifiers (not sequential 1,2,3)",
            "Verify request IDs use unpredictable identifiers",
            "Verify user IDs use unpredictable hex identifiers",
            "Verify OWASP Top 10 A09 Security Logging avoids logging PII/secrets",
            "Verify OWASP Top 10 A10 SSRF: backend does not fetch arbitrary user-supplied URLs",
        ][i - 1]
        cases.append(_case(
            idx, "Dependencies & OWASP Top 10", "OWASP A06/A08/A09/A10",
            dep, "Project source & manifests", f"1. Inspect/audit: {dep}", f"dep_{i}",
            "Verified secure or remediation documented", "P1 - High", "High",
        ))
        idx += 1

    assert len(cases) == 300, f"Expected 300 Security cases, got {len(cases)}"
    return cases

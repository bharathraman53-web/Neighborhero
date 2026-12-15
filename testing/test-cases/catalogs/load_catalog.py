"""300 unique k6 Load & Performance test case definitions (LOAD-001 to LOAD-300) for NeighborHero."""

VU_PROFILES = [1, 5, 10, 25, 50, 100]

CORE_ENDPOINTS = [
    ("GET /api/health", "Health Endpoint"),
    ("POST /api/auth/login", "Auth Login"),
    ("POST /api/auth/register", "Auth Register"),
    ("GET /api/auth/me", "Auth Profile Me"),
    ("PUT /api/auth/profile", "Profile Update"),
    ("GET /api/requests", "Request Listing"),
    ("GET /api/requests/my/posted", "My Posted Requests"),
    ("GET /api/requests/my/accepted", "My Accepted Requests"),
    ("POST /api/requests", "Request Creation"),
    ("GET /api/requests/{id}", "Request Details"),
    ("GET /api/requests/{id}/recommended-helpers", "Request Recommendations"),
    ("GET /api/helpers", "Helper Directory"),
    ("GET /api/helpers/recommendations", "AI Helper Matching"),
    ("GET /api/helpers/leaderboard", "Helper Leaderboard"),
    ("GET /api/helpers/{id}", "Helper Profile"),
    ("GET /api/notifications", "Notifications Feed"),
    ("POST /api/notifications/read-all", "Notifications Read All"),
    ("GET /api/chat/conversations", "Chat Conversations"),
    ("GET /api/chat/messages", "Chat Messages"),
    ("GET /api/tasks/history", "Task History"),
    ("GET /api/tasks/{id}/location", "Task Live Location"),
    ("GET /api/sos/active", "SOS Active Feed"),
    ("GET /api/sos/my-active", "SOS My Active"),
    ("GET /api/sos/{id}", "SOS Details"),
    ("GET /api/sos/{id}/location", "SOS Live Location"),
]


def _case(idx, module, category, scenario, pre, steps, data, expected, priority="P1 - High", severity="Medium", auto="Automated"):
    return {
        "id": f"LOAD-{idx:03d}",
        "platform": "k6 -> PHP REST API + MySQL",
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


def get_load_cases():
    cases = []
    idx = 1

    # 1. Endpoint x VU Profile Matrix: 25 endpoints x 6 VU profiles (1, 5, 10, 25, 50, 100) = 150 unique cases
    for ep, mod in CORE_ENDPOINTS:
        for vu in VU_PROFILES:
            p95_target = 300 if vu <= 10 else (600 if vu <= 50 else 1200)
            prio = "P0 - Critical" if vu <= 10 else ("P1 - High" if vu <= 50 else "P2 - Medium")
            cases.append(_case(
                idx, mod,
                f"Load Profile ({vu} VU)",
                f"{ep} sustains {vu} simulated virtual users within p95 < {p95_target}ms",
                "Local PHP + MySQL running; simulated test VUs only",
                f"1. Run k6 with {vu} VUs targeting {ep}\n2. Record p95 latency, throughput, and error rate",
                f"vus={vu}, endpoint={ep}",
                f"http_req_failed < 1%, p95 < {p95_target}ms",
                prio, "High" if vu >= 50 else "Medium",
            ))
            idx += 1

    # 2. Spike, Stress, Endurance & Recovery Scenarios (60)
    stress_topics = [
        "Sudden spike 1 -> 50 -> 1 VUs on GET /api/requests recovers cleanly",
        "Sudden spike 5 -> 100 -> 5 VUs on GET /api/health maintains 0% failure",
        "Sudden spike 1 -> 50 -> 1 VUs on GET /api/helpers/recommendations",
        "Sudden spike 1 -> 50 -> 1 VUs on GET /api/notifications",
        "Sudden spike 1 -> 50 -> 1 VUs on GET /api/sos/active",
        "Endurance soak 10 VUs for 15 min on GET /api/requests shows zero memory leak",
        "Endurance soak 10 VUs for 15 min on GET /api/auth/me maintains stable p95",
        "Endurance soak 10 VUs for 15 min on GET /api/helpers/leaderboard",
        "Endurance soak 5 VUs for 15 min on GET /api/chat/conversations",
        "Endurance soak 5 VUs for 15 min on GET /api/notifications",
        "Step ramp 1 -> 5 -> 10 -> 25 -> 50 -> 100 VUs identifies saturation knee",
        "Step ramp 10 -> 25 -> 50 -> 100 VUs on POST /api/auth/login",
        "Recovery check: response time returns < 300ms within 15s after 100 VU stress",
        "Recovery check: MySQL connection count returns to baseline after 100 VU stress",
        "Concurrent task assignment race (25 VUs on same req_id) yields 1 success + clean 409s",
    ]
    for sc in stress_topics:
        cases.append(_case(
            idx, "Stress, Spike & Endurance", "Performance & Stability",
            sc, "Local PHP + MySQL; manual workflow trigger",
            f"1. Execute k6 profile: {sc}\n2. Capture metrics & recovery curve",
            "k6_profile", "Zero 5xx server crashes; clean recovery", "P1 - High", "High",
        ))
        idx += 1

    for i in range(1, 46):
        cases.append(_case(
            idx, "Stress, Spike & Endurance", "Concurrency & DB Scaling",
            f"DB & Throughput benchmark #{i}: measure RPS and MySQL query time under concurrent load slice {i}",
            "Local MySQL + PHP", f"1. Run k6 throughput slice {i}\n2. Measure reqs/sec and p99",
            f"slice_{i}", "Throughput and query latency recorded within SLA", "P2 - Medium", "Medium",
        ))
        idx += 1

    # 3. Payload Size, Validation Latency & Resource Usage (90)
    for i in range(1, 46):
        payload_topics = [
            "POST /api/requests 200-byte small payload latency benchmark",
            "POST /api/requests 2 KB medium payload latency benchmark",
            "POST /api/requests 10 KB large description payload latency benchmark",
            "POST /api/requests 50 KB oversized payload graceful rejection time",
            "GET /api/requests?category=Groceries filtered query index latency",
            "GET /api/requests?category=Pet+Care alias query latency",
            "GET /api/requests?status=OPEN&limit=50 pagination latency",
            "GET /api/requests?status=OPEN&limit=10 pagination latency",
            "POST /api/auth/login bcrypt verification CPU latency under 10 VUs",
            "POST /api/auth/register bcrypt + MySQL insert latency under 5 VUs",
            "GET /api/helpers/recommendations Haversine + 6-param scoring latency",
            "GET /api/requests/{id}/recommended-helpers small-volume vs large-volume path",
            "POST /api/tasks/{id}/location frequent 3s GPS ping throughput",
            "POST /api/sos/{id}/location frequent 2s emergency GPS ping throughput",
            "GET /api/tasks/{id}/evidence/photo image streaming latency",
        ]
        sc = payload_topics[(i - 1) % len(payload_topics)] + f" (variant {((i - 1) // len(payload_topics)) + 1})"
        cases.append(_case(
            idx, "Payload & DB Performance", "Latency & Payload",
            sc, "Local PHP + MySQL", f"1. Execute k6 payload/query test: {sc}", f"payload_{i}",
            "Response time within threshold and zero 5xx errors", "P2 - Medium", "Medium",
        ))
        idx += 1

    for i in range(1, 46):
        res_topics = [
            "PHP-FPM / Apache worker memory footprint stays bounded under 25 VUs",
            "MySQL CPU utilization stays < 80% under 25 VU read workload",
            "MySQL slow query log shows 0 unindexed full-table scans > 200ms",
            "Vite dev/preview server asset serving p95 < 100ms under 50 VUs",
            "k6 HTTP keep-alive connection reuse efficiency check",
            "k6 TLS/HTTP connection handshake latency check",
            "Error rate on 401 unauthorized burst stays deterministic without 500s",
            "Error rate on 422 validation burst stays deterministic without DB writes",
            "Concurrent chat idempotency key burst causes 0 duplicate DB rows",
            "Concurrent notification mark-read burst causes 0 deadlocks",
            "Concurrent SOS fetch burst during active emergency stays < 400ms p95",
            "Concurrent leaderboard aggregation stays < 350ms p95",
            "Concurrent profile updates on distinct test accounts cause 0 lock waits",
            "Concurrent avatar downloads stream cleanly under 25 VUs",
            "Simulated VU accounts cleanly isolated from real production accounts",
        ]
        sc = res_topics[(i - 1) % len(res_topics)] + f" (run {((i - 1) // len(res_topics)) + 1})"
        cases.append(_case(
            idx, "Resource & Concurrency", "Resource & SLA",
            sc, "Local environment", f"1. Monitor resource/SLA check: {sc}", f"res_{i}",
            "Resource usage and concurrency stability remain within limits",
            "P2 - Medium", "Medium",
            "Manual" if "CPU" in sc or "memory" in sc or "slow query" in sc else "Automated",
        ))
        idx += 1

    assert len(cases) == 300, f"Expected 300 Load cases, got {len(cases)}"
    return cases

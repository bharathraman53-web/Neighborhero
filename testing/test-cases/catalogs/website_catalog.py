"""300 unique Website Selenium test case definitions (WEB-001 to WEB-300) for NeighborHero."""

CATEGORIES_10 = [
    "Groceries", "Repairs", "Medical", "Transport", "Pet Care",
    "Tech Help", "Tutoring", "Moving", "Yardwork", "Other",
]


def _case(idx, module, category, scenario, pre, steps, data, expected, priority="P1 - High", severity="High", auto="Automated"):
    return {
        "id": f"WEB-{idx:03d}",
        "platform": "React Website (http://localhost:5173/)",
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


def get_website_cases():
    cases = []
    idx = 1

    # 1. Launch, Routing & Auth Guards (25)
    routing = [
        ("Website root URL http://localhost:5173/ loads without console or 404 errors", "Functional", "Vite dev server running", "1. Open http://localhost:5173/", "/", "Page renders cleanly with zero uncaught errors", "P0 - Critical", "Critical"),
        ("Unauthenticated visit to /home redirects to /login", "Security", "No Bearer token", "1. Navigate to /home", "/home", "Redirected to /login", "P0 - Critical", "Critical"),
        ("Unauthenticated visit to /requests/new redirects to /login", "Security", "No Bearer token", "1. Navigate to /requests/new", "/requests/new", "Redirected to /login", "P0 - Critical", "Critical"),
        ("Unauthenticated visit to /profile redirects to /login", "Security", "No Bearer token", "1. Navigate to /profile", "/profile", "Redirected to /login", "P0 - Critical", "Critical"),
        ("Unauthenticated visit to /sos redirects to /login", "Security", "No Bearer token", "1. Navigate to /sos", "/sos", "Redirected to /login", "P0 - Critical", "Critical"),
        ("Unauthenticated visit to /messages redirects to /login", "Security", "No Bearer token", "1. Navigate to /messages", "/messages", "Redirected to /login", "P0 - Critical", "Critical"),
        ("Unauthenticated visit to /notifications redirects to /login", "Security", "No Bearer token", "1. Navigate to /notifications", "/notifications", "Redirected to /login", "P0 - Critical", "Critical"),
        ("Unauthenticated visit to /tasks/accepted redirects to /login", "Security", "No Bearer token", "1. Navigate to /tasks/accepted", "/tasks/accepted", "Redirected to /login", "P0 - Critical", "Critical"),
        ("Unauthenticated visit to /requests/mine redirects to /login", "Security", "No Bearer token", "1. Navigate to /requests/mine", "/requests/mine", "Redirected to /login", "P0 - Critical", "Critical"),
        ("Unauthenticated visit to /helpers/recommended redirects to /login", "Security", "No Bearer token", "1. Navigate to /helpers/recommended", "/helpers/recommended", "Redirected to /login", "P0 - Critical", "Critical"),
        ("Unauthenticated visit to /settings redirects to /login", "Security", "No Bearer token", "1. Navigate to /settings", "/settings", "Redirected to /login", "P0 - Critical", "Critical"),
        ("Guest routes /welcome, /onboarding, /login, /register accessible when logged out", "Functional", "Logged out", "1. Visit each guest route", "guest routes", "Each route renders without redirect loop", "P1 - High", "Medium"),
        ("Authenticated visit to /login redirects to /home", "Functional", "Logged in", "1. Navigate to /login", "/login", "GuestOnlyRoute redirects to /home", "P1 - High", "Medium"),
        ("Authenticated visit to /register redirects to /home", "Functional", "Logged in", "1. Navigate to /register", "/register", "GuestOnlyRoute redirects to /home", "P1 - High", "Medium"),
        ("Authenticated visit to / resolves to /home unified dashboard", "Functional", "Logged in", "1. Navigate to /", "/", "RootRedirect navigates to /home", "P1 - High", "Medium"),
        ("Unknown wildcard route displays friendly fallback/redirect without blank screen", "Resilience", "Any state", "1. Navigate to /nonexistent-page-xyz", "/nonexistent", "Handled gracefully without crash", "P2 - Medium", "Low"),
        ("Lazy-loaded route Suspense spinner renders cleanly during chunk fetch", "UI", "Slow network", "1. Navigate to /leaderboard", "/leaderboard", "Loading indicator displays briefly then renders page", "P2 - Medium", "Low"),
        ("Document title reflects NeighborHero branding", "UI", "Any page", "1. Inspect document.title", "title", "Contains NeighborHero", "P3 - Low", "Low"),
        ("Vite API proxy forwards /api/health to PHP backend", "Integration", "Vite + PHP running", "1. Fetch /api/health via browser origin", "/api/health", "HTTP 200 JSON healthy response", "P0 - Critical", "Critical"),
        ("Browser Back and Forward navigation buttons update routes accurately", "Navigation", "Logged in", "1. Visit /home -> /profile -> Back -> Forward", "history", "Routes transition cleanly", "P2 - Medium", "Low"),
        ("Direct deep URL /requests/:id loads request details when authenticated", "Navigation", "Valid req_id", "1. Open /requests/{id}", "req_id", "Request detail page renders", "P1 - High", "High"),
        ("Direct deep URL /helpers/:id loads helper profile when authenticated", "Navigation", "Valid helper_id", "1. Open /helpers/{id}", "helper_id", "Helper profile renders", "P1 - High", "Medium"),
        ("Direct deep URL /tasks/:id loads active task workspace when authorized", "Navigation", "Assigned task", "1. Open /tasks/{id}", "task_id", "ActiveTaskPage renders", "P1 - High", "High"),
        ("Direct deep URL /sos/:id loads SOS emergency workspace when authenticated", "Navigation", "Active SOS", "1. Open /sos/{id}", "sos_id", "SosDetailsPage renders", "P1 - High", "High"),
        ("Sidebar does NOT contain obsolete Workspace View toggle buttons", "Functional", "Logged in on /home", "1. Inspect sidebar DOM", "sidebar", "No 'WORKSPACE VIEW', 'Requesting', or 'Helping' toggle", "P0 - Critical", "High"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in routing:
        cases.append(_case(idx, "Launch & Routing", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    # 2. Authentication, Registration, Forgot/OTP/Reset Password (35)
    auth = [
        ("Login succeeds with valid email and password", "Functional", "On /login", "1. Enter email & password\n2. Submit", "NEIGHBORHERO_TEST_EMAIL", "Token stored, /api/auth/me succeeds, redirects to /home", "P0 - Critical", "Critical"),
        ("Login succeeds with valid 10-digit phone and password", "Functional", "On /login", "1. Enter phone & password\n2. Submit", "5551234567", "Authenticates cleanly", "P1 - High", "High"),
        ("Login displays PHP API error banner on wrong password", "Negative", "On /login", "1. Enter wrong password\n2. Submit", "WrongPass!1", "Shows 401 error message", "P0 - Critical", "High"),
        ("Login displays validation error when email/phone is empty", "Validation", "On /login", "1. Leave identifier blank\n2. Submit", "''", "Inline field error shown", "P1 - High", "Medium"),
        ("Login displays validation error when password is empty", "Validation", "On /login", "1. Leave password blank\n2. Submit", "''", "Inline field error shown", "P1 - High", "Medium"),
        ("Login password visibility toggle switches input type password/text", "Usability", "On /login", "1. Click eye toggle button", "Secret123!", "Input type toggles password <-> text", "P2 - Medium", "Low"),
        ("Login submit button enters loading state during API call", "Usability", "On /login", "1. Submit valid form\n2. Check button disabled", "valid creds", "Button disabled while in-flight", "P2 - Medium", "Medium"),
        ("Registration succeeds with unique email and 10-digit phone", "Functional", "On /register", "1. Fill all fields\n2. Submit", "unique@test.local", "Account created in MySQL and redirected", "P0 - Critical", "Critical"),
        ("Registration rejects duplicate email with 409 error notice", "Negative", "Existing email", "1. Submit existing email", "existing@test.local", "Displays duplicate email error", "P0 - Critical", "High"),
        ("Registration rejects duplicate phone with 409 error notice", "Negative", "Existing phone", "1. Submit existing phone", "5551234567", "Displays duplicate phone error", "P1 - High", "High"),
        ("Registration rejects invalid email syntax client-side", "Validation", "On /register", "1. Enter 'bad@'\n2. Submit", "bad@", "Inline email validation shown", "P1 - High", "Medium"),
        ("Registration rejects non-10-digit phone number", "Validation", "On /register", "1. Enter '12345'\n2. Submit", "12345", "10-digit phone error shown", "P1 - High", "Medium"),
        ("Registration rejects weak/short password", "Validation", "On /register", "1. Enter '12'\n2. Submit", "12", "Minimum password length error shown", "P1 - High", "Medium"),
        ("Registration rejects mismatched confirm password", "Validation", "On /register", "1. Enter mismatched confirm password", "mismatch", "Confirm password error shown", "P1 - High", "Medium"),
        ("Registration password visibility toggle works independently", "Usability", "On /register", "1. Click visibility toggle", "Secret123!", "Toggles mask cleanly", "P2 - Medium", "Low"),
        ("Forgot password link navigates from /login to /forgot-password", "Navigation", "On /login", "1. Click Forgot Password", "N/A", "Opens /forgot-password", "P1 - High", "Medium"),
        ("Forgot password validates blank email/phone before submit", "Validation", "On /forgot-password", "1. Submit blank", "''", "Validation error displayed", "P2 - Medium", "Medium"),
        ("Forgot password submits valid identifier and navigates to /verify-otp", "Functional", "Registered account", "1. Enter email\n2. Submit", "valid email", "Success toast and navigates to /verify-otp", "P1 - High", "High"),
        ("Verify OTP validates 6-digit OTP format", "Validation", "On /verify-otp", "1. Enter '12'\n2. Submit", "12", "Validation message shown", "P2 - Medium", "Medium"),
        ("Verify OTP displays backend error for incorrect OTP", "Negative", "On /verify-otp", "1. Enter '000000'\n2. Submit", "000000", "Invalid OTP error displayed", "P1 - High", "High"),
        ("Verify OTP proceeds to /reset-password on valid OTP", "Functional", "Valid OTP", "1. Enter OTP\n2. Submit", "valid_otp", "Navigates to /reset-password with reset token", "P1 - High", "High"),
        ("Reset password validates password match before calling API", "Validation", "On /reset-password", "1. Enter mismatched passwords", "mismatch", "Inline mismatch error shown", "P1 - High", "Medium"),
        ("Reset password updates password and redirects to /login", "Functional", "Valid reset token", "1. Enter matching new passwords\n2. Submit", "NewPass!23", "Success notification and redirects to /login", "P0 - Critical", "Critical"),
        ("Change password on /settings/password rejects wrong current password", "Negative", "Logged in", "1. Enter wrong current password", "Wrong!1", "Backend error displayed", "P1 - High", "High"),
        ("Change password on /settings/password succeeds with valid inputs", "Functional", "Logged in", "1. Enter current & matching new password", "NewPass!99", "Password updated cleanly", "P0 - Critical", "High"),
        ("Login form supports Enter key submission", "Accessibility", "On /login", "1. Focus password\n2. Press Enter", "ENTER", "Form submits cleanly", "P2 - Medium", "Low"),
        ("All auth form inputs have accessible labels or aria-label attributes", "Accessibility", "On /login, /register", "1. Inspect DOM labels", "a11y", "Every input associated with a label", "P2 - Medium", "Medium"),
        ("Auth error banners clear when switching between /login and /register", "Usability", "Login error active", "1. Trigger error\n2. Click Register link", "N/A", "Register page starts clean", "P3 - Low", "Low"),
        ("Website login authenticates against the same MySQL user record as Android", "Sync", "Account created on Android", "1. Login on web with Android creds", "android_user", "Same user ID, name, and skills loaded", "P0 - Critical", "Critical"),
        ("Website registration creates account usable on Android immediately", "Sync", "Register on website", "1. Register on web\n2. Query /api/auth/login", "web_user", "Android/API login succeeds with same creds", "P0 - Critical", "Critical"),
        ("New website-registered account displays 0.0 rating and 0% reliability", "Functional", "New web account", "1. Register\n2. Open /profile", "0 tasks", "No fabricated 5.0 or 99%", "P0 - Critical", "High"),
        ("Bearer token is never exposed in URL query strings", "Security", "Logged in", "1. Inspect window.location across routes", "URL", "No token query parameter present", "P0 - Critical", "Critical"),
        ("API errors do not render raw PHP stack traces in DOM", "Security", "Error response", "1. Trigger 422/401/404", "error", "User-friendly error text only", "P0 - Critical", "High"),
        ("Onboarding profile step /onboarding/profile saves neighborhood, bio, and skills", "Functional", "Post-registration", "1. Fill bio & skills\n2. Save", "skills", "Persisted via PUT /api/auth/profile", "P1 - High", "High"),
        ("Login form prevents XSS script execution in error or field rendering", "Security", "On /login", "1. Enter <script>alert(1)</script>", "<script>", "Escaped as text; no alert dialog", "P0 - Critical", "Critical"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in auth:
        cases.append(_case(idx, "Authentication & Auth Flow", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    # 3. Session Persistence & Logout (20)
    sess = [
        ("Browser page refresh (F5) preserves authenticated session via /api/auth/me", "Functional", "Logged in on /home", "1. Press F5 reload\n2. Wait load", "Bearer token", "User stays logged in on /home", "P0 - Critical", "Critical"),
        ("Browser refresh on /requests/new restores page without logout", "Functional", "Logged in on /requests/new", "1. Reload browser", "token", "Stays on /requests/new", "P1 - High", "High"),
        ("Browser refresh on /profile restores user data accurately", "Functional", "Logged in on /profile", "1. Reload browser", "token", "Profile metrics restored", "P1 - High", "High"),
        ("Logout button calls POST /api/auth/logout and clears local token", "Functional", "Logged in", "1. Click Logout", "token", "Token cleared from storage; redirected to /login", "P0 - Critical", "Critical"),
        ("Accessing protected route after logout redirects back to /login", "Security", "Logged out", "1. Navigate to /home after logout", "/home", "Redirected to /login", "P0 - Critical", "Critical"),
        ("Browser Back button after logout does not restore protected data", "Security", "Just logged out", "1. Click browser Back", "N/A", "Guard redirects to /login", "P0 - Critical", "Critical"),
        ("Removing Bearer token from storage and refreshing redirects to /login", "Security", "Token deleted", "1. Clear token\n2. Reload", "no token", "Redirected to /login cleanly", "P0 - Critical", "Critical"),
        ("Invalid/corrupt Bearer token triggers 401 cleanup and /login redirect", "Security", "Invalid token", "1. Set invalid token\n2. Reload", "bad_token", "Session cleared; /login shown", "P0 - Critical", "Critical"),
        ("Opening second browser tab shares authenticated session cleanly", "Functional", "Logged in Tab 1", "1. Open /home in Tab 2", "localStorage", "Tab 2 loads authenticated /home", "P1 - High", "Medium"),
        ("Logging out in Tab 1 invalidates active session cleanly", "Security", "2 tabs open", "1. Logout Tab 1\n2. Refresh Tab 2", "logout", "Tab 2 redirects to /login", "P1 - High", "High"),
        ("Single account can both create requests and accept community tasks", "Functional", "Logged in", "1. Open /requests/new\n2. Open /requests/nearby", "unified role", "Both capabilities accessible without switching mode", "P0 - Critical", "Critical"),
        ("Session restore displays loading state before auth check settles", "UI", "Valid token", "1. Hard reload /home", "slow /me", "Spinner shown; no flash of /login", "P2 - Medium", "Medium"),
        ("User role updates cleanly without breaking dashboard access", "Functional", "Logged in", "1. Add skills on /profile/edit\n2. Visit /home", "skills", "Unified /home remains accessible", "P1 - High", "Medium"),
        ("Logout works cleanly even if backend returns 401 on expired token", "Resilience", "Expired token", "1. Click Logout", "expired", "Local state cleared and redirected to /login", "P1 - High", "High"),
        ("Theme preference (Ocean Light / Night-Water Dark) persists across refresh", "Functional", "Logged in", "1. Switch theme\n2. Reload page", "dark/light", "Selected theme retained", "P1 - High", "Medium"),
        ("Theme preference persists after logout and re-login", "Functional", "Dark theme set", "1. Logout\n2. Login", "theme", "Theme preference preserved", "P2 - Medium", "Low"),
        ("Sidebar active route link highlights accurately across all pages", "UI", "Logged in", "1. Visit each sidebar route", "nav", "Correct nav item highlighted", "P2 - Medium", "Low"),
        ("Console has zero unhandled Promise rejections during session restore", "Stability", "Logged in", "1. Reload /home\n2. Inspect browser logs", "console", "0 SEVERE console errors", "P1 - High", "High"),
        ("No sensitive password or token printed to browser console", "Security", "Login + /home", "1. Inspect console logs", "console", "Zero secrets logged", "P0 - Critical", "Critical"),
        ("Session timeout or network failure on /api/auth/me displays retry/login cleanly", "Resilience", "Backend stopped", "1. Stop backend\n2. Reload", "network error", "Error state shown cleanly", "P1 - High", "High"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in sess:
        cases.append(_case(idx, "Session & Logout", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    # 4. Unified Dashboard & Profile/Bio (50)
    dash_prof = [
        ("Home hub displays authenticated user's real full name in welcome header", "Functional", "Logged in", "1. Open /home", "user.fullName", "Welcome section shows real user name", "P0 - Critical", "High"),
        ("Home hub provides quick Create Request CTA navigating to /requests/new", "Navigation", "On /home", "1. Click Create Request button", "CTA", "Navigates to /requests/new", "P0 - Critical", "High"),
        ("Home hub displays My Posted Requests summary from real API", "Functional", "User has posted requests", "1. Open /home", "my/posted", "Matches /api/requests/my/posted", "P0 - Critical", "High"),
        ("Home hub displays My Accepted Tasks summary from real API", "Functional", "User has accepted tasks", "1. Open /home", "my/accepted", "Matches /api/requests/my/accepted", "P0 - Critical", "High"),
        ("Home hub displays Available Nearby Help Requests feed", "Functional", "OPEN requests exist", "1. Open /home", "/api/requests", "Nearby OPEN requests shown", "P0 - Critical", "High"),
        ("Home hub displays Recommended Requests / Helpers preview", "Functional", "Backend recommendations", "1. Open /home", "recommendations", "Renders real recommendations", "P1 - High", "Medium"),
        ("Home hub displays Recent Notifications preview", "Functional", "Notifications exist", "1. Open /home", "/api/notifications", "Recent notifications listed", "P1 - High", "Medium"),
        ("Home hub Refresh button re-fetches live dashboard data", "Functional", "On /home", "1. Click Refresh", "N/A", "Triggers fresh API calls and updates UI", "P1 - High", "High"),
        ("Home hub displays loading skeletons while dashboard queries resolve", "UI", "Throttled network", "1. Open /home on slow 3G", "loading", "Skeleton placeholders shown", "P2 - Medium", "Medium"),
        ("Home hub displays clean empty states when user has 0 posted/accepted tasks", "UI", "New user", "1. Open /home", "empty", "Friendly empty states with CTAs", "P2 - Medium", "Low"),
        ("Home hub displays retry UI when backend API fails", "Resilience", "API error", "1. Trigger API failure\n2. Click Retry", "retry", "Error card with working Retry button", "P1 - High", "High"),
        ("Home hub auto-polls for newly created requests without manual refresh", "Functional", "On /home", "1. Keep /home open\n2. Create req via API", "polling", "New request appears automatically", "P1 - High", "High"),
        ("Helper contribution statistics and community points match backend user record", "Functional", "User with points", "1. Compare /home & /profile with /api/auth/me", "points", "Exact match with MySQL points", "P1 - High", "High"),
        ("Profile page (/profile) displays name, neighborhood, bio, points, tasks, rating", "UI", "Logged in", "1. Open /profile", "user", "All real fields displayed", "P0 - Critical", "High"),
        ("Profile page Edit Profile button navigates to /profile/edit", "Navigation", "On /profile", "1. Click Edit Profile", "N/A", "Opens /profile/edit", "P1 - High", "Medium"),
        ("Edit Profile page (/profile/edit) loads existing name, neighborhood, bio, phone", "Functional", "On /profile/edit", "1. Open /profile/edit", "user", "Inputs pre-filled with real values", "P0 - Critical", "High"),
        ("Edit Profile updates full name, neighborhood, bio and persists to MySQL", "Functional", "On /profile/edit", "1. Modify fields\n2. Save", "updated bio", "Updated values persist across reload & Android", "P0 - Critical", "Critical"),
        ("Edit Profile validates non-empty full name", "Validation", "On /profile/edit", "1. Clear full name\n2. Save", "''", "Validation error prevents submit", "P1 - High", "Medium"),
        ("Edit Profile validates 10-digit phone format", "Validation", "On /profile/edit", "1. Enter invalid phone\n2. Save", "123", "Phone validation error shown", "P1 - High", "Medium"),
        ("Edit Profile skill selector keeps all 9/10 Bio skills functional", "Functional", "On /profile/edit", "1. Toggle skills\n2. Save", "skills", "Selected skills persisted via API", "P0 - Critical", "High"),
        ("Edit Profile uploads avatar image via /api/auth/profile/photo", "Functional", "On /profile/edit", "1. Upload valid PNG/JPEG\n2. Save", "avatar.png", "Avatar renders on /profile cleanly", "P1 - High", "High"),
        ("Edit Profile rejects oversized avatar (>5MB) with error toast", "Validation", "On /profile/edit", "1. Upload >5MB image", "6MB.jpg", "Displays size limit error", "P2 - Medium", "Medium"),
        ("Profile page shows My Posted Requests link -> /requests/mine", "Navigation", "On /profile", "1. Click My Posted Requests", "N/A", "Navigates to /requests/mine", "P2 - Medium", "Low"),
        ("Profile page shows My Accepted Tasks link -> /tasks/accepted", "Navigation", "On /profile", "1. Click My Accepted Tasks", "N/A", "Navigates to /tasks/accepted", "P2 - Medium", "Low"),
        ("Profile page shows Task History link -> /history", "Navigation", "On /profile", "1. Click Task History", "N/A", "Navigates to /history", "P2 - Medium", "Low"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in dash_prof:
        cases.append(_case(idx, "Dashboard & Profile", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    # Add 25 more specific Dashboard/Profile/Settings checks
    for i in range(1, 26):
        topic = [
            "Sidebar Home link navigates to /home",
            "Sidebar Nearby Requests link navigates to /requests/nearby",
            "Sidebar Create Request link navigates to /requests/new",
            "Sidebar Messages link navigates to /messages",
            "Sidebar Notifications link navigates to /notifications",
            "Sidebar Leaderboard link navigates to /leaderboard",
            "Sidebar SOS link navigates to /sos",
            "Sidebar Profile link navigates to /profile",
            "Sidebar Settings link navigates to /settings",
            "Settings page theme toggle switches Ocean Light and Night-Water Dark",
            "Settings page Change Password link navigates to /settings/password",
            "Leaderboard page (/leaderboard) displays ranked community helpers",
            "Leaderboard highlights top points and completed tasks accurately",
            "My Posted Requests page (/requests/mine) filters or lists all user requests",
            "My Accepted Tasks page (/tasks/accepted) shows active helper assignments",
            "Task History page (/history) shows completed tasks with ratings",
            "Task History empty state renders cleanly for new accounts",
            "Edit Profile Cancel/Back returns to /profile without saving unsaved edits",
            "Home hub status summary counts match actual API arrays",
            "Recommended Helpers page (/helpers/recommended) renders qualitative match labels",
            "Recommended Helpers page does not expose exact helper lat/lng coordinates",
            "Helper Profile page (/helpers/:id) displays helper bio, rating, and skills",
            "Helper Profile Request Help button opens /requests/new targeted to helper",
            "Helper Profile Message button opens /messages thread with helper",
            "Profile avatar image handles broken/missing URL via fallback initials",
        ][i - 1]
        cases.append(_case(
            idx, "Dashboard & Profile", "Functional", topic,
            "Logged in", f"1. Execute action for: {topic}\n2. Verify UI & network",
            f"case_{i}", f"{topic} works cleanly with real API data",
            "P1 - High" if i <= 12 else "P2 - Medium", "Medium",
        ))
        idx += 1

    # 5. Create Request, All 10 Categories, Offline NLP & Browse/Filter (75)
    for cat_name in CATEGORIES_10:
        cases.append(_case(
            idx, "Create Request & 10 Categories", "Functional",
            f"Create Request category selector renders and selects '{cat_name}'",
            "Logged in on /requests/new",
            f"1. Click '{cat_name}' category pill\n2. Verify active styling",
            cat_name, f"'{cat_name}' pill is selected cleanly matching Bio chip style",
            "P0 - Critical", "High",
        ))
        idx += 1
    for cat_name in CATEGORIES_10:
        cases.append(_case(
            idx, "Create Request & 10 Categories", "Functional",
            f"Submit and persist help request with category '{cat_name}' to PHP backend",
            "Logged in on /requests/new",
            f"1. Select '{cat_name}'\n2. Fill title, desc, location\n3. Publish",
            cat_name, f"POST /api/requests saves category='{cat_name}' in MySQL",
            "P0 - Critical", "Critical",
        ))
        idx += 1
    for cat_name in CATEGORIES_10:
        cases.append(_case(
            idx, "Browse & Filter Requests", "Functional",
            f"Nearby Requests (/requests/nearby) filters accurately by '{cat_name}'",
            "OPEN requests exist",
            f"1. Open /requests/nearby\n2. Click '{cat_name}' filter",
            cat_name, f"Displays only requests matching '{cat_name}'",
            "P1 - High", "Medium",
        ))
        idx += 1

    req_web_extra = [
        ("Create Request offline NLP suggests category without external network call", "Functional", "On /requests/new", "1. Type 'Pick up milk and bread'\n2. Inspect network tab", "Groceries", "Zero external AI HTTP calls; Groceries suggested", "P0 - Critical", "High"),
        ("Create Request NLP fallback uses Other when uncertain ('water my plants')", "Functional", "On /requests/new", "1. Type 'I need someone to water my plants.'", "ambiguous", "Falls back to Other without fake percentage", "P0 - Critical", "High"),
        ("Create Request validates empty title before API submit", "Validation", "On /requests/new", "1. Submit blank title", "''", "Inline error prevents API call", "P1 - High", "Medium"),
        ("Create Request validates title < 3 characters", "Validation", "On /requests/new", "1. Enter 'ab'\n2. Submit", "ab", "Minimum length error shown", "P1 - High", "Medium"),
        ("Create Request validates description < 5 characters", "Validation", "On /requests/new", "1. Enter 'help'\n2. Submit", "help", "Minimum description error shown", "P1 - High", "Medium"),
        ("Create Request validates blank location", "Validation", "On /requests/new", "1. Clear location\n2. Submit", "''", "Location required error shown", "P1 - High", "Medium"),
        ("Create Request browser geolocation button requests user permission cleanly", "Permission", "On /requests/new", "1. Click Use Current Location", "geolocation", "Prompts/populates coords or shows denial guidance", "P1 - High", "Medium"),
        ("Create Request attaches optional photo upload cleanly", "Functional", "On /requests/new", "1. Select JPEG\n2. Submit", "req.jpg", "Photo URL stored and shown on /requests/:id", "P1 - High", "Medium"),
        ("Create Request Find Recommended Helper creates/routes to /helpers/recommended", "Functional", "On /requests/new", "1. Fill request\n2. Click Find Recommended Helper", "valid draft", "Routes to /helpers/recommended with qualitative labels", "P0 - Critical", "High"),
        ("Recommended helpers display qualitative labels (Matched / Partially Matched / Not Matched)", "UI", "On /helpers/recommended", "1. Inspect match badges", "qualitative", "No fabricated raw AI percentages if qualitative mode used", "P1 - High", "Medium"),
        ("Nearby Requests search box filters requests by title/description keyword", "Functional", "On /requests/nearby", "1. Type keyword in search input", "milk", "List filters live to matching requests", "P1 - High", "Medium"),
        ("Nearby Requests 'All' filter restores full OPEN request list", "Functional", "Filtered state", "1. Click All filter", "All", "All OPEN requests displayed", "P1 - High", "Medium"),
        ("Nearby Requests displays legacy 'Pet Help' rows under 'Pet Care' filter", "Compatibility", "Legacy Pet Help row", "1. Filter by Pet Care", "Pet Help", "Legacy row remains visible", "P1 - High", "High"),
        ("Request Details (/requests/:id) displays full description, category, status, requester", "UI", "Valid request", "1. Click View Details", "req_id", "All details match backend response", "P0 - Critical", "High"),
        ("Request Details allows requester to cancel OPEN request", "Functional", "Own OPEN request", "1. Click Cancel Request\n2. Confirm", "OPEN", "Status changes to CANCELLED", "P1 - High", "High"),
        ("Request Details hides Accept button for request owner", "Authorization", "Own OPEN request", "1. Open own /requests/:id", "owner", "Requester cannot accept own request", "P0 - Critical", "Critical"),
        ("Request Details allows eligible helper to accept OPEN community request", "Functional", "Non-owner on OPEN req", "1. Click Accept Request", "OPEN", "POST /api/tasks/{id}/assign transitions to IN_PROGRESS", "P0 - Critical", "Critical"),
        ("Request Details handles 409 Conflict when task was already accepted", "Concurrency", "Taken concurrently", "1. Click Accept on taken task", "409", "Displays clear already-accepted error toast", "P0 - Critical", "High"),
        ("Private targeted request hidden from unrelated users on /requests/nearby", "Privacy", "Targeted to Helper A", "1. Login as Helper B\n2. Check /requests/nearby", "target=A", "Private request not shown to B", "P0 - Critical", "Critical"),
        ("Request created on Website appears on Android via shared PHP/MySQL", "Sync", "Website -> Android", "1. Create on web\n2. Query/refresh Android", "shared DB", "Identical title, category, description, status", "P0 - Critical", "Critical"),
        ("Request created on Android appears on Website after refresh/poll", "Sync", "Android -> Website", "1. Create on Android\n2. Refresh web", "shared DB", "Identical fields displayed on web", "P0 - Critical", "Critical"),
        ("Nearby Requests handles 0 matching search results with empty state", "UI", "On /requests/nearby", "1. Search 'zzzznonexistent'", "zzzz", "Empty state message shown", "P2 - Medium", "Low"),
        ("Create Request submit button disables during submission", "Stability", "On /requests/new", "1. Double-click Submit", "rapid", "Prevents duplicate request creation", "P1 - High", "High"),
        ("Request Details back navigation returns cleanly to /requests/nearby or /home", "Navigation", "On /requests/:id", "1. Click Back", "N/A", "Returns cleanly", "P2 - Medium", "Low"),
        ("Other category requests publish and load helper recommendations without error", "Functional", "Category=Other", "1. Create Other request\n2. View recommendations", "Other", "Publishes and loads eligible helpers", "P0 - Critical", "High"),
    ]
    # Add 20 more distinct browse/create cases to hit exact 75 in this block (10+10+10+25+20=75)
    for i in range(1, 21):
        extra_topics = [
            "Create Request preserves user input if API returns 422 error",
            "Create Request time slot input accepts custom schedule text",
            "Create Request urgent checkbox toggles is_urgent flag accurately",
            "Create Request category pills wrap or scroll cleanly on 390px mobile",
            "Nearby Requests displays distance badge for each request",
            "Nearby Requests displays requester rating and avatar cleanly",
            "Nearby Requests status badge accurately shows OPEN",
            "Request Details displays assigned helper card once IN_PROGRESS",
            "Request Details displays Track Helper button for requester when IN_PROGRESS",
            "Request Details displays Verify Completion CTA when PENDING_VERIFICATION",
            "Request Details displays Message button to chat with peer",
            "Request Details displays evidence photo thumbnail after submission",
            "Request Details prevents XSS injection in request title or description",
            "Create Request handles 500-char description cleanly",
            "Create Request trims whitespace from title and location before submit",
            "Nearby Requests polling updates status when peer accepts a task",
            "My Posted Requests shows status filter tabs (All, Open, In Progress, Completed)",
            "My Accepted Tasks allows jumping directly to /tasks/:id",
            "Create Request clears validation error once user fixes field",
            "Create Request rejects request if backend returns 401 and redirects to /login",
        ]
        t = extra_topics[i - 1]
        req_web_extra.append((t, "Functional", "Logged in", f"1. Verify: {t}", f"req_case_{i}", f"{t} works accurately", "P2 - Medium", "Medium"))

    for sc, cat, pre, st, dt, ex, pr, sv in req_web_extra:
        cases.append(_case(idx, "Requests, NLP & Filtering", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    # 6. Task Lifecycle, Evidence, Chat, Notifications & SOS (75)
    lifecycle_sos = [
        ("Confirm Task Start page (/tasks/:id/confirm-start) transitions to Active Task", "Functional", "IN_PROGRESS task", "1. Confirm start", "task_id", "Opens /tasks/:id", "P0 - Critical", "High"),
        ("Active Task page (/tasks/:id) displays task details and status timeline", "UI", "IN_PROGRESS task", "1. Open /tasks/:id", "task_id", "Status & actions rendered", "P0 - Critical", "High"),
        ("Active Task browser location sharing requests Geolocation permission cleanly", "Permission", "Helper on /tasks/:id", "1. Click Share Location", "geolocation", "Streams coords only with permission; no background claim", "P1 - High", "High"),
        ("Active Task Stop Location Sharing calls POST /api/tasks/{id}/stop-tracking", "Functional", "Tracking active", "1. Click Stop Sharing", "task_id", "Tracking deactivated cleanly", "P1 - High", "High"),
        ("Track Helper page (/tasks/:id/track) renders Leaflet/OSM map for requester", "Functional", "Requester on /tasks/:id/track", "1. Open /tasks/:id/track", "task_id", "Map renders without JS error", "P0 - Critical", "High"),
        ("Track Helper page handles inactive tracking without fabricated coords", "Functional", "Tracking inactive", "1. Open /tasks/:id/track", "is_active=false", "Displays waiting message; no fake location", "P0 - Critical", "High"),
        ("Submit Completion page (/tasks/:id/submit) uploads evidence photo and notes", "Functional", "Helper on /tasks/:id/submit", "1. Attach image\n2. Enter notes\n3. Submit", "proof.jpg", "Transitions task to PENDING_VERIFICATION", "P0 - Critical", "Critical"),
        ("Submit Completion rejects duplicate submit with 409 error notice", "Negative", "PENDING_VERIFICATION", "1. Re-submit", "409", "Conflict error displayed", "P1 - High", "High"),
        ("Submit Completion validates non-empty completion notes", "Validation", "On /tasks/:id/submit", "1. Submit blank", "''", "Validation error shown", "P1 - High", "Medium"),
        ("Verify Completion page (/tasks/:id/verify) fetches protected evidence via authorized request", "Security", "Requester on /tasks/:id/verify", "1. Open /tasks/:id/verify", "evidence", "Image fetched with Bearer header (not raw unauth URL)", "P0 - Critical", "Critical"),
        ("Verify Completion allows requester to select 1-5 star rating and feedback", "UI", "On /tasks/:id/verify", "1. Select 5 stars\n2. Enter feedback", "rating=5", "Controls update cleanly", "P1 - High", "Medium"),
        ("Verify Completion awards +150 points to helper and marks COMPLETED", "Functional", "On /tasks/:id/verify", "1. Approve completion", "task_id", "Status COMPLETED; helper points +150", "P0 - Critical", "Critical"),
        ("Helper blocked from accessing Verify Completion approval action (403)", "Authorization", "Helper account", "1. Visit /tasks/:id/verify as helper", "helper", "Blocked cleanly", "P0 - Critical", "Critical"),
        ("Messages page (/messages) lists user conversations from real API", "Functional", "Logged in", "1. Open /messages", "conversations", "Threads listed", "P1 - High", "Medium"),
        ("Message thread (/messages/:conversationId) loads historical messages", "Functional", "Valid conv_id", "1. Open thread", "conv_id", "Messages rendered chronologically", "P0 - Critical", "High"),
        ("Sending chat message persists via POST /api/chat/messages", "Functional", "In thread", "1. Type & Send", "Hi!", "Message appears and survives reload", "P0 - Critical", "Critical"),
        ("Chat prevents empty message submission", "Validation", "In thread", "1. Click Send on blank input", "''", "Button disabled or ignored", "P2 - Medium", "Low"),
        ("Chat polling fetches incoming messages from Android/peer automatically", "Functional", "In thread", "1. Peer sends msg\n2. Wait poll", "poll", "New message appears automatically", "P1 - High", "High"),
        ("Notifications page (/notifications) lists all user notifications", "Functional", "Logged in", "1. Open /notifications", "notifs", "Notifications displayed", "P1 - High", "Medium"),
        ("Clicking unread notification marks it read via API", "Functional", "Unread > 0", "1. Click notification", "notif_id", "Read status persisted", "P1 - High", "Medium"),
        ("Mark All Read clears unread badge across header/sidebar", "Functional", "Unread > 0", "1. Click Mark All Read", "all", "Badge updates to 0", "P1 - High", "Medium"),
        ("Clear All Notifications empties notifications list cleanly", "Functional", "Notifications > 0", "1. Click Clear All", "clear", "List empties cleanly", "P2 - Medium", "Low"),
        ("SOS Hub (/sos) displays active emergencies and SOS creation form", "Functional", "Logged in", "1. Open /sos", "N/A", "SOS Hub renders cleanly", "P0 - Critical", "High"),
        ("SOS Hub validates emergency description before submitting", "Validation", "On /sos", "1. Submit blank SOS", "''", "Validation error shown", "P1 - High", "Medium"),
        ("SOS Details (/sos/:id) displays status timeline and responder details", "UI", "Valid SOS", "1. Open /sos/:id", "sos_id", "Status & actions rendered", "P0 - Critical", "High"),
        ("SOS responder workflow buttons (On the Way, Arrived, Complete) call backend endpoints", "Functional", "Responder on /sos/:id", "1. Advance SOS steps", "sos_id", "Each transition updates status", "P0 - Critical", "Critical"),
        ("SOS requester Confirm Completion marks SOS COMPLETED and awards helper-only bonus", "Functional", "SOS_COMPLETION_PENDING", "1. Confirm as requester", "sos_id", "Helper bonus awarded; requester gets 0", "P0 - Critical", "Critical"),
        ("SOS Tracking page (/sos/:id/track) displays live responder map when active", "Functional", "Active SOS", "1. Open /sos/:id/track", "sos_id", "Map renders cleanly", "P1 - High", "High"),
        ("SOS Cancel button cancels active SOS for requester", "Functional", "Active SOS, requester", "1. Click Cancel SOS", "sos_id", "Status becomes CANCELLED", "P1 - High", "High"),
        ("Responsive layout at 1280px desktop shows full sidebar without overflow", "Responsive", "1280x800 viewport", "1. Check scrollWidth <= clientWidth", "1280px", "Zero horizontal overflow", "P1 - High", "Medium"),
        ("Responsive layout at 768px tablet adapts grid cards cleanly", "Responsive", "768x1024 viewport", "1. Check major pages at 768px", "768px", "No overlapping elements", "P1 - High", "Medium"),
        ("Responsive layout at 390px mobile collapses nav into mobile drawer cleanly", "Responsive", "390x844 viewport", "1. Open mobile drawer\n2. Check overflow", "390px", "Zero horizontal overflow", "P0 - Critical", "High"),
        ("Ocean Light theme applies readable contrast across all main pages", "UI", "Ocean Light active", "1. Inspect contrast & badges", "light", "Consistent water palette", "P1 - High", "Medium"),
        ("Night-Water Dark theme applies readable contrast across all main pages", "UI", "Night-Water Dark active", "1. Switch dark\n2. Inspect pages", "dark", "No unreadable dark-on-dark text", "P1 - High", "Medium"),
        ("Keyboard Tab navigation highlights visible focus rings on buttons & inputs", "Accessibility", "Any page", "1. Press Tab repeatedly", "Tab", "Visible focus indicators", "P2 - Medium", "Medium"),
    ]
    # Add 60 more specific cross-browser / UI / edge / API integration cases (35 + 60 = 95)
    for i in range(1, 61):
        extra_web = [
            "Chrome headless renders /home and /requests/new cleanly",
            "Edge/Chromium renders /login and /profile cleanly",
            "Firefox compatibility check on /login and /home layout",
            "Create Request form resets cleanly after successful submission",
            "Submit Completion rejects non-image files client-side or via 422",
            "Verify Completion blocks helper-only access with permission notice",
            "Chat thread escapes HTML tags in user messages (XSS prevention)",
            "Notifications page handles empty notifications with clean empty state",
            "SOS Hub prevents requester from responding to their own SOS",
            "SOS Details hides private requester coordinates from unauthorized users",
            "Mobile 390px Create Request category pills remain tappable",
            "Mobile 390px Edit Profile skill chips wrap cleanly without clipping",
            "Tablet 768px Home Hub cards maintain balanced 2-column alignment",
            "Desktop 1280px Messages split view renders conversation list + thread",
            "Toast notification appears on successful profile update",
            "Toast notification appears on API failure with readable message",
            "Dialog confirmation appears before cancelling an OPEN request",
            "Dialog confirmation appears before clearing all notifications",
            "Network offline banner or retry button handles disconnected backend",
            "Image lazy/fallback rendering prevents broken img icons across cards",
            "Avatar image streams cleanly via /api/users/{id}/avatar",
            "Leaderboard handles tied points cleanly without crash",
            "Helper Profile back button returns cleanly to previous route",
            "Track Helper polling cleans up interval timer on page unmount",
            "Messages polling cleans up interval timer on page unmount",
            "Notifications polling cleans up interval timer on page unmount",
            "SOS tracking polling cleans up interval timer on page unmount",
            "User bio with multi-line newlines renders cleanly on /profile",
            "Long email addresses truncate cleanly without breaking /profile card",
            "Long request titles wrap properly on /requests/nearby cards",
            "Filter reset works cleanly when navigating away and back to /requests/nearby",
            "Direct request PRIVATE badge displays clearly on Request Details",
            "Task History page preserves historical rating values accurately",
            "Password reset page clears temporary reset token after completion",
            "Registration page links cleanly back to /login",
            "Login page links cleanly to /register",
            "404/invalid request ID on /requests/:id shows friendly not-found state",
            "404/invalid helper ID on /helpers/:id shows friendly not-found state",
            "404/invalid SOS ID on /sos/:id shows friendly not-found state",
            "Production Vite build bundle loads without missing chunk errors",
            "Website Forgot Password OTP expiry displays clear expiration error",
            "Website Edit Profile preserves custom legacy skills on save",
            "Website Create Request preserves selected category after validation error",
            "Website Nearby Requests category filter updates URL or local filter state cleanly",
            "Website Request Details renders evidence image with alt text for accessibility",
            "Website Active Task page hides helper controls from requester account",
            "Website Track Helper map displays distance and ETA once helper shares coords",
            "Website Messages page highlights unread conversation threads",
            "Website Notifications page shows relative timestamps accurately",
            "Website Leaderboard loads top contributors without duplicate user rows",
            "Website Settings page displays account email and role summary cleanly",
            "Website Change Password rejects weak short new password client-side",
            "Website SOS Hub shows empty state when zero active emergencies exist",
            "Website SOS Details shows SOS status badge cleanly in Night-Water Dark mode",
            "Website mobile drawer closes automatically after clicking a navigation link",
            "Website form inputs show clear focus outline on keyboard navigation",
            "Website Axios interceptor attaches Authorization Bearer header on API calls",
            "Website Axios interceptor avoids attaching Bearer header to /api/health",
            "Website production build passes TypeScript tsc -b without errors",
            "Website ESLint/Oxlint passes with zero errors",
        ][i - 1]
        lifecycle_sos.append((
            extra_web, "Functional" if i > 3 else "Compatibility", "Website running",
            f"1. Open target route\n2. Verify: {extra_web}", f"web_check_{i}",
            f"{extra_web} verified cleanly", "P2 - Medium", "Medium",
        ))

    for sc, cat, pre, st, dt, ex, pr, sv in lifecycle_sos:
        cases.append(_case(idx, "Tasks, Chat, SOS & Responsive", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    assert len(cases) == 300, f"Expected 300 Website cases, got {len(cases)}"
    return cases

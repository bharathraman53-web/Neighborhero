"""300 unique Android Appium test case definitions (AND-001 to AND-300) for NeighborHero."""

CATEGORIES_10 = [
    "Groceries", "Repairs", "Medical", "Transport", "Pet Care",
    "Tech Help", "Tutoring", "Moving", "Yardwork", "Other",
]


def _case(idx, module, category, scenario, pre, steps, data, expected, priority="P1 - High", severity="High", auto="Automated"):
    return {
        "id": f"AND-{idx:03d}",
        "platform": "Android (com.neighborhero.neighborhero)",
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


def get_android_cases():
    cases = []
    idx = 1

    # 1. Installation & Launch (15)
    launch_scenarios = [
        ("Fresh APK installation succeeds on Android 14", "Functional", "Clean emulator", "1. Install debug APK via adb\n2. Verify package", "app-debug.apk", "Package com.neighborhero.neighborhero installed", "P0 - Critical", "Critical"),
        ("App cold launch opens Welcome screen within 3 seconds", "Performance", "APK installed", "1. Launch .MainActivity\n2. Observe Welcome screen", "Cold start", "Welcome screen renders without crash", "P0 - Critical", "Critical"),
        ("App icon and label NeighborHero display correctly in launcher", "UI", "APK installed", "1. Open app drawer\n2. Inspect NeighborHero icon", "Launcher", "App name and icon match branding", "P3 - Low", "Low"),
        ("Splash/init preloads offline NLP model without blocking UI thread", "Performance", "Fresh install", "1. Launch app\n2. Measure main thread responsiveness", "model_weights.json", "UI stays responsive during preloadAsync", "P1 - High", "Medium"),
        ("Ocean Light theme renders correctly on Welcome screen", "UI", "System light theme", "1. Set device light mode\n2. Launch app", "Light theme", "Ocean light palette and readable contrast", "P2 - Medium", "Medium"),
        ("Night-Water Dark theme renders correctly on Welcome screen", "UI", "System dark theme", "1. Set device dark mode\n2. Launch app", "Dark theme", "Night-Water dark palette and readable contrast", "P2 - Medium", "Medium"),
        ("Welcome Get Started button navigates to Onboarding/Create Account", "Navigation", "Welcome screen", "1. Tap Get Started", "N/A", "Navigates to onboarding or registration", "P1 - High", "High"),
        ("Welcome Log In button navigates directly to Login screen", "Navigation", "Welcome screen", "1. Tap Log In", "N/A", "Login screen opens", "P0 - Critical", "Critical"),
        ("App handles warm launch from recents cleanly", "Lifecycle", "App backgrounded", "1. Background app\n2. Reopen from recents", "Recents", "Previous route state preserved", "P2 - Medium", "Medium"),
        ("App blocks unauthorized launcher access to internal services", "Security", "Manifest inspect", "1. Check HelperLocationService exported=false", "AndroidManifest.xml", "Service cannot be started externally", "P0 - Critical", "Critical"),
        ("FirebaseMessagingService is not externally exported", "Security", "Manifest inspect", "1. Inspect MessagingService exported flag", "AndroidManifest.xml", "exported=false enforced", "P1 - High", "High"),
        ("App upgrade over existing install preserves SharedPreferences session", "Compatibility", "v1 installed", "1. Install updated APK\n2. Launch", "Upgrade", "Existing session token remains intact", "P1 - High", "High"),
        ("Deep link intent OPEN_SOS_DETAIL opens SOS route cleanly", "Deep Link", "Logged-in session", "1. Send OPEN_SOS_DETAIL intent\n2. Observe screen", "sos_id=test", "App navigates to SOS details screen", "P1 - High", "High"),
        ("Back press on Welcome exits app without crash", "Navigation", "Welcome screen", "1. Press hardware back", "N/A", "App closes gracefully", "P2 - Medium", "Low"),
        ("Screen rotation during Welcome retains UI state cleanly", "Lifecycle", "Welcome screen", "1. Rotate portrait to landscape", "Orientation", "No crash or clipped text", "P2 - Medium", "Low"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in launch_scenarios:
        cases.append(_case(idx, "App Launch & Setup", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    # 2. Registration & Login (35)
    auth_scenarios = [
        ("Valid user registration creates account and navigates to Create Profile", "Functional", "Create Account screen", "1. Enter valid name, email, 10-digit phone, password\n2. Tap Create Account", "unique_user@test.local", "HTTP 201, token stored, Create Profile opens", "P0 - Critical", "Critical"),
        ("Login succeeds with valid email and password", "Functional", "Existing user", "1. Enter email & password\n2. Tap Sign In", "NEIGHBORHERO_TEST_EMAIL", "Navigates to Home dashboard", "P0 - Critical", "Critical"),
        ("Login succeeds with valid 10-digit phone number and password", "Functional", "Existing user with phone", "1. Enter 10-digit phone & password\n2. Tap Sign In", "5551234567", "Authenticates and opens Home", "P1 - High", "High"),
        ("Login fails gracefully on wrong password with clear error banner", "Negative", "Login screen", "1. Enter valid email & wrong password\n2. Tap Sign In", "WrongPass!99", "Shows 401 error message without crash", "P0 - Critical", "High"),
        ("Login fails gracefully for unregistered email address", "Negative", "Login screen", "1. Enter nonexistent email\n2. Tap Sign In", "nouser_999@test.local", "Displays invalid credentials message", "P1 - High", "Medium"),
        ("Registration rejects empty Full Name field", "Validation", "Create Account screen", "1. Leave Full Name blank\n2. Tap Create Account", "name=''", "Inline validation error shown", "P1 - High", "Medium"),
        ("Registration rejects malformed email format", "Validation", "Create Account screen", "1. Enter 'invalid-email'\n2. Tap Create Account", "invalid-email", "Email format validation message displayed", "P1 - High", "Medium"),
        ("Registration rejects 9-digit phone number", "Validation", "Create Account screen", "1. Enter 9 digits\n2. Submit", "555123456", "Rejects phone != 10 digits", "P1 - High", "Medium"),
        ("Registration rejects 11-digit phone number", "Validation", "Create Account screen", "1. Enter 11 digits\n2. Submit", "55512345678", "Input capped/rejected at 10 digits", "P1 - High", "Medium"),
        ("Registration rejects duplicate email with 409 conflict message", "Negative", "Existing account email", "1. Register with existing email\n2. Submit", "existing@test.local", "Displays duplicate email error", "P0 - Critical", "High"),
        ("Registration rejects duplicate phone with 409 conflict message", "Negative", "Existing phone", "1. Register with existing phone\n2. Submit", "5551234567", "Displays duplicate phone error", "P1 - High", "High"),
        ("Password field masks characters by default on Login", "Security", "Login screen", "1. Type password\n2. Inspect masking", "Secret123!", "Password dots/asterisks shown", "P0 - Critical", "High"),
        ("Password visibility toggle switches between masked and plain text", "Usability", "Login screen", "1. Tap eye icon\n2. Verify text visible\n3. Tap again", "Secret123!", "Visibility toggles cleanly", "P2 - Medium", "Low"),
        ("Registration enforces minimum password length requirement", "Validation", "Create Account screen", "1. Enter 3-char password\n2. Submit", "123", "Shows password strength/length error", "P1 - High", "Medium"),
        ("Whitespace-only email input trimmed or rejected on Login", "Validation", "Login screen", "1. Enter '   '\n2. Tap Sign In", "   ", "Validation blocks submission", "P2 - Medium", "Low"),
        ("Leading and trailing spaces trimmed in email on Login", "Functional", "Existing user", "1. Enter ' user@test.local '\n2. Sign In", "padded email", "Trims spaces and logs in", "P2 - Medium", "Medium"),
        ("Forgot Password link navigates to ForgotPasswordScreen", "Navigation", "Login screen", "1. Tap Forgot Password?", "N/A", "Forgot Password screen opens", "P1 - High", "Medium"),
        ("Forgot Password requests OTP for registered email", "Functional", "Forgot Password screen", "1. Enter registered email\n2. Request OTP", "valid email", "OTP dispatch confirmation displayed", "P1 - High", "High"),
        ("Forgot Password validates blank identifier before API call", "Validation", "Forgot Password screen", "1. Leave field empty\n2. Tap Send OTP", "''", "Validation error prevents empty request", "P2 - Medium", "Medium"),
        ("Verify OTP rejects invalid 6-digit code", "Negative", "OTP step", "1. Enter '000000'\n2. Verify", "000000", "Displays invalid/expired OTP error", "P1 - High", "High"),
        ("Verify OTP accepts valid OTP and yields reset token", "Functional", "OTP requested", "1. Enter valid OTP\n2. Verify", "valid_otp", "Proceeds to Reset Password step", "P1 - High", "High"),
        ("Reset Password rejects mismatched new/confirm passwords", "Validation", "Reset step", "1. Enter Pass1! and Pass2!\n2. Submit", "mismatch", "Displays password mismatch error", "P1 - High", "Medium"),
        ("Reset Password updates password and allows login with new password", "Functional", "Valid reset token", "1. Enter matching new password\n2. Submit\n3. Login", "NewPass!23", "Password updated and login works", "P0 - Critical", "Critical"),
        ("Loading indicator disables Sign In button during login request", "Usability", "Login screen", "1. Tap Sign In\n2. Observe button state", "valid creds", "Button disabled while loading; no double submit", "P2 - Medium", "Medium"),
        ("Double-tapping Create Account prevents duplicate registration call", "Stability", "Create Account screen", "1. Rapidly double-tap Create Account", "new user", "Only single API call issued", "P2 - Medium", "Medium"),
        ("Register screen link navigates back to Login screen", "Navigation", "Create Account screen", "1. Tap Already have an account? Log In", "N/A", "Returns to Login screen", "P2 - Medium", "Low"),
        ("Login screen link navigates to Create Account screen", "Navigation", "Login screen", "1. Tap Create Account link", "N/A", "Opens Create Account screen", "P2 - Medium", "Low"),
        ("IME Next action moves focus from email field to password field", "Usability", "Login screen", "1. Press keyboard Next on email", "N/A", "Focus shifts to password field", "P3 - Low", "Low"),
        ("Login preserves keyboard visibility without obscuring Sign In button", "UI", "Login screen", "1. Open soft keyboard\n2. Scroll/view button", "N/A", "Sign In button remains accessible", "P2 - Medium", "Medium"),
        ("New account initial rating is 0.0 (not 5.0) after registration", "Functional", "Newly registered user", "1. Register\n2. Complete profile\n3. Open Profile", "0 tasks", "Profile displays 0.0 / No ratings yet", "P0 - Critical", "High"),
        ("New account initial reliability is 0% (not 99%) after registration", "Functional", "Newly registered user", "1. Register\n2. Open Profile", "0 tasks", "Profile displays 0% Reliability", "P0 - Critical", "High"),
        ("New account initial community points equal 0", "Functional", "Newly registered user", "1. Register\n2. Open Profile", "new user", "0 Community Points displayed", "P1 - High", "Medium"),
        ("Registration syncs GPS coordinates if location permission granted", "Functional", "Location granted", "1. Allow location\n2. Register", "GPS coords", "Coordinates sent in register payload", "P2 - Medium", "Medium"),
        ("Registration succeeds when location permission is denied", "Resilience", "Location denied", "1. Deny location\n2. Register", "null coords", "Registration completes without crash", "P1 - High", "High"),
        ("Error banner dismisses cleanly on Login when user edits input", "Usability", "Login error shown", "1. Trigger error\n2. Edit email", "corrected email", "Error state clears cleanly", "P3 - Low", "Low"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in auth_scenarios:
        cases.append(_case(idx, "Registration & Login", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    # 3. Logout & Session Management (20)
    session_scenarios = [
        ("Bearer token saved in SessionManager persists across app restart", "Functional", "Logged-in user", "1. Kill app\n2. Relaunch app", "Valid token", "Auto-restores authenticated Home session", "P0 - Critical", "Critical"),
        ("Profile Log Out displays confirmation AlertDialog", "UI", "Profile screen", "1. Tap Log Out", "N/A", "Confirmation dialog opens with Cancel/Log Out", "P1 - High", "Medium"),
        ("Canceling logout confirmation keeps user signed in", "Functional", "Logout dialog open", "1. Tap Cancel", "N/A", "Dialog closes; user stays on Profile", "P2 - Medium", "Low"),
        ("Confirming logout revokes server token and clears local session", "Functional", "Profile screen", "1. Tap Log Out -> Confirm", "Bearer token", "POST /api/auth/logout called; navigates to Login", "P0 - Critical", "Critical"),
        ("Back button after logout does not return to authenticated Home", "Security", "Just logged out", "1. Press device Back on Login", "N/A", "Back stack cleared (popUpTo 0)", "P0 - Critical", "Critical"),
        ("Logout clears currentUser state back to empty/zero defaults", "Functional", "Logged-out user", "1. Logout\n2. Check state", "N/A", "Zero rating, zero points, empty user ID", "P1 - High", "High"),
        ("Logout deactivates registered FCM device token", "Security", "FCM token present", "1. Logout\n2. Check deactivate call", "fcm_token", "Device token deactivated on backend", "P1 - High", "High"),
        ("Expired/revoked token triggers clean redirect to Login on /api/auth/me", "Security", "Revoked token", "1. Launch with revoked token", "invalid_token", "401 handled gracefully; redirects to Login", "P0 - Critical", "Critical"),
        ("Settings & Privacy Log Out option logs out identically to Profile", "Functional", "Settings screen", "1. Tap Log Out in Settings", "N/A", "Session terminated and Login shown", "P1 - High", "Medium"),
        ("Change Password rejects incorrect current password", "Negative", "Change Password screen", "1. Enter wrong current password\n2. Submit", "WrongCurr!1", "Backend 401/422 error displayed", "P1 - High", "High"),
        ("Change Password rejects mismatched confirmation password", "Validation", "Change Password screen", "1. Enter mismatched new passwords", "mismatch", "Client validation blocks submit", "P1 - High", "Medium"),
        ("Change Password succeeds and refreshes session token cleanly", "Functional", "Change Password screen", "1. Enter current + valid new password\n2. Submit", "NewPass!99", "Success message and token refreshed", "P0 - Critical", "High"),
        ("Logging out as User A and logging in as User B loads User B data", "Functional", "Multi-account", "1. Logout A\n2. Login B\n3. Check Profile", "User B creds", "No stale User A data displayed", "P0 - Critical", "Critical"),
        ("Helper skills selected before logout persist after re-login", "Functional", "User with skills", "1. Save skills\n2. Logout\n3. Login\n4. Check Edit Profile", "3 skills", "Saved skills retrieved from /api/auth/me", "P0 - Critical", "High"),
        ("User neighborhood selection persists across app relaunch", "Functional", "Neighborhood saved", "1. Update neighborhood\n2. Restart app", "Oakridge", "Selected location retained", "P2 - Medium", "Medium"),
        ("Offline launch with cached token shows cached data without crash", "Resilience", "No network + token", "1. Enable airplane mode\n2. Launch app", "cached token", "Does not crash; displays offline/retry banner", "P1 - High", "High"),
        ("Token is never logged to Logcat during auth requests", "Security", "Logcat attached", "1. Login\n2. Grep logcat for Bearer", "Bearer token", "No raw Bearer token printed in logs", "P0 - Critical", "Critical"),
        ("Session role updates automatically when helper skills are added", "Functional", "Requester adds skill", "1. Add Repairs skill\n2. Save", "Repairs", "Role updated to helper cleanly", "P1 - High", "Medium"),
        ("Direct login skips Onboarding and Welcome screens", "Navigation", "Valid token", "1. Relaunch app", "valid token", "Lands on Home directly", "P1 - High", "Medium"),
        ("Unauthorized 401 on protected endpoint never crashes Compose UI", "Resilience", "Simulated 401", "1. Trigger protected API call with invalid token", "401", "Graceful error/redirect", "P1 - High", "High"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in session_scenarios:
        cases.append(_case(idx, "Logout & Session", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    # 4. Profile, Bio & All 10 Skills (35)
    for skill in CATEGORIES_10:
        cases.append(_case(
            idx, "Profile & Skills", "Functional",
            f"CreateProfileScreen displays and selects '{skill}' skill chip",
            "On CreateProfileScreen after registration",
            f"1. Scroll skills FlowRow\n2. Tap '{skill}'\n3. Complete Profile",
            skill, f"'{skill}' chip toggles selected state and persists via PUT /api/auth/profile",
            "P0 - Critical", "High",
        ))
        idx += 1
    for skill in CATEGORIES_10:
        cases.append(_case(
            idx, "Profile & Skills", "Functional",
            f"EditProfileScreen displays and persists '{skill}' skill toggle",
            "Logged in on Edit Profile",
            f"1. Open Edit Profile\n2. Toggle '{skill}'\n3. Tap Save Changes",
            skill, f"'{skill}' saved to helper_skills and visible after refresh",
            "P1 - High", "High",
        ))
        idx += 1
    extra_profile = [
        ("CreateProfileScreen shows all 10 official skill chips (not 3 or 6)", "Functional", "CreateProfileScreen", "1. Count skill chips in FlowRow", "10 official skills", "All 10 skill chips visible and clickable", "P0 - Critical", "Critical"),
        ("CreateProfileScreen allows selecting multiple skills simultaneously", "Functional", "CreateProfileScreen", "1. Select Groceries, Medical, Tech Help\n2. Save", "3 skills", "All 3 skills saved together", "P0 - Critical", "High"),
        ("EditProfileScreen preserves pre-existing legacy skills like 'Books' or 'Pet Help'", "Compatibility", "Legacy user profile", "1. Open Edit Profile for user with 'Books'\n2. Edit bio\n3. Save", "Books", "Legacy 'Books' chip remains selected and is not erased", "P0 - Critical", "High"),
        ("EditProfileScreen rejects empty Full Name on Save Changes", "Validation", "Edit Profile", "1. Clear Full Name\n2. Tap Save Changes", "''", "Displays 'Full Name cannot be empty.'", "P1 - High", "Medium"),
        ("EditProfileScreen enforces 10-digit phone number validation", "Validation", "Edit Profile", "1. Enter 7 digits in phone\n2. Tap Save Changes", "1234567", "Displays 10-digit phone validation error", "P1 - High", "Medium"),
        ("EditProfileScreen accepts blank phone if user leaves phone optional", "Validation", "Edit Profile", "1. Clear phone\n2. Save", "''", "Saves profile cleanly", "P2 - Medium", "Low"),
        ("EditProfileScreen uploads valid JPEG profile photo (< 5 MB)", "Functional", "Edit Profile", "1. Pick JPEG photo\n2. Tap Save Changes", "avatar.jpg", "Photo uploaded via /api/auth/profile/photo and shown", "P1 - High", "High"),
        ("EditProfileScreen rejects profile photo exceeding 5 MB limit", "Validation", "Edit Profile", "1. Select >5MB image", "large_6mb.jpg", "Displays 5 MB size limit error", "P2 - Medium", "Medium"),
        ("Profile screen displays real Community Points and Tasks Done metrics", "Functional", "Profile screen", "1. Open Profile", "User metrics", "Matches backend points & completed_tasks_count", "P1 - High", "High"),
        ("Profile screen displays SOS Contribution card for helpers", "UI", "Helper profile", "1. Open Profile as helper", "SOS stats", "SOS responses and bonus points shown", "P2 - Medium", "Medium"),
        ("Profile screen navigation links open My Posted Requests, Accepted Tasks, History, Leaderboard", "Navigation", "Profile screen", "1. Tap each menu item", "Menu links", "Each route opens corresponding screen", "P1 - High", "Medium"),
        ("Helper availability toggle updates today availability state", "Functional", "Helper profile", "1. Toggle availability\n2. Refresh", "is_available_today", "Availability reflected in helper recommendations", "P1 - High", "High"),
        ("Helper profile shows initials avatar fallback when no avatarUrl exists", "UI", "User without photo", "1. Open Profile", "avatarUrl=''", "Displays clean circular initials badge", "P2 - Medium", "Low"),
        ("EditProfileScreen updates neighborhood and bio text accurately", "Functional", "Edit Profile", "1. Change neighborhood & bio\n2. Save", "Pinecrest / Bio", "Updated values appear on Profile immediately", "P1 - High", "Medium"),
        ("Profile screen displays existing user rating and reliability accurately", "Functional", "User with 5 tasks & 4.8 rating", "1. Open Profile", "4.8★ / 100%", "Actual rating and reliability displayed without reset", "P0 - Critical", "High"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in extra_profile:
        cases.append(_case(idx, "Profile & Skills", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    # 5. Request Creation, 10 Categories, Validation & Offline NLP (45)
    for cat_name in CATEGORIES_10:
        cases.append(_case(
            idx, "Create Request & Categories", "Functional",
            f"Create and publish community request under '{cat_name}' category",
            "Logged in on CreateRequestScreen",
            f"1. Select '{cat_name}' capsule\n2. Enter valid title & description\n3. Tap Publish to Community",
            cat_name, f"Request created with category='{cat_name}' and visible in feed",
            "P0 - Critical", "Critical",
        ))
        idx += 1
    for cat_name in CATEGORIES_10:
        cases.append(_case(
            idx, "Offline NLP Classification", "Functional",
            f"Offline NLP classifier accurately suggests '{cat_name}' for domain description",
            "CreateRequestScreen offline (airplane mode)",
            f"1. Turn off network\n2. Type realistic '{cat_name}' description\n3. Inspect AI banner",
            f"Sample {cat_name} prompt", f"Offline banner suggests '{cat_name}' with real probability & intent",
            "P1 - High", "High",
        ))
        idx += 1
    req_extra = [
        ("Create Request rejects blank title with inline error", "Validation", "CreateRequestScreen", "1. Leave title empty\n2. Tap Publish", "title=''", "Shows 'Please enter a title for your request.'", "P0 - Critical", "High"),
        ("Create Request rejects title shorter than 3 characters", "Validation", "CreateRequestScreen", "1. Enter 'Hi'\n2. Tap Publish", "title='Hi'", "Shows 3-char minimum title error", "P1 - High", "Medium"),
        ("Create Request rejects blank description", "Validation", "CreateRequestScreen", "1. Enter valid title, blank description\n2. Tap Publish", "desc=''", "Shows description required error", "P0 - Critical", "High"),
        ("Create Request rejects description shorter than 5 characters", "Validation", "CreateRequestScreen", "1. Enter 'Help'\n2. Tap Publish", "desc='Help'", "Shows 5-char minimum description error", "P1 - High", "Medium"),
        ("Create Request rejects blank location field", "Validation", "CreateRequestScreen", "1. Clear location\n2. Tap Publish", "loc=''", "Shows location required error", "P1 - High", "Medium"),
        ("Create Request defaults time to 'Due Today, 4:00 PM' if left blank", "Functional", "CreateRequestScreen", "1. Leave time empty\n2. Submit valid request", "time=''", "Saved with default requested_time", "P2 - Medium", "Low"),
        ("Tapping NLP suggestion banner updates selected category capsule", "Usability", "CreateRequestScreen", "1. Type 'leaking kitchen faucet'\n2. Tap AI suggestion banner", "Repairs text", "Selected category updates to Repairs", "P1 - High", "Medium"),
        ("Uncertain request 'I need someone to water my plants.' falls back to Other", "Functional", "CreateRequestScreen", "1. Enter 'I need someone to water my plants.'\n2. Observe NLP banner", "ambiguous text", "Shows fallback to Other with uncertainty message", "P0 - Critical", "High"),
        ("Uncertain request 'Can someone accompany me?' falls back to Other", "Functional", "CreateRequestScreen", "1. Enter 'Can someone accompany me?'\n2. Observe NLP banner", "ambiguous text", "Displays 'Category could not be confidently identified'", "P0 - Critical", "High"),
        ("Uncertain request 'I need an extra helping hand.' never fabricates confidence", "Functional", "CreateRequestScreen", "1. Enter 'I need an extra helping hand.'", "vague text", "No fake match percentage displayed; defaults to Other", "P0 - Critical", "High"),
        ("Original user description is preserved unmodified after NLP analysis", "Functional", "CreateRequestScreen", "1. Enter custom description\n2. Submit", "custom text", "Exact entered description saved to backend", "P0 - Critical", "High"),
        ("Valid request categorized as 'Other' publishes cleanly without rejection", "Functional", "CreateRequestScreen", "1. Select Other\n2. Enter valid title/desc\n3. Publish", "Other", "Request saved as OPEN and broadcast to community", "P0 - Critical", "High"),
        ("Use Current Location button detects GPS when permission & GPS enabled", "Functional", "Location granted & on", "1. Tap Use Current Location", "GPS on", "Populates address summary and coordinates", "P1 - High", "High"),
        ("Use Current Location prompts permission when denied", "Permission", "Permission not granted", "1. Tap Use Current Location", "No permission", "System runtime location permission dialog appears", "P1 - High", "High"),
        ("Use Current Location shows GPS disabled guidance when Location is OFF", "Permission", "Permission on, GPS off", "1. Tap Use Current Location", "GPS off", "Clear message prompting user to enable GPS", "P1 - High", "Medium"),
        ("Submitting state disables Publish button preventing duplicate requests", "Stability", "CreateRequestScreen", "1. Tap Publish twice rapidly", "valid request", "Only 1 request created", "P1 - High", "High"),
        ("Request image upload attaches photo URL cleanly", "Functional", "CreateRequestScreen", "1. Pick photo\n2. Publish", "photo.jpg", "photo_url persisted and displayed on detail card", "P1 - High", "Medium"),
        ("Find a Recommended Helper navigates to RecommendedHelpersScreen", "Navigation", "CreateRequestScreen", "1. Fill request\n2. Tap Find a Recommended Helper", "valid draft", "Navigates to AI helper recommendations", "P0 - Critical", "High"),
        ("Direct request creation sets PRIVATE badge and targetHelperId", "Functional", "From Helper Profile", "1. Tap Request Help on helper\n2. Submit", "targetHelperId", "Request assigned directly to target helper", "P0 - Critical", "High"),
        ("Direct request to self is blocked with error message", "Negative", "Self helper ID", "1. Attempt direct request to self", "self_id", "422 error shown; request blocked", "P1 - High", "High"),
        ("All 10 official categories render in horizontal scroll row", "UI", "CreateRequestScreen", "1. Scroll category row", "10 categories", "All 10 capsules accessible", "P1 - High", "Medium"),
        ("Request details screen displays full title, description, category, location, time", "UI", "Request exists", "1. Tap request card", "req_id", "All fields match backend DTO", "P1 - High", "High"),
        ("Requester can cancel own OPEN request", "Functional", "Own OPEN request", "1. Open My Posted Requests\n2. Cancel", "OPEN req", "Status updates to CANCELLED", "P1 - High", "High"),
        ("Non-owner cannot cancel another user's request", "Security", "Other user request", "1. View community request", "other req", "Cancel button absent; backend enforces 403", "P0 - Critical", "Critical"),
        ("Create Request Back button returns cleanly without submitting", "Navigation", "CreateRequestScreen", "1. Tap top bar Back", "N/A", "Returns to previous screen", "P2 - Medium", "Low"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in req_extra:
        cases.append(_case(idx, "Create Request & Categories", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    # 6. Request Listing, Filtering & Community/Private Flows (30)
    for cat_name in CATEGORIES_10:
        cases.append(_case(
            idx, "Browse & Filter Requests", "Functional",
            f"HomeScreen and NearbyRequestsScreen filter correctly by '{cat_name}'",
            "Open requests exist",
            f"1. Tap '{cat_name}' filter capsule\n2. Inspect list",
            cat_name, f"Only OPEN requests matching '{cat_name}' are displayed",
            "P1 - High", "Medium",
        ))
        idx += 1
    filter_extra = [
        ("HomeScreen 'All' filter displays all OPEN community requests", "Functional", "HomeScreen", "1. Tap All capsule", "All", "All categories shown", "P1 - High", "Medium"),
        ("Legacy 'Pet Help' request displays under 'Pet Care' filter", "Compatibility", "Legacy Pet Help row", "1. Select Pet Care filter", "Pet Help", "Legacy Pet Help request remains visible", "P1 - High", "High"),
        ("Legacy 'Books' request remains distinct and does not merge into 'Tutoring'", "Compatibility", "Legacy Books row", "1. Select Tutoring filter", "Books", "Books request is NOT falsely shown under Tutoring", "P1 - High", "Medium"),
        ("Newly created request on Website appears in Android Nearby Requests after poll/refresh", "Sync", "Shared PHP backend", "1. Create request on web\n2. Wait/refresh Android", "web req", "New request appears with matching fields", "P0 - Critical", "Critical"),
        ("Automatic polling refreshes HomeScreen without manual pull-to-refresh", "Functional", "HomeScreen active", "1. Keep HomeScreen open\n2. Create request from peer", "polling", "List updates automatically", "P1 - High", "High"),
        ("Neighborhood location picker updates user neighborhood and refetches nearby requests", "Functional", "HomeScreen", "1. Tap location pill\n2. Select neighborhood", "Greenwood", "Feed refreshes for selected area", "P1 - High", "Medium"),
        ("Empty state card renders cleanly when filtered category has 0 requests", "UI", "Empty filter result", "1. Filter unused category", "empty", "GlassEmptyState shown cleanly", "P2 - Medium", "Low"),
        ("NearbyRequestsScreen bottom navigation tab highlights active route", "UI", "NearbyRequestsScreen", "1. Open Nearby tab", "N/A", "Tab highlighted accurately", "P2 - Medium", "Low"),
        ("My Posted Requests lists only requests created by logged-in user", "Functional", "Profile -> My Posted", "1. Open My Posted Requests", "current_user", "Only own requests displayed", "P1 - High", "High"),
        ("My Accepted Tasks lists only tasks assigned to logged-in user", "Functional", "Profile -> Accepted Tasks", "1. Open My Accepted Tasks", "current_user", "Only own accepted tasks displayed", "P1 - High", "High"),
        ("Private targeted request does not appear in unrelated helpers' community feed", "Privacy", "Private request to Helper A", "1. Login as Helper B\n2. Check Nearby", "target=A", "Private request hidden from Helper B", "P0 - Critical", "Critical"),
        ("Targeted helper sees direct request and can accept or decline it", "Functional", "Private request to Helper A", "1. Login as Helper A\n2. View request", "target=A", "Accept & Decline actions available", "P0 - Critical", "High"),
        ("Request card displays accurate category icon for all 10 categories", "UI", "HomeScreen", "1. Inspect icons per category", "10 categories", "Distinct Material icon matches category", "P2 - Medium", "Low"),
        ("Request card displays requester avatar or fallback initials cleanly", "UI", "HomeScreen", "1. Inspect requester avatar", "avatar_url", "Loads image or fallback initials", "P2 - Medium", "Low"),
        ("Request detail hides private requester coordinates until accepted", "Privacy", "OPEN community request", "1. View request as non-assigned helper", "OPEN", "Neighborhood shown; exact coords protected", "P0 - Critical", "High"),
        ("Urgent badge renders prominently when is_urgent is true", "UI", "Urgent request", "1. View urgent request card", "is_urgent=true", "Urgent badge clearly visible", "P2 - Medium", "Low"),
        ("Pull-to-refresh / manual refresh recovers after transient network error", "Resilience", "Network restored", "1. Trigger refresh", "N/A", "Reloads latest requests cleanly", "P1 - High", "High"),
        ("Request thumbnail falls back to category placeholder when photo_url is null", "UI", "Request without photo", "1. View request card", "photoUrl=null", "Category-specific placeholder shown", "P2 - Medium", "Low"),
        ("Request thumbnail never shows Groceries image for Pet Care or Transport", "UI", "Pet Care / Transport req", "1. View cards", "Pet Care", "Category-matched drawable displayed", "P2 - Medium", "Low"),
        ("Tapping request card opens HelpRequestDetailScreen with correct ID", "Navigation", "HomeScreen", "1. Tap card", "req_id", "Opens exact request detail", "P0 - Critical", "High"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in filter_extra:
        cases.append(_case(idx, "Browse & Filter Requests", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    # 7. Helper Matching, Acceptance, Active Task & Live Location (35)
    task_scenarios = [
        ("RecommendedHelpersScreen displays ranked helpers with qualitative match labels", "Functional", "Request category Repairs", "1. Open Recommended Helpers", "Repairs", "Ranked helpers + qualitative reasons shown", "P0 - Critical", "High"),
        ("HelperProfileScreen displays helper bio, rating, tasks done, and skills FlowRow", "UI", "RecommendedHelpers", "1. Tap helper card", "helper_id", "Full helper profile displayed", "P1 - High", "Medium"),
        ("Helper accepting OPEN community request transitions status to IN_PROGRESS", "Functional", "OPEN request, non-owner", "1. Open request\n2. Tap Accept Help Request", "req_id", "Status -> IN_PROGRESS, assigned to helper", "P0 - Critical", "Critical"),
        ("Second helper attempting to accept already-taken task sees 409 Conflict message", "Concurrency", "Already IN_PROGRESS", "1. Second helper taps Accept", "req_id", "Shows clear 409 already accepted error", "P0 - Critical", "Critical"),
        ("Requester cannot accept their own help request", "Authorization", "Own OPEN request", "1. View own request", "requester=helper", "Accept button hidden; backend returns 403", "P0 - Critical", "Critical"),
        ("Helper declining targeted request notifies requester cleanly", "Functional", "Direct request", "1. Tap Decline", "req_id", "Request declined/reopened cleanly", "P1 - High", "High"),
        ("ConfirmTaskStartScreen opens before ActiveTask workflow", "Navigation", "Accepted task", "1. Tap Confirm Start", "req_id", "Confirm start screen displays checklist", "P1 - High", "Medium"),
        ("ActiveTaskScreen checks location permission when tapping Start Task & Share Live Location", "Permission", "Permission missing", "1. Tap Start Task & Share Live Location", "no permission", "Runtime ACCESS_FINE/COARSE_LOCATION prompt shown", "P0 - Critical", "Critical"),
        ("ActiveTaskScreen prompts Android system LocationSettings dialog when GPS is OFF", "Permission", "Permission granted, GPS OFF", "1. Tap Start Task & Share Live Location", "GPS off", "Android system Location enablement resolution dialog opens", "P0 - Critical", "Critical"),
        ("Enabling GPS in system dialog automatically resumes live location tracking", "Functional", "GPS OFF -> user clicks Turn On", "1. Tap Turn On in system dialog", "GPS enabled", "HelperLocationService starts and tracking UI updates", "P0 - Critical", "Critical"),
        ("Canceling system Location dialog does NOT mark tracking as started", "Negative", "GPS OFF -> user cancels", "1. Tap No thanks in dialog", "cancelled", "Tracking stays inactive; helpful message displayed", "P0 - Critical", "High"),
        ("Denying location permission shows guidance without starting tracking", "Negative", "Permission denied", "1. Deny location permission", "denied", "Tracking stays off; permission guidance appears", "P1 - High", "High"),
        ("ActiveTaskScreen prevents duplicate tracking sessions on rapid taps", "Stability", "Tracking starting", "1. Double-tap Start Task & Share", "rapid tap", "Single tracking session started", "P1 - High", "High"),
        ("HelperLocationService MODE_TASK sends live lat/lng updates to backend", "Functional", "Tracking active", "1. Start task tracking\n2. Move mock GPS", "lat/lng", "POST /api/tasks/{id}/location updates coordinates", "P0 - Critical", "Critical"),
        ("TrackHelperScreen displays live helper marker, distance, and ETA for requester", "Functional", "Helper sharing live location", "1. Open Track Helper as requester", "req_id", "OSMDroid map renders helper marker & ETA", "P0 - Critical", "High"),
        ("TrackHelperScreen handles unavailable requester GPS without fabricated fallback coords", "Functional", "Requester GPS null", "1. Open Track Helper without GPS", "null coords", "Does not plot fake Chennai coordinates", "P0 - Critical", "High"),
        ("TrackHelperScreen updates marker smoothly when helper location changes", "Functional", "Active tracking", "1. Update mock GPS\n2. Wait poll interval", "new coords", "Marker moves to updated position", "P1 - High", "High"),
        ("Stop live location sharing deactivates tracking on backend", "Functional", "Active tracking", "1. Tap Stop Sharing", "req_id", "is_active=false on GET /api/tasks/{id}/location", "P1 - High", "High"),
        ("Open Chat from ActiveTaskScreen opens private conversation with requester", "Navigation", "ActiveTaskScreen", "1. Tap Message Requester", "conv_id", "Opens ChatScreen for that task", "P1 - High", "Medium"),
        ("6-parameter matching weights badge shows Skills 30%, Proximity 20%, Avail 20%, Ratings 15%, Rel 10%, Workload 5%", "UI", "RecommendedHelpersScreen", "1. Inspect weights bar", "6 params", "All 6 parameter pills displayed", "P2 - Medium", "Low"),
        ("Other category request still returns available verified helpers in recommendations", "Functional", "Category=Other", "1. Create Other request\n2. Find Helpers", "Other", "Eligible verified helpers listed without rejection", "P0 - Critical", "High"),
        ("Helper lacking required Repairs skill is excluded from Repairs recommendations", "Functional", "Helper without Repairs skill", "1. Request Repairs\n2. Check list", "Repairs", "Non-matching helper excluded", "P1 - High", "High"),
        ("Unavailable helper (is_available_today=0) ranks lower than available helper", "Functional", "Both helpers skilled", "1. Compare ranking", "availability", "Available helper ranks higher", "P2 - Medium", "Medium"),
        ("ActiveTaskScreen displays task title, category, requester name, and location", "UI", "ActiveTaskScreen", "1. Open Active Task", "task_id", "All task details match request", "P1 - High", "Medium"),
        ("Android 12+ approximate location (COARSE only) handled gracefully without crash", "Compatibility", "Approximate location granted", "1. Grant COARSE only\n2. Start tracking", "COARSE", "Handles coarse fix cleanly", "P1 - High", "High"),
        ("Foreground service notification appears while HelperLocationService MODE_TASK runs", "Lifecycle", "Tracking started", "1. Pull down notification shade", "FGS", "Persistent location sharing notification active", "P1 - High", "Medium"),
        ("Killing task or completing task stops HelperLocationService cleanly", "Lifecycle", "Tracking active", "1. Complete task", "req_id", "Foreground service stops", "P1 - High", "High"),
        ("Unauthorized third user blocked from viewing task live location (403)", "Security", "Unassigned user C", "1. Request GET /api/tasks/{id}/location as C", "token C", "Access denied cleanly", "P0 - Critical", "Critical"),
        ("Leaderboard screen ranks top helpers by points and completed tasks", "Functional", "HelperLeaderboardScreen", "1. Open Leaderboard", "N/A", "Sorted helper rankings displayed", "P2 - Medium", "Medium"),
        ("Helper profile Connect/Chat button opens direct messaging thread", "Navigation", "HelperProfileScreen", "1. Tap Message", "helper_id", "Navigates to private chat thread", "P1 - High", "Medium"),
        ("ActiveTaskScreen Navigate to Location button opens map/directions intent", "Functional", "ActiveTaskScreen", "1. Tap directions", "coords", "Opens external map or shows no-coords alert", "P2 - Medium", "Low"),
        ("ActiveTaskScreen Proceed to Submit Completion navigates to SubmitCompletionScreen", "Navigation", "ActiveTaskScreen", "1. Tap Complete Task", "task_id", "Opens SubmitCompletionScreen", "P0 - Critical", "High"),
        ("Matching explanation reasons list why helper was recommended", "UI", "RecommendedHelpersScreen", "1. Inspect helper card chips", "reasons", "Displays human-readable matching reasons", "P2 - Medium", "Low"),
        ("TrackHelperScreen handles helper not yet sharing without permanently stopping poll", "Resilience", "Helper accepted, hasn't started", "1. Open Track Helper\n2. Helper starts 10s later", "delayed start", "Polling continues and picks up location once active", "P1 - High", "High"),
        ("Helper cannot accept request if already unassigned or cancelled", "Negative", "CANCELLED request", "1. Attempt accept", "CANCELLED", "Backend rejects cleanly", "P1 - High", "Medium"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in task_scenarios:
        cases.append(_case(idx, "Helpers, Tasks & Tracking", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    # 8. Evidence Upload, Verification & Points (25)
    evidence_scenarios = [
        ("SubmitCompletionScreen allows selecting JPEG/PNG proof photo from gallery", "Functional", "IN_PROGRESS task, helper", "1. Open Submit Completion\n2. Pick image", "proof.jpg", "Preview bitmap renders cleanly", "P0 - Critical", "High"),
        ("SubmitCompletionScreen requires completion notes or proof upload cleanly", "Validation", "SubmitCompletionScreen", "1. Leave empty\n2. Tap Submit", "empty", "Shows validation message", "P1 - High", "Medium"),
        ("Helper submitting completion transitions task to PENDING_VERIFICATION", "Functional", "IN_PROGRESS task, helper", "1. Upload proof\n2. Enter notes\n3. Submit", "notes+photo", "Status becomes PENDING_VERIFICATION", "P0 - Critical", "Critical"),
        ("Duplicate completion submission by helper is blocked with 409 Conflict", "Negative", "PENDING_VERIFICATION", "1. Attempt second submit", "task_id", "409 error shown; no duplicate submit", "P1 - High", "High"),
        ("Requester cannot submit completion on their own request (403)", "Authorization", "Requester account", "1. Attempt submit completion", "requester", "Action hidden/rejected with 403", "P0 - Critical", "Critical"),
        ("VerifyCompletionScreen displays uploaded evidence photo via authorized stream", "Functional", "PENDING_VERIFICATION, requester", "1. Open Verify Completion", "evidence_url", "Proof photo loads with Bearer auth", "P0 - Critical", "Critical"),
        ("VerifyCompletionScreen displays helper completion notes", "UI", "PENDING_VERIFICATION", "1. Open Verify Completion", "notes", "Notes displayed accurately", "P1 - High", "Medium"),
        ("Requester star rating selector allows choosing 1 to 5 stars", "UI", "VerifyCompletionScreen", "1. Tap star 4", "rating=4", "4 stars highlighted", "P1 - High", "Medium"),
        ("Requester approving completion transitions task to COMPLETED", "Functional", "PENDING_VERIFICATION, requester", "1. Select 5 stars\n2. Enter feedback\n3. Tap Verify & Approve", "rating=5", "Status becomes COMPLETED", "P0 - Critical", "Critical"),
        ("Approving completion awards +150 community points to helper exactly once", "Functional", "Task verified", "1. Approve completion\n2. Check helper points", "+150 pts", "Helper points += 150; requester points unchanged", "P0 - Critical", "Critical"),
        ("Repeated verify call cannot duplicate +150 community points", "Security", "Already COMPLETED", "1. Re-trigger verify", "task_id", "Server rejects duplicate award", "P0 - Critical", "Critical"),
        ("Approving completion increments helper completed_tasks_count and recalculates rating", "Functional", "Task verified with 4 stars", "1. Verify with 4 stars\n2. Inspect helper profile", "rating=4", "Helper completed_tasks_count +1 and avg rating updated", "P0 - Critical", "High"),
        ("Approving completion updates helper reliability percentage from 0% to 100%", "Functional", "First task verified", "1. Verify 1st task\n2. Open helper Profile", "1st task", "Reliability updates from 0% to 100%", "P0 - Critical", "High"),
        ("Helper is blocked from verifying their own task completion (403)", "Authorization", "Helper on PENDING_VERIFICATION", "1. Attempt verify as helper", "helper", "Verify button unavailable; 403 enforced", "P0 - Critical", "Critical"),
        ("Unauthorized third user cannot view task evidence photo", "Privacy", "Third user C", "1. Request evidence photo as C", "token C", "403 Forbidden returned", "P0 - Critical", "Critical"),
        ("TaskHistoryScreen displays completed tasks with timestamps and ratings", "Functional", "Completed tasks exist", "1. Open Task History", "COMPLETED", "Real DB completed tasks listed", "P1 - High", "Medium"),
        ("TaskHistoryScreen shows empty state when user has zero completed tasks", "UI", "New user", "1. Open Task History", "0 tasks", "Empty state displayed cleanly", "P2 - Medium", "Low"),
        ("Upload evidence photo rejects oversized file (>5MB)", "Validation", "SubmitCompletionScreen", "1. Pick >5MB file", "6MB.jpg", "File size error displayed", "P2 - Medium", "Medium"),
        ("Upload evidence rejects non-image file format", "Security", "Invalid mime", "1. Attempt .txt/.php upload", "bad.php", "Backend rejects unsupported file type (422)", "P0 - Critical", "Critical"),
        ("VerifyCompletionScreen feedback text saves into ratings table", "Functional", "VerifyCompletionScreen", "1. Enter feedback text\n2. Verify", "Great help!", "Review text persisted", "P2 - Medium", "Medium"),
        ("Helper receives TASK_UPDATE notification when completion is verified", "Functional", "Task verified", "1. Check helper notifications", "TASK_UPDATE", "Completion Verified +150 Points notification present", "P1 - High", "High"),
        ("Requester receives notification when helper submits completion evidence", "Functional", "Completion submitted", "1. Check requester notifications", "PENDING_VERIFICATION", "Notification prompts requester to verify", "P1 - High", "High"),
        ("Evidence photo loads reliably in both Ocean Light and Night-Water Dark themes", "UI", "Dark mode", "1. Toggle dark theme\n2. View Verify Completion", "dark mode", "Photo & borders contrast properly", "P2 - Medium", "Low"),
        ("SubmitCompletionScreen handles network drop mid-upload cleanly", "Resilience", "Network interrupted", "1. Drop network\n2. Tap Submit", "offline", "Shows retryable error without losing notes", "P1 - High", "High"),
        ("Requester can reject/request revision or navigate back cleanly on Verify screen", "Usability", "VerifyCompletionScreen", "1. Inspect action buttons", "N/A", "Clean navigation and safe back action", "P2 - Medium", "Low"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in evidence_scenarios:
        cases.append(_case(idx, "Evidence & Verification", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    # 9. Notifications, Deep Links & Chat (20)
    notif_chat_scenarios = [
        ("NotificationsScreen lists unread and read notifications in chronological order", "Functional", "Notifications exist", "1. Open Notifications", "N/A", "Notifications rendered cleanly", "P1 - High", "Medium"),
        ("Tapping unread notification marks it as read and updates badge count", "Functional", "Unread notification", "1. Tap notification", "notif_id", "POST /api/notifications/{id}/read called; count decrements", "P1 - High", "High"),
        ("Mark All Read updates all notifications to read state", "Functional", "Unread > 0", "1. Tap Mark All Read", "N/A", "Badge count resets to 0", "P1 - High", "Medium"),
        ("Clear All Notifications removes notifications cleanly", "Functional", "Notifications > 0", "1. Tap Clear All", "N/A", "List empties cleanly", "P2 - Medium", "Medium"),
        ("HomeScreen bell badge displays exact unread notification count", "UI", "2 unread notifications", "1. View HomeScreen header", "unread=2", "Badge shows '2'", "P1 - High", "Medium"),
        ("FCM foreground notification banner appears for incoming chat message", "Functional", "App in foreground", "1. Peer sends message\n2. Observe notification", "FCM", "Notification received without crash", "P1 - High", "High"),
        ("FCM background notification tap launches deep link to target screen", "Deep Link", "App in background", "1. Tap system notification", "intent", "Opens linked task/SOS/chat screen", "P0 - Critical", "High"),
        ("FCM closed-app SOS notification launches OPEN_SOS_DETAIL on tap", "Deep Link", "App killed", "1. Receive SOS push\n2. Tap notification", "OPEN_SOS_DETAIL", "App launches directly to SOS details", "P0 - Critical", "Critical"),
        ("MessagesScreen lists active private conversations with last message preview", "Functional", "Conversations exist", "1. Open Messages tab", "N/A", "Conversation list rendered", "P1 - High", "Medium"),
        ("Sending chat message appends message immediately and persists to DB", "Functional", "ChatScreen open", "1. Type message\n2. Tap Send", "Hello neighbor!", "Message appears and survives refresh", "P0 - Critical", "Critical"),
        ("Empty/whitespace chat message cannot be sent", "Validation", "ChatScreen open", "1. Enter '   '\n2. Tap Send", "   ", "Send ignored/disabled", "P2 - Medium", "Low"),
        ("Rapid double-tap Send does not create duplicate messages (idempotency key)", "Concurrency", "ChatScreen open", "1. Double-tap Send", "client_message_id", "Single row persisted in DB", "P1 - High", "High"),
        ("Incoming chat message from peer appears via polling without manual reload", "Functional", "ChatScreen open", "1. Peer sends message\n2. Wait poll", "peer msg", "Message appears automatically", "P1 - High", "High"),
        ("Third-party user cannot read or send to private conversation (403)", "Security", "User C", "1. Attempt read/send to A-B thread", "token C", "403 Forbidden enforced", "P0 - Critical", "Critical"),
        ("ChatScreen scrolls automatically to newest message on send", "Usability", "Long thread", "1. Send message", "new msg", "Viewport scrolls to bottom", "P2 - Medium", "Low"),
        ("POST_NOTIFICATIONS runtime permission handled cleanly on Android 13+", "Permission", "Android 13+", "1. Trigger notification permission prompt", "POST_NOTIFICATIONS", "Handles grant or deny gracefully", "P1 - High", "High"),
        ("FCM token refreshes and re-registers via /api/users/fcm-token", "Functional", "Logged-in user", "1. Trigger onNewToken", "new_token", "Token synced to backend", "P1 - High", "High"),
        ("Notification tap for REQUEST_ASSIGNED opens HelpRequestDetailScreen", "Deep Link", "REQUEST_ASSIGNED notif", "1. Tap notification", "req_id", "Navigates to exact request", "P1 - High", "High"),
        ("Chat messages preserve special characters and emojis safely", "Functional", "ChatScreen", "1. Send emoji & punctuation", "👋 Thanks!", "Rendered verbatim without corruption", "P2 - Medium", "Low"),
        ("MessagesScreen empty state displays cleanly when user has 0 threads", "UI", "New user", "1. Open Messages", "0 threads", "Empty state message shown", "P2 - Medium", "Low"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in notif_chat_scenarios:
        cases.append(_case(idx, "Notifications & Chat", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    # 10. SOS Emergency Workflow (20)
    sos_scenarios = [
        ("HomeScreen SOS Emergency button opens SosEmergencyScreen", "Navigation", "HomeScreen", "1. Tap SOS Emergency button", "N/A", "SOS screen opens", "P0 - Critical", "Critical"),
        ("Creating SOS emergency dispatches POST /api/sos with description & GPS", "Functional", "SosEmergencyScreen", "1. Enter emergency description\n2. Trigger SOS", "Medical emergency", "SOS created in ACTIVE state", "P0 - Critical", "Critical"),
        ("Initial SOS creation immediately triggers FCM push notification to nearby helpers", "Functional", "Nearby helper logged in", "1. Trigger SOS on Device 1\n2. Check Device 2", "SOS_ACTIVE", "Device 2 receives immediate SOS push alert", "P0 - Critical", "Critical"),
        ("Requester cannot respond to their own SOS emergency", "Authorization", "Own active SOS", "1. View own SOS", "requester=self", "Respond button hidden; 403 enforced", "P0 - Critical", "Critical"),
        ("Nearby helper sees active SOS banner and can tap Respond", "Functional", "Active SOS nearby", "1. Open SOS list as helper\n2. Tap Respond", "sos_id", "Helper assigned as responder", "P0 - Critical", "Critical"),
        ("SOS responder tapping 'On the Way' transitions status and notifies requester", "Functional", "Responder assigned", "1. Tap On the Way", "SOS_ON_THE_WAY", "Status updates and requester receives push", "P0 - Critical", "Critical"),
        ("SOS responder tapping 'Arrived' transitions status and notifies requester", "Functional", "Status ON_THE_WAY", "1. Tap Arrived", "SOS_ARRIVED", "Status updates and requester receives push", "P0 - Critical", "Critical"),
        ("SOS responder tapping 'Complete SOS' moves to SOS_COMPLETION_PENDING", "Functional", "Status ARRIVED", "1. Tap Complete SOS", "SOS_COMPLETION_PENDING", "Awaits requester confirmation", "P0 - Critical", "Critical"),
        ("Requester confirming SOS completion marks SOS COMPLETED and awards helper-only bonus", "Functional", "SOS_COMPLETION_PENDING", "1. Tap Confirm Completion as requester", "sos_id", "Helper receives SOS bonus points; requester receives 0", "P0 - Critical", "Critical"),
        ("Helper cannot self-confirm SOS completion to claim bonus points (403)", "Security", "SOS_COMPLETION_PENDING", "1. Attempt confirm as helper", "helper token", "Rejected with 403 Forbidden", "P0 - Critical", "Critical"),
        ("SOS live location MODE_SOS streams responder coordinates to backend", "Functional", "SOS ON_THE_WAY", "1. Start SOS response\n2. Inspect location updates", "MODE_SOS", "Coordinates updated on /api/sos/{id}/location", "P0 - Critical", "Critical"),
        ("SOS map displays responder route/marker to requester safely", "Functional", "Active SOS", "1. View SOS tracking map", "sos_id", "Map renders responder and emergency markers", "P1 - High", "High"),
        ("Requester can cancel active SOS emergency cleanly", "Functional", "Active SOS, requester", "1. Tap Cancel SOS\n2. Confirm", "sos_id", "SOS cancelled; tracking stops", "P1 - High", "High"),
        ("Report Problem action logs issue on active SOS cleanly", "Functional", "Active SOS", "1. Tap Report Problem\n2. Enter details", "issue", "Problem report submitted", "P2 - Medium", "Medium"),
        ("SOS description validates non-empty input before submitting", "Validation", "SosEmergencyScreen", "1. Leave description blank\n2. Submit", "''", "Validation error shown", "P1 - High", "Medium"),
        ("SOS completed count and SOS bonus points increment on Profile after confirmation", "Functional", "SOS confirmed", "1. Open helper Profile", "sos_bonus", "SOS Contribution card reflects updated totals", "P1 - High", "High"),
        ("Multiple helpers attempting to respond simultaneously handled without race crash", "Concurrency", "Active SOS", "1. Two helpers tap Respond", "sos_id", "First succeeds; second handled cleanly", "P1 - High", "High"),
        ("One invalid FCM token does not block SOS push to other eligible helpers", "Resilience", "1 invalid + 1 valid token", "1. Trigger SOS", "tokens", "Valid helper still receives SOS push", "P0 - Critical", "Critical"),
        ("SOS map stops location service automatically when SOS completes or cancels", "Lifecycle", "SOS completed", "1. Confirm SOS completion", "sos_id", "HelperLocationService stops cleanly", "P1 - High", "High"),
        ("SOS coordinates are never exposed to unrelated non-participating users", "Privacy", "Unrelated user C", "1. Query /api/sos/{id}/location as C", "token C", "403 Forbidden enforced", "P0 - Critical", "Critical"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in sos_scenarios:
        cases.append(_case(idx, "SOS Emergency", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    # 11. Network Failures, Offline, Permissions, Lifecycle & Usability (20)
    stability_scenarios = [
        ("Airplane mode during Home refresh shows retry banner without crash", "Resilience", "HomeScreen", "1. Enable airplane mode\n2. Refresh", "offline", "Error/retry state shown; no crash", "P0 - Critical", "High"),
        ("Reconnecting Wi-Fi after offline mode recovers API sync cleanly", "Resilience", "Offline -> Online", "1. Restore Wi-Fi\n2. Retry", "online", "Requests & profile sync cleanly", "P1 - High", "High"),
        ("Slow 3G network timeout handled gracefully with loading indicator", "Performance", "Throttled network", "1. Throttle network\n2. Load requests", "slow 3G", "Spinner shown; timeout handled cleanly", "P1 - High", "Medium"),
        ("HTTP 500 server error displays friendly error message without stack trace", "Resilience", "Mocked 500", "1. Trigger 500 response", "500", "Generic friendly error shown; no internal trace", "P0 - Critical", "High"),
        ("Malformed JSON API response handled gracefully without unhandled exception", "Resilience", "Corrupt body", "1. Receive non-JSON 200", "<html>", "Handled cleanly without crash", "P1 - High", "High"),
        ("App backgrounded for 5 minutes and resumed refreshes active state", "Lifecycle", "HomeScreen", "1. Background 5 min\n2. Resume", "lifecycle", "Session and data refresh cleanly", "P1 - High", "Medium"),
        ("Low-memory process death restores session via SessionManager on relaunch", "Lifecycle", "Logged in", "1. Kill process via adb\n2. Relaunch", "process death", "Restores authenticated session", "P1 - High", "High"),
        ("Permission permanently denied (Don't Ask Again) shows clear guidance", "Permission", "Location permanently denied", "1. Tap Use Location", "never ask", "Guides user to app settings cleanly", "P1 - High", "High"),
        ("Screen rotation on CreateRequestScreen preserves entered title and description", "Lifecycle", "Draft typed", "1. Type text\n2. Rotate screen", "rotation", "Compose state preserved cleanly", "P2 - Medium", "Medium"),
        ("Large system font scale (1.3x) does not clip buttons or labels", "Accessibility", "Font scale 1.3x", "1. Set large font\n2. Inspect screens", "1.3x font", "All text readable without overlap", "P2 - Medium", "Medium"),
        ("TalkBack content descriptions present on navigation icons and buttons", "Accessibility", "TalkBack enabled", "1. Traverse Home & CreateRequest", "a11y", "Meaningful labels announced", "P2 - Medium", "Medium"),
        ("Night-Water Dark mode contrast meets readability on all form fields", "UI", "Dark mode", "1. Enable Dark mode\n2. Inspect forms", "dark mode", "Text and placeholders clearly legible", "P1 - High", "Medium"),
        ("Ocean Light mode contrast meets readability on all cards and chips", "UI", "Light mode", "1. Enable Light mode\n2. Inspect cards", "light mode", "Clean contrast and glass borders", "P1 - High", "Medium"),
        ("Scrolling 50+ requests in NearbyRequestsScreen maintains smooth frame rate", "Performance", "50+ requests", "1. Fling scroll LazyColumn", "50 items", "No ANR or image cross-contamination", "P2 - Medium", "Medium"),
        ("Long 500-char description wraps cleanly inside RequestDetailScreen", "UI", "Long description", "1. Submit 500-char text\n2. View Detail", "500 chars", "Wraps cleanly without horizontal overflow", "P2 - Medium", "Low"),
        ("Special characters (<script>, quotes, Unicode) render safely as plain text", "Security", "Special chars input", "1. Submit text with <script> & emojis", "<script>", "Rendered literally as plain text", "P1 - High", "High"),
        ("Bottom navigation bar hides cleanly on detail/form screens", "UI", "CreateRequest / Detail", "1. Open CreateRequest", "N/A", "Bottom bar not obscuring Submit CTA", "P2 - Medium", "Low"),
        ("IME keyboard resize keeps bottom action button reachable on small screen (360dp)", "UI", "360dp viewport", "1. Focus bottom input", "small screen", "imePadding scrolls smoothly", "P2 - Medium", "Medium"),
        ("Biometric/Use-Biometric permission does not block standard login", "Compatibility", "Device without fingerprint", "1. Login on emulator", "no bio", "Standard password login works", "P2 - Medium", "Low"),
        ("Clean exit via system back from Home prompts or minimizes cleanly without error", "Stability", "HomeScreen", "1. Press Back on Home", "N/A", "Exits/minimizes cleanly", "P2 - Medium", "Low"),
    ]
    for sc, cat, pre, st, dt, ex, pr, sv in stability_scenarios:
        cases.append(_case(idx, "Stability & Lifecycle", cat, sc, pre, st, dt, ex, pr, sv))
        idx += 1

    assert len(cases) == 300, f"Expected 300 Android cases, got {len(cases)}"
    return cases

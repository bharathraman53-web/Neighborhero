package com.neighborhero.neighborhero.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.neighborhero.neighborhero.MainActivity
import com.neighborhero.neighborhero.data.model.NotificationType
import com.neighborhero.neighborhero.data.model.RequestStatus
import com.neighborhero.neighborhero.data.network.NetworkClient
import kotlinx.coroutines.launch
import com.neighborhero.neighborhero.feature.auth.CommunityOnboardingScreen
import com.neighborhero.neighborhero.feature.auth.CreateAccountScreen
import com.neighborhero.neighborhero.feature.auth.CreateProfileScreen
import com.neighborhero.neighborhero.feature.auth.ForgotPasswordScreen
import com.neighborhero.neighborhero.feature.auth.LoginScreen
import com.neighborhero.neighborhero.feature.chat.ChatScreen
import com.neighborhero.neighborhero.feature.helpers.HelperLeaderboardScreen
import com.neighborhero.neighborhero.feature.helpers.HelperProfileScreen
import com.neighborhero.neighborhero.feature.helpers.RecommendedHelpersScreen
import com.neighborhero.neighborhero.feature.home.HomeScreen
import com.neighborhero.neighborhero.feature.notifications.NotificationsScreen
import com.neighborhero.neighborhero.feature.profile.EditProfileScreen
import com.neighborhero.neighborhero.feature.profile.ProfileAndSettingsScreen
import com.neighborhero.neighborhero.feature.requests.CreateRequestScreen
import com.neighborhero.neighborhero.feature.requests.HelpRequestDetailsScreen
import com.neighborhero.neighborhero.feature.requests.MyRequestsScreen
import com.neighborhero.neighborhero.feature.requests.NearbyRequestsScreen
import com.neighborhero.neighborhero.feature.settings.ChangePasswordScreen
import com.neighborhero.neighborhero.feature.settings.SettingsAndPrivacyScreen
import com.neighborhero.neighborhero.feature.sos.SOSTrackingScreen
import com.neighborhero.neighborhero.feature.sos.SosEmergencyDetailsScreen
import com.neighborhero.neighborhero.feature.sos.SosEmergencyScreen
import com.neighborhero.neighborhero.feature.task.ActiveTaskScreen
import com.neighborhero.neighborhero.feature.task.ConfirmTaskStartScreen
import com.neighborhero.neighborhero.feature.task.MyAcceptedTasksScreen
import com.neighborhero.neighborhero.feature.task.SubmitCompletionScreen
import com.neighborhero.neighborhero.feature.task.TaskHistoryScreen
import com.neighborhero.neighborhero.feature.task.TrackHelperScreen
import com.neighborhero.neighborhero.feature.task.VerifyTaskCompletionScreen
import com.neighborhero.neighborhero.feature.welcome.SplashScreen
import com.neighborhero.neighborhero.feature.welcome.WelcomeScreen
import com.neighborhero.neighborhero.viewmodel.AuthViewModel
import com.neighborhero.neighborhero.viewmodel.ChatViewModel
import com.neighborhero.neighborhero.viewmodel.HelpRequestViewModel
import com.neighborhero.neighborhero.viewmodel.HelperViewModel
import com.neighborhero.neighborhero.viewmodel.HomeViewModel
import com.neighborhero.neighborhero.viewmodel.SosEmergencyViewModel
import com.neighborhero.neighborhero.viewmodel.TaskViewModel

private fun navigateTopLevel(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun AppNavigation(
    navController: NavHostController = rememberNavController(),
    homeViewModel: HomeViewModel = viewModel(),
    requestViewModel: HelpRequestViewModel = viewModel(),
    helperViewModel: HelperViewModel = viewModel(),
    chatViewModel: ChatViewModel = viewModel(),
    taskViewModel: TaskViewModel = viewModel(),
    authViewModel: AuthViewModel = viewModel(),
    sosViewModel: SosEmergencyViewModel = viewModel(),
    pendingSosDeepLink: MainActivity.SosDeepLink? = null,
    onConsumePendingSos: () -> Unit = {}
) {
    val currentUser by homeViewModel.currentUser.collectAsState()
    val requests by requestViewModel.requests.collectAsState()
    val helpers by helperViewModel.helpers.collectAsState()
    val recommendedHelpers by helperViewModel.recommendedHelpers.collectAsState()
    val chatMessages by chatViewModel.messages.collectAsState()
    val notifications by homeViewModel.notifications.collectAsState()
    val selectedLocation by homeViewModel.selectedLocation.collectAsState()
    val myActiveSos by sosViewModel.myActiveEmergency.collectAsState()
    val unreadNotificationCount = remember(notifications) { notifications.count { !it.isRead } }
    val coroutineScope = rememberCoroutineScope()

    val currentBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoutePattern = currentBackStackEntry?.destination?.route

    fun resolveSosRoute(dl: MainActivity.SosDeepLink): String {
        val uid = currentUser.id.ifBlank { com.neighborhero.neighborhero.data.network.SessionManager.getUserId().orEmpty() }
        return SosDeepLinkRouter.resolveSosRoute(dl, myActiveSos, uid)
    }

    fun navigateToSosSafely(dl: MainActivity.SosDeepLink) {
        val existingId = navController.currentBackStackEntry?.arguments?.getString("emergencyId")
        val onSosScreenForSameId = SosDeepLinkRouter.isOnSosScreenForSameId(
            currentRoutePattern = currentRoutePattern,
            currentEmergencyIdArg = existingId,
            targetEmergencyId = dl.emergencyId
        )

        if (onSosScreenForSameId) {
            sosViewModel.loadEmergencyDetails(dl.emergencyId, silent = true)
            sosViewModel.fetchSosLiveLocation(dl.emergencyId)
        } else {
            val dest = resolveSosRoute(dl)
            navController.navigate(dest) {
                launchSingleTop = true
            }
        }
        onConsumePendingSos()
    }

    fun navigateAfterAuth(dashboardTarget: String, popUpRoute: String) {
        homeViewModel.refreshDashboard()
        sosViewModel.loadMyActiveEmergency()
        val uid = currentUser.id.ifBlank { com.neighborhero.neighborhero.data.network.SessionManager.getUserId().orEmpty() }
        val dl = pendingSosDeepLink
        val plan = SosDeepLinkRouter.planPostAuthNavigation(
            dashboardTarget = dashboardTarget,
            pendingDeepLink = dl,
            activeSos = myActiveSos,
            currentUserId = uid,
            alreadyNavigatedFromAuth = false
        ) ?: return

        navController.navigate(plan.dashboardRoute) {
            popUpTo(popUpRoute) { inclusive = true }
            launchSingleTop = true
        }
        if (plan.sosRoute != null && dl != null) {
            navController.navigate(plan.sosRoute) {
                launchSingleTop = true
            }
            onConsumePendingSos()
        }
    }

    // Handle notification taps arriving while app is already open or brought from background
    val authRoutes = SosDeepLinkRouter.authRoutes
    LaunchedEffect(pendingSosDeepLink?.eventId, currentRoutePattern) {
        val dl = pendingSosDeepLink
        if (dl != null && currentRoutePattern != null && currentRoutePattern !in authRoutes) {
            navigateToSosSafely(dl)
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.SPLASH
    ) {
        // 0. Splash Screen (Official Brand Logo & Session Routing)
        composable(Routes.SPLASH) {
            SplashScreen(
                hasPendingDeepLink = pendingSosDeepLink != null,
                onNavigateToDashboard = { isHelper ->
                    val target = if (isHelper) Routes.NEARBY_REQUESTS else Routes.HOME
                    navigateAfterAuth(target, Routes.SPLASH)
                },
                onNavigateToLogin = {
                    navController.navigate(Routes.LOGIN) {
                        popUpTo(Routes.SPLASH) { inclusive = true }
                    }
                },
                onNavigateToWelcome = {
                    navController.navigate(Routes.WELCOME) {
                        popUpTo(Routes.SPLASH) { inclusive = true }
                    }
                }
            )
        }

        // 1. Welcome
        composable(Routes.WELCOME) {
            WelcomeScreen(
                onGetStartedClick = { navController.navigate(Routes.COMMUNITY_ONBOARDING) },
                onLoginClick = { navController.navigate(Routes.LOGIN) }
            )
        }

        // 2. Community Onboarding
        composable(Routes.COMMUNITY_ONBOARDING) {
            CommunityOnboardingScreen(
                onContinueClick = { navController.navigate(Routes.CREATE_ACCOUNT) },
                onSkipClick = {
                    // Skip must only skip optional onboarding; NEVER bypass authentication
                    navController.navigate(Routes.WELCOME) {
                        popUpTo(Routes.COMMUNITY_ONBOARDING) { inclusive = true }
                    }
                }
            )
        }

        // 3. Login
        composable(Routes.LOGIN) {
            val isLoggedIn by authViewModel.isLoggedIn.collectAsState()
            val authError by authViewModel.authError.collectAsState()
            var hasNavigatedFromLogin by remember { mutableStateOf(false) }

            fun navigateFromLoginOnce() {
                if (hasNavigatedFromLogin) return
                val currentDest = navController.currentBackStackEntry?.destination?.route
                if (currentDest != Routes.LOGIN) return
                hasNavigatedFromLogin = true
                val role = authViewModel.getUserRole()
                val target = if (role.equals("helper", ignoreCase = true)) Routes.NEARBY_REQUESTS else Routes.HOME
                navigateAfterAuth(target, Routes.WELCOME)
            }

            LaunchedEffect(isLoggedIn) {
                if (isLoggedIn) {
                    navigateFromLoginOnce()
                }
            }
            LoginScreen(
                onLoginSuccess = {
                    navigateFromLoginOnce()
                },
                onLoginSubmit = { email, pass ->
                    authViewModel.login(email, pass)
                },
                onForgotPasswordClick = {
                    authViewModel.clearError()
                    navController.navigate(Routes.FORGOT_PASSWORD)
                },
                onBiometricAuthSuccess = { token ->
                    val ctx = navController.context
                    authViewModel.loginWithBiometricToken(token) { success, _ ->
                        if (success) {
                            navigateFromLoginOnce()
                        } else {
                            // Backend rejected token (expired or revoked); invalidate biometric prefs
                            com.neighborhero.neighborhero.security.BiometricAuthManager.disableBiometricLogin(ctx)
                        }
                    }
                },
                errorMessage = authError,
                onCreateAccountClick = {
                    authViewModel.clearError()
                    navController.navigate(Routes.CREATE_ACCOUNT)
                }
            )
        }

        // 3b. Forgot Password
        composable(Routes.FORGOT_PASSWORD) {
            ForgotPasswordScreen(
                onBackToLogin = { navController.popBackStack() },
                onRequestOtp = { identifier, callback ->
                    authViewModel.requestPasswordReset(identifier, callback)
                },
                onVerifyOtp = { identifier, otp, callback ->
                    authViewModel.verifyResetOtp(identifier, otp, callback)
                },
                onResetPassword = { token, newPass, confirmPass, callback ->
                    authViewModel.resetPassword(token, newPass, confirmPass, callback)
                }
            )
        }

        // 4. Create Account
        composable(Routes.CREATE_ACCOUNT) {
            val isLoggedIn by authViewModel.isLoggedIn.collectAsState()
            val authError by authViewModel.authError.collectAsState()
            LaunchedEffect(isLoggedIn) {
                if (isLoggedIn) {
                    homeViewModel.refreshDashboard()
                    navController.navigate(Routes.CREATE_PROFILE) {
                        popUpTo(Routes.CREATE_ACCOUNT) { inclusive = true }
                    }
                }
            }
            CreateAccountScreen(
                onSignUpSuccess = { navController.navigate(Routes.CREATE_PROFILE) },
                onSignUpSubmit = { fullName, email, phone, pass ->
                    authViewModel.register(
                        fullName = fullName,
                        email = email,
                        pass = pass,
                        phone = phone.ifBlank { null },
                        onSuccess = {
                            homeViewModel.refreshDashboard()
                            navController.navigate(Routes.CREATE_PROFILE) {
                                popUpTo(Routes.CREATE_ACCOUNT) { inclusive = true }
                            }
                        }
                    )
                },
                errorMessage = authError,
                onLoginClick = {
                    authViewModel.clearError()
                    navController.navigate(Routes.LOGIN)
                }
            )
        }

        // 5. Create Profile
        composable(Routes.CREATE_PROFILE) {
            CreateProfileScreen(
                initialName = currentUser.fullName,
                onProfileCompleted = { name, neighborhood, bio, skills ->
                    homeViewModel.updateUserProfile(name, neighborhood, bio, skills)
                    val role = if (skills.isNotEmpty()) "helper" else "requester"
                    authViewModel.setUserRole(role)
                    val target = if (role == "helper") Routes.NEARBY_REQUESTS else Routes.HOME
                    navigateAfterAuth(target, Routes.WELCOME)
                },
                onProfileCompletedWithPhoto = { name, neighborhood, bio, skills, photoBytes, mime, filename ->
                    if (photoBytes != null && photoBytes.isNotEmpty()) {
                        homeViewModel.uploadProfilePhoto(photoBytes, mime, filename) { _, _ ->
                            homeViewModel.updateUserProfile(name, neighborhood, bio, skills)
                        }
                    } else {
                        homeViewModel.updateUserProfile(name, neighborhood, bio, skills)
                    }
                    val role = if (skills.isNotEmpty()) "helper" else "requester"
                    authViewModel.setUserRole(role)
                    val target = if (role == "helper") Routes.NEARBY_REQUESTS else Routes.HOME
                    navigateAfterAuth(target, Routes.WELCOME)
                }
            )
        }

        // 6. Home
        composable(Routes.HOME) {
            LaunchedEffect(Unit) {
                sosViewModel.loadMyActiveEmergency()
            }
            HomeScreen(
                requests = requests,
                helpers = helpers,
                currentUserId = currentUser.id,
                selectedLocation = selectedLocation,
                unreadNotificationCount = unreadNotificationCount,
                activeSosEmergency = myActiveSos,
                onLocationChange = { loc, lat, lng ->
                    homeViewModel.updateSelectedLocation(loc, lat, lng)
                },
                onRequestClick = { req -> navController.navigate(Routes.helpRequestDetails(req.id)) },
                onHelperClick = { helper -> navController.navigate(Routes.helperProfile(helper.id)) },
                onCreateRequestClick = { navController.navigate(Routes.CREATE_REQUEST) },
                onActiveTaskClick = { activeTask ->
                    if (activeTask != null) {
                        navController.navigate(Routes.activeTask(activeTask.id))
                    }
                },
                onActiveSosClick = { activeSos ->
                    val uid = currentUser.id.ifBlank { com.neighborhero.neighborhero.data.network.SessionManager.getUserId() ?: "" }
                    val dest = if (activeSos.requesterId == uid && uid.isNotBlank()) {
                        Routes.sosTracking(activeSos.id)
                    } else {
                        Routes.sosEmergencyDetails(activeSos.id)
                    }
                    navController.navigate(dest) { launchSingleTop = true }
                },
                onSosClick = {
                    navController.navigate(Routes.SOS_EMERGENCY) { launchSingleTop = true }
                },
                onNavigate = { route -> navigateTopLevel(navController, route) }
            )
        }

        // 7. Nearby Requests
        composable(Routes.NEARBY_REQUESTS) {
            NearbyRequestsScreen(
                requests = requests,
                onRequestClick = { req -> navController.navigate(Routes.helpRequestDetails(req.id)) },
                onNavigate = { route -> navigateTopLevel(navController, route) }
            )
        }

        // 8. Help Request Details (with or without requestId param)
        composable(
            route = Routes.HELP_REQUEST_DETAILS_PARAM,
            arguments = listOf(navArgument("requestId") { type = NavType.StringType })
        ) { backStackEntry ->
            val reqId = backStackEntry.arguments?.getString("requestId")
            val req = requestViewModel.getRequest(reqId) ?: requests.firstOrNull { it.id == reqId }
            val isAccepting by requestViewModel.isAccepting.collectAsState()
            val acceptError by requestViewModel.acceptError.collectAsState()
            val acceptSuccess by requestViewModel.acceptSuccess.collectAsState()

            LaunchedEffect(reqId) {
                requestViewModel.clearAcceptStatus()
            }

            HelpRequestDetailsScreen(
                request = req,
                currentUser = currentUser,
                isAccepting = isAccepting,
                errorMessage = acceptError,
                successMessage = acceptSuccess,
                onDismissError = { requestViewModel.clearAcceptStatus() },
                onBackClick = { navController.popBackStack() },
                onDeclineClick = {
                    if (req != null) {
                        requestViewModel.declineRequest(req.id) { success, err ->
                            if (success) {
                                android.widget.Toast.makeText(navController.context, "Request declined.", android.widget.Toast.LENGTH_SHORT).show()
                                navController.popBackStack()
                            } else {
                                android.widget.Toast.makeText(navController.context, err ?: "Failed to decline", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                },
                onAcceptClick = {
                    if (req != null) {
                        val isReqOwner = (currentUser.id.isNotBlank() && currentUser.id == req.requesterId) ||
                                (currentUser.fullName.isNotBlank() && currentUser.fullName.equals(req.requesterName, ignoreCase = true))
                        if (isReqOwner) {
                            when (req.status) {
                                RequestStatus.IN_PROGRESS -> navController.navigate(Routes.trackHelper(req.id))
                                RequestStatus.PENDING_VERIFICATION -> navController.navigate(Routes.verifyTaskCompletion(req.id))
                                else -> {}
                            }
                        } else {
                            when (req.status) {
                                RequestStatus.OPEN -> {
                                    requestViewModel.acceptRequest(req.id, currentUser.fullName) { success, _ ->
                                        if (success) {
                                            navController.navigate(Routes.confirmTaskStart(req.id)) {
                                                popUpTo(Routes.helpRequestDetails(req.id)) { inclusive = true }
                                            }
                                        }
                                    }
                                }
                                RequestStatus.IN_PROGRESS -> {
                                    navController.navigate(Routes.activeTask(req.id))
                                }
                                RequestStatus.PENDING_VERIFICATION -> {
                                    navController.navigate(Routes.activeTask(req.id))
                                }
                                else -> {
                                    navController.navigate(Routes.activeTask(req.id))
                                }
                            }
                        }
                    }
                },
                onChatClick = {
                    if (req != null) {
                        val isUserRequester = (currentUser.id.isNotBlank() && currentUser.id == req.requesterId) ||
                                (currentUser.fullName.isNotBlank() && currentUser.fullName.equals(req.requesterName, ignoreCase = true))
                        val targetRecipientId = if (isUserRequester) req.assignedHelperId else req.requesterId
                        val targetRecipientName = if (isUserRequester) (req.assignedHelperName ?: "Assigned Helper") else req.requesterName
                        if (!targetRecipientId.isNullOrBlank()) {
                            navController.navigate(
                                Routes.chat(
                                    recipientId = targetRecipientId,
                                    recipientName = targetRecipientName
                                )
                            )
                        }
                    }
                },
                onFindHelpersClick = { id ->
                    navController.navigate(Routes.recommendedHelpers(id))
                }
            )
        }

        composable(Routes.HELP_REQUEST_DETAILS) {
            val req = requests.firstOrNull()
            val isAccepting by requestViewModel.isAccepting.collectAsState()
            val acceptError by requestViewModel.acceptError.collectAsState()
            val acceptSuccess by requestViewModel.acceptSuccess.collectAsState()

            LaunchedEffect(Unit) {
                requestViewModel.clearAcceptStatus()
            }

            if (req != null) {
                HelpRequestDetailsScreen(
                    request = req,
                    currentUser = currentUser,
                    isAccepting = isAccepting,
                    errorMessage = acceptError,
                    successMessage = acceptSuccess,
                    onDismissError = { requestViewModel.clearAcceptStatus() },
                    onBackClick = { navController.popBackStack() },
                    onDeclineClick = {
                        requestViewModel.declineRequest(req.id) { success, err ->
                            if (success) {
                                android.widget.Toast.makeText(navController.context, "Request declined.", android.widget.Toast.LENGTH_SHORT).show()
                                navController.popBackStack()
                            } else {
                                android.widget.Toast.makeText(navController.context, err ?: "Failed to decline", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    onFindHelpersClick = { reqId ->
                        navController.navigate(Routes.recommendedHelpers(reqId))
                    },
                    onAcceptClick = {
                        val isReqOwner = (currentUser.id.isNotBlank() && currentUser.id == req.requesterId) ||
                                (currentUser.fullName.isNotBlank() && currentUser.fullName.equals(req.requesterName, ignoreCase = true))
                        if (isReqOwner) {
                            when (req.status) {
                                RequestStatus.IN_PROGRESS -> navController.navigate(Routes.trackHelper(req.id))
                                RequestStatus.PENDING_VERIFICATION -> navController.navigate(Routes.verifyTaskCompletion(req.id))
                                else -> {}
                            }
                        } else {
                            when (req.status) {
                                RequestStatus.OPEN -> {
                                    requestViewModel.acceptRequest(req.id, currentUser.fullName) { success, _ ->
                                        if (success) {
                                            navController.navigate(Routes.confirmTaskStart(req.id))
                                        }
                                    }
                                }
                                RequestStatus.IN_PROGRESS -> {
                                    navController.navigate(Routes.activeTask(req.id))
                                }
                                RequestStatus.PENDING_VERIFICATION -> {
                                    navController.navigate(Routes.activeTask(req.id))
                                }
                                else -> {
                                    navController.navigate(Routes.activeTask(req.id))
                                }
                            }
                        }
                    },
                    onChatClick = {
                        val isUserRequester = (currentUser.id.isNotBlank() && currentUser.id == req.requesterId) ||
                                (currentUser.fullName.isNotBlank() && currentUser.fullName.equals(req.requesterName, ignoreCase = true))
                        val targetRecipientId = if (isUserRequester) req.assignedHelperId else req.requesterId
                        val targetRecipientName = if (isUserRequester) (req.assignedHelperName ?: "Assigned Helper") else req.requesterName
                        if (!targetRecipientId.isNullOrBlank()) {
                            navController.navigate(
                                Routes.chat(
                                    recipientId = targetRecipientId,
                                    recipientName = targetRecipientName
                                )
                            )
                        }
                    }
                )
            }
        }

        // 9. Create Request (direct with target helper or general)
        composable(
            route = Routes.CREATE_REQUEST_PARAM,
            arguments = listOf(
                navArgument("targetHelperId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("targetHelperName") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val targetHelperId = backStackEntry.arguments?.getString("targetHelperId")
            val rawTargetHelperName = backStackEntry.arguments?.getString("targetHelperName")
            val targetHelperName = rawTargetHelperName?.let {
                try { java.net.URLDecoder.decode(it, "UTF-8") } catch (_: Exception) { it }
            }
            val isCreating by requestViewModel.isCreating.collectAsState()
            val createError by requestViewModel.createError.collectAsState()

            LaunchedEffect(Unit) {
                requestViewModel.clearCreateStatus()
            }

            CreateRequestScreen(
                targetHelperId = targetHelperId,
                targetHelperName = targetHelperName,
                isSubmitting = isCreating,
                errorMessage = createError,
                onDismissError = { requestViewModel.clearCreateStatus() },
                onBackClick = { navController.popBackStack() },
                onPublishToCommunity = { title, cat, desc, time, loc, lat, lng ->
                    requestViewModel.createRequest(
                        title = title,
                        category = cat,
                        description = desc,
                        time = time,
                        location = loc,
                        assignedHelperId = null,
                        assignedHelperName = null,
                        targetHelperId = null,
                        targetHelperName = null,
                        latitude = lat,
                        longitude = lng,
                        onDone = { success, createdRequest, err ->
                            if (success && createdRequest != null) {
                                android.widget.Toast.makeText(
                                    navController.context,
                                    "Published to community helpers.",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                navController.navigate(Routes.helpRequestDetails(createdRequest.id)) {
                                    popUpTo(Routes.HOME)
                                }
                            } else {
                                android.widget.Toast.makeText(
                                    navController.context,
                                    err ?: "Failed to publish request",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                },
                onFindRecommendedHelper = { title, cat, desc, time, loc, lat, lng ->
                    requestViewModel.createRequest(
                        title = title,
                        category = cat,
                        description = desc,
                        time = time,
                        location = loc,
                        assignedHelperId = null,
                        assignedHelperName = null,
                        targetHelperId = null,
                        targetHelperName = null,
                        latitude = lat,
                        longitude = lng,
                        onDone = { success, createdRequest, err ->
                            if (success && createdRequest != null) {
                                navController.navigate(Routes.recommendedHelpers(createdRequest.id)) {
                                    popUpTo(Routes.HOME)
                                }
                            } else {
                                android.widget.Toast.makeText(
                                    navController.context,
                                    err ?: "Failed to create request",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                },
                onSubmitRequest = { title, cat, desc, time, loc, lat, lng ->
                    requestViewModel.createRequest(
                        title = title,
                        category = cat,
                        description = desc,
                        time = time,
                        location = loc,
                        assignedHelperId = null,
                        assignedHelperName = null,
                        targetHelperId = targetHelperId,
                        targetHelperName = targetHelperName,
                        latitude = lat,
                        longitude = lng,
                        onDone = { success, createdRequest, err ->
                            if (success && createdRequest != null) {
                                if (!targetHelperName.isNullOrBlank()) {
                                    android.widget.Toast.makeText(
                                        navController.context,
                                        "Request sent to $targetHelperName.",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                                navController.navigate(Routes.helpRequestDetails(createdRequest.id)) {
                                    popUpTo(Routes.HOME)
                                }
                            } else {
                                android.widget.Toast.makeText(
                                    navController.context,
                                    err ?: "Failed to create request",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                }
            )
        }

        composable(Routes.CREATE_REQUEST) {
            val isCreating by requestViewModel.isCreating.collectAsState()
            val createError by requestViewModel.createError.collectAsState()

            LaunchedEffect(Unit) {
                requestViewModel.clearCreateStatus()
            }

            CreateRequestScreen(
                isSubmitting = isCreating,
                errorMessage = createError,
                onDismissError = { requestViewModel.clearCreateStatus() },
                onBackClick = { navController.popBackStack() },
                onPublishToCommunity = { title, cat, desc, time, loc, lat, lng ->
                    requestViewModel.createRequest(
                        title = title,
                        category = cat,
                        description = desc,
                        time = time,
                        location = loc,
                        assignedHelperId = null,
                        assignedHelperName = null,
                        targetHelperId = null,
                        targetHelperName = null,
                        latitude = lat,
                        longitude = lng,
                        onDone = { success, createdRequest, _ ->
                            if (success && createdRequest != null) {
                                android.widget.Toast.makeText(
                                    navController.context,
                                    "Published to community helpers.",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                navController.navigate(Routes.helpRequestDetails(createdRequest.id)) {
                                    popUpTo(Routes.HOME)
                                }
                            }
                        }
                    )
                },
                onFindRecommendedHelper = { title, cat, desc, time, loc, lat, lng ->
                    requestViewModel.createRequest(
                        title = title,
                        category = cat,
                        description = desc,
                        time = time,
                        location = loc,
                        assignedHelperId = null,
                        assignedHelperName = null,
                        targetHelperId = null,
                        targetHelperName = null,
                        latitude = lat,
                        longitude = lng,
                        onDone = { success, createdRequest, _ ->
                            if (success && createdRequest != null) {
                                navController.navigate(Routes.recommendedHelpers(createdRequest.id)) {
                                    popUpTo(Routes.HOME)
                                }
                            }
                        }
                    )
                },
                onSubmitRequest = { title, cat, desc, time, loc, lat, lng ->
                    requestViewModel.createRequest(
                        title = title,
                        category = cat,
                        description = desc,
                        time = time,
                        location = loc,
                        assignedHelperId = null,
                        assignedHelperName = null,
                        targetHelperId = null,
                        targetHelperName = null,
                        latitude = lat,
                        longitude = lng,
                        onDone = { success, createdRequest, _ ->
                            if (success && createdRequest != null) {
                                android.widget.Toast.makeText(
                                    navController.context,
                                    "Published to community helpers.",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                navController.navigate(Routes.helpRequestDetails(createdRequest.id)) {
                                    popUpTo(Routes.HOME)
                                }
                            }
                        }
                    )
                }
            )
        }

        // 10. Recommended Helpers (with or without requestId param)
        composable(
            route = Routes.RECOMMENDED_HELPERS_PARAM,
            arguments = listOf(
                navArgument("requestId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val reqId = backStackEntry.arguments?.getString("requestId")
            val targetReq = reqId?.let { id -> requestViewModel.getRequest(id) ?: requests.find { it.id == id } }

            LaunchedEffect(reqId) {
                if (!reqId.isNullOrBlank()) {
                    helperViewModel.loadRecommendationsForRequest(reqId)
                } else {
                    helperViewModel.loadRecommendations()
                }
            }

            RecommendedHelpersScreen(
                helpers = if (recommendedHelpers.isNotEmpty()) recommendedHelpers else helpers,
                requestTitle = targetReq?.title,
                requestCategory = targetReq?.category,
                onBackClick = if (!reqId.isNullOrBlank()) { { navController.popBackStack() } } else null,
                onHelperClick = { helper -> navController.navigate(Routes.helperProfile(helper.id)) },
                onRequestHelperClick = { helper ->
                    if (!reqId.isNullOrBlank()) {
                        requestViewModel.targetExistingRequest(reqId, helper.id, helper.name) { success, _, err ->
                            if (success) {
                                android.widget.Toast.makeText(
                                    navController.context,
                                    "Request sent to ${helper.name}.",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                                navController.navigate(Routes.helpRequestDetails(reqId)) {
                                    popUpTo(Routes.HOME)
                                }
                            } else {
                                android.widget.Toast.makeText(
                                    navController.context,
                                    err ?: "Failed to send request",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    } else {
                        navController.navigate(
                            Routes.createRequest(targetHelperId = helper.id, targetHelperName = helper.name)
                        )
                    }
                },
                onNavigate = { route -> navigateTopLevel(navController, route) }
            )
        }

        composable(Routes.RECOMMENDED_HELPERS) {
            LaunchedEffect(Unit) {
                helperViewModel.loadRecommendations()
            }
            RecommendedHelpersScreen(
                helpers = if (recommendedHelpers.isNotEmpty()) recommendedHelpers else helpers,
                onHelperClick = { helper -> navController.navigate(Routes.helperProfile(helper.id)) },
                onRequestHelperClick = { helper ->
                    navController.navigate(
                        Routes.createRequest(targetHelperId = helper.id, targetHelperName = helper.name)
                    )
                },
                onNavigate = { route -> navigateTopLevel(navController, route) }
            )
        }

        // 11. Helper Profile (with or without helperId param)
        composable(
            route = Routes.HELPER_PROFILE_PARAM,
            arguments = listOf(navArgument("helperId") { type = NavType.StringType })
        ) { backStackEntry ->
            val helperId = backStackEntry.arguments?.getString("helperId")
            val helper = helperViewModel.getHelper(helperId) ?: helpers.firstOrNull()
            if (helper != null) {
                HelperProfileScreen(
                    helper = helper,
                    onBackClick = { navController.popBackStack() },
                    onRequestHelperClick = {
                        navController.navigate(
                            Routes.createRequest(targetHelperId = helper.id, targetHelperName = helper.name)
                        )
                    },
                    onChatClick = {
                        navController.navigate(
                            Routes.chat(recipientId = helper.id, recipientName = helper.name)
                        )
                    }
                )
            }
        }

        composable(Routes.HELPER_PROFILE) {
            val helper = helpers.firstOrNull()
            if (helper != null) {
                HelperProfileScreen(
                    helper = helper,
                    onBackClick = { navController.popBackStack() },
                    onRequestHelperClick = {
                        navController.navigate(
                            Routes.createRequest(targetHelperId = helper.id, targetHelperName = helper.name)
                        )
                    },
                    onChatClick = {
                        navController.navigate(
                            Routes.chat(recipientId = helper.id, recipientName = helper.name)
                        )
                    }
                )
            }
        }

        // 12. Chat
        composable(
            route = Routes.CHAT_PARAM,
            arguments = listOf(
                navArgument("conversationId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("recipientId") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
                navArgument("recipientName") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                }
            )
        ) { backStackEntry ->
            val convId = backStackEntry.arguments?.getString("conversationId")
            val recId = backStackEntry.arguments?.getString("recipientId")
            val rawName = backStackEntry.arguments?.getString("recipientName")
            val recName = if (!rawName.isNullOrBlank()) {
                try { java.net.URLDecoder.decode(rawName, "UTF-8") } catch (_: Exception) { rawName }
            } else null

            val chatMsgs by chatViewModel.messages.collectAsState()
            val isSendingMsg by chatViewModel.isSending.collectAsState()
            val activeName by chatViewModel.recipientName.collectAsState()
            val activeConvId by chatViewModel.activeConversationId.collectAsState()
            val activeRecId by chatViewModel.activeRecipientId.collectAsState()
            val sendError by chatViewModel.sendError.collectAsState()

            LaunchedEffect(convId, recId) {
                chatViewModel.openConversation(convId, recId, recName)
            }

            ChatScreen(
                messages = chatMsgs,
                onSendMessage = { text ->
                    chatViewModel.sendMessage(
                        text = text,
                        conversationId = convId ?: activeConvId,
                        recipientId = recId ?: activeRecId
                    )
                },
                onBackClick = {
                    chatViewModel.stopPolling()
                    navController.popBackStack()
                },
                recipientName = recName ?: activeName,
                isSending = isSendingMsg,
                sendError = sendError
            )
        }

        composable(Routes.CHAT) {
            val chatMsgs by chatViewModel.messages.collectAsState()
            val isSendingMsg by chatViewModel.isSending.collectAsState()
            val activeName by chatViewModel.recipientName.collectAsState()
            val conversations by chatViewModel.conversations.collectAsState()
            val isLoadingConvs by chatViewModel.isLoadingConversations.collectAsState()

            LaunchedEffect(Unit) {
                chatViewModel.stopPolling()
                chatViewModel.fetchConversations()
            }

            ChatScreen(
                messages = chatMsgs,
                onSendMessage = { text -> chatViewModel.sendMessage(text) },
                onBackClick = {
                    chatViewModel.stopPolling()
                    navController.popBackStack()
                },
                recipientName = activeName,
                isSending = isSendingMsg,
                isInboxMode = true,
                conversations = conversations,
                isLoadingConversations = isLoadingConvs,
                onConversationClick = { conv ->
                    navController.navigate(
                        Routes.chat(
                            conversationId = conv.id,
                            recipientId = conv.partnerId,
                            recipientName = conv.partnerName
                        )
                    )
                }
            )
        }

        // 13. Active Task
        composable(
            route = Routes.ACTIVE_TASK_PARAM,
            arguments = listOf(navArgument("taskId") { type = NavType.StringType })
        ) { backStackEntry ->
            val taskId = backStackEntry.arguments?.getString("taskId")
            val task = requestViewModel.getRequest(taskId) ?: requests.firstOrNull { it.id == taskId }
            val isLocationSharingActive by taskViewModel.isSharingLocation.collectAsState()
            val context = LocalContext.current

            ActiveTaskScreen(
                task = task,
                currentUser = currentUser,
                onBackClick = { navController.popBackStack() },
                onChatClick = {
                    val isReqOwner = (currentUser.id.isNotBlank() && currentUser.id == task?.requesterId) ||
                            (currentUser.fullName.isNotBlank() && currentUser.fullName.equals(task?.requesterName, ignoreCase = true))
                    val targetRecipientId = if (isReqOwner) task?.assignedHelperId else task?.requesterId
                    val targetRecipientName = if (isReqOwner) (task?.assignedHelperName ?: "Assigned Helper") else (task?.requesterName ?: "Requester Neighbor")
                    if (!targetRecipientId.isNullOrBlank()) {
                        navController.navigate(
                            Routes.chat(
                                recipientId = targetRecipientId,
                                recipientName = targetRecipientName
                            )
                        )
                    }
                },
                onSubmitCompletionClick = {
                    navController.navigate(Routes.submitCompletion(task?.id ?: taskId ?: ""))
                },
                onVerifyCompletionClick = {
                    navController.navigate(Routes.verifyTaskCompletion(task?.id ?: taskId ?: ""))
                },
                onTrackHelperClick = {
                    val resolvedId = task?.id ?: taskId ?: ""
                    if (resolvedId.isNotBlank()) {
                        navController.navigate(Routes.trackHelper(resolvedId))
                    }
                },
                isLocationSharingActive = isLocationSharingActive,
                onToggleLocationSharing = { active ->
                    val resolvedId = task?.id ?: taskId ?: ""
                    if (resolvedId.isNotBlank()) {
                        if (active) {
                            taskViewModel.startHelperLocationSharing(context, resolvedId)
                        } else {
                            taskViewModel.stopHelperLocationSharing(context, resolvedId)
                        }
                    }
                }
            )
        }

        composable(Routes.ACTIVE_TASK) {
            val task = requests.firstOrNull { it.status == RequestStatus.IN_PROGRESS || it.status == RequestStatus.PENDING_VERIFICATION }
            val isLocationSharingActive by taskViewModel.isSharingLocation.collectAsState()
            val context = LocalContext.current

            ActiveTaskScreen(
                task = task,
                currentUser = currentUser,
                onBackClick = { navController.popBackStack() },
                onChatClick = {
                    val isReqOwner = (currentUser.id.isNotBlank() && currentUser.id == task?.requesterId) ||
                            (currentUser.fullName.isNotBlank() && currentUser.fullName.equals(task?.requesterName, ignoreCase = true))
                    val targetRecipientId = if (isReqOwner) task?.assignedHelperId else task?.requesterId
                    val targetRecipientName = if (isReqOwner) (task?.assignedHelperName ?: "Assigned Helper") else (task?.requesterName ?: "Requester Neighbor")
                    if (!targetRecipientId.isNullOrBlank()) {
                        navController.navigate(
                            Routes.chat(
                                recipientId = targetRecipientId,
                                recipientName = targetRecipientName
                            )
                        )
                    }
                },
                onSubmitCompletionClick = {
                    navController.navigate(Routes.submitCompletion(task?.id ?: ""))
                },
                onVerifyCompletionClick = {
                    navController.navigate(Routes.verifyTaskCompletion(task?.id ?: ""))
                },
                onTrackHelperClick = {
                    val resolvedId = task?.id ?: ""
                    if (resolvedId.isNotBlank()) {
                        navController.navigate(Routes.trackHelper(resolvedId))
                    }
                },
                isLocationSharingActive = isLocationSharingActive,
                onToggleLocationSharing = { active ->
                    val resolvedId = task?.id ?: ""
                    if (resolvedId.isNotBlank()) {
                        if (active) {
                            taskViewModel.startHelperLocationSharing(context, resolvedId)
                        } else {
                            taskViewModel.stopHelperLocationSharing(context, resolvedId)
                        }
                    }
                }
            )
        }

        // 14. Confirm Task Start
        composable(
            route = Routes.CONFIRM_TASK_START_PARAM,
            arguments = listOf(navArgument("taskId") { type = NavType.StringType })
        ) { backStackEntry ->
            val context = LocalContext.current
            val taskId = backStackEntry.arguments?.getString("taskId")
            val task = requestViewModel.getRequest(taskId) ?: requests.firstOrNull { it.id == taskId }
            ConfirmTaskStartScreen(
                task = task,
                onBackClick = { navController.popBackStack() },
                onStartConfirmed = {
                    val resolvedId = taskId ?: task?.id ?: ""
                    taskViewModel.confirmStart(resolvedId)
                    if (resolvedId.isNotBlank()) {
                        taskViewModel.startHelperLocationSharing(context, resolvedId)
                    }
                    navController.navigate(Routes.activeTask(resolvedId))
                }
            )
        }

        composable(Routes.CONFIRM_TASK_START) {
            val context = LocalContext.current
            val task = requests.firstOrNull()
            ConfirmTaskStartScreen(
                task = task,
                onBackClick = { navController.popBackStack() },
                onStartConfirmed = {
                    val resolvedId = task?.id ?: ""
                    taskViewModel.confirmStart(resolvedId)
                    if (resolvedId.isNotBlank()) {
                        taskViewModel.startHelperLocationSharing(context, resolvedId)
                    }
                    navController.navigate(Routes.activeTask(resolvedId))
                }
            )
        }

        // 15. Submit Completion
        composable(
            route = Routes.SUBMIT_COMPLETION_PARAM,
            arguments = listOf(navArgument("taskId") { type = NavType.StringType })
        ) { backStackEntry ->
            val taskId = backStackEntry.arguments?.getString("taskId")
            val task = requestViewModel.getRequest(taskId) ?: requests.firstOrNull { it.id == taskId }
            val isRequester = currentUser.id.isNotBlank() && currentUser.id == task?.requesterId
            if (task != null && isRequester) {
                LaunchedEffect(task.id) {
                    if (task.status == RequestStatus.PENDING_VERIFICATION) {
                        navController.navigate(Routes.verifyTaskCompletion(task.id)) {
                            popUpTo(Routes.submitCompletion(task.id)) { inclusive = true }
                        }
                    } else {
                        navController.navigate(Routes.activeTask(task.id)) {
                            popUpTo(Routes.submitCompletion(task.id)) { inclusive = true }
                        }
                    }
                }
            }
            SubmitCompletionScreen(
                task = task,
                currentUser = currentUser,
                onBackClick = { navController.popBackStack() },
                onSubmitSuccess = { notes ->
                    taskViewModel.submitCompletion(taskId, notes) { success, _ ->
                        if (success) {
                            navController.navigate(Routes.activeTask(taskId ?: "")) {
                                popUpTo(Routes.activeTask(taskId ?: "")) { inclusive = true }
                            }
                        }
                    }
                },
                onSubmitSuccessWithPhoto = { notes, photoBytes, mime, filename, onDone ->
                    taskViewModel.submitCompletionWithPhoto(
                        taskId = taskId,
                        notes = notes,
                        photoBytes = photoBytes,
                        mimeType = mime,
                        fileName = filename
                    ) { success, err ->
                        onDone(success, err)
                        if (success) {
                            navController.navigate(Routes.activeTask(taskId ?: "")) {
                                popUpTo(Routes.activeTask(taskId ?: "")) { inclusive = true }
                            }
                        }
                    }
                }
            )
        }

        composable(Routes.SUBMIT_COMPLETION) {
            val task = requests.firstOrNull()
            val isRequester = currentUser.id.isNotBlank() && currentUser.id == task?.requesterId
            if (task != null && isRequester) {
                LaunchedEffect(task.id) {
                    navController.navigate(Routes.activeTask(task.id)) {
                        popUpTo(Routes.SUBMIT_COMPLETION) { inclusive = true }
                    }
                }
            }
            SubmitCompletionScreen(
                task = task,
                currentUser = currentUser,
                onBackClick = { navController.popBackStack() },
                onSubmitSuccess = { notes ->
                    taskViewModel.submitCompletion(task?.id, notes) { success, _ ->
                        if (success) {
                            navController.navigate(Routes.activeTask(task?.id ?: "")) {
                                popUpTo(Routes.activeTask(task?.id ?: "")) { inclusive = true }
                            }
                        }
                    }
                },
                onSubmitSuccessWithPhoto = { notes, photoBytes, mime, filename, onDone ->
                    taskViewModel.submitCompletionWithPhoto(
                        taskId = task?.id,
                        notes = notes,
                        photoBytes = photoBytes,
                        mimeType = mime,
                        fileName = filename
                    ) { success, err ->
                        onDone(success, err)
                        if (success) {
                            navController.navigate(Routes.activeTask(task?.id ?: "")) {
                                popUpTo(Routes.activeTask(task?.id ?: "")) { inclusive = true }
                            }
                        }
                    }
                }
            )
        }

        // 16. Verify Task Completion
        composable(
            route = Routes.VERIFY_TASK_COMPLETION_PARAM,
            arguments = listOf(navArgument("taskId") { type = NavType.StringType })
        ) { backStackEntry ->
            val taskId = backStackEntry.arguments?.getString("taskId")
            val task = requestViewModel.getRequest(taskId) ?: requests.firstOrNull { it.id == taskId }
            val isAssignedHelper = currentUser.id.isNotBlank() && currentUser.id == task?.assignedHelperId
            if (task != null && isAssignedHelper) {
                LaunchedEffect(task.id) {
                    navController.navigate(Routes.activeTask(task.id)) {
                        popUpTo(Routes.verifyTaskCompletion(task.id)) { inclusive = true }
                    }
                }
            }
            val evidence by taskViewModel.currentEvidence.collectAsState()
            LaunchedEffect(taskId) {
                if (!taskId.isNullOrBlank()) {
                    taskViewModel.fetchEvidence(taskId)
                }
            }
            VerifyTaskCompletionScreen(
                task = task,
                evidence = evidence,
                currentUser = currentUser,
                onBackClick = { navController.popBackStack() },
                onVerified = { rating, reviewText ->
                    taskViewModel.verifyCompletion(taskId, rating, reviewText)
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                }
            )
        }

        composable(Routes.VERIFY_TASK_COMPLETION) {
            val task = requests.firstOrNull()
            val isAssignedHelper = currentUser.id.isNotBlank() && currentUser.id == task?.assignedHelperId
            if (task != null && isAssignedHelper) {
                LaunchedEffect(task.id) {
                    navController.navigate(Routes.activeTask(task.id)) {
                        popUpTo(Routes.VERIFY_TASK_COMPLETION) { inclusive = true }
                    }
                }
            }
            val evidence by taskViewModel.currentEvidence.collectAsState()
            LaunchedEffect(task?.id) {
                if (!task?.id.isNullOrBlank()) {
                    taskViewModel.fetchEvidence(task!!.id)
                }
            }
            VerifyTaskCompletionScreen(
                task = task,
                evidence = evidence,
                currentUser = currentUser,
                onBackClick = { navController.popBackStack() },
                onVerified = { rating, reviewText ->
                    taskViewModel.verifyCompletion(task?.id, rating, reviewText)
                    navController.navigate(Routes.HOME) {
                        popUpTo(Routes.HOME) { inclusive = true }
                    }
                }
            )
        }

        // 16b. Live Helper Tracking
        composable(
            route = Routes.TRACK_HELPER_PARAM,
            arguments = listOf(navArgument("taskId") { type = NavType.StringType })
        ) { backStackEntry ->
            val taskId = backStackEntry.arguments?.getString("taskId")
            val task = requestViewModel.getRequest(taskId) ?: requests.firstOrNull { it.id == taskId }
            val liveTracking by taskViewModel.liveTracking.collectAsState()
            val roadRoute by taskViewModel.roadRoute.collectAsState()

            DisposableEffect(taskId) {
                if (!taskId.isNullOrBlank()) {
                    taskViewModel.startTrackingPolling(taskId)
                }
                onDispose {
                    taskViewModel.stopTrackingPolling()
                }
            }

            TrackHelperScreen(
                task = task,
                tracking = liveTracking,
                roadRoute = roadRoute,
                onBackClick = { navController.popBackStack() },
                onChatClick = {
                    val isReqOwner = (currentUser.id.isNotBlank() && currentUser.id == task?.requesterId) ||
                            (currentUser.fullName.isNotBlank() && currentUser.fullName.equals(task?.requesterName, ignoreCase = true))
                    val targetRecipientId = if (isReqOwner) task?.assignedHelperId else task?.requesterId
                    val targetRecipientName = if (isReqOwner) (task?.assignedHelperName ?: "Assigned Helper") else (task?.requesterName ?: "Requester Neighbor")
                    if (!targetRecipientId.isNullOrBlank()) {
                        navController.navigate(
                            Routes.chat(
                                recipientId = targetRecipientId,
                                recipientName = targetRecipientName
                            )
                        )
                    }
                },
                onRefresh = {
                    if (!taskId.isNullOrBlank()) {
                        taskViewModel.fetchLiveTracking(taskId)
                    }
                }
            )
        }

        composable(Routes.TRACK_HELPER) {
            val task = requests.firstOrNull { it.status == RequestStatus.IN_PROGRESS }
            val taskId = task?.id
            val liveTracking by taskViewModel.liveTracking.collectAsState()
            val roadRoute by taskViewModel.roadRoute.collectAsState()

            DisposableEffect(taskId) {
                if (!taskId.isNullOrBlank()) {
                    taskViewModel.startTrackingPolling(taskId)
                }
                onDispose {
                    taskViewModel.stopTrackingPolling()
                }
            }

            TrackHelperScreen(
                task = task,
                tracking = liveTracking,
                roadRoute = roadRoute,
                onBackClick = { navController.popBackStack() },
                onChatClick = {
                    val isReqOwner = (currentUser.id.isNotBlank() && currentUser.id == task?.requesterId) ||
                            (currentUser.fullName.isNotBlank() && currentUser.fullName.equals(task?.requesterName, ignoreCase = true))
                    val targetRecipientId = if (isReqOwner) task?.assignedHelperId else task?.requesterId
                    val targetRecipientName = if (isReqOwner) (task?.assignedHelperName ?: "Assigned Helper") else (task?.requesterName ?: "Requester Neighbor")
                    if (!targetRecipientId.isNullOrBlank()) {
                        navController.navigate(
                            Routes.chat(
                                recipientId = targetRecipientId,
                                recipientName = targetRecipientName
                            )
                        )
                    }
                },
                onRefresh = {
                    if (!taskId.isNullOrBlank()) {
                        taskViewModel.fetchLiveTracking(taskId)
                    }
                }
            )
        }

        // 17. Task History
        composable(Routes.TASK_HISTORY) {
            val historyTasks by taskViewModel.taskHistory.collectAsState()
            val isLoadingHistory by taskViewModel.isLoadingHistory.collectAsState()
            val historyError by taskViewModel.historyError.collectAsState()

            LaunchedEffect(currentUser.id) {
                taskViewModel.fetchTaskHistory(currentUser.id)
            }

            TaskHistoryScreen(
                tasks = historyTasks,
                userRating = currentUser.rating,
                completedCount = currentUser.completedTasksCount,
                isLoading = isLoadingHistory,
                errorMessage = historyError,
                onBackClick = { navController.popBackStack() },
                onNavigate = { route -> navigateTopLevel(navController, route) }
            )
        }

        // 18. Notifications
        composable(Routes.NOTIFICATIONS) {
            NotificationsScreen(
                notifications = notifications,
                onNavigate = { route -> navigateTopLevel(navController, route) },
                onMarkAllReadClick = { homeViewModel.markAllNotificationsAsRead() },
                onClearAllClick = { homeViewModel.clearAllNotifications() },
                onNotificationClick = { item ->
                    homeViewModel.markNotificationAsRead(item.id)
                    val reqId = item.relatedRequestId
                    when (item.type) {
                        NotificationType.NEW_MESSAGE -> {
                            val parsedSenderName = item.title
                                .takeIf { it.startsWith("New message from ", ignoreCase = true) }
                                ?.substring("New message from ".length)
                                ?.trim()
                                ?.takeIf { it.isNotBlank() }

                            when {
                                !reqId.isNullOrBlank() && reqId.startsWith("conv_") -> {
                                    navController.navigate(
                                        Routes.chat(
                                            conversationId = reqId,
                                            recipientName = parsedSenderName
                                        )
                                    )
                                }
                                !reqId.isNullOrBlank() -> {
                                    val targetReq = requestViewModel.getRequest(reqId) ?: requests.firstOrNull { it.id == reqId }
                                    val isReqRequester = targetReq != null && (
                                        (currentUser.id.isNotBlank() && currentUser.id == targetReq.requesterId) ||
                                        (currentUser.fullName.isNotBlank() && currentUser.fullName.equals(targetReq.requesterName, ignoreCase = true))
                                    )
                                    val partnerId = if (isReqRequester) targetReq?.assignedHelperId else targetReq?.requesterId
                                    val partnerName = if (isReqRequester) {
                                        targetReq?.assignedHelperName ?: parsedSenderName
                                    } else {
                                        targetReq?.requesterName ?: parsedSenderName
                                    }
                                    if (!partnerId.isNullOrBlank()) {
                                        navController.navigate(
                                            Routes.chat(
                                                recipientId = partnerId,
                                                recipientName = partnerName
                                            )
                                        )
                                    } else {
                                        navController.navigate(Routes.CHAT)
                                    }
                                }
                                else -> {
                                    navController.navigate(Routes.CHAT)
                                }
                            }
                        }
                        NotificationType.TASK_UPDATE, NotificationType.REQUEST_ACCEPTED -> {
                            if (!reqId.isNullOrBlank()) {
                                val targetReq = requestViewModel.getRequest(reqId) ?: requests.firstOrNull { it.id == reqId }
                                if (targetReq != null) {
                                    val isReqRequester = (currentUser.id.isNotBlank() && currentUser.id == targetReq.requesterId) ||
                                            (currentUser.fullName.isNotBlank() && currentUser.fullName.equals(targetReq.requesterName, ignoreCase = true))
                                    val isReqHelper = (currentUser.id.isNotBlank() && currentUser.id == targetReq.assignedHelperId) ||
                                            (!targetReq.assignedHelperName.isNullOrBlank() && currentUser.fullName.equals(targetReq.assignedHelperName, ignoreCase = true))

                                    when {
                                        isReqRequester && targetReq.status == RequestStatus.PENDING_VERIFICATION -> {
                                            navController.navigate(Routes.verifyTaskCompletion(reqId))
                                        }
                                        isReqHelper && targetReq.status == RequestStatus.IN_PROGRESS -> {
                                            navController.navigate(Routes.activeTask(reqId))
                                        }
                                        else -> {
                                            navController.navigate(Routes.helpRequestDetails(reqId))
                                        }
                                    }
                                } else {
                                    navController.navigate(Routes.helpRequestDetails(reqId))
                                }
                            }
                        }
                        NotificationType.SOS_EMERGENCY -> {
                            if (!reqId.isNullOrBlank()) {
                                navController.navigate(Routes.sosEmergencyDetails(reqId)) { launchSingleTop = true }
                            }
                        }
                        NotificationType.SOS_RESPONDING -> {
                            if (!reqId.isNullOrBlank()) {
                                val uid = currentUser.id.ifBlank { com.neighborhero.neighborhero.data.network.SessionManager.getUserId() ?: "" }
                                val isReq = myActiveSos?.id == reqId && myActiveSos?.requesterId == uid && uid.isNotBlank()
                                val route = if (isReq) Routes.sosTracking(reqId) else Routes.sosEmergencyDetails(reqId)
                                navController.navigate(route) { launchSingleTop = true }
                            }
                        }
                        else -> {
                            if (!reqId.isNullOrBlank()) {
                                if (reqId.startsWith("sos_")) {
                                    navController.navigate(Routes.sosEmergencyDetails(reqId))
                                } else {
                                    navController.navigate(Routes.helpRequestDetails(reqId))
                                }
                            }
                        }
                    }
                }
            )
        }

        // 20. Profile and Settings
        composable(Routes.PROFILE_AND_SETTINGS) {
            LaunchedEffect(Unit) {
                com.neighborhero.neighborhero.data.repository.RepositoryProvider.userRepository.fetchProfile()
            }
            ProfileAndSettingsScreen(
                user = currentUser,
                onEditProfileClick = { navController.navigate(Routes.EDIT_PROFILE) },
                onMyRequestsClick = { navController.navigate(Routes.MY_REQUESTS) },
                onMyAcceptedTasksClick = { navController.navigate(Routes.MY_ACCEPTED_TASKS) },
                onTaskHistoryClick = { navController.navigate(Routes.TASK_HISTORY) },
                onLeaderboardClick = { navController.navigate(Routes.HELPER_LEADERBOARD) },
                onSettingsClick = { navController.navigate(Routes.SETTINGS_AND_PRIVACY) },
                onLogoutClick = {
                    authViewModel.logout(navController.context) {
                        navController.navigate(Routes.LOGIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                },
                onNavigate = { route -> navigateTopLevel(navController, route) }
            )
        }

        // 21. My Requests
        composable(Routes.MY_REQUESTS) {
            val myRequests = requests.filter { 
                (it.requesterId != null && it.requesterId == currentUser.id) || it.requesterName == currentUser.fullName 
            }
            MyRequestsScreen(
                requests = myRequests,
                onRequestClick = { req -> navController.navigate(Routes.helpRequestDetails(req.id)) },
                onBackClick = { navController.popBackStack() }
            )
        }

        // 22. My Accepted Tasks
        composable(Routes.MY_ACCEPTED_TASKS) {
            val myAccepted = requests.filter { it.assignedHelperName == currentUser.fullName || it.assignedHelperId == currentUser.id }
            MyAcceptedTasksScreen(
                tasks = myAccepted,
                onTaskClick = { task -> navController.navigate(Routes.activeTask(task.id)) },
                onBackClick = { navController.popBackStack() }
            )
        }

        // 23. Edit Profile
        composable(Routes.EDIT_PROFILE) {
            EditProfileScreen(
                user = currentUser,
                onBackClick = { navController.popBackStack() },
                onSaveSuccess = { name, neighborhood, bio ->
                    homeViewModel.updateUserProfile(name, neighborhood, bio)
                    navController.popBackStack()
                },
                onSaveSuccessWithPhone = { name, neighborhood, bio, phone ->
                    homeViewModel.updateUserProfile(name, neighborhood, bio, phone = phone)
                    navController.popBackStack()
                },
                onSaveWithPhoto = { name, neighborhood, bio, phone, photoBytes, mime, filename, onDone ->
                    if (photoBytes != null && photoBytes.isNotEmpty()) {
                        homeViewModel.uploadProfilePhoto(photoBytes, mime, filename) { success, errMsg ->
                            if (success) {
                                homeViewModel.updateUserProfile(name, neighborhood, bio, phone = phone)
                                onDone(true, null)
                                navController.popBackStack()
                            } else {
                                onDone(false, errMsg)
                            }
                        }
                    } else {
                        homeViewModel.updateUserProfile(name, neighborhood, bio, phone = phone)
                        onDone(true, null)
                        navController.popBackStack()
                    }
                }
            )
        }

        // 24. Helper Leaderboard
        composable(Routes.HELPER_LEADERBOARD) {
            val leaderboard by helperViewModel.leaderboard.collectAsState()
            HelperLeaderboardScreen(
                helpers = if (leaderboard.isNotEmpty()) leaderboard else helpers,
                onBackClick = { navController.popBackStack() }
            )
        }

        // 25. Settings and Privacy
        composable(Routes.SETTINGS_AND_PRIVACY) {
            SettingsAndPrivacyScreen(
                onBackClick = { navController.popBackStack() },
                onChangePasswordClick = { navController.navigate(Routes.CHANGE_PASSWORD) },
                onLogoutClick = {
                    authViewModel.logout(navController.context) {
                        navController.navigate(Routes.LOGIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }
            )
        }

        // 26. Change Password
        composable(Routes.CHANGE_PASSWORD) {
            ChangePasswordScreen(
                onBackClick = { navController.popBackStack() },
                onChangePasswordSubmit = { currentPass, newPass, confirmPass, callback ->
                    authViewModel.changePassword(currentPass, newPass, confirmPass, callback)
                }
            )
        }

        // 27. Dedicated SOS Emergency Hub Screen (Requester Activation + Helper Alerts + Active Restoration)
        composable(Routes.SOS_EMERGENCY) {
            SosEmergencyScreen(
                viewModel = sosViewModel,
                onNavigateBack = { navController.popBackStack() },
                onEmergencyActivated = { created ->
                    navController.navigate(Routes.sosTracking(created.id)) {
                        popUpTo(Routes.HOME)
                        launchSingleTop = true
                    }
                },
                onOpenSosDetails = { emergency ->
                    val uid = currentUser.id.ifBlank { com.neighborhero.neighborhero.data.network.SessionManager.getUserId() ?: "" }
                    val isAssignedActive = emergency.isOngoing && uid.isNotBlank() && emergency.respondingHelperId == uid
                    navController.navigate(Routes.sosEmergencyDetails(emergency.id)) {
                        if (isAssignedActive) {
                            popUpTo(Routes.HOME)
                        }
                        launchSingleTop = true
                    }
                }
            )
        }

        // 28. SOS Emergency Details Screen (Helper view; auto-renders tracking for requester)
        composable(
            route = Routes.SOS_EMERGENCY_DETAILS_PARAM,
            arguments = listOf(navArgument("emergencyId") { type = NavType.StringType })
        ) { backStackEntry ->
            val emergencyId = backStackEntry.arguments?.getString("emergencyId") ?: ""
            SosEmergencyDetailsScreen(
                emergencyId = emergencyId,
                viewModel = sosViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        // 29. Requester SOS Live Tracking & Confirmation Screen
        composable(
            route = Routes.SOS_TRACKING_PARAM,
            arguments = listOf(navArgument("emergencyId") { type = NavType.StringType })
        ) { backStackEntry ->
            val emergencyId = backStackEntry.arguments?.getString("emergencyId") ?: ""
            SOSTrackingScreen(
                emergencyId = emergencyId,
                viewModel = sosViewModel,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}

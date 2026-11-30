package com.neighborhero.neighborhero.navigation

import com.neighborhero.neighborhero.MainActivity
import com.neighborhero.neighborhero.data.model.SosEmergency

/**
 * Pure navigation coordinator for SOS deep-link routing and post-authentication redirection.
 * Keeps single-fire post-auth routing decisions and duplicate-destination prevention deterministic and testable.
 */
object SosDeepLinkRouter {

    private val requesterDeepLinkTypes = setOf(
        "SOS_RESPONDING",
        "SOS_ON_THE_WAY",
        "SOS_ARRIVED",
        "SOS_COMPLETION_PENDING",
        "SOS_CANCELLED",
        "SOS_EXPIRED"
    )

    val authRoutes = setOf(
        Routes.SPLASH,
        Routes.WELCOME,
        Routes.COMMUNITY_ONBOARDING,
        Routes.LOGIN,
        Routes.FORGOT_PASSWORD,
        Routes.CREATE_ACCOUNT,
        Routes.CREATE_PROFILE
    )

    data class PostAuthNavigationPlan(
        val dashboardRoute: String,
        val sosRoute: String?,
        val consumeDeepLink: Boolean
    )

    fun resolveSosRoute(
        deepLink: MainActivity.SosDeepLink,
        activeSos: SosEmergency?,
        currentUserId: String?
    ): String {
        val cleanUid = currentUserId?.trim().orEmpty()
        return when {
            deepLink.notificationType in requesterDeepLinkTypes -> Routes.sosTracking(deepLink.emergencyId)
            activeSos?.id == deepLink.emergencyId && cleanUid.isNotEmpty() && activeSos.requesterId == cleanUid ->
                Routes.sosTracking(deepLink.emergencyId)
            else -> Routes.sosEmergencyDetails(deepLink.emergencyId)
        }
    }

    fun isOnSosScreenForSameId(
        currentRoutePattern: String?,
        currentEmergencyIdArg: String?,
        targetEmergencyId: String
    ): Boolean {
        val isSosRoute = currentRoutePattern == Routes.SOS_EMERGENCY_DETAILS_PARAM ||
            currentRoutePattern == Routes.SOS_TRACKING_PARAM
        return isSosRoute && currentEmergencyIdArg == targetEmergencyId
    }

    fun planPostAuthNavigation(
        dashboardTarget: String,
        pendingDeepLink: MainActivity.SosDeepLink?,
        activeSos: SosEmergency?,
        currentUserId: String?,
        alreadyNavigatedFromAuth: Boolean
    ): PostAuthNavigationPlan? {
        if (alreadyNavigatedFromAuth) {
            return null
        }
        val sosRoute = pendingDeepLink?.let { resolveSosRoute(it, activeSos, currentUserId) }
        return PostAuthNavigationPlan(
            dashboardRoute = dashboardTarget,
            sosRoute = sosRoute,
            consumeDeepLink = pendingDeepLink != null
        )
    }
}

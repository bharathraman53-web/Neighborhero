package com.neighborhero.neighborhero.navigation

import java.net.URLEncoder

object Routes {
    const val SPLASH = "splash"
    const val WELCOME = "welcome"
    const val COMMUNITY_ONBOARDING = "community_onboarding"
    const val LOGIN = "login"
    const val FORGOT_PASSWORD = "forgot_password"
    const val CREATE_ACCOUNT = "create_account"
    const val CREATE_PROFILE = "create_profile"
    const val HOME = "home"
    const val NEARBY_REQUESTS = "nearby_requests"
    const val HELP_REQUEST_DETAILS = "help_request_details"
    const val HELP_REQUEST_DETAILS_PARAM = "help_request_details/{requestId}"
    const val CREATE_REQUEST = "create_request"
    const val CREATE_REQUEST_PARAM = "create_request?targetHelperId={targetHelperId}&targetHelperName={targetHelperName}"
    const val RECOMMENDED_HELPERS = "recommended_helpers"
    const val RECOMMENDED_HELPERS_PARAM = "recommended_helpers?requestId={requestId}"
    const val HELPER_PROFILE = "helper_profile"
    const val HELPER_PROFILE_PARAM = "helper_profile/{helperId}"
    const val CHAT = "chat"
    const val CHAT_PARAM = "chat?conversationId={conversationId}&recipientId={recipientId}&recipientName={recipientName}"
    const val ACTIVE_TASK = "active_task"
    const val ACTIVE_TASK_PARAM = "active_task/{taskId}"
    const val CONFIRM_TASK_START = "confirm_task_start"
    const val CONFIRM_TASK_START_PARAM = "confirm_task_start/{taskId}"
    const val SUBMIT_COMPLETION = "submit_completion"
    const val SUBMIT_COMPLETION_PARAM = "submit_completion/{taskId}"
    const val VERIFY_TASK_COMPLETION = "verify_task_completion"
    const val VERIFY_TASK_COMPLETION_PARAM = "verify_task_completion/{taskId}"
    const val TRACK_HELPER = "track_helper"
    const val TRACK_HELPER_PARAM = "track_helper/{taskId}"
    const val TASK_HISTORY = "task_history"
    const val NOTIFICATIONS = "notifications"
    const val PROFILE_AND_SETTINGS = "profile_and_settings"
    const val MY_REQUESTS = "my_requests"
    const val MY_ACCEPTED_TASKS = "my_accepted_tasks"
    const val EDIT_PROFILE = "edit_profile"
    const val HELPER_LEADERBOARD = "helper_leaderboard"
    const val SETTINGS_AND_PRIVACY = "settings_and_privacy"
    const val CHANGE_PASSWORD = "change_password"
    const val SOS_EMERGENCY = "sos_emergency"
    const val SOS_EMERGENCY_DETAILS = "sos_emergency_details"
    const val SOS_EMERGENCY_DETAILS_PARAM = "sos_emergency_details/{emergencyId}"
    const val SOS_TRACKING = "sos_tracking"
    const val SOS_TRACKING_PARAM = "sos_tracking/{emergencyId}"

    fun sosEmergency() = SOS_EMERGENCY
    fun sosEmergencyDetails(emergencyId: String) = "sos_emergency_details/$emergencyId"
    fun sosTracking(emergencyId: String) = "sos_tracking/$emergencyId"

    fun helpRequestDetails(requestId: String) = "help_request_details/$requestId"
    fun helperProfile(helperId: String) = "helper_profile/$helperId"
    fun recommendedHelpers(requestId: String? = null) = if (requestId.isNullOrBlank()) RECOMMENDED_HELPERS else "$RECOMMENDED_HELPERS?requestId=$requestId"
    fun confirmTaskStart(taskId: String) = "confirm_task_start/$taskId"
    fun activeTask(taskId: String) = "active_task/$taskId"
    fun submitCompletion(taskId: String) = "submit_completion/$taskId"
    fun verifyTaskCompletion(taskId: String) = "verify_task_completion/$taskId"
    fun trackHelper(taskId: String) = "track_helper/$taskId"

    fun createRequest(targetHelperId: String? = null, targetHelperName: String? = null): String {
        val params = mutableListOf<String>()
        if (!targetHelperId.isNullOrBlank()) params.add("targetHelperId=$targetHelperId")
        if (!targetHelperName.isNullOrBlank()) {
            val encoded = try { URLEncoder.encode(targetHelperName, "UTF-8") } catch (_: Exception) { targetHelperName }
            params.add("targetHelperName=$encoded")
        }
        return if (params.isEmpty()) CREATE_REQUEST else "$CREATE_REQUEST?${params.joinToString("&")}"
    }

    fun chat(
        conversationId: String? = null,
        recipientId: String? = null,
        recipientName: String? = null
    ): String {
        val params = mutableListOf<String>()
        if (!conversationId.isNullOrBlank()) params.add("conversationId=$conversationId")
        if (!recipientId.isNullOrBlank()) params.add("recipientId=$recipientId")
        if (!recipientName.isNullOrBlank()) {
            val encoded = try { URLEncoder.encode(recipientName, "UTF-8") } catch (_: Exception) { recipientName }
            params.add("recipientName=$encoded")
        }
        return if (params.isEmpty()) CHAT else "$CHAT?${params.joinToString("&")}"
    }
}

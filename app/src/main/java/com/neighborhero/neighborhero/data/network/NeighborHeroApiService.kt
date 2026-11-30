package com.neighborhero.neighborhero.data.network

import com.neighborhero.neighborhero.data.network.dto.*
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.*

interface NeighborHeroApiService {

    // --- Health ---
    @GET("health")
    suspend fun checkHealth(): Response<Map<String, Any>>

    // --- Authentication ---
    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequest): Response<ApiResponse<AuthResponseData>>

    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<ApiResponse<AuthResponseData>>

    @POST("auth/logout")
    suspend fun logout(
        @Body request: LogoutRequest = LogoutRequest(),
        @Header("Authorization") authHeader: String? = null
    ): Response<ApiResponse<Unit>>

    @POST("auth/forgot-password")
    suspend fun forgotPassword(@Body request: ForgotPasswordRequest): Response<ApiResponse<ForgotPasswordResponseData>>

    @POST("auth/verify-otp")
    suspend fun verifyOtp(@Body request: VerifyOtpRequest): Response<ApiResponse<VerifyOtpResponseData>>

    @POST("auth/reset-password")
    suspend fun resetPassword(@Body request: ResetPasswordRequest): Response<ApiResponse<Unit>>

    @POST("auth/change-password")
    suspend fun changePassword(@Body request: ChangePasswordRequest): Response<ApiResponse<ChangePasswordResponseData>>

    @GET("auth/me")
    suspend fun getCurrentUser(): Response<ApiResponse<UserDto>>

    @PUT("auth/profile")
    suspend fun updateProfile(@Body request: UpdateProfileRequest): Response<ApiResponse<UserDto>>

    @Multipart
    @POST("auth/profile/photo")
    suspend fun uploadProfilePhoto(@Part photo: MultipartBody.Part): Response<ApiResponse<UserDto>>

    // --- Help Requests ---
    @GET("requests")
    suspend fun getRequests(
        @Query("category") category: String? = null,
        @Query("status") status: String? = null,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 50
    ): Response<ApiResponse<List<HelpRequestDto>>>

    @GET("requests/{id}")
    suspend fun getRequestById(@Path("id") id: String): Response<ApiResponse<HelpRequestDto>>

    @POST("requests")
    suspend fun createRequest(@Body request: CreateHelpRequestDto): Response<ApiResponse<HelpRequestDto>>

    @POST("requests/{id}/target")
    suspend fun setTargetHelper(
        @Path("id") id: String,
        @Body body: TargetHelpRequestDto
    ): Response<ApiResponse<HelpRequestDto>>

    @POST("requests/{id}/cancel")
    suspend fun cancelRequest(@Path("id") id: String): Response<ApiResponse<HelpRequestDto>>

    @GET("requests/my/posted")
    suspend fun getMyPostedRequests(): Response<ApiResponse<List<HelpRequestDto>>>

    @GET("requests/my/accepted")
    suspend fun getMyAcceptedRequests(): Response<ApiResponse<List<HelpRequestDto>>>

    // --- Helpers & Leaderboard ---
    @GET("helpers")
    suspend fun getHelpers(
        @Query("skill") skill: String? = null,
        @Query("limit") limit: Int = 20
    ): Response<ApiResponse<List<HelperProfileDto>>>

    @GET("helpers/recommendations")
    suspend fun getHelperRecommendations(
        @Query("request_id") requestId: String? = null,
        @Query("category") category: String? = null,
        @Query("location") location: String? = null,
        @Query("requested_time") requestedTime: String? = null,
        @Query("limit") limit: Int = 10
    ): Response<ApiResponse<List<HelperProfileDto>>>

    @GET("requests/{id}/recommended-helpers")
    suspend fun getRecommendedHelpersForRequest(
        @Path("id") requestId: String,
        @Query("limit") limit: Int = 10
    ): Response<ApiResponse<List<HelperProfileDto>>>

    @GET("helpers/{id}")
    suspend fun getHelperById(@Path("id") id: String): Response<ApiResponse<HelperProfileDto>>

    @GET("helpers/leaderboard")
    suspend fun getLeaderboard(@Query("limit") limit: Int = 50): Response<ApiResponse<List<HelperProfileDto>>>

    // --- Task Lifecycle ---
    @POST("tasks/{id}/assign")
    suspend fun assignHelper(
        @Path("id") id: String,
        @Body body: AssignHelperDto = AssignHelperDto()
    ): Response<ApiResponse<HelpRequestDto>>

    @POST("tasks/{id}/decline")
    suspend fun declineTask(@Path("id") id: String): Response<ApiResponse<HelpRequestDto>>

    @POST("tasks/{id}/confirm-start")
    suspend fun confirmTaskStart(@Path("id") id: String): Response<ApiResponse<HelpRequestDto>>

    @Multipart
    @POST("tasks/{id}/evidence/photo")
    suspend fun uploadEvidencePhoto(
        @Path("id") id: String,
        @Part photo: MultipartBody.Part
    ): Response<ApiResponse<UploadEvidencePhotoDto>>

    @GET("tasks/{id}/evidence")
    suspend fun getTaskEvidence(@Path("id") id: String): Response<ApiResponse<TaskEvidenceDto>>

    @POST("tasks/{id}/submit-completion")
    suspend fun submitCompletion(
        @Path("id") id: String,
        @Body body: SubmitCompletionDto
    ): Response<ApiResponse<HelpRequestDto>>

    @POST("tasks/{id}/verify-completion")
    suspend fun verifyCompletion(
        @Path("id") id: String,
        @Body body: VerifyCompletionDto
    ): Response<ApiResponse<HelpRequestDto>>

    // --- Live Helper Tracking ---
    @POST("tasks/{id}/location")
    suspend fun updateLiveLocation(
        @Path("id") id: String,
        @Body body: UpdateLiveLocationDto
    ): Response<ApiResponse<LiveTrackingDto>>

    @GET("tasks/{id}/location")
    suspend fun getLiveLocation(
        @Path("id") id: String
    ): Response<ApiResponse<LiveTrackingDto>>

    @POST("tasks/{id}/stop-tracking")
    suspend fun stopLiveLocation(
        @Path("id") id: String
    ): Response<ApiResponse<Unit>>

    // --- Chat ---
    @GET("chat/conversations")
    suspend fun getChatConversations(): Response<ApiResponse<List<ChatConversationDto>>>

    @GET("chat/messages")
    suspend fun getChatMessages(
        @Query("conversation_id") conversationId: String? = null,
        @Query("recipient_id") recipientId: String? = null,
        @Query("since_id") sinceId: String? = null,
        @Query("limit") limit: Int = 50
    ): Response<ApiResponse<List<ChatMessageDto>>>

    @POST("chat/messages")
    suspend fun sendMessage(@Body message: SendMessageDto): Response<ApiResponse<ChatMessageDto>>

    // --- Notifications ---
    @GET("notifications")
    suspend fun getNotifications(
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 30
    ): Response<ApiResponse<List<NotificationDto>>>

    @POST("notifications/{id}/read")
    suspend fun markNotificationAsRead(@Path("id") id: String): Response<ApiResponse<Map<String, Any>>>

    @POST("notifications/read-all")
    suspend fun markAllNotificationsAsRead(): Response<ApiResponse<Unit>>

    @DELETE("notifications")
    suspend fun clearAllNotifications(): Response<ApiResponse<Unit>>

    // --- Task History ---
    @GET("tasks/history")
    suspend fun getTaskHistory(): Response<ApiResponse<List<TaskHistoryDto>>>

    // --- SOS Emergency Alerts ---
    @POST("sos")
    suspend fun createEmergency(@Body request: CreateSosEmergencyDto): Response<ApiResponse<SosEmergencyDto>>

    @GET("sos/active")
    suspend fun getActiveEmergencies(
        @Query("lat") lat: Double? = null,
        @Query("lng") lng: Double? = null,
        @Query("radius") radius: Double? = null
    ): Response<ApiResponse<List<SosEmergencyDto>>>

    @GET("sos/my-active")
    suspend fun getMyActiveEmergency(): Response<ApiResponse<SosEmergencyDto?>>

    @GET("sos/{id}")
    suspend fun getEmergencyById(@Path("id") id: String): Response<ApiResponse<SosEmergencyDto>>

    @POST("sos/{id}/respond")
    suspend fun respondToEmergency(@Path("id") id: String): Response<ApiResponse<SosEmergencyDto>>

    @POST("sos/{id}/on-the-way")
    suspend fun markSosOnTheWay(@Path("id") id: String): Response<ApiResponse<SosEmergencyDto>>

    @POST("sos/{id}/arrived")
    suspend fun markSosArrived(@Path("id") id: String): Response<ApiResponse<SosEmergencyDto>>

    @POST("sos/{id}/complete")
    suspend fun completeSosEmergency(@Path("id") id: String): Response<ApiResponse<SosEmergencyDto>>

    @POST("sos/{id}/confirm-completion")
    suspend fun confirmSosCompletion(@Path("id") id: String): Response<ApiResponse<SosEmergencyDto>>

    @POST("sos/{id}/report-problem")
    suspend fun reportSosProblem(
        @Path("id") id: String,
        @Body body: SosReportProblemDto
    ): Response<ApiResponse<SosEmergencyDto>>

    @POST("sos/{id}/resolve")
    suspend fun resolveEmergency(@Path("id") id: String): Response<ApiResponse<SosEmergencyDto>>

    @POST("sos/{id}/cancel")
    suspend fun cancelEmergency(@Path("id") id: String): Response<ApiResponse<SosEmergencyDto>>

    @POST("sos/{id}/location")
    suspend fun updateSosLiveLocation(
        @Path("id") id: String,
        @Body body: UpdateLiveLocationDto
    ): Response<ApiResponse<SosLiveLocationDto>>

    @GET("sos/{id}/location")
    suspend fun getSosLiveLocation(@Path("id") id: String): Response<ApiResponse<SosLiveLocationDto>>

    @POST("sos/{id}/stop-location")
    suspend fun stopSosLiveLocation(@Path("id") id: String): Response<ApiResponse<Unit>>

    @POST("users/fcm-token")
    suspend fun registerFcmToken(@Body request: RegisterFcmTokenDto): Response<ApiResponse<Map<String, Any>>>

    @POST("users/fcm-token/deactivate")
    suspend fun deactivateFcmToken(
        @Body request: LogoutRequest,
        @Header("Authorization") authHeader: String? = null
    ): Response<ApiResponse<Map<String, Any>>>
}


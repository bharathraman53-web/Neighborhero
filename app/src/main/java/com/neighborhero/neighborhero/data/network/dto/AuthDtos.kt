package com.neighborhero.neighborhero.data.network.dto

import com.google.gson.annotations.SerializedName

data class RegisterRequest(
    @SerializedName("full_name") val fullName: String,
    @SerializedName("email") val email: String,
    @SerializedName("phone") val phone: String? = null,
    @SerializedName("password") val password: String,
    @SerializedName("neighborhood") val neighborhood: String? = null,
    @SerializedName("bio") val bio: String? = null,
    @SerializedName("skills") val skills: List<String>? = null,
    @SerializedName("role") val role: String? = null
)

data class LoginRequest(
    @SerializedName("email_or_phone") val emailOrPhone: String,
    @SerializedName("password") val password: String
)

data class UpdateProfileRequest(
    @SerializedName("full_name") val fullName: String? = null,
    @SerializedName("neighborhood") val neighborhood: String? = null,
    @SerializedName("bio") val bio: String? = null,
    @SerializedName("phone") val phone: String? = null,
    @SerializedName("skills") val skills: List<String>? = null,
    @SerializedName("role") val role: String? = null
)

data class AuthResponseData(
    @SerializedName("token") val token: String,
    @SerializedName("user") val user: UserDto
)

data class UserDto(
    @SerializedName("id") val id: String,
    @SerializedName("full_name") val fullName: String,
    @SerializedName("email") val email: String,
    @SerializedName("phone") val phone: String? = null,
    @SerializedName("neighborhood") val neighborhood: String = "",
    @SerializedName("bio") val bio: String = "",
    @SerializedName("avatar_url") val avatarUrl: String = "",
    @SerializedName("is_verified") val isVerified: Boolean = true,
    @SerializedName("points") val points: Int = 0,
    @SerializedName("completed_tasks_count") val completedTasksCount: Int = 0,
    @SerializedName("sos_completed_count") val sosCompletedCount: Int = 0,
    @SerializedName("sos_bonus_points_earned") val sosBonusPointsEarned: Int = 0,
    @SerializedName("rating") val rating: Float = 5.0f,
    @SerializedName("skills") val skills: List<String> = emptyList(),
    @SerializedName("role") val role: String? = null
)

data class ForgotPasswordRequest(
    @SerializedName("email_or_phone") val emailOrPhone: String
)

data class ForgotPasswordResponseData(
    @SerializedName("identifier") val identifier: String,
    @SerializedName("debug_otp") val debugOtp: String? = null,
    @SerializedName("expires_in_minutes") val expiresInMinutes: Int = 10
)

data class VerifyOtpRequest(
    @SerializedName("email_or_phone") val emailOrPhone: String,
    @SerializedName("otp") val otp: String
)

data class VerifyOtpResponseData(
    @SerializedName("reset_token") val resetToken: String,
    @SerializedName("message") val message: String = ""
)

data class ResetPasswordRequest(
    @SerializedName("reset_token") val resetToken: String,
    @SerializedName("new_password") val newPassword: String,
    @SerializedName("confirm_password") val confirmPassword: String
)

data class ChangePasswordRequest(
    @SerializedName("current_password") val currentPassword: String,
    @SerializedName("new_password") val newPassword: String,
    @SerializedName("confirm_password") val confirmPassword: String
)

data class ChangePasswordResponseData(
    @SerializedName("token") val token: String? = null,
    @SerializedName("message") val message: String = ""
)

data class LogoutRequest(
    @SerializedName("fcm_token") val fcmToken: String? = null,
    @SerializedName("device_name") val deviceName: String? = null
)

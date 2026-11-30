package com.neighborhero.neighborhero.data.network.dto

import com.google.gson.annotations.SerializedName
import com.neighborhero.neighborhero.data.model.SosEmergency
import com.neighborhero.neighborhero.data.model.SosStatus

data class CreateSosEmergencyDto(
    @SerializedName("description") val description: String,
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("address") val address: String? = null
)

data class RegisterFcmTokenDto(
    @SerializedName("fcm_token") val fcmToken: String,
    @SerializedName("device_type") val deviceType: String = "android",
    @SerializedName("device_name") val deviceName: String? = null
)

data class SosReportProblemDto(
    @SerializedName("reason") val reason: String
)

data class SosLiveLocationDto(
    @SerializedName("emergency_id") val emergencyId: String? = null,
    @SerializedName("status") val status: String? = null,
    @SerializedName("is_active") val isActive: Boolean = false,
    @SerializedName("is_stale") val isStale: Boolean = false,
    @SerializedName("helper_id") val helperId: String? = null,
    @SerializedName("helper_name") val helperName: String? = null,
    @SerializedName("helper_avatar") val helperAvatar: String? = null,
    @SerializedName("latitude") val latitude: Double? = null,
    @SerializedName("longitude") val longitude: Double? = null,
    @SerializedName("heading") val heading: Double? = null,
    @SerializedName("accuracy") val accuracy: Double? = null,
    @SerializedName("speed") val speed: Double? = null,
    @SerializedName("requester_latitude") val requesterLatitude: Double? = null,
    @SerializedName("requester_longitude") val requesterLongitude: Double? = null,
    @SerializedName("requester_address") val requesterAddress: String? = null,
    @SerializedName("distance_km") val distanceKm: Double? = null,
    @SerializedName("distance_miles") val distanceMiles: Double? = null,
    @SerializedName("eta_minutes") val etaMinutes: Int? = null,
    @SerializedName("updated_at") val updatedAt: String? = null,
    @SerializedName("message") val message: String? = null
)

data class SosEmergencyDto(
    @SerializedName("id") val id: String,
    @SerializedName("requester_id") val requesterId: String,
    @SerializedName("requester_name") val requesterName: String? = null,
    @SerializedName("requester_phone") val requesterPhone: String? = null,
    @SerializedName("requester_avatar") val requesterAvatar: String? = null,
    @SerializedName("description") val description: String,
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("address") val address: String? = null,
    @SerializedName("status") val status: String,
    @SerializedName("responding_helper_id") val respondingHelperId: String? = null,
    @SerializedName("responding_helper_name") val respondingHelperName: String? = null,
    @SerializedName("responding_helper_phone") val respondingHelperPhone: String? = null,
    @SerializedName("responding_helper_avatar") val respondingHelperAvatar: String? = null,
    @SerializedName("responding_at") val respondingAt: String? = null,
    @SerializedName("on_the_way_at") val onTheWayAt: String? = null,
    @SerializedName("arrived_at") val arrivedAt: String? = null,
    @SerializedName("helper_completed_at") val helperCompletedAt: String? = null,
    @SerializedName("requester_confirmed_at") val requesterConfirmedAt: String? = null,
    @SerializedName("resolved_at") val resolvedAt: String? = null,
    @SerializedName("cancelled_at") val cancelledAt: String? = null,
    @SerializedName("expired_at") val expiredAt: String? = null,
    @SerializedName("problem_reason") val problemReason: String? = null,
    @SerializedName("reported_at") val reportedAt: String? = null,
    @SerializedName("notified_helpers_count") val notifiedHelpersCount: Int = 0,
    @SerializedName("distance_km") val distanceKm: Double? = null,
    @SerializedName("created_at") val createdAt: String? = null,
    @SerializedName("updated_at") val updatedAt: String? = null,
    @SerializedName("time_ago") val timeAgo: String? = null
) {
    fun toDomain(): SosEmergency {
        val parsedStatus = try {
            SosStatus.valueOf(status.uppercase())
        } catch (_: Exception) {
            SosStatus.ACTIVE
        }
        return SosEmergency(
            id = id,
            requesterId = requesterId,
            requesterName = requesterName ?: "Neighbor",
            requesterPhone = requesterPhone,
            requesterAvatar = requesterAvatar,
            description = description,
            latitude = latitude,
            longitude = longitude,
            address = address ?: "Current Location",
            status = parsedStatus,
            respondingHelperId = respondingHelperId,
            respondingHelperName = respondingHelperName,
            respondingHelperPhone = respondingHelperPhone,
            respondingHelperAvatar = respondingHelperAvatar,
            respondingAt = respondingAt,
            onTheWayAt = onTheWayAt,
            arrivedAt = arrivedAt,
            helperCompletedAt = helperCompletedAt,
            requesterConfirmedAt = requesterConfirmedAt,
            resolvedAt = resolvedAt,
            cancelledAt = cancelledAt,
            expiredAt = expiredAt,
            problemReason = problemReason,
            reportedAt = reportedAt,
            notifiedHelpersCount = notifiedHelpersCount,
            distanceKm = distanceKm,
            createdAt = createdAt,
            timeAgo = timeAgo
        )
    }
}

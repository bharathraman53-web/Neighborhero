package com.neighborhero.neighborhero.data.model

data class SosEmergency(
    val id: String,
    val requesterId: String,
    val requesterName: String,
    val requesterPhone: String? = null,
    val requesterAvatar: String? = null,
    val description: String,
    val latitude: Double,
    val longitude: Double,
    val address: String,
    val status: SosStatus = SosStatus.ACTIVE,
    val respondingHelperId: String? = null,
    val respondingHelperName: String? = null,
    val respondingHelperPhone: String? = null,
    val respondingHelperAvatar: String? = null,
    val respondingAt: String? = null,
    val onTheWayAt: String? = null,
    val arrivedAt: String? = null,
    val helperCompletedAt: String? = null,
    val requesterConfirmedAt: String? = null,
    val resolvedAt: String? = null,
    val cancelledAt: String? = null,
    val expiredAt: String? = null,
    val problemReason: String? = null,
    val reportedAt: String? = null,
    val notifiedHelpersCount: Int = 0,
    val distanceKm: Double? = null,
    val createdAt: String? = null,
    val timeAgo: String? = null
) {
    val isOngoing: Boolean
        get() = status in setOf(
            SosStatus.ACTIVE,
            SosStatus.RESPONDING,
            SosStatus.ON_THE_WAY,
            SosStatus.ARRIVED,
            SosStatus.HELP_COMPLETED_PENDING_CONFIRMATION
        )

    val isTrackable: Boolean
        get() = status in setOf(
            SosStatus.ACTIVE,
            SosStatus.RESPONDING,
            SosStatus.ON_THE_WAY,
            SosStatus.ARRIVED
        )

    val isTerminal: Boolean
        get() = !isOngoing
}

enum class SosStatus {
    ACTIVE,
    RESPONDING,
    ON_THE_WAY,
    ARRIVED,
    HELP_COMPLETED_PENDING_CONFIRMATION,
    COMPLETED,
    RESOLVED,
    CANCELLED,
    REPORTED,
    EXPIRED
}

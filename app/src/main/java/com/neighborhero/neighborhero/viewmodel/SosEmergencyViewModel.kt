package com.neighborhero.neighborhero.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neighborhero.neighborhero.data.model.SosEmergency
import com.neighborhero.neighborhero.data.model.SosStatus
import com.neighborhero.neighborhero.data.network.RoadRouteResult
import com.neighborhero.neighborhero.data.network.RoadRoutingService
import com.neighborhero.neighborhero.data.network.dto.SosLiveLocationDto
import com.neighborhero.neighborhero.data.repository.RepositoryProvider
import com.neighborhero.neighborhero.data.repository.SosEmergencyRepository
import com.neighborhero.neighborhero.service.HelperLocationService
import com.neighborhero.neighborhero.util.LocationHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.osmdroid.util.GeoPoint

enum class SosPollingConnectionState {
    IDLE,
    CONNECTED,
    RECONNECTING
}

class SosEmergencyViewModel(
    private val repository: SosEmergencyRepository = RepositoryProvider.sosEmergencyRepository
) : ViewModel() {

    private val _isActivating = MutableStateFlow(false)
    val isActivating: StateFlow<Boolean> = _isActivating.asStateFlow()

    private val _activationError = MutableStateFlow<String?>(null)
    val activationError: StateFlow<String?> = _activationError.asStateFlow()

    private val _activeEmergency = MutableStateFlow<SosEmergency?>(null)
    val activeEmergency: StateFlow<SosEmergency?> = _activeEmergency.asStateFlow()

    private val _myActiveEmergency = MutableStateFlow<SosEmergency?>(null)
    val myActiveEmergency: StateFlow<SosEmergency?> = _myActiveEmergency.asStateFlow()

    private val _activeEmergenciesList = MutableStateFlow<List<SosEmergency>>(emptyList())
    val activeEmergenciesList: StateFlow<List<SosEmergency>> = _activeEmergenciesList.asStateFlow()

    private val _currentEmergencyDetails = MutableStateFlow<SosEmergency?>(null)
    val currentEmergencyDetails: StateFlow<SosEmergency?> = _currentEmergencyDetails.asStateFlow()

    private val _isLoadingDetails = MutableStateFlow(false)
    val isLoadingDetails: StateFlow<Boolean> = _isLoadingDetails.asStateFlow()

    private val _detailsError = MutableStateFlow<String?>(null)
    val detailsError: StateFlow<String?> = _detailsError.asStateFlow()

    private val _isPerformingAction = MutableStateFlow(false)
    val isPerformingAction: StateFlow<Boolean> = _isPerformingAction.asStateFlow()

    private val _actionSuccessMessage = MutableStateFlow<String?>(null)
    val actionSuccessMessage: StateFlow<String?> = _actionSuccessMessage.asStateFlow()

    private val _actionErrorMessage = MutableStateFlow<String?>(null)
    val actionErrorMessage: StateFlow<String?> = _actionErrorMessage.asStateFlow()

    // Live Location, Network Polling & Road Route State
    private val _liveLocation = MutableStateFlow<SosLiveLocationDto?>(null)
    val liveLocation: StateFlow<SosLiveLocationDto?> = _liveLocation.asStateFlow()

    private val _roadRoute = MutableStateFlow<RoadRouteResult?>(null)
    val roadRoute: StateFlow<RoadRouteResult?> = _roadRoute.asStateFlow()

    private val _trackingNotice = MutableStateFlow<String?>(null)
    val trackingNotice: StateFlow<String?> = _trackingNotice.asStateFlow()

    private val _pollingConnectionState = MutableStateFlow(SosPollingConnectionState.IDLE)
    val pollingConnectionState: StateFlow<SosPollingConnectionState> = _pollingConnectionState.asStateFlow()

    private val _isConnectionInterrupted = MutableStateFlow(false)
    val isConnectionInterrupted: StateFlow<Boolean> = _isConnectionInterrupted.asStateFlow()

    private var pollingJob: Job? = null
    private var pollingEmergencyId: String? = null
    private var routingJob: Job? = null
    private var helperLocationObserverJob: Job? = null
    private val roadRoutingService = RoadRoutingService.getInstance()

    fun clearActivationError() {
        _activationError.value = null
    }

    fun clearActionStatus() {
        _actionSuccessMessage.value = null
        _actionErrorMessage.value = null
    }

    fun clearTrackingNotice() {
        _trackingNotice.value = null
    }

    fun activateEmergency(
        description: String,
        latitude: Double,
        longitude: Double,
        address: String? = null,
        onSuccess: (SosEmergency) -> Unit = {}
    ) {
        if (_isActivating.value) return
        _isActivating.value = true
        _activationError.value = null

        viewModelScope.launch {
            val result = repository.createEmergency(
                description = description,
                latitude = latitude,
                longitude = longitude,
                address = address
            )
            result.onSuccess { created ->
                _isActivating.value = false
                _activeEmergency.value = created
                _myActiveEmergency.value = created
                _currentEmergencyDetails.value = created
                _liveLocation.value = null
                _roadRoute.value = null
                _isConnectionInterrupted.value = false
                _pollingConnectionState.value = SosPollingConnectionState.CONNECTED
                onSuccess(created)
            }.onFailure { err ->
                _isActivating.value = false
                _activationError.value = err.message ?: "Failed to activate SOS emergency alert"
            }
        }
    }

    fun loadMyActiveEmergency(onLoaded: (SosEmergency?) -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.getMyActiveEmergency()
            result.onSuccess { active ->
                _myActiveEmergency.value = active
                onLoaded(active)
            }.onFailure {
                onLoaded(_myActiveEmergency.value)
            }
        }
    }

    fun loadEmergencyDetails(emergencyId: String, silent: Boolean = false) {
        if (!silent) {
            _isLoadingDetails.value = true
            _detailsError.value = null
        }

        viewModelScope.launch {
            val result = repository.getEmergencyById(emergencyId)
            result.onSuccess { data ->
                _isLoadingDetails.value = false
                _detailsError.value = null
                _currentEmergencyDetails.value = data
                _isConnectionInterrupted.value = false
                _pollingConnectionState.value = SosPollingConnectionState.CONNECTED
                if (data.isOngoing) {
                    _myActiveEmergency.value = data
                } else if (_myActiveEmergency.value?.id == data.id) {
                    _myActiveEmergency.value = null
                }
            }.onFailure { err ->
                _isLoadingDetails.value = false
                if (_currentEmergencyDetails.value?.id == emergencyId) {
                    markConnectionInterrupted()
                } else if (!silent) {
                    _detailsError.value = err.message ?: "Failed to load emergency details"
                }
            }
        }
    }

    fun fetchSosLiveLocation(emergencyId: String) {
        viewModelScope.launch {
            refreshLocationOnce(emergencyId)
        }
    }

    private fun markConnectionInterrupted() {
        _isConnectionInterrupted.value = true
        _pollingConnectionState.value = SosPollingConnectionState.RECONNECTING
        // Do not display previously received coordinates as currently live while disconnected
        val currentLoc = _liveLocation.value
        if (currentLoc != null && currentLoc.isActive) {
            _liveLocation.value = currentLoc.copy(
                isActive = false,
                isStale = true,
                distanceKm = null,
                etaMinutes = null,
                message = "Waiting for helper's latest location..."
            )
            _roadRoute.value = null
        }
    }

    private suspend fun refreshLocationOnce(emergencyId: String) {
        val locRes = repository.getLiveLocation(emergencyId)
        locRes.onSuccess { tracking ->
            _isConnectionInterrupted.value = false
            _pollingConnectionState.value = SosPollingConnectionState.CONNECTED
            _liveLocation.value = tracking
            val hLat = tracking.latitude
            val hLng = tracking.longitude
            val rLat = tracking.requesterLatitude
            val rLng = tracking.requesterLongitude
            if (tracking.isActive && !tracking.isStale && hLat != null && hLng != null && rLat != null && rLng != null) {
                updateRoadRouteIfNecessary(hLat, hLng, rLat, rLng)
            } else {
                _roadRoute.value = null
            }
        }.onFailure {
            markConnectionInterrupted()
        }
    }

    private fun updateRoadRouteIfNecessary(
        helperLat: Double,
        helperLng: Double,
        destLat: Double,
        destLng: Double
    ) {
        val origin = GeoPoint(helperLat, helperLng)
        val dest = GeoPoint(destLat, destLng)
        if (roadRoutingService.shouldRecalculate(origin, dest) || _roadRoute.value == null) {
            routingJob?.cancel()
            routingJob = viewModelScope.launch {
                val res = roadRoutingService.fetchRoadRoute(helperLat, helperLng, destLat, destLng)
                if (res.isSuccess) {
                    _roadRoute.value = res.getOrNull()
                }
            }
        }
    }

    /**
     * Executes one polling iteration cleanly (used both by the continuous polling loop and unit tests).
     * Returns true if polling should continue, false if the emergency reached a terminal state.
     */
    internal suspend fun pollOnce(emergencyId: String): Boolean {
        val detailsRes = repository.getEmergencyById(emergencyId)
        var shouldContinue = true

        detailsRes.onSuccess { updated ->
            _detailsError.value = null
            _currentEmergencyDetails.value = updated
            if (updated.isOngoing) {
                _myActiveEmergency.value = updated
            } else if (_myActiveEmergency.value?.id == updated.id) {
                _myActiveEmergency.value = null
            }

            if (updated.isTerminal) {
                _isConnectionInterrupted.value = false
                _pollingConnectionState.value = SosPollingConnectionState.CONNECTED
                _liveLocation.value = _liveLocation.value?.copy(isActive = false, isStale = false)
                _roadRoute.value = null
                shouldContinue = false
            } else if (updated.isTrackable && !updated.respondingHelperId.isNullOrBlank()) {
                refreshLocationOnce(emergencyId)
            } else {
                _isConnectionInterrupted.value = false
                _pollingConnectionState.value = SosPollingConnectionState.CONNECTED
                _liveLocation.value = _liveLocation.value?.copy(isActive = false, isStale = false)
                _roadRoute.value = null
            }
        }.onFailure {
            markConnectionInterrupted()
        }

        return shouldContinue
    }

    fun startSosPolling(emergencyId: String, intervalMs: Long = 3000L) {
        if (pollingJob?.isActive == true && pollingEmergencyId == emergencyId) return
        pollingJob?.cancel()
        pollingEmergencyId = emergencyId
        _isConnectionInterrupted.value = false
        _pollingConnectionState.value = SosPollingConnectionState.CONNECTED
        pollingJob = viewModelScope.launch {
            while (isActive) {
                val shouldContinue = pollOnce(emergencyId)
                if (!shouldContinue) {
                    pollingEmergencyId = null
                    pollingJob = null
                    break
                }
                delay(intervalMs)
            }
        }
    }

    fun stopSosPolling(emergencyId: String? = null) {
        if (emergencyId == null || pollingEmergencyId == emergencyId) {
            pollingJob?.cancel()
            pollingJob = null
            pollingEmergencyId = null
            _isConnectionInterrupted.value = false
            _pollingConnectionState.value = SosPollingConnectionState.IDLE
        }
    }

    fun startHelperLocationSharing(context: Context, emergencyId: String): Boolean {
        if (!LocationHelper.hasLocationPermission(context)) {
            _trackingNotice.value = "Location permission is required to share live GPS with the requester."
            return false
        }
        if (!LocationHelper.isLocationServiceEnabled(context)) {
            _trackingNotice.value = "GPS is disabled. Please enable Location Services to share live coordinates."
            return false
        }

        _trackingNotice.value = null
        val started = HelperLocationService.startSosTracking(context, emergencyId)
        if (!started) {
            _trackingNotice.value = "Unable to start foreground location service. Check location permissions."
            return false
        }

        helperLocationObserverJob?.cancel()
        helperLocationObserverJob = viewModelScope.launch {
            HelperLocationService.latestSosTracking.collect { tracking ->
                if (tracking != null && tracking.emergencyId == emergencyId) {
                    _liveLocation.value = tracking
                    val hLat = tracking.latitude
                    val hLng = tracking.longitude
                    val rLat = tracking.requesterLatitude
                    val rLng = tracking.requesterLongitude
                    if (tracking.isActive && !tracking.isStale && hLat != null && hLng != null && rLat != null && rLng != null) {
                        updateRoadRouteIfNecessary(hLat, hLng, rLat, rLng)
                    }
                }
            }
        }
        return true
    }

    fun stopHelperLocationSharing(context: Context, emergencyId: String) {
        helperLocationObserverJob?.cancel()
        helperLocationObserverJob = null
        HelperLocationService.stopTracking(context)
        viewModelScope.launch {
            repository.stopLiveLocation(emergencyId)
        }
    }

    fun loadActiveEmergencies(lat: Double? = null, lng: Double? = null, radius: Double? = null) {
        viewModelScope.launch {
            val result = repository.getActiveEmergencies(lat, lng, radius)
            result.onSuccess { list ->
                _activeEmergenciesList.value = list
            }
        }
    }

    private fun performLifecycleAction(
        successMessage: String,
        fallbackError: String,
        action: suspend () -> Result<SosEmergency>,
        onSuccess: (SosEmergency) -> Unit = {}
    ) {
        if (_isPerformingAction.value) return
        _isPerformingAction.value = true
        _actionErrorMessage.value = null
        _actionSuccessMessage.value = null

        viewModelScope.launch {
            val result = action()
            result.onSuccess { updated ->
                _isPerformingAction.value = false
                _currentEmergencyDetails.value = updated
                if (updated.isOngoing) {
                    _myActiveEmergency.value = updated
                } else if (_myActiveEmergency.value?.id == updated.id) {
                    _myActiveEmergency.value = null
                }
                _actionSuccessMessage.value = successMessage
                onSuccess(updated)
            }.onFailure { err ->
                _isPerformingAction.value = false
                _actionErrorMessage.value = err.message ?: fallbackError
            }
        }
    }

    fun respondToEmergency(emergencyId: String, onSuccess: () -> Unit = {}) {
        performLifecycleAction(
            successMessage = "You are now responding to this emergency!",
            fallbackError = "Could not claim emergency response",
            action = { repository.respondToEmergency(emergencyId) },
            onSuccess = { onSuccess() }
        )
    }

    fun markOnTheWay(context: Context, emergencyId: String, onSuccess: () -> Unit = {}) {
        performLifecycleAction(
            successMessage = "Requester notified: You are on the way!",
            fallbackError = "Failed to update status to On The Way",
            action = { repository.markOnTheWay(emergencyId) },
            onSuccess = {
                startHelperLocationSharing(context, emergencyId)
                onSuccess()
            }
        )
    }

    fun markArrived(emergencyId: String, onSuccess: () -> Unit = {}) {
        performLifecycleAction(
            successMessage = "Requester notified: You have arrived!",
            fallbackError = "Failed to update status to Arrived",
            action = { repository.markArrived(emergencyId) },
            onSuccess = { onSuccess() }
        )
    }

    fun completeEmergency(context: Context, emergencyId: String, onSuccess: () -> Unit = {}) {
        stopHelperLocationSharing(context, emergencyId)
        performLifecycleAction(
            successMessage = "Marked as completed. Waiting for requester confirmation.",
            fallbackError = "Failed to mark SOS as completed",
            action = { repository.completeEmergency(emergencyId) },
            onSuccess = { onSuccess() }
        )
    }

    fun confirmCompletion(emergencyId: String, onSuccess: () -> Unit = {}) {
        performLifecycleAction(
            successMessage = "Help confirmed! Glad you are safe.",
            fallbackError = "Failed to confirm help completion",
            action = { repository.confirmCompletion(emergencyId) },
            onSuccess = {
                _liveLocation.value = _liveLocation.value?.copy(isActive = false, isStale = false)
                _roadRoute.value = null
                onSuccess()
            }
        )
    }

    fun reportProblem(emergencyId: String, reason: String, onSuccess: () -> Unit = {}) {
        performLifecycleAction(
            successMessage = "Problem report submitted. Our safety team will review it.",
            fallbackError = "Failed to submit problem report",
            action = { repository.reportProblem(emergencyId, reason) },
            onSuccess = {
                _liveLocation.value = _liveLocation.value?.copy(isActive = false, isStale = false)
                _roadRoute.value = null
                onSuccess()
            }
        )
    }

    fun resolveEmergency(emergencyId: String, onSuccess: () -> Unit = {}) {
        performLifecycleAction(
            successMessage = "Emergency has been resolved.",
            fallbackError = "Failed to resolve emergency",
            action = { repository.resolveEmergency(emergencyId) },
            onSuccess = { onSuccess() }
        )
    }

    fun cancelEmergency(context: Context, emergencyId: String, onSuccess: () -> Unit = {}) {
        HelperLocationService.stopTracking(context)
        performLifecycleAction(
            successMessage = "Emergency alert cancelled.",
            fallbackError = "Failed to cancel emergency",
            action = { repository.cancelEmergency(emergencyId) },
            onSuccess = {
                _liveLocation.value = _liveLocation.value?.copy(isActive = false, isStale = false)
                _roadRoute.value = null
                onSuccess()
            }
        )
    }

    override fun onCleared() {
        super.onCleared()
        stopSosPolling()
        helperLocationObserverJob?.cancel()
        routingJob?.cancel()
    }
}

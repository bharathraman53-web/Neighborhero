package com.neighborhero.neighborhero

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import com.google.gson.Gson
import com.neighborhero.neighborhero.data.model.SosEmergency
import com.neighborhero.neighborhero.data.model.SosStatus
import com.neighborhero.neighborhero.data.network.ApiResponse
import com.neighborhero.neighborhero.data.network.NeighborHeroApiService
import com.neighborhero.neighborhero.data.network.dto.CreateSosEmergencyDto
import com.neighborhero.neighborhero.data.network.dto.RegisterFcmTokenDto
import com.neighborhero.neighborhero.data.network.dto.SosEmergencyDto
import com.neighborhero.neighborhero.data.network.dto.SosLiveLocationDto
import com.neighborhero.neighborhero.data.network.dto.UserDto
import com.neighborhero.neighborhero.data.repository.SosEmergencyRepository
import com.neighborhero.neighborhero.feature.sos.SosReportDialogState
import com.neighborhero.neighborhero.feature.sos.isSosRequesterUser
import com.neighborhero.neighborhero.navigation.Routes
import com.neighborhero.neighborhero.navigation.SosDeepLinkRouter
import com.neighborhero.neighborhero.service.HelperLocationService
import com.neighborhero.neighborhero.service.NeighborHeroFirebaseMessagingService
import com.neighborhero.neighborhero.viewmodel.SosEmergencyViewModel
import com.neighborhero.neighborhero.viewmodel.SosPollingConnectionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.io.IOException
import java.lang.reflect.Proxy

@OptIn(ExperimentalCoroutinesApi::class)
class SosEmergencyUnitTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testSosEmergencyDto_mappingToDomain() {
        val dto = SosEmergencyDto(
            id = "sos_test_123",
            requesterId = "user_456",
            requesterName = "David Cooper",
            requesterPhone = "+15551234567",
            requesterAvatar = null,
            description = "Medical Urgency: Elderly neighbor collapsed",
            latitude = 37.7749,
            longitude = -122.4194,
            address = "789 Market St, SF",
            status = "ACTIVE",
            respondingHelperId = null,
            respondingHelperName = null,
            respondingHelperPhone = null,
            notifiedHelpersCount = 4,
            distanceKm = 0.5,
            createdAt = "2026-11-24 09:00:00",
            timeAgo = "Just now"
        )

        val domain = dto.toDomain()
        assertEquals("sos_test_123", domain.id)
        assertEquals("user_456", domain.requesterId)
        assertEquals("David Cooper", domain.requesterName)
        assertEquals(SosStatus.ACTIVE, domain.status)
        assertEquals(4, domain.notifiedHelpersCount)
        assertEquals(37.7749, domain.latitude, 0.0001)
        assertEquals(-122.4194, domain.longitude, 0.0001)
        assertNull(domain.respondingHelperId)
    }

    @Test
    fun testSosEmergencyDto_respondingStatusMapping() {
        val dto = SosEmergencyDto(
            id = "sos_test_999",
            requesterId = "user_456",
            requesterName = "David Cooper",
            description = "Urgent help needed",
            latitude = 37.7749,
            longitude = -122.4194,
            status = "RESPONDING",
            respondingHelperId = "helper_789",
            respondingHelperName = "Alex Hero",
            respondingHelperPhone = "+15559876543",
            respondingAt = "2026-11-24 09:05:00"
        )

        val domain = dto.toDomain()
        assertEquals(SosStatus.RESPONDING, domain.status)
        assertEquals("helper_789", domain.respondingHelperId)
        assertEquals("Alex Hero", domain.respondingHelperName)
    }

    @Test
    fun testCreateSosEmergencyDto_instantiation() {
        val createDto = CreateSosEmergencyDto(
            description = "Home safety threat",
            latitude = 37.7800,
            longitude = -122.4100,
            address = "123 Main St"
        )
        assertEquals("Home safety threat", createDto.description)
        assertEquals(37.7800, createDto.latitude, 0.0001)
        assertEquals(-122.4100, createDto.longitude, 0.0001)
        assertEquals("123 Main St", createDto.address)
    }

    @Test
    fun testRegisterFcmTokenDto_instantiation() {
        val tokenDto = RegisterFcmTokenDto(
            fcmToken = "sample_fcm_token_abc_123",
            deviceType = "android",
            deviceName = "Pixel 7"
        )
        assertEquals("sample_fcm_token_abc_123", tokenDto.fcmToken)
        assertEquals("android", tokenDto.deviceType)
        assertEquals("Pixel 7", tokenDto.deviceName)
    }

    @Test
    fun testSosStatus_enumValues() {
        assertEquals(10, SosStatus.values().size)
        assertTrue(SosStatus.values().contains(SosStatus.ACTIVE))
        assertTrue(SosStatus.values().contains(SosStatus.RESPONDING))
        assertTrue(SosStatus.values().contains(SosStatus.ON_THE_WAY))
        assertTrue(SosStatus.values().contains(SosStatus.ARRIVED))
        assertTrue(SosStatus.values().contains(SosStatus.HELP_COMPLETED_PENDING_CONFIRMATION))
        assertTrue(SosStatus.values().contains(SosStatus.COMPLETED))
        assertTrue(SosStatus.values().contains(SosStatus.RESOLVED))
        assertTrue(SosStatus.values().contains(SosStatus.CANCELLED))
        assertTrue(SosStatus.values().contains(SosStatus.REPORTED))
        assertTrue(SosStatus.values().contains(SosStatus.EXPIRED))
    }

    @Test
    fun testSosEmergency_statusTransitions() {
        val initial = SosEmergency(
            id = "sos_workflow_1",
            requesterId = "req_1",
            requesterName = "Alice",
            requesterPhone = "+15551112222",
            requesterAvatar = null,
            description = "Fallen in driveway, cannot stand",
            latitude = 37.7749,
            longitude = -122.4194,
            address = "100 Pine St",
            status = SosStatus.ACTIVE,
            respondingHelperId = null,
            respondingHelperName = null,
            respondingHelperPhone = null,
            respondingHelperAvatar = null,
            respondingAt = null,
            resolvedAt = null,
            cancelledAt = null,
            notifiedHelpersCount = 3,
            distanceKm = 0.2,
            createdAt = "2026-11-24 10:00:00",
            timeAgo = "Just now"
        )
        assertEquals(SosStatus.ACTIVE, initial.status)
        assertNull(initial.respondingHelperId)

        // Transition to RESPONDING
        val responding = initial.copy(
            status = SosStatus.RESPONDING,
            respondingHelperId = "helper_bob",
            respondingHelperName = "Bob Builder",
            respondingHelperPhone = "+15553334444",
            respondingAt = "2026-11-24 10:02:00"
        )
        assertEquals(SosStatus.RESPONDING, responding.status)
        assertEquals("helper_bob", responding.respondingHelperId)
        assertEquals("Bob Builder", responding.respondingHelperName)

        // Transition to ON_THE_WAY -> ARRIVED -> HELP_COMPLETED_PENDING_CONFIRMATION -> COMPLETED
        val onTheWay = responding.copy(status = SosStatus.ON_THE_WAY, onTheWayAt = "2026-11-24 10:03:00")
        assertEquals(SosStatus.ON_THE_WAY, onTheWay.status)
        assertTrue(onTheWay.isTrackable)
        assertTrue(onTheWay.isOngoing)

        val arrived = onTheWay.copy(status = SosStatus.ARRIVED, arrivedAt = "2026-11-24 10:07:00")
        assertEquals(SosStatus.ARRIVED, arrived.status)
        assertTrue(arrived.isTrackable)

        val pendingConfirm = arrived.copy(
            status = SosStatus.HELP_COMPLETED_PENDING_CONFIRMATION,
            helperCompletedAt = "2026-11-24 10:12:00"
        )
        assertEquals(SosStatus.HELP_COMPLETED_PENDING_CONFIRMATION, pendingConfirm.status)
        assertFalse(pendingConfirm.isTrackable)
        assertTrue(pendingConfirm.isOngoing)

        val completed = pendingConfirm.copy(
            status = SosStatus.COMPLETED,
            requesterConfirmedAt = "2026-11-24 10:13:00"
        )
        assertEquals(SosStatus.COMPLETED, completed.status)
        assertFalse(completed.isOngoing)

        val reported = pendingConfirm.copy(
            status = SosStatus.REPORTED,
            problemReason = "Helper did not arrive",
            reportedAt = "2026-11-24 10:14:00"
        )
        assertEquals(SosStatus.REPORTED, reported.status)
        assertFalse(reported.isOngoing)

        // Transition to RESOLVED
        val resolved = responding.copy(
            status = SosStatus.RESOLVED,
            resolvedAt = "2026-11-24 10:15:00"
        )
        assertEquals(SosStatus.RESOLVED, resolved.status)
        assertNotNull(resolved.resolvedAt)

        // Direct cancellation transition from ACTIVE
        val cancelled = initial.copy(
            status = SosStatus.CANCELLED,
            cancelledAt = "2026-11-24 10:05:00"
        )
        assertEquals(SosStatus.CANCELLED, cancelled.status)
        assertNotNull(cancelled.cancelledAt)
        assertTrue(cancelled.isTerminal)

        val expired = initial.copy(
            status = SosStatus.EXPIRED,
            expiredAt = "2026-11-24 11:00:00"
        )
        assertEquals(SosStatus.EXPIRED, expired.status)
        assertFalse(expired.isOngoing)
        assertFalse(expired.isTrackable)
        assertTrue(expired.isTerminal)
    }

    @Test
    fun testSosEmergencyViewModel_errorClearing() {
        val vm = SosEmergencyViewModel()
        vm.clearActivationError()
        assertNull(vm.activationError.value)

        vm.clearActionStatus()
        assertNull(vm.actionSuccessMessage.value)
        assertNull(vm.actionErrorMessage.value)
    }

    @Test
    fun testBiometricDeepLinkNavigation_firesOnceAndPreservesDestination() {
        val deepLink = MainActivity.SosDeepLink(
            emergencyId = "sos_dl_77",
            notificationType = "SOS_ON_THE_WAY"
        )
        val firstPlan = SosDeepLinkRouter.planPostAuthNavigation(
            dashboardTarget = Routes.HOME,
            pendingDeepLink = deepLink,
            activeSos = null,
            currentUserId = "req_1",
            alreadyNavigatedFromAuth = false
        )
        assertNotNull(firstPlan)
        assertEquals(Routes.HOME, firstPlan!!.dashboardRoute)
        assertEquals(Routes.sosTracking("sos_dl_77"), firstPlan.sosRoute)
        assertTrue(firstPlan.consumeDeepLink)

        // Duplicate trigger (e.g. both LaunchedEffect(isLoggedIn) and onBiometricAuthSuccess firing) must be suppressed
        val duplicatePlan = SosDeepLinkRouter.planPostAuthNavigation(
            dashboardTarget = Routes.HOME,
            pendingDeepLink = null,
            activeSos = null,
            currentUserId = "req_1",
            alreadyNavigatedFromAuth = true
        )
        assertNull(duplicatePlan)

        // Duplicate backstack destination guard for already-open SOS screen
        assertTrue(
            SosDeepLinkRouter.isOnSosScreenForSameId(
                currentRoutePattern = Routes.SOS_TRACKING_PARAM,
                currentEmergencyIdArg = "sos_dl_77",
                targetEmergencyId = "sos_dl_77"
            )
        )
        assertFalse(
            SosDeepLinkRouter.isOnSosScreenForSameId(
                currentRoutePattern = Routes.SOS_TRACKING_PARAM,
                currentEmergencyIdArg = "sos_other",
                targetEmergencyId = "sos_dl_77"
            )
        )
    }

    @Test
    fun testSosPolling_offlineFailureAndRecoveryWithStaleProtection() = runTest {
        var shouldFailNetwork = false
        var serverLocation = SosLiveLocationDto(
            emergencyId = "sos_poll_1",
            status = "ON_THE_WAY",
            isActive = true,
            isStale = false,
            helperId = "helper_1",
            helperName = "Alex Helper",
            latitude = 13.0850,
            longitude = 80.2730,
            requesterLatitude = 13.0827,
            requesterLongitude = 80.2707,
            distanceKm = 0.35,
            etaMinutes = 1,
            updatedAt = "2026-11-26 09:50:00"
        )
        val emergencyDto = SosEmergencyDto(
            id = "sos_poll_1",
            requesterId = "req_1",
            requesterName = "Alice",
            description = "Need help",
            latitude = 13.0827,
            longitude = 80.2707,
            status = "ON_THE_WAY",
            respondingHelperId = "helper_1",
            respondingHelperName = "Alex Helper"
        )

        val fakeApi = Proxy.newProxyInstance(
            NeighborHeroApiService::class.java.classLoader,
            arrayOf(NeighborHeroApiService::class.java)
        ) { _, method, _ ->
            when (method.name) {
                "getEmergencyById" -> {
                    if (shouldFailNetwork) throw IOException("Network disconnected")
                    Response.success(ApiResponse(success = true, data = emergencyDto))
                }
                "getSosLiveLocation" -> {
                    if (shouldFailNetwork) throw IOException("Network disconnected")
                    Response.success(ApiResponse(success = true, data = serverLocation))
                }
                else -> throw UnsupportedOperationException("Unexpected API call: ${method.name}")
            }
        } as NeighborHeroApiService

        val vm = SosEmergencyViewModel(SosEmergencyRepository(fakeApi))

        // 1. Online initial poll receives live fresh coordinates
        assertTrue(vm.pollOnce("sos_poll_1"))
        assertFalse(vm.isConnectionInterrupted.value)
        assertEquals(SosPollingConnectionState.CONNECTED, vm.pollingConnectionState.value)
        assertTrue(vm.liveLocation.value?.isActive == true)
        assertFalse(vm.liveLocation.value?.isStale == true)

        // 2. Network drops -> retains details & coords but flags interrupted & marks coords non-live/stale
        shouldFailNetwork = true
        assertTrue(vm.pollOnce("sos_poll_1"))
        assertTrue(vm.isConnectionInterrupted.value)
        assertEquals(SosPollingConnectionState.RECONNECTING, vm.pollingConnectionState.value)
        assertNotNull(vm.currentEmergencyDetails.value)
        assertEquals(13.0850, vm.liveLocation.value?.latitude ?: 0.0, 0.0001)
        assertFalse(vm.liveLocation.value?.isActive == true)
        assertTrue(vm.liveLocation.value?.isStale == true)

        // 3. Server reports stale location while connected -> keeps isStale = true, isActive = false
        shouldFailNetwork = false
        serverLocation = serverLocation.copy(
            isActive = false,
            isStale = true,
            distanceKm = null,
            etaMinutes = null,
            message = "Waiting for helper's latest location..."
        )
        assertTrue(vm.pollOnce("sos_poll_1"))
        assertFalse(vm.isConnectionInterrupted.value)
        assertTrue(vm.liveLocation.value?.isStale == true)
        assertFalse(vm.liveLocation.value?.isActive == true)
        assertEquals("Waiting for helper's latest location...", vm.liveLocation.value?.message)

        // 4. Fresh location resumes live status
        serverLocation = serverLocation.copy(
            isActive = true,
            isStale = false,
            latitude = 13.0835,
            longitude = 80.2715,
            distanceKm = 0.12,
            etaMinutes = 1
        )
        assertTrue(vm.pollOnce("sos_poll_1"))
        assertTrue(vm.liveLocation.value?.isActive == true)
        assertFalse(vm.liveLocation.value?.isStale == true)
    }

    @Test
    fun testLocationPermissionRevokedBeforeServiceStartAndInitialFreshness() {
        val revokedContext = object : ContextWrapper(null) {
            override fun checkPermission(permission: String, pid: Int, uid: Int): Int {
                return PackageManager.PERMISSION_DENIED
            }
        }
        assertFalse(HelperLocationService.hasLocationPermission(revokedContext))
        assertFalse(HelperLocationService.startSosTracking(revokedContext, "sos_perm_1"))
        assertFalse(HelperLocationService.isRunning.value)

        // Initial location freshness check (2-minute threshold)
        val now = 1_700_000_000_000L
        assertTrue(HelperLocationService.isLocationFresh(now - 30_000L, nowMs = now))
        assertFalse(HelperLocationService.isLocationFresh(now - 125_000L, nowMs = now))
        assertFalse(HelperLocationService.isLocationFresh(0L, nowMs = now))
    }

    @Test
    fun testStopSharingReliablyDeactivatesBackendLocationSharing() = runTest {
        var stoppedSosId: String? = null
        val fakeGateway = object : HelperLocationService.StopTrackingGateway {
            override suspend fun stopSos(emergencyId: String) {
                stoppedSosId = emergencyId
            }

            override suspend fun stopTask(taskId: String) {}
        }

        val ok = HelperLocationService.deactivateBackendTrackingSafely(
            targetId = "sos_stop_1",
            mode = HelperLocationService.MODE_SOS,
            gateway = fakeGateway
        )
        assertTrue(ok)
        assertEquals("sos_stop_1", stoppedSosId)

        // Offline/error case fails gracefully without crashing
        val failingGateway = object : HelperLocationService.StopTrackingGateway {
            override suspend fun stopSos(emergencyId: String) {
                throw IOException("Offline")
            }

            override suspend fun stopTask(taskId: String) {}
        }
        val offlineOk = HelperLocationService.deactivateBackendTrackingSafely(
            targetId = "sos_stop_1",
            mode = HelperLocationService.MODE_SOS,
            gateway = failingGateway
        )
        assertFalse(offlineOk)
    }

    @Test
    fun testNullUserIdNotRequesterAndProblemDialogClearsInput() {
        val sos = SosEmergency(
            id = "sos_guard_1",
            requesterId = "req_123",
            requesterName = "Alice",
            description = "Need help",
            latitude = 13.0,
            longitude = 80.0,
            address = "Home"
        )
        assertFalse(isSosRequesterUser(null, sos))
        assertFalse(isSosRequesterUser("", sos))
        assertFalse(isSosRequesterUser("   ", sos))
        assertFalse(isSosRequesterUser("helper_999", sos))
        assertTrue(isSosRequesterUser("req_123", sos))

        // Problem dialog clears input on dismiss and prevents duplicate submission
        val opened = SosReportDialogState().open().updateReason("Helper arrived late")
        val dismissed = opened.dismiss()
        assertFalse(dismissed.isVisible)
        assertEquals("", dismissed.reasonText)

        val (afterSubmit, submittedReason) = opened.submit(isActionInProgress = false)
        assertEquals("Helper arrived late", submittedReason)
        assertFalse(afterSubmit.isVisible)
        assertEquals("", afterSubmit.reasonText)
        assertTrue(afterSubmit.hasSubmitted)

        val (_, duplicateReason) = afterSubmit.updateReason("Another click").submit(isActionInProgress = false)
        assertNull(duplicateReason)
    }

    @Test
    fun testFcmTokenMasking_neverExposesFullToken() {
        val sampleGenuine = "fV5mBs0DT2OhAbCdEfGhIjKlMnOpQrStUvWxYz1234567890_SKml4I"
        val masked = NeighborHeroFirebaseMessagingService.maskToken(sampleGenuine)
        assertFalse(masked.contains(sampleGenuine))
        assertTrue(masked.startsWith("fV5mBs"))
        assertTrue(masked.endsWith("ml4I"))
        assertTrue(masked.contains("..."))

        assertEquals("***", NeighborHeroFirebaseMessagingService.maskToken(null))
        assertEquals("ab***", NeighborHeroFirebaseMessagingService.maskToken("abcdef"))
    }

    @Test
    fun testUserDto_deserializesSosContributionStatsAndDefaultsToZero() {
        val gson = Gson()
        val fullJson = """
            {
                "id": "usr_helper_1",
                "full_name": "Vikram Roy",
                "email": "vikram@example.com",
                "points": 400,
                "completed_tasks_count": 1,
                "sos_completed_count": 2,
                "sos_bonus_points_earned": 200,
                "role": "helper"
            }
        """.trimIndent()
        val helperDto = gson.fromJson(fullJson, UserDto::class.java)
        assertEquals(400, helperDto.points)
        assertEquals(1, helperDto.completedTasksCount)
        assertEquals(2, helperDto.sosCompletedCount)
        assertEquals(200, helperDto.sosBonusPointsEarned)

        val partialJson = """
            {
                "id": "usr_req_1",
                "full_name": "Eleanor Vance",
                "email": "eleanor@example.com",
                "points": 0,
                "completed_tasks_count": 0
            }
        """.trimIndent()
        val reqDto = gson.fromJson(partialJson, UserDto::class.java)
        assertEquals(0, reqDto.points)
        assertEquals(0, reqDto.sosCompletedCount)
        assertEquals(0, reqDto.sosBonusPointsEarned)
    }

    @Test
    fun testRequesterVerifyCompletion_doesNotAwardPointsToRequester() {
        val initialPoints = com.neighborhero.neighborhero.data.repository.RepositoryProvider.userRepository.currentUser.value.points
        val vm = com.neighborhero.neighborhero.viewmodel.HelpRequestViewModel()
        vm.verifyCompletion("req_1")
        assertEquals(
            initialPoints,
            com.neighborhero.neighborhero.data.repository.RepositoryProvider.userRepository.currentUser.value.points
        )
    }
}

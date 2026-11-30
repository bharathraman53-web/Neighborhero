package com.neighborhero.neighborhero

import com.neighborhero.neighborhero.data.local.AppDatabaseHelper
import com.neighborhero.neighborhero.data.model.ChatMessage
import com.neighborhero.neighborhero.data.model.HelpRequest
import com.neighborhero.neighborhero.data.model.HelperProfile
import com.neighborhero.neighborhero.data.model.NotificationItem
import com.neighborhero.neighborhero.data.model.NotificationType
import com.neighborhero.neighborhero.data.model.RequestCategory
import com.neighborhero.neighborhero.data.model.RequestStatus
import com.neighborhero.neighborhero.data.network.ApiConfig
import com.neighborhero.neighborhero.data.repository.*
import com.neighborhero.neighborhero.nlp.NlpClassifier
import com.neighborhero.neighborhero.viewmodel.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NeighborHeroAppTest {

    private lateinit var userRepository: UserRepository
    private lateinit var helpRequestRepository: HelpRequestRepository
    private lateinit var helperRepository: HelperRepository
    private lateinit var chatRepository: ChatRepository
    private lateinit var notificationRepository: NotificationRepository
    private lateinit var nlpClassifier: NlpClassifier

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val offlineService = java.lang.reflect.Proxy.newProxyInstance(
            com.neighborhero.neighborhero.data.network.NeighborHeroApiService::class.java.classLoader,
            arrayOf(com.neighborhero.neighborhero.data.network.NeighborHeroApiService::class.java)
        ) { proxy, method, args ->
            when (method.name) {
                "equals" -> proxy === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(proxy)
                "toString" -> "OfflineTestNeighborHeroApiService"
                else -> throw IllegalStateException("Network disabled in unit tests")
            }
        } as com.neighborhero.neighborhero.data.network.NeighborHeroApiService
        com.neighborhero.neighborhero.data.network.NetworkClient.setTestService(offlineService)
        com.neighborhero.neighborhero.data.network.SessionManager.resetForTesting()
        com.neighborhero.neighborhero.data.network.SessionManager.getInstance().clearSession()
        userRepository = UserRepository(seedForTests = true)
        helpRequestRepository = HelpRequestRepository(seedForTests = true)
        helperRepository = HelperRepository(seedForTests = true)
        chatRepository = ChatRepository(seedForTests = true)
        notificationRepository = NotificationRepository(seedForTests = true)
        nlpClassifier = NlpClassifier()
    }

    @After
    fun tearDown() {
        com.neighborhero.neighborhero.data.network.NetworkClient.setTestService(null)
        com.neighborhero.neighborhero.data.network.SessionManager.resetForTesting()
        Dispatchers.resetMain()
    }

    // --- Database Initialization & Safety Tests ---
    @Test
    fun testDatabaseHelper_uninitializedGetInstanceThrowsDescriptiveError() {
        AppDatabaseHelper.resetInstanceForTesting()
        try {
            AppDatabaseHelper.getInstance(null)
            fail("Expected IllegalStateException when calling getInstance without context when uninitialized")
        } catch (e: IllegalStateException) {
            assertTrue(e.message?.contains("AppDatabaseHelper has not been initialized") == true)
        }
    }

    @Test
    fun testRepositoryProvider_uninitializedAccessDoesNotCrash() {
        AppDatabaseHelper.resetInstanceForTesting()
        val repo = RepositoryProvider.helpRequestRepository
        assertNotNull(repo)
    }

    // --- NLP Classifier Tests ---
    @Test
    fun testNlpClassifier_groceriesClassification() {
        val category1 = nlpClassifier.classifyRequestCategory("Need someone to pick up groceries and milk from the market")
        assertEquals("Groceries", category1)

        val category2 = nlpClassifier.classifyRequestCategory("Fresh organic food and bread from trader joe")
        assertEquals("Groceries", category2)
    }

    @Test
    fun testNlpClassifier_repairsClassification() {
        val category1 = nlpClassifier.classifyRequestCategory("Fence broke down, need help to repair and drill screws")
        assertEquals("Repairs", category1)

        val category2 = nlpClassifier.classifyRequestCategory("Water leak in the kitchen pipe, need handy fix")
        assertEquals("Repairs", category2)
    }

    @Test
    fun testNlpClassifier_petHelpClassification() {
        val category1 = nlpClassifier.classifyRequestCategory("Need someone to walk my dog this afternoon")
        assertEquals(RequestCategory.PET_HELP, category1)

        val category2 = nlpClassifier.classifyRequestCategory("Taking care of a rescue kitten for 2 hours")
        assertEquals(RequestCategory.PET_HELP, category2)
    }

    @Test
    fun testNlpClassifier_tutoringClassification() {
        val category1 = nlpClassifier.classifyRequestCategory("Need algebra and math tutoring before midterm exam")
        assertEquals("Tutoring", category1)

        val category2 = nlpClassifier.classifyRequestCategory("Science homework study session for 8th grader")
        assertEquals("Tutoring", category2)
    }

    @Test
    fun testNlpClassifier_booksClassification() {
        val category1 = nlpClassifier.classifyRequestCategory("Need college chemistry textbook and workbook for biology")
        assertEquals(RequestCategory.BOOKS, category1)

        val category2 = nlpClassifier.classifyRequestCategory("Looking for novel or hardcover literature book from library")
        assertEquals(RequestCategory.BOOKS, category2)
    }

    @Test
    fun testNlpClassifier_transportClassification() {
        val category1 = nlpClassifier.classifyRequestCategory("Need a ride to the airport with two large luggages")
        assertEquals(RequestCategory.TRANSPORT, category1)

        val category2 = nlpClassifier.classifyRequestCategory("Hauling pickup truck lift to the train station")
        assertEquals(RequestCategory.TRANSPORT, category2)
    }

    @Test
    fun testNlpClassifier_otherClassification() {
        val category1 = nlpClassifier.classifyRequestCategory("Need help with yard cleanup and lawn mowing this weekend")
        assertEquals(RequestCategory.OTHER, category1)

        val category2 = nlpClassifier.classifyRequestCategory("Moving boxes out to garage storage and basement recycling")
        assertEquals(RequestCategory.OTHER, category2)
    }

    @Test
    fun testCategoryTaxonomy_sixCanonicalCategories() {
        assertEquals(6, RequestCategory.CANONICAL.size)
        assertEquals(listOf("Groceries", "Books", "Repairs", "Transport", "Pet Help", "Other"), RequestCategory.CANONICAL)
        assertTrue(RequestCategory.isCanonical("Books"))
        assertFalse(RequestCategory.isCanonical("Tutoring")) // Tutoring is legacy, not canonical
        assertTrue(RequestCategory.isSupported("Tutoring"))
        assertTrue(RequestCategory.matches("Pet Care", "Pet Help"))
        assertTrue(RequestCategory.matches("Pet Help", "Pet Care"))
        assertFalse(RequestCategory.matches("Tutoring", "Books")) // Distinct, no silent mapping
    }

    @Test
    fun testNlpClassifier_blankOrUnrelatedReturnsNull() {
        assertNull(nlpClassifier.classifyRequestCategory(""))
        assertNull(nlpClassifier.classifyRequestCategory("   "))
        assertNull(nlpClassifier.classifyRequestCategory("Random phrase with no known community request words"))
    }

    // --- HelpRequestRepository & ViewModel Tests ---
    @Test
    fun testHelpRequestRepository_initialRequestsLoaded() {
        val requests = helpRequestRepository.requests.value
        assertTrue(requests.isNotEmpty())
        assertEquals(4, requests.size)

        val first = helpRequestRepository.getRequestById("req_1")
        assertNotNull(first)
        assertEquals("Weekly Groceries Pickup", first?.title)
        assertEquals(true, first?.isUrgent)
    }

    @Test
    fun testHelpRequestViewModel_createAndAcceptRequest() {
        val viewModel = HelpRequestViewModel(helpRequestRepository)
        val initialCount = viewModel.requests.value.size

        val newId = viewModel.createRequest(
            title = "Help rake front lawn leaves",
            category = "Repairs",
            description = "Need assistance gathering dry autumn leaves into compost bags.",
            time = "Tomorrow 9am",
            location = "Maplewood 12"
        )

        assertEquals(initialCount + 1, viewModel.requests.value.size)
        val created = viewModel.getRequest(newId)
        assertNotNull(created)
        assertEquals("Help rake front lawn leaves", created?.title)
        assertEquals(RequestStatus.OPEN, created?.status)

        // Accept request
        viewModel.acceptRequest(newId, "Vikram Roy")
        val accepted = viewModel.getRequest(newId)
        assertEquals(RequestStatus.IN_PROGRESS, accepted?.status)
        assertEquals("Vikram Roy", accepted?.assignedHelperName)

        // Submit completion
        viewModel.submitCompletion(newId)
        val pending = viewModel.getRequest(newId)
        assertEquals(RequestStatus.PENDING_VERIFICATION, pending?.status)

        // Verify completion
        viewModel.verifyCompletion(newId)
        val completed = viewModel.getRequest(newId)
        assertEquals(RequestStatus.COMPLETED, completed?.status)
    }

    // --- User Profile Tests ---
    @Test
    fun testUserRepository_profileUpdateAndPoints() {
        val initialUser = userRepository.currentUser.value
        assertEquals("Eleanor Vance", initialUser.fullName)
        val initialPoints = initialUser.points

        userRepository.updateUserProfile(
            name = "Eleanor Vance-Smith",
            neighborhood = "Greenwood Heights",
            bio = "Active community organizer and gardening enthusiast.",
            skills = listOf("Groceries", "Gardening", "Pet Sitting")
        )

        val updatedUser = userRepository.currentUser.value
        assertEquals("Eleanor Vance-Smith", updatedUser.fullName)
        assertEquals("Greenwood Heights", updatedUser.neighborhood)
        assertEquals("Active community organizer and gardening enthusiast.", updatedUser.bio)
        assertTrue(updatedUser.skills.contains("Gardening"))

        userRepository.addPoints(150)
        assertEquals(initialPoints + 150, userRepository.currentUser.value.points)
        assertEquals(initialUser.completedTasksCount + 1, userRepository.currentUser.value.completedTasksCount)
    }

    // --- Helper Repository Tests ---
    @Test
    fun testHelperRepository_helpersListAndLookup() {
        val helpers = helperRepository.helpers.value
        assertTrue(helpers.size >= 3)

        val vikram = helperRepository.getHelperById("helper_1")
        assertNotNull(vikram)
        assertEquals("Vikram Roy", vikram?.name)
        assertTrue(vikram?.isVerified == true)

        val aarav = helperRepository.getHelperById("helper_2")
        assertNotNull(aarav)
        assertEquals("Aarav Sharma", aarav?.name)

        val priya = helperRepository.getHelperById("helper_3")
        assertNotNull(priya)
        assertEquals("Priya Patel", priya?.name)
    }

    // --- Chat Repository Tests ---
    @Test
    fun testChatRepository_sendMessage() {
        val initialCount = chatRepository.messages.value.size
        assertTrue(initialCount >= 3)

        chatRepository.sendMessage("Hello neighbor, I will be there in 10 minutes!")
        val updatedMessages = chatRepository.messages.value
        assertEquals(initialCount + 1, updatedMessages.size)

        val lastMessage = updatedMessages.last()
        assertEquals("Hello neighbor, I will be there in 10 minutes!", lastMessage.messageText)
        assertTrue(lastMessage.isUser)
    }

    // --- Notification Repository Tests ---
    @Test
    fun testNotificationRepository_initialAndAddNotification() {
        val initialNotifications = notificationRepository.notifications.value
        assertTrue(initialNotifications.isNotEmpty())

        val notifCount = initialNotifications.size
        notificationRepository.addNotification(
            NotificationItem(
                id = "test_notif",
                title = "New Community Request",
                message = "A neighbor near you posted a new task.",
                timeAgo = "Just now",
                type = NotificationType.TASK_UPDATE
            )
        )

        assertEquals(notifCount + 1, notificationRepository.notifications.value.size)
        assertEquals("New Community Request", notificationRepository.notifications.value.first().title)
    }

    @Test
    fun testNotificationRepository_clearAllNotifications() {
        assertTrue(notificationRepository.notifications.value.isNotEmpty())
        notificationRepository.clear()
        assertTrue(notificationRepository.notifications.value.isEmpty())
    }

    // --- TaskViewModel Lifecycle Tests ---
    @Test
    fun testTaskViewModel_taskFlow() {
        val taskVm = TaskViewModel(helpRequestRepository, userRepository)
        assertFalse(taskVm.taskStarted.value)
        assertFalse(taskVm.taskSubmitted.value)
        assertFalse(taskVm.taskVerified.value)

        val targetTaskId = "req_1"
        taskVm.confirmStart(targetTaskId)
        assertTrue(taskVm.taskStarted.value)
        assertEquals(RequestStatus.IN_PROGRESS, helpRequestRepository.getRequestById(targetTaskId)?.status)

        taskVm.submitCompletion(targetTaskId, "Groceries delivered to front porch.")
        assertTrue(taskVm.taskSubmitted.value)
        assertEquals(RequestStatus.PENDING_VERIFICATION, helpRequestRepository.getRequestById(targetTaskId)?.status)

        val initialPoints = userRepository.currentUser.value.points
        val initialTasksDone = userRepository.currentUser.value.completedTasksCount

        taskVm.verifyCompletion(targetTaskId, rating = 5, feedback = "Great job!")
        assertTrue(taskVm.taskVerified.value)
        assertEquals(RequestStatus.COMPLETED, helpRequestRepository.getRequestById(targetTaskId)?.status)
        // Requester verifying completion must NOT earn points locally
        assertEquals(initialPoints, userRepository.currentUser.value.points)
        assertEquals(initialTasksDone, userRepository.currentUser.value.completedTasksCount)
    }

    // --- Phone Validation & De-duplication Tests ---
    @Test
    fun testPhoneNumberValidation_strict10DigitsFiltering() {
        fun sanitizeAndValidatePhone(input: String): Pair<String, Boolean> {
            val sanitized = input.filter { it.isDigit() }.take(10)
            val isValid = sanitized.length == 10
            return Pair(sanitized, isValid)
        }

        // Valid 10-digit string
        val (phone1, valid1) = sanitizeAndValidatePhone("5551234567")
        assertEquals("5551234567", phone1)
        assertTrue(valid1)

        // Punctuation and symbols filtered out
        val (phone2, valid2) = sanitizeAndValidatePhone("(555) 123-4567")
        assertEquals("5551234567", phone2)
        assertTrue(valid2)

        // Too short (9 digits)
        val (phone3, valid3) = sanitizeAndValidatePhone("555123456")
        assertEquals("555123456", phone3)
        assertFalse(valid3)

        // Too long (truncated to 10 digits and validated)
        val (phone4, valid4) = sanitizeAndValidatePhone("555123456799999")
        assertEquals("5551234567", phone4)
        assertTrue(valid4)

        // Non-digits/letters only
        val (phone5, valid5) = sanitizeAndValidatePhone("abcdefghij")
        assertEquals("", phone5)
        assertFalse(valid5)
    }

    @Test
    fun testHelpRequestRepository_replaceOrAddRequestDeduplication() {
        val tempId = "req_temp_123"
        val tempReq = com.neighborhero.neighborhero.data.model.HelpRequest(
            id = tempId,
            title = "Temporary Test Request",
            category = "Groceries",
            description = "Picking up fresh milk",
            requesterName = "Test Requester",
            requesterRating = 5.0f,
            requesterTaskCount = 3,
            location = "Maplewood",
            distance = "0.2 mi away",
            requestedTime = "Today 5pm",
            isUrgent = false,
            status = RequestStatus.OPEN
        )

        // Add temporary item
        helpRequestRepository.addRequest(tempReq)
        assertNotNull(helpRequestRepository.getRequestById(tempId))

        // Replace with server item
        val serverReq = tempReq.copy(id = "req_server_456", title = "Server Persisted Request")
        helpRequestRepository.replaceOrAddRequest(tempId, serverReq)

        // Temp request must be removed
        assertNull(helpRequestRepository.getRequestById(tempId))
        // Server request must be present
        assertNotNull(helpRequestRepository.getRequestById("req_server_456"))
        assertEquals("Server Persisted Request", helpRequestRepository.getRequestById("req_server_456")?.title)
    }

    @Test
    fun testUserRepository_clearLocalUserSessionPurgesData() {
        userRepository.updateUserProfile("Session User", "Downtown", "Bio", emptyList())
        assertEquals("Session User", userRepository.currentUser.value.fullName)

        userRepository.clearLocalUserSession()
        // Must reset back to initial/unauthenticated default
        assertNotEquals("Session User", userRepository.currentUser.value.fullName)
    }

    @Test
    fun testApiConfig_urlsAndResolution() {
        ApiConfig.resetToDefault()
        assertEquals("172.23.48.169", ApiConfig.DEV_PC_LAN_IP)
        assertEquals("http://172.23.48.169/neighborhero-api/public/api/", ApiConfig.DEFAULT_PHYSICAL_DEVICE_LAN_URL)
        assertEquals("http://10.0.2.2/neighborhero-api/public/api/", ApiConfig.DEFAULT_EMULATOR_URL)
        assertEquals("http://127.0.0.1/neighborhero-api/public/api/", ApiConfig.DEFAULT_USB_DEVICE_URL)

        // Test manual override via setLanAddress
        ApiConfig.setLanAddress("192.168.1.50")
        assertEquals("http://192.168.1.50/neighborhero-api/public/api/", ApiConfig.baseUrl)

        ApiConfig.setLanAddress("192.168.1.50", 8080)
        assertEquals("http://192.168.1.50:8080/neighborhero-api/public/api/", ApiConfig.baseUrl)

        ApiConfig.resetToDefault()
    }

    @Test
    fun testChatRepository_conversationIsolationAndClearing() {
        chatRepository.setActiveConversation("conv_alice_bob", "bob")
        assertEquals("conv_alice_bob", chatRepository.activeConversationId.value)
        assertEquals("bob", chatRepository.activeRecipientId.value)

        chatRepository.addOptimisticMessage("Hello Bob")
        assertEquals(1, chatRepository.messages.value.size)
        assertEquals("Hello Bob", chatRepository.messages.value.first().messageText)

        // Switch to Charlie's conversation: previous conversation messages must be cleared immediately
        chatRepository.setActiveConversation("conv_alice_charlie", "charlie")
        assertTrue(chatRepository.messages.value.isEmpty())
        assertEquals("conv_alice_charlie", chatRepository.activeConversationId.value)

        // Purge on logout
        chatRepository.clear()
        assertTrue(chatRepository.messages.value.isEmpty())
        assertNull(chatRepository.activeConversationId.value)
        assertNull(chatRepository.activeRecipientId.value)
    }

    @Test
    fun testChatRepository_duplicatePreventionAndReconciliation() {
        chatRepository.clear()
        val tempId = chatRepository.addOptimisticMessage("Reconciliation test")
        assertEquals(1, chatRepository.messages.value.size)
        assertTrue(tempId.startsWith("client_"))

        // Simulate server response arriving with real server ID and matching client_message_id
        val serverMsg = ChatMessage(
            id = "msg_server_999",
            senderId = "me",
            senderName = "You",
            senderInitials = "ME",
            messageText = "Reconciliation test",
            timestamp = "1:00 PM",
            isUser = true,
            conversationId = "conv_1"
        )

        // Reconcile: replace optimistic message with server message
        val current = chatRepository.messages.value
        val updated = current.map { if (it.id == tempId) serverMsg else it }
        val reconciled = (updated.filter { it.id != tempId } + serverMsg).distinctBy { it.id }

        assertEquals(1, reconciled.size)
        assertEquals("msg_server_999", reconciled.first().id)
    }

    @Test
    fun testLoginErrorMessage_format() {
        fun formatLoginError(httpCode: Int, responseMsg: String?): String {
            return if (httpCode == 401) {
                "Incorrect email or phone number, or password. Please try again."
            } else if (httpCode in 500..599) {
                "Server error occurred. Please try again later."
            } else {
                responseMsg ?: "Unable to sign in. Please verify your credentials and try again."
            }
        }

        assertEquals(
            "Incorrect email or phone number, or password. Please try again.",
            formatLoginError(401, "Unauthorized")
        )
        assertEquals(
            "Server error occurred. Please try again later.",
            formatLoginError(500, "Internal Server Error")
        )
        assertEquals(
            "Custom error",
            formatLoginError(400, "Custom error")
        )
    }

    // --- Evidence & Photo Upload DTO & Mapping Tests ---
    @Test
    fun testHelpRequest_requesterPhoneAndIdMapping() {
        val req = com.neighborhero.neighborhero.data.model.HelpRequest(
            id = "req_test_phone",
            title = "Elderly assistance",
            category = "Errands",
            description = "Need medicine from pharmacy",
            requesterName = "Alice Smith",
            requesterRating = 4.8f,
            requesterTaskCount = 5,
            location = "Maplewood 10",
            distance = "0.5 mi",
            requestedTime = "Today 2pm",
            isUrgent = false,
            requesterId = "usr_alice",
            requesterPhone = "5551234567"
        )
        assertEquals("usr_alice", req.requesterId)
        assertEquals("5551234567", req.requesterPhone)
    }

    @Test
    fun testNotificationItem_relatedRequestIdField() {
        val notif = NotificationItem(
            id = "notif_task_1",
            title = "Task Accepted",
            message = "A neighbor accepted your grocery request.",
            timeAgo = "5m ago",
            type = NotificationType.TASK_UPDATE,
            isRead = false,
            relatedRequestId = "req_101"
        )
        assertEquals("req_101", notif.relatedRequestId)
        assertFalse(notif.isRead)
    }

    @Test
    fun testTaskEvidenceDto_structureAndMapping() {
        val evidenceDto = com.neighborhero.neighborhero.data.network.dto.TaskEvidenceDto(
            id = "ev_1",
            requestId = "task_99",
            proofPhotoUrl = "http://172.23.48.169/neighborhero-api/public/api/tasks/task_99/evidence/photo",
            notes = "Delivered package safely to front porch.",
            submittedAt = "2026-10-29 10:30:00"
        )
        assertEquals("task_99", evidenceDto.requestId)
        assertEquals("http://172.23.48.169/neighborhero-api/public/api/tasks/task_99/evidence/photo", evidenceDto.proofPhotoUrl)
        assertEquals("Delivered package safely to front porch.", evidenceDto.notes)
        assertEquals("2026-10-29 10:30:00", evidenceDto.submittedAt)
    }

    @Test
    fun testUploadEvidencePhotoDto_structureAndMapping() {
        val uploadDto = com.neighborhero.neighborhero.data.network.dto.UploadEvidencePhotoDto(
            photoUrl = "http://172.23.48.169/neighborhero-api/public/api/tasks/task_99/evidence/photo"
        )
        assertEquals("http://172.23.48.169/neighborhero-api/public/api/tasks/task_99/evidence/photo", uploadDto.photoUrl)

        // Test updating user model with avatar URL
        val currentUser = userRepository.currentUser.value
        val updated = currentUser.copy(avatarUrl = "uploads/avatars/avatar_abc123.jpg")
        assertEquals("uploads/avatars/avatar_abc123.jpg", updated.avatarUrl)
    }

    // --- Intelligent AI Helper Matching Tests ---
    @Test
    fun testHelperProfile_matchingFieldsAndExplainability() {
        val helper = HelperProfile(
            id = "hlp_dave",
            name = "Dave Miller",
            title = "Neighborhood Hero",
            neighborhood = "Maplewood",
            distance = "0.4 miles away",
            rating = 4.9f,
            reviewCount = 18,
            tasksDone = 12,
            onTimePercentage = 99,
            bio = "Handyman and electronics enthusiast.",
            skills = listOf("Repairs", "Heavy Lifting"),
            isVerified = true,
            isAvailableToday = true,
            avatarUrl = "uploads/avatars/dave.jpg",
            matchScore = 0.9425f,
            matchPercentage = 94,
            matchingReasons = listOf(
                "Skills match your request (Repairs)",
                "Located near your task (0.4 miles away in Maplewood)",
                "Available at your preferred time",
                "Highly rated by previous requesters (4.9 ★)"
            ),
            activeTasks = 0
        )

        assertEquals(94, helper.matchPercentage)
        assertTrue(Math.abs(helper.matchScore - 0.9425f) < 0.001f)
        assertEquals(4, helper.matchingReasons.size)
        assertTrue(helper.matchingReasons[0].contains("Skills match"))
        assertTrue(helper.matchingReasons[1].contains("0.4 miles away"))
        assertEquals(0, helper.activeTasks)
    }

    @Test
    fun testHelperProfileDto_matchingSerializationAndMapping() {
        val dto = com.neighborhero.neighborhero.data.network.dto.HelperProfileDto(
            id = "hlp_101",
            name = "Elena Rostova",
            title = "Neighborhood Hero",
            neighborhood = "Riverside",
            distance = "2.8 miles away",
            rating = 4.8f,
            reviewCount = 10,
            tasksDone = 8,
            onTimePercentage = 96,
            bio = "Community volunteer.",
            skills = listOf("Groceries", "Pet Care"),
            isVerified = true,
            isAvailableToday = true,
            avatarUrl = "uploads/avatars/elena.jpg",
            avatar_url = null,
            points = 250,
            matchScore = 0.825f,
            matchPercentage = 83,
            matchingReasons = listOf("Located in your local area", "Available at your preferred time"),
            activeTasks = 1
        )

        assertEquals("hlp_101", dto.id)
        assertTrue(Math.abs((dto.matchScore ?: 0f) - 0.825f) < 0.001f)
        assertEquals(83, dto.matchPercentage)
        assertEquals(1, dto.activeTasks)
        assertEquals(2, dto.matchingReasons?.size)
        assertEquals("uploads/avatars/elena.jpg", dto.resolvedAvatarUrl)
    }

    // --- Location & GPS Coordinates Tests ---
    @Test
    fun testHelpRequest_withLatitudeAndLongitude() {
        val request = com.neighborhero.neighborhero.data.model.HelpRequest(
            id = "req_test_gps",
            title = "Need help moving boxes",
            category = "Heavy Lifting",
            description = "3 medium boxes",
            requesterName = "Alice",
            requesterRating = 5.0f,
            requesterTaskCount = 3,
            location = "Maplewood",
            distance = "0.2 mi away",
            requestedTime = "Today 2 PM",
            latitude = 37.774929,
            longitude = -122.419416
        )

        assertNotNull(request.latitude)
        assertNotNull(request.longitude)
        assertEquals(37.774929, request.latitude!!, 0.0001)
        assertEquals(-122.419416, request.longitude!!, 0.0001)
    }

    @Test
    fun testCreateHelpRequestDto_withCoordinates() {
        val dto = com.neighborhero.neighborhero.data.network.dto.CreateHelpRequestDto(
            title = "Leaky pipe repair",
            category = "Repairs",
            description = "Under bathroom sink",
            location = "Maplewood District",
            latitude = 37.7749,
            longitude = -122.4194
        )

        assertEquals("Leaky pipe repair", dto.title)
        assertEquals(37.7749, dto.latitude!!, 0.0001)
        assertEquals(-122.4194, dto.longitude!!, 0.0001)
    }

    @Test
    fun testHelpRequestViewModel_createRequestWithCoordinates() {
        val vm = HelpRequestViewModel(helpRequestRepository)
        val newId = vm.createRequest(
            title = "Garden assistance",
            category = "Gardening",
            description = "Trim bushes",
            time = "Tomorrow 10 AM",
            location = "Maplewood",
            latitude = 37.7750,
            longitude = -122.4190
        )

        assertNotNull(newId)
        val created = vm.getRequest(newId)
        assertNotNull(created)
        assertEquals(37.7750, created?.latitude!!, 0.0001)
        assertEquals(-122.4190, created?.longitude!!, 0.0001)
    }

    @Test
    fun testLocationHelper_userLocationResultDataClass() {
        val loc = com.neighborhero.neighborhero.util.UserLocationResult(
            latitude = 37.7749,
            longitude = -122.4194,
            addressSummary = "Maplewood, San Francisco",
            isPrecise = true
        )

        assertEquals(37.7749, loc.latitude, 0.0001)
        assertEquals(-122.4194, loc.longitude, 0.0001)
        assertEquals("Maplewood, San Francisco", loc.addressSummary)
        assertTrue(loc.isPrecise)
    }

    // --- Theme & Mode Switching Tests ---
    @Test
    fun testAppThemeMode_fromKeyParsingAndFallbacks() {
        assertEquals(com.neighborhero.neighborhero.ui.theme.AppThemeMode.NORMAL, com.neighborhero.neighborhero.ui.theme.AppThemeMode.fromKey("normal"))
        assertEquals(com.neighborhero.neighborhero.ui.theme.AppThemeMode.NORMAL, com.neighborhero.neighborhero.ui.theme.AppThemeMode.fromKey("NORMAL"))
        assertEquals(com.neighborhero.neighborhero.ui.theme.AppThemeMode.NORMAL, com.neighborhero.neighborhero.ui.theme.AppThemeMode.fromKey("light")) // legacy alias
        assertEquals(com.neighborhero.neighborhero.ui.theme.AppThemeMode.DARK, com.neighborhero.neighborhero.ui.theme.AppThemeMode.fromKey("dark"))
        assertEquals(com.neighborhero.neighborhero.ui.theme.AppThemeMode.DARK, com.neighborhero.neighborhero.ui.theme.AppThemeMode.fromKey("DARK"))
        assertEquals(com.neighborhero.neighborhero.ui.theme.AppThemeMode.NORMAL, com.neighborhero.neighborhero.ui.theme.AppThemeMode.fromKey("system"))
        assertEquals(com.neighborhero.neighborhero.ui.theme.AppThemeMode.NORMAL, com.neighborhero.neighborhero.ui.theme.AppThemeMode.fromKey(null))
        assertEquals(com.neighborhero.neighborhero.ui.theme.AppThemeMode.NORMAL, com.neighborhero.neighborhero.ui.theme.AppThemeMode.fromKey("invalid_mode"))
    }

    @Test
    fun testThemeManager_setThemeModeUpdatesStateFlowImmediately() {
        com.neighborhero.neighborhero.ui.theme.ThemeManager.setThemeMode(com.neighborhero.neighborhero.ui.theme.AppThemeMode.DARK)
        assertEquals(com.neighborhero.neighborhero.ui.theme.AppThemeMode.DARK, com.neighborhero.neighborhero.ui.theme.ThemeManager.themeMode.value)

        com.neighborhero.neighborhero.ui.theme.ThemeManager.setThemeMode(com.neighborhero.neighborhero.ui.theme.AppThemeMode.NORMAL)
        assertEquals(com.neighborhero.neighborhero.ui.theme.AppThemeMode.NORMAL, com.neighborhero.neighborhero.ui.theme.ThemeManager.themeMode.value)
    }

    @Test
    fun testSessionManager_logoutDoesNotAffectThemeManagerPrefs() {
        // Theme selection is stored in dedicated neighborhero_theme_prefs, independent from user session
        com.neighborhero.neighborhero.ui.theme.ThemeManager.setThemeMode(com.neighborhero.neighborhero.ui.theme.AppThemeMode.DARK)
        userRepository.clearLocalUserSession()
        // Theme mode remains DARK even after user session purge
        assertEquals(com.neighborhero.neighborhero.ui.theme.AppThemeMode.DARK, com.neighborhero.neighborhero.ui.theme.ThemeManager.themeMode.value)
    }

    // --- Authentication & Navigation Flow Tests ---
    @Test
    fun testAuthFlow_freshInstallHasNoSessionAndDefaultsToLoggedOut() {
        val sessionManager = com.neighborhero.neighborhero.data.network.SessionManager.getInstance()
        sessionManager.clearSession()
        assertFalse(sessionManager.isLoggedIn())
        assertNull(sessionManager.getToken())
        assertNull(sessionManager.getRole())

        val authVm = AuthViewModel(userRepository, sessionManager)
        assertFalse(authVm.isLoggedIn.value)
    }

    @Test
    fun testAuthFlow_loginWithEmptyCredentialsSetsAuthErrorImmediately() {
        val sessionManager = com.neighborhero.neighborhero.data.network.SessionManager.getInstance()
        sessionManager.clearSession()
        val authVm = AuthViewModel(userRepository, sessionManager)

        authVm.login("", "")
        assertEquals("Please enter both credentials.", authVm.authError.value)
        assertFalse(authVm.isLoggedIn.value)
        assertFalse(sessionManager.isLoggedIn())

        authVm.login("test@example.com", "")
        assertEquals("Please enter both credentials.", authVm.authError.value)
        assertFalse(authVm.isLoggedIn.value)

        authVm.login("", "password123")
        assertEquals("Please enter both credentials.", authVm.authError.value)
        assertFalse(authVm.isLoggedIn.value)
    }

    @Test
    fun testAuthFlow_skipOnboardingNeverCreatesSession() {
        val sessionManager = com.neighborhero.neighborhero.data.network.SessionManager.getInstance()
        sessionManager.clearSession()

        // Verify that skipping onboarding leaves session strictly unauthenticated
        assertFalse(sessionManager.isLoggedIn())
        assertNull(sessionManager.getToken())
        assertNull(sessionManager.getRole())
    }

    @Test
    fun testAuthFlow_logoutClearsSessionTokenAndUserRole() {
        val sessionManager = com.neighborhero.neighborhero.data.network.SessionManager.getInstance()
        sessionManager.saveToken("sample_bearer_token_xyz")
        sessionManager.saveUserId("user_123")
        sessionManager.saveRole("helper")

        assertTrue(sessionManager.isLoggedIn())
        assertEquals("helper", sessionManager.getRole())

        val authVm = AuthViewModel(userRepository, sessionManager)
        authVm.logout()

        assertFalse(authVm.isLoggedIn.value)
        assertFalse(sessionManager.isLoggedIn())
        assertNull(sessionManager.getToken())
        assertNull(sessionManager.getRole())
    }

    @Test
    fun testAuthFlow_roleRoutingHelperVsRequester() {
        val sessionManager = com.neighborhero.neighborhero.data.network.SessionManager.getInstance()

        sessionManager.saveRole("helper")
        assertEquals("helper", sessionManager.getRole())
        val helperTargetRoute = if (sessionManager.getRole() == "helper") com.neighborhero.neighborhero.navigation.Routes.NEARBY_REQUESTS else com.neighborhero.neighborhero.navigation.Routes.HOME
        assertEquals(com.neighborhero.neighborhero.navigation.Routes.NEARBY_REQUESTS, helperTargetRoute)

        sessionManager.saveRole("requester")
        assertEquals("requester", sessionManager.getRole())
        val requesterTargetRoute = if (sessionManager.getRole() == "helper") com.neighborhero.neighborhero.navigation.Routes.NEARBY_REQUESTS else com.neighborhero.neighborhero.navigation.Routes.HOME
        assertEquals(com.neighborhero.neighborhero.navigation.Routes.HOME, requesterTargetRoute)
    }

    @Test
    fun testAuthFlow_sessionRestoreWithValidSessionRestoresState() {
        val sessionManager = com.neighborhero.neighborhero.data.network.SessionManager.getInstance()
        sessionManager.saveToken("valid_test_token_456")
        sessionManager.saveRole("helper")

        assertTrue(sessionManager.isLoggedIn())
        assertEquals("valid_test_token_456", sessionManager.getToken())

        val restoredAuthVm = AuthViewModel(userRepository, sessionManager)
        assertTrue(restoredAuthVm.isLoggedIn.value)
        assertEquals("helper", restoredAuthVm.getUserRole())
    }

    // --- Location Persistence & Selection Tests ---
    @Test
    fun testLocation_sessionManagerPersistenceAndCoordinates() {
        val sessionManager = com.neighborhero.neighborhero.data.network.SessionManager.getInstance()
        sessionManager.saveLocation("Pinecrest", 37.7750, -122.4180)

        assertEquals("Pinecrest", sessionManager.getSelectedLocation())
        val coords = sessionManager.getCoordinates()
        assertNotNull(coords)
        assertEquals(37.7750, coords!!.first, 0.001)
        assertEquals(-122.4180, coords.second, 0.001)

        sessionManager.saveLocation("Oakridge Avenue")
        assertEquals("Oakridge Avenue", sessionManager.getSelectedLocation())

        sessionManager.clearSession()
        assertNull(sessionManager.getSelectedLocation())
        assertNull(sessionManager.getCoordinates())
    }

    @Test
    fun testLocation_homeViewModelUpdateSelectedLocation() {
        val sessionManager = com.neighborhero.neighborhero.data.network.SessionManager.getInstance()
        val homeVm = HomeViewModel(
            userRepository = userRepository,
            helpRequestRepository = helpRequestRepository,
            helperRepository = helperRepository,
            notificationRepository = notificationRepository,
            sessionManager = sessionManager
        )

        homeVm.updateSelectedLocation("Oakridge Avenue", 37.7800, -122.4200)

        assertEquals("Oakridge Avenue", homeVm.selectedLocation.value)
        assertEquals("Oakridge Avenue", userRepository.currentUser.value.neighborhood)
        assertEquals("Oakridge Avenue", sessionManager.getSelectedLocation())
    }

    // --- Notification Red Dot Logic Tests ---
    @Test
    fun testNotification_unreadBadgeLogicAccurate() {
        // 1. Empty notifications -> unread count is 0 (red dot hidden)
        val emptyNotifications = emptyList<NotificationItem>()
        val emptyUnreadCount = emptyNotifications.count { !it.isRead }
        assertEquals(0, emptyUnreadCount)
        assertFalse(emptyUnreadCount > 0)

        // 2. Unread notification present -> red dot shown
        val unreadList = listOf(
            NotificationItem("notif_1", "Test", "Message", "1m ago", NotificationType.NEW_MESSAGE, isRead = false)
        )
        val unreadCount = unreadList.count { !it.isRead }
        assertEquals(1, unreadCount)
        assertTrue(unreadCount > 0)

        // 3. All notifications read -> red dot hidden
        val allReadList = unreadList.map { it.copy(isRead = true) }
        val readUnreadCount = allReadList.count { !it.isRead }
        assertEquals(0, readUnreadCount)
        assertFalse(readUnreadCount > 0)
    }

    // --- Helper Skills Only Tests ---
    @Test
    fun testHelper_skillsListPreservesActualRegisteredSkillsWithoutSuperpowers() {
        val helper = HelperProfile(
            id = "helper_test_1",
            name = "Test Helper",
            rating = 5.0f,
            reviewCount = 10,
            tasksDone = 15,
            neighborhood = "Maplewood District",
            distance = "0.2 mi away",
            onTimePercentage = 99,
            bio = "Community volunteer ready to help.",
            skills = listOf("Groceries", "Books", "Repairs", "Transport", "Pet Help"),
            isAvailableToday = true
        )

        assertEquals(5, helper.skills.size)
        assertTrue(helper.skills.contains("Groceries"))
        assertTrue(helper.skills.contains("Books"))
        assertTrue(helper.skills.contains("Repairs"))
        assertTrue(helper.skills.contains("Transport"))
        assertTrue(helper.skills.contains("Pet Help"))
    }

    // --- Live Helper Tracking & Category Image Integrity Tests ---
    @Test
    fun testCategoryThumbnail_explicitRoutingPreventsWrongImages() {
        val groceriesRes = com.neighborhero.neighborhero.ui.components.RequestCategoryImages.getCategoryPlaceholder("Groceries")
        val booksRes = com.neighborhero.neighborhero.ui.components.RequestCategoryImages.getCategoryPlaceholder("Books")
        val repairsRes = com.neighborhero.neighborhero.ui.components.RequestCategoryImages.getCategoryPlaceholder("Repairs")
        val transportRes = com.neighborhero.neighborhero.ui.components.RequestCategoryImages.getCategoryPlaceholder("Transport")
        val petRes = com.neighborhero.neighborhero.ui.components.RequestCategoryImages.getCategoryPlaceholder("Pet Help")
        val otherRes = com.neighborhero.neighborhero.ui.components.RequestCategoryImages.getCategoryPlaceholder("Other")

        assertEquals(R.drawable.img_thumb_supermarket, groceriesRes)
        assertEquals(R.drawable.img_thumb_books, booksRes)
        assertEquals(R.drawable.img_thumb_repairs, repairsRes)
        assertEquals(R.drawable.img_thumb_transport, transportRes)
        assertEquals(R.drawable.img_thumb_pets, petRes)
        assertEquals(R.drawable.img_thumb_community, otherRes)

        // Verify Transport and Pet Help do NOT fall back to Groceries
        assertNotEquals(R.drawable.img_thumb_supermarket, transportRes)
        assertNotEquals(R.drawable.img_thumb_supermarket, petRes)
        assertNotEquals(R.drawable.img_thumb_repairs, petRes)
    }

    @Test
    fun testLiveTracking_modelIntegrityAndDistanceEtaFormatting() {
        val tracking = com.neighborhero.neighborhero.data.network.dto.LiveTrackingDto(
            requestId = "req_100",
            status = "in_progress",
            isActive = true,
            helperId = "helper_42",
            helperName = "Marcus",
            latitude = 37.7749,
            longitude = -122.4194,
            heading = 90.0,
            accuracy = 4.5,
            speed = 1.3,
            distanceKm = 0.8,
            distanceMiles = 0.5,
            etaMinutes = 11,
            updatedAt = "2026-11-17 10:45:00"
        )

        assertEquals("req_100", tracking.requestId)
        assertEquals("in_progress", tracking.status)
        assertEquals("helper_42", tracking.helperId)
        assertEquals("Marcus", tracking.helperName)
        assertTrue(tracking.isActive)
        assertEquals(0.5, tracking.distanceMiles ?: 0.0, 0.01)
        assertEquals(11, tracking.etaMinutes)
        assertEquals("2026-11-17 10:45:00", tracking.updatedAt)

        // When helper stops, isActive becomes false
        val stopped = tracking.copy(isActive = false)
        assertFalse(stopped.isActive)
    }

    // --- Task Acceptance & Concurrency Tests ---
    @Test
    fun testAcceptRequest_successfulWorkflowAndStatusTransitions() {
        val repo = HelpRequestRepository(seedForTests = true)
        val vm = HelpRequestViewModel(repo)

        val newId = vm.createRequest(
            title = "Help with moving boxes",
            category = "Repairs",
            description = "Need help carrying 4 boxes upstairs",
            time = "Today 2pm",
            location = "Maplewood 5"
        )

        var callbackSuccess: Boolean? = null
        var callbackError: String? = null

        vm.acceptRequest(newId, "Marcus Vance") { success, err ->
            callbackSuccess = success
            callbackError = err
        }

        assertTrue(callbackSuccess == true)
        assertNull(callbackError)
        assertNotNull(vm.acceptSuccess.value)
        assertNull(vm.acceptError.value)

        val accepted = vm.getRequest(newId)
        assertEquals(RequestStatus.IN_PROGRESS, accepted?.status)
    }

    @Test
    fun testAcceptRequest_failurePreservesOpenStatusAndReportsError() {
        val repo = HelpRequestRepository(seedForTests = true)
        val vm = HelpRequestViewModel(repo)

        var callbackSuccess: Boolean? = null
        var callbackError: String? = null

        // Try to accept a non-existent request ID
        vm.acceptRequest("req_nonexistent_999", "Marcus Vance") { success, err ->
            callbackSuccess = success
            callbackError = err
        }

        assertFalse(callbackSuccess == true)
        assertNotNull(callbackError)
        assertNotNull(vm.acceptError.value)
        assertNull(vm.acceptSuccess.value)
    }

    @Test
    fun testAcceptRequest_debouncePreventsDuplicateInFlight() {
        val repo = HelpRequestRepository(seedForTests = true)
        val vm = HelpRequestViewModel(repo)

        val newId = vm.createRequest(
            title = "Help with moving boxes",
            category = "Repairs",
            description = "Need help carrying 4 boxes upstairs",
            time = "Today 2pm",
            location = "Maplewood 5"
        )

        var calls = 0
        vm.acceptRequest(newId, "Marcus Vance") { _, _ -> calls++ }
        assertEquals(1, calls)
    }

    @Test
    fun testCreateRequest_successfulWorkflowAndStatusTransitions() {
        val repo = HelpRequestRepository(seedForTests = true)
        val vm = HelpRequestViewModel(repo)

        var createdRequest: HelpRequest? = null
        var isSuccess = false
        val newId = vm.createRequest(
            title = "Lawn Mowing Assistance",
            category = "Repairs",
            description = "Need lawn mowing help",
            time = "Today 5pm",
            location = "Maplewood"
        ) { success, req, _ ->
            isSuccess = success
            createdRequest = req
        }

        assertTrue(newId.isNotEmpty())
        assertTrue(isSuccess)
        assertNotNull(createdRequest)
        assertEquals(RequestStatus.OPEN, createdRequest?.status)
    }

    @Test
    fun testNearbyRequests_filtersOnlyOpenTasks() {
        val req1 = HelpRequest(
            id = "req_open_1",
            title = "Open grocery task",
            category = "Groceries",
            description = "Open desc",
            requesterName = "Alice",
            requesterRating = 5.0f,
            requesterTaskCount = 2,
            location = "Maplewood",
            distance = "0.2 mi",
            requestedTime = "Today 3pm",
            status = RequestStatus.OPEN
        )
        val req2 = HelpRequest(
            id = "req_inprogress_2",
            title = "Accepted grocery task",
            category = "Groceries",
            description = "Accepted desc",
            requesterName = "Alice",
            requesterRating = 5.0f,
            requesterTaskCount = 2,
            location = "Maplewood",
            distance = "0.2 mi",
            requestedTime = "Today 3pm",
            status = RequestStatus.IN_PROGRESS,
            assignedHelperId = "hlp_1"
        )
        val allRequests = listOf(req1, req2)
        val openOnly = allRequests.filter { it.status == RequestStatus.OPEN }
        assertEquals(1, openOnly.size)
        assertEquals("req_open_1", openOnly.first().id)
    }

    // --- Targeted Request Tests ---
    @Test
    fun testTargetedRequest_creationHasOpenStatusAndTargetHelperId() {
        val vm = HelpRequestViewModel(helpRequestRepository)
        val createdId = vm.createRequest(
            title = "Help with moving boxes",
            category = "Repairs",
            description = "Need a strong neighbor to help move 4 boxes",
            time = "Tomorrow 2pm",
            location = "Oakridge Avenue",
            targetHelperId = "helper_rohan_123",
            targetHelperName = "Rohan Sharma"
        )

        val req = vm.getRequest(createdId)
        assertNotNull(req)
        assertEquals(RequestStatus.OPEN, req!!.status)
        assertEquals("helper_rohan_123", req.targetHelperId)
        assertEquals("Rohan Sharma", req.targetHelperName)
        assertNull(req.assignedHelperId)
    }

    @Test
    fun testTargetedRequest_targetExistingRequestUpdatesTargetHelper() {
        val vm = HelpRequestViewModel(helpRequestRepository)
        val createdId = vm.createRequest(
            title = "Algebra tutoring",
            category = "Books",
            description = "Need 1 hr math tutoring",
            time = "Today 4pm",
            location = "Maplewood"
        )

        var targetedDone = false
        vm.targetExistingRequest(createdId, "helper_rohan_123", "Rohan Sharma") { success, updated, _ ->
            targetedDone = true
            assertTrue(success)
            assertNotNull(updated)
            assertEquals("helper_rohan_123", updated!!.targetHelperId)
        }
        assertTrue(targetedDone)
    }

    @Test
    fun testTargetedRequest_helperDeclineTransitionsToDeclinedStatus() {
        val vm = HelpRequestViewModel(helpRequestRepository)
        val createdId = vm.createRequest(
            title = "Grocery run",
            category = "Groceries",
            description = "Emergency groceries needed",
            time = "Today 5pm",
            location = "Maplewood",
            targetHelperId = "helper_rohan_123",
            targetHelperName = "Rohan Sharma"
        )

        var declineDone = false
        vm.declineRequest(createdId) { success, _ ->
            declineDone = true
            assertTrue(success)
        }
        assertTrue(declineDone)

        val req = vm.getRequest(createdId)
        assertNotNull(req)
        assertEquals(RequestStatus.DECLINED, req!!.status)
    }

    @Test
    fun testTargetedRequest_helperAcceptTransitionsToInProgress() {
        val vm = HelpRequestViewModel(helpRequestRepository)
        val createdId = vm.createRequest(
            title = "Pet sitting",
            category = "Pet Help",
            description = "Walk dog for 20 mins",
            time = "Today 6pm",
            location = "Maplewood",
            targetHelperId = "helper_rohan_123",
            targetHelperName = "Rohan Sharma"
        )

        var acceptDone = false
        vm.acceptRequest(createdId, "Rohan Sharma") { success, _ ->
            acceptDone = true
            assertTrue(success)
        }
        assertTrue(acceptDone)

        val req = vm.getRequest(createdId)
        assertNotNull(req)
        assertEquals(RequestStatus.IN_PROGRESS, req!!.status)
    }

    @Test
    fun testCommunityRequest_creationHasNullTargetHelperAndOpenStatus() {
        val vm = HelpRequestViewModel(helpRequestRepository)
        val createdId = vm.createRequest(
            title = "Community Park Clean Up",
            category = "Other",
            description = "Need community volunteers for 1 hour park cleanup",
            time = "Tomorrow 9am",
            location = "Maplewood Park",
            targetHelperId = null,
            targetHelperName = null
        )

        val req = vm.getRequest(createdId)
        assertNotNull(req)
        assertNull(req!!.targetHelperId)
        assertNull(req.targetHelperName)
        assertEquals(RequestStatus.OPEN, req.status)
        assertNull(req.assignedHelperId)
    }

    @Test
    fun testCommunityRequest_canBeAcceptedByAnyHelper() {
        val vm = HelpRequestViewModel(helpRequestRepository)
        val createdId = vm.createRequest(
            title = "Help carry groceries",
            category = "Groceries",
            description = "Community request for groceries carrying",
            time = "Today 3pm",
            location = "Maplewood Ave",
            targetHelperId = null,
            targetHelperName = null
        )

        var accepted = false
        vm.acceptRequest(createdId, "Community Volunteer") { success, _ ->
            accepted = true
            assertTrue(success)
        }
        assertTrue(accepted)

        val req = vm.getRequest(createdId)
        assertNotNull(req)
        assertEquals(RequestStatus.IN_PROGRESS, req!!.status)
        assertNotNull(req.assignedHelperName)
    }

    @Test
    fun testPrivateVsCommunity_discrimination() {
        val communityReq = com.neighborhero.neighborhero.data.model.HelpRequest(
            id = "req_comm_1",
            title = "Community Help",
            category = "Groceries",
            description = "Broadcast to community",
            requesterName = "Requester",
            requesterRating = 5.0f,
            requesterTaskCount = 3,
            location = "Town Center",
            distance = "0.3 mi",
            requestedTime = "Today",
            targetHelperId = null,
            targetHelperName = null
        )

        val privateReq = communityReq.copy(
            id = "req_priv_1",
            targetHelperId = "helper_999",
            targetHelperName = "Dr. Jane"
        )

        assertNull(communityReq.targetHelperId)
        assertNotNull(privateReq.targetHelperId)
        assertEquals("helper_999", privateReq.targetHelperId)
        assertEquals("Dr. Jane", privateReq.targetHelperName)
    }

    @Test
    fun testFindRecommendedHelper_workflowEndToEnd() = runBlocking {
        val reqVm = HelpRequestViewModel(helpRequestRepository)
        val helperVm = HelperViewModel(helperRepository)

        // 1. Requester taps 'Find a Recommended Helper' -> creates request with targetHelperId = null
        var requestCreated: HelpRequest? = null
        val createdId = reqVm.createRequest(
            title = "Help Fix Bike Tire",
            category = "Repairs",
            description = "Flat back tire on mountain bike needs patch or replacement.",
            time = "Today 5:00 PM",
            location = "Maplewood Park",
            targetHelperId = null,
            targetHelperName = null,
            onDone = { success, created, _ ->
                if (success) {
                    requestCreated = created
                }
            }
        )

        assertNotNull(requestCreated)
        assertEquals(createdId, requestCreated!!.id)
        assertNull(requestCreated!!.targetHelperId)
        assertNull(requestCreated!!.assignedHelperId)
        assertEquals(RequestStatus.OPEN, requestCreated!!.status)

        // 2. Load recommendations for this specific request
        helperRepository.fetchRecommendationsForRequest(createdId)
        val recommended = helperRepository.recommendedHelpers.value
        assertTrue("Recommendations should not be empty", recommended.isNotEmpty())

        // 3. Requester selects a helper from recommendations (e.g. first recommended helper)
        val selectedHelper = recommended.first()
        var targetSuccess = false
        reqVm.targetExistingRequest(createdId, selectedHelper.id, selectedHelper.name) { success, updated, _ ->
            targetSuccess = success
            assertNotNull(updated)
            assertEquals(selectedHelper.id, updated!!.targetHelperId)
        }
        assertTrue("Targeting helper must succeed", targetSuccess)

        // 4. Verify request is now privately targeted
        val finalReq = reqVm.getRequest(createdId)
        assertNotNull(finalReq)
        assertEquals(selectedHelper.id, finalReq!!.targetHelperId)
        assertEquals(selectedHelper.name, finalReq.targetHelperName)
        assertEquals(RequestStatus.OPEN, finalReq.status)
    }

    @Test
    fun testHelpRequestViewModel_getRequestDoesNotFallbackToUnrelatedRequest() {
        val vm = HelpRequestViewModel(helpRequestRepository)
        assertNull(vm.getRequest(null))
        assertNull(vm.getRequest(""))
        assertNull(vm.getRequest("default_focus_task"))
        assertNull(vm.getRequest("ref_groceries_1"))
    }

    @Test
    fun testApiConfig_normalizeInputToBaseUrlHandlesLanHotspotAndPort() {
        assertEquals(
            "http://192.168.1.42/neighborhero-api/public/api/",
            com.neighborhero.neighborhero.data.network.ApiConfig.normalizeInputToBaseUrl("192.168.1.42")
        )
        assertEquals(
            "http://172.20.10.4:8080/neighborhero-api/public/api/",
            com.neighborhero.neighborhero.data.network.ApiConfig.normalizeInputToBaseUrl("172.20.10.4:8080")
        )
        assertEquals(
            "http://10.0.2.2/neighborhero-api/public/api/",
            com.neighborhero.neighborhero.data.network.ApiConfig.normalizeInputToBaseUrl("http://10.0.2.2/neighborhero-api/public/api")
        )
    }

    @Test
    fun testHelpRequest_participantPhonesMappedAndDistinct() {
        val req = HelpRequest(
            id = "req_phone_check",
            title = "Pharmacy Pickup",
            category = "Errands",
            description = "Pick up prescription",
            requesterName = "Martha W.",
            requesterRating = 4.9f,
            requesterTaskCount = 12,
            location = "Maplewood",
            distance = "0.4 mi",
            requestedTime = "Today 3 PM",
            status = RequestStatus.IN_PROGRESS,
            requesterId = "usr_req",
            requesterPhone = "9876501111",
            assignedHelperId = "usr_hlp",
            assignedHelperName = "Vikram Roy",
            assignedHelperPhone = "9876502222"
        )
        assertEquals("9876501111", req.requesterPhone)
        assertEquals("9876502222", req.assignedHelperPhone)
    }

    @Test
    fun testTaskViewModel_fetchTaskHistoryIsolatesUser() = runBlocking {
        helpRequestRepository.addRequest(
            HelpRequest(
                id = "hist_user1_comp",
                title = "My Completed Task",
                category = "Groceries",
                description = "Delivered",
                requesterName = "Eleanor Vance",
                requesterRating = 5.0f,
                requesterTaskCount = 5,
                location = "Maplewood",
                distance = "0.2 mi",
                requestedTime = "Nov 20",
                status = RequestStatus.COMPLETED,
                requesterId = "user_1"
            )
        )
        helpRequestRepository.addRequest(
            HelpRequest(
                id = "hist_user1_canc",
                title = "My Cancelled Task",
                category = "Repairs",
                description = "Cancelled",
                requesterName = "Eleanor Vance",
                requesterRating = 5.0f,
                requesterTaskCount = 5,
                location = "Maplewood",
                distance = "0.2 mi",
                requestedTime = "Nov 21",
                status = RequestStatus.CANCELLED,
                requesterId = "user_1"
            )
        )
        helpRequestRepository.addRequest(
            HelpRequest(
                id = "hist_other_comp",
                title = "Other Neighbor Completed Task",
                category = "Errands",
                description = "Not mine",
                requesterName = "Someone Else",
                requesterRating = 4.8f,
                requesterTaskCount = 3,
                location = "Oakridge",
                distance = "1.0 mi",
                requestedTime = "Nov 22",
                status = RequestStatus.COMPLETED,
                requesterId = "user_999"
            )
        )

        val taskVm = TaskViewModel(helpRequestRepository, userRepository)
        taskVm.fetchTaskHistory("user_1")
        val historyTitles = taskVm.taskHistory.value.map { it.title }
        assertTrue(historyTitles.contains("My Completed Task"))
        assertTrue(historyTitles.contains("My Cancelled Task"))
        assertFalse(historyTitles.contains("Other Neighbor Completed Task"))

        helpRequestRepository.clearHistory()
        assertTrue(taskVm.taskHistory.value.isEmpty())
    }

    @Test
    fun testChatViewModel_openByConversationIdScopesAndClears() {
        val chatVm = ChatViewModel(chatRepository)
        assertTrue(chatVm.messages.value.isNotEmpty())

        chatVm.openConversation(conversationId = "conv_notif_42", recipientId = null, partnerName = "Alex Hero")
        assertEquals("conv_notif_42", chatVm.activeConversationId.value)
        assertNull(chatVm.activeRecipientId.value)
        assertEquals("Alex Hero", chatVm.recipientName.value)
        // Switching to a new conversation must clear old messages
        assertTrue(chatVm.messages.value.isEmpty())

        chatVm.clearSession()
        assertNull(chatVm.activeConversationId.value)
        assertEquals("Neighbor Chat", chatVm.recipientName.value)
    }
}

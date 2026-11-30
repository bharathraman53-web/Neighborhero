package com.neighborhero.neighborhero.data.repository

import android.content.Context
import com.neighborhero.neighborhero.data.local.AppDatabaseHelper
import com.neighborhero.neighborhero.data.network.NetworkClient

object RepositoryProvider {
    @Volatile
    private var initialized = false

    @Volatile
    var appContext: Context? = null
        private set

    fun init(context: Context) {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    appContext = context.applicationContext
                    com.neighborhero.neighborhero.data.network.SessionManager.init(context.applicationContext)
                    AppDatabaseHelper.getInstance(context.applicationContext)
                    initialized = true
                }
            }
        }
    }

    fun isInitialized(): Boolean = initialized || AppDatabaseHelper.isInitialized()

    val userRepository: UserRepository by lazy {
        UserRepository(
            apiService = NetworkClient.getDynamicService(),
            seedForTests = false
        )
    }

    val helpRequestRepository: HelpRequestRepository by lazy {
        HelpRequestRepository(
            apiService = NetworkClient.getDynamicService(),
            cacheDao = if (isInitialized()) AppDatabaseHelper.getInstance().helpRequestDao else null,
            seedForTests = false
        )
    }

    val helperRepository: HelperRepository by lazy {
        HelperRepository(
            apiService = NetworkClient.getDynamicService(),
            cacheDao = if (isInitialized()) AppDatabaseHelper.getInstance().helperDao else null,
            seedForTests = false
        )
    }

    val chatRepository: ChatRepository by lazy {
        ChatRepository(
            apiService = NetworkClient.getDynamicService(),
            seedForTests = false
        )
    }

    val notificationRepository: NotificationRepository by lazy {
        NotificationRepository(
            apiService = NetworkClient.getDynamicService(),
            cacheDao = if (isInitialized()) AppDatabaseHelper.getInstance().notificationDao else null,
            seedForTests = false
        )
    }

    val sosEmergencyRepository: SosEmergencyRepository by lazy {
        SosEmergencyRepository(
            apiService = NetworkClient.getDynamicService()
        )
    }

    fun clearUserSession() {
        userRepository.clearLocalUserSession()
        helpRequestRepository.clearHistory()
        notificationRepository.clear()
        chatRepository.clear()
    }
}

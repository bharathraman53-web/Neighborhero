package com.neighborhero.neighborhero.service

import android.content.Context
import android.os.Build
import android.util.Log
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.neighborhero.neighborhero.data.repository.RepositoryProvider
import com.neighborhero.neighborhero.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NeighborHeroFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    companion object {
        private const val TAG = "NeighborHeroFCM"
        private const val PREFS_NAME = "fcm_prefs"
        private const val KEY_CACHED_TOKEN = "cached_fcm_token"
        private const val KEY_LAST_SYNCED_USER_ID = "last_synced_user_id"
        private const val KEY_LAST_SYNCED_TOKEN = "last_synced_token"

        fun maskToken(token: String?): String {
            val clean = token?.trim().orEmpty()
            if (clean.isEmpty()) return "***"
            if (clean.length <= 10) return "${clean.take(2)}***"
            return "${clean.take(6)}...${clean.takeLast(4)}"
        }

        fun getCachedToken(context: Context): String? {
            return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(KEY_CACHED_TOKEN, null)
        }

        fun saveCachedToken(context: Context, token: String) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CACHED_TOKEN, token)
                .apply()
        }

        fun clearRegistrationForLogout(context: Context) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_LAST_SYNCED_USER_ID)
                .remove(KEY_LAST_SYNCED_TOKEN)
                .apply()
            Log.i(TAG, "Cleared FCM sync state for logout")
        }

        suspend fun syncCachedTokenWithBackend(context: Context, force: Boolean = false) {
            try {
                if (!com.neighborhero.neighborhero.data.network.SessionManager.isLoggedIn()) {
                    Log.d(TAG, "Skipping FCM token sync: user not logged in")
                    return
                }

                val currentUserId = com.neighborhero.neighborhero.data.network.SessionManager.getUserId()
                if (currentUserId.isNullOrBlank()) {
                    Log.d(TAG, "Skipping FCM token sync: user ID unavailable")
                    return
                }

                val cachedToken = getCachedToken(context)
                if (cachedToken.isNullOrBlank()) {
                    Log.d(TAG, "No cached FCM token available to register")
                    return
                }

                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val lastUserId = prefs.getString(KEY_LAST_SYNCED_USER_ID, null)
                val lastToken = prefs.getString(KEY_LAST_SYNCED_TOKEN, null)

                // Prevent duplicate network registrations if token and user remain identical
                if (!force && currentUserId == lastUserId && cachedToken == lastToken) {
                    Log.d(TAG, "FCM token already synchronized for user $currentUserId")
                    return
                }

                val result = RepositoryProvider.sosEmergencyRepository.registerFcmToken(cachedToken, Build.MODEL)
                if (result.isSuccess) {
                    prefs.edit()
                        .putString(KEY_LAST_SYNCED_USER_ID, currentUserId)
                        .putString(KEY_LAST_SYNCED_TOKEN, cachedToken)
                        .apply()
                    Log.i(TAG, "Successfully synced FCM token with backend for user: $currentUserId")
                } else {
                    Log.w(TAG, "Backend rejected FCM token registration: ${result.exceptionOrNull()?.message}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error synchronizing FCM token with backend: ${e.message}", e)
            }
        }
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        try {
            Log.i(TAG, "New FCM Token received: ${maskToken(token)}")
            saveCachedToken(applicationContext, token)

            serviceScope.launch {
                syncCachedTokenWithBackend(applicationContext, force = true)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Error handling new FCM token: ${t.message}")
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        try {
            val data = remoteMessage.data
            val emergencyId = data["sos_id"]?.takeIf { it.isNotBlank() }
                ?: data["emergency_id"]?.takeIf { it.isNotBlank() }
                ?: return
            val type = data["type"] ?: "SOS_EMERGENCY"
            Log.i(TAG, "FCM Message received for emergency=$emergencyId type=$type")

            val title = remoteMessage.notification?.title
                ?: data["title"]
                ?: when (type) {
                    "SOS_RESPONDING" -> "A Helper is Responding!"
                    "SOS_ON_THE_WAY" -> "Your helper is on the way!"
                    "SOS_ARRIVED" -> "Your helper has arrived!"
                    "SOS_COMPLETION_PENDING" -> "Did the helper successfully help you?"
                    "SOS_COMPLETED" -> "SOS Help Confirmed!"
                    "SOS_REPORTED" -> "SOS Issue Reported"
                    "SOS_CANCELLED" -> "SOS Alert Cancelled"
                    "SOS_EXPIRED" -> "SOS Alert Expired"
                    else -> "SOS Emergency Nearby!"
                }

            val body = remoteMessage.notification?.body
                ?: data["message"]
                ?: data["description"]
                ?: "Someone nearby urgently needs assistance. Open NeighborHero to view the alert."

            NotificationHelper.showSosEmergencyNotification(
                context = applicationContext,
                emergencyId = emergencyId,
                title = title,
                body = body,
                type = type
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Error handling incoming FCM push: ${t.message}", t)
        }
    }
}

package com.neighborhero.neighborhero

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import com.neighborhero.neighborhero.data.network.SessionManager
import com.neighborhero.neighborhero.data.repository.RepositoryProvider
import com.neighborhero.neighborhero.navigation.AppNavigation
import com.neighborhero.neighborhero.service.NeighborHeroFirebaseMessagingService
import com.neighborhero.neighborhero.ui.theme.AppThemeMode
import com.neighborhero.neighborhero.ui.theme.NeighborheroTheme
import com.neighborhero.neighborhero.ui.theme.ThemeManager
import com.neighborhero.neighborhero.util.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    data class SosDeepLink(
        val emergencyId: String,
        val notificationType: String? = null,
        val eventId: Long = System.nanoTime()
    )

    companion object {
        const val EXTRA_EMERGENCY_ID = "extra_emergency_id"
        const val ACTION_OPEN_SOS_DETAIL = "com.neighborhero.neighborhero.OPEN_SOS_DETAIL"
        private const val TAG = "MainActivity"
        private const val REQUEST_CODE_NOTIFICATIONS = 1001
    }

    private val pendingSosDeepLink = mutableStateOf<SosDeepLink?>(null)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        Log.i(TAG, "POST_NOTIFICATIONS permission granted: $isGranted")
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CODE_NOTIFICATIONS) {
            val isGranted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
            Log.i(TAG, "POST_NOTIFICATIONS permission result (legacy callback): $isGranted")
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            SessionManager.init(applicationContext)
            RepositoryProvider.init(applicationContext)
            ThemeManager.init(applicationContext)
            NotificationHelper.createNotificationChannels(applicationContext)
        } catch (t: Throwable) {
            Log.w(TAG, "Early core initialization handled: ${t.message}")
        }

        checkAndRequestNotificationPermission()
        initializeFcmTokenRegistration()

        handleEmergencyIntent(intent)

        enableEdgeToEdge()
        setContent {
            val themeMode by ThemeManager.themeMode.collectAsState()
            val isDarkTheme = themeMode == AppThemeMode.DARK
            val deepLink by pendingSosDeepLink

            NeighborheroTheme(darkTheme = isDarkTheme) {
                AppNavigation(
                    pendingSosDeepLink = deepLink,
                    onConsumePendingSos = { pendingSosDeepLink.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleEmergencyIntent(intent)
    }

    private fun handleEmergencyIntent(intent: Intent?) {
        if (intent == null) return
        val emergencyId = intent.getStringExtra("sos_id")?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra("emergency_id")?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra(EXTRA_EMERGENCY_ID)?.takeIf { it.isNotBlank() }

        if (!emergencyId.isNullOrBlank()) {
            val type = intent.getStringExtra("type")
            Log.i(TAG, "Navigating to deep-linked SOS Emergency: $emergencyId (type=$type)")
            pendingSosDeepLink.value = SosDeepLink(emergencyId = emergencyId, notificationType = type)
            intent.removeExtra("sos_id")
            intent.removeExtra("emergency_id")
            intent.removeExtra(EXTRA_EMERGENCY_ID)
        }
    }

    private fun checkAndRequestNotificationPermission() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val hasPermission = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!hasPermission) {
                    try {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } catch (t: Throwable) {
                        Log.w(TAG, "ActivityResultLauncher failed, falling back to ActivityCompat: ${t.message}")
                        ActivityCompat.requestPermissions(
                            this,
                            arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                            REQUEST_CODE_NOTIFICATIONS
                        )
                    }
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Notification permission check safely handled: ${t.message}")
        }
    }

    private fun initializeFcmTokenRegistration() {
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseApp.initializeApp(this)
            }
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                try {
                    if (task.isSuccessful && !task.result.isNullOrBlank()) {
                        val token = task.result
                        Log.i(TAG, "Retrieved FCM Token on launch: ${NeighborHeroFirebaseMessagingService.maskToken(token)}")
                        NeighborHeroFirebaseMessagingService.saveCachedToken(applicationContext, token)
                        registerTokenWithBackend()
                    } else {
                        Log.w(TAG, "FCM token retrieval unready: ${task.exception?.message}")
                        syncCachedGenuineTokenIfAvailable()
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "FCM token listener caught exception: ${t.message}")
                    syncCachedGenuineTokenIfAvailable()
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Firebase messaging initialization bypassed: ${t.message}")
            syncCachedGenuineTokenIfAvailable()
        }
    }

    private fun syncCachedGenuineTokenIfAvailable() {
        try {
            val cached = NeighborHeroFirebaseMessagingService.getCachedToken(applicationContext)
            if (!cached.isNullOrBlank() && !cached.startsWith("fcm_dev_")) {
                registerTokenWithBackend()
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Cached token sync skipped: ${t.message}")
        }
    }

    private fun registerTokenWithBackend() {
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                NeighborHeroFirebaseMessagingService.syncCachedTokenWithBackend(applicationContext)
            } catch (t: Throwable) {
                Log.w(TAG, "Background FCM token sync caught error: ${t.message}")
            }
        }
    }
}

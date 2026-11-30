package com.neighborhero.neighborhero.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.neighborhero.neighborhero.MainActivity
import com.neighborhero.neighborhero.R
import com.neighborhero.neighborhero.data.network.NetworkClient
import com.neighborhero.neighborhero.data.network.dto.LiveTrackingDto
import com.neighborhero.neighborhero.data.network.dto.SosLiveLocationDto
import com.neighborhero.neighborhero.data.network.dto.UpdateLiveLocationDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

class HelperLocationService : Service(), LocationListener {

    interface StopTrackingGateway {
        suspend fun stopSos(emergencyId: String)
        suspend fun stopTask(taskId: String)
    }

    companion object {
        const val ACTION_START = "com.neighborhero.action.START_LOCATION_TRACKING"
        const val ACTION_STOP = "com.neighborhero.action.STOP_LOCATION_TRACKING"
        const val EXTRA_TASK_ID = "extra_task_id"
        const val EXTRA_TRACKING_MODE = "extra_tracking_mode"
        const val MODE_TASK = "TASK"
        const val MODE_SOS = "SOS"
        const val MAX_INITIAL_FIX_AGE_MS = 2 * 60 * 1000L
        private const val STOP_BACKEND_TIMEOUT_MS = 4000L
        private const val NOTIFICATION_ID = 4040
        private const val CHANNEL_ID = "neighborhero_task_tracking"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _currentLocation = MutableStateFlow<Location?>(null)
        val currentLocation: StateFlow<Location?> = _currentLocation.asStateFlow()

        private val _latestTracking = MutableStateFlow<LiveTrackingDto?>(null)
        val latestTracking: StateFlow<LiveTrackingDto?> = _latestTracking.asStateFlow()

        private val _latestSosTracking = MutableStateFlow<SosLiveLocationDto?>(null)
        val latestSosTracking: StateFlow<SosLiveLocationDto?> = _latestSosTracking.asStateFlow()

        private val _activeTaskId = MutableStateFlow<String?>(null)
        val activeTaskId: StateFlow<String?> = _activeTaskId.asStateFlow()

        private val _activeMode = MutableStateFlow(MODE_TASK)
        val activeMode: StateFlow<String> = _activeMode.asStateFlow()

        internal val defaultStopGateway = object : StopTrackingGateway {
            override suspend fun stopSos(emergencyId: String) {
                NetworkClient.getService().stopSosLiveLocation(emergencyId)
            }

            override suspend fun stopTask(taskId: String) {
                NetworkClient.getService().stopLiveLocation(taskId)
            }
        }

        fun hasLocationPermission(context: Context): Boolean {
            val hasFine = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val hasCoarse = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            return hasFine || hasCoarse
        }

        fun isLocationFresh(
            locationTimeMs: Long,
            nowMs: Long = System.currentTimeMillis(),
            maxAgeMs: Long = MAX_INITIAL_FIX_AGE_MS
        ): Boolean {
            if (locationTimeMs <= 0L) return false
            val ageMs = nowMs - locationTimeMs
            return ageMs in 0..maxAgeMs
        }

        internal suspend fun deactivateBackendTrackingSafely(
            targetId: String?,
            mode: String,
            gateway: StopTrackingGateway = defaultStopGateway
        ): Boolean {
            if (targetId.isNullOrBlank()) return false
            return try {
                withTimeoutOrNull(STOP_BACKEND_TIMEOUT_MS) {
                    if (mode == MODE_SOS) {
                        gateway.stopSos(targetId)
                    } else {
                        gateway.stopTask(targetId)
                    }
                    true
                } ?: false
            } catch (e: Exception) {
                android.util.Log.w("HelperLocationService", "Backend stop-location cleanup handled offline/error: ${e.message}")
                false
            }
        }

        fun startTracking(context: Context, taskId: String): Boolean {
            if (!hasLocationPermission(context)) {
                android.util.Log.w("HelperLocationService", "Cannot start task location service: permission revoked.")
                return false
            }
            val intent = Intent(context, HelperLocationService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TASK_ID, taskId)
                putExtra(EXTRA_TRACKING_MODE, MODE_TASK)
            }
            return startServiceCompat(context, intent)
        }

        fun startSosTracking(context: Context, emergencyId: String): Boolean {
            if (!hasLocationPermission(context)) {
                android.util.Log.w("HelperLocationService", "Cannot start SOS location service: permission revoked.")
                return false
            }
            val intent = Intent(context, HelperLocationService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TASK_ID, emergencyId)
                putExtra(EXTRA_TRACKING_MODE, MODE_SOS)
            }
            return startServiceCompat(context, intent)
        }

        private fun startServiceCompat(context: Context, intent: Intent): Boolean {
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (se: SecurityException) {
                android.util.Log.e("HelperLocationService", "Permission denied starting foreground service: ${se.message}")
                false
            } catch (e: Exception) {
                android.util.Log.e("HelperLocationService", "Failed starting foreground service: ${e.message}")
                false
            }
        }

        fun stopTracking(context: Context) {
            if (!_isRunning.value) return
            val intent = Intent(context, HelperLocationService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {}
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val isStopping = AtomicBoolean(false)
    private var locationManager: LocationManager? = null
    private var currentTaskId: String? = null
    private var currentMode: String = MODE_TASK

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                // Verify location permission before calling startForeground(..., FOREGROUND_SERVICE_TYPE_LOCATION)
                if (!hasLocationPermission(this)) {
                    android.util.Log.w("HelperLocationService", "Location permission missing on ACTION_START; aborting service start.")
                    _isRunning.value = false
                    stopSelf()
                    return START_NOT_STICKY
                }
                val targetId = intent.getStringExtra(EXTRA_TASK_ID)
                val mode = intent.getStringExtra(EXTRA_TRACKING_MODE) ?: MODE_TASK
                if (!targetId.isNullOrBlank()) {
                    isStopping.set(false)
                    currentTaskId = targetId
                    currentMode = mode
                    _activeTaskId.value = targetId
                    _activeMode.value = mode
                    startForegroundTracking(mode)
                } else {
                    stopSelf()
                }
            }
            ACTION_STOP -> {
                stopTrackingInternal()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundTracking(mode: String) {
        if (!hasLocationPermission(this)) {
            _isRunning.value = false
            stopSelf()
            return
        }

        val initialText = if (mode == MODE_SOS) {
            "Sharing live GPS location for SOS emergency"
        } else {
            "Sharing live GPS location with requester"
        }
        val notification = buildTrackingNotification(initialText)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (se: SecurityException) {
            android.util.Log.e("HelperLocationService", "Foreground location service blocked by OS permission check: ${se.message}")
            _isRunning.value = false
            stopSelf()
            return
        }

        _isRunning.value = true
        registerLocationListener()
    }

    @SuppressLint("MissingPermission")
    private fun registerLocationListener() {
        val lm = locationManager ?: run {
            stopTrackingInternal()
            return
        }

        val hasFine = ContextCompat.checkSelfPermission(
            this,
            android.Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            this,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            stopTrackingInternal()
            return
        }

        try {
            // Only use cached lastKnownLocation if fresh (<= 2 minutes); never upload stale coordinates
            val lastGps = if (hasFine && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            } else null
            val lastNetwork = if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            } else null

            val bestLast = when {
                lastGps != null && lastNetwork != null -> if (lastGps.time >= lastNetwork.time) lastGps else lastNetwork
                lastGps != null -> lastGps
                else -> lastNetwork
            }

            if (bestLast != null && isLocationFresh(bestLast.time)) {
                onLocationChanged(bestLast)
            } else if (bestLast != null) {
                android.util.Log.i("HelperLocationService", "Discarded stale lastKnownLocation; waiting for fresh GPS fix.")
            }

            var registeredAny = false
            if (hasFine && lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    3000L,
                    1.0f,
                    this,
                    Looper.getMainLooper()
                )
                registeredAny = true
            }
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    4000L,
                    2.0f,
                    this,
                    Looper.getMainLooper()
                )
                registeredAny = true
            }

            if (!registeredAny) {
                updateNotification("Waiting for device GPS to be enabled")
            }
        } catch (se: SecurityException) {
            android.util.Log.e("HelperLocationService", "Location permission revoked while registering updates: ${se.message}")
            stopTrackingInternal()
        } catch (e: Exception) {
            android.util.Log.e("HelperLocationService", "Failed to register location updates: ${e.message}")
        }
    }

    override fun onLocationChanged(location: Location) {
        if (isStopping.get()) return
        if (!isLocationFresh(location.time)) {
            android.util.Log.d("HelperLocationService", "Skipping outdated location callback")
            return
        }

        _currentLocation.value = location
        val targetId = currentTaskId ?: return
        val mode = currentMode

        serviceScope.launch {
            try {
                val dto = UpdateLiveLocationDto(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    accuracy = if (location.hasAccuracy()) location.accuracy.toDouble() else 5.0,
                    speed = if (location.hasSpeed()) location.speed.toDouble() else null,
                    heading = if (location.hasBearing()) location.bearing.toDouble() else null
                )

                if (mode == MODE_SOS) {
                    val response = NetworkClient.getService().updateSosLiveLocation(targetId, dto)
                    if (response.isSuccessful && response.body()?.success == true) {
                        val tracking = response.body()!!.data
                        _latestSosTracking.value = tracking
                        val etaStr = if (tracking?.etaMinutes != null && tracking.etaMinutes > 0) {
                            " • ETA ~${tracking.etaMinutes} min"
                        } else ""
                        val distStr = if (tracking?.distanceKm != null) {
                            " • ${tracking.distanceKm} km away"
                        } else ""
                        updateNotification("SOS Live Tracking$distStr$etaStr")
                    } else if (response.code() == 400 || response.code() == 403 || response.code() == 404) {
                        stopTrackingInternal()
                    }
                } else {
                    val response = NetworkClient.getService().updateLiveLocation(targetId, dto)
                    if (response.isSuccessful && response.body()?.success == true) {
                        val tracking = response.body()!!.data
                        _latestTracking.value = tracking

                        val etaStr = if (tracking?.etaMinutes != null && tracking.etaMinutes > 0) {
                            " • ETA ~${tracking.etaMinutes} min"
                        } else ""
                        val distStr = if (tracking?.distanceMiles != null) {
                            " • ${tracking.distanceMiles} mi away"
                        } else ""
                        updateNotification("En route to requester$distStr$etaStr")
                    } else if (response.code() == 400 || response.code() == 403 || response.code() == 404) {
                        stopTrackingInternal()
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("HelperLocationService", "Failed to push live location: ${e.message}")
            }
        }
    }

    private fun updateNotification(content: String) {
        try {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(NOTIFICATION_ID, buildTrackingNotification(content))
        } catch (_: Exception) {}
    }

    private fun buildTrackingNotification(content: String): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, HelperLocationService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("NeighborHero — Helper Active Tracking")
            .setContentText(content)
            .setSmallIcon(R.drawable.ic_notification)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop Sharing",
                stopPendingIntent
            )
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Task Live Tracking",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live location sharing status while assisting a neighbor"
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.createNotificationChannel(channel)
        }
    }

    private fun stopTrackingInternal() {
        // Prevent duplicate stop requests from racing
        if (!isStopping.compareAndSet(false, true)) return

        try {
            locationManager?.removeUpdates(this)
        } catch (_: Exception) {}

        val targetId = currentTaskId
        val mode = currentMode

        _isRunning.value = false
        _currentLocation.value = null
        _latestTracking.value = null
        _latestSosTracking.value = null
        _activeTaskId.value = null
        currentTaskId = null

        stopForeground(STOP_FOREGROUND_REMOVE)

        // Complete bounded backend stop-location cleanup BEFORE calling stopSelf()
        serviceScope.launch {
            try {
                deactivateBackendTrackingSafely(targetId, mode)
            } finally {
                stopSelf()
            }
        }
    }

    override fun onProviderEnabled(provider: String) {}
    override fun onProviderDisabled(provider: String) {}
    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}

    override fun onDestroy() {
        super.onDestroy()
        try {
            locationManager?.removeUpdates(this)
        } catch (_: Exception) {}
        _isRunning.value = false
        if (isStopping.get()) {
            // Cleanup stop call has already completed before stopSelf(), or OS killed service
            serviceScope.cancel()
        } else {
            serviceScope.cancel()
        }
    }
}

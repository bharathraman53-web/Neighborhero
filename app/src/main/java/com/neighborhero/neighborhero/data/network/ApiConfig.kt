package com.neighborhero.neighborhero.data.network

import android.content.Context
import android.os.Build
import com.neighborhero.neighborhero.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI

/**
 * Centralized API configuration for NeighborHero.
 *
 * Security & Environment Rules:
 * - Release builds (!BuildConfig.DEBUG) are strictly locked to HTTPS [BuildConfig.PRODUCTION_BASE_URL]
 *   with no hardcoded LAN IP and no runtime cleartext override.
 * - Debug builds (BuildConfig.DEBUG) allow runtime switching between emulator (10.0.2.2),
 *   USB ADB reverse (127.0.0.1), college Wi-Fi, home Wi-Fi, or mobile hotspot LAN hosts,
 *   persisted safely in debug-only SharedPreferences.
 */
object ApiConfig {
    private const val PREFS_NAME = "neighborhero_debug_network"
    private const val KEY_CUSTOM_BASE_URL = "custom_debug_base_url"

    const val DEV_API_PORT = 80
    const val DEV_API_PATH = "neighborhero-api/public/api/"

    @JvmField
    val DEV_PC_LAN_IP: String = BuildConfig.DEFAULT_DEV_HOST.ifBlank { "10.0.2.2" }

    val DEFAULT_PHYSICAL_DEVICE_LAN_URL: String
        get() = if (BuildConfig.DEBUG && BuildConfig.DEFAULT_DEV_HOST.isNotBlank()) {
            "http://${BuildConfig.DEFAULT_DEV_HOST}/$DEV_API_PATH"
        } else {
            BuildConfig.PRODUCTION_BASE_URL
        }

    const val DEFAULT_EMULATOR_URL = "http://10.0.2.2/$DEV_API_PATH"
    const val DEFAULT_USB_DEVICE_URL = "http://127.0.0.1/$DEV_API_PATH"
    const val DEFAULT_XAMPP_APACHE_URL = DEFAULT_EMULATOR_URL

    @Volatile
    private var dynamicBaseUrl: String? = null

    private val _baseUrlFlow = MutableStateFlow(computeEffectiveBaseUrl())
    val baseUrlFlow: StateFlow<String> = _baseUrlFlow.asStateFlow()

    fun init(context: Context) {
        if (!BuildConfig.DEBUG) {
            dynamicBaseUrl = null
            _baseUrlFlow.value = BuildConfig.PRODUCTION_BASE_URL
            return
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val saved = prefs.getString(KEY_CUSTOM_BASE_URL, null)?.trim()
        if (!saved.isNullOrBlank()) {
            dynamicBaseUrl = normalizeInputToBaseUrl(saved)
        }
        _baseUrlFlow.value = computeEffectiveBaseUrl()
    }

    /**
     * Determines whether the current device is an Android emulator.
     */
    fun isEmulator(): Boolean {
        return try {
            val fingerprint = Build.FINGERPRINT ?: ""
            val model = Build.MODEL ?: ""
            val manufacturer = Build.MANUFACTURER ?: ""
            val brand = Build.BRAND ?: ""
            val device = Build.DEVICE ?: ""
            val product = Build.PRODUCT ?: ""
            val hardware = Build.HARDWARE ?: ""

            fingerprint.startsWith("generic") ||
                fingerprint.startsWith("unknown") ||
                model.contains("google_sdk", ignoreCase = true) ||
                model.contains("Emulator", ignoreCase = true) ||
                model.contains("Android SDK built for", ignoreCase = true) ||
                manufacturer.contains("Genymotion", ignoreCase = true) ||
                (brand.startsWith("generic") && device.startsWith("generic")) ||
                product.contains("sdk_gphone", ignoreCase = true) ||
                product.contains("google_sdk", ignoreCase = true) ||
                hardware.contains("goldfish", ignoreCase = true) ||
                hardware.contains("ranchu", ignoreCase = true)
        } catch (_: Throwable) {
            false
        }
    }

    val defaultUrl: String
        get() = if (!BuildConfig.DEBUG) {
            BuildConfig.PRODUCTION_BASE_URL
        } else if (isEmulator()) {
            DEFAULT_EMULATOR_URL
        } else {
            DEFAULT_PHYSICAL_DEVICE_LAN_URL
        }

    var baseUrl: String
        get() = computeEffectiveBaseUrl()
        set(value) {
            if (!BuildConfig.DEBUG) {
                return
            }
            dynamicBaseUrl = normalizeInputToBaseUrl(value)
            _baseUrlFlow.value = computeEffectiveBaseUrl()
            NetworkClient.resetClient()
        }

    private fun computeEffectiveBaseUrl(): String {
        if (!BuildConfig.DEBUG) {
            return BuildConfig.PRODUCTION_BASE_URL
        }
        return dynamicBaseUrl ?: defaultUrl
    }

    fun getCurrentHostDisplay(): String {
        return try {
            val uri = URI(baseUrl)
            val host = uri.host ?: baseUrl
            if (uri.port != -1) "$host:${uri.port}" else host
        } catch (_: Exception) {
            baseUrl
        }
    }

    /**
     * Converts a raw IP/host ("192.168.1.45" or "192.168.1.45:8080") or full URL into a canonical API base URL.
     */
    fun normalizeInputToBaseUrl(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
            val withTrailingSlash = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
            return if (withTrailingSlash.endsWith("/api/", ignoreCase = true)) {
                withTrailingSlash
            } else {
                "${withTrailingSlash}$DEV_API_PATH"
            }
        }
        val cleanHost = trimmed.trimEnd('/')
        return "http://$cleanHost/$DEV_API_PATH"
    }

    fun setDebugServerAddress(context: Context, hostOrUrl: String): String? {
        if (!BuildConfig.DEBUG) return null
        val normalized = normalizeInputToBaseUrl(hostOrUrl)
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_BASE_URL, normalized)
            .apply()
        dynamicBaseUrl = normalized
        _baseUrlFlow.value = computeEffectiveBaseUrl()
        NetworkClient.resetClient()
        return normalized
    }

    fun clearDebugOverride(context: Context) {
        if (!BuildConfig.DEBUG) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_CUSTOM_BASE_URL)
            .apply()
        resetToDefault()
    }

    fun resetToDefault() {
        dynamicBaseUrl = null
        _baseUrlFlow.value = computeEffectiveBaseUrl()
        NetworkClient.resetClient()
    }

    fun usePhysicalPhoneLan(ipAddress: String = DEV_PC_LAN_IP, port: Int = DEV_API_PORT) {
        if (!BuildConfig.DEBUG) return
        baseUrl = if (port == 80) {
            "http://$ipAddress/$DEV_API_PATH"
        } else {
            "http://$ipAddress:$port/$DEV_API_PATH"
        }
    }

    fun useUsbPhysicalPhone() {
        if (!BuildConfig.DEBUG) return
        baseUrl = DEFAULT_USB_DEVICE_URL
    }

    fun useEmulator() {
        if (!BuildConfig.DEBUG) return
        baseUrl = DEFAULT_EMULATOR_URL
    }

    fun useXamppApache() {
        if (!BuildConfig.DEBUG) return
        baseUrl = DEFAULT_XAMPP_APACHE_URL
    }

    fun setLanAddress(ipAddress: String, port: Int = DEV_API_PORT) {
        usePhysicalPhoneLan(ipAddress, port)
    }
}

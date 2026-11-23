package com.neighborhero.neighborhero.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Enterprise-grade, AndroidX Biometric and Keystore integration for NeighborHero.
 *
 * Security Architecture:
 * - Uses hardware-backed Android KeyStore (AES-256 in GCM mode)
 * - Raw biometric templates (fingerprint/face) are handled exclusively by secure hardware (TEE/SE)
 *   and NEVER exposed to or stored by the application.
 * - The authenticated session token is encrypted with the Keystore key when biometric login is enabled.
 * - On logout, the biometric session is immediately purged so biometrics cannot bypass logout.
 */
object BiometricAuthManager {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "neighborhero_biometric_auth_key"
    private const val PREFS_NAME = "neighborhero_biometric_prefs"

    private const val PREF_BIOMETRIC_ENABLED = "biometric_login_enabled"
    private const val PREF_ENCRYPTED_TOKEN = "biometric_encrypted_token"
    private const val PREF_ENCRYPTION_IV = "biometric_encryption_iv"

    enum class BiometricStatus {
        AVAILABLE,
        NOT_ENROLLED,
        NO_HARDWARE,
        HW_UNAVAILABLE,
        UNSUPPORTED
    }

    sealed class BiometricPromptResult {
        object Success : BiometricPromptResult()
        data class Error(val errorCode: Int, val errString: CharSequence) : BiometricPromptResult()
        object Failed : BiometricPromptResult()
    }

    /**
     * Checks if biometric hardware is present and operational on the device.
     */
    fun checkBiometricAvailability(context: Context): BiometricStatus {
        val biometricManager = BiometricManager.from(context)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
        return when (biometricManager.canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricStatus.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricStatus.NOT_ENROLLED
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricStatus.NO_HARDWARE
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> BiometricStatus.HW_UNAVAILABLE
            else -> BiometricStatus.UNSUPPORTED
        }
    }

    fun isBiometricHardwareAvailable(context: Context): Boolean {
        val status = checkBiometricAvailability(context)
        return status == BiometricStatus.AVAILABLE || status == BiometricStatus.NOT_ENROLLED
    }

    /**
     * Returns true if user has enabled biometric login AND an encrypted session token is stored.
     */
    fun isBiometricLoginReady(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val isEnabled = prefs.getBoolean(PREF_BIOMETRIC_ENABLED, false)
        val hasEncryptedToken = !prefs.getString(PREF_ENCRYPTED_TOKEN, null).isNullOrBlank()
        val hasIv = !prefs.getString(PREF_ENCRYPTION_IV, null).isNullOrBlank()
        val isAvailable = checkBiometricAvailability(context) == BiometricStatus.AVAILABLE
        return isEnabled && hasEncryptedToken && hasIv && isAvailable
    }

    /**
     * Resolves the FragmentActivity from any Context, unwrapping ContextWrapper if necessary.
     */
    fun findFragmentActivity(context: Context): FragmentActivity? {
        var current = context
        while (current is android.content.ContextWrapper) {
            if (current is FragmentActivity) {
                return current
            }
            current = current.baseContext
        }
        return null
    }

    /**
     * Returns whether the toggle setting is set to enabled.
     */
    fun isBiometricSettingEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(PREF_BIOMETRIC_ENABLED, false)
    }

    /**
     * Enables biometric login and encrypts the active session token using the Android Keystore.
     */
    fun enableBiometricLogin(context: Context, activeToken: String): Boolean {
        return try {
            val (cipherText, iv) = encryptSessionToken(activeToken)
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putBoolean(PREF_BIOMETRIC_ENABLED, true)
                .putString(PREF_ENCRYPTED_TOKEN, cipherText)
                .putString(PREF_ENCRYPTION_IV, iv)
                .apply()
            true
        } catch (e: Exception) {
            android.util.Log.e("BiometricAuthManager", "Failed to enable biometric login: ${e.message}")
            false
        }
    }

    /**
     * Disables biometric login and removes encrypted session token.
     */
    fun disableBiometricLogin(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putBoolean(PREF_BIOMETRIC_ENABLED, false)
            .remove(PREF_ENCRYPTED_TOKEN)
            .remove(PREF_ENCRYPTION_IV)
            .apply()
    }

    /**
     * Purges saved session tokens and disables biometric authentication.
     * Invoked when credentials are confirmed invalid or revoked on backend.
     */
    fun clearBiometricSession(context: Context) {
        disableBiometricLogin(context)
    }

    /**
     * Decrypts the stored session token using Android Keystore.
     */
    fun getDecryptedToken(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cipherText = prefs.getString(PREF_ENCRYPTED_TOKEN, null) ?: return null
        val iv = prefs.getString(PREF_ENCRYPTION_IV, null) ?: return null
        return try {
            decryptSessionToken(cipherText, iv)
        } catch (e: Exception) {
            android.util.Log.e("BiometricAuthManager", "Token decryption failed: ${e.message}", e)
            null
        }
    }

    /**
     * Launches the official AndroidX BiometricPrompt on the given FragmentActivity.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String = "NeighborHero Sign In",
        subtitle: String = "Verify your fingerprint or face to continue",
        negativeButtonText: String = "Use Password",
        onResult: (BiometricPromptResult) -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) {
            android.util.Log.w("BiometricAuthManager", "Activity is finishing or destroyed, skipping biometric prompt")
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val biometricPrompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    android.util.Log.d("BiometricAuthManager", "Biometric authentication succeeded")
                    onResult(BiometricPromptResult.Success)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    android.util.Log.d("BiometricAuthManager", "Biometric error: code=$errorCode, msg=$errString")
                    onResult(BiometricPromptResult.Error(errorCode, errString))
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    android.util.Log.d("BiometricAuthManager", "Biometric recognition failed")
                    onResult(BiometricPromptResult.Failed)
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(negativeButtonText)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            .build()

        try {
            biometricPrompt.authenticate(promptInfo)
        } catch (e: Exception) {
            android.util.Log.e("BiometricAuthManager", "Failed to launch BiometricPrompt: ${e.message}", e)
            onResult(BiometricPromptResult.Error(-1, e.message ?: "Authentication initialization error"))
        }
    }

    // --- Keystore Cryptographic Operations ---

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
        keyStore.load(null)

        val existingKey = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existingKey != null) {
            return existingKey
        }

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )

        val keyGenParameterSpec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()

        keyGenerator.init(keyGenParameterSpec)
        return keyGenerator.generateKey()
    }

    private fun encryptSessionToken(token: String): Pair<String, String> {
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val cipherTextBytes = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        return Pair(
            Base64.encodeToString(cipherTextBytes, Base64.NO_WRAP),
            Base64.encodeToString(iv, Base64.NO_WRAP)
        )
    }

    private fun decryptSessionToken(cipherTextBase64: String, ivBase64: String): String {
        val secretKey = getOrCreateSecretKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
        val spec = GCMParameterSpec(128, iv)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)
        val cipherTextBytes = Base64.decode(cipherTextBase64, Base64.NO_WRAP)
        val decryptedBytes = cipher.doFinal(cipherTextBytes)
        return String(decryptedBytes, Charsets.UTF_8)
    }
}

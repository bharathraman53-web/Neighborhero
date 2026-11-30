package com.neighborhero.neighborhero.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.neighborhero.neighborhero.data.network.SessionManager
import com.neighborhero.neighborhero.data.network.dto.*
import com.neighborhero.neighborhero.data.repository.RepositoryProvider
import com.neighborhero.neighborhero.data.repository.UserRepository
import com.neighborhero.neighborhero.service.NeighborHeroFirebaseMessagingService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class AuthViewModel(
    private val userRepository: UserRepository = RepositoryProvider.userRepository,
    private val sessionManager: SessionManager = SessionManager.getInstance()
) : ViewModel() {

    private val _isLoggedIn = MutableStateFlow(
        sessionManager.isLoggedIn() && !sessionManager.isSessionLockedByBiometrics()
    )
    val isLoggedIn: StateFlow<Boolean> = _isLoggedIn.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _onboardingStep = MutableStateFlow(1)
    val onboardingStep: StateFlow<Int> = _onboardingStep.asStateFlow()

    fun nextOnboardingStep() {
        if (_onboardingStep.value < 3) {
            _onboardingStep.value += 1
        }
    }

    fun login(emailOrPhone: String, pass: String) {
        if (emailOrPhone.isBlank() || pass.isBlank()) {
            _authError.value = "Please enter both credentials."
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            _authError.value = null
            val result = userRepository.login(emailOrPhone, pass)
            if (result.isSuccess) {
                _isLoggedIn.value = true
                syncFcmToken()
            } else {
                _authError.value = result.exceptionOrNull()?.message ?: "Login failed."
            }
            _isLoading.value = false
        }
    }

    fun register(
        fullName: String,
        email: String,
        pass: String,
        phone: String? = null,
        neighborhood: String? = null,
        bio: String? = null,
        skills: List<String>? = null,
        role: String? = null,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isLoading.value = true
            _authError.value = null
            val result = userRepository.register(fullName, email, pass, phone, neighborhood, bio, skills, role)
            if (result.isSuccess) {
                _isLoggedIn.value = true
                syncFcmToken()
                onSuccess()
            } else {
                _authError.value = result.exceptionOrNull()?.message ?: "Registration failed."
            }
            _isLoading.value = false
        }
    }

    fun getUserRole(): String {
        return sessionManager.getRole()
            ?: if (userRepository.currentUser.value.skills.isNotEmpty()) "helper" else "requester"
    }

    fun setUserRole(role: String) {
        sessionManager.saveRole(role)
    }

    fun logout(context: android.content.Context? = null, onComplete: ((serverRevoked: Boolean) -> Unit)? = null) {
        val keepBiometricSession = context != null && com.neighborhero.neighborhero.security.BiometricAuthManager.isBiometricSettingEnabled(context)
        val appContext = sessionManager.getAppContext() ?: context
        val savedToken = sessionManager.getToken()
        val cachedFcmToken = appContext?.let { NeighborHeroFirebaseMessagingService.getCachedToken(it) }
        val deviceName = try { android.os.Build.MODEL } catch (_: Throwable) { null }
        if (appContext != null) {
            NeighborHeroFirebaseMessagingService.clearRegistrationForLogout(appContext)
        }
        sessionManager.clearSession()
        _isLoggedIn.value = false
        viewModelScope.launch {
            val serverRevoked = if (!keepBiometricSession) {
                userRepository.logout(
                    fcmToken = cachedFcmToken,
                    deviceName = deviceName,
                    bearerToken = savedToken
                )
            } else {
                // Preserves backend bearer token for biometric unlock while deactivating this device's FCM token
                userRepository.deactivateFcmToken(
                    fcmToken = cachedFcmToken,
                    deviceName = deviceName,
                    bearerToken = savedToken
                )
                false
            }
            RepositoryProvider.clearUserSession()
            onComplete?.invoke(serverRevoked)
        }
    }

    fun requestPasswordReset(
        identifier: String,
        onResult: (success: Boolean, message: String, debugOtp: String?) -> Unit
    ) {
        if (identifier.isBlank()) {
            onResult(false, "Please enter your registered email address or phone number.", null)
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            val res = userRepository.forgotPassword(identifier.trim())
            _isLoading.value = false
            if (res.isSuccess) {
                val data = res.getOrNull()
                onResult(true, "If your account is registered, a 6-digit verification code has been dispatched.", data?.debugOtp)
            } else {
                onResult(false, res.exceptionOrNull()?.message ?: "Unable to send verification code.", null)
            }
        }
    }

    fun verifyResetOtp(
        identifier: String,
        otp: String,
        onResult: (success: Boolean, resetToken: String?, message: String) -> Unit
    ) {
        if (otp.isBlank() || otp.length != 6) {
            onResult(false, null, "Please enter a valid 6-digit verification code.")
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            val res = userRepository.verifyResetOtp(identifier.trim(), otp.trim())
            _isLoading.value = false
            if (res.isSuccess) {
                val token = res.getOrNull()?.resetToken
                onResult(true, token, "Verification code confirmed successfully.")
            } else {
                onResult(false, null, res.exceptionOrNull()?.message ?: "Invalid verification code.")
            }
        }
    }

    fun resetPassword(
        resetToken: String,
        newPass: String,
        confirmPass: String,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        if (newPass.length < 6) {
            onResult(false, "New password must be at least 6 characters.")
            return
        }
        if (newPass != confirmPass) {
            onResult(false, "New password and confirmation do not match.")
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            val res = userRepository.resetPassword(resetToken, newPass, confirmPass)
            _isLoading.value = false
            if (res.isSuccess) {
                onResult(true, res.getOrNull() ?: "Your password has been reset successfully. Please log in.")
            } else {
                onResult(false, res.exceptionOrNull()?.message ?: "Password reset failed.")
            }
        }
    }

    fun changePassword(
        currentPass: String,
        newPass: String,
        confirmPass: String,
        onResult: (success: Boolean, message: String) -> Unit
    ) {
        if (currentPass.isBlank()) {
            onResult(false, "Please enter your current password.")
            return
        }
        if (newPass.length < 6) {
            onResult(false, "New password must be at least 6 characters.")
            return
        }
        if (newPass != confirmPass) {
            onResult(false, "New password and confirmation do not match.")
            return
        }
        if (newPass == currentPass) {
            onResult(false, "New password cannot be the same as your current password.")
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            val res = userRepository.changePassword(currentPass, newPass, confirmPass)
            _isLoading.value = false
            if (res.isSuccess) {
                onResult(true, res.getOrNull() ?: "Password updated successfully.")
            } else {
                onResult(false, res.exceptionOrNull()?.message ?: "Failed to update password.")
            }
        }
    }

    fun loginWithBiometricToken(
        token: String,
        onResult: (success: Boolean, errorMessage: String?) -> Unit
    ) {
        sessionManager.saveToken(token)
        viewModelScope.launch {
            _isLoading.value = true
            _authError.value = null
            val res = userRepository.fetchProfile()
            _isLoading.value = false
            if (res.isSuccess) {
                _isLoggedIn.value = true
                syncFcmToken()
                onResult(true, null)
            } else {
                // If token is invalid/expired/revoked on backend, purge session
                sessionManager.clearSession()
                _isLoggedIn.value = false
                val errorMsg = res.exceptionOrNull()?.message ?: "Biometric session expired. Please log in with password."
                _authError.value = errorMsg
                onResult(false, errorMsg)
            }
        }
    }

    fun loginWithSavedSession(onResult: (success: Boolean) -> Unit) {
        if (!sessionManager.isLoggedIn()) {
            onResult(false)
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            val res = userRepository.fetchProfile()
            _isLoading.value = false
            if (res.isSuccess) {
                _isLoggedIn.value = true
                syncFcmToken()
                onResult(true)
            } else {
                // If token is invalid on backend, clear session
                sessionManager.clearSession()
                _isLoggedIn.value = false
                onResult(false)
            }
        }
    }

    private fun syncFcmToken() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                sessionManager.getAppContext()?.let { ctx ->
                    NeighborHeroFirebaseMessagingService.syncCachedTokenWithBackend(ctx)
                }
            } catch (t: Throwable) {
                android.util.Log.w("AuthViewModel", "Background FCM sync safely caught: ${t.message}")
            }
        }
    }

    fun clearError() {
        _authError.value = null
    }
}

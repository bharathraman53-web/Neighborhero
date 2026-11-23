package com.neighborhero.neighborhero

import com.neighborhero.neighborhero.data.network.SessionManager
import com.neighborhero.neighborhero.data.repository.UserRepository
import com.neighborhero.neighborhero.viewmodel.AuthViewModel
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

@OptIn(ExperimentalCoroutinesApi::class)
class AuthSecurityUnitTest {

    private lateinit var userRepository: UserRepository
    private lateinit var authViewModel: AuthViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        SessionManager.getInstance().clearSession()
        userRepository = UserRepository(seedForTests = true)
        authViewModel = AuthViewModel(userRepository = userRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testForgotPassword_seededReturnsMockOtp() = runTest {
        val result = userRepository.forgotPassword("user@example.com")
        assertTrue("Forgot password should succeed", result.isSuccess)
        val data = result.getOrNull()
        assertNotNull(data)
        assertEquals("user@example.com", data?.identifier)
        assertEquals("123456", data?.debugOtp)
    }

    @Test
    fun testVerifyResetOtp_seededCorrectOtpSucceeds() = runTest {
        val result = userRepository.verifyResetOtp("user@example.com", "123456")
        assertTrue("Valid OTP should succeed", result.isSuccess)
        val data = result.getOrNull()
        assertNotNull(data)
        assertEquals("test_rst_token", data?.resetToken)
    }

    @Test
    fun testVerifyResetOtp_seededIncorrectOtpFails() = runTest {
        val result = userRepository.verifyResetOtp("user@example.com", "000000")
        assertFalse("Invalid OTP should fail", result.isSuccess)
        assertTrue(result.exceptionOrNull()?.message?.contains("Invalid") == true)
    }

    @Test
    fun testResetPassword_seededMatchingPasswordSucceeds() = runTest {
        val result = userRepository.resetPassword("test_rst_token", "NewSecretPass123", "NewSecretPass123")
        assertTrue("Reset with matching passwords should succeed", result.isSuccess)
    }

    @Test
    fun testResetPassword_seededMismatchedPasswordFails() = runTest {
        val result = userRepository.resetPassword("test_rst_token", "NewSecretPass123", "Mismatch456")
        assertFalse("Reset with mismatched passwords should fail", result.isSuccess)
    }

    @Test
    fun testChangePassword_seededSuccess() = runTest {
        val result = userRepository.changePassword("CurrentPass123", "BrandNewPass456", "BrandNewPass456")
        assertTrue("Change password should succeed", result.isSuccess)
    }

    @Test
    fun testChangePassword_seededReusingCurrentPasswordFails() = runTest {
        val result = userRepository.changePassword("SamePassword123", "SamePassword123", "SamePassword123")
        assertFalse("Reusing current password should fail", result.isSuccess)
        assertTrue(result.exceptionOrNull()?.message?.contains("cannot be the same") == true)
    }

    @Test
    fun testChangePassword_seededMismatchedNewPasswordFails() = runTest {
        val result = userRepository.changePassword("CurrentPass123", "BrandNewPass456", "DifferentPass789")
        assertFalse("Mismatched new password should fail", result.isSuccess)
    }

    @Test
    fun testAuthViewModel_forgotPasswordViewModelFlow() = runTest {
        var callbackSuccess = false
        var callbackOtp: String? = null
        authViewModel.requestPasswordReset("test@neighborhero.org") { success, _, otp ->
            callbackSuccess = success
            callbackOtp = otp
        }
        assertTrue(callbackSuccess)
        assertEquals("123456", callbackOtp)
    }

    @Test
    fun testAuthViewModel_verifyOtpValidationShortCodeFails() = runTest {
        var callbackSuccess = true
        var callbackMsg = ""
        authViewModel.verifyResetOtp("test@neighborhero.org", "12") { success, _, msg ->
            callbackSuccess = success
            callbackMsg = msg
        }
        assertFalse("Short code should fail client validation", callbackSuccess)
        assertTrue(callbackMsg.contains("6-digit"))
    }

    @Test
    fun testSessionManager_saveTokenAndClearSession() {
        val sm = SessionManager.getInstance()
        sm.saveToken("sample_jwt_or_bearer_token")
        assertTrue("Session manager should report logged in", sm.isLoggedIn())
        assertEquals("sample_jwt_or_bearer_token", sm.getToken())

        sm.clearSession()
        assertFalse("Session manager should report logged out after clearSession", sm.isLoggedIn())
        assertNull(sm.getToken())
    }

    @Test
    fun testAuthViewModel_loginWithBiometricTokenSuccess() = runTest {
        var callbackSuccess = false
        var callbackError: String? = null
        authViewModel.loginWithBiometricToken("valid_token_sample") { success, errorMsg ->
            callbackSuccess = success
            callbackError = errorMsg
        }
        assertTrue("Seeded biometric login should succeed", callbackSuccess)
        assertNull(callbackError)
        assertTrue("AuthViewModel should report logged in", authViewModel.isLoggedIn.value)
    }

    @Test
    fun testAuthViewModel_logoutClearsSessionState() = runTest {
        val sm = SessionManager.getInstance()
        sm.saveToken("sample_token")
        authViewModel.logout(context = null) {
            assertFalse(authViewModel.isLoggedIn.value)
        }
        assertFalse("Session should be cleared", sm.isLoggedIn())
    }

    @Test
    fun testSessionManager_sessionLockedByBiometrics() {
        val sm = SessionManager.getInstance()
        sm.saveToken("sample_token")
        assertTrue(sm.isLoggedIn())
        assertFalse(sm.isSessionLockedByBiometrics())
    }
}

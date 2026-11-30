package com.neighborhero.neighborhero.feature.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neighborhero.neighborhero.BuildConfig
import com.neighborhero.neighborhero.ui.components.BlackPillButton
import com.neighborhero.neighborhero.ui.components.GlassCard
import com.neighborhero.neighborhero.ui.components.GlassTextField
import com.neighborhero.neighborhero.ui.components.GlassTheme
import com.neighborhero.neighborhero.ui.components.GlassTopBar
import com.neighborhero.neighborhero.ui.components.WaterScreenBackground

enum class ForgotPasswordStep {
    ENTER_IDENTIFIER,
    ENTER_OTP,
    NEW_PASSWORD,
    SUCCESS
}

@Composable
fun ForgotPasswordScreen(
    onBackToLogin: () -> Unit,
    onRequestOtp: (identifier: String, onResult: (success: Boolean, message: String, debugOtp: String?) -> Unit) -> Unit,
    onVerifyOtp: (identifier: String, otp: String, onResult: (success: Boolean, resetToken: String?, message: String) -> Unit) -> Unit,
    onResetPassword: (resetToken: String, newPass: String, confirmPass: String, onResult: (success: Boolean, message: String) -> Unit) -> Unit
) {
    var currentStep by remember { mutableStateOf(ForgotPasswordStep.ENTER_IDENTIFIER) }
    var identifier by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var resetToken by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }

    var debugOtpCode by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    WaterScreenBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                GlassTopBar(
                    title = when (currentStep) {
                        ForgotPasswordStep.ENTER_IDENTIFIER -> "Reset Password"
                        ForgotPasswordStep.ENTER_OTP -> "Verify Code"
                        ForgotPasswordStep.NEW_PASSWORD -> "New Password"
                        ForgotPasswordStep.SUCCESS -> "Success"
                    },
                    onBackClick = {
                        when (currentStep) {
                            ForgotPasswordStep.ENTER_IDENTIFIER -> onBackToLogin()
                            ForgotPasswordStep.ENTER_OTP -> currentStep = ForgotPasswordStep.ENTER_IDENTIFIER
                            ForgotPasswordStep.NEW_PASSWORD -> currentStep = ForgotPasswordStep.ENTER_OTP
                            ForgotPasswordStep.SUCCESS -> onBackToLogin()
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .imePadding()
                    .verticalScroll(scrollState),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Headline & Subtitle
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(GlassTheme.cardBackground),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when (currentStep) {
                                ForgotPasswordStep.ENTER_IDENTIFIER -> Icons.Default.AlternateEmail
                                ForgotPasswordStep.ENTER_OTP -> Icons.Default.Security
                                ForgotPasswordStep.NEW_PASSWORD -> Icons.Default.Lock
                                ForgotPasswordStep.SUCCESS -> Icons.Default.CheckCircle
                            },
                            contentDescription = null,
                            tint = if (currentStep == ForgotPasswordStep.SUCCESS) Color(0xFF10B981) else GlassTheme.accent,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = when (currentStep) {
                            ForgotPasswordStep.ENTER_IDENTIFIER -> "Forgot Your Password?"
                            ForgotPasswordStep.ENTER_OTP -> "Enter 6-Digit Code"
                            ForgotPasswordStep.NEW_PASSWORD -> "Create New Password"
                            ForgotPasswordStep.SUCCESS -> "Password Reset Complete!"
                        },
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = GlassTheme.textPrimary
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = when (currentStep) {
                            ForgotPasswordStep.ENTER_IDENTIFIER -> "Enter your registered email address or phone number to verify your account."
                            ForgotPasswordStep.ENTER_OTP -> "A secure verification code was generated for $identifier."
                            ForgotPasswordStep.NEW_PASSWORD -> "Enter a new secure password of at least 6 characters."
                            ForgotPasswordStep.SUCCESS -> "Your password has been securely updated. You can now log in."
                        },
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = GlassTheme.textMuted
                    )
                }

                // Error Message Card
                AnimatedVisibility(visible = errorMessage != null) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFFEF2F2),
                        border = BorderStroke(1.dp, Color(0xFFFCA5A5))
                    ) {
                        Text(
                            text = errorMessage ?: "",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                            color = Color(0xFFDC2626),
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // STEP 1: Enter Identifier
                if (currentStep == ForgotPasswordStep.ENTER_IDENTIFIER) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        alpha = 0.88f
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Column {
                                Text(
                                    text = "Account Identifier",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = GlassTheme.textPrimary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                GlassTextField(
                                    value = identifier,
                                    onValueChange = {
                                        identifier = it
                                        errorMessage = null
                                    },
                                    placeholder = "e.g. name@example.com or 9876543210",
                                    leadingIcon = Icons.Default.AlternateEmail,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Email,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() })
                                )
                            }

                            BlackPillButton(
                                text = if (isLoading) "Sending Code..." else "Send Verification Code",
                                icon = Icons.AutoMirrored.Filled.ArrowForward,
                                onClick = {
                                    focusManager.clearFocus()
                                    errorMessage = null
                                    if (identifier.trim().isBlank()) {
                                        errorMessage = "Please enter your registered email or phone number."
                                        return@BlackPillButton
                                    }
                                    isLoading = true
                                    onRequestOtp(identifier.trim()) { success, msg, debugOtp ->
                                        isLoading = false
                                        if (success) {
                                            debugOtpCode = debugOtp
                                            currentStep = ForgotPasswordStep.ENTER_OTP
                                        } else {
                                            errorMessage = msg
                                        }
                                    }
                                },
                                enabled = !isLoading,
                                isFullWidth = true
                            )
                        }
                    }
                }

                // STEP 2: Enter OTP
                if (currentStep == ForgotPasswordStep.ENTER_OTP) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        alpha = 0.88f
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            // Development-only demo banner (never active in release builds or normal server responses)
                            if (BuildConfig.DEBUG && debugOtpCode != null) {
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            otpCode = debugOtpCode!!
                                            errorMessage = null
                                        },
                                    shape = RoundedCornerShape(12.dp),
                                    color = GlassTheme.chipBackground,
                                    border = BorderStroke(1.dp, GlassTheme.accent)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Key,
                                            contentDescription = null,
                                            tint = GlassTheme.accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "College Demo OTP: $debugOtpCode",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = GlassTheme.accent
                                            )
                                            Text(
                                                text = "Generated on server. Tap to auto-fill.",
                                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                                color = GlassTheme.textMuted
                                            )
                                        }
                                    }
                                }
                            }

                            Column {
                                Text(
                                    text = "6-Digit Verification Code",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = GlassTheme.textPrimary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                GlassTextField(
                                    value = otpCode,
                                    onValueChange = {
                                        if (it.length <= 6) {
                                            otpCode = it
                                            errorMessage = null
                                        }
                                    },
                                    placeholder = "123456",
                                    leadingIcon = Icons.Default.Security,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() })
                                )
                            }

                            BlackPillButton(
                                text = if (isLoading) "Verifying..." else "Verify Code",
                                icon = Icons.AutoMirrored.Filled.ArrowForward,
                                onClick = {
                                    focusManager.clearFocus()
                                    errorMessage = null
                                    if (otpCode.trim().length != 6) {
                                        errorMessage = "Please enter the complete 6-digit code."
                                        return@BlackPillButton
                                    }
                                    isLoading = true
                                    onVerifyOtp(identifier.trim(), otpCode.trim()) { success, token, msg ->
                                        isLoading = false
                                        if (success && !token.isNullOrBlank()) {
                                            resetToken = token
                                            currentStep = ForgotPasswordStep.NEW_PASSWORD
                                        } else {
                                            errorMessage = msg
                                        }
                                    }
                                },
                                enabled = !isLoading,
                                isFullWidth = true
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { currentStep = ForgotPasswordStep.ENTER_IDENTIFIER },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("Change Identifier", color = GlassTheme.textMuted, fontSize = 12.sp)
                                }
                                TextButton(
                                    onClick = {
                                        isLoading = true
                                        onRequestOtp(identifier.trim()) { success, _, debugOtp ->
                                            isLoading = false
                                            if (success) {
                                                debugOtpCode = debugOtp
                                                errorMessage = null
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("Resend Code", color = GlassTheme.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // STEP 3: Enter New Password
                if (currentStep == ForgotPasswordStep.NEW_PASSWORD) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        alpha = 0.88f
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Column {
                                Text(
                                    text = "New Password",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = GlassTheme.textPrimary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                GlassTextField(
                                    value = newPassword,
                                    onValueChange = {
                                        newPassword = it
                                        errorMessage = null
                                    },
                                    placeholder = "••••••••",
                                    leadingIcon = Icons.Default.Lock,
                                    singleLine = true,
                                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                            Icon(
                                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = null,
                                                tint = GlassTheme.textMuted
                                            )
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Next
                                    )
                                )
                            }

                            Column {
                                Text(
                                    text = "Confirm New Password",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = GlassTheme.textPrimary
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                GlassTextField(
                                    value = confirmPassword,
                                    onValueChange = {
                                        confirmPassword = it
                                        errorMessage = null
                                    },
                                    placeholder = "••••••••",
                                    leadingIcon = Icons.Default.Lock,
                                    singleLine = true,
                                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                            Icon(
                                                imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = null,
                                                tint = GlassTheme.textMuted
                                            )
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() })
                                )
                            }

                            BlackPillButton(
                                text = if (isLoading) "Resetting Password..." else "Reset Password",
                                icon = Icons.Default.CheckCircle,
                                onClick = {
                                    focusManager.clearFocus()
                                    errorMessage = null
                                    if (newPassword.length < 6) {
                                        errorMessage = "Password must be at least 6 characters."
                                        return@BlackPillButton
                                    }
                                    if (newPassword != confirmPassword) {
                                        errorMessage = "New password and confirmation do not match."
                                        return@BlackPillButton
                                    }
                                    isLoading = true
                                    onResetPassword(resetToken, newPassword, confirmPassword) { success, msg ->
                                        isLoading = false
                                        if (success) {
                                            currentStep = ForgotPasswordStep.SUCCESS
                                        } else {
                                            errorMessage = msg
                                        }
                                    }
                                },
                                enabled = !isLoading,
                                isFullWidth = true
                            )
                        }
                    }
                }

                // STEP 4: Success
                if (currentStep == ForgotPasswordStep.SUCCESS) {
                    GlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        alpha = 0.88f
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = "Your password has been reset successfully. All older sessions have been revoked for your security.",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = GlassTheme.textSecondary,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )

                            BlackPillButton(
                                text = "Return to Login",
                                icon = Icons.AutoMirrored.Filled.ArrowBack,
                                onClick = onBackToLogin,
                                isFullWidth = true
                            )
                        }
                    }
                }
            }
        }
    }
}

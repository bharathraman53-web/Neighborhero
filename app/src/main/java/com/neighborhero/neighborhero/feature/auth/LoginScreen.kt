package com.neighborhero.neighborhero.feature.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.neighborhero.neighborhero.BuildConfig
import com.neighborhero.neighborhero.R
import com.neighborhero.neighborhero.data.network.ApiConfig
import com.neighborhero.neighborhero.security.BiometricAuthManager
import com.neighborhero.neighborhero.ui.components.DebugServerConfigDialog
import com.neighborhero.neighborhero.ui.components.BlackPillButton
import com.neighborhero.neighborhero.ui.components.GlassCard
import com.neighborhero.neighborhero.ui.components.GlassTextField
import com.neighborhero.neighborhero.ui.components.GlassTheme
import com.neighborhero.neighborhero.ui.components.WaterScreenBackground

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onCreateAccountClick: () -> Unit,
    onForgotPasswordClick: () -> Unit = {},
    onBiometricAuthSuccess: ((token: String) -> Unit)? = null,
    onLoginSubmit: ((email: String, pass: String) -> Unit)? = null,
    errorMessage: String? = null
) {
    val context = LocalContext.current
    val activity = remember(context) { BiometricAuthManager.findFragmentActivity(context) }
    var emailOrPhone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var rememberDevice by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    val isBiometricReady = remember { BiometricAuthManager.isBiometricLoginReady(context) }
    var hasPromptedBiometrics by rememberSaveable { mutableStateOf(false) }

    // Automatically trigger BiometricPrompt once per visit if enabled and credentials ready
    LaunchedEffect(isBiometricReady) {
        if (isBiometricReady && !hasPromptedBiometrics && onBiometricAuthSuccess != null && activity != null) {
            hasPromptedBiometrics = true
            delay(300L) // Wait briefly for window focus and transition completion
            BiometricAuthManager.authenticate(
                activity = activity,
                title = "NeighborHero Sign In",
                subtitle = "Verify your fingerprint or face to continue",
                negativeButtonText = "Use Password"
            ) { result ->
                when (result) {
                    is BiometricAuthManager.BiometricPromptResult.Success -> {
                        val token = BiometricAuthManager.getDecryptedToken(context)
                        if (!token.isNullOrBlank()) {
                            onBiometricAuthSuccess(token)
                        } else {
                            localError = "Biometric session could not be decrypted. Please log in with password."
                            BiometricAuthManager.disableBiometricLogin(context)
                        }
                    }
                    is BiometricAuthManager.BiometricPromptResult.Error -> {
                        // Suppress error banner when user voluntarily chooses "Use Password" or cancels
                        if (result.errorCode != androidx.biometric.BiometricPrompt.ERROR_USER_CANCELED &&
                            result.errorCode != androidx.biometric.BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                            result.errorCode != androidx.biometric.BiometricPrompt.ERROR_CANCELED
                        ) {
                            localError = result.errString.toString()
                        }
                    }
                    is BiometricAuthManager.BiometricPromptResult.Failed -> {
                        // Sensor mismatch: BiometricPrompt manages internal retry state
                    }
                }
            }
        }
    }

    val focusManager = LocalFocusManager.current
    val scrollState = rememberScrollState()

    val submitLogin = {
        focusManager.clearFocus()
        localError = null
        val cleanEmailOrPhone = emailOrPhone.trim()
        val cleanPassword = password.trim()
        if (cleanEmailOrPhone.isBlank()) {
            localError = "Please enter your registered email or phone number."
        } else if (cleanPassword.isBlank()) {
            localError = "Please enter your password."
        } else if (onLoginSubmit != null) {
            onLoginSubmit(cleanEmailOrPhone, cleanPassword)
        }
    }

    WaterScreenBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            // Brand & Welcome Hero (Header over ocean blue top gradient)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 12.dp)
            ) {
                Surface(
                    modifier = Modifier.size(76.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White.copy(alpha = 0.16f),
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
                    shadowElevation = 8.dp
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_neighborhero_logo),
                        contentDescription = "NeighborHero Official Brand Logo",
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(20.dp)),
                        contentScale = ContentScale.Fit
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = "Welcome back, Neighbor!",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp
                    ),
                    color = Color.White
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Your community is glad you're back.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    color = Color.White.copy(alpha = 0.88f)
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Neighborhood Pulse Pill (Frosted Translucent)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.White.copy(alpha = 0.20f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .background(Color(0xFF38BDF8), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Trusted community helpers active in your area",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = Color.White
                        )
                    }
                }
            }

            // Login Frosted Glass Card Container
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                alpha = 0.82f,
                elevation = 8.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val activeError = localError ?: errorMessage
                    if (!activeError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFFE4E6),
                            border = BorderStroke(1.dp, Color(0xFFFDA4AF)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = activeError,
                                color = Color(0xFFE11D48),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    // Email / Phone Field
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Email or phone number",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = GlassTheme.textPrimary
                        )
                        GlassTextField(
                            value = emailOrPhone,
                            onValueChange = {
                                emailOrPhone = it
                                localError = null
                            },
                            placeholder = "Email or phone number",
                            leadingIcon = Icons.Default.AlternateEmail,
                            trailingIcon = if (emailOrPhone.isNotEmpty()) {
                                {
                                    IconButton(onClick = { emailOrPhone = "" }) {
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = "Clear email",
                                            tint = GlassTheme.textMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            } else null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Email,
                                imeAction = ImeAction.Next
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { focusManager.moveFocus(FocusDirection.Down) }
                            )
                        )
                    }

                    // Password Field
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Password",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = GlassTheme.textPrimary
                            )
                            TextButton(onClick = onForgotPasswordClick, contentPadding = PaddingValues(0.dp)) {
                                Text(
                                    text = "Forgot password?",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = GlassTheme.accent
                                )
                            }
                        }

                        GlassTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                localError = null
                            },
                            placeholder = "••••••••",
                            leadingIcon = Icons.Default.Lock,
                            singleLine = true,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { submitLogin() }
                            ),
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Toggle password",
                                        tint = GlassTheme.textMuted,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        )
                    }

                    // Remember Me Checkbox
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = rememberDevice,
                            onCheckedChange = { rememberDevice = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = GlassTheme.pillButtonBg,
                                checkmarkColor = GlassTheme.pillButtonText,
                                uncheckedColor = GlassTheme.textMuted
                            )
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Remember this device for 30 days",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = GlassTheme.textSecondary
                        )
                    }

                    // Black Pill Primary Button
                    BlackPillButton(
                        text = "Log In",
                        onClick = submitLogin,
                        isFullWidth = true,
                        icon = Icons.AutoMirrored.Filled.ArrowForward
                    )
                }
            }

            // Create Account Footer
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Text(
                    text = "New to NeighborHero? ",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                    color = GlassTheme.textSecondary
                )
                TextButton(onClick = onCreateAccountClick) {
                    Text(
                        text = "Create Account",
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = GlassTheme.accent
                    )
                }
            }

            if (BuildConfig.DEBUG) {
                var showDebugServerDialog by remember { mutableStateOf(false) }
                val activeBaseUrl by ApiConfig.baseUrlFlow.collectAsState()
                val activeHostLabel = remember(activeBaseUrl) { ApiConfig.getCurrentHostDisplay() }

                TextButton(
                    onClick = { showDebugServerDialog = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "Debug Server: $activeHostLabel (Change)",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = GlassTheme.textMuted
                    )
                }

                if (showDebugServerDialog) {
                    DebugServerConfigDialog(onDismiss = { showDebugServerDialog = false })
                }
            }
        }
    }
}

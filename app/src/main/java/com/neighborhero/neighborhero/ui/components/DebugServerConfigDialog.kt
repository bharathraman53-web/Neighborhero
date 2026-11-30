package com.neighborhero.neighborhero.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neighborhero.neighborhero.BuildConfig
import com.neighborhero.neighborhero.data.network.ApiConfig
import com.neighborhero.neighborhero.data.network.NetworkClient
import com.neighborhero.neighborhero.ui.theme.GlassTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Debug-only dialog allowing demo presenters to switch between home Wi-Fi, college Wi-Fi,
 * mobile hotspot, emulator, or ADB USB addresses and immediately verify /api/health.
 * Disabled in release builds.
 */
@Composable
fun DebugServerConfigDialog(
    onDismiss: () -> Unit
) {
    if (!BuildConfig.DEBUG) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUrl by ApiConfig.baseUrlFlow.collectAsState()
    var hostInput by remember(currentUrl) { mutableStateOf(ApiConfig.getCurrentHostDisplay()) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var testSuccess by remember { mutableStateOf<Boolean?>(null) }
    var isTesting by remember { mutableStateOf(false) }

    fun saveAndOptionallyTest(newHost: String, runHealthCheck: Boolean) {
        val clean = newHost.trim()
        if (clean.isEmpty()) {
            testSuccess = false
            testStatus = "Enter a valid IPv4 host or URL."
            return
        }
        val appliedUrl = ApiConfig.setDebugServerAddress(context, clean)
        hostInput = ApiConfig.getCurrentHostDisplay()
        if (!runHealthCheck) {
            testSuccess = true
            testStatus = "Saved: ${appliedUrl ?: ApiConfig.baseUrl}"
            return
        }
        scope.launch {
            isTesting = true
            testStatus = "Testing connection..."
            testSuccess = null
            try {
                val res = withContext(Dispatchers.IO) {
                    NetworkClient.getService().checkHealth()
                }
                if (res.isSuccessful) {
                    testSuccess = true
                    testStatus = "Connected (HTTP ${res.code()}) to ${ApiConfig.getCurrentHostDisplay()}"
                } else {
                    testSuccess = false
                    testStatus = "Server responded HTTP ${res.code()} at ${ApiConfig.getCurrentHostDisplay()}"
                }
            } catch (e: Exception) {
                testSuccess = false
                testStatus = "Unreachable (${e.javaClass.simpleName}): ${e.message ?: "Check Wi-Fi/Apache"}"
            } finally {
                isTesting = false
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Wifi,
                    contentDescription = null,
                    tint = GlassTheme.accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Debug Backend Server",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = GlassTheme.textPrimary
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Active URL:\n$currentUrl",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = GlassTheme.textSecondary
                )

                OutlinedTextField(
                    value = hostInput,
                    onValueChange = {
                        hostInput = it
                        testStatus = null
                        testSuccess = null
                    },
                    label = { Text("PC LAN IP, Hotspot IP, or Host[:Port]") },
                    placeholder = { Text("e.g. 192.168.1.42 or 172.23.48.169") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Quick Presets (Debug Only):",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = GlassTheme.textPrimary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = buildList {
                        if (BuildConfig.DEFAULT_DEV_HOST.isNotBlank()) {
                            add("LAN Default" to BuildConfig.DEFAULT_DEV_HOST)
                        }
                        add("Emulator" to "10.0.2.2")
                        add("USB ADB" to "127.0.0.1")
                    }
                    presets.forEach { (label, host) ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = GlassTheme.chipBackground,
                            border = BorderStroke(1.dp, GlassTheme.chipBorder),
                            modifier = Modifier.clickable {
                                hostInput = host
                                saveAndOptionallyTest(host, runHealthCheck = false)
                            }
                        ) {
                            Text(
                                text = label,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = GlassTheme.chipText
                            )
                        }
                    }
                }

                if (testStatus != null) {
                    val color = when (testSuccess) {
                        true -> Color(0xFF10B981)
                        false -> Color(0xFFEF4444)
                        null -> GlassTheme.accent
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (testSuccess != null) {
                            Icon(
                                imageVector = if (testSuccess == true) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = testStatus!!,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                            color = color
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isTesting,
                onClick = { saveAndOptionallyTest(hostInput, runHealthCheck = true) }
            ) {
                Icon(
                    imageVector = Icons.Default.CloudDone,
                    contentDescription = null,
                    tint = GlassTheme.accent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isTesting) "Testing..." else "Save & Test",
                    color = GlassTheme.accent,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    enabled = !isTesting,
                    onClick = {
                        ApiConfig.clearDebugOverride(context)
                        hostInput = ApiConfig.getCurrentHostDisplay()
                        testSuccess = true
                        testStatus = "Reset to default: ${ApiConfig.baseUrl}"
                    }
                ) {
                    Text("Reset", color = GlassTheme.textMuted)
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = GlassTheme.textSecondary)
                }
            }
        }
    )
}

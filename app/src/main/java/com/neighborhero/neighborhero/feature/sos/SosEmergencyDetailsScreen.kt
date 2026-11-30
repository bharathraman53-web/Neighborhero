package com.neighborhero.neighborhero.feature.sos

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neighborhero.neighborhero.data.model.SosStatus
import com.neighborhero.neighborhero.data.network.SessionManager
import com.neighborhero.neighborhero.service.HelperLocationService
import com.neighborhero.neighborhero.ui.components.GlassCard
import com.neighborhero.neighborhero.ui.components.GlassFocusCard
import com.neighborhero.neighborhero.ui.components.GlassTheme
import com.neighborhero.neighborhero.ui.components.WaterScreenBackground
import com.neighborhero.neighborhero.ui.theme.LocalIsDarkTheme
import com.neighborhero.neighborhero.util.LocationHelper
import com.neighborhero.neighborhero.viewmodel.SosEmergencyViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SosEmergencyDetailsScreen(
    emergencyId: String,
    viewModel: SosEmergencyViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val currentUserId: String? = remember { SessionManager.getUserId() }

    val details by viewModel.currentEmergencyDetails.collectAsState()
    val isLoading by viewModel.isLoadingDetails.collectAsState()
    val error by viewModel.detailsError.collectAsState()
    val isActionInProgress by viewModel.isPerformingAction.collectAsState()
    val actionSuccess by viewModel.actionSuccessMessage.collectAsState()
    val actionError by viewModel.actionErrorMessage.collectAsState()
    val liveLocation by viewModel.liveLocation.collectAsState()
    val roadRoute by viewModel.roadRoute.collectAsState()
    val trackingNotice by viewModel.trackingNotice.collectAsState()
    val isConnectionInterrupted by viewModel.isConnectionInterrupted.collectAsState()
    val isServiceRunning by HelperLocationService.isRunning.collectAsState()
    val activeServiceId by HelperLocationService.activeTaskId.collectAsState()

    var hasLocationPerm by remember { mutableStateOf(LocationHelper.hasLocationPermission(context)) }
    var isGpsEnabled by remember { mutableStateOf(LocationHelper.isLocationServiceEnabled(context)) }
    var pendingOnTheWayAfterPermission by remember { mutableStateOf(false) }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPerm = granted
        isGpsEnabled = LocationHelper.isLocationServiceEnabled(context)
        if (granted && pendingOnTheWayAfterPermission) {
            pendingOnTheWayAfterPermission = false
            viewModel.markOnTheWay(context, emergencyId)
        } else if (!granted && pendingOnTheWayAfterPermission) {
            pendingOnTheWayAfterPermission = false
            Toast.makeText(
                context,
                "Location permission denied. Status updated without live GPS.",
                Toast.LENGTH_LONG
            ).show()
            viewModel.markOnTheWay(context, emergencyId)
        } else if (granted && details?.isTrackable == true && details?.respondingHelperId == currentUserId) {
            viewModel.startHelperLocationSharing(context, emergencyId)
        }
    }

    LaunchedEffect(emergencyId) {
        viewModel.loadEmergencyDetails(emergencyId)
        hasLocationPerm = LocationHelper.hasLocationPermission(context)
        isGpsEnabled = LocationHelper.isLocationServiceEnabled(context)
    }

    DisposableEffect(emergencyId) {
        viewModel.startSosPolling(emergencyId, intervalMs = 3000L)
        onDispose {
            viewModel.stopSosPolling(emergencyId)
        }
    }

    // Automatically stop foreground tracking when SOS ends or awaits confirmation
    LaunchedEffect(details?.status) {
        val st = details?.status
        if (st != null && st !in setOf(SosStatus.RESPONDING, SosStatus.ON_THE_WAY, SosStatus.ARRIVED)) {
            if (isServiceRunning && activeServiceId == emergencyId) {
                HelperLocationService.stopTracking(context)
            }
        }
    }

    LaunchedEffect(actionSuccess) {
        if (!actionSuccess.isNullOrBlank()) {
            Toast.makeText(context, actionSuccess, Toast.LENGTH_SHORT).show()
            viewModel.clearActionStatus()
            viewModel.loadEmergencyDetails(emergencyId, silent = true)
        }
    }

    LaunchedEffect(actionError) {
        if (!actionError.isNullOrBlank()) {
            Toast.makeText(context, actionError, Toast.LENGTH_LONG).show()
            viewModel.clearActionStatus()
        }
    }

    LaunchedEffect(trackingNotice) {
        if (!trackingNotice.isNullOrBlank()) {
            Toast.makeText(context, trackingNotice, Toast.LENGTH_LONG).show()
            viewModel.clearTrackingNotice()
        }
    }

    val emergency = details
    val isRequester = remember(emergency, currentUserId) {
        emergency != null && !currentUserId.isNullOrBlank() && emergency.requesterId == currentUserId
    }
    val isRespondingHelper = remember(emergency, currentUserId) {
        emergency != null && !currentUserId.isNullOrBlank() && emergency.respondingHelperId == currentUserId
    }
    val isSharingThisSos = isServiceRunning && activeServiceId == emergencyId

    WaterScreenBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (isRequester) "Live SOS Tracking" else "SOS Emergency Details",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            viewModel.loadEmergencyDetails(emergencyId, silent = true)
                            viewModel.fetchSosLiveLocation(emergencyId)
                        }) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh",
                                tint = Color.White
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { paddingValues ->
            if (isLoading && emergency == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Color.White)
                }
            } else if (emergency == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = error ?: "Emergency alert not found",
                            color = GlassTheme.textPrimary,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { viewModel.loadEmergencyDetails(emergencyId) }) {
                            Text("Retry")
                        }
                    }
                }
            } else if (isRequester) {
                // Seamless Requester Tracking View even when deep-linked through details route
                SOSTrackingContent(
                    emergency = emergency,
                    liveLocation = liveLocation,
                    roadRoute = roadRoute,
                    isRequester = true,
                    isActionInProgress = isActionInProgress,
                    isConnectionInterrupted = isConnectionInterrupted,
                    paddingValues = paddingValues,
                    onConfirmCompletion = { viewModel.confirmCompletion(emergency.id) },
                    onReportProblem = { reason -> viewModel.reportProblem(emergency.id, reason) },
                    onCancelSos = { viewModel.cancelEmergency(context, emergency.id) },
                    onRefresh = {
                        viewModel.loadEmergencyDetails(emergency.id, silent = true)
                        viewModel.fetchSosLiveLocation(emergency.id)
                    }
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(paddingValues)
                        .padding(horizontal = 16.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (isConnectionInterrupted) {
                        ConnectionInterruptedBanner()
                    }
                    // 1. Status Banner Card
                    val (statusColor, statusBg, statusTitle, statusSub) = when (emergency.status) {
                        SosStatus.ACTIVE -> Quadruple(
                            Color(0xFFDC2626),
                            if (isDark) Color(0xFF451A1A) else Color(0xFFFEF2F2),
                            "URGENT SOS ALERT — Needs Immediate Help",
                            "A neighbor within 5 km requested urgent assistance."
                        )
                        SosStatus.RESPONDING -> Quadruple(
                            Color(0xFF0284C7),
                            if (isDark) Color(0xFF0C4A6E) else Color(0xFFE0F2FE),
                            if (isRespondingHelper) "YOU CLAIMED THIS SOS" else "CLAIMED BY ANOTHER HELPER",
                            if (isRespondingHelper) "Tap \"I'm on My Way\" when you start travelling to the requester." else "${emergency.respondingHelperName ?: "Another helper"} is already responding."
                        )
                        SosStatus.ON_THE_WAY -> Quadruple(
                            Color(0xFF0D9488),
                            if (isDark) Color(0xFF134E4A) else Color(0xFFCCFBF1),
                            "ON THE WAY — Live Tracking Active",
                            if (isRespondingHelper) "Requester can see your live arrival progress. Tap \"I've Arrived\" upon reaching." else "${emergency.respondingHelperName ?: "Helper"} is on the way."
                        )
                        SosStatus.ARRIVED -> Quadruple(
                            Color(0xFF16A34A),
                            if (isDark) Color(0xFF14532D) else Color(0xFFDCFCE7),
                            "ARRIVED AT LOCATION",
                            if (isRespondingHelper) "You marked yourself as arrived. Tap \"Mark as Completed\" once you finish helping." else "${emergency.respondingHelperName ?: "Helper"} has arrived."
                        )
                        SosStatus.HELP_COMPLETED_PENDING_CONFIRMATION -> Quadruple(
                            Color(0xFFD97706),
                            if (isDark) Color(0xFF451A03) else Color(0xFFFEF3C7),
                            "AWAITING REQUESTER CONFIRMATION",
                            "You marked this SOS as completed. Waiting for ${emergency.requesterName} to confirm help received."
                        )
                        SosStatus.COMPLETED, SosStatus.RESOLVED -> Quadruple(
                            Color(0xFF2563EB),
                            if (isDark) Color(0xFF1E3A8A) else Color(0xFFEFF6FF),
                            "HELP COMPLETED & CONFIRMED",
                            "The requester confirmed completion. Thank you for helping!"
                        )
                        SosStatus.REPORTED -> Quadruple(
                            Color(0xFFEA580C),
                            if (isDark) Color(0xFF431407) else Color(0xFFFFEDD5),
                            "ISSUE REPORTED BY REQUESTER",
                            emergency.problemReason ?: "An issue was reported for this emergency."
                        )
                        SosStatus.CANCELLED -> Quadruple(
                            Color(0xFF64748B),
                            if (isDark) Color(0xFF1E293B) else Color(0xFFF8FAFC),
                            "ALERT CANCELLED",
                            "This SOS alert was cancelled by the requester."
                        )
                        SosStatus.EXPIRED -> Quadruple(
                            Color(0xFF64748B),
                            if (isDark) Color(0xFF1E293B) else Color(0xFFF8FAFC),
                            "ALERT EXPIRED",
                            "This SOS alert expired because no helper accepted it in time."
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(4.dp, RoundedCornerShape(18.dp)),
                        shape = RoundedCornerShape(18.dp),
                        color = statusBg,
                        border = BorderStroke(1.5.dp, statusColor)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(statusColor, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (emergency.status) {
                                        SosStatus.ACTIVE -> Icons.Default.Warning
                                        SosStatus.ON_THE_WAY, SosStatus.RESPONDING -> Icons.Default.Directions
                                        SosStatus.REPORTED -> Icons.Default.ReportProblem
                                        else -> Icons.Default.CheckCircle
                                    },
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = statusTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.5.sp,
                                        color = statusColor
                                    )
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = statusSub,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = 12.sp,
                                        color = GlassTheme.textPrimary
                                    )
                                )
                            }
                        }
                    }

                    // 2. Helper Live Map Card (shows requester pin + live route when helper is assigned)
                    if (emergency.status == SosStatus.ACTIVE || isRespondingHelper) {
                        SosLiveMapCard(
                            emergency = emergency,
                            liveLocation = liveLocation,
                            roadRoute = roadRoute,
                            onRefresh = {
                                viewModel.loadEmergencyDetails(emergency.id, silent = true)
                                viewModel.fetchSosLiveLocation(emergency.id)
                            }
                        )
                    }

                    // 3. Helper GPS Sharing Status Control (only for assigned helper while SOS is trackable)
                    if (isRespondingHelper && emergency.status in setOf(SosStatus.RESPONDING, SosStatus.ON_THE_WAY, SosStatus.ARRIVED)) {
                        GlassFocusCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = Icons.Default.GpsFixed,
                                        contentDescription = null,
                                        tint = if (isSharingThisSos) Color(0xFF10B981) else Color(0xFFF59E0B)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = if (isSharingThisSos) "Live GPS Sharing Active" else "Live GPS Sharing Paused",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontWeight = FontWeight.Bold,
                                                color = GlassTheme.textPrimary
                                            )
                                        )
                                        Text(
                                            text = when {
                                                !hasLocationPerm -> "Location permission needed to share live coordinates."
                                                !isGpsEnabled -> "GPS is turned off on your phone."
                                                isSharingThisSos -> "Sharing foreground location with requester."
                                                else -> "Tap Start Sharing or \"I'm on My Way\" to begin."
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(color = GlassTheme.textSecondary)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!hasLocationPerm) {
                                    Button(
                                        onClick = {
                                            locationPermissionLauncher.launch(
                                                arrayOf(
                                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                                )
                                            )
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Allow Location", color = Color.White)
                                    }
                                } else if (!isGpsEnabled) {
                                    Button(
                                        onClick = {
                                            LocationHelper.openLocationSettings(context)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Enable GPS", color = Color.White)
                                    }
                                } else if (!isSharingThisSos) {
                                    OutlinedButton(
                                        onClick = {
                                            hasLocationPerm = LocationHelper.hasLocationPermission(context)
                                            isGpsEnabled = LocationHelper.isLocationServiceEnabled(context)
                                            viewModel.startHelperLocationSharing(context, emergencyId)
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Start Live GPS")
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { viewModel.stopHelperLocationSharing(context, emergencyId) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Pause GPS")
                                    }
                                }
                            }
                        }
                    }

                    // 4. Emergency Situation & Requester Card
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Emergency Description",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = GlassTheme.textSecondary
                            )
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = emergency.description,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = GlassTheme.textPrimary
                            )
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = GlassTheme.cardBorder.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(14.dp))

                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Requester Location",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = GlassTheme.textSecondary
                                    )
                                )
                                Text(
                                    text = emergency.address,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Medium,
                                        color = GlassTheme.textPrimary
                                    )
                                )
                                Text(
                                    text = "Coordinates: ${String.format("%.4f", emergency.latitude)}, ${String.format("%.4f", emergency.longitude)}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = GlassTheme.textSecondary)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = GlassTheme.cardBorder.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(14.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .background(Color(0xFF38BDF8).copy(alpha = 0.2f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Requester",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = GlassTheme.textSecondary
                                    )
                                )
                                Text(
                                    text = emergency.requesterName,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = GlassTheme.textPrimary
                                    )
                                )
                            }

                            if (!emergency.requesterPhone.isNullOrBlank()) {
                                IconButton(onClick = {
                                    try {
                                        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${emergency.requesterPhone}"))
                                        context.startActivity(dialIntent)
                                    } catch (_: Exception) {}
                                }) {
                                    Icon(
                                        imageVector = Icons.Default.Call,
                                        contentDescription = "Call Requester",
                                        tint = Color(0xFF16A34A)
                                    )
                                }
                            }
                        }
                    }

                    // 5. Helper Workflow Actions (Strictly Role-Guarded)
                    if (emergency.status == SosStatus.ACTIVE) {
                        Button(
                            onClick = { viewModel.respondToEmergency(emergencyId) },
                            enabled = !isActionInProgress,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                        ) {
                            if (isActionInProgress) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
                            } else {
                                Icon(Icons.Default.Directions, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "I'm Responding (Accept SOS)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    if (isRespondingHelper) {
                        if (emergency.status == SosStatus.RESPONDING) {
                            Button(
                                onClick = {
                                    if (!LocationHelper.hasLocationPermission(context)) {
                                        pendingOnTheWayAfterPermission = true
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    } else {
                                        viewModel.markOnTheWay(context, emergencyId)
                                    }
                                },
                                enabled = !isActionInProgress,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0D9488)),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                            ) {
                                if (isActionInProgress) {
                                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
                                } else {
                                    Icon(Icons.AutoMirrored.Filled.DirectionsRun, contentDescription = null, tint = Color.White)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "I'm on My Way",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        if (emergency.status in setOf(SosStatus.RESPONDING, SosStatus.ON_THE_WAY)) {
                            Button(
                                onClick = { viewModel.markArrived(emergencyId) },
                                enabled = !isActionInProgress,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                            ) {
                                Icon(Icons.Default.WhereToVote, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "I've Arrived",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = Color.White
                                )
                            }
                        }

                        if (emergency.status in setOf(SosStatus.RESPONDING, SosStatus.ON_THE_WAY, SosStatus.ARRIVED)) {
                            Button(
                                onClick = { viewModel.completeEmergency(context, emergencyId) },
                                enabled = !isActionInProgress,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Mark as Completed",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

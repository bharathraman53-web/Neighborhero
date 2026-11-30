package com.neighborhero.neighborhero.feature.sos

import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.view.MotionEvent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.neighborhero.neighborhero.data.model.SosEmergency
import com.neighborhero.neighborhero.data.model.SosStatus
import com.neighborhero.neighborhero.data.network.RoadRouteResult
import com.neighborhero.neighborhero.data.network.RoadRoutingService
import com.neighborhero.neighborhero.data.network.SessionManager
import com.neighborhero.neighborhero.data.network.dto.SosLiveLocationDto
import com.neighborhero.neighborhero.feature.task.createHelperMarkerDrawable
import com.neighborhero.neighborhero.feature.task.createRequesterMarkerDrawable
import com.neighborhero.neighborhero.ui.components.GlassCard
import com.neighborhero.neighborhero.ui.components.GlassFocusCard
import com.neighborhero.neighborhero.ui.components.GlassTheme
import com.neighborhero.neighborhero.ui.components.NetworkImage
import com.neighborhero.neighborhero.ui.components.WaterScreenBackground
import com.neighborhero.neighborhero.ui.theme.LocalIsDarkTheme
import com.neighborhero.neighborhero.viewmodel.SosEmergencyViewModel
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.TilesOverlay
import java.util.Locale

internal fun isSosRequesterUser(currentUserId: String?, emergency: SosEmergency): Boolean {
    return !currentUserId.isNullOrBlank() && emergency.requesterId == currentUserId
}

internal data class SosReportDialogState(
    val isVisible: Boolean = false,
    val reasonText: String = "",
    val hasSubmitted: Boolean = false
) {
    fun open(): SosReportDialogState = copy(isVisible = true, reasonText = "")
    fun updateReason(text: String): SosReportDialogState = copy(reasonText = text)
    fun dismiss(): SosReportDialogState = copy(isVisible = false, reasonText = "")
    fun submit(isActionInProgress: Boolean): Pair<SosReportDialogState, String?> {
        val cleaned = reasonText.trim()
        if (cleaned.isEmpty() || isActionInProgress || hasSubmitted) {
            return this to null
        }
        return SosReportDialogState(isVisible = false, reasonText = "", hasSubmitted = true) to cleaned
    }
}

@Composable
fun ConnectionInterruptedBanner() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFFEF3C7),
        border = BorderStroke(1.dp, Color(0xFFD97706))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.WifiOff,
                contentDescription = null,
                tint = Color(0xFFB45309),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = "Connection interrupted. Reconnecting...",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF92400E)
                )
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SOSTrackingScreen(
    emergencyId: String,
    viewModel: SosEmergencyViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val currentUserId = remember { SessionManager.getUserId() }

    val details by viewModel.currentEmergencyDetails.collectAsState()
    val isLoading by viewModel.isLoadingDetails.collectAsState()
    val error by viewModel.detailsError.collectAsState()
    val isActionInProgress by viewModel.isPerformingAction.collectAsState()
    val actionSuccess by viewModel.actionSuccessMessage.collectAsState()
    val actionError by viewModel.actionErrorMessage.collectAsState()
    val liveLocation by viewModel.liveLocation.collectAsState()
    val roadRoute by viewModel.roadRoute.collectAsState()
    val isConnectionInterrupted by viewModel.isConnectionInterrupted.collectAsState()

    LaunchedEffect(emergencyId) {
        viewModel.loadEmergencyDetails(emergencyId)
    }

    DisposableEffect(emergencyId) {
        viewModel.startSosPolling(emergencyId, intervalMs = 3000L)
        onDispose {
            viewModel.stopSosPolling(emergencyId)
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

    WaterScreenBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "Live SOS Tracking",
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
                                contentDescription = "Refresh SOS",
                                tint = Color.White
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            }
        ) { paddingValues ->
            val emergency = details
            when {
                isLoading && emergency == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = Color.White)
                    }
                }
                emergency == null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(paddingValues)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = error ?: "Unable to load SOS emergency details.",
                                color = GlassTheme.textPrimary,
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(onClick = { viewModel.loadEmergencyDetails(emergencyId) }) {
                                Text("Retry")
                            }
                        }
                    }
                }
                else -> {
                    val isRequester = isSosRequesterUser(currentUserId, emergency)
                    SOSTrackingContent(
                        emergency = emergency,
                        liveLocation = liveLocation,
                        roadRoute = roadRoute,
                        isRequester = isRequester,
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
                }
            }
        }
    }
}

@Composable
fun SOSTrackingContent(
    emergency: SosEmergency,
    liveLocation: SosLiveLocationDto?,
    roadRoute: RoadRouteResult?,
    isRequester: Boolean,
    isActionInProgress: Boolean,
    paddingValues: PaddingValues,
    onConfirmCompletion: () -> Unit,
    onReportProblem: (String) -> Unit,
    onCancelSos: () -> Unit,
    onRefresh: () -> Unit,
    isConnectionInterrupted: Boolean = false
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current

    var showCancelDialog by remember { mutableStateOf(false) }
    var reportDialogState by remember(emergency.id, emergency.status) { mutableStateOf(SosReportDialogState()) }

    val banner = remember(emergency, isDark) {
        when (emergency.status) {
            SosStatus.ACTIVE -> StatusBannerStyle(
                accent = Color(0xFFDC2626),
                background = if (isDark) Color(0xFF451A1A) else Color(0xFFFEF2F2),
                title = "SOS Request Sent — Awaiting Helper",
                subtitle = if (emergency.notifiedHelpersCount > 0) {
                    "Alert delivered to ${emergency.notifiedHelpersCount} verified nearby helpers within 5 km. Waiting for a helper to respond."
                } else {
                    "Your SOS alert is active and searching for verified nearby helpers within 5 km."
                },
                icon = Icons.Default.Warning
            )
            SosStatus.RESPONDING -> StatusBannerStyle(
                accent = Color(0xFF0284C7),
                background = if (isDark) Color(0xFF0C4A6E) else Color(0xFFE0F2FE),
                title = "Helper Assigned!",
                subtitle = "${emergency.respondingHelperName ?: "A verified helper"} accepted your SOS and is preparing to head over.",
                icon = Icons.Default.VerifiedUser
            )
            SosStatus.ON_THE_WAY -> StatusBannerStyle(
                accent = Color(0xFF0D9488),
                background = if (isDark) Color(0xFF134E4A) else Color(0xFFCCFBF1),
                title = "Your helper is on the way!",
                subtitle = "${emergency.respondingHelperName ?: "Your helper"} is travelling to your location now.",
                icon = Icons.Default.Directions
            )
            SosStatus.ARRIVED -> StatusBannerStyle(
                accent = Color(0xFF16A34A),
                background = if (isDark) Color(0xFF14532D) else Color(0xFFDCFCE7),
                title = "Your helper has arrived!",
                subtitle = "${emergency.respondingHelperName ?: "Your helper"} is at your emergency location.",
                icon = Icons.Default.WhereToVote
            )
            SosStatus.HELP_COMPLETED_PENDING_CONFIRMATION -> StatusBannerStyle(
                accent = Color(0xFFD97706),
                background = if (isDark) Color(0xFF451A03) else Color(0xFFFEF3C7),
                title = "Did the helper successfully help you?",
                subtitle = "${emergency.respondingHelperName ?: "Your helper"} marked this SOS help as completed. Please confirm below.",
                icon = Icons.Default.TaskAlt
            )
            SosStatus.COMPLETED, SosStatus.RESOLVED -> StatusBannerStyle(
                accent = Color(0xFF2563EB),
                background = if (isDark) Color(0xFF1E3A8A) else Color(0xFFEFF6FF),
                title = "Help Completed & Confirmed",
                subtitle = "This SOS emergency has been safely completed. All live location sharing has stopped.",
                icon = Icons.Default.CheckCircle
            )
            SosStatus.REPORTED -> StatusBannerStyle(
                accent = Color(0xFFEA580C),
                background = if (isDark) Color(0xFF431407) else Color(0xFFFFEDD5),
                title = "Issue Reported — Safety Follow-Up",
                subtitle = emergency.problemReason?.takeIf { it.isNotBlank() }
                    ?: "Your issue report was saved and live location sharing has stopped.",
                icon = Icons.Default.ReportProblem
            )
            SosStatus.CANCELLED -> StatusBannerStyle(
                accent = Color(0xFF64748B),
                background = if (isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9),
                title = "SOS Alert Cancelled",
                subtitle = "This emergency alert was cancelled. Location updates have stopped.",
                icon = Icons.Default.Cancel
            )
            SosStatus.EXPIRED -> StatusBannerStyle(
                accent = Color(0xFF64748B),
                background = if (isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9),
                title = "SOS Alert Expired",
                subtitle = "No helper accepted this SOS alert before the expiration window ended.",
                icon = Icons.Default.HourglassEmpty
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(paddingValues)
            .padding(horizontal = 16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(modifier = Modifier.height(2.dp))

        if (isConnectionInterrupted) {
            ConnectionInterruptedBanner()
        }

        // 1. Top Status Banner
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(4.dp, RoundedCornerShape(20.dp)),
            shape = RoundedCornerShape(20.dp),
            color = banner.background,
            border = BorderStroke(1.5.dp, banner.accent)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(banner.accent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = banner.icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = banner.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.5.sp,
                            color = banner.accent
                        )
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = banner.subtitle,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            color = GlassTheme.textPrimary
                        )
                    )
                }
            }
        }

        // 2. Requester Completion Confirmation Card (when helper marked completed)
        if (emergency.status == SosStatus.HELP_COMPLETED_PENDING_CONFIRMATION && isRequester) {
            GlassFocusCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp)
            ) {
                Text(
                    text = "Did the helper successfully help you?",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = GlassTheme.textPrimary
                    )
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Confirm only if you are safe and have received the assistance you needed.",
                    style = MaterialTheme.typography.bodySmall.copy(color = GlassTheme.textSecondary)
                )
                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onConfirmCompletion,
                    enabled = !isActionInProgress,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    if (isActionInProgress) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp))
                    } else {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Confirm Help Received",
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = {
                        reportDialogState = reportDialogState.open()
                    },
                    enabled = !isActionInProgress && !reportDialogState.hasSubmitted,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                    border = BorderStroke(1.dp, Color(0xFFDC2626)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Default.ReportProblem, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Report a Problem",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 3. Live Map (OpenStreetMap via osmdroid)
        SosLiveMapCard(
            emergency = emergency,
            liveLocation = liveLocation,
            roadRoute = roadRoute,
            onRefresh = onRefresh
        )

        // 4. Assigned Helper Profile Card (if helper has accepted)
        if (!emergency.respondingHelperId.isNullOrBlank()) {
            GlassFocusCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp)
            ) {
                val helperName = emergency.respondingHelperName ?: "Assigned Helper"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(GlassTheme.accent.copy(alpha = 0.16f))
                            .border(1.5.dp, GlassTheme.cardBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!emergency.respondingHelperAvatar.isNullOrBlank()) {
                            NetworkImage(
                                url = emergency.respondingHelperAvatar,
                                modifier = Modifier.fillMaxSize(),
                                contentDescription = helperName
                            ) {
                                Text(
                                    text = helperName.take(1).uppercase(),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = GlassTheme.accent
                                )
                            }
                        } else {
                            Text(
                                text = helperName.take(1).uppercase(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = GlassTheme.accent
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = helperName,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = GlassTheme.textPrimary
                            )
                        )
                        Text(
                            text = statusLabelForHelper(emergency.status),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF0284C7)
                            )
                        )
                        val distKm = liveLocation?.distanceKm
                        val etaMin = liveLocation?.etaMinutes
                        if (liveLocation?.isStale == true && emergency.isTrackable) {
                            Text(
                                text = "Waiting for helper's latest location...",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Medium,
                                    color = Color(0xFFD97706)
                                )
                            )
                        } else if (liveLocation?.isActive == true && liveLocation.isStale.not() && distKm != null) {
                            val distText = if (distKm < 0.1) "< 100 m away" else String.format(Locale.US, "%.2f km away", distKm)
                            val etaText = if (etaMin != null && etaMin > 0) " • ETA ~$etaMin min" else ""
                            Text(
                                text = "$distText$etaText",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Medium,
                                    color = GlassTheme.textSecondary
                                )
                            )
                        }
                    }

                    if (!emergency.respondingHelperPhone.isNullOrBlank()) {
                        IconButton(
                            onClick = {
                                try {
                                    context.startActivity(
                                        Intent(Intent.ACTION_DIAL, Uri.parse("tel:${emergency.respondingHelperPhone}"))
                                    )
                                } catch (_: Exception) {}
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Call,
                                contentDescription = "Call Helper",
                                tint = Color(0xFF16A34A)
                            )
                        }
                    }
                }
            }
        }

        // 5. Progress Timeline
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "SOS Progress Timeline",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = GlassTheme.textPrimary
                )
            )
            Spacer(modifier = Modifier.height(12.dp))

            val steps = listOf(
                TimelineStep(
                    title = "SOS Alert Sent",
                    subtitle = emergency.createdAt ?: "Alert broadcasted to nearby verified helpers",
                    isDone = true,
                    isCurrent = emergency.status == SosStatus.ACTIVE
                ),
                TimelineStep(
                    title = "Helper Accepted",
                    subtitle = emergency.respondingAt ?: if (emergency.respondingHelperName != null) "${emergency.respondingHelperName} claimed your SOS" else "Waiting for helper acceptance",
                    isDone = emergency.status != SosStatus.ACTIVE && emergency.respondingHelperId != null,
                    isCurrent = emergency.status == SosStatus.RESPONDING
                ),
                TimelineStep(
                    title = "Helper On The Way",
                    subtitle = emergency.onTheWayAt ?: "Helper travelling toward your location",
                    isDone = emergency.status in setOf(
                        SosStatus.ON_THE_WAY,
                        SosStatus.ARRIVED,
                        SosStatus.HELP_COMPLETED_PENDING_CONFIRMATION,
                        SosStatus.COMPLETED,
                        SosStatus.RESOLVED
                    ),
                    isCurrent = emergency.status == SosStatus.ON_THE_WAY
                ),
                TimelineStep(
                    title = "Helper Arrived",
                    subtitle = emergency.arrivedAt ?: "Helper reached emergency location",
                    isDone = emergency.status in setOf(
                        SosStatus.ARRIVED,
                        SosStatus.HELP_COMPLETED_PENDING_CONFIRMATION,
                        SosStatus.COMPLETED,
                        SosStatus.RESOLVED
                    ),
                    isCurrent = emergency.status == SosStatus.ARRIVED
                ),
                TimelineStep(
                    title = "Help Marked Completed",
                    subtitle = emergency.helperCompletedAt ?: "Helper finished providing assistance",
                    isDone = emergency.status in setOf(
                        SosStatus.HELP_COMPLETED_PENDING_CONFIRMATION,
                        SosStatus.COMPLETED,
                        SosStatus.RESOLVED
                    ),
                    isCurrent = emergency.status == SosStatus.HELP_COMPLETED_PENDING_CONFIRMATION
                ),
                TimelineStep(
                    title = "Confirmed Received",
                    subtitle = emergency.requesterConfirmedAt ?: emergency.resolvedAt ?: "Requester confirmed safe completion",
                    isDone = emergency.status in setOf(SosStatus.COMPLETED, SosStatus.RESOLVED),
                    isCurrent = emergency.status in setOf(SosStatus.COMPLETED, SosStatus.RESOLVED)
                )
            )

            steps.forEachIndexed { idx, step ->
                SosTimelineRow(step = step, isLast = idx == steps.lastIndex)
            }
        }

        // 6. Emergency Summary Card
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Emergency Details",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = GlassTheme.textSecondary
                )
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = emergency.description,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.SemiBold,
                    color = GlassTheme.textPrimary
                )
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Location: ${emergency.address}",
                style = MaterialTheme.typography.bodySmall.copy(color = GlassTheme.textSecondary)
            )
            Text(
                text = String.format(Locale.US, "GPS: %.4f, %.4f", emergency.latitude, emergency.longitude),
                style = MaterialTheme.typography.labelSmall.copy(color = GlassTheme.textSecondary)
            )
        }

        // 7. Cancel SOS button (Requester only, while trackable)
        if (isRequester && emergency.isTrackable) {
            OutlinedButton(
                onClick = { showCancelDialog = true },
                enabled = !isActionInProgress,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                border = BorderStroke(1.dp, Color(0xFFEF4444)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Default.Close, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(text = "Cancel SOS Alert", fontWeight = FontWeight.SemiBold)
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text("Cancel SOS Emergency?") },
            text = { Text("Are you sure you want to cancel this SOS alert? Location updates and notifications for this SOS will stop immediately.") },
            confirmButton = {
                Button(
                    onClick = {
                        showCancelDialog = false
                        onCancelSos()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Yes, Cancel SOS", color = Color.White)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showCancelDialog = false }) {
                    Text("Keep Active")
                }
            }
        )
    }

    if (reportDialogState.isVisible) {
        AlertDialog(
            onDismissRequest = {
                reportDialogState = reportDialogState.dismiss()
            },
            title = { Text("Report a Problem") },
            text = {
                Column {
                    Text("Please explain what went wrong so NeighborHero can follow up. This SOS will not be marked completed.")
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = reportDialogState.reasonText,
                        onValueChange = { reportDialogState = reportDialogState.updateReason(it) },
                        label = { Text("Describe the issue") },
                        placeholder = { Text("e.g. Helper did not arrive / still need help") },
                        minLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val (nextState, submittedReason) = reportDialogState.submit(isActionInProgress)
                        reportDialogState = nextState
                        if (submittedReason != null) {
                            onReportProblem(submittedReason)
                        }
                    },
                    enabled = reportDialogState.reasonText.trim().isNotEmpty() && !isActionInProgress && !reportDialogState.hasSubmitted,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Submit Report", color = Color.White)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = {
                    reportDialogState = reportDialogState.dismiss()
                }) {
                    Text("Back")
                }
            }
        )
    }
}

@Composable
fun SosLiveMapCard(
    emergency: SosEmergency,
    liveLocation: SosLiveLocationDto?,
    roadRoute: RoadRouteResult?,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val reqLat = emergency.latitude
    val reqLng = emergency.longitude
    val helperLat = liveLocation?.latitude
    val helperLng = liveLocation?.longitude
    val isLocationStale = liveLocation?.isStale == true
    val isHelperLive = liveLocation?.isActive == true && !isLocationStale && helperLat != null && helperLng != null && emergency.isTrackable
    val helperName = emergency.respondingHelperName ?: liveLocation?.helperName ?: "Helper"

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var requesterMarker by remember { mutableStateOf<Marker?>(null) }
    var helperMarker by remember { mutableStateOf<Marker?>(null) }
    var routePolyline by remember { mutableStateOf<Polyline?>(null) }
    var hasCenteredHelper by remember { mutableStateOf(false) }

    val remainingRoutePoints = remember(roadRoute, helperLat, helperLng) {
        if (roadRoute != null && roadRoute.points.isNotEmpty() && helperLat != null && helperLng != null) {
            RoadRoutingService.trimRemainingRoadRoute(GeoPoint(helperLat, helperLng), roadRoute.points)
        } else {
            emptyList()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapViewRef?.onResume()
                Lifecycle.Event.ON_PAUSE -> mapViewRef?.onPause()
                Lifecycle.Event.ON_DESTROY -> {
                    mapViewRef?.onDetach()
                    mapViewRef = null
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapViewRef?.onPause()
            mapViewRef?.onDetach()
            mapViewRef = null
        }
    }

    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(if (isHelperLive) Color(0xFF10B981) else Color(0xFF0284C7))
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        isHelperLive -> "Live Map • Helper GPS Active"
                        isLocationStale && emergency.isTrackable -> "Waiting for helper's latest location..."
                        emergency.isTrackable && emergency.respondingHelperId != null -> "Live Map • Waiting for Helper GPS"
                        emergency.isTrackable -> "Emergency Location Map"
                        else -> "Location Sharing Stopped"
                    },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.Bold,
                        color = GlassTheme.textPrimary
                    )
                )
            }

            IconButton(
                onClick = {
                    val map = mapViewRef
                    if (map != null) {
                        if (isHelperLive && helperLat != null && helperLng != null) {
                            val minLat = minOf(reqLat, helperLat)
                            val maxLat = maxOf(reqLat, helperLat)
                            val minLng = minOf(reqLng, helperLng)
                            val maxLng = maxOf(reqLng, helperLng)
                            val padLat = maxOf((maxLat - minLat) * 0.35, 0.004)
                            val padLng = maxOf((maxLng - minLng) * 0.35, 0.004)
                            map.zoomToBoundingBox(BoundingBox(maxLat + padLat, maxLng + padLng, minLat - padLat, minLng - padLng), true, 100)
                        } else {
                            map.controller.animateTo(GeoPoint(reqLat, reqLng))
                            map.controller.setZoom(16.5)
                        }
                    }
                    onRefresh()
                },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.MyLocation,
                    contentDescription = "Center Map",
                    tint = GlassTheme.accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(310.dp)
                .clip(RoundedCornerShape(18.dp))
        ) {
            AndroidView(
                factory = { ctx ->
                    MapView(ctx).apply {
                        setTileSource(TileSourceFactory.MAPNIK)
                        setMultiTouchControls(true)
                        zoomController.setVisibility(org.osmdroid.views.CustomZoomButtonsController.Visibility.NEVER)
                        isTilesScaledToDpi = false
                        setTilesScaleFactor(1.0f)
                        minZoomLevel = 4.0
                        maxZoomLevel = 20.0

                        setOnTouchListener { v, event ->
                            when (event.action) {
                                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                                    v.parent?.requestDisallowInterceptTouchEvent(true)
                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                                    v.parent?.requestDisallowInterceptTouchEvent(false)
                            }
                            false
                        }

                        overlayManager.tilesOverlay.apply {
                            setLoadingBackgroundColor(if (isDark) 0xFF0F172A.toInt() else 0xFFF8FAFC.toInt())
                            setLoadingLineColor(android.graphics.Color.TRANSPARENT)
                            setColorFilter(if (isDark) TilesOverlay.INVERT_COLORS else null)
                        }

                        val reqPin = Marker(this).apply {
                            position = GeoPoint(reqLat, reqLng)
                            title = emergency.requesterName
                            val (drawable, ax, ay) = createRequesterMarkerDrawable(ctx, emergency.address)
                            icon = drawable
                            setAnchor(ax, ay)
                            infoWindow = null
                        }
                        overlays.add(reqPin)
                        requesterMarker = reqPin

                        controller.setCenter(GeoPoint(reqLat, reqLng))
                        controller.setZoom(16.0)
                        mapViewRef = this
                    }
                },
                update = { map ->
                    map.overlayManager.tilesOverlay.setColorFilter(if (isDark) TilesOverlay.INVERT_COLORS else null)
                    requesterMarker?.position = GeoPoint(reqLat, reqLng)

                    if (isHelperLive && helperLat != null && helperLng != null) {
                        val helperGeo = GeoPoint(helperLat, helperLng)
                        val existing = helperMarker
                        if (existing == null) {
                            val pin = Marker(map).apply {
                                position = helperGeo
                                title = "$helperName (Helper)"
                                val (drawable, ax, ay) = createHelperMarkerDrawable(context, helperName)
                                icon = drawable
                                setAnchor(ax, ay)
                                infoWindow = null
                            }
                            map.overlays.add(pin)
                            helperMarker = pin
                        } else {
                            existing.position = helperGeo
                            if (!map.overlays.contains(existing)) {
                                map.overlays.add(existing)
                            }
                        }

                        val existingPoly = routePolyline
                        if (remainingRoutePoints.isNotEmpty()) {
                            if (existingPoly == null) {
                                val poly = Polyline(map).apply {
                                    outlinePaint.color = android.graphics.Color.parseColor("#0284C7")
                                    outlinePaint.strokeWidth = 6f * context.resources.displayMetrics.density
                                    outlinePaint.strokeCap = Paint.Cap.ROUND
                                    outlinePaint.strokeJoin = Paint.Join.ROUND
                                    setPoints(remainingRoutePoints)
                                }
                                map.overlays.add(poly)
                                routePolyline = poly
                            } else {
                                existingPoly.setPoints(remainingRoutePoints)
                            }
                        } else if (existingPoly != null) {
                            map.overlays.remove(existingPoly)
                            routePolyline = null
                        }

                        if (!hasCenteredHelper && map.isLayoutOccurred) {
                            val minLat = minOf(reqLat, helperLat)
                            val maxLat = maxOf(reqLat, helperLat)
                            val minLng = minOf(reqLng, helperLng)
                            val maxLng = maxOf(reqLng, helperLng)
                            val padLat = maxOf((maxLat - minLat) * 0.35, 0.004)
                            val padLng = maxOf((maxLng - minLng) * 0.35, 0.004)
                            map.zoomToBoundingBox(BoundingBox(maxLat + padLat, maxLng + padLng, minLat - padLat, minLng - padLng), true, 100)
                            hasCenteredHelper = true
                        }
                    } else {
                        helperMarker?.let { map.overlays.remove(it) }
                        helperMarker = null
                        routePolyline?.let { map.overlays.remove(it) }
                        routePolyline = null
                    }
                    map.invalidate()
                },
                modifier = Modifier.fillMaxSize()
            )

            // Status overlay pill inside map
            if (!isHelperLive && emergency.isTrackable && emergency.respondingHelperId != null) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(10.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xCC0F172A)
                ) {
                    Text(
                        text = if (isLocationStale) {
                            "Waiting for helper's latest location..."
                        } else {
                            liveLocation?.message ?: "Waiting for helper to share live GPS coordinates..."
                        },
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        if (!liveLocation?.updatedAt.isNullOrBlank() && (isHelperLive || isLocationStale)) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isLocationStale && helperLat != null && helperLng != null) {
                    String.format(
                        Locale.US,
                        "Last known position (%.4f, %.4f) at %s — waiting for fresh GPS update",
                        helperLat,
                        helperLng,
                        liveLocation?.updatedAt
                    )
                } else {
                    "Last location update: ${liveLocation?.updatedAt}"
                },
                style = MaterialTheme.typography.labelSmall.copy(color = GlassTheme.textSecondary)
            )
        }
    }
}

private data class StatusBannerStyle(
    val accent: Color,
    val background: Color,
    val title: String,
    val subtitle: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

private data class TimelineStep(
    val title: String,
    val subtitle: String,
    val isDone: Boolean,
    val isCurrent: Boolean
)

@Composable
private fun SosTimelineRow(step: TimelineStep, isLast: Boolean) {
    val dotColor = when {
        step.isCurrent -> Color(0xFF0284C7)
        step.isDone -> Color(0xFF16A34A)
        else -> Color(0xFF94A3B8).copy(alpha = 0.5f)
    }

    Row(modifier = Modifier.fillMaxWidth()) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(dotColor)
                    .border(
                        width = if (step.isCurrent) 2.5.dp else 0.dp,
                        color = Color(0xFF38BDF8),
                        shape = CircleShape
                    )
            )
            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(30.dp)
                        .background(if (step.isDone) Color(0xFF16A34A).copy(alpha = 0.45f) else Color(0xFF94A3B8).copy(alpha = 0.25f))
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.padding(bottom = if (isLast) 0.dp else 10.dp)) {
            Text(
                text = step.title,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (step.isCurrent || step.isDone) FontWeight.Bold else FontWeight.Medium,
                    color = if (step.isDone || step.isCurrent) GlassTheme.textPrimary else GlassTheme.textSecondary
                )
            )
            Text(
                text = step.subtitle,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = GlassTheme.textSecondary
                )
            )
        }
    }
}

private fun statusLabelForHelper(status: SosStatus): String = when (status) {
    SosStatus.ACTIVE -> "Awaiting helper"
    SosStatus.RESPONDING -> "Accepted SOS — Preparing"
    SosStatus.ON_THE_WAY -> "On the way to your location"
    SosStatus.ARRIVED -> "Arrived at your location"
    SosStatus.HELP_COMPLETED_PENDING_CONFIRMATION -> "Marked help as completed"
    SosStatus.COMPLETED, SosStatus.RESOLVED -> "Help completed"
    SosStatus.REPORTED -> "Issue reported"
    SosStatus.CANCELLED -> "SOS cancelled"
    SosStatus.EXPIRED -> "SOS expired"
}

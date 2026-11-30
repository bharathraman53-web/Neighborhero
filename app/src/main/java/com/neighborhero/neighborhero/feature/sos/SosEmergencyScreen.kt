package com.neighborhero.neighborhero.feature.sos

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CrisisAlert
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neighborhero.neighborhero.data.model.SosEmergency
import com.neighborhero.neighborhero.data.model.SosStatus
import com.neighborhero.neighborhero.data.network.SessionManager
import com.neighborhero.neighborhero.ui.components.GlassCard
import com.neighborhero.neighborhero.ui.components.GlassFocusCard
import com.neighborhero.neighborhero.ui.components.GlassTheme
import com.neighborhero.neighborhero.ui.components.WaterScreenBackground
import com.neighborhero.neighborhero.ui.theme.LocalIsDarkTheme
import com.neighborhero.neighborhero.util.LocationHelper
import com.neighborhero.neighborhero.viewmodel.SosEmergencyViewModel
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SosEmergencyScreen(
    viewModel: SosEmergencyViewModel,
    onNavigateBack: () -> Unit,
    onEmergencyActivated: (SosEmergency) -> Unit,
    onOpenSosDetails: (SosEmergency) -> Unit = onEmergencyActivated
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current

    val isActivating by viewModel.isActivating.collectAsState()
    val activationError by viewModel.activationError.collectAsState()
    val myActiveEmergency by viewModel.myActiveEmergency.collectAsState()
    val activeEmergenciesList by viewModel.activeEmergenciesList.collectAsState()

    val currentUid = remember { SessionManager.getUserId() }
    val userRole = remember { SessionManager.getInstance().getRole() ?: "requester" }
    val initialTab = remember(userRole) {
        if (userRole.equals("helper", ignoreCase = true)) 1 else 0
    }
    var selectedTab by remember { mutableStateOf(initialTab) } // 0 = Send SOS (Requester), 1 = Nearby Alerts (Helper)

    var showConfirmDialog by remember { mutableStateOf(false) }
    var selectedReason by remember { mutableStateOf("Medical Urgency") }
    var descriptionText by remember { mutableStateOf("") }
    var manualAddressText by remember { mutableStateOf("") }
    var isEditingAddress by remember { mutableStateOf(false) }

    var detectedLat by remember { mutableStateOf(37.7749) }
    var detectedLng by remember { mutableStateOf(-122.4194) }
    var hasDetectedCoords by remember { mutableStateOf(false) }
    var detectedAddress by remember { mutableStateOf("Detecting your GPS location...") }
    var isDetectingLocation by remember { mutableStateOf(false) }

    // Restore ongoing SOS for either requester OR assigned responding helper instead of starting a new one
    LaunchedEffect(myActiveEmergency?.id, myActiveEmergency?.status) {
        val active = myActiveEmergency
        if (active != null && active.isOngoing && !currentUid.isNullOrBlank()) {
            when (currentUid) {
                active.requesterId -> onEmergencyActivated(active)
                active.respondingHelperId -> onOpenSosDetails(active)
            }
        }
    }

    val emergencyReasons = listOf(
        "Medical Urgency",
        "Elderly Fall / Assistance",
        "Immediate Safety Risk",
        "Home Hazard / Threat",
        "Personal Emergency",
        "Other Urgency"
    )

    fun refreshNearbyAlerts(lat: Double? = if (hasDetectedCoords) detectedLat else null, lng: Double? = if (hasDetectedCoords) detectedLng else null) {
        viewModel.loadActiveEmergencies(lat = lat, lng = lng, radius = 10.0)
    }

    fun fetchCurrentLocation() {
        if (!LocationHelper.hasLocationPermission(context)) {
            detectedAddress = "GPS permission needed (Using manual location)"
            refreshNearbyAlerts(null, null)
            return
        }
        isDetectingLocation = true
        coroutineScope.launch {
            try {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                @SuppressLint("MissingPermission")
                val gpsLoc: Location? = lm?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
                @SuppressLint("MissingPermission")
                val netLoc: Location? = lm?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
                val best = gpsLoc ?: netLoc

                if (best != null) {
                    detectedLat = best.latitude
                    detectedLng = best.longitude
                    hasDetectedCoords = true
                    detectedAddress = "GPS: Lat ${String.format(Locale.US, "%.4f", detectedLat)}, Lng ${String.format(Locale.US, "%.4f", detectedLng)}"
                    try {
                        val geocoder = android.location.Geocoder(context, Locale.getDefault())
                        @Suppress("DEPRECATION")
                        val addrs = geocoder.getFromLocation(detectedLat, detectedLng, 1)
                        if (!addrs.isNullOrEmpty()) {
                            detectedAddress = addrs[0].getAddressLine(0) ?: detectedAddress
                        }
                    } catch (_: Exception) {}
                    refreshNearbyAlerts(detectedLat, detectedLng)
                } else {
                    detectedAddress = "Maplewood District (Default Coordinates)"
                    refreshNearbyAlerts(null, null)
                }
            } catch (_: Exception) {
                detectedAddress = "Maplewood District, San Francisco"
                refreshNearbyAlerts(null, null)
            } finally {
                isDetectingLocation = false
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            fetchCurrentLocation()
        } else {
            detectedAddress = "Location access denied. Please enter address manually."
            refreshNearbyAlerts(null, null)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadMyActiveEmergency()
        if (LocationHelper.hasLocationPermission(context)) {
            fetchCurrentLocation()
        } else {
            refreshNearbyAlerts(null, null)
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val helperEligibleAlerts = remember(activeEmergenciesList, currentUid) {
        activeEmergenciesList.filter { item ->
            val isOwnAlert = !currentUid.isNullOrBlank() && item.requesterId == currentUid
            !isOwnAlert && (item.status == SosStatus.ACTIVE || (!currentUid.isNullOrBlank() && item.respondingHelperId == currentUid))
        }
    }

    WaterScreenBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = "SOS Emergency",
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
                            viewModel.loadMyActiveEmergency()
                            refreshNearbyAlerts()
                        }) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh SOS Alerts",
                                tint = Color.White
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent
                    )
                )
            }
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Dedicated SOS Role Switcher: Requester Activation vs. Helper Nearby Alerts
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = if (isDark) Color(0xFF0C1F32).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.80f),
                    border = BorderStroke(
                        1.dp,
                        if (isDark) Color(0xFF38BDF8).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.9f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val sendSelected = selectedTab == 0
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { selectedTab = 0 },
                            shape = RoundedCornerShape(14.dp),
                            color = if (sendSelected) Color(0xFFDC2626) else Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CrisisAlert,
                                    contentDescription = null,
                                    tint = if (sendSelected) Color.White else GlassTheme.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Send SOS",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = if (sendSelected) Color.White else GlassTheme.textPrimary
                                    )
                                )
                            }
                        }

                        val alertsSelected = selectedTab == 1
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    selectedTab = 1
                                    refreshNearbyAlerts()
                                },
                            shape = RoundedCornerShape(14.dp),
                            color = if (alertsSelected) Color(0xFF0284C7) else Color.Transparent
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.VerifiedUser,
                                    contentDescription = null,
                                    tint = if (alertsSelected) Color.White else GlassTheme.textPrimary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                val badgeText = if (helperEligibleAlerts.isNotEmpty()) {
                                    "Nearby Alerts (${helperEligibleAlerts.size})"
                                } else {
                                    "Nearby Alerts"
                                }
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = if (alertsSelected) Color.White else GlassTheme.textPrimary
                                    )
                                )
                            }
                        }
                    }
                }

                if (selectedTab == 0) {
                    // 1. Prominent Safety Disclaimer Banner
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(4.dp, RoundedCornerShape(18.dp)),
                        shape = RoundedCornerShape(18.dp),
                        color = if (isDark) Color(0xFF451A1A).copy(alpha = 0.85f) else Color(0xFFFEF2F2),
                        border = BorderStroke(
                            1.5.dp,
                            if (isDark) Color(0xFFF87171).copy(alpha = 0.6f) else Color(0xFFEF4444)
                        )
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(Color(0xFFDC2626), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = "Alert",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "CRITICAL SAFETY NOTICE",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = if (isDark) Color(0xFFFCA5A5) else Color(0xFF991B1B)
                                    )
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Text(
                                text = "This SOS alert notifies verified community helpers within 5 km to provide prompt local assistance.\n\n" +
                                        "⚠️ This service DOES NOT replace 911, Police, Fire, or Ambulance services. If you are in an immediate life-threatening emergency, please dial 911 immediately.",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    color = if (isDark) Color(0xFFFEE2E2) else Color(0xFF7F1D1D)
                                )
                            )
                        }
                    }

                    // 2. Location Card with Fallback
                    GlassCard(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Your Emergency Location",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = GlassTheme.textPrimary
                                    )
                                )
                            }

                            IconButton(onClick = { isEditingAddress = !isEditingAddress }) {
                                Icon(
                                    imageVector = if (isEditingAddress) Icons.Default.Check else Icons.Default.Edit,
                                    contentDescription = "Edit Location",
                                    tint = GlassTheme.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        if (isEditingAddress) {
                            OutlinedTextField(
                                value = manualAddressText,
                                onValueChange = { manualAddressText = it },
                                label = { Text("Enter manual address or landmark") },
                                placeholder = { Text("e.g. 124 Main St, Apt 4B") },
                                modifier = Modifier.fillMaxWidth(),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = GlassTheme.textPrimary,
                                    unfocusedTextColor = GlassTheme.textPrimary
                                )
                            )
                        } else {
                            val activeAddress = if (manualAddressText.isNotBlank()) manualAddressText else detectedAddress
                            Text(
                                text = activeAddress,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    color = GlassTheme.textPrimary
                                )
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(
                                onClick = { fetchCurrentLocation() },
                                enabled = !isDetectingLocation
                            ) {
                                Icon(
                                    imageVector = Icons.Default.MyLocation,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isDetectingLocation) "Detecting..." else "Refresh GPS",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }

                    // 3. Emergency Reason Selector
                    GlassCard(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Emergency Situation Type",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = GlassTheme.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            emergencyReasons.forEach { reason ->
                                val isSelected = selectedReason == reason
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isSelected) {
                                        if (isDark) Color(0xFFDC2626) else Color(0xFFEF4444)
                                    } else {
                                        if (isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9)
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) Color(0xFFB91C1C) else Color(0xFFCBD5E1)
                                    ),
                                    modifier = Modifier.clickable { selectedReason = reason }
                                ) {
                                    Text(
                                        text = reason,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) Color.White else GlassTheme.textPrimary
                                        )
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Describe the Emergency Context",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = GlassTheme.textPrimary
                            )
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        OutlinedTextField(
                            value = descriptionText,
                            onValueChange = { descriptionText = it },
                            placeholder = { Text("Briefly explain what assistance is needed (e.g. Elderly neighbor slipped in hallway, need help lifting)...") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 90.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = GlassTheme.textPrimary,
                                unfocusedTextColor = GlassTheme.textPrimary
                            ),
                            maxLines = 4
                        )
                    }

                    // Error Message Display
                    if (activationError != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFEF4444).copy(alpha = 0.15f),
                            border = BorderStroke(1.dp, Color(0xFFEF4444)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = activationError ?: "",
                                color = Color(0xFFEF4444),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    // 4. Activate SOS Button
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFFDC2626),
                        shadowElevation = 8.dp,
                        border = BorderStroke(1.5.dp, Color(0xFFEF4444)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                            .clickable(enabled = !isActivating) {
                                showConfirmDialog = true
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 16.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            if (isActivating) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 3.dp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Broadcasting Emergency Alert...",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "ACTIVATE SOS EMERGENCY",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            letterSpacing = 0.5.sp
                                        )
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Instantly notifies verified community helpers within 5 km",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 12.sp
                                    ),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    // Helper Experience: View Nearby Eligible SOS Emergencies & Respond
                    GlassFocusCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = Color(0xFF0284C7),
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Nearby SOS Alerts",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = GlassTheme.textPrimary
                                    )
                                )
                                Text(
                                    text = "Respond quickly to assist neighbors in urgent need. Tapping an alert opens requester details, map, GPS sharing, and lifecycle controls.",
                                    style = MaterialTheme.typography.bodySmall.copy(color = GlassTheme.textSecondary)
                                )
                            }
                        }
                    }

                    if (helperEligibleAlerts.isEmpty()) {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CrisisAlert,
                                    contentDescription = null,
                                    tint = GlassTheme.textSecondary,
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "No nearby active SOS alerts right now",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        color = GlassTheme.textPrimary
                                    ),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "When a neighbor activates SOS nearby, you will also receive a high-priority push notification.",
                                    style = MaterialTheme.typography.bodySmall.copy(color = GlassTheme.textSecondary),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                OutlinedButton(onClick = { refreshNearbyAlerts() }) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Refresh Alerts")
                                }
                            }
                        }
                    } else {
                        helperEligibleAlerts.forEach { alert ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(4.dp, RoundedCornerShape(18.dp)),
                                shape = RoundedCornerShape(18.dp),
                                color = if (isDark) Color(0xFF0C1F32).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.92f),
                                border = BorderStroke(1.2.dp, Color(0xFFEF4444).copy(alpha = 0.7f)),
                                onClick = { onOpenSosDetails(alert) }
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (alert.status == SosStatus.ACTIVE) Color(0xFFDC2626) else Color(0xFF0284C7)
                                        ) {
                                            Text(
                                                text = alert.status.name.replace('_', ' '),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 10.sp
                                                ),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        val distLabel = alert.distanceKm?.let {
                                            String.format(Locale.US, "%.2f km away", it)
                                        } ?: (alert.timeAgo ?: "Just now")
                                        Text(
                                            text = distLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = Color(0xFFDC2626),
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Text(
                                        text = alert.description,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold,
                                            color = GlassTheme.textPrimary
                                        )
                                    )

                                    Spacer(modifier = Modifier.height(4.dp))

                                    Text(
                                        text = "${alert.requesterName} • ${alert.address}",
                                        style = MaterialTheme.typography.bodySmall.copy(color = GlassTheme.textSecondary)
                                    )

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Button(
                                        onClick = { onOpenSosDetails(alert) },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "View & Respond",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    // Confirmation Dialog
    if (showConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Confirm SOS Activation",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                Text(
                    text = "Are you sure you want to broadcast an SOS Emergency alert?\n\n" +
                            "This will send a high-priority push notification to all verified NeighborHero helpers within 5 km with your location and situation details."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        val effectiveDesc = if (descriptionText.isNotBlank()) {
                            "$selectedReason: $descriptionText"
                        } else {
                            selectedReason
                        }
                        val effectiveAddress = if (manualAddressText.isNotBlank()) {
                            manualAddressText
                        } else {
                            detectedAddress
                        }

                        viewModel.activateEmergency(
                            description = effectiveDesc,
                            latitude = detectedLat,
                            longitude = detectedLng,
                            address = effectiveAddress,
                            onSuccess = { created ->
                                Toast.makeText(context, "SOS Alert Dispatched to Nearby Helpers!", Toast.LENGTH_LONG).show()
                                onEmergencyActivated(created)
                            }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Confirm & Send Alert", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

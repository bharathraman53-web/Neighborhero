package com.neighborhero.neighborhero.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CrisisAlert
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neighborhero.neighborhero.R
import com.neighborhero.neighborhero.data.model.HelpRequest
import com.neighborhero.neighborhero.data.model.HelperProfile
import com.neighborhero.neighborhero.data.model.RequestCategory
import com.neighborhero.neighborhero.data.model.RequestStatus
import com.neighborhero.neighborhero.data.model.SosEmergency
import com.neighborhero.neighborhero.navigation.Routes
import com.neighborhero.neighborhero.ui.components.BottomNavigationBar
import com.neighborhero.neighborhero.ui.components.GlassCard
import com.neighborhero.neighborhero.ui.components.GlassEmptyState
import com.neighborhero.neighborhero.ui.components.GlassTheme
import com.neighborhero.neighborhero.ui.components.HelperCard
import com.neighborhero.neighborhero.ui.components.RequestCard
import com.neighborhero.neighborhero.ui.components.RequestThumbnailImage
import com.neighborhero.neighborhero.ui.components.WaterScreenBackground
import com.neighborhero.neighborhero.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    requests: List<HelpRequest>,
    helpers: List<HelperProfile>,
    currentUserId: String = "",
    selectedLocation: String = "Maplewood District",
    unreadNotificationCount: Int = 0,
    activeSosEmergency: SosEmergency? = null,
    onLocationChange: (String, Double?, Double?) -> Unit = { _, _, _ -> },
    onRequestClick: (HelpRequest) -> Unit,
    onHelperClick: (HelperProfile) -> Unit,
    onCreateRequestClick: () -> Unit,
    onNavigate: (String) -> Unit,
    onActiveTaskClick: (HelpRequest?) -> Unit = {},
    onActiveSosClick: (SosEmergency) -> Unit = {},
    onSosClick: () -> Unit = { onNavigate(Routes.SOS_EMERGENCY) }
) {
    var showLocationSelector by remember { mutableStateOf(false) }
    val activeTask = remember(requests, currentUserId) {
        val ongoing = requests.filter {
            it.status == RequestStatus.IN_PROGRESS || it.status == RequestStatus.PENDING_VERIFICATION
        }
        if (currentUserId.isNotBlank()) {
            ongoing.firstOrNull {
                it.requesterId == currentUserId || it.assignedHelperId == currentUserId
            }
        } else {
            ongoing.firstOrNull()
        }
    }
    var selectedCategoryFilter by remember { mutableStateOf("All") }
    val isDark = LocalIsDarkTheme.current

    val openRequests = remember(requests) {
        requests.filter { it.status == RequestStatus.OPEN }
    }

    val filteredRequests = remember(openRequests, selectedCategoryFilter) {
        if (selectedCategoryFilter == "All") openRequests
        else openRequests.filter { it.category.equals(selectedCategoryFilter, ignoreCase = true) }
    }

    WaterScreenBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    title = {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Official Circular NeighborHero Logo Badge
                                Image(
                                    painter = painterResource(id = R.drawable.img_header_logo_badge),
                                    contentDescription = "NeighborHero Logo",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "NeighborHero",
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontSize = 23.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = (-0.5).sp
                                        ),
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = Color.White.copy(alpha = if (isDark) 0.14f else 0.22f),
                                        border = BorderStroke(
                                            1.dp,
                                            Color.White.copy(alpha = if (isDark) 0.28f else 0.38f)
                                        ),
                                        modifier = Modifier.clickable { showLocationSelector = true }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.LocationOn,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = selectedLocation.ifBlank { "Maplewood District" },
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                ),
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                imageVector = Icons.Default.KeyboardArrowDown,
                                                contentDescription = "Change Location",
                                                tint = Color.White.copy(alpha = 0.85f),
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            // Top-right Header Actions: Dedicated SOS Shortcut beside Notification Bell
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    IconButton(
                                        onClick = onSosClick,
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFDC2626).copy(alpha = if (isDark) 0.34f else 0.28f))
                                            .border(
                                                BorderStroke(
                                                    1.2.dp,
                                                    Color(0xFFFCA5A5).copy(alpha = if (isDark) 0.55f else 0.78f)
                                                ),
                                                CircleShape
                                            )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CrisisAlert,
                                            contentDescription = "SOS Emergency",
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    if (activeSosEmergency != null && activeSosEmergency.isOngoing) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFEF4444))
                                                .border(1.5.dp, Color.White, CircleShape)
                                                .align(Alignment.TopEnd)
                                                .offset(x = (-3).dp, y = 3.dp)
                                        )
                                    }
                                }

                                // Frosted Glass Circular Notifications Button with Unread Badge
                                Box(contentAlignment = Alignment.Center) {
                                    IconButton(
                                        onClick = { onNavigate(Routes.NOTIFICATIONS) },
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = if (isDark) 0.16f else 0.25f))
                                            .border(
                                                BorderStroke(
                                                    1.dp,
                                                    Color.White.copy(alpha = if (isDark) 0.30f else 0.45f)
                                                ),
                                                CircleShape
                                            )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Notifications,
                                            contentDescription = "Alerts",
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }

                                    // Red unread notification dot (only when there are actual unread notifications)
                                    if (unreadNotificationCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFEF4444))
                                                .border(1.5.dp, Color.White, CircleShape)
                                                .align(Alignment.TopEnd)
                                                .offset(x = (-3).dp, y = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
                )
            },
            bottomBar = {
                BottomNavigationBar(currentRoute = Routes.HOME, onNavigate = onNavigate)
            },
            floatingActionButton = {
                FloatingActionButton(
                    onClick = onCreateRequestClick,
                    containerColor = Color(0xFF0F172A),
                    contentColor = Color.White,
                    shape = CircleShape,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp),
                    modifier = Modifier
                        .size(52.dp)
                        .padding(bottom = 4.dp, end = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Create Request",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Water-Inspired Glass Active Task Card (or Polished Empty State when none active)
                item {
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 2.dp)) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(
                                    elevation = if (isDark) 4.dp else 6.dp,
                                    shape = RoundedCornerShape(26.dp),
                                    spotColor = if (isDark) Color(0x66000000) else Color(0x242C4663),
                                    ambientColor = if (isDark) Color(0x66000000) else Color(0x102C4663)
                                ),
                            shape = RoundedCornerShape(26.dp),
                            color = if (isDark) Color(0xFF0C1F32).copy(alpha = 0.70f) else Color.White.copy(alpha = 0.55f),
                            border = BorderStroke(
                                1.dp,
                                if (isDark) Color(0xFF38BDF8).copy(alpha = 0.30f) else Color.White.copy(alpha = 0.85f)
                            )
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                // Top Row: Icon + Title + Real Status Badge
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isDark) Color(0xFF132B42) else Color(0xFFE0F2FE)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (activeTask != null) Icons.Default.TaskAlt else Icons.Default.AutoAwesome,
                                                contentDescription = null,
                                                tint = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            text = if (activeTask != null) "Active Task" else "Community Ready",
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = GlassTheme.textPrimary
                                        )
                                    }

                                    // Status Pill Badge
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = if (isDark) Color(0xFF0C2438) else Color(0xFFE0F2FE),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isDark) Color(0x3338BDF8) else Color(0x400284C7)
                                        )
                                    ) {
                                        Text(
                                            text = when (activeTask?.status) {
                                                RequestStatus.IN_PROGRESS -> "In Progress"
                                                RequestStatus.PENDING_VERIFICATION -> "Pending Review"
                                                else -> "No Active Task"
                                            },
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                // Inner Nested Focus Card
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = if (isDark) Color(0xFF0E2235).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.88f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (isDark) Color(0xFF38BDF8).copy(alpha = 0.25f) else Color.White
                                    ),
                                    shadowElevation = 2.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (activeTask != null) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 10.dp)
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(26.dp)
                                                                .clip(CircleShape)
                                                                .background(if (isDark) Color(0xFF132B42) else Color(0xFFE0F2FE))
                                                                .border(
                                                                    BorderStroke(
                                                                        1.dp,
                                                                        if (isDark) Color(0xFF38BDF8).copy(alpha = 0.35f) else Color.White
                                                                    ),
                                                                    CircleShape
                                                                ),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Text(
                                                                text = activeTask.requesterName.take(1).uppercase().ifEmpty { "N" },
                                                                style = MaterialTheme.typography.labelSmall.copy(
                                                                    fontSize = 12.sp,
                                                                    fontWeight = FontWeight.Bold
                                                                ),
                                                                color = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
                                                            )
                                                        }
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text(
                                                            text = activeTask.requesterName,
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontSize = 12.5.sp,
                                                                fontWeight = FontWeight.SemiBold
                                                            ),
                                                            color = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }

                                                    Spacer(modifier = Modifier.height(6.dp))

                                                    Text(
                                                        text = activeTask.title,
                                                        style = MaterialTheme.typography.headlineSmall.copy(
                                                            fontSize = 18.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            letterSpacing = (-0.3).sp
                                                        ),
                                                        color = GlassTheme.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )

                                                    Spacer(modifier = Modifier.height(3.dp))

                                                    Text(
                                                        text = activeTask.description,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontSize = 12.sp,
                                                            lineHeight = 16.sp
                                                        ),
                                                        color = GlassTheme.textSecondary,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }

                                                // Category / Task Thumbnail Photo
                                                Surface(
                                                    shape = RoundedCornerShape(14.dp),
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (isDark) Color(0xFF38BDF8).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.85f)
                                                    ),
                                                    shadowElevation = 2.dp,
                                                    modifier = Modifier.size(64.dp)
                                                ) {
                                                    RequestThumbnailImage(
                                                        category = activeTask.category,
                                                        photoUrl = activeTask.photoUrl,
                                                        contentDescription = activeTask.title,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(14.dp))

                                            // Action Row: Open real active task + scheduled time
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = GlassTheme.pillButtonBg,
                                                    modifier = Modifier.clickable { onActiveTaskClick(activeTask) }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(20.dp)
                                                                .background(
                                                                    if (isDark) Color(0xFF0F172A) else Color.White,
                                                                    CircleShape
                                                                ),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                                contentDescription = null,
                                                                tint = if (isDark) Color.White else Color(0xFF0F172A),
                                                                modifier = Modifier.size(12.dp)
                                                            )
                                                        }
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text(
                                                            text = if (activeTask.status == RequestStatus.PENDING_VERIFICATION) {
                                                                "Review task"
                                                            } else {
                                                                "Open task"
                                                            },
                                                            style = MaterialTheme.typography.labelLarge.copy(
                                                                fontSize = 13.sp,
                                                                fontWeight = FontWeight.Bold
                                                            ),
                                                            color = GlassTheme.pillButtonText
                                                        )
                                                    }
                                                }

                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(
                                                        imageVector = Icons.Default.Schedule,
                                                        contentDescription = null,
                                                        tint = GlassTheme.textMuted,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = activeTask.requestedTime,
                                                        style = MaterialTheme.typography.bodySmall.copy(
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Medium
                                                        ),
                                                        color = GlassTheme.textMuted
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        // Polished empty state when no active task exists
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Text(
                                                text = "No Active Task Right Now",
                                                style = MaterialTheme.typography.headlineSmall.copy(
                                                    fontSize = 17.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = (-0.2).sp
                                                ),
                                                color = GlassTheme.textPrimary
                                            )
                                            Text(
                                                text = "Accept a nearby community request to lend a hand, or post a request when you need assistance.",
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontSize = 12.5.sp,
                                                    lineHeight = 17.sp
                                                ),
                                                color = GlassTheme.textSecondary
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = GlassTheme.pillButtonBg,
                                                    modifier = Modifier.clickable { onNavigate(Routes.NEARBY_REQUESTS) }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(20.dp)
                                                                .background(
                                                                    if (isDark) Color(0xFF0F172A) else Color.White,
                                                                    CircleShape
                                                                ),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                                contentDescription = null,
                                                                tint = if (isDark) Color.White else Color(0xFF0F172A),
                                                                modifier = Modifier.size(12.dp)
                                                            )
                                                        }
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Text(
                                                            text = "Browse Requests",
                                                            style = MaterialTheme.typography.labelLarge.copy(
                                                                fontSize = 12.5.sp,
                                                                fontWeight = FontWeight.Bold
                                                            ),
                                                            color = GlassTheme.pillButtonText
                                                        )
                                                    }
                                                }

                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = if (isDark) Color(0xFF132B42) else Color(0xFFE0F2FE),
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (isDark) Color(0xFF38BDF8).copy(alpha = 0.35f) else Color(0xFF0284C7).copy(alpha = 0.25f)
                                                    ),
                                                    modifier = Modifier.clickable { onCreateRequestClick() }
                                                ) {
                                                    Text(
                                                        text = "Post Request",
                                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                                        style = MaterialTheme.typography.labelLarge.copy(
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        color = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Dedicated "Next Up" Capsule Bar shown only when a real active task exists
                        if (activeTask != null) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isDark) Color(0xFF0C1F32).copy(alpha = 0.65f) else Color.White.copy(alpha = 0.65f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isDark) Color(0xFF38BDF8).copy(alpha = 0.25f) else Color.White.copy(alpha = 0.85f)
                                ),
                                shadowElevation = if (isDark) 2.dp else 4.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp)
                                    .clickable { onActiveTaskClick(activeTask) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Star,
                                        contentDescription = null,
                                        tint = if (isDark) Color(0xFF38BDF8) else Color(0xFF0F172A),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Next Up",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = GlassTheme.textPrimary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(12.dp)
                                            .background(GlassTheme.textMuted.copy(alpha = 0.45f))
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (activeTask.status == RequestStatus.PENDING_VERIFICATION) {
                                            "Verify completion for ${activeTask.title}"
                                        } else {
                                            "Continue ${activeTask.title}"
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Normal
                                        ),
                                        color = GlassTheme.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = null,
                                        tint = GlassTheme.textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Category Quick Filter Day Capsules
                item {
                    val categoryFilters = listOf("All", "Groceries", "Books", "Repairs") +
                        RequestCategory.CANONICAL.filter { it !in listOf("Groceries", "Books", "Repairs") }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        categoryFilters.forEach { cat ->
                            val isSelected = selectedCategoryFilter == cat
                            val capsuleBg = if (isSelected) {
                                if (isDark) Color(0xFF132B42) else Color.White
                            } else {
                                if (isDark) Color(0xFF0A1826).copy(alpha = 0.50f) else Color.White.copy(alpha = 0.50f)
                            }
                            val capsuleBorder = if (isSelected) {
                                if (isDark) Color(0xFF38BDF8).copy(alpha = 0.45f) else Color.White
                            } else {
                                if (isDark) Color(0xFF38BDF8).copy(alpha = 0.18f) else Color.White.copy(alpha = 0.75f)
                            }
                            val capsuleTextColor = if (isSelected) {
                                if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
                            } else {
                                if (isDark) Color(0xFFCBD5E1) else Color(0xFF1E293B)
                            }

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = capsuleBg,
                                border = BorderStroke(1.dp, capsuleBorder),
                                shadowElevation = if (isSelected) 4.dp else 0.dp,
                                modifier = Modifier.clickable { selectedCategoryFilter = cat }
                            ) {
                                Column(
                                    modifier = Modifier.padding(
                                        horizontal = if (isSelected) 20.dp else 18.dp,
                                        vertical = if (isSelected) 8.dp else 11.dp
                                    ),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = cat,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = capsuleTextColor
                                    )
                                    if (isSelected) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(4.dp)
                                                .background(
                                                    if (isDark) Color(0xFF38BDF8) else Color(0xFF0F172A),
                                                    CircleShape
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Nearby Requests Section Header with Accent Bar
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .width(3.5.dp)
                                    .height(20.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7))
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Nearby Help Requests",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 19.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.3).sp
                                ),
                                color = GlassTheme.textPrimary
                            )
                        }
                        TextButton(onClick = { onNavigate(Routes.NEARBY_REQUESTS) }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "See All",
                                    color = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Request Cards
                if (filteredRequests.isEmpty()) {
                    item {
                        GlassEmptyState(
                            icon = Icons.Default.AutoAwesome,
                            title = "No Requests in this Category",
                            subtitle = "Be the first neighbor to post a request or tap '+' to create one."
                        )
                    }
                } else {
                    items(filteredRequests.take(2)) { req ->
                        RequestCard(request = req, onClick = { onRequestClick(req) })
                    }
                }

                // 4. AI Recommended Helpers Section Header
                item {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = Color(0xFF2DD4BF),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Top AI Matched Helpers",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = (-0.3).sp
                                ),
                                color = GlassTheme.textPrimary
                            )
                        }
                        TextButton(onClick = { onNavigate(Routes.RECOMMENDED_HELPERS) }) {
                            Text(
                                text = "See All",
                                color = Color(0xFF38BDF8),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                // Helper Cards
                if (helpers.isEmpty()) {
                    item {
                        GlassEmptyState(
                            icon = Icons.Default.AutoAwesome,
                            title = "Discovering Community Helpers",
                            subtitle = "Local verified helpers will appear here as they become available."
                        )
                    }
                } else {
                    items(helpers.take(2)) { helper ->
                        HelperCard(
                            helper = helper,
                            onClick = { onHelperClick(helper) },
                            onRequestClick = {
                                onNavigate(Routes.createRequest(targetHelperId = helper.id, targetHelperName = helper.name))
                            }
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(108.dp))
                }
            }
        }

        if (showLocationSelector) {
            LocationSelectorBottomSheet(
                currentLocation = selectedLocation.ifBlank { "Maplewood District" },
                onLocationConfirmed = { newLocation, lat, lng ->
                    onLocationChange(newLocation, lat, lng)
                    showLocationSelector = false
                },
                onDismiss = { showLocationSelector = false }
            )
        }
    }
}

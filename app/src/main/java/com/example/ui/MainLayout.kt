package com.example.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MyApplicationTheme
import com.example.data.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

// Dynamic Navigation screens inside our single-view setup
enum class NavigationTab {
    DASHBOARD,
    INTEGRATED_ACCOUNTS,
    SECURITY_CENTER
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainLayout(
    viewModel: ChatViewModel,
    modifier: Modifier = Modifier
) {
    val accounts by viewModel.accounts.collectAsState()
    val contacts by viewModel.contacts.collectAsState()
    val isDarkMode by viewModel.darkModeEnabled.collectAsState()
    val liveNotification by viewModel.liveNotification.collectAsState()
    val activeContactState by viewModel.activeContact.collectAsState()

    var selectedTab by rememberSaveable { mutableStateOf(NavigationTab.DASHBOARD) }
    var searchQuery by remember { mutableStateOf("") }
    var isCreatingContact by remember { mutableStateOf(false) }
    var isInspectingSecurityContact by remember<MutableState<FriendContact?>> { mutableStateOf(null) }

    // Coroutine scope for animations and delays
    val coroutineScope = rememberCoroutineScope()

    // Dismiss notice after 3 seconds automatically
    LaunchedEffect(liveNotification) {
        if (liveNotification != null) {
            delay(4000)
            viewModel.dismissLiveNotification()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = if (isDarkMode) Color(0b00000101, 0b00001001, 0b00011001) else Color(0xFFF8FAFC), // Slate 950 or Slate 50
        bottomBar = {
            NavigationBar(
                containerColor = if (isDarkMode) Color(0xFF0F172A) else Color.White, // Slate 900
                tonalElevation = 8.dp,
                modifier = Modifier.testTag("app_navigation")
            ) {
                NavigationBarItem(
                    selected = selectedTab == NavigationTab.DASHBOARD,
                    onClick = { selectedTab = NavigationTab.DASHBOARD },
                    label = { Text("主要訊息", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Default.Home, contentDescription = "Dashboard") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF10B981),
                        selectedTextColor = Color(0xFF10B981),
                        indicatorColor = if (isDarkMode) Color(0xFF1E293B) else Color(0xFFE2E8F0)
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == NavigationTab.INTEGRATED_ACCOUNTS,
                    onClick = { selectedTab = NavigationTab.INTEGRATED_ACCOUNTS },
                    label = { Text("帳號整合", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Default.Refresh, contentDescription = "Accounts") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF10B981),
                        selectedTextColor = Color(0xFF10B981),
                        indicatorColor = if (isDarkMode) Color(0xFF1E293B) else Color(0xFFE2E8F0)
                    )
                )
                NavigationBarItem(
                    selected = selectedTab == NavigationTab.SECURITY_CENTER,
                    onClick = { selectedTab = NavigationTab.SECURITY_CENTER },
                    label = { Text("加密安全", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                    icon = { Icon(Icons.Default.Lock, contentDescription = "Security") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color(0xFF10B981),
                        selectedTextColor = Color(0xFF10B981),
                        indicatorColor = if (isDarkMode) Color(0xFF1E293B) else Color(0xFFE2E8F0)
                    )
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
        ) {
            // Screen switching with AnimatedContent for super smooth slide transitions
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    slideInHorizontally { width -> width } + fadeIn() togetherWith
                            slideOutHorizontally { width -> -width } + fadeOut()
                },
                label = "Navigation"
            ) { targetTab ->
                when (targetTab) {
                    NavigationTab.DASHBOARD -> {
                        DashboardScreen(
                            viewModel = viewModel,
                            contacts = contacts,
                            accounts = accounts,
                            searchQuery = searchQuery,
                            onSearchQueryChanged = { searchQuery = it },
                            onNewContactClicked = { isCreatingContact = true },
                            onInspectSecurity = { isInspectingSecurityContact = it },
                            isDarkMode = isDarkMode,
                            onToggleDarkMode = { viewModel.toggleDarkMode() }
                        )
                    }
                    NavigationTab.INTEGRATED_ACCOUNTS -> {
                        AccountIntegrationScreen(
                            viewModel = viewModel,
                            accounts = accounts,
                            isDarkMode = isDarkMode
                        )
                    }
                    NavigationTab.SECURITY_CENTER -> {
                        SecurityDashboardScreen(
                            viewModel = viewModel,
                            contacts = contacts,
                            isDarkMode = isDarkMode
                        )
                    }
                }
            }

            // Real-time floating Notification in-app alert banner
            AnimatedVisibility(
                visible = liveNotification != null,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(16.dp)
            ) {
                liveNotification?.let { notif ->
                    InAppNotificationBanner(
                        notif = notif,
                        isDarkMode = isDarkMode,
                        onDismiss = { viewModel.dismissLiveNotification() },
                        onViewChat = {
                            // Find contact by name to open chat instantly
                            val targetContact = contacts.find { it.name == notif.senderName }
                            if (targetContact != null) {
                                viewModel.activeContact.value = targetContact
                                selectedTab = NavigationTab.DASHBOARD
                            }
                            viewModel.dismissLiveNotification()
                        }
                    )
                }
            }

            // Chat View Overlay (slide-up screen when active contact is selected)
            AnimatedVisibility(
                visible = activeContactState != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .fillMaxSize()
            ) {
                activeContactState?.let { contact ->
                    ChatWorkspaceView(
                        viewModel = viewModel,
                        contact = contact,
                        isDarkMode = isDarkMode,
                        onClose = { viewModel.activeContact.value = null },
                        onInspectSecurity = { isInspectingSecurityContact = it }
                    )
                }
            }

            // Add Contact Dialog Box overlay
            if (isCreatingContact) {
                CreateContactDialog(
                    isDarkMode = isDarkMode,
                    onDismiss = { isCreatingContact = false },
                    onConfirm = { name, nickname, colorHex, secret, line, ig, fb, discord, platform ->
                        viewModel.addContact(name, nickname, colorHex, secret, line, ig, fb, discord, platform)
                        isCreatingContact = false
                    }
                )
            }

            // E2EE Cryptographic Key Checker Dialog overlay
            isInspectingSecurityContact?.let { contact ->
                SecurityInspectorDialog(
                    contact = contact,
                    isDarkMode = isDarkMode,
                    onDismiss = { isInspectingSecurityContact = null },
                    onUpdateSecret = { newSecret ->
                        viewModel.updateContactSecret(contact, newSecret)
                        isInspectingSecurityContact = null
                    }
                )
            }
        }
    }
}

// Map platforms to names, custom brand colors and icon tags
@Composable
fun getPlatformColor(platform: String): Color {
    return when (platform.lowercase()) {
        "line" -> Color(0xFF06C755)
        "instagram" -> Color(0xFFE1306C)
        "messenger" -> Color(0xFF00B2FF)
        "discord" -> Color(0xFF5865F2)
        else -> Color(0xFF64748B)
    }
}

@Composable
fun getPlatformBadgeName(platform: String): String {
    return when (platform.lowercase()) {
        "line" -> "LINE"
        "instagram" -> "Instagram"
        "messenger" -> "Messenger"
        "discord" -> "Discord"
        else -> "Unified"
    }
}

@Composable
fun getPlatformBrush(platform: String): Brush {
    return when (platform.lowercase()) {
        "instagram" -> Brush.linearGradient(
            colors = listOf(
                Color(0xFF833AB4), // Purple
                Color(0xFFFD1D1D), // Red
                Color(0xFFF56040)  // Orange
            )
        )
        else -> Brush.radialGradient(
            colors = listOf(getPlatformColor(platform), getPlatformColor(platform))
        )
    }
}

// Standard header for each screen component
@Composable
fun ScreenHeader(
    title: String,
    subtitle: String,
    isDarkMode: Boolean,
    actionButton: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (isDarkMode) Color.White else Color(0xFF0F172A),
                letterSpacing = (-0.5).sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF64748B),
                fontWeight = FontWeight.Medium
            )
        }
        if (actionButton != null) {
            actionButton()
        }
    }
}

// -----------------------------------------------------
// SCREEN 1: DASHBOARD / UNIFIED MESSAGES FEED
// -----------------------------------------------------
@Composable
fun DashboardScreen(
    viewModel: ChatViewModel,
    contacts: List<FriendContact>,
    accounts: List<ChannelAccount>,
    searchQuery: String,
    onSearchQueryChanged: (String) -> Unit,
    onNewContactClicked: () -> Unit,
    onInspectSecurity: (FriendContact) -> Unit,
    isDarkMode: Boolean,
    onToggleDarkMode: () -> Unit
) {
    val enabledAccounts = accounts.filter { it.isEnabled }
    val filteredContacts = contacts.filter {
        it.name.contains(searchQuery, ignoreCase = true) ||
                it.nickname.contains(searchQuery, ignoreCase = true)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        // App top dashboard header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Color(0xFF10B981), Color(0xFF06B6D4))
                                ),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clip(RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = "Logo",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "OmniChat",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isDarkMode) Color.White else Color(0xFF0F172A)
                        )
                        Text(
                            text = "安全跨平台加密聊",
                            fontSize = 11.sp,
                            color = Color(0xFF10B981),
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Dark mode & refresh info utilities
                Row {
                    Card(
                        onClick = onToggleDarkMode,
                        shape = CircleShape,
                        colors = CardDefaults.cardColors(
                            containerColor = if (isDarkMode) Color(0xFF1E293B) else Color(0xFFECEFF1)
                        ),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isDarkMode) Icons.Default.Face else Icons.Default.Settings,
                                contentDescription = "Theme Active",
                                tint = if (isDarkMode) Color(0xFFFFD54F) else Color(0xFF455A64),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Horizontal scrolling: Active synced accounts indicator Row
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isDarkMode) Color(0xFF0F172A) else Color(0xFFF1F5F9)
                ),
                border = BorderStroke(1.dp, if (isDarkMode) Color(0xFF1E293B) else Color(0xFFE2E8F0))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "跨平台串接狀態  •  已連線 ${enabledAccounts.size}/${accounts.size}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF10B981)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        val allPlatforms = listOf("line", "instagram", "messenger", "discord")
                        allPlatforms.forEach { plat ->
                            val linked = accounts.any { it.platform.lowercase() == plat && it.isEnabled }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .background(
                                            if (linked) getPlatformColor(plat).copy(alpha = 0.15f)
                                            else (if (isDarkMode) Color(0xFF1E293B) else Color(0xFFE2E8F0)),
                                            shape = CircleShape
                                        )
                                        .border(
                                            1.5.dp,
                                            if (linked) getPlatformColor(plat) else Color.Transparent,
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = when (plat) {
                                            "line" -> Icons.Default.Check
                                            "instagram" -> Icons.Default.Favorite
                                            "messenger" -> Icons.Default.Send
                                            else -> Icons.Default.Warning
                                        },
                                        contentDescription = plat,
                                        tint = if (linked) getPlatformColor(plat) else Color.Gray,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = getPlatformBadgeName(plat),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF475569)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Pinned Contacts Horizontal scrolling row
        val pinned = contacts.filter { it.isPinned }
        if (pinned.isNotEmpty()) {
            item {
                Text(
                    text = "常用聯絡人 (已置頂)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF475569),
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(pinned) { contact ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable { viewModel.activeContact.value = contact }
                                .padding(vertical = 4.dp)
                        ) {
                            Box(modifier = Modifier.size(54.dp)) {
                                // Dynamic circular avatar container
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Color(android.graphics.Color.parseColor(contact.avatarColorHex)),
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = contact.name.take(1).uppercase(),
                                        color = Color.White,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                                // Small E2EE lock indicator
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .background(Color(0xFF10B981), shape = CircleShape)
                                        .align(Alignment.BottomEnd)
                                        .border(2.dp, if (isDarkMode) Color(0xFF0F172A) else Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Lock,
                                        contentDescription = "Encrypted",
                                        tint = Color.White,
                                        modifier = Modifier.size(10.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = contact.nickname.ifEmpty { contact.name.take(6) },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isDarkMode) Color.White else Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(60.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // Search bar & filtering
        item {
            TextField(
                value = searchQuery,
                onValueChange = onSearchQueryChanged,
                placeholder = { Text("搜尋聯絡人或暱稱...", fontSize = 13.sp) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp)
                    .testTag("search_field"),
                shape = RoundedCornerShape(12.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = if (isDarkMode) Color(0xFF1E293B) else Color(0xFFEDF2F7),
                    unfocusedContainerColor = if (isDarkMode) Color(0xFF1E293B) else Color(0xFFEDF2F7),
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search icon") },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChanged("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                }
            )
        }

        // Friend list section title header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "聯絡人頻道列表  •  ${filteredContacts.size} 人",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF475569)
                )
                IconButton(
                    onClick = onNewContactClicked,
                    modifier = Modifier
                        .size(32.dp)
                        .background(Color(0xFF10B981), shape = CircleShape)
                        .testTag("add_contact_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Friend", tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Empty state layout if no friends linked
        if (filteredContacts.isEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isDarkMode) Color(0xFF1E293B) else Color(0xFFF1F5F9)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Default.Face,
                            contentDescription = "Empty friends list",
                            tint = Color.Gray,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (searchQuery.isEmpty()) "尚未建立聯絡人！" else "查無此聯絡人",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isDarkMode) Color.White else Color(0xFF0F172A)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (searchQuery.isEmpty()) "點選右上方「+」按鈕，快速建立第一位加密通訊聯絡人，整合 LINE、IG 多平台通訊！" else "請重新輸入搜尋字眼",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            // Contacts items looping
            items(filteredContacts) { contact ->
                ContactListItemRow(
                    contact = contact,
                    isDarkMode = isDarkMode,
                    onClick = { viewModel.activeContact.value = contact },
                    onInspectSecurity = { onInspectSecurity(contact) },
                    onDelete = { viewModel.removeContact(contact) }
                )
            }
        }
    }
}

// Subordinate composable: Singlet contact item row
@Composable
fun ContactListItemRow(
    contact: FriendContact,
    isDarkMode: Boolean,
    onClick: () -> Unit,
    onInspectSecurity: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isDarkMode) Color(0xFF1E293B) else Color.White
        ),
        border = BorderStroke(1.dp, if (isDarkMode) Color(0xFF334155) else Color(0xFFE2E8F0))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Avatar profile
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(
                        Color(android.graphics.Color.parseColor(contact.avatarColorHex)),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = contact.name.take(1).uppercase(),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Body text containing name, nickname, primary platform handle
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = contact.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isDarkMode) Color.White else Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (contact.isPinned) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.Default.Favorite,
                            contentDescription = "Pinned icon",
                            tint = Color(0xFFE1306C),
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Small color circle for the platform channel
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(getPlatformColor(contact.primaryPlatform), shape = CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${getPlatformBadgeName(contact.primaryPlatform)}: " +
                                (when (contact.primaryPlatform) {
                                    "line" -> contact.lineUserId ?: contact.nickname
                                    "instagram" -> contact.igUsername ?: contact.nickname
                                    "messenger" -> contact.fbUserId ?: contact.nickname
                                    else -> contact.discordUserId ?: contact.nickname
                                }),
                        fontSize = 11.sp,
                        color = if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Right side active E2EE lock and inspection trigger
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onInspectSecurity) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = "E2EE encryption verification key",
                        tint = Color(0xFF10B981),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Remove contact",
                        tint = Color.Red.copy(alpha = 0.7f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

// -----------------------------------------------------
// SCREEN 2: INTEGRATED SOCIAL CHANNELS MANAGER
// -----------------------------------------------------
@Composable
fun AccountIntegrationScreen(
    viewModel: ChatViewModel,
    accounts: List<ChannelAccount>,
    isDarkMode: Boolean
) {
    var lineInUser by remember { mutableStateOf("") }
    var lineInNick by remember { mutableStateOf("") }
    
    var igInUser by remember { mutableStateOf("") }
    var igInNick by remember { mutableStateOf("") }

    var selectedPlatform by remember { mutableStateOf("line") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        ScreenHeader(
            title = "串接跨平台帳號",
            subtitle = "匯入 LINE、Instagram、FB Messenger 與 Discord 通訊憑證進行集成，實現統一後台通知與安全聊天記錄同步，一鍵免密通訊！",
            isDarkMode = isDarkMode
        )

        // Core linkage form
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isDarkMode) Color(0xFF1E293B) else Color.White
            ),
            border = BorderStroke(1.dp, if (isDarkMode) Color(0xFF334155) else Color(0xFFE2E8F0))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "建立新跨平台帳號通道",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isDarkMode) Color.White else Color(0xFF0F172A),
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                // Tab selectors
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                        .background(
                            if (isDarkMode) Color(0xFF0F172A) else Color(0xFFF1F5F9),
                            shape = RoundedCornerShape(10.dp)
                        )
                        .padding(4.dp)
                ) {
                    val plats = listOf("line", "instagram", "messenger", "discord")
                    plats.forEach { p ->
                        val active = selectedPlatform == p
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(32.dp)
                                .background(
                                    if (active) getPlatformColor(p) else Color.Transparent,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { selectedPlatform = p },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = getPlatformBadgeName(p),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.White else (if (isDarkMode) Color.Gray else Color.DarkGray)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = lineInUser,
                    onValueChange = { lineInUser = it },
                    label = { Text("平台帳號 ID / 通信代碼", fontSize = 12.sp) },
                    placeholder = { Text("例如: yen_hsin_1101", fontSize = 12.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("account_id_input"),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = getPlatformColor(selectedPlatform),
                        focusedLabelColor = getPlatformColor(selectedPlatform)
                    )
                )

                OutlinedTextField(
                    value = lineInNick,
                    onValueChange = { lineInNick = it },
                    label = { Text("自訂連線名稱 (別名)", fontSize = 12.sp) },
                    placeholder = { Text("例如: 麥延新 (個人主要)", fontSize = 12.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp)
                        .testTag("account_alias_input"),
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = getPlatformColor(selectedPlatform),
                        focusedLabelColor = getPlatformColor(selectedPlatform)
                    )
                )

                Button(
                    onClick = {
                        if (lineInUser.isNotBlank() && lineInNick.isNotBlank()) {
                            viewModel.addChannelAccount(selectedPlatform, lineInUser, lineInNick)
                            lineInUser = ""
                            lineInNick = ""
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("connect_account_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = getPlatformColor(selectedPlatform)
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Connect", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("串接新整合通道", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Existing synchronized accounts list
        Text(
            text = "已連結管道管理  •  ${accounts.size} 個整合管道",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF475569),
            modifier = Modifier.padding(bottom = 10.dp)
        )

        if (accounts.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (isDarkMode) Color(0xFF1E293B) else Color(0xFFF1F5F9)
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "尚無連結的跨平台管道憑證，請在上方新增帳號！",
                        fontSize = 12.sp,
                        color = Color.Gray,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            accounts.forEach { acc ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (isDarkMode) Color(0xFF334155) else Color(0xFFE2E8F0)),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isDarkMode) Color(0xFF0F172A) else Color.White
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Badge denoting platform
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .background(getPlatformColor(acc.platform), shape = CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = acc.platform.uppercase().take(2),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = acc.displayName,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isDarkMode) Color.White else Color(0xFF0F172A)
                            )
                            Text(
                                text = "帳號: ${acc.username} • 狀態: " + if (acc.isEnabled) "🟢 安全同步中" else "🔴 已中斷安全連接",
                                fontSize = 10.sp,
                                color = Color.Gray
                            )
                        }

                        // Sync enabled switch toggle
                        Switch(
                            checked = acc.isEnabled,
                            onCheckedChange = { viewModel.toggleChannelAccount(acc) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = Color(0xFF10B981)
                            )
                        )

                        Spacer(modifier = Modifier.width(4.dp))

                        IconButton(onClick = { viewModel.removeChannelAccount(acc) }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Wipe link",
                                tint = Color.Red.copy(alpha = 0.6f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------
// SCREEN 3: SECURITY CENTER & CIPHER INSIGHTS
// -----------------------------------------------------
@Composable
fun SecurityDashboardScreen(
    viewModel: ChatViewModel,
    contacts: List<FriendContact>,
    isDarkMode: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState())
    ) {
        ScreenHeader(
            title = "端對端加密 (E2EE) 管理中心",
            subtitle = "本 App 所有連線對話紀錄與朋友資訊皆在裝置本地自動進行 AES-256 加密。這裡可以用來核對各通訊夥伴的金鑰指紋或自訂安全共享種子，保障防窺探隱私保護！",
            isDarkMode = isDarkMode
        )

        // General E2EE info card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color(0xFF065F46).copy(alpha = 0.1f) // Dark emerald hue
            ),
            border = BorderStroke(1.5.dp, Color(0xFF10B981))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = "Lock",
                        tint = Color(0xFF10B981),
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "本機 AES-256 對稱加密防範",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF10B981)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "每當你發送消息，我們都會透過與該聯絡人核實的「獨特對等密碼種子」，採用 SHA-256 演算法導出專屬的雙向 Session Key，隨後透過 AES 演算法生成不可逆、防破解的密文保存在 SQLite (Room) 儲存庫。任何第三方、甚至系統後台元件都無法讀取未經解密的聊天文字。",
                    fontSize = 11.sp,
                    color = if (isDarkMode) Color(0xFFCBD5E1) else Color(0xFF334155),
                    lineHeight = 16.sp
                )
            }
        }

        // Active key fingerprints table
        Text(
            text = "對等聯絡人安全 Session 指紋對比",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (isDarkMode) Color(0xFF94A3B8) else Color(0xFF475569),
            modifier = Modifier.padding(bottom = 10.dp)
        )

        if (contacts.isEmpty()) {
            Text(
                "尚無聯絡人以核驗金鑰金屬。請先新增好友！",
                fontSize = 11.sp,
                color = Color.Gray,
                modifier = Modifier.padding(8.dp)
            )
        } else {
            contacts.forEach { contact ->
                // Derive fingerprint dynamically for view
                val keySpec = EncryptionHelper.deriveKey(contact.sharedSecret)
                val fp = EncryptionHelper.getFingerprint(keySpec)

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isDarkMode) Color(0xFF1E293B) else Color.White
                    ),
                    border = BorderStroke(1.dp, if (isDarkMode) Color(0xFF334155) else Color(0xFFE2E8F0))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = contact.name,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isDarkMode) Color.White else Color(0xFF0F172A)
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(Color(0xFF10B981), shape = CircleShape)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    "加密保護中",
                                    fontSize = 10.sp,
                                    color = Color(0xFF10B981),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "安全對話金鑰 (Seed): ${contact.sharedSecret}",
                            fontSize = 11.sp,
                            color = Color.Gray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        // Beautiful terminal style fingerprint box
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isDarkMode) Color(0xFF0F172A) else Color(0xFFF1F5F9),
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .padding(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Default.Lock,
                                    contentDescription = "Shield verified",
                                    tint = Color(0xFF10B981),
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Fingerprint: $fp",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (isDarkMode) Color(0xFF34D399) else Color(0xFF059669),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------
// COMPOSABLE COMPONENT: ACTIVE CHAT SCREEN WORKSPACE (SLIDE-UP OVERLAY)
// -----------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatWorkspaceView(
    viewModel: ChatViewModel,
    contact: FriendContact,
    isDarkMode: Boolean,
    onClose: () -> Unit,
    onInspectSecurity: (FriendContact) -> Unit
) {
    val messages by viewModel.currentMessages.collectAsState()
    val isTypingMap by viewModel.isTypingMap.collectAsState()
    val typing = isTypingMap[contact.id] ?: false

    var textInput by remember { mutableStateOf("") }
    var chosenPlatform by remember { mutableStateOf(contact.primaryPlatform) }

    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    // Determine platform options based on linked handles
    val platformOptions = remember(contact) {
        val list = mutableListOf<String>()
        if (contact.lineUserId != null) list.add("line")
        if (contact.igUsername != null) list.add("instagram")
        if (contact.fbUserId != null) list.add("messenger")
        if (contact.discordUserId != null) list.add("discord")
        if (list.isEmpty()) list.add(contact.primaryPlatform)
        list
    }

    // Scroll to bottom when message list changes
    LaunchedEffect(messages.size, typing) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isDarkMode) Color(0xFF0E131F) else Color(0xFFF1F5F9))
    ) {
        // Chat Header Top Bar
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isDarkMode) Color(0xFF161E2E) else Color.White
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("chat_back_button")) {
                    Icon(
                        Icons.Default.ArrowBack,
                        contentDescription = "Back",
                        tint = if (isDarkMode) Color.White else Color.Black
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Profile picture
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            Color(android.graphics.Color.parseColor(contact.avatarColorHex)),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = contact.name.take(1).uppercase(),
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                // Detail and title
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = contact.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isDarkMode) Color.White else Color(0xFF0F172A)
                    )
                    Text(
                        text = if (typing) "💬 正在輸入訊息中..." else "🔒 端對端本機加密中",
                        fontSize = 10.sp,
                        color = if (typing) Color(0xFF10B981) else Color.Gray,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Interactive Platform integration dropdown selector
                Box(
                    modifier = Modifier
                        .background(
                            getPlatformColor(chosenPlatform).copy(alpha = 0.15f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .border(1.dp, getPlatformColor(chosenPlatform), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    var dropdownExpanded by remember { mutableStateOf(false) }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { dropdownExpanded = true }
                    ) {
                        Text(
                            text = getPlatformBadgeName(chosenPlatform),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = getPlatformColor(chosenPlatform)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            Icons.Default.ArrowBack, // simple fallback rotate
                            contentDescription = "Arrow Platform list",
                            tint = getPlatformColor(chosenPlatform),
                            modifier = Modifier.size(10.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false },
                        modifier = Modifier.background(if (isDarkMode) Color(0xFF1E293B) else Color.White)
                    ) {
                        platformOptions.forEach { plat ->
                            DropdownMenuItem(
                                text = { Text(getPlatformBadgeName(plat), fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                onClick = {
                                    chosenPlatform = plat
                                    dropdownExpanded = false
                                },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(getPlatformColor(plat), shape = CircleShape)
                                    )
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Key inspectors button
                IconButton(onClick = { onInspectSecurity(contact) }) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = "Key configs",
                        tint = if (isDarkMode) Color.White.copy(alpha = 0.7f) else Color.DarkGray
                    )
                }
            }
        }

        // Messages scrolling view area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
        ) {
            if (messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Default.Lock,
                        contentDescription = "Lock illustration",
                        tint = Color.Gray.copy(alpha = 0.5f),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "無對話紀錄  •  端對端已加密",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isDarkMode) Color.LightGray else Color.DarkGray
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "在下方輸入框發送訊息，本機系統將自動採用對等的自訂 Session Seed「${contact.sharedSecret}」安全傳輸協議，安全對話將即時產生！",
                        fontSize = 11.sp,
                        color = Color.Gray,
                        textAlign = TextAlign.Center,
                        lineHeight = 16.sp
                    )
                }
            } else {
                var inspectingMessageCipher by remember { mutableStateOf<ChatMessage?>(null) }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 12.dp)
                ) {
                    items(messages) { msg ->
                        val decryptedValue = viewModel.getDecryptedText(msg, contact.sharedSecret)
                        ChatBubbleRow(
                            msg = msg,
                            text = decryptedValue,
                            isDarkMode = isDarkMode,
                            onInspectCipherClicked = { inspectingMessageCipher = msg }
                        )
                    }

                    if (typing) {
                        item {
                            TypingBubbleRow(contactName = contact.name, isDarkMode = isDarkMode)
                        }
                    }
                }

                // Inline popup showing encrypted cipher on tap
                inspectingMessageCipher?.let { cipherMsg ->
                    AlertDialog(
                        onDismissRequest = { inspectingMessageCipher = null },
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lock, contentDescription = "Lock", tint = Color(0xFF10B981))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("端對端密文封包剖析 (SQLite)", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                        },
                        text = {
                            Column {
                                Text("該對話由對等金鑰進行本機加密。以下是資料庫中實際保存的值，不佔任何純文字：", fontSize = 11.sp, color = Color.Gray)
                                Spacer(modifier = Modifier.height(10.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color(0xFF0F172A), shape = RoundedCornerShape(8.dp))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = cipherMsg.encryptedText,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color(0xFF34D399),
                                        modifier = Modifier.verticalScroll(rememberScrollState())
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "平台頻道: ${cipherMsg.platform.uppercase()} • 發送者: ${cipherMsg.senderName}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isDarkMode) Color.White else Color.Black
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { inspectingMessageCipher = null }) {
                                Text("確 認")
                            }
                        },
                        containerColor = if (isDarkMode) Color(0xFF1E293B) else Color.White
                    )
                }
            }
        }

        // Send Input Text Area Bar
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isDarkMode) Color(0xFF161E2E) else Color.White
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Circular icon indicating platform logo used to transmit
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(getPlatformColor(chosenPlatform), shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (chosenPlatform) {
                            "line" -> Icons.Default.Check
                            "instagram" -> Icons.Default.Favorite
                            "messenger" -> Icons.Default.Send
                            else -> Icons.Default.Warning
                        },
                        contentDescription = "Active network",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                TextField(
                    value = textInput,
                    onValueChange = { textInput = it },
                    placeholder = { Text("安全 E2EE 端對端加密輸入...", fontSize = 13.sp) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_input_field"),
                    maxLines = 4,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = {
                        if (textInput.isNotBlank()) {
                            viewModel.sendUserMessage(contact, textInput, chosenPlatform)
                            textInput = ""
                        }
                    })
                )

                Spacer(modifier = Modifier.width(6.dp))

                IconButton(
                    onClick = {
                        if (textInput.isNotBlank()) {
                            viewModel.sendUserMessage(contact, textInput, chosenPlatform)
                            textInput = ""
                        }
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .background(
                            if (textInput.isNotBlank()) getPlatformColor(chosenPlatform) else Color.Gray.copy(alpha = 0.3f),
                            shape = CircleShape
                        )
                        .testTag("send_message_button"),
                    enabled = textInput.isNotBlank()
                ) {
                    Icon(
                        Icons.Default.Send,
                        contentDescription = "Send secure message",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

// Single bubble composable for Chat bubble
@Composable
fun ChatBubbleRow(
    msg: ChatMessage,
    text: String,
    isDarkMode: Boolean,
    onInspectCipherClicked: () -> Unit
) {
    val isMe = msg.isFromUser
    val alignment = if (isMe) Alignment.End else Alignment.Start

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalAlignment = alignment
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
            modifier = Modifier.fillMaxWidth(0.85f)
        ) {
            if (!isMe) {
                // Show platform dot next to bubble
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp, bottom = 4.dp)
                        .size(8.dp)
                        .background(getPlatformColor(msg.platform), shape = CircleShape)
                )
            }

            // Msg Box container
            Card(
                onClick = onInspectCipherClicked,
                shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = if (isMe) 16.dp else 2.dp,
                    bottomEnd = if (isMe) 2.dp else 16.dp
                ),
                colors = CardDefaults.cardColors(
                    containerColor = if (isMe) {
                        getPlatformColor(msg.platform)
                    } else {
                        if (isDarkMode) Color(0xFF1E293B) else Color.White
                    }
                ),
                border = if (!isMe) BorderStroke(1.dp, if (isDarkMode) Color(0xFF334155) else Color(0xFFE2E8F0)) else null
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = text,
                        fontSize = 13.sp,
                        color = if (isMe) Color.White else (if (isDarkMode) Color.White else Color(0xFF0F172A)),
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = "Encrypted packet",
                            tint = if (isMe) Color.White.copy(alpha = 0.6f) else Color(0xFF10B981),
                            modifier = Modifier.size(9.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = getPlatformBadgeName(msg.platform) + " • E2EE",
                            fontSize = 8.sp,
                            color = if (isMe) Color.White.copy(alpha = 0.6f) else Color.Gray,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (isMe) {
                Box(
                    modifier = Modifier
                        .padding(start = 6.dp, bottom = 4.dp)
                        .size(8.dp)
                        .background(getPlatformColor(msg.platform), shape = CircleShape)
                )
            }
        }
    }
}

// Simulated typing bubble
@Composable
fun TypingBubbleRow(contactName: String, isDarkMode: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Box(
            modifier = Modifier
                .padding(end = 6.dp, bottom = 4.dp)
                .size(8.dp)
                .background(Color.Gray, shape = CircleShape)
        )
        Card(
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 2.dp, bottomEnd = 16.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (isDarkMode) Color(0xFF1E293B) else Color.White
            ),
            border = BorderStroke(1.dp, if (isDarkMode) Color(0xFF334155) else Color(0xFFE2E8F0))
        ) {
            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "$contactName 正在輸入訊息",
                    fontSize = 11.sp,
                    color = Color.Gray,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.width(4.dp))
                // Beautiful loading dots simulation.
                Text(".", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                Text(".", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
                Text(".", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF10B981))
            }
        }
    }
}

// -----------------------------------------------------
// FLOATING IN-APP BRAND BANNER NOTIFICATION ALERT
// -----------------------------------------------------
@Composable
fun InAppNotificationBanner(
    notif: InAppNotification,
    isDarkMode: Boolean,
    onDismiss: () -> Unit,
    onViewChat: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onViewChat() }
            .testTag("notification_banner"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isDarkMode) Color(0xFF1E293B) else Color.White
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        border = BorderStroke(1.5.dp, getPlatformColor(notif.platform))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Circle Logo denoting platform
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(getPlatformColor(notif.platform), shape = CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Default.Notifications,
                    contentDescription = "New notify",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = notif.senderName,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        color = if (isDarkMode) Color.White else Color(0xFF0F172A)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .background(getPlatformColor(notif.platform), shape = RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = getPlatformBadgeName(notif.platform),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = notif.text,
                    fontSize = 12.sp,
                    color = Color.Gray,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Close alert", tint = Color.Gray)
            }
        }
    }
}

// -----------------------------------------------------
// CREATE NEW CONTACT DIALOG
// -----------------------------------------------------
@Composable
fun CreateContactDialog(
    isDarkMode: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        nickname: String,
        colorHex: String,
        secret: String,
        lineId: String?,
        igId: String?,
        fbId: String?,
        discordId: String?,
        primaryPlatform: String
    ) -> Unit
) {
    var inName by remember { mutableStateOf("") }
    var inNick by remember { mutableStateOf("") }
    var inSecret by remember { mutableStateOf("omnichat-secure-private-seed-default") }

    var inLineId by remember { mutableStateOf("") }
    var inIgId by remember { mutableStateOf("") }
    var inFbId by remember { mutableStateOf("") }
    var inDiscordId by remember { mutableStateOf("") }

    var selectedColorHex by remember { mutableStateOf("#3B82F6") } // Default Blue
    var chosenPlat by remember { mutableStateOf("line") }

    val colorOptions = listOf(
        "#3B82F6", // Blue
        "#10B981", // Green
        "#EC4899", // Pink
        "#8B5CF6", // Purple
        "#EF4444", // Red
        "#F59E0B"  // Amber
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Add, contentDescription = "Add friend icon", tint = Color(0xFF10B981))
                Spacer(modifier = Modifier.width(8.dp))
                Text("新增加密整合聯絡人", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "設定好友的資料與跨平台通訊 ID，系統將自動連結 LINE/Instagram/Discord 精選對話！",
                    fontSize = 11.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                OutlinedTextField(
                    value = inName,
                    onValueChange = { inName = it },
                    label = { Text("真實姓名 *", fontSize = 12.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .testTag("dialog_name_input"),
                    singleLine = true
                )

                OutlinedTextField(
                    value = inNick,
                    onValueChange = { inNick = it },
                    label = { Text("通訊暱稱", fontSize = 12.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    singleLine = true
                )

                OutlinedTextField(
                    value = inSecret,
                    onValueChange = { inSecret = it },
                    label = { Text("本地對等加密 Seed 金鑰", fontSize = 12.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(6.dp))

                // Avatar colors selection
                Text("選擇大頭照色調", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    colorOptions.forEach { hex ->
                        val selected = selectedColorHex == hex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .background(Color(android.graphics.Color.parseColor(hex)), shape = CircleShape)
                                .border(
                                    2.dp,
                                    if (selected) (if (isDarkMode) Color.White else Color.Black) else Color.Transparent,
                                    CircleShape
                                )
                                .clickable { selectedColorHex = hex }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text("跨平台通訊帳號配對 (至少填寫一項)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = inLineId,
                    onValueChange = { inLineId = it },
                    label = { Text("LINE User ID Value", fontSize = 11.sp) },
                    placeholder = { Text("例如: an_line_01", fontSize = 11.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    singleLine = true,
                    leadingIcon = { Box(modifier = Modifier.size(6.dp).background(getPlatformColor("line"), shape = CircleShape)) }
                )

                OutlinedTextField(
                    value = inIgId,
                    onValueChange = { inIgId = it },
                    label = { Text("Instagram Username ID", fontSize = 11.sp) },
                    placeholder = { Text("例如: an_ig_01", fontSize = 11.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    singleLine = true,
                    leadingIcon = { Box(modifier = Modifier.size(6.dp).background(getPlatformColor("instagram"), shape = CircleShape)) }
                )

                OutlinedTextField(
                    value = inFbId,
                    onValueChange = { inFbId = it },
                    label = { Text("FB Messenger UID Value", fontSize = 11.sp) },
                    placeholder = { Text("例如: fb_anderson_01", fontSize = 11.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                    singleLine = true,
                    leadingIcon = { Box(modifier = Modifier.size(6.dp).background(getPlatformColor("messenger"), shape = CircleShape)) }
                )

                OutlinedTextField(
                    value = inDiscordId,
                    onValueChange = { inDiscordId = it },
                    label = { Text("Discord Username Handle", fontSize = 11.sp) },
                    placeholder = { Text("例如: alex#4491", fontSize = 11.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    singleLine = true,
                    leadingIcon = { Box(modifier = Modifier.size(6.dp).background(getPlatformColor("discord"), shape = CircleShape)) }
                )

                Text("預設首選聯絡管道", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val pList = listOf("line", "instagram", "messenger", "discord")
                    pList.forEach { p ->
                        val active = chosenPlat == p
                        Box(
                            modifier = Modifier
                                .background(
                                    if (active) getPlatformColor(p) else (if (isDarkMode) Color(0xFF1E293B) else Color(0xFFEDF2F7)),
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { chosenPlat = p }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = getPlatformBadgeName(p),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (active) Color.White else Color.Gray
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (inName.isNotBlank()) {
                        onConfirm(
                            inName,
                            inNick,
                            selectedColorHex,
                            inSecret,
                            inLineId,
                            inIgId,
                            inFbId,
                            inDiscordId,
                            chosenPlat
                        )
                    }
                },
                enabled = inName.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
            ) {
                Text("建立好友")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取 消")
            }
        },
        containerColor = if (isDarkMode) Color(0xFF1E293B) else Color.White
    )
}

// -----------------------------------------------------
// SECURITY KEY INSPECTOR / MODIFIER DIALOG
// -----------------------------------------------------
@Composable
fun SecurityInspectorDialog(
    contact: FriendContact,
    isDarkMode: Boolean,
    onDismiss: () -> Unit,
    onUpdateSecret: (String) -> Unit
) {
    var inSecret by remember { mutableStateOf(contact.sharedSecret) }

    // Derive fingerprint live
    val keySpec = remember(inSecret) { EncryptionHelper.deriveKey(inSecret) }
    val fingerprint = remember(keySpec) { EncryptionHelper.getFingerprint(keySpec) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Lock, contentDescription = "Shield", tint = Color(0xFF10B981))
                Spacer(modifier = Modifier.width(8.dp))
                Text("加密 Session 金鑰核對", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column {
                Text(
                    text = "聯絡人: ${contact.name}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isDarkMode) Color.White else Color.Black
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "在此可以自訂該通訊通道的金鑰種子。對話雙方必須擁有相同的 Session Seed 方可核對指紋並解密純文本。更新後將立即使所有本機對話紀錄採用新密碼加解密！",
                    fontSize = 11.sp,
                    color = Color.Gray,
                    lineHeight = 16.sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = inSecret,
                    onValueChange = { inSecret = it },
                    label = { Text("對等 AES 密鑰種子", fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text("SHA-256 對稱密鑰指紋對比：", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                Spacer(modifier = Modifier.height(4.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isDarkMode) Color(0xFF0F172A) else Color(0xFFF1F5F9),
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(10.dp)
                ) {
                    Text(
                        text = fingerprint,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color(0xFF10B981),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onUpdateSecret(inSecret) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981))
            ) {
                Text("更新密鑰")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取 消")
            }
        },
        containerColor = if (isDarkMode) Color(0xFF1E293B) else Color.White
    )
}

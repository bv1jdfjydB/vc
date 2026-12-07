package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import coil.compose.AsyncImage
import com.example.data.local.entities.UserProfileEntity
import com.example.data.model.AppNotification
import com.example.data.model.FriendRequestItem
import com.example.data.model.NotificationType
import com.example.data.model.ProfileMode
import com.example.data.repository.AuthState
import com.example.service.LitproBackgroundSyncService
import com.example.ui.components.*
import com.example.ui.localization.LocalStrings
import com.example.ui.localization.LocalizationManager
import com.example.ui.localization.LocalizationProvider
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val context = LocalContext.current
            val localizationManager = remember { LocalizationManager.getInstance(context) }

            LocalizationProvider(localizationManager = localizationManager) {
                BizConnectThemeManager {
                    val authState by viewModel.authState.collectAsStateWithLifecycle()
                    val passwordResetState by viewModel.passwordResetState.collectAsStateWithLifecycle()
                    val isEmailVerificationPending by viewModel.isEmailVerificationPending.collectAsStateWithLifecycle()
                    val emailVerificationState by viewModel.emailVerificationState.collectAsStateWithLifecycle()
                    val savedAccounts by viewModel.savedAccounts.collectAsStateWithLifecycle()
                    val savedDraft by viewModel.savedRegistrationDraft.collectAsStateWithLifecycle()
                    val firebaseUser by viewModel.currentFirebaseUserFlow
                        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
                    val systemInDark = isSystemInDarkTheme()

                    if (firebaseUser == null || isEmailVerificationPending) {
                        AuthScreen(
                            authState = authState,
                            passwordResetState = passwordResetState,
                            savedAccounts = savedAccounts,
                            savedRegistrationDraft = savedDraft,
                            onSaveRegistrationDraft = { draft -> viewModel.updateRegistrationDraft(draft) },
                            onPasswordSignIn = { identifier, password ->
                                viewModel.signInWithIdentifierAndPassword(identifier, password)
                            },
                            onRegisterWithEmail = { name, handle, email, phone, password, wilaya ->
                                viewModel.registerWithEmailAndPassword(name, handle, email, phone, password, wilaya)
                            },
                            onGoogleSignIn = { viewModel.signInWithGoogle(context) },
                            onRegisterWithGoogle = { name, handle, phone, wilaya ->
                                viewModel.registerWithGoogle(context, name, handle, phone, wilaya)
                            },
                            onSendPasswordReset = { email ->
                                viewModel.sendPasswordResetEmail(email)
                            },
                            onVerifyPasswordResetCode = { code ->
                                viewModel.verifyPasswordResetCode(code)
                            },
                            onConfirmPasswordReset = { code, newPassword ->
                                viewModel.confirmPasswordReset(code, newPassword)
                            },
                            onResetPasswordState = { viewModel.resetPasswordResetState() },
                            onAttemptAutoSignIn = { viewModel.attemptAutoSignIn(context) },
                            onDismissError = { viewModel.clearAuthError() },
                            onToggleTheme = { viewModel.toggleTheme(systemInDark) },
                            isEmailVerificationRequired = isEmailVerificationPending,
                            verificationEmail = firebaseUser?.email.orEmpty(),
                            emailVerificationState = emailVerificationState,
                            onSendEmailVerificationCode = { viewModel.sendEmailVerificationCode() },
                            onVerifyEmailCode = { code -> viewModel.verifyEmailCode(code) },
                            onCheckEmailVerified = { viewModel.checkEmailVerification() },
                            onCancelEmailVerification = { viewModel.cancelEmailVerification(context) }
                        )
                    } else {
                        val uid = firebaseUser!!.uid
                        LaunchedEffect(uid) {
                            viewModel.handleNotificationIntent(intent)
                        }
                        key(uid) {
                            BizConnectApp(viewModel = viewModel, currentUserId = uid)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.handleNotificationIntent(intent)
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) {
            viewModel.releaseCallResourcesOnAppKill()
        }
        super.onDestroy()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BizConnectApp(
    viewModel: MainViewModel,
    currentUserId: String
) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val allUsers by viewModel.allUsers.collectAsStateWithLifecycle()
    val voiceRooms by viewModel.voiceRooms.collectAsStateWithLifecycle()
    val activeRoom by viewModel.activeRoom.collectAsStateWithLifecycle()
    val isMicMuted by viewModel.isMicMuted.collectAsStateWithLifecycle()
    val isHandRaised by viewModel.isHandRaised.collectAsStateWithLifecycle()
    val isSpeakerphoneEnabled by viewModel.isSpeakerphoneEnabled.collectAsStateWithLifecycle()
    val investmentSignalsCount by viewModel.investmentSignalsCount.collectAsStateWithLifecycle()
    val isBroadcaster by viewModel.isBroadcaster.collectAsStateWithLifecycle()
    val raisedHandsList by viewModel.raisedHands.collectAsStateWithLifecycle()
    val stageSpeakersList by viewModel.stageSpeakers.collectAsStateWithLifecycle()
    val roomMessagesList by viewModel.roomMessages.collectAsStateWithLifecycle()
    val voiceRoomRemoteUsers by viewModel.voiceRoomRemoteUsers.collectAsStateWithLifecycle()
    val voiceRoomError by viewModel.voiceRoomError.collectAsStateWithLifecycle()
    val activeSpeakingUids by viewModel.activeSpeakingUids.collectAsStateWithLifecycle()
    val speakerVolumes by viewModel.speakerVolumes.collectAsStateWithLifecycle()

    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingOperationsCount by viewModel.pendingOperationsCount.collectAsStateWithLifecycle()
    val connectionType by viewModel.connectionType.collectAsStateWithLifecycle()
    val isPeerTyping by viewModel.isPeerTyping.collectAsStateWithLifecycle()
    val typingPeerIds by viewModel.typingPeerIds.collectAsStateWithLifecycle()

    val selectedPeer by viewModel.selectedPeer.collectAsStateWithLifecycle()
    val currentMessages by viewModel.currentConversation.collectAsStateWithLifecycle()
    val allActiveMessages by viewModel.allActiveMessages.collectAsStateWithLifecycle()

    val allPosts by viewModel.allPosts.collectAsStateWithLifecycle()
    val pagedFeedPosts = viewModel.pagedFeedPosts.collectAsLazyPagingItems()
    val pagedPostComments = viewModel.pagedPostComments.collectAsLazyPagingItems()
    val reels by viewModel.reels.collectAsStateWithLifecycle()
    val postComments by viewModel.postComments.collectAsStateWithLifecycle()
    val contextFilteredPosts by viewModel.contextFilteredPosts.collectAsStateWithLifecycle()
    val contextFilteredStories by viewModel.contextFilteredStories.collectAsStateWithLifecycle()
    val activeProfileMode by viewModel.activeProfileMode.collectAsStateWithLifecycle()
    val feedContextModeOnly by viewModel.feedContextModeOnly.collectAsStateWithLifecycle()
    val latestKyc by viewModel.latestKyc.collectAsStateWithLifecycle()

    // New domain entities
    val craftsmen by viewModel.craftsmen.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val jobs by viewModel.jobs.collectAsStateWithLifecycle()
    val wholesaleProducts by viewModel.wholesaleProducts.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val followingUserIds by viewModel.followingUserIds.collectAsStateWithLifecycle()
    val followersUserIds by viewModel.followersUserIds.collectAsStateWithLifecycle()
    val friendSuggestions by viewModel.friendSuggestions.collectAsStateWithLifecycle()
    val savedPostIds by viewModel.savedPostIds.collectAsStateWithLifecycle()
    val savedAccounts by viewModel.savedAccounts.collectAsStateWithLifecycle()
    val incomingFriendRequests by viewModel.incomingFriendRequests.collectAsStateWithLifecycle()
    val sentFriendRequests by viewModel.sentFriendRequests.collectAsStateWithLifecycle()
    val activeVideoCall by viewModel.activeVideoCall.collectAsStateWithLifecycle()
    val incomingVideoCall by viewModel.incomingVideoCall.collectAsStateWithLifecycle()
    val isCallMicMuted by viewModel.isCallMicMuted.collectAsStateWithLifecycle()
    val isCallCameraOn by viewModel.isCallCameraOn.collectAsStateWithLifecycle()
    val remoteVideoUid by viewModel.remoteVideoUid.collectAsStateWithLifecycle()
    val isRemoteVideoEnabled by viewModel.isRemoteVideoEnabled.collectAsStateWithLifecycle()
    val videoCallError by viewModel.videoCallError.collectAsStateWithLifecycle()
    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val storeOrders by viewModel.storeOrders.collectAsStateWithLifecycle()
    val userSubscription by viewModel.userSubscription.collectAsStateWithLifecycle()
    val isAdmin by viewModel.isAdmin.collectAsStateWithLifecycle()
    val moderationReports by viewModel.moderationReports.collectAsStateWithLifecycle()
    val transportAccounts by viewModel.transportAccounts.collectAsStateWithLifecycle()
    val myTransportAccount by viewModel.myTransportAccount.collectAsStateWithLifecycle()
    val myTransportRides by viewModel.myTransportRides.collectAsStateWithLifecycle()
    val openTransportRides by viewModel.openTransportRides.collectAsStateWithLifecycle()
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val activeGroup by viewModel.activeGroup.collectAsStateWithLifecycle()
    val activeGroupMessages by viewModel.activeGroupMessages.collectAsStateWithLifecycle()

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val systemInDark = isSystemInDarkTheme()
    val isDark = LocalIsDarkTheme.current
    val context = LocalContext.current
    val strings = LocalStrings.current

    var showCreateModal by remember { mutableStateOf(false) }
    var createModalInitialType by remember { mutableStateOf(CreateContentType.SELECT) }
    var selectedReelPostIdForComments by remember { mutableStateOf<String?>(null) }
    var showCreateStoryFromModal by remember { mutableStateOf(false) }
    var showArchitectureBlueprint by remember { mutableStateOf(false) }
    var showProfileSetup by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }
    val openNotificationsSheetEvent by viewModel.openNotificationsSheetEvent.collectAsStateWithLifecycle()
    LaunchedEffect(openNotificationsSheetEvent) {
        if (openNotificationsSheetEvent) {
            showNotificationsSheet = true
            viewModel.consumeOpenNotificationsSheetEvent()
        }
    }
    var showKycVerification by remember { mutableStateOf(false) }
    var showStoreScreen by remember { mutableStateOf(false) }
    var storeInitialTabIndex by remember { mutableIntStateOf(0) }
    var showRideRequestScreen by remember { mutableStateOf(false) }
    var showDriverDashboardScreen by remember { mutableStateOf(false) }
    var showPremiumScreen by remember { mutableStateOf(false) }
    var showAdminModerationScreen by remember { mutableStateOf(false) }
    var inspectedPeerProfile by remember { mutableStateOf<UserProfileEntity?>(null) }
    var activePitchRoomForSheet by remember { mutableStateOf<com.example.data.local.entities.VoiceRoomEntity?>(null) }
    var activeMessageBanner by remember { mutableStateOf<AppNotification?>(null) }
    val seenBannerNotificationIds = remember { mutableStateListOf<String>() }

    LaunchedEffect(notifications, selectedPeer, selectedTab) {
        val newestUnread = notifications.firstOrNull { notif ->
            !notif.isRead &&
                notif.type == NotificationType.NEW_MESSAGE &&
                !seenBannerNotificationIds.contains(notif.id) &&
                selectedPeer?.id != notif.relatedUserId
        }
        if (newestUnread != null) {
            seenBannerNotificationIds.add(newestUnread.id)
            activeMessageBanner = newestUnread
        }
    }

    LaunchedEffect(activeMessageBanner) {
        if (activeMessageBanner != null) {
            delay(4500L)
            activeMessageBanner = null
        }
    }

    val cryptoError by com.example.util.CryptoEncryptionManager.lastError.collectAsStateWithLifecycle()
    LaunchedEffect(cryptoError) {
        cryptoError?.let { msg ->
            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
            com.example.util.CryptoEncryptionManager.clearLastError()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(currentUserId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        LitproBackgroundSyncService.start(context, currentUserId)
    }

    val peers = remember(allUsers, currentUserId) {
        allUsers.filter { it.id != currentUserId }
    }

    if (currentUser == null) {
        FrostedGlassBackground {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = IndigoAccent)
            }
        }
        return
    }

    if (!currentUser!!.isProfileCompleted) {
        OnboardingSetupScreen(
            currentUser = currentUser!!,
            allUsersWithPhone = allUsers.filter { it.id != currentUserId && it.phone.isNotBlank() },
            onCompleteProfile = { name, handle, bio, wilaya, avatarUrl ->
                viewModel.completeOnboarding(name, handle, bio, wilaya, avatarUrl)
            },
            onSendFriendRequest = { userId ->
                viewModel.sendFriendRequest(userId)
            }
        )
        return
    }

    if (showProfileSetup) {
        UserProfileSetupScreen(
            currentProfile = currentUser,
            onSaveProfile = { updated -> viewModel.updateUserProfile(updated) },
            onBack = { showProfileSetup = false }
        )
        return
    }

    if (showKycVerification) {
        KycVerificationScreen(
            user = currentUser,
            latestKyc = latestKyc,
            onSubmitKyc = { entityType, regNum, taxId, docUri ->
                viewModel.submitKycDocument(entityType, regNum, taxId, docUri)
                showKycVerification = false
            },
            onNavigateBack = { showKycVerification = false }
        )
        return
    }

    BackHandler(
        enabled = activeRoom == null &&
            activeGroup == null &&
            selectedPeer == null &&
            !showRideRequestScreen &&
            !showDriverDashboardScreen &&
            selectedTab != 0
    ) {
        viewModel.selectedTab.value = 0
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
        ConnectivityStatusBanner(
            isOnline = isOnline,
            pendingCount = pendingOperationsCount,
            onRetrySync = { viewModel.triggerPendingSyncNow() }
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
    Scaffold(
        topBar = {
            if (activeRoom == null &&
                activeGroup == null &&
                selectedPeer == null &&
                !showRideRequestScreen &&
                !showDriverDashboardScreen &&
                selectedTab == 0
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Left: Royal Crown & Chat Bubble litpro brand mark
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.litpro_app_icon),
                                contentDescription = "litpro",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Text(
                                text = "litpro",
                                fontWeight = FontWeight.Black,
                                fontSize = 22.sp,
                                letterSpacing = (-0.5).sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        // Right Action Icons: Store, Notifications, Direct Messages, Theme, Settings
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(0.dp)
                        ) {
                            // E-Commerce Store & Yassir Transport Shortcut
                            val cartCount = remember(cartItems) { cartItems.sumOf { it.quantity } }
                            IconButton(
                                onClick = {
                                    storeInitialTabIndex = 0
                                    showStoreScreen = true
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("topbar_store_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (cartCount > 0) {
                                            Badge(
                                                containerColor = EmeraldPrimary,
                                                contentColor = Color.White
                                            ) {
                                                Text("$cartCount")
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ShoppingBag,
                                        contentDescription = strings.marketsShortcut,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            // Notifications (Heart / Activity + Incoming Friend Requests)
                            IconButton(
                                onClick = { showNotificationsSheet = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("notifications_bell_button")
                            ) {
                                val unreadCount = notifications.count { !it.isRead } + incomingFriendRequests.size
                                BadgedBox(
                                    badge = {
                                        if (unreadCount > 0) {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.error,
                                                contentColor = Color.White
                                            ) {
                                                Text("$unreadCount")
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.FavoriteBorder,
                                        contentDescription = "الإشعارات",
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }

                            // Direct Messages (Instagram DM Paper-Plane Icon)
                            val totalUnreadCount = remember(allActiveMessages, currentUser, currentUserId) {
                                val myId = currentUser?.id ?: currentUserId
                                allActiveMessages.count { it.receiverId == myId && !it.isRead && !it.isSelfDestructed }
                            }
                            IconButton(
                                onClick = { viewModel.selectedTab.value = 2 },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("messages_tab_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (totalUnreadCount > 0) {
                                            Badge(
                                                containerColor = MaterialTheme.colorScheme.error,
                                                contentColor = Color.White
                                            ) {
                                                Text("$totalUnreadCount")
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.Send,
                                        contentDescription = strings.messagesTitle,
                                        tint = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(23.dp)
                                    )
                                }
                            }

                            // Theme Toggle (Day / Night)
                            IconButton(
                                onClick = {
                                    viewModel.toggleTheme(systemInDark)
                                    val willBeDark = !isDark
                                    android.widget.Toast.makeText(
                                        context,
                                        if (willBeDark) strings.darkModeOn else strings.lightModeOn,
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = if (isDark) Icons.Default.WbSunny else Icons.Default.NightsStay,
                                    contentDescription = "Theme Mode",
                                    tint = if (isDark) Color(0xFFFBBF24) else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(21.dp)
                                )
                            }

                            // Settings (contains Business tools, Wholesale, Theme, Languages...)
                            IconButton(
                                onClick = { showSettingsDialog = true },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Settings,
                                    contentDescription = strings.settingsMenu,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    // Offline Warning
                    if (!isOnline) {
                        Surface(
                            color = Color(0xFF27272A),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.WifiOff, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Text(strings.offlineBanner, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                TextButton(onClick = { viewModel.refreshInternetConnection() }) {
                                    Text(strings.retry, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                }
            }
        },
        bottomBar = {
            if (activeRoom == null &&
                activeGroup == null &&
                selectedPeer == null &&
                !showRideRequestScreen &&
                !showDriverDashboardScreen &&
                selectedTab != 2
            ) {
                val navIndicatorColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp
                ) {
                    // 1. Home Feed
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { viewModel.selectedTab.value = 0 },
                        icon = {
                            Icon(
                                imageVector = if (selectedTab == 0) Icons.Default.Home else Icons.Outlined.Home,
                                contentDescription = strings.navHome,
                                modifier = Modifier.size(26.dp)
                            )
                        },
                        label = {
                            Text(
                                text = strings.navHome,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onSurface,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            indicatorColor = navIndicatorColor
                        )
                    )

                    // 2. Search / Explore
                    NavigationBarItem(
                        selected = selectedTab == 4,
                        onClick = { viewModel.selectedTab.value = 4 },
                        icon = {
                            Icon(
                                imageVector = if (selectedTab == 4) Icons.Default.Search else Icons.Outlined.Search,
                                contentDescription = strings.navExplore,
                                modifier = Modifier.size(26.dp)
                            )
                        },
                        label = {
                            Text(
                                text = strings.navExplore,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = if (selectedTab == 4) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onSurface,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            indicatorColor = navIndicatorColor
                        )
                    )

                    // 3. Create (+) Story / Post
                    NavigationBarItem(
                        selected = false,
                        onClick = {
                            createModalInitialType = CreateContentType.SELECT
                            showCreateModal = true
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Outlined.AddBox,
                                contentDescription = strings.navCreate,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(27.dp)
                            )
                        },
                        label = {
                            Text(
                                text = strings.navCreate,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onSurface,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurface,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = Color.Transparent
                        )
                    )

                    // 4. Reels
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { viewModel.selectedTab.value = 1 },
                        icon = {
                            Icon(
                                imageVector = if (selectedTab == 1) Icons.Default.Movie else Icons.Outlined.Movie,
                                contentDescription = strings.navReels,
                                modifier = Modifier.size(25.dp)
                            )
                        },
                        label = {
                            Text(
                                text = strings.navReels,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onSurface,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            indicatorColor = navIndicatorColor
                        )
                    )

                    // 5. Profile
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { viewModel.selectedTab.value = 3 },
                        icon = {
                            Icon(
                                imageVector = if (selectedTab == 3) Icons.Default.AccountCircle else Icons.Outlined.AccountCircle,
                                contentDescription = strings.navProfile,
                                modifier = Modifier.size(26.dp)
                            )
                        },
                        label = {
                            Text(
                                text = strings.navProfile,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = if (selectedTab == 3) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onSurface,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            unselectedTextColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                            indicatorColor = navIndicatorColor
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            when {
                // View 1: Active Voice Pitch Room
                activeRoom != null -> {
                    ActiveRoomView(
                        room = activeRoom!!,
                        isMicMuted = isMicMuted,
                        isHandRaised = isHandRaised,
                        investmentInterestCount = investmentSignalsCount,
                        isSpeakerphoneEnabled = isSpeakerphoneEnabled,
                        isBroadcaster = isBroadcaster,
                        currentUserId = currentUser?.id ?: currentUserId,
                        currentUserName = currentUser?.name.orEmpty().ifBlank { "أنت" },
                        raisedHandsList = raisedHandsList,
                        stageSpeakersList = stageSpeakersList,
                        remoteUsers = voiceRoomRemoteUsers,
                        roomMessagesList = roomMessagesList,
                        activeSpeakingUids = activeSpeakingUids,
                        speakerVolumes = speakerVolumes,
                        connectionError = voiceRoomError,
                        onToggleMic = { viewModel.toggleMic() },
                        onToggleSpeakerphone = { viewModel.toggleSpeakerphone() },
                        onToggleHandRaise = { viewModel.toggleHandRaise() },
                        onSignalInterest = { viewModel.signalInvestmentInterest() },
                        onLeaveRoom = { viewModel.leaveVoiceRoom() },
                        onAcceptHandRaise = { user -> viewModel.acceptRaisedHand(user) },
                        onLowerHand = { user -> viewModel.lowerHandForUser(user) },
                        onSendChatMessage = { msg -> viewModel.sendRoomMessage(msg) }
                    )
                }

                // View 2: Active Ephemeral Chat View
                selectedPeer != null -> {
                    EphemeralChatView(
                        peer = selectedPeer!!,
                        messages = currentMessages,
                        onSendMessage = { text, mediaType, ttlHours, isBurnOnRead, countdownSeconds ->
                            viewModel.sendEphemeralMessage(text, mediaType, ttlHours, isBurnOnRead, countdownSeconds)
                        },
                        onBack = { viewModel.selectedPeer.value = null },
                        onSelfDestruct = { msgId ->
                            viewModel.markMessageSelfDestructed(msgId)
                        },
                        onReadAndBurn = { msgId, countdownSeconds ->
                            viewModel.readAndBurnMessage(msgId, countdownSeconds)
                        },
                        onTriggerCleanup = {
                            viewModel.triggerManualCleanup()
                        },
                        currentUserId = currentUser?.id ?: currentUserId,
                        onMarkAsRead = { msgId ->
                            viewModel.markMessageAsRead(msgId)
                        },
                        onSimulatePeerRead = { msgId ->
                            viewModel.simulatePeerRead(msgId)
                        },
                        onSimulateAllRead = {
                            viewModel.simulateAllReadForCurrentPeer()
                        },
                        isPeerTyping = isPeerTyping == selectedPeer?.id,
                        onTypingChanged = { typing ->
                            selectedPeer?.id?.let { peerId ->
                                viewModel.updateOutgoingTypingStatus(peerId, typing)
                            }
                        },
                        isOnline = isOnline,
                        onToggleSaveMessage = { msgId, currentSaved ->
                            viewModel.toggleSaveMessage(msgId, currentSaved)
                        },
                        onToggleReaction = { msgId, emoji ->
                            viewModel.toggleMessageReaction(msgId, emoji)
                        },
                        onOpenPeerProfile = {
                            inspectedPeerProfile = selectedPeer
                        },
                        onStartVideoCall = {
                            selectedPeer?.let { peer -> viewModel.startVideoCall(peer) }
                        },
                        onSendVoiceMessage = { audioUrl, contentPayload, durationMs, waveform, ttlHours, isBurnOnRead, countdownSeconds, msgId ->
                            val secsTotal = (durationMs / 1000L).coerceAtLeast(1L)
                            val label = String.format("%02d:%02d", secsTotal / 60L, secsTotal % 60L)
                            val finalContent = contentPayload.ifBlank { label }
                            viewModel.sendEphemeralMessage(
                                content = finalContent,
                                mediaType = "VOICE",
                                ttlHours = ttlHours,
                                isBurnOnRead = isBurnOnRead,
                                burnCountdownSeconds = countdownSeconds,
                                audioUrl = audioUrl,
                                durationMs = durationMs,
                                waveform = waveform,
                                messageId = msgId
                            )
                        },
                        onQueueOfflineVoice = { filePath, durationMs, waveform, ttlHours, isBurnOnRead, countdownSeconds, msgId ->
                            viewModel.queuePendingVoiceMessage(
                                filePath = filePath,
                                durationMs = durationMs,
                                waveform = waveform,
                                ttlHours = ttlHours,
                                isBurnOnRead = isBurnOnRead,
                                countdownSeconds = countdownSeconds,
                                messageId = msgId
                            )
                        },
                        onQueueOfflineMedia = { rawUri, mediaType, ttlHours, isBurnOnRead, countdownSeconds, msgId ->
                            viewModel.queuePendingChatMedia(
                                rawUri = rawUri,
                                mediaType = mediaType,
                                ttlHours = ttlHours,
                                isBurnOnRead = isBurnOnRead,
                                countdownSeconds = countdownSeconds,
                                messageId = msgId
                            )
                        }
                    )
                }

                // View 3: App Screens
                else -> {
                    when (selectedTab) {
                        0 -> FeedScreen(
                            posts = contextFilteredPosts,
                            stories = contextFilteredStories,
                            craftsmen = craftsmen,
                            projects = projects,
                            jobs = jobs,
                            allUsers = allUsers,
                            followingUserIds = followingUserIds,
                            voiceRooms = voiceRooms,
                            onJoinPitchRoom = { room -> activePitchRoomForSheet = room },
                            friendSuggestions = friendSuggestions,
                            onAddFriend = { userId -> viewModel.toggleFriendRequest(userId) },
                            onDismissFriendSuggestion = { userId -> viewModel.dismissFriendSuggestion(userId) },
                            onToggleLike = { id, liked -> viewModel.togglePostLike(id, liked) },
                            onOpenChatWithUser = { peer -> viewModel.openEphemeralChat(peer) },
                            onSendVoiceToWorker = { worker ->
                                val user = allUsers.find { it.id == worker.id } ?: UserProfileEntity(
                                    id = worker.id,
                                    name = worker.name,
                                    handle = "@${worker.name.replace(" ", "_")}",
                                    avatarUrl = worker.avatarUrl
                                )
                                viewModel.openEphemeralChat(user)
                            },
                            onToggleFollowUser = { userId -> viewModel.toggleFollowUser(userId) },
                            onBlockUser = { userId -> viewModel.blockUser(userId) },
                            onToggleWorkerAvailability = { workerId -> viewModel.toggleWorkerAvailability(workerId) },
                            onSubmitProposal = { projId -> viewModel.submitProposal(projId) },
                            onApplyToJob = { jobId -> viewModel.applyToJob(jobId) },
                            onToggleSaveJob = { jobId -> viewModel.toggleSaveJob(jobId) },
                            onCreatePost = { content, isBusiness, valu, wilaya ->
                                viewModel.createNewPost(content, isBusiness, valu, wilaya)
                            },
                            onPostStory = { caption, mediaUrl, isBusiness, ttlHours, filterId, musicTitle, musicArtist, musicUri, musicStartMs, showMusicSticker, showMusicLyrics, musicLyrics, musicPosX, musicPosY, fontStyleId ->
                                viewModel.postStory(
                                    caption = caption,
                                    mediaUrl = mediaUrl,
                                    isBusiness = isBusiness,
                                    ttlHours = ttlHours,
                                    filterId = filterId,
                                    musicTitle = musicTitle,
                                    musicArtist = musicArtist,
                                    musicUri = musicUri,
                                    musicStartMs = musicStartMs,
                                    showMusicSticker = showMusicSticker,
                                    showMusicLyrics = showMusicLyrics,
                                    musicLyrics = musicLyrics,
                                    musicPosX = musicPosX,
                                    musicPosY = musicPosY,
                                    fontStyleId = fontStyleId
                                )
                            },
                            onDeleteStory = { storyId ->
                                viewModel.deleteStory(storyId)
                            },
                            onRepostReel = { reel, quote ->
                                viewModel.repostReel(
                                    authorName = reel.authorName,
                                    authorHandle = reel.authorHandle,
                                    reelDesc = reel.description,
                                    videoCoverUrl = reel.videoCoverUrl,
                                    quoteNote = quote
                                )
                            },
                            currentUserAvatar = currentUser?.avatarUrl.orEmpty(),
                            activeProfileMode = activeProfileMode,
                            isModeFilterActive = feedContextModeOnly,
                            onToggleModeFilter = { modeOnly -> viewModel.setFeedContextModeOnly(modeOnly) },
                            onSwitchProfileMode = { mode -> viewModel.switchProfileMode(mode) },
                            reels = reels,
                            commentsMap = postComments,
                            onAddPostComment = { postId, text -> viewModel.addPostComment(postId, text) },
                            onToggleCommentLike = { postId, commentId -> viewModel.toggleCommentLike(postId, commentId) },
                            onCreateReelClick = {
                                createModalInitialType = CreateContentType.REEL
                                showCreateModal = true
                            },
                            savedPostIds = savedPostIds,
                            onToggleSavePost = { postId -> viewModel.toggleSavePost(postId) },
                            onOpenPeerProfile = { peer -> inspectedPeerProfile = peer },
                            onSubmitModerationReport = { type, id, authorId, title, reason ->
                                viewModel.submitModerationReport(type, id, authorId, title, reason)
                            },
                            pagedPosts = pagedFeedPosts,
                            onRefreshFeed = { viewModel.refreshFeedPosts() },
                            onOpenCommentsForPost = { postId ->
                                if (postId.isBlank()) viewModel.closeComments() else viewModel.openCommentsForPost(postId)
                            },
                            pagedPostComments = pagedPostComments
                        )

                        1 -> ReelsFeedView(
                            onOpenChatWithUser = { peer -> viewModel.openEphemeralChat(peer) },
                            onToggleFollowUser = { userId -> viewModel.toggleFollowUser(userId) },
                            followingUserIds = followingUserIds,
                            reels = reels,
                            allUsers = allUsers,
                            onCreateReelClick = {
                                createModalInitialType = CreateContentType.REEL
                                showCreateModal = true
                            },
                            onToggleLike = { postId, liked -> viewModel.togglePostLike(postId, liked) },
                            onOpenComments = { postId ->
                                selectedReelPostIdForComments = postId
                                viewModel.openCommentsForPost(postId)
                            },
                            onRepostReel = { reel, quote ->
                                viewModel.repostReel(
                                    authorName = reel.authorName,
                                    authorHandle = reel.authorHandle,
                                    reelDesc = reel.description,
                                    videoCoverUrl = reel.videoCoverUrl,
                                    quoteNote = quote
                                )
                            },
                            savedPostIds = savedPostIds,
                            onToggleSavePost = { postId -> viewModel.toggleSavePost(postId) },
                            modifier = Modifier.fillMaxSize()
                        )

                        2 -> MessagesScreen(
                            peers = peers,
                            onSelectPeer = { peer -> viewModel.openEphemeralChat(peer) },
                            allMessages = allActiveMessages,
                            currentUserId = currentUser?.id ?: currentUserId,
                            typingPeerIds = typingPeerIds,
                            onSimulateAllRead = {
                                val myId = currentUser?.id ?: currentUserId
                                allActiveMessages.filter { it.senderId == myId && !it.isRead }.forEach { msg ->
                                    viewModel.markMessageAsRead(msg.id)
                                }
                            },
                            onBack = { viewModel.selectedTab.value = 0 },
                            onViewPeerProfile = { peer -> inspectedPeerProfile = peer },
                            onStartVideoCall = { peer -> viewModel.startVideoCall(peer) },
                            groups = groups,
                            onCreateGroup = { name, desc, discoverable, eph24h ->
                                viewModel.createGroup(name, desc, discoverable, eph24h) { res ->
                                    android.widget.Toast.makeText(
                                        context,
                                        if (res.isSuccess) strings.groupCreatedNotice else (res.exceptionOrNull()?.localizedMessage ?: strings.cancel),
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onOpenGroup = { group -> viewModel.openGroup(group) },
                            onRequestJoinGroup = { group ->
                                viewModel.requestJoinGroup(group) { res ->
                                    android.widget.Toast.makeText(
                                        context,
                                        if (res.isSuccess) strings.groupPendingNotice else (res.exceptionOrNull()?.localizedMessage ?: strings.cancel),
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onCancelJoinRequest = { group -> viewModel.cancelJoinGroupRequest(group) },
                            voiceRooms = voiceRooms,
                            onJoinVoiceRoom = { room -> viewModel.joinVoiceRoom(room) },
                            onCreateVoiceRoom = { title, topic, goal, region ->
                                viewModel.createNewVoiceRoom(title, topic, goal, region)
                            },
                            onCleanExpiredNow = {
                                viewModel.triggerManualCleanup { purgedCount ->
                                    android.widget.Toast.makeText(
                                        context,
                                        String.format(strings.firestorePurgedNotice, purgedCount),
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        )

                        3 -> ProfileScreen(
                            user = currentUser,
                            allPosts = allPosts,
                            savedPostIds = savedPostIds,
                            followingUserIds = followingUserIds,
                            followersUserIds = followersUserIds,
                            allUsers = allUsers,
                            savedAccounts = savedAccounts,
                            onToggleFollowUser = { id -> viewModel.toggleFollowUser(id) },
                            onToggleSavePost = { id -> viewModel.toggleSavePost(id) },
                            onToggleLike = { id, liked -> viewModel.togglePostLike(id, liked) },
                            onUpdateProfile = { updated -> viewModel.updateUserProfile(updated) },
                            onUpdateAvatar = { url ->
                                currentUser?.id?.let { uid -> viewModel.updateAvatarUrl(uid, url) }
                            },
                            friendSuggestions = friendSuggestions,
                            onAddFriend = { id -> viewModel.toggleFriendRequest(id) },
                            onDismissFriendSuggestion = { id -> viewModel.dismissFriendSuggestion(id) },
                            onToggleMode = { viewModel.toggleDualMode() },
                            onOpenArchitectureBlueprint = { showArchitectureBlueprint = true },
                            onOpenProfileSetup = { showProfileSetup = true },
                            onOpenSettings = { showSettingsDialog = true },
                            onSignOut = { viewModel.signOut(context) },
                            onSetProfileMode = { isProf ->
                                viewModel.switchProfileMode(if (isProf) ProfileMode.BUSINESS else ProfileMode.SOCIAL)
                            },
                            latestKyc = latestKyc,
                            onOpenKycVerification = { showKycVerification = true },
                            activeMode = activeProfileMode,
                            onSwitchProfileMode = { mode -> viewModel.switchProfileMode(mode) },
                            incomingFriendRequests = incomingFriendRequests,
                            sentFriendRequests = sentFriendRequests,
                            onAcceptFriendRequest = { req -> viewModel.acceptFriendRequest(req) },
                            onDeclineFriendRequest = { req -> viewModel.declineFriendRequest(req) },
                            onCancelFriendRequest = { reqId -> viewModel.cancelFriendRequest(reqId) },
                            onOpenPremium = { showPremiumScreen = true }
                        )

                        4 -> SmartSearchScreen(
                            craftsmen = craftsmen,
                            projects = projects,
                            jobs = jobs,
                            onOpenChat = { id ->
                                val user = allUsers.find { it.id == id } ?: UserProfileEntity(id = id, name = "مستخدم litpro")
                                viewModel.openEphemeralChat(user)
                            },
                            onBack = { viewModel.selectedTab.value = 0 },
                            posts = allPosts,
                            users = peers,
                            followingUserIds = followingUserIds,
                            onToggleFollowUser = { userId -> viewModel.toggleFollowUser(userId) },
                            onToggleLike = { postId, liked -> viewModel.togglePostLike(postId, liked) },
                            reels = reels,
                            savedPostIds = savedPostIds,
                            onToggleSavePost = { postId -> viewModel.toggleSavePost(postId) },
                            commentsMap = postComments,
                            onAddPostComment = { postId, text -> viewModel.addPostComment(postId, text) },
                            onToggleCommentLike = { postId, commentId -> viewModel.toggleCommentLike(postId, commentId) },
                            onOpenReelsTab = { viewModel.selectedTab.value = 1 },
                            onOpenPeerProfile = { peer -> inspectedPeerProfile = peer },
                            onSubmitModerationReport = { type, id, authorId, title, reason ->
                                viewModel.submitModerationReport(type, id, authorId, title, reason)
                            }
                        )
                    }
                }
            }
            // Instagram-Style Floating Incoming Message Banner
            androidx.compose.animation.AnimatedVisibility(
                visible = activeMessageBanner != null,
                enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                activeMessageBanner?.let { banner ->
                    val bannerSender = allUsers.firstOrNull { it.id == banner.relatedUserId }
                    val bannerAvatar = bannerSender?.avatarUrl?.takeIf { it.isNotBlank() } ?: banner.senderAvatar
                    val bannerName = bannerSender?.name?.takeIf { it.isNotBlank() } ?: banner.title
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 8.dp,
                        border = BorderStroke(1.dp, Color(0xFF0095F6).copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                            .clickable {
                                viewModel.markNotificationRead(banner.id)
                                val senderId = banner.relatedUserId
                                if (senderId.isNotBlank()) {
                                    val peer = bannerSender ?: UserProfileEntity(
                                        id = senderId,
                                        name = bannerName,
                                        avatarUrl = bannerAvatar
                                    )
                                    viewModel.openEphemeralChat(peer)
                                }
                                activeMessageBanner = null
                            }
                            .testTag("in_app_message_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF0095F6).copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (bannerAvatar.isNotBlank()) {
                                    AsyncImage(
                                        model = bannerAvatar,
                                        contentDescription = bannerName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = bannerName,
                                        tint = Color(0xFF0095F6),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bannerName,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Black,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = banner.message,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = { activeMessageBanner = null },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "إغلاق التنبيه",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    } // end Scaffold weight Box
    } // end main Column

    // Full-screen feature overlays (Store, Premium, Admin Moderation)
    if (showStoreScreen) {
        Surface(modifier = Modifier.fillMaxSize()) {
            StoreScreen(
                currentUser = currentUser,
                products = wholesaleProducts,
                cartItems = cartItems,
                orders = storeOrders,
                onAddToCart = { product, qty -> viewModel.addToCart(product, qty) },
                onUpdateCartQuantity = { productId, qty -> viewModel.updateCartQuantity(productId, qty) },
                onRemoveFromCart = { productId -> viewModel.removeFromCart(productId) },
                onCheckoutCart = { phone, wilaya, address, onDone ->
                    viewModel.placeOrdersFromCart(phone, wilaya, address, onDone)
                },
                onPlaceSingleOrder = { product, qty, phone, wilaya, address, onDone ->
                    viewModel.placeSingleProductOrder(product, qty, phone, wilaya, address, onDone)
                },
                onUpdateOrderStatus = { orderId, newStatus, minCreatedAt, onDone ->
                    viewModel.updateOrderStatus(orderId, newStatus, minCreatedAt, onDone)
                },
                onPublishProduct = { product, onDone ->
                    viewModel.publishWholesaleProduct(product, onDone)
                },
                onToggleSaveProduct = { productId, currentSaved ->
                    viewModel.toggleWholesaleProductSaved(productId, currentSaved)
                },
                onContactSeller = { product ->
                    val seller = allUsers.firstOrNull { it.id == product.sellerId } ?: UserProfileEntity(
                        id = product.sellerId.ifBlank { "seller_${product.id}" },
                        name = product.sellerName.ifBlank { product.storeName },
                        handle = product.sellerHandle,
                        avatarUrl = product.sellerAvatar,
                        wilaya = product.wilaya
                    )
                    showStoreScreen = false
                    viewModel.openEphemeralChat(seller)
                },
                onBack = { showStoreScreen = false },
                transportAccounts = transportAccounts,
                myTransportAccount = myTransportAccount,
                myTransportRides = myTransportRides,
                openTransportRides = openTransportRides,
                onSaveTransportAccount = { account, onDone ->
                    viewModel.saveTransportAccount(account, onDone)
                },
                onToggleDriverOnline = { online, onDone ->
                    viewModel.toggleDriverOnline(online, onDone)
                },
                onRequestTransportRide = { ride, onDone ->
                    viewModel.requestTransportRide(ride, onDone)
                },
                onAcceptTransportRide = { ride, onDone ->
                    viewModel.acceptTransportRide(ride, onDone)
                },
                onUpdateTransportRideStatus = { ride, newStatus, onDone ->
                    viewModel.updateTransportRideStatus(ride, newStatus, onDone)
                },
                onOpenTransportChat = { peer ->
                    showStoreScreen = false
                    viewModel.openEphemeralChat(peer)
                },
                onOpenRideRequestScreen = {
                    showStoreScreen = false
                    showRideRequestScreen = true
                },
                onOpenDriverDashboardScreen = {
                    showStoreScreen = false
                    showDriverDashboardScreen = true
                },
                initialTabIndex = storeInitialTabIndex
            )
        }
    }

    if (showRideRequestScreen) {
        Surface(modifier = Modifier.fillMaxSize()) {
            RideRequestScreen(
                currentUser = currentUser,
                transportAccounts = transportAccounts,
                myTransportAccount = myTransportAccount,
                myRides = myTransportRides,
                onSaveTransportAccount = { account, onDone ->
                    viewModel.saveTransportAccount(account, onDone)
                },
                onRequestRide = { ride, onDone ->
                    viewModel.requestTransportRide(ride, onDone)
                },
                onUpdateRideStatus = { ride, newStatus, onDone ->
                    viewModel.updateTransportRideStatus(ride, newStatus, onDone)
                },
                onOpenChatWithUser = { peer ->
                    showRideRequestScreen = false
                    viewModel.openEphemeralChat(peer)
                },
                onSwitchToDriverDashboard = {
                    showRideRequestScreen = false
                    showDriverDashboardScreen = true
                },
                onBack = { showRideRequestScreen = false }
            )
        }
    }

    if (showDriverDashboardScreen) {
        Surface(modifier = Modifier.fillMaxSize()) {
            DriverDashboardScreen(
                currentUser = currentUser,
                myTransportAccount = myTransportAccount,
                myRides = myTransportRides,
                openRides = openTransportRides,
                onSaveTransportAccount = { account, onDone ->
                    viewModel.saveTransportAccount(account, onDone)
                },
                onToggleDriverOnline = { online, onDone ->
                    viewModel.toggleDriverOnline(online, onDone)
                },
                onAcceptRide = { ride, onDone ->
                    viewModel.acceptTransportRide(ride, onDone)
                },
                onUpdateRideStatus = { ride, newStatus, onDone ->
                    viewModel.updateTransportRideStatus(ride, newStatus, onDone)
                },
                onOpenChatWithUser = { peer ->
                    showDriverDashboardScreen = false
                    viewModel.openEphemeralChat(peer)
                },
                onSwitchToRideRequest = {
                    showDriverDashboardScreen = false
                    showRideRequestScreen = true
                },
                onBack = { showDriverDashboardScreen = false }
            )
        }
    }

    activeGroup?.let { group ->
        Surface(modifier = Modifier.fillMaxSize()) {
            GroupChatScreen(
                group = group,
                messages = activeGroupMessages,
                currentUserId = currentUser?.id ?: currentUserId,
                onSendMessage = { content, onDone ->
                    viewModel.sendGroupMessage(group, content, onDone)
                },
                onDeleteMessage = { msgId ->
                    viewModel.deleteGroupMessage(group.groupId, msgId)
                },
                onAdmitMember = { targetUid, targetName, onDone ->
                    viewModel.admitGroupMember(group, targetUid, targetName, onDone)
                },
                onRejectJoinRequest = { targetUid, onDone ->
                    viewModel.rejectGroupJoinRequest(group, targetUid, onDone)
                },
                onAssignMemberRole = { targetUid, role, onDone ->
                    viewModel.updateGroupMemberRole(group, targetUid, role, onDone)
                },
                onRemoveOrLeaveMember = { targetUid, onDone ->
                    viewModel.removeOrLeaveGroupMember(group, targetUid, onDone)
                },
                onRequestJoin = { onDone ->
                    viewModel.requestJoinGroup(group, onDone)
                },
                onCancelJoinRequest = { onDone ->
                    viewModel.cancelJoinGroupRequest(group, onDone)
                },
                onBack = { viewModel.closeGroup() }
            )
        }
    }

    if (showPremiumScreen) {
        Surface(modifier = Modifier.fillMaxSize()) {
            PremiumSubscriptionsScreen(
                currentUser = currentUser,
                subscription = userSubscription,
                onSubscribe = { tier, onDone -> viewModel.subscribeToPlan(tier, onDone) },
                onCancelSubscription = { onDone -> viewModel.cancelSubscription(onDone) },
                onBack = { showPremiumScreen = false }
            )
        }
    }

    if (showAdminModerationScreen) {
        Surface(modifier = Modifier.fillMaxSize()) {
            AdminModerationScreen(
                isAdmin = isAdmin,
                reports = moderationReports,
                onResolveReport = { reportId, status, notes, minCreatedAt, onDone ->
                    viewModel.resolveModerationReport(reportId, status, notes, minCreatedAt, onDone)
                },
                onDeletePost = { postId, reportId, minCreatedAt, onDone ->
                    viewModel.adminDeletePost(postId, reportId, minCreatedAt, onDone)
                },
                onBack = { showAdminModerationScreen = false }
            )
        }
    }

    // Incoming 1-to-1 Video Call Banner (Top Overlay)
    IncomingVideoCallBanner(
        call = if (activeVideoCall == null) incomingVideoCall else null,
        onAccept = { call -> viewModel.acceptVideoCall(call) },
        onDecline = { call -> viewModel.declineVideoCall(call) },
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
    )

    // Active 1-to-1 Video Call Overlay (Highest Z-Layer)
    activeVideoCall?.let { call ->
        ActiveVideoCallOverlay(
            call = call,
            currentUserId = currentUser?.id ?: currentUserId,
            isMicMuted = isCallMicMuted,
            isCameraOn = isCallCameraOn,
            isSpeakerEnabled = isSpeakerphoneEnabled,
            remoteVideoUid = remoteVideoUid,
            isRemoteVideoEnabled = isRemoteVideoEnabled,
            callError = videoCallError,
            onPermissionsGrantedReadyToJoin = { readyCall ->
                viewModel.joinVideoCallWithPermissions(readyCall)
            },
            onBindLocalVideo = { textureView ->
                viewModel.voiceRoomService.setupLocalVideo(textureView)
            },
            onBindRemoteVideo = { uid, surfaceView ->
                viewModel.voiceRoomService.setupRemoteVideo(uid, surfaceView)
            },
            onSwitchCamera = { viewModel.switchCallCamera() },
            onToggleMic = { viewModel.toggleCallMic() },
            onToggleCamera = { viewModel.toggleCallCamera() },
            onToggleSpeaker = { viewModel.toggleSpeakerphone() },
            onEndCall = { viewModel.endVideoCall() }
        )
    }
    } // end root Box

    // Modal Create Content Dialog
    if (showCreateModal) {
        CreateContentModal(
            onDismiss = {
                showCreateModal = false
                createModalInitialType = CreateContentType.SELECT
            },
            initialType = createModalInitialType,
            onCreatePost = { caption, imageUrl, videoUrl, thumbnailUrl, wilaya ->
                viewModel.createNewPost(
                    content = caption,
                    isBusiness = false,
                    valuation = "",
                    wilaya = wilaya,
                    postType = "GENERAL",
                    imageUrl = imageUrl,
                    videoUrl = videoUrl,
                    thumbnailUrl = thumbnailUrl
                )
            },
            onCreateReel = { caption, mediaUrl, thumbnailUrl, audioTitle ->
                viewModel.createReel(
                    caption = caption,
                    mediaUrl = mediaUrl,
                    audioTitle = audioTitle,
                    thumbnailUrl = thumbnailUrl
                )
                viewModel.selectedTab.value = 1
            },
            onOpenStoryStudio = {
                showCreateModal = false
                createModalInitialType = CreateContentType.SELECT
                showCreateStoryFromModal = true
            },
            onCreateStory = { mediaUrl, caption ->
                viewModel.postStory(caption = caption, mediaUrl = mediaUrl, isBusiness = false, ttlHours = 24)
            },
            onCreateVoicePost = { content, durationSec, prof, wilaya ->
                viewModel.createNewPost(
                    content = content,
                    isBusiness = false,
                    valuation = "",
                    wilaya = wilaya,
                    postType = "VOICE_POST",
                    isVoicePost = true,
                    voiceDurationSec = durationSec,
                    professionTag = prof
                )
            }
        )
    }

    // Comments Sheet triggered from Reels Tab
    if (selectedReelPostIdForComments != null) {
        val targetPostId = selectedReelPostIdForComments!!
        val reelCommentsList = postComments[targetPostId].orEmpty().map { stored ->
            PostComment(
                id = stored.id,
                authorName = stored.authorName,
                authorAvatar = stored.authorAvatar,
                content = stored.content,
                timeAgo = formatStoryTimeAgo(stored.timestamp),
                likesCount = stored.likesCount,
                isLiked = stored.isLiked
            )
        }
        PostCommentsModal(
            postId = targetPostId,
            comments = reelCommentsList,
            pagedComments = pagedPostComments,
            onAddComment = { text -> viewModel.addPostComment(targetPostId, text) },
            onToggleCommentLike = { commentId -> viewModel.toggleCommentLike(targetPostId, commentId) },
            onDismiss = {
                selectedReelPostIdForComments = null
                viewModel.closeComments()
            }
        )
    }

    if (showCreateStoryFromModal) {
        CreateStoryDialog(
            defaultIsBusiness = activeProfileMode.isBusinessOrInvestor,
            onDismiss = { showCreateStoryFromModal = false },
            onPostStory = { caption, mediaUrl, isBusiness, ttlHours, filterId, musicTitle, musicArtist, musicUri, musicStartMs, showMusicSticker, showMusicLyrics, musicLyrics, musicPosX, musicPosY, fontStyleId ->
                viewModel.postStory(
                    caption = caption,
                    mediaUrl = mediaUrl,
                    isBusiness = isBusiness,
                    ttlHours = ttlHours,
                    filterId = filterId,
                    musicTitle = musicTitle,
                    musicArtist = musicArtist,
                    musicUri = musicUri,
                    musicStartMs = musicStartMs,
                    showMusicSticker = showMusicSticker,
                    showMusicLyrics = showMusicLyrics,
                    musicLyrics = musicLyrics,
                    musicPosX = musicPosX,
                    musicPosY = musicPosY,
                    fontStyleId = fontStyleId
                )
                showCreateStoryFromModal = false
            }
        )
    }

    // Pitch Voice Room Bottom Sheet
    activePitchRoomForSheet?.let { room ->
        PitchVoiceRoomBottomSheet(
            room = room,
            isMicMuted = isMicMuted,
            isHandRaised = isHandRaised,
            investmentInterestCount = investmentSignalsCount,
            isSpeakerphoneEnabled = isSpeakerphoneEnabled,
            activeSpeakingUids = activeSpeakingUids,
            speakerVolumes = speakerVolumes,
            onToggleMic = { viewModel.toggleMic() },
            onToggleHandRaise = { viewModel.toggleHandRaise() },
            onSignalInterest = { viewModel.signalInvestmentInterest() },
            onToggleSpeakerphone = { viewModel.toggleSpeakerphone() },
            onLeaveRoom = {
                viewModel.leaveVoiceRoom()
                activePitchRoomForSheet = null
            },
            onExpandFullScreen = {
                viewModel.joinVoiceRoom(room)
                activePitchRoomForSheet = null
            },
            onDismissRequest = { activePitchRoomForSheet = null }
        )
    }

    // Notifications Bottom Sheet (with Incoming Friend Requests)
    if (showNotificationsSheet) {
        NotificationsModal(
            notifications = notifications,
            allUsers = allUsers,
            incomingFriendRequests = incomingFriendRequests,
            onAcceptFriendRequest = { req -> viewModel.acceptFriendRequest(req) },
            onDeclineFriendRequest = { req -> viewModel.declineFriendRequest(req) },
            onMarkAllRead = { viewModel.markAllNotificationsRead() },
            onNotificationClick = { notif ->
                viewModel.markNotificationRead(notif.id)
                showNotificationsSheet = false
                if (notif.relatedUserId.isNotBlank()) {
                    val sender = allUsers.firstOrNull { it.id == notif.relatedUserId } ?: UserProfileEntity(
                        id = notif.relatedUserId,
                        name = notif.title.ifBlank { "مستخدم litpro" },
                        avatarUrl = notif.senderAvatar
                    )
                    viewModel.openEphemeralChat(sender)
                }
            },
            onDismiss = { showNotificationsSheet = false }
        )
    }

    // Peer Profile Bottom Sheet (inspect any user from Chat, Messages, Feed, Explore)
    inspectedPeerProfile?.let { peerToInspect ->
        val latestPeer = allUsers.firstOrNull { it.id == peerToInspect.id } ?: peerToInspect
        val peerPosts = remember(allPosts, latestPeer.id) {
            allPosts.filter { it.authorId == latestPeer.id }
        }
        val matchingSentReq = sentFriendRequests.firstOrNull { it.receiverId == latestPeer.id }
        val matchingIncomingReq = incomingFriendRequests.firstOrNull { it.senderId == latestPeer.id }
        PeerProfileSheet(
            peer = latestPeer,
            currentUserId = currentUser?.id ?: currentUserId,
            peerPosts = peerPosts,
            isFollowing = followingUserIds.contains(latestPeer.id),
            isFriendRequested = matchingSentReq?.status == "PENDING",
            isFriendAccepted = matchingSentReq?.status == "ACCEPTED" || matchingIncomingReq?.status == "ACCEPTED",
            onToggleFollow = { viewModel.toggleFollowUser(latestPeer.id) },
            onSendOrCancelFriendRequest = { viewModel.toggleFriendRequest(latestPeer.id) },
            onOpenChat = { viewModel.openEphemeralChat(latestPeer) },
            onStartVideoCall = { viewModel.startVideoCall(latestPeer) },
            onReportUser = { reason ->
                viewModel.submitModerationReport(
                    targetType = "USER",
                    targetId = latestPeer.id,
                    targetAuthorId = latestPeer.id,
                    targetTitle = latestPeer.name,
                    reason = reason
                )
            },
            onBlockUser = { viewModel.blockUser(latestPeer.id) },
            onDismiss = { inspectedPeerProfile = null }
        )
    }

    if (showArchitectureBlueprint) {
        SystemArchitectureDialog(
            onDismiss = { showArchitectureBlueprint = false }
        )
    }

    if (showSettingsDialog) {
        SettingsAndSupportDialog(
            onDismiss = { showSettingsDialog = false },
            currentUser = currentUser,
            activeProfileMode = activeProfileMode,
            onSwitchProfileMode = { targetMode ->
                viewModel.switchProfileMode(targetMode)
                android.widget.Toast.makeText(
                    context,
                    if (targetMode.isBusinessOrInvestor) "تم التبديل إلى وضع الأعمال" else "تم التبديل إلى الوضع الشخصي",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            },
            wholesaleProducts = wholesaleProducts,
            onContactSeller = { seller -> viewModel.openEphemeralChat(seller) },
            onRequestWholesaleActivation = { storeName, licenseNum, phone, wilaya, onDone ->
                viewModel.requestWholesaleActivation(storeName, licenseNum, phone, wilaya, onDone)
            },
            onPublishWholesaleProduct = { product, onDone ->
                viewModel.publishWholesaleProduct(product, onDone)
            },
            onDeleteWholesaleProduct = { productId ->
                viewModel.deleteWholesaleProduct(productId)
            },
            onToggleSaveProduct = { productId, currentSaved ->
                viewModel.toggleWholesaleProductSaved(productId, currentSaved)
            },
            onOpenKycVerification = { showKycVerification = true },
            voiceRooms = voiceRooms,
            onJoinPitchRoom = { room -> activePitchRoomForSheet = room },
            onOpenArchitectureBlueprint = { showArchitectureBlueprint = true },
            onSignOut = { viewModel.signOut(context) },
            onOpenStore = {
                storeInitialTabIndex = 0
                showStoreScreen = true
            },
            onOpenTransport = {
                storeInitialTabIndex = 3
                showStoreScreen = true
            },
            onOpenPremium = { showPremiumScreen = true },
            onOpenAdminModeration = { showAdminModerationScreen = true },
            isAdmin = isAdmin,
            transportAccounts = transportAccounts,
            myTransportAccount = myTransportAccount,
            myTransportRides = myTransportRides,
            openTransportRides = openTransportRides,
            onSaveTransportAccount = { account, onDone ->
                viewModel.saveTransportAccount(account, onDone)
            },
            onToggleDriverOnline = { online, onDone ->
                viewModel.toggleDriverOnline(online, onDone)
            },
            onRequestTransportRide = { ride, onDone ->
                viewModel.requestTransportRide(ride, onDone)
            },
            onAcceptTransportRide = { ride, onDone ->
                viewModel.acceptTransportRide(ride, onDone)
            },
            onUpdateTransportRideStatus = { ride, newStatus, onDone ->
                viewModel.updateTransportRideStatus(ride, newStatus, onDone)
            },
            onOpenRideRequest = {
                showRideRequestScreen = true
            },
            onOpenDriverDashboard = {
                showDriverDashboardScreen = true
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsModal(
    notifications: List<AppNotification>,
    allUsers: List<UserProfileEntity> = emptyList(),
    incomingFriendRequests: List<FriendRequestItem> = emptyList(),
    onAcceptFriendRequest: (FriendRequestItem) -> Unit = {},
    onDeclineFriendRequest: (FriendRequestItem) -> Unit = {},
    onMarkAllRead: () -> Unit = {},
    onNotificationClick: (AppNotification) -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        contentWindowInsets = { WindowInsets(0) },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.76f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .testTag("notifications_modal")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "الإشعارات",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Black,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val unreadCount = notifications.count { !it.isRead } + incomingFriendRequests.size
                    if (unreadCount > 0) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF0095F6).copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "$unreadCount جديد",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0095F6),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (notifications.any { !it.isRead }) {
                        TextButton(onClick = onMarkAllRead) {
                            Text(
                                text = "تحديد الكل كمقروء",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0095F6)
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "إغلاق")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("notifications_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(top = 10.dp, bottom = 28.dp)
            ) {
                if (incomingFriendRequests.isNotEmpty()) {
                    item(key = "notif_friend_requests_header") {
                        Text(
                            text = "طلبات الصداقة (${incomingFriendRequests.size})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    items(incomingFriendRequests, key = { "freq_${it.id}" }) { req ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = IndigoAccent.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, IndigoAccent.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = req.senderName.ifBlank { "مستخدم litpro" },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp
                                    )
                                    Text(
                                        text = "أرسل لك طلب صداقة",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Button(
                                    onClick = { onAcceptFriendRequest(req) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 36.dp)
                                ) {
                                    Text("قبول", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { onDeclineFriendRequest(req) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 36.dp)
                                ) {
                                    Text("رفض", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                if (notifications.isEmpty() && incomingFriendRequests.isEmpty()) {
                    item(key = "notifications_empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 42.dp)
                                .testTag("notifications_empty_state"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f),
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "لا توجد إشعارات حالياً",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "ستظهر هنا تنبيهات الرسائل الجديدة والتفاعلات",
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            )
                        }
                    }
                } else {
                    items(notifications, key = { it.id }) { notif ->
                        val liveUser = allUsers.firstOrNull { it.id == notif.relatedUserId }
                        val displayName = liveUser?.name?.takeIf { it.isNotBlank() } ?: notif.title
                        val avatarUrl = liveUser?.avatarUrl?.takeIf { it.isNotBlank() } ?: notif.senderAvatar

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (notif.isRead) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
                            } else {
                                Color(0xFF0095F6).copy(alpha = 0.09f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (notif.isRead) {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)
                                } else {
                                    Color(0xFF0095F6).copy(alpha = 0.25f)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNotificationClick(notif) }
                                .testTag("notification_row_${notif.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF0095F6).copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val hasPhoto = avatarUrl.isNotBlank() &&
                                        (avatarUrl.startsWith("http") ||
                                            avatarUrl.startsWith("file") ||
                                            avatarUrl.startsWith("content") ||
                                            avatarUrl.startsWith("data:"))
                                    if (hasPhoto) {
                                        AsyncImage(
                                            model = avatarUrl,
                                            contentDescription = displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = displayName,
                                            tint = Color(0xFF0095F6),
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = displayName,
                                            fontWeight = if (notif.isRead) FontWeight.Bold else FontWeight.Black,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = notif.timeAgo,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                                        )
                                    }
                                    Text(
                                        text = notif.message,
                                        fontSize = 12.5.sp,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 3.dp)
                                    )
                                }

                                if (!notif.isRead) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF0095F6))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

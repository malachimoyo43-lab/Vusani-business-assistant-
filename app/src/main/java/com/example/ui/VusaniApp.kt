package com.example.ui

import android.app.Application
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.core.LocalSessionRepository
import com.example.core.LocalSessionState
import com.example.core.RegionPreferencesRepository
import com.example.core.RegionSettings
import com.example.core.ThemePreference
import com.example.data.model.ApprovalStatus
import com.example.data.model.OrderStatus
import com.example.data.model.UiState
import com.example.data.repository.BusinessAiRepository
import com.example.data.repository.VusaniRepository
import com.example.ui.screens.AdminModerationScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BusinessAiScreen
import com.example.ui.screens.ConnectScreen
import com.example.ui.screens.CreateListingScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ListingDetailScreen
import com.example.ui.screens.MarketplaceScreen
import com.example.ui.screens.SellerDashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.VusaniTheme
import com.example.viewmodel.BusinessAiViewModel
import com.example.viewmodel.ConnectViewModel
import com.example.viewmodel.MarketplaceViewModel
import com.example.viewmodel.SellerDashboardViewModel
import com.example.viewmodel.SettingsViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

object Routes {
    const val HOME = "home"
    const val MARKETPLACE = "marketplace"
    const val CONNECT = "connect"
    const val SELLER = "seller"
    const val AI = "ai"
    const val SETTINGS = "settings"
    const val ADMIN = "admin"
    const val CREATE_LISTING = "create_listing"
    const val LISTING_DETAIL = "listing_detail/{listingId}"

    fun listingDetail(id: String) = "listing_detail/$id"
}

private data class BottomNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_ITEMS = listOf(
    BottomNavItem(Routes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    BottomNavItem(Routes.MARKETPLACE, "Market", Icons.Filled.Storefront, Icons.Outlined.Storefront, "nav_market"),
    BottomNavItem(Routes.CONNECT, "Connect", Icons.AutoMirrored.Filled.Chat, Icons.AutoMirrored.Outlined.Chat, "nav_connect"),
    BottomNavItem(Routes.SELLER, "Seller", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_seller"),
    BottomNavItem(Routes.AI, "AI Hub", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ai")
)

@Composable
fun VusaniAppRoot() {
    val settingsViewModel: SettingsViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                SettingsViewModel(RegionPreferencesRepository(app.applicationContext))
            }
        }
    )
    val regionSettings by settingsViewModel.regionSettings.collectAsStateWithLifecycle()
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (regionSettings.themePreference) {
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
        ThemePreference.SYSTEM -> systemDark
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val localSessionRepository = remember(context) {
        LocalSessionRepository(context.applicationContext)
    }
    val localSession by localSessionRepository.sessionStateFlow.collectAsStateWithLifecycle(
        initialValue = LocalSessionState()
    )

    VusaniTheme(darkTheme = darkTheme) {
        var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
        DisposableEffect(Unit) {
            val listener = FirebaseAuth.AuthStateListener { auth ->
                currentUser = auth.currentUser
            }
            Firebase.auth.addAuthStateListener(listener)
            onDispose { Firebase.auth.removeAuthStateListener(listener) }
        }

        val user = currentUser
        val localUser = localSession.localUser
        if (user == null && localUser == null && !localSession.isGuest) {
            AuthScreen(
                showLocalSignup = localSession.showLocalSignup,
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                onContinueAsGuest = {
                    scope.launch { localSessionRepository.continueAsGuest() }
                },
                onOpenLocalSignup = {
                    scope.launch { localSessionRepository.setShowLocalSignup(true) }
                },
                onCloseLocalSignup = {
                    scope.launch { localSessionRepository.setShowLocalSignup(false) }
                },
                onCreateLocalAccount = { name, username, picDataUri ->
                    scope.launch {
                        localSessionRepository.createLocalAccount(name, username, picDataUri)
                    }
                }
            )
        } else {
            val activeUserId = when {
                user != null -> user.uid
                localUser != null -> "local_${localUser.username}"
                else -> "guest_user"
            }
            val activeDisplayName = when {
                user != null -> user.displayName ?: "Entrepreneur"
                localUser != null -> localUser.name
                else -> "Guest"
            }
            val accountLabel = when {
                user != null -> user.email ?: "Signed in with Google"
                localUser != null -> "Local Vusani Account · @${localUser.username}"
                else -> "Guest Mode (Local browsing)"
            }
            val accountBadgeText = when {
                user != null -> null
                localUser != null -> "@${localUser.username} · Local Account"
                else -> "Guest Mode"
            }
            key(activeUserId) {
                AuthenticatedVusaniShell(
                    currentUserId = activeUserId,
                    userDisplayName = activeDisplayName,
                    localAvatarDataUri = if (user == null) localUser?.picDataUri.orEmpty() else "",
                    accountLabel = accountLabel,
                    accountBadgeText = accountBadgeText,
                    isCloudSignedIn = user != null,
                    regionSettings = regionSettings,
                    isDarkTheme = darkTheme,
                    settingsViewModel = settingsViewModel,
                    onSignOut = {
                        scope.launch { localSessionRepository.clearLocalSession() }
                    }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedVusaniShell(
    currentUserId: String,
    userDisplayName: String,
    localAvatarDataUri: String,
    accountLabel: String,
    accountBadgeText: String?,
    isCloudSignedIn: Boolean,
    regionSettings: RegionSettings,
    isDarkTheme: Boolean,
    settingsViewModel: SettingsViewModel,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    var aiInitialTab by remember { mutableIntStateOf(0) }

    val marketplaceViewModel: MarketplaceViewModel = viewModel(
        key = "mkt_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                MarketplaceViewModel(buildRepository(app), currentUserId)
            }
        }
    )

    val connectViewModel: ConnectViewModel = viewModel(
        key = "conn_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                ConnectViewModel(buildRepository(app), currentUserId, app.applicationContext)
            }
        }
    )

    val sellerViewModel: SellerDashboardViewModel = viewModel(
        key = "sell_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                SellerDashboardViewModel(buildRepository(app), currentUserId, app.applicationContext)
            }
        }
    )

    val aiViewModel: BusinessAiViewModel = viewModel(
        key = "ai_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                BusinessAiViewModel(
                    BusinessAiRepository(),
                    buildRepository(app),
                    currentUserId,
                    app.applicationContext
                )
            }
        }
    )

    LaunchedEffect(regionSettings.notificationsEnabled) {
        connectViewModel.notificationsAllowed = regionSettings.notificationsEnabled
        sellerViewModel.notificationsAllowed = regionSettings.notificationsEnabled
    }

    val userProfileState by sellerViewModel.userProfileState.collectAsStateWithLifecycle()
    val sellerListingsState by sellerViewModel.sellerListingsState.collectAsStateWithLifecycle()
    val sellerOrdersState by sellerViewModel.sellerOrdersState.collectAsStateWithLifecycle()
    val conversationsState by connectViewModel.conversationsState.collectAsStateWithLifecycle()
    val isAdmin by sellerViewModel.isAdmin.collectAsStateWithLifecycle()

    val userProfile = (userProfileState as? UiState.Success)?.data
    val sellerListings = (sellerListingsState as? UiState.Success)?.data ?: emptyList()
    val sellerOrders = (sellerOrdersState as? UiState.Success)?.data ?: emptyList()
    val conversations = (conversationsState as? UiState.Success)?.data ?: emptyList()
    val effectiveName = userProfile?.displayName?.ifBlank { null } ?: userDisplayName

    val showTopLevelNav = currentRoute in setOf(
        Routes.HOME, Routes.MARKETPLACE, Routes.CONNECT, Routes.SELLER, Routes.AI
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label, maxLines = 1) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        NAV_ITEMS.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(Routes.HOME) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = Routes.HOME,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(Routes.HOME) {
                        HomeScreen(
                            userDisplayName = effectiveName,
                            userProfile = userProfile,
                            localAvatarDataUri = localAvatarDataUri,
                            accountBadgeText = accountBadgeText,
                            totalListings = sellerListings.size,
                            approvedListings = sellerListings.count { it.approvalStatus == ApprovalStatus.APPROVED.name },
                            pendingOrders = sellerOrders.count { it.parsedStatus == OrderStatus.PENDING },
                            activeChats = conversations.size,
                            isAdmin = isAdmin,
                            isDarkTheme = isDarkTheme,
                            regionSettings = regionSettings,
                            onToggleTheme = { settingsViewModel.toggleDarkTheme(isDarkTheme) },
                            onNavigateToMarketplace = { navController.navigate(Routes.MARKETPLACE) },
                            onNavigateToConnect = { navController.navigate(Routes.CONNECT) },
                            onNavigateToSellerDashboard = { navController.navigate(Routes.SELLER) },
                            onNavigateToIdeas = {
                                aiInitialTab = 0
                                navController.navigate(Routes.AI)
                            },
                            onNavigateToPlanBuilder = {
                                aiInitialTab = 1
                                navController.navigate(Routes.AI)
                            },
                            onNavigateToSettings = { navController.navigate(Routes.SETTINGS) },
                            onNavigateToAdmin = { navController.navigate(Routes.ADMIN) }
                        )
                    }

                    composable(Routes.MARKETPLACE) {
                        MarketplaceScreen(
                            viewModel = marketplaceViewModel,
                            regionSettings = regionSettings,
                            onOpenListingDetail = { id ->
                                navController.navigate(Routes.listingDetail(id))
                            },
                            onOpenCreateListing = {
                                navController.navigate(Routes.CREATE_LISTING)
                            }
                        )
                    }

                    composable(Routes.CREATE_LISTING) {
                        CreateListingScreen(
                            sellerName = effectiveName,
                            sellerBusinessName = userProfile?.businessName,
                            regionSettings = regionSettings,
                            viewModel = marketplaceViewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = Routes.LISTING_DETAIL,
                        arguments = listOf(navArgument("listingId") { type = NavType.StringType })
                    ) { entry ->
                        val listingId = entry.arguments?.getString("listingId") ?: ""
                        ListingDetailScreen(
                            listingId = listingId,
                            currentUserId = currentUserId,
                            currentUserName = effectiveName,
                            viewModel = marketplaceViewModel,
                            regionSettings = regionSettings,
                            onBack = { navController.popBackStack() },
                            onMessageSeller = { listing ->
                                connectViewModel.startConversationWithSeller(
                                    otherUserId = listing.sellerId,
                                    otherUserName = listing.sellerBusinessName ?: listing.sellerName,
                                    currentUserName = effectiveName,
                                    listingId = listing.id,
                                    listingTitle = listing.title,
                                    onOpened = {
                                        navController.navigate(Routes.CONNECT)
                                    }
                                )
                            }
                        )
                    }

                    composable(Routes.CONNECT) {
                        ConnectScreen(
                            viewModel = connectViewModel,
                            currentUserId = currentUserId,
                            currentUserName = effectiveName,
                            regionSettings = regionSettings
                        )
                    }

                    composable(Routes.SELLER) {
                        SellerDashboardScreen(
                            viewModel = sellerViewModel,
                            defaultDisplayName = effectiveName,
                            regionSettings = regionSettings,
                            onOpenAdminModeration = { navController.navigate(Routes.ADMIN) },
                            onOpenCreateListing = { navController.navigate(Routes.CREATE_LISTING) }
                        )
                    }

                    composable(Routes.AI) {
                        BusinessAiScreen(
                            viewModel = aiViewModel,
                            regionSettings = regionSettings,
                            initialTab = aiInitialTab
                        )
                    }

                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            settingsViewModel = settingsViewModel,
                            regionSettings = regionSettings,
                            accountLabel = accountLabel,
                            isCloudSignedIn = isCloudSignedIn,
                            onSignOut = onSignOut,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(Routes.ADMIN) {
                        AdminModerationScreen(
                            viewModel = sellerViewModel,
                            regionSettings = regionSettings,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}

private fun buildRepository(app: Application): VusaniRepository {
    val dbId = app.getString(R.string.firestore_database_id)
    val db = FirebaseFirestore.getInstance(dbId)
    return VusaniRepository(db)
}

package com.example.ui.shell

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ConnectedChannel
import com.example.ui.auth.signOutFromGoogle
import com.example.ui.screens.ActivityHistoryScreen
import com.example.ui.screens.AiSeoStudioScreen
import com.example.ui.screens.AiVideoAnalyzerScreen
import com.example.ui.screens.AnalyticsStudioScreen
import com.example.ui.screens.ChannelManagerScreen
import com.example.ui.screens.ChannelResearchScreen
import com.example.ui.screens.CommentsManagerScreen
import com.example.ui.screens.HelpSupportScreen
import com.example.ui.screens.McpToolCenterScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.PlaylistManagerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ThumbnailStudioScreen
import com.example.ui.screens.UploadCenterScreen
import com.example.ui.screens.VideoLibraryScreen
import com.example.ui.theme.StudioBorderNavy
import com.example.ui.theme.StudioCardNavy
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioDeepNavy
import com.example.ui.theme.StudioElectricBlue
import com.example.ui.theme.StudioGlassNavy
import com.example.ui.theme.StudioViolet
import com.example.ui.theme.StudioVoidNavy
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardShell(
    viewModel: StudioViewModel,
    onSignedOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val channels by viewModel.channels.collectAsStateWithLifecycle()
    val uploadJobs by viewModel.uploadJobs.collectAsStateWithLifecycle()
    val notifications by viewModel.notifications.collectAsStateWithLifecycle()
    val activityLogs by viewModel.activityLogs.collectAsStateWithLifecycle()

    val activeChannel: ConnectedChannel? = remember(channels, userProfile) {
        val targetId = userProfile?.activeChannelId ?: userProfile?.defaultChannelId
        channels.firstOrNull { it.channelId == targetId }
            ?: channels.firstOrNull { it.defaultChannel }
            ?: channels.firstOrNull()
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = AppRoute.fromRoute(backStackEntry?.destination?.route)

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    var showSearchBar by remember { mutableStateOf(false) }
    var showChannelMenu by remember { mutableStateOf(false) }
    var showProfileMenu by remember { mutableStateOf(false) }
    var showQuickActions by remember { mutableStateOf(false) }

    val unreadCount = remember(notifications) { notifications.count { !it.read } }
    val reducedMotion = userProfile?.reducedMotion ?: false

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    fun navigateTo(route: AppRoute) {
        navController.navigate(route.route) {
            popUpTo(AppRoute.OVERVIEW.route) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
        scope.launch { drawerState.close() }
    }

    fun performSignOut() {
        signOutFromGoogle(credentialManager, scope, onSignOutComplete = onSignedOut)
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    BackHandler(enabled = showSearchBar && !drawerState.isOpen) {
        showSearchBar = false
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = StudioDeepNavy,
                modifier = Modifier.widthIn(max = 310.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 16.dp, horizontal = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(Brush.linearGradient(listOf(StudioCyan, StudioElectricBlue, StudioViolet))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = StudioVoidNavy)
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(stringResource(R.string.brand_title), style = MaterialTheme.typography.titleLarge, color = StudioCyan)
                            Text("16 Studio Modules", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    HorizontalDivider(color = StudioBorderNavy, modifier = Modifier.padding(vertical = 8.dp))

                    NavGroup.entries.forEach { group ->
                        Text(
                            text = group.title.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = StudioCyan,
                            modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 4.dp),
                        )
                        AppRoute.entries.filter { it.group == group }.forEach { item ->
                            NavigationDrawerItem(
                                selected = currentRoute == item,
                                onClick = { navigateTo(item) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
                                badge = if (item == AppRoute.NOTIFICATIONS && unreadCount > 0) {
                                    { Badge { Text(unreadCount.toString()) } }
                                } else null,
                                colors = NavigationDrawerItemDefaults.colors(
                                    selectedContainerColor = StudioElectricBlue.copy(alpha = 0.22f),
                                    selectedIconColor = StudioCyan,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unselectedContainerColor = Color.Transparent,
                                ),
                                modifier = Modifier.padding(vertical = 2.dp),
                            )
                        }
                    }
                }
            }
        },
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isWideScreen = maxWidth >= 720.dp

            Row(modifier = Modifier.fillMaxSize()) {
                if (isWideScreen) {
                    NavigationRail(
                        containerColor = StudioDeepNavy,
                        header = {
                            IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                Icon(Icons.Rounded.Menu, contentDescription = "Open full navigation menu")
                            }
                        },
                    ) {
                        listOf(
                            AppRoute.OVERVIEW,
                            AppRoute.CHANNEL_MANAGER,
                            AppRoute.VIDEO_LIBRARY,
                            AppRoute.UPLOAD_CENTER,
                            AppRoute.ANALYTICS_STUDIO,
                            AppRoute.AI_SEO_STUDIO,
                            AppRoute.MCP_TOOL_CENTER,
                        ).forEach { route ->
                            NavigationRailItem(
                                selected = currentRoute == route,
                                onClick = { navigateTo(route) },
                                icon = { Icon(route.icon, contentDescription = route.label) },
                                label = { Text(route.shortLabel, maxLines = 1) },
                            )
                        }
                    }
                }

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        Column {
                            TopAppBar(
                                colors = TopAppBarDefaults.topAppBarColors(
                                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                                ),
                                navigationIcon = {
                                    IconButton(
                                        onClick = { scope.launch { drawerState.open() } },
                                        modifier = Modifier.testTag("drawer_menu_button"),
                                    ) {
                                        Icon(Icons.Rounded.Menu, contentDescription = "Open Navigation Drawer")
                                    }
                                },
                                title = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = currentRoute.label,
                                            style = MaterialTheme.typography.titleLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Box {
                                            Surface(
                                                onClick = { showChannelMenu = true },
                                                shape = RoundedCornerShape(999.dp),
                                                color = StudioGlassNavy,
                                                border = BorderStroke(1.dp, StudioBorderNavy),
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Icon(Icons.Rounded.AccountTree, contentDescription = null, tint = StudioCyan, modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = activeChannel?.title ?: "Select Channel",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.widthIn(max = 110.dp),
                                                    )
                                                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Switch Channel", modifier = Modifier.size(16.dp))
                                                }
                                            }
                                            DropdownMenu(
                                                expanded = showChannelMenu,
                                                onDismissRequest = { showChannelMenu = false },
                                            ) {
                                                channels.forEach { ch ->
                                                    DropdownMenuItem(
                                                        text = {
                                                            Text(
                                                                "${ch.title}${if (ch.channelId == activeChannel?.channelId) " (Active)" else ""}",
                                                                fontWeight = if (ch.channelId == activeChannel?.channelId) FontWeight.Bold else FontWeight.Normal,
                                                            )
                                                        },
                                                        onClick = {
                                                            showChannelMenu = false
                                                            viewModel.switchActiveChannel(ch.channelId)
                                                        },
                                                    )
                                                }
                                                HorizontalDivider()
                                                DropdownMenuItem(
                                                    text = { Text("Manage / Add Channels") },
                                                    leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                                    onClick = {
                                                        showChannelMenu = false
                                                        navigateTo(AppRoute.CHANNEL_MANAGER)
                                                    },
                                                )
                                            }
                                        }
                                    }
                                },
                                actions = {
                                    IconButton(onClick = { showSearchBar = !showSearchBar }) {
                                        Icon(
                                            if (showSearchBar) Icons.Rounded.Close else Icons.Rounded.Search,
                                            contentDescription = "Global Search",
                                        )
                                    }
                                    IconButton(onClick = { navigateTo(AppRoute.NOTIFICATIONS) }) {
                                        BadgedBox(
                                            badge = {
                                                if (unreadCount > 0) Badge { Text(unreadCount.toString()) }
                                            }
                                        ) {
                                            Icon(Icons.Rounded.Notifications, contentDescription = "Notifications")
                                        }
                                    }
                                    Box {
                                        IconButton(onClick = { showProfileMenu = true }) {
                                            if (!userProfile?.photoUrl.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = userProfile?.photoUrl,
                                                    contentDescription = "Profile Menu",
                                                    modifier = Modifier.size(28.dp).clip(CircleShape),
                                                    contentScale = ContentScale.Crop,
                                                )
                                            } else {
                                                Icon(Icons.Rounded.AccountCircle, contentDescription = "Profile Menu")
                                            }
                                        }
                                        DropdownMenu(
                                            expanded = showProfileMenu,
                                            onDismissRequest = { showProfileMenu = false },
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text(if (userProfile?.darkTheme != false) "Switch to Light Theme" else "Switch to Dark Theme") },
                                                leadingIcon = {
                                                    Icon(
                                                        if (userProfile?.darkTheme != false) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                                        contentDescription = null,
                                                    )
                                                },
                                                onClick = {
                                                    showProfileMenu = false
                                                    viewModel.updateThemePreferences(darkTheme = !(userProfile?.darkTheme ?: true))
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Settings") },
                                                leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                                                onClick = {
                                                    showProfileMenu = false
                                                    navigateTo(AppRoute.SETTINGS)
                                                },
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Sign Out") },
                                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null) },
                                                onClick = {
                                                    showProfileMenu = false
                                                    performSignOut()
                                                },
                                            )
                                        }
                                    }
                                },
                            )

                            if (showSearchBar) {
                                OutlinedTextField(
                                    value = uiState.globalSearchQuery,
                                    onValueChange = { viewModel.updateGlobalSearch(it) },
                                    placeholder = { Text("Global filter across Video Library...") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                )
                            }
                        }
                    },
                    floatingActionButton = {
                        Box {
                            FloatingActionButton(
                                onClick = { showQuickActions = true },
                                containerColor = StudioCyan,
                                contentColor = StudioVoidNavy,
                                modifier = Modifier.testTag("quick_actions_fab"),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Quick Actions")
                            }
                            DropdownMenu(
                                expanded = showQuickActions,
                                onDismissRequest = { showQuickActions = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Upload Video") },
                                    leadingIcon = { Icon(Icons.Rounded.CloudUpload, contentDescription = null) },
                                    onClick = {
                                        showQuickActions = false
                                        navigateTo(AppRoute.UPLOAD_CENTER)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("AI SEO Studio") },
                                    leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null) },
                                    onClick = {
                                        showQuickActions = false
                                        navigateTo(AppRoute.AI_SEO_STUDIO)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Add YouTube Channel") },
                                    leadingIcon = { Icon(Icons.Rounded.AccountTree, contentDescription = null) },
                                    onClick = {
                                        showQuickActions = false
                                        navigateTo(AppRoute.CHANNEL_MANAGER)
                                    },
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .background(MaterialTheme.colorScheme.background),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(modifier = Modifier.widthIn(max = 920.dp).fillMaxSize()) {
                            NavHost(
                                navController = navController,
                                startDestination = AppRoute.OVERVIEW.route,
                            ) {
                                composable(AppRoute.OVERVIEW.route) {
                                    OverviewScreen(uiState, channels, activeChannel, ::navigateTo, viewModel)
                                }
                                composable(AppRoute.CHANNEL_MANAGER.route) {
                                    ChannelManagerScreen(uiState, channels, activeChannel, viewModel)
                                }
                                composable(AppRoute.VIDEO_LIBRARY.route) {
                                    VideoLibraryScreen(uiState, activeChannel, reducedMotion, viewModel, ::navigateTo)
                                }
                                composable(AppRoute.UPLOAD_CENTER.route) {
                                    UploadCenterScreen(uiState, activeChannel, uploadJobs, viewModel)
                                }
                                composable(AppRoute.ANALYTICS_STUDIO.route) {
                                    AnalyticsStudioScreen(uiState, activeChannel, reducedMotion, viewModel, ::navigateTo)
                                }
                                composable(AppRoute.AI_SEO_STUDIO.route) {
                                    AiSeoStudioScreen(uiState, reducedMotion, viewModel)
                                }
                                composable(AppRoute.AI_VIDEO_ANALYZER.route) {
                                    AiVideoAnalyzerScreen(uiState, reducedMotion, viewModel)
                                }
                                composable(AppRoute.THUMBNAIL_STUDIO.route) {
                                    ThumbnailStudioScreen(uiState, activeChannel, viewModel, ::navigateTo)
                                }
                                composable(AppRoute.PLAYLIST_MANAGER.route) {
                                    PlaylistManagerScreen(uiState, activeChannel, reducedMotion, viewModel, ::navigateTo)
                                }
                                composable(AppRoute.COMMENTS_MANAGER.route) {
                                    CommentsManagerScreen(uiState, activeChannel, reducedMotion, viewModel, ::navigateTo)
                                }
                                composable(AppRoute.CHANNEL_RESEARCH.route) {
                                    ChannelResearchScreen(uiState, reducedMotion, viewModel)
                                }
                                composable(AppRoute.MCP_TOOL_CENTER.route) {
                                    McpToolCenterScreen(uiState, reducedMotion, viewModel)
                                }
                                composable(AppRoute.NOTIFICATIONS.route) {
                                    NotificationsScreen(notifications, viewModel)
                                }
                                composable(AppRoute.ACTIVITY_HISTORY.route) {
                                    ActivityHistoryScreen(activityLogs)
                                }
                                composable(AppRoute.SETTINGS.route) {
                                    SettingsScreen(userProfile, uiState, viewModel, ::performSignOut)
                                }
                                composable(AppRoute.HELP_SUPPORT.route) {
                                    HelpSupportScreen()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

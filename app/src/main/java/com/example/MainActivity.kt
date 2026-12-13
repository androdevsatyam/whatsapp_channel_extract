package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.accessibility.SystemPermissionHelper
import com.example.ai.configureAppCheck
import com.example.ui.BriefCastViewModel
import com.example.ui.screens.DigestDetailScreen
import com.example.ui.screens.DigestsScreen
import com.example.ui.screens.PracticeChannelScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.BriefCastTheme

private const val ROUTE_STUDIO = "studio"
private const val ROUTE_DIGESTS = "digests"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_PRACTICE = "practice_channel"
private const val ROUTE_DIGEST_DETAIL = "digest_detail/{digestId}"

private data class TopLevelTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val TOP_LEVEL_TABS = listOf(
    TopLevelTab(
        route = ROUTE_STUDIO,
        labelRes = R.string.nav_studio,
        selectedIcon = Icons.Rounded.Radar,
        unselectedIcon = Icons.Outlined.Radar,
        testTag = "nav_tab_studio"
    ),
    TopLevelTab(
        route = ROUTE_DIGESTS,
        labelRes = R.string.nav_digests,
        selectedIcon = Icons.Rounded.Description,
        unselectedIcon = Icons.Outlined.Description,
        testTag = "nav_tab_digests"
    ),
    TopLevelTab(
        route = ROUTE_SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Rounded.Tune,
        unselectedIcon = Icons.Outlined.Tune,
        testTag = "nav_tab_settings"
    )
)

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_DIGEST_ID = "extra_open_digest_id"
    }

    private val pendingDigestIdState = mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (REQUIRED): Configure App Check with launch intent before UI, ViewModels, or Firebase ops.
        configureAppCheck(this, intent)

        handleDeepLinkIntent(intent)
        enableEdgeToEdge()

        setContent {
            BriefCastTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    BriefCastAppShell(
                        pendingDigestId = pendingDigestIdState.value,
                        onConsumePendingDigestId = { pendingDigestIdState.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDeepLinkIntent(intent)
    }

    private fun handleDeepLinkIntent(intent: Intent?) {
        val digestId = intent?.getLongExtra(EXTRA_OPEN_DIGEST_ID, -1L) ?: -1L
        if (digestId > 0L) {
            pendingDigestIdState.value = digestId
        }
    }
}

@Composable
private fun BriefCastAppShell(
    pendingDigestId: Long?,
    onConsumePendingDigestId: () -> Unit,
    viewModel: BriefCastViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()

    val readiness by viewModel.readiness.collectAsStateWithLifecycle()
    val captureState by viewModel.captureState.collectAsStateWithLifecycle()
    val allDigests by viewModel.allDigests.collectAsStateWithLifecycle()
    val filteredDigests by viewModel.filteredDigests.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Overlay still works even if notification permission is declined; notification alerts simply remain silent.
        viewModel.toggleFloatingTrackball(enable = true)
    }

    // Refresh overlay & accessibility readiness whenever returning from Android System Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(pendingDigestId) {
        if (pendingDigestId != null && pendingDigestId > 0L) {
            navController.navigate("digest_detail/$pendingDigestId")
            onConsumePendingDigestId()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showTopLevelNav = currentRoute in setOf(ROUTE_STUDIO, ROUTE_DIGESTS, ROUTE_SETTINGS)

    val handleTrackballToggle: (Boolean) -> Unit = { enable ->
        if (!enable) {
            viewModel.toggleFloatingTrackball(false)
        } else if (!SystemPermissionHelper.canDrawOverlays(context)) {
            Toast.makeText(
                context,
                "Allow 'Display over other apps' first so the trackball can float over WhatsApp.",
                Toast.LENGTH_LONG
            ).show()
            context.startActivity(SystemPermissionHelper.overlayPermissionIntent(context))
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.toggleFloatingTrackball(true)
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useNavRail && showTopLevelNav) {
                NavigationRail {
                    TOP_LEVEL_TABS.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationRailItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(tab.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = stringResource(tab.labelRes)
                                )
                            },
                            label = { Text(stringResource(tab.labelRes)) },
                            modifier = Modifier.testTag(tab.testTag)
                        )
                    }
                }
            }

            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useNavRail && showTopLevelNav) {
                        NavigationBar {
                            TOP_LEVEL_TABS.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(if (showTopLevelNav) innerPadding else androidx.compose.foundation.layout.PaddingValues(0.dp))
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_STUDIO
                    ) {
                        composable(ROUTE_STUDIO) {
                            StudioScreen(
                                readiness = readiness,
                                captureState = captureState,
                                totalDigests = allDigests.size,
                                totalLinksExtracted = allDigests.sumOf { it.attachmentCount },
                                onRequestTrackballToggle = handleTrackballToggle,
                                onOpenPracticeChannel = { navController.navigate(ROUTE_PRACTICE) },
                                onOpenDigestDetail = { id -> navController.navigate("digest_detail/$id") },
                                onStopScrollAndBuildPdf = viewModel::stopScrollingAndBuildPdf,
                                onCancelCapture = viewModel::cancelActiveCapture,
                                onResetCaptureState = viewModel::resetCaptureState
                            )
                        }

                        composable(ROUTE_DIGESTS) {
                            DigestsScreen(
                                digests = filteredDigests,
                                searchQuery = searchQuery,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onOpenDigestDetail = { id -> navController.navigate("digest_detail/$id") },
                                onDeleteDigest = viewModel::deleteDigest,
                                onGoToPracticeChannel = { navController.navigate(ROUTE_PRACTICE) }
                            )
                        }

                        composable(ROUTE_SETTINGS) {
                            SettingsScreen(
                                settings = settings,
                                onUpdateScrollDelay = viewModel::updateScrollDelay,
                                onUpdateMaxScrollSteps = viewModel::updateMaxScrollSteps,
                                onUpdateIncludeTranscript = viewModel::updateIncludeRawTranscript,
                                onUpdateSaveCopyToDownloads = viewModel::updateSaveCopyToDownloads,
                                onUpdateTrackballOpacity = viewModel::updateTrackballOpacity
                            )
                        }

                        composable(ROUTE_PRACTICE) {
                            PracticeChannelScreen(
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(
                            route = ROUTE_DIGEST_DETAIL,
                            arguments = listOf(navArgument("digestId") { type = NavType.LongType })
                        ) { entry ->
                            val id = entry.arguments?.getLong("digestId") ?: -1L
                            val digest by viewModel.observeDigest(id).collectAsStateWithLifecycle(initialValue = null)
                            val retryingId by viewModel.retryingDigestId.collectAsStateWithLifecycle()
                            val retryError by viewModel.retryErrorMessage.collectAsStateWithLifecycle()
                            DigestDetailScreen(
                                digest = digest,
                                isRetryingAi = retryingId == id,
                                retryErrorMessage = retryError,
                                onRetryAiSummary = viewModel::retryAiSummary,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}

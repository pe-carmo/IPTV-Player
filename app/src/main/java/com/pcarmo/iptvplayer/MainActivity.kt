package com.pcarmo.iptvplayer

import android.app.PictureInPictureParams
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import com.pcarmo.iptvplayer.cast.CastManager
import com.pcarmo.iptvplayer.ui.components.AppPrimaryButton
import com.pcarmo.iptvplayer.ui.components.AppSecondaryButton
import com.pcarmo.iptvplayer.ui.components.tvFocusBorder
import com.pcarmo.iptvplayer.ui.screens.ChannelListScreen
import com.pcarmo.iptvplayer.ui.screens.HomeScreen
import com.pcarmo.iptvplayer.ui.screens.SavedPlaylistsScreen
import com.pcarmo.iptvplayer.ui.screens.SettingsScreen
import com.pcarmo.iptvplayer.ui.screens.VideoPlayerScreen
import com.pcarmo.iptvplayer.ui.theme.IptvPlayerTheme
import com.pcarmo.iptvplayer.viewmodel.IPTVViewModel
import com.pcarmo.iptvplayer.viewmodel.Screen
import com.pcarmo.iptvplayer.viewmodel.ThemeMode

class MainActivity : AppCompatActivity() {
    private var isInPipModeState by mutableStateOf(false)
    private var isVideoScreenActive: Boolean = false

    @UnstableApi
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CastManager.initialize(this)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        setContent {
            IptvApp(
                isInPipMode = isInPipModeState,
                onVideoScreenActiveChanged = { active ->
                    isVideoScreenActive = active
                    updateAutoPipParams(active)
                },
                onEnterPipRequest = { enterPipIfSupported() },
            )
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isVideoScreenActive && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            enterPipIfSupported()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
    }

    private fun supportsPip(): Boolean = packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun buildPipParams(autoEnter: Boolean = isVideoScreenActive): PictureInPictureParams {
        val builder =
            PictureInPictureParams
                .Builder()
                .setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
        }
        return builder.build()
    }

    private fun updateAutoPipParams(active: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && supportsPip()) {
            runCatching { setPictureInPictureParams(buildPipParams(autoEnter = active)) }
        }
    }

    private fun enterPipIfSupported() {
        if (supportsPip() && !isInPictureInPictureMode) {
            runCatching { enterPictureInPictureMode(buildPipParams(autoEnter = isVideoScreenActive)) }
        }
    }
}

@UnstableApi
@Composable
fun IptvApp(
    isInPipMode: Boolean = false,
    onVideoScreenActiveChanged: (Boolean) -> Unit = {},
    onEnterPipRequest: () -> Unit = {},
) {
    val viewModel: IPTVViewModel = viewModel()
    val uiState by viewModel.uiState.collectAsState()
    val epgByChannelId by viewModel.epgByChannelId.collectAsState()
    val updateState by viewModel.updateState.collectAsState()

    val darkTheme =
        when (uiState.themeMode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }

    LaunchedEffect(uiState.currentScreen) {
        onVideoScreenActiveChanged(uiState.currentScreen == Screen.VideoPlayer)
    }

    var showExitDialog by remember { mutableStateOf(false) }
    val activity = LocalActivity.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val isImmersiveFullscreen = isLandscape || uiState.currentScreen == Screen.VideoPlayer

    LaunchedEffect(activity, isImmersiveFullscreen) {
        val window = activity?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (isImmersiveFullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    BackHandler(enabled = true) {
        when {
            uiState.currentScreen == Screen.VideoPlayer -> viewModel.clearSelectedChannel()
            uiState.currentScreen == Screen.SavedPlaylists -> viewModel.navigateBackFromSavedPlaylists()
            uiState.currentScreen == Screen.Settings -> viewModel.navigateToHome()
            uiState.currentScreen == Screen.ChannelList && !isLandscape && uiState.selectedCategory != null ->
                viewModel.clearSelectedCategory()
            uiState.currentScreen == Screen.ChannelList -> viewModel.navigateToHome()
            else -> showExitDialog = true
        }
    }

    IptvPlayerTheme(darkTheme = darkTheme) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets =
                if (isImmersiveFullscreen) {
                    WindowInsets(0, 0, 0, 0)
                } else {
                    ScaffoldDefaults.contentWindowInsets
                },
        ) { innerPadding ->
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
            ) {
                when (uiState.currentScreen) {
                    Screen.Home -> {
                        HomeScreen(
                            uiState = uiState,
                            onSelectContentTab = { tab -> viewModel.selectContentTab(tab) },
                            onRefreshPlaylist = { viewModel.refreshCurrentPlaylist() },
                            onShowSettings = { viewModel.navigateToSettings() },
                            onShowSavedPlaylists = { viewModel.navigateToSavedPlaylists(returnTo = Screen.Home) },
                        )
                    }
                    Screen.VideoPlayer -> {
                        uiState.selectedChannel?.let { channel ->
                            VideoPlayerScreen(
                                channel = channel,
                                allChannels = uiState.channels,
                                favoriteChannels = uiState.favoriteChannels,
                                recentChannels = uiState.recentChannels,
                                epg = uiState.activeChannelEpg,
                                epgByChannelId = epgByChannelId,
                                onRequestEpg = { ch -> viewModel.requestEpgForChannel(ch) },
                                onBackClick = { viewModel.clearSelectedChannel() },
                                orientationBeforeStream = uiState.orientationBeforeStream,
                                isInPipMode = isInPipMode,
                                initialPositionMs = uiState.selectedChannelResumeMs,
                                onSaveProgress = { pos, dur -> viewModel.savePlaybackProgress(channel, pos, dur) },
                                onToggleFavorite = { viewModel.toggleFavorite(channel) },
                                onSelectChannel = { next -> viewModel.selectChannel(next) },
                                onPreviousChannel = { viewModel.switchToPreviousChannel() },
                                onNextChannel = { viewModel.switchToNextChannel() },
                                onEnterPip = onEnterPipRequest,
                            )
                        }
                    }
                    Screen.Settings -> {
                        SettingsScreen(
                            themeMode = uiState.themeMode,
                            savedPlaylistsCount = uiState.savedPlaylists.size,
                            updateState = updateState,
                            onThemeModeChange = { mode -> viewModel.setThemeMode(mode) },
                            onOpenPlaylists = { viewModel.navigateToSavedPlaylists(returnTo = Screen.Settings) },
                            onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                            onInstallUpdate = { viewModel.startUpdateInstall() },
                            onBack = { viewModel.navigateToHome() },
                        )
                    }
                    Screen.SavedPlaylists -> {
                        SavedPlaylistsScreen(
                            playlists = uiState.savedPlaylists,
                            activePlaylistId = uiState.activePlaylistId,
                            loadingPlaylistId = uiState.loadingPlaylistId,
                            onAddXtream = { name, host, username, password ->
                                viewModel.addXtreamFromDialog(name, host, username, password)
                            },
                            onAddM3U = { name, url, epgUrl -> viewModel.addM3UPlaylist(name, url, epgUrl) },
                            onUpdateXtream = { oldId, name, host, username, password ->
                                viewModel.updateXtreamPlaylist(oldId, name, host, username, password)
                            },
                            onUpdateM3U = { oldId, name, url, epgUrl ->
                                viewModel.updateM3UPlaylist(oldId, name, url, epgUrl)
                            },
                            onValidateXtream = { host, username, password ->
                                viewModel.validateXtream(host, username, password)
                            },
                            onAddSamplePlaylist = { viewModel.addSamplePlaylist() },
                            onValidateM3U = { url -> viewModel.validateM3U(url) },
                            onSelectPlaylist = { id -> viewModel.setActivePlaylist(id) },
                            onDeletePlaylist = { id -> viewModel.removePlaylist(id) },
                            onBack = { viewModel.navigateBackFromSavedPlaylists() },
                        )
                    }
                    Screen.ChannelList -> {
                        ChannelListScreen(
                            uiState = uiState,
                            epgByChannelId = epgByChannelId,
                            onChannelClick = { channel -> viewModel.selectChannel(channel) },
                            onToggleFavorite = { channel -> viewModel.toggleFavorite(channel) },
                            onSelectSeriesEpisode = { ep -> viewModel.playSeriesEpisode(ep) },
                            onDismissSeriesDialog = { viewModel.dismissSeriesDialog() },
                            onSearchQueryChange = { query -> viewModel.updateSearchQuery(query) },
                            onCategorySelect = { category -> viewModel.selectGroup(category) },
                            onShowSavedPlaylists = { viewModel.navigateToSavedPlaylists(returnTo = Screen.ChannelList) },
                            onRefreshPlaylist = { viewModel.refreshCurrentPlaylist() },
                            onBackToCategories = { viewModel.clearSelectedCategory() },
                            onBackToHome = { viewModel.navigateToHome() },
                            onSaveScroll = { index, offset -> viewModel.saveChannelListScroll(index, offset) },
                        )
                    }
                }

                if (showExitDialog) {
                    AlertDialog(
                        onDismissRequest = { showExitDialog = false },
                        confirmButton = {
                            AppPrimaryButton(
                                text = stringResource(id = R.string.exit),
                                onClick = {
                                    showExitDialog = false
                                    activity?.finishAndRemoveTask()
                                },
                            )
                        },
                        dismissButton = {
                            AppSecondaryButton(
                                text = stringResource(id = R.string.cancel),
                                onClick = { showExitDialog = false },
                            )
                        },
                        title = { Text(stringResource(id = R.string.exit_app_title)) },
                        text = { Text(stringResource(id = R.string.exit_app_message)) },
                    )
                }

                val pendingUpdate = updateState.availableUpdate
                if (updateState.showUpdateDialog && pendingUpdate != null) {
                    AlertDialog(
                        onDismissRequest = {
                            if (!updateState.isDownloading) {
                                viewModel.dismissUpdateDialog()
                            }
                        },
                        title = { Text(stringResource(id = R.string.update_available_title)) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text =
                                        stringResource(
                                            id = R.string.update_available_message,
                                            pendingUpdate.versionName,
                                        ),
                                )
                                if (updateState.isDownloading) {
                                    val pct = (updateState.downloadProgress * 100).toInt()
                                    Text(
                                        text = stringResource(id = R.string.downloading_update, pct),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    LinearProgressIndicator(
                                        progress = { updateState.downloadProgress },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                                updateState.statusMessage?.let { msg ->
                                    Text(
                                        text = msg,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                updateState.errorMessage?.let { err ->
                                    Text(
                                        text = err,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AppSecondaryButton(
                                        text = stringResource(id = R.string.later),
                                        enabled = !updateState.isDownloading,
                                        onClick = { viewModel.dismissUpdateDialog() },
                                    )
                                    AppPrimaryButton(
                                        text = stringResource(id = R.string.update_now),
                                        enabled = !updateState.isDownloading,
                                        onClick = { viewModel.startUpdateInstall() },
                                    )
                                }
                                TextButton(
                                    onClick = { viewModel.ignoreCurrentUpdate() },
                                    enabled = !updateState.isDownloading,
                                    modifier = Modifier.tvFocusBorder(shape = RoundedCornerShape(8.dp)),
                                ) {
                                    Text(text = stringResource(id = R.string.dont_remind_again))
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

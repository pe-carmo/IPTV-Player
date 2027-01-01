package com.pcarmo.iptvplayer.ui.screens

import android.app.Activity
import android.app.UiModeManager
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.pcarmo.iptvplayer.R
import com.pcarmo.iptvplayer.cast.CastManager
import com.pcarmo.iptvplayer.model.Channel
import com.pcarmo.iptvplayer.model.ChannelEpg
import com.pcarmo.iptvplayer.ui.components.AppDialog
import com.pcarmo.iptvplayer.ui.components.AppPrimaryButton
import com.pcarmo.iptvplayer.ui.components.AppSecondaryButton
import com.pcarmo.iptvplayer.ui.components.CastRouteButton
import com.pcarmo.iptvplayer.ui.components.PlayerChannelsOverlay
import com.pcarmo.iptvplayer.ui.components.tvFocusBorder
import com.pcarmo.iptvplayer.viewmodel.AvailableTracks
import com.pcarmo.iptvplayer.viewmodel.PlaybackError
import com.pcarmo.iptvplayer.viewmodel.ResizeModeOption
import com.pcarmo.iptvplayer.viewmodel.TrackOption
import com.pcarmo.iptvplayer.viewmodel.VideoPlayerViewModel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@UnstableApi
@Composable
fun VideoPlayerScreen(
    channel: Channel,
    allChannels: List<Channel> = emptyList(),
    favoriteChannels: List<Channel> = emptyList(),
    recentChannels: List<Channel> = emptyList(),
    epg: ChannelEpg? = null,
    epgByChannelId: Map<String, ChannelEpg> = emptyMap(),
    onRequestEpg: (Channel) -> Unit = {},
    onBackClick: () -> Unit,
    orientationBeforeStream: Int? = null,
    isInPipMode: Boolean = false,
    initialPositionMs: Long = 0L,
    onSaveProgress: (positionMs: Long, durationMs: Long) -> Unit = { _, _ -> },
    onToggleFavorite: () -> Unit = {},
    onSelectChannel: (Channel) -> Unit = {},
    onPreviousChannel: () -> Unit = {},
    onNextChannel: () -> Unit = {},
    onEnterPip: () -> Unit = {},
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val supportsPip =
        remember(context) {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        }
    val isTv =
        remember(context) {
            val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
            uiModeManager?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        }
    val audioManager =
        remember(context) {
            context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        }
    val maxVolume = remember(audioManager) { audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15 }

    var brightnessLevel by remember {
        val currentBrightness = activity?.window?.attributes?.screenBrightness ?: -1f
        mutableFloatStateOf(if (currentBrightness in 0f..1f) currentBrightness else 0.5f)
    }
    var volumeLevel by remember {
        val currentVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: (maxVolume / 2)
        mutableFloatStateOf(currentVol.toFloat() / maxVolume.toFloat())
    }
    var activeGestureIndicator by remember { mutableStateOf<String?>(null) }

    DisposableEffect(activity) {
        val window = activity?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val vm: VideoPlayerViewModel = viewModel()
    val exoPlayer = vm.exoPlayer
    val playbackError by vm.playbackError.collectAsState()
    val isBuffering by vm.isBuffering.collectAsState()
    val resizeMode by vm.resizeMode.collectAsState()
    val availableTracks by vm.availableTracks.collectAsState()
    val castState by CastManager.state.collectAsState()
    var wasCasting by remember { mutableStateOf(false) }

    var controlsVisible by remember { mutableStateOf(true) }
    var showTracksDialog by remember { mutableStateOf(false) }
    var showChannelDrawer by remember { mutableStateOf(false) }
    var rotationLocked by remember { mutableStateOf(false) }
    var interactionNonce by remember { mutableIntStateOf(0) }

    val rootFocusRequester = remember { FocusRequester() }
    val primaryControlFocusRequester = remember { FocusRequester() }
    val retryButtonFocusRequester = remember { FocusRequester() }

    LaunchedEffect(channel.url, initialPositionMs, castState.isConnected) {
        if (castState.isConnected) {
            val resumePos =
                if (!wasCasting && channel.contentType != Channel.CONTENT_LIVE && exoPlayer.currentPosition > 0L) {
                    exoPlayer.currentPosition
                } else {
                    initialPositionMs
                }
            wasCasting = true
            vm.stopPlayback(clear = false)
            CastManager.loadChannel(channel, resumePos)
            controlsVisible = true
            interactionNonce++
        } else {
            val resumePos =
                if (wasCasting && channel.contentType != Channel.CONTENT_LIVE) {
                    CastManager.currentPositionMs().takeIf { it > 0L } ?: initialPositionMs
                } else {
                    initialPositionMs
                }
            wasCasting = false
            vm.setUrl(channel.url, resumePos)
            controlsVisible = true
            interactionNonce++
        }
    }

    LaunchedEffect(channel.url, channel.contentType) {
        if (channel.contentType == Channel.CONTENT_LIVE) return@LaunchedEffect
        while (true) {
            delay(5_000L)
            if (exoPlayer.isPlaying) {
                val pos = exoPlayer.currentPosition
                val dur = exoPlayer.duration.coerceAtLeast(0L)
                if (pos > 0L) {
                    onSaveProgress(pos, dur)
                }
            }
        }
    }

    fun persistCurrentProgress() {
        if (channel.contentType != Channel.CONTENT_LIVE) {
            val pos = exoPlayer.currentPosition
            val dur = exoPlayer.duration.coerceAtLeast(0L)
            if (pos > 0L) {
                onSaveProgress(pos, dur)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (activity?.isChangingConfigurations != true) {
                persistCurrentProgress()
                vm.stopPlayback(clear = true)
            }
        }
    }

    fun restoreAndUnlock(prevConfig: Int?) {
        prevConfig?.let { prev ->
            val mapped =
                if (prev == Configuration.ORIENTATION_LANDSCAPE) {
                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            activity?.requestedOrientation = mapped
            Handler(Looper.getMainLooper()).postDelayed({
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }, 300L)
        }
    }

    BackHandler {
        when {
            showChannelDrawer -> {
                showChannelDrawer = false
                runCatching { rootFocusRequester.requestFocus() }
            }
            controlsVisible && playbackError == null -> {
                controlsVisible = false
                runCatching { rootFocusRequester.requestFocus() }
            }
            else -> {
                persistCurrentProgress()
                vm.stopPlayback(clear = true)
                restoreAndUnlock(orientationBeforeStream)
                onBackClick()
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var stoppedByLifecycle = false
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_STOP -> {
                        if (activity?.isChangingConfigurations != true) {
                            stoppedByLifecycle = true
                            persistCurrentProgress()
                            vm.stopPlayback()
                        }
                    }
                    Lifecycle.Event.ON_START -> {
                        if (stoppedByLifecycle) {
                            stoppedByLifecycle = false
                            if (!CastManager.state.value.isConnected) {
                                vm.resumePlayback()
                            }
                        }
                    }
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(
        controlsVisible,
        interactionNonce,
        playbackError,
        showTracksDialog,
        showChannelDrawer,
        isInPipMode,
        castState.isConnected,
        castState.isConnecting,
    ) {
        if (isInPipMode) {
            controlsVisible = false
            showTracksDialog = false
            showChannelDrawer = false
            return@LaunchedEffect
        }
        if (
            controlsVisible &&
            playbackError == null &&
            !showTracksDialog &&
            !showChannelDrawer &&
            !castState.isConnected &&
            !castState.isConnecting
        ) {
            delay(5_000L)
            controlsVisible = false
            runCatching { rootFocusRequester.requestFocus() }
        }
    }

    LaunchedEffect(controlsVisible, playbackError, showTracksDialog, showChannelDrawer, isInPipMode) {
        if (isInPipMode || showTracksDialog || showChannelDrawer) return@LaunchedEffect
        when {
            playbackError != null -> runCatching { retryButtonFocusRequester.requestFocus() }
            controlsVisible -> runCatching { primaryControlFocusRequester.requestFocus() }
            else -> runCatching { rootFocusRequester.requestFocus() }
        }
    }

    fun applyBrightness(newLevel: Float) {
        val clamped = newLevel.coerceIn(0.05f, 1f)
        brightnessLevel = clamped
        activity?.window?.let { win ->
            val attrs = win.attributes
            attrs.screenBrightness = clamped
            win.attributes = attrs
        }
    }

    fun applyVolume(newLevel: Float) {
        val clamped = newLevel.coerceIn(0f, 1f)
        volumeLevel = clamped
        val targetStep = (clamped * maxVolume).roundToInt().coerceIn(0, maxVolume)
        audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
    }

    fun togglePlayPause() {
        if (castState.isConnected) {
            CastManager.togglePlayPause()
        } else if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            exoPlayer.play()
        }
        controlsVisible = true
        interactionNonce++
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .focusRequester(rootFocusRequester)
                .focusable()
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                ) {
                    controlsVisible = !controlsVisible
                    if (controlsVisible) {
                        interactionNonce++
                    }
                }.onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (playbackError != null || showChannelDrawer || showTracksDialog) return@onPreviewKeyEvent false

                    when (keyEvent.key) {
                        Key.ChannelUp -> {
                            onNextChannel()
                            true
                        }
                        Key.ChannelDown -> {
                            onPreviousChannel()
                            true
                        }
                        Key.MediaPlayPause, Key.Spacebar -> {
                            togglePlayPause()
                            true
                        }
                        Key.DirectionUp -> {
                            if (!controlsVisible) {
                                onPreviousChannel()
                                true
                            } else {
                                interactionNonce++
                                false
                            }
                        }
                        Key.DirectionDown -> {
                            if (!controlsVisible) {
                                onNextChannel()
                                true
                            } else {
                                interactionNonce++
                                false
                            }
                        }
                        Key.DirectionCenter, Key.Enter, Key.Menu, Key.DirectionLeft, Key.DirectionRight -> {
                            if (!controlsVisible) {
                                controlsVisible = true
                                interactionNonce++
                                true
                            } else {
                                interactionNonce++
                                false
                            }
                        }
                        else -> false
                    }
                },
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    this.resizeMode = resizeMode.playerResizeMode
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                view.player = exoPlayer
                view.useController = false
                view.resizeMode = resizeMode.playerResizeMode
            },
        )

        // Mobile-only left (brightness) & right (volume) vertical drag zones & edge sliders
        if (!isTv && !isInPipMode && !showChannelDrawer && !showTracksDialog && playbackError == null && !castState.isConnected) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragStart = { activeGestureIndicator = "brightness" },
                                    onDragEnd = { activeGestureIndicator = null },
                                    onDragCancel = { activeGestureIndicator = null },
                                ) { _, dragAmount ->
                                    val delta = -dragAmount / (size.height.coerceAtLeast(1) * 0.7f)
                                    applyBrightness(brightnessLevel + delta)
                                }
                            },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (controlsVisible || activeGestureIndicator == "brightness") {
                        VerticalEdgeLevelBar(
                            label = stringResource(id = R.string.brightness),
                            level = brightnessLevel,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }

                Box(
                    modifier =
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        val currentVol = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                                        volumeLevel = currentVol.toFloat() / maxVolume.toFloat()
                                        activeGestureIndicator = "volume"
                                    },
                                    onDragEnd = { activeGestureIndicator = null },
                                    onDragCancel = { activeGestureIndicator = null },
                                ) { _, dragAmount ->
                                    val delta = -dragAmount / (size.height.coerceAtLeast(1) * 0.7f)
                                    applyVolume(volumeLevel + delta)
                                }
                            },
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    if (controlsVisible || activeGestureIndicator == "volume") {
                        VerticalEdgeLevelBar(
                            label = stringResource(id = R.string.volume),
                            level = volumeLevel,
                            modifier = Modifier.padding(end = 12.dp),
                        )
                    }
                }
            }
        }

        if ((castState.isConnected || castState.isConnecting) && !isInPipMode && !showChannelDrawer) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 32.dp),
                ) {
                    Text(
                        text =
                            if (castState.isConnecting) {
                                stringResource(id = R.string.connecting_to_cast)
                            } else {
                                stringResource(
                                    id = R.string.casting_to,
                                    castState.deviceName ?: "Chromecast",
                                )
                            },
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = channel.name,
                        color = Color.White,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (castState.errorMessage != null) {
                        Text(
                            text = castState.errorMessage ?: "",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    } else if (castState.isConnecting || castState.isBuffering) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    if (castState.isConnected) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (castState.errorMessage != null) {
                                AppPrimaryButton(
                                    text = stringResource(id = R.string.retry),
                                    onClick = { CastManager.loadChannel(channel) },
                                )
                            }
                            AppSecondaryButton(
                                text = stringResource(id = R.string.stop_casting),
                                onClick = { CastManager.stopCasting() },
                            )
                        }
                    }
                }
            }
        }

        if (controlsVisible && !isInPipMode && !showChannelDrawer) {
            // Top bar: Back, Channel Name/Group, Favorite Star
            Box(
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent),
                            ),
                        ).padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            persistCurrentProgress()
                            vm.stopPlayback(clear = true)
                            restoreAndUnlock(orientationBeforeStream)
                            onBackClick()
                        },
                        modifier = Modifier.tvFocusBorder(shape = CircleShape, focusedColor = Color.White),
                        colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(id = R.string.back),
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = channel.name,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (channel.group.isNotEmpty()) {
                            Text(
                                text = channel.group,
                                color = Color.White.copy(alpha = 0.8f),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        val nowProgram = epg?.nowPlaying
                        val nextProgram = epg?.upNext
                        if (nowProgram != null) {
                            val progress = nowProgram.progressAt(System.currentTimeMillis())
                            Text(
                                text = stringResource(id = R.string.now_playing_prefix, nowProgram.title),
                                color = Color(0xFFFFD54F),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier =
                                    Modifier
                                        .fillMaxWidth(0.75f)
                                        .padding(top = 3.dp, bottom = 2.dp)
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp)),
                                color = Color(0xFFFFB300),
                                trackColor = Color.White.copy(alpha = 0.25f),
                            )
                        }
                        if (nextProgram != null) {
                            Text(
                                text = stringResource(id = R.string.up_next_prefix, nextProgram.title),
                                color = Color.White.copy(alpha = 0.72f),
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    CastRouteButton(
                        isDarkBackground = true,
                        modifier = Modifier.padding(end = 4.dp),
                    )

                    IconButton(
                        onClick = {
                            interactionNonce++
                            onToggleFavorite()
                        },
                        modifier = Modifier.tvFocusBorder(shape = CircleShape, focusedColor = Color.White),
                        colors =
                            IconButtonDefaults.iconButtonColors(
                                contentColor =
                                    if (channel.isFavorite) {
                                        Color(0xFFFFC107)
                                    } else {
                                        Color.White
                                    },
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription =
                                stringResource(
                                    id =
                                        if (channel.isFavorite) {
                                            R.string.remove_from_favorites
                                        } else {
                                            R.string.add_to_favorites
                                        },
                                ),
                        )
                    }
                }
            }

            // Bottom bar: Playback transport & utility controls
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)),
                            ),
                        ).padding(horizontal = 12.dp, vertical = 12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = {
                                interactionNonce++
                                onPreviousChannel()
                            },
                            modifier = Modifier.size(40.dp).tvFocusBorder(shape = CircleShape, focusedColor = Color.White),
                            colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(id = R.string.previous_channel),
                            )
                        }

                        IconButton(
                            onClick = { togglePlayPause() },
                            modifier =
                                Modifier
                                    .size(40.dp)
                                    .focusRequester(primaryControlFocusRequester)
                                    .tvFocusBorder(shape = CircleShape, focusedColor = Color.White),
                            colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = stringResource(id = R.string.play_pause),
                            )
                        }

                        IconButton(
                            onClick = {
                                interactionNonce++
                                onNextChannel()
                            },
                            modifier = Modifier.size(40.dp).tvFocusBorder(shape = CircleShape, focusedColor = Color.White),
                            colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(id = R.string.next_channel),
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (allChannels.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    controlsVisible = false
                                    showChannelDrawer = true
                                },
                                modifier = Modifier.size(40.dp).tvFocusBorder(shape = CircleShape, focusedColor = Color.White),
                                colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.List,
                                    contentDescription = stringResource(id = R.string.channels_list),
                                )
                            }
                        }

                        val resizeLabel =
                            when (resizeMode) {
                                ResizeModeOption.FIT -> stringResource(id = R.string.resize_fit)
                                ResizeModeOption.FILL -> stringResource(id = R.string.resize_fill)
                                ResizeModeOption.ZOOM -> stringResource(id = R.string.resize_zoom)
                            }
                        TextButton(
                            onClick = {
                                interactionNonce++
                                vm.cycleResizeMode()
                            },
                            modifier =
                                Modifier
                                    .defaultMinSize(minWidth = 1.dp, minHeight = 36.dp)
                                    .tvFocusBorder(shape = RoundedCornerShape(8.dp), focusedColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = resizeLabel,
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }

                        TextButton(
                            onClick = {
                                interactionNonce++
                                showTracksDialog = true
                            },
                            modifier =
                                Modifier
                                    .defaultMinSize(minWidth = 1.dp, minHeight = 36.dp)
                                    .tvFocusBorder(shape = RoundedCornerShape(8.dp), focusedColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = stringResource(id = R.string.tracks),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }

                        if (supportsPip) {
                            TextButton(
                                onClick = {
                                    controlsVisible = false
                                    onEnterPip()
                                },
                                modifier =
                                    Modifier
                                        .defaultMinSize(minWidth = 1.dp, minHeight = 36.dp)
                                        .tvFocusBorder(shape = RoundedCornerShape(8.dp), focusedColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(
                                    text = stringResource(id = R.string.pip_short),
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                val orientation = context.resources.configuration.orientation
                                val mapped =
                                    if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
                                        ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                    } else {
                                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                    }
                                rotationLocked = !rotationLocked
                                if (rotationLocked) {
                                    activity?.requestedOrientation = mapped
                                    Toast
                                        .makeText(
                                            context,
                                            context.getString(R.string.rotation_locked),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                } else {
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                    Toast
                                        .makeText(
                                            context,
                                            context.getString(R.string.rotation_unlocked),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                }
                                controlsVisible = false
                            },
                            modifier = Modifier.size(40.dp).tvFocusBorder(shape = CircleShape, focusedColor = Color.White),
                            colors =
                                IconButtonDefaults.iconButtonColors(
                                    contentColor =
                                        if (rotationLocked) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            Color.White
                                        },
                                ),
                        ) {
                            Icon(
                                painter =
                                    painterResource(
                                        id =
                                            if (rotationLocked) {
                                                R.drawable.ic_rotation_locked
                                            } else {
                                                R.drawable.ic_rotation_unlocked
                                            },
                                    ),
                                contentDescription =
                                    stringResource(
                                        id =
                                            if (rotationLocked) {
                                                R.string.rotation_locked
                                            } else {
                                                R.string.rotation_unlocked
                                            },
                                    ),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }

        if (isBuffering && playbackError == null) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center).size(48.dp),
                color = Color.White,
                strokeWidth = 4.dp,
            )
        }

        playbackError?.let { error ->
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    modifier =
                        Modifier
                            .widthIn(max = 380.dp)
                            .fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                    tonalElevation = 6.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = stringResource(id = R.string.stream_unavailable_message),
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text =
                                when (error) {
                                    is PlaybackError.HttpError ->
                                        stringResource(id = R.string.server_returned_http, error.code)
                                    is PlaybackError.GeneralError -> error.message
                                },
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            AppPrimaryButton(
                                text = stringResource(id = R.string.retry),
                                onClick = { vm.retry() },
                                modifier = Modifier.focusRequester(retryButtonFocusRequester),
                            )
                            AppSecondaryButton(
                                text = stringResource(id = R.string.back),
                                onClick = {
                                    vm.stopPlayback(clear = true)
                                    restoreAndUnlock(orientationBeforeStream)
                                    onBackClick()
                                },
                            )
                        }
                    }
                }
            }
        }

        if (showTracksDialog && !isInPipMode) {
            TrackSelectionDialog(
                availableTracks = availableTracks,
                onSelectAudio = { option -> vm.selectAudioTrack(option) },
                onSelectSubtitle = { option -> vm.selectSubtitleTrack(option) },
                onDismiss = {
                    showTracksDialog = false
                    interactionNonce++
                },
            )
        }

        if (showChannelDrawer && !isInPipMode) {
            PlayerChannelsOverlay(
                currentChannel = channel,
                allChannels = allChannels,
                favoriteChannels = favoriteChannels,
                recentChannels = recentChannels,
                epgByChannelId = epgByChannelId,
                onRequestEpg = onRequestEpg,
                onSelectChannel = { next ->
                    persistCurrentProgress()
                    onSelectChannel(next)
                },
                onDismiss = {
                    showChannelDrawer = false
                    runCatching { rootFocusRequester.requestFocus() }
                },
            )
        }
    }
}

@Composable
private fun VerticalEdgeLevelBar(
    label: String,
    level: Float,
    modifier: Modifier = Modifier,
) {
    val percent = (level.coerceIn(0f, 1f) * 100f).roundToInt()
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color.Black.copy(alpha = 0.6f))
                .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label.take(3).uppercase(),
            color = Color.White.copy(alpha = 0.85f),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
        )
        Box(
            modifier =
                Modifier
                    .width(6.dp)
                    .height(110.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.White.copy(alpha = 0.25f)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(level.coerceIn(0f, 1f))
                        .clip(RoundedCornerShape(3.dp))
                        .background(MaterialTheme.colorScheme.primary),
            )
        }
        Text(
            text = "$percent%",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun TrackSelectionDialog(
    availableTracks: AvailableTracks,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onDismiss: () -> Unit,
) {
    val hasAnyTracks = availableTracks.audioTracks.isNotEmpty() || availableTracks.subtitleTracks.isNotEmpty()

    val maxTracksHeight = (LocalConfiguration.current.screenHeightDp * 0.48f).dp.coerceIn(120.dp, 340.dp)

    AppDialog(
        title = stringResource(id = R.string.tracks),
        icon = Icons.AutoMirrored.Filled.List,
        maxWidth = 420.dp,
        onDismissRequest = onDismiss,
        actions = {
            AppSecondaryButton(
                text = stringResource(id = R.string.close),
                onClick = onDismiss,
            )
        },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxTracksHeight)
                    .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!hasAnyTracks) {
                Text(
                    text = stringResource(id = R.string.no_tracks_available),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.8f),
                )
            } else {
                if (availableTracks.audioTracks.isNotEmpty()) {
                    Text(
                        text = stringResource(id = R.string.audio_tracks),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    availableTracks.audioTracks.forEach { option ->
                        TrackOptionRow(
                            label = option.label,
                            selected = option.isSelected,
                            onClick = { onSelectAudio(option) },
                        )
                    }
                }

                if (availableTracks.audioTracks.isNotEmpty() && availableTracks.subtitleTracks.isNotEmpty()) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                }

                if (availableTracks.subtitleTracks.isNotEmpty()) {
                    Text(
                        text = stringResource(id = R.string.subtitle_tracks),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    TrackOptionRow(
                        label = stringResource(id = R.string.subtitles_off),
                        selected = availableTracks.isSubtitlesDisabled,
                        onClick = { onSelectSubtitle(null) },
                    )
                    availableTracks.subtitleTracks.forEach { option ->
                        TrackOptionRow(
                            label = option.label,
                            selected = !availableTracks.isSubtitlesDisabled && option.isSelected,
                            onClick = { onSelectSubtitle(option) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        modifier =
            Modifier
                .fillMaxWidth()
                .tvFocusBorder(shape = RoundedCornerShape(8.dp))
                .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color =
            if (selected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

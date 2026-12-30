package com.pcarmo.iptvplayer.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.pcarmo.iptvplayer.R
import com.pcarmo.iptvplayer.model.Channel
import com.pcarmo.iptvplayer.viewmodel.PlaybackError
import com.pcarmo.iptvplayer.viewmodel.VideoPlayerViewModel
import kotlinx.coroutines.delay

@UnstableApi
@Composable
fun VideoPlayerScreen(
    channel: Channel,
    onBackClick: () -> Unit,
    orientationBeforeStream: Int? = null,
) {
    val context = LocalContext.current
    val activity = context as? Activity

    DisposableEffect(activity) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }

        controller?.let {
            it.hide(WindowInsetsCompat.Type.systemBars())
            it.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    val vm: VideoPlayerViewModel = viewModel()
    val exoPlayer = vm.exoPlayer
    val playbackError by vm.playbackError.collectAsState()

    LaunchedEffect(channel.url) {
        vm.setUrl(channel.url)
    }

    DisposableEffect(Unit) {
        onDispose {
            vm.stopPlayback(clear = true)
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
        vm.stopPlayback(clear = true)
        restoreAndUnlock(orientationBeforeStream)
        onBackClick()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        var stoppedByLifecycle = false
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_STOP -> {
                        stoppedByLifecycle = true
                        vm.stopPlayback()
                    }
                    Lifecycle.Event.ON_START -> {
                        if (stoppedByLifecycle) {
                            stoppedByLifecycle = false
                            vm.resumePlayback()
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

    var controlsVisible by remember { mutableStateOf(true) }
    var rotationLocked by remember { mutableStateOf(false) }

    LaunchedEffect(controlsVisible) {
        if (controlsVisible) {
            delay(3000L)
            controlsVisible = false
        }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black),
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                    controllerShowTimeoutMs = 3000
                    setControllerVisibilityListener(
                        PlayerView.ControllerVisibilityListener { visible ->
                            controlsVisible = (visible == View.VISIBLE)
                        },
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
            update = { view ->
                view.player = exoPlayer
                view.controllerShowTimeoutMs = 3000
                view.setControllerVisibilityListener(
                    PlayerView.ControllerVisibilityListener { visible ->
                        controlsVisible = (visible == View.VISIBLE)
                    },
                )
            },
        )

        if (controlsVisible) {
            Card(
                modifier =
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(16.dp),
                colors =
                    CardDefaults.cardColors(
                        containerColor = Color.Black.copy(alpha = 0.7f),
                    ),
                shape = RoundedCornerShape(8.dp),
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            vm.stopPlayback(clear = true)
                            restoreAndUnlock(orientationBeforeStream)
                            onBackClick()
                        },
                        colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(id = R.string.back),
                        )
                    }

                    IconButton(
                        onClick = {
                            val orientation = context.resources.configuration.orientation
                            val newOrientation =
                                if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
                                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                                }
                            activity?.requestedOrientation = newOrientation
                            if (!rotationLocked) {
                                Handler(Looper.getMainLooper()).postDelayed({
                                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                }, 3000L)
                            }
                            controlsVisible = false
                        },
                        colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.rotate),
                            contentDescription = stringResource(id = R.string.toggle_rotation),
                            modifier = Modifier.size(20.dp),
                        )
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
                        colors = IconButtonDefaults.iconButtonColors(contentColor = Color.White),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.rotation_lock),
                            contentDescription = stringResource(id = R.string.rotation_locked),
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column {
                        Text(
                            text = channel.name,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        if (channel.group.isNotEmpty()) {
                            Text(
                                text = channel.group,
                                color = Color.White.copy(alpha = 0.8f),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        }

        playbackError?.let { error ->
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center,
            ) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.DarkGray.copy(alpha = 0.9f)),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            text = stringResource(id = R.string.stream_unavailable_message),
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text =
                                when (error) {
                                    is PlaybackError.HttpError ->
                                        stringResource(id = R.string.server_returned_http, error.code)
                                    is PlaybackError.GeneralError -> error.message
                                },
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Button(onClick = { vm.retry() }) {
                                Text(stringResource(id = R.string.retry), color = Color.White)
                            }
                            OutlinedButton(onClick = {
                                vm.stopPlayback(clear = true)
                                restoreAndUnlock(orientationBeforeStream)
                                onBackClick()
                            }) {
                                Text(stringResource(id = R.string.back), color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

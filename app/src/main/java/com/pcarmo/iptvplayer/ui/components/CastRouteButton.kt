package com.pcarmo.iptvplayer.ui.components

import android.view.ContextThemeWrapper
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.mediarouter.app.MediaRouteButton
import com.google.android.gms.cast.framework.CastButtonFactory
import com.pcarmo.iptvplayer.cast.CastManager

@Composable
fun CastRouteButton(
    isDarkBackground: Boolean,
    modifier: Modifier = Modifier,
) {
    val castState by CastManager.state.collectAsState()
    if (!castState.isAvailable) return

    val themeRes =
        if (isDarkBackground) {
            androidx.appcompat.R.style.Theme_AppCompat
        } else {
            androidx.appcompat.R.style.Theme_AppCompat_Light
        }

    AndroidView(
        modifier = modifier.size(40.dp),
        factory = { context ->
            val themedContext = ContextThemeWrapper(context, themeRes)
            MediaRouteButton(themedContext).apply {
                runCatching {
                    CastButtonFactory.setUpMediaRouteButton(context.applicationContext, this)
                }
            }
        },
    )
}

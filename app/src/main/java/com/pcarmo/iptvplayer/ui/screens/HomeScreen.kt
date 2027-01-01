package com.pcarmo.iptvplayer.ui.screens

import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pcarmo.iptvplayer.R
import com.pcarmo.iptvplayer.ui.components.AppPrimaryButton
import com.pcarmo.iptvplayer.ui.components.AppSecondaryButton
import com.pcarmo.iptvplayer.ui.components.CastRouteButton
import com.pcarmo.iptvplayer.ui.components.PlaylistExpirationLabel
import com.pcarmo.iptvplayer.ui.components.tvFocusBorder
import com.pcarmo.iptvplayer.viewmodel.ContentTab
import com.pcarmo.iptvplayer.viewmodel.IPTVUiState

private val LiveGradient = listOf(Color(0xFF0B3C49), Color(0xFF0E6B7B), Color(0xFF1AA3B0))
private val MoviesGradient = listOf(Color(0xFF1F1449), Color(0xFF4527A0), Color(0xFF7B4FD6))
private val SeriesGradient = listOf(Color(0xFF4A1238), Color(0xFF9C275B), Color(0xFFD95B59))
private val DisabledGradient = listOf(Color(0xFF2B2F36), Color(0xFF3A3F47))

@Composable
fun HomeScreen(
    uiState: IPTVUiState,
    onSelectContentTab: (ContentTab) -> Unit,
    onRefreshPlaylist: () -> Unit,
    onShowSettings: () -> Unit,
    onShowSavedPlaylists: () -> Unit,
) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Row(
                modifier =
                    Modifier
                        .height(56.dp)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(id = R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.3.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val playlistName = uiState.activePlaylistName
                    if (!playlistName.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                text = playlistName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CastRouteButton(
                        isDarkBackground = MaterialTheme.colorScheme.background.luminance() < 0.5f,
                    )

                    if (uiState.activePlaylistId != null || uiState.error != null) {
                        IconButton(
                            onClick = onRefreshPlaylist,
                            enabled = !uiState.isLoading,
                            modifier = Modifier.size(38.dp).tvFocusBorder(shape = CircleShape),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = stringResource(id = R.string.refresh_playlist),
                                tint =
                                    if (uiState.isLoading) {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                            )
                        }
                    }

                    AppSecondaryButton(
                        text = stringResource(id = R.string.settings),
                        icon = Icons.Default.Settings,
                        onClick = onShowSettings,
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
        ) {
            if (uiState.isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                )
            }

            if (uiState.activePlaylistId == null) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val ctaShape = RoundedCornerShape(14.dp)
                    var ctaFocused by remember { mutableStateOf(false) }

                    Column(
                        modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Brush.linearGradient(colors = LiveGradient))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_live_tv),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(34.dp),
                            )
                        }

                        Text(
                            text = stringResource(id = R.string.no_channels_loaded),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(id = R.string.add_and_load_playlist),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center,
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Surface(
                            modifier =
                                Modifier
                                    .onFocusChanged { ctaFocused = it.isFocused }
                                    .clip(ctaShape)
                                    .clickable(onClick = onShowSavedPlaylists),
                            shape = ctaShape,
                            color = Color.Transparent,
                            border =
                                BorderStroke(
                                    width = if (ctaFocused) 3.dp else 1.dp,
                                    color = if (ctaFocused) Color.White else Color.White.copy(alpha = 0.28f),
                                ),
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .background(Brush.linearGradient(colors = LiveGradient))
                                        .padding(horizontal = 28.dp, vertical = 14.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = stringResource(id = R.string.playlists),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
                return@Column
            }

            val errorMessage = uiState.error
            if (errorMessage != null) {
                Surface(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        AppSecondaryButton(
                            text = stringResource(id = R.string.retry),
                            onClick = onRefreshPlaylist,
                        )
                    }
                }
            }

            val xtreamEnabled = uiState.isXtreamPlaylist
            val items =
                listOf(
                    HomeSectionItem(
                        tab = ContentTab.LIVE,
                        title = stringResource(id = R.string.tab_live),
                        subtitle = stringResource(id = R.string.live_description),
                        iconRes = R.drawable.ic_live_tv,
                        gradientColors = LiveGradient,
                        enabled = true,
                    ),
                    HomeSectionItem(
                        tab = ContentTab.MOVIES,
                        title = stringResource(id = R.string.tab_movies),
                        subtitle =
                            if (xtreamEnabled) {
                                stringResource(id = R.string.movies_description)
                            } else {
                                stringResource(id = R.string.xtream_only)
                            },
                        iconRes = R.drawable.ic_movies,
                        gradientColors = MoviesGradient,
                        enabled = xtreamEnabled,
                    ),
                    HomeSectionItem(
                        tab = ContentTab.SERIES,
                        title = stringResource(id = R.string.tab_series),
                        subtitle =
                            if (xtreamEnabled) {
                                stringResource(id = R.string.series_description)
                            } else {
                                stringResource(id = R.string.xtream_only)
                            },
                        iconRes = R.drawable.ic_series,
                        gradientColors = SeriesGradient,
                        enabled = xtreamEnabled,
                    ),
                )

            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    if (isLandscape) {
                        Row(
                            modifier = Modifier.fillMaxWidth().widthIn(max = 980.dp),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            items.forEach { item ->
                                HomeSectionCard(
                                    item = item,
                                    isLandscape = true,
                                    onClick = { onSelectContentTab(item.tab) },
                                    modifier = Modifier.weight(1f).height(210.dp),
                                )
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth().widthIn(max = 480.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            items.forEach { item ->
                                HomeSectionCard(
                                    item = item,
                                    isLandscape = false,
                                    onClick = { onSelectContentTab(item.tab) },
                                    modifier = Modifier.fillMaxWidth().height(116.dp),
                                )
                            }
                        }
                    }

                    PlaylistExpirationLabel(
                        expiresAt = uiState.activePlaylistExpiresAt,
                    )
                }
            }
        }
    }
}

private data class HomeSectionItem(
    val tab: ContentTab,
    val title: String,
    val subtitle: String,
    @DrawableRes val iconRes: Int,
    val gradientColors: List<Color>,
    val enabled: Boolean,
)

@Composable
private fun HomeSectionCard(
    item: HomeSectionItem,
    isLandscape: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(22.dp)
    var isFocused by remember { mutableStateOf(false) }
    val gradient = if (item.enabled) item.gradientColors else DisabledGradient

    Surface(
        modifier =
            modifier
                .alpha(if (item.enabled) 1f else 0.55f)
                .clip(cardShape)
                .then(
                    if (item.enabled) {
                        Modifier
                            .onFocusChanged { isFocused = it.isFocused }
                            .clickable(onClick = onClick)
                    } else {
                        Modifier
                    },
                ),
        shape = cardShape,
        color = Color.Transparent,
        border =
            BorderStroke(
                width = if (isFocused) 3.dp else 1.dp,
                color = if (isFocused) Color.White else Color.White.copy(alpha = 0.2f),
            ),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(colors = gradient)),
        ) {
            // Subtle oversized watermark icon in bottom-right corner for depth
            Icon(
                painter = painterResource(id = item.iconRes),
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.09f),
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(if (isLandscape) 128.dp else 96.dp)
                        .offset(x = 18.dp, y = 18.dp),
            )

            if (isLandscape) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(22.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.Start,
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.18f))
                                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(id = item.iconRes),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(30.dp),
                        )
                    }

                    Column {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.18f))
                                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(id = item.iconRes),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (item.enabled) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
        }
    }
}

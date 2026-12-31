package com.pcarmo.iptvplayer.ui.screens

import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pcarmo.iptvplayer.R
import com.pcarmo.iptvplayer.ui.components.tvFocusBorder
import com.pcarmo.iptvplayer.viewmodel.ContentTab
import com.pcarmo.iptvplayer.viewmodel.IPTVUiState

@Composable
fun HomeScreen(
    uiState: IPTVUiState,
    onSelectContentTab: (ContentTab) -> Unit,
    onRefreshPlaylist: () -> Unit,
    onShowSettings: () -> Unit,
    onShowSavedPlaylists: () -> Unit,
) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val topBarHeight = if (isLandscape) 74.dp else 56.dp

    Scaffold(
        topBar = {
            Box(
                modifier =
                    Modifier
                        .height(topBarHeight)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = stringResource(id = R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val playlistName = uiState.activePlaylistName
                        if (!playlistName.isNullOrBlank()) {
                            Text(
                                text = playlistName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                    ) {
                        if (uiState.activePlaylistId != null || uiState.error != null) {
                            IconButton(
                                onClick = onRefreshPlaylist,
                                enabled = !uiState.isLoading,
                                modifier = Modifier.tvFocusBorder(shape = CircleShape),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = stringResource(id = R.string.refresh_playlist),
                                    tint =
                                        if (uiState.isLoading) {
                                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                )
                            }
                        }

                        TextButton(
                            onClick = onShowSettings,
                            modifier =
                                Modifier
                                    .height(36.dp)
                                    .padding(end = 4.dp)
                                    .tvFocusBorder(shape = RoundedCornerShape(8.dp)),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(id = R.string.settings),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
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
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(id = R.string.no_channels_loaded),
                            style = MaterialTheme.typography.headlineSmall,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(id = R.string.add_and_load_playlist),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            textAlign = TextAlign.Center,
                        )
                        Button(
                            onClick = onShowSavedPlaylists,
                            modifier =
                                Modifier
                                    .padding(top = 8.dp)
                                    .tvFocusBorder(shape = RoundedCornerShape(24.dp)),
                        ) {
                            Text(text = stringResource(id = R.string.playlists))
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
                        TextButton(
                            onClick = onRefreshPlaylist,
                            modifier = Modifier.tvFocusBorder(shape = RoundedCornerShape(8.dp)),
                        ) {
                            Text(
                                text = stringResource(id = R.string.retry),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                fontWeight = FontWeight.Bold,
                            )
                        }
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
                        enabled = xtreamEnabled,
                    ),
                )

            Box(
                modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (isLandscape) {
                    Row(
                        modifier = Modifier.fillMaxWidth().widthIn(max = 960.dp),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        items.forEach { item ->
                            HomeSectionCard(
                                item = item,
                                isLandscape = true,
                                onClick = { onSelectContentTab(item.tab) },
                                modifier = Modifier.weight(1f).height(200.dp),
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
                                modifier = Modifier.fillMaxWidth().height(112.dp),
                            )
                        }
                    }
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
    val enabled: Boolean,
)

@Composable
private fun HomeSectionCard(
    item: HomeSectionItem,
    isLandscape: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(20.dp)
    val containerColor =
        if (item.enabled) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        }
    val contentColor =
        if (item.enabled) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        }

    Card(
        modifier =
            modifier
                .alpha(if (item.enabled) 1f else 0.55f)
                .then(
                    if (item.enabled) {
                        Modifier
                            .tvFocusBorder(shape = cardShape, borderWidth = 3.dp)
                            .clickable(onClick = onClick)
                    } else {
                        Modifier
                    },
                ),
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (item.enabled) 4.dp else 0.dp),
    ) {
        if (isLandscape) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = if (item.enabled) 0.16f else 0.08f),
                    modifier = Modifier.size(64.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(id = item.iconRes),
                            contentDescription = null,
                            tint = if (item.enabled) MaterialTheme.colorScheme.primary else contentColor,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = if (item.enabled) 0.16f else 0.08f),
                    modifier = Modifier.size(56.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(id = item.iconRes),
                            contentDescription = null,
                            tint = if (item.enabled) MaterialTheme.colorScheme.primary else contentColor,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = contentColor.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

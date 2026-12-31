package com.pcarmo.iptvplayer.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.pcarmo.iptvplayer.R
import com.pcarmo.iptvplayer.model.Channel
import com.pcarmo.iptvplayer.model.ChannelEpg

private const val OVERLAY_ALL = "__OVERLAY_ALL__"
private const val OVERLAY_FAVORITES = "__OVERLAY_FAVORITES__"
private const val OVERLAY_RECENT = "__OVERLAY_RECENT__"

private data class OverlayCategoryEntry(
    val key: String,
    val label: String,
    val count: Int,
)

@Composable
fun PlayerChannelsOverlay(
    currentChannel: Channel,
    allChannels: List<Channel>,
    favoriteChannels: List<Channel>,
    recentChannels: List<Channel>,
    epgByChannelId: Map<String, ChannelEpg> = emptyMap(),
    onRequestEpg: (Channel) -> Unit = {},
    onSelectChannel: (Channel) -> Unit,
    onDismiss: () -> Unit,
) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val allLabel = stringResource(id = R.string.all_channels)
    val favoritesLabel = stringResource(id = R.string.favorites)
    val recentLabel = stringResource(id = R.string.recent)

    val channelsByGroup = remember(allChannels) { allChannels.groupBy { it.group } }
    val categories =
        remember(allChannels, favoriteChannels, recentChannels, allLabel, favoritesLabel, recentLabel) {
            buildList {
                add(OverlayCategoryEntry(OVERLAY_ALL, allLabel, allChannels.size))
                add(OverlayCategoryEntry(OVERLAY_FAVORITES, favoritesLabel, favoriteChannels.size))
                add(OverlayCategoryEntry(OVERLAY_RECENT, recentLabel, recentChannels.size))
                val seen = mutableSetOf<String>()
                allChannels.forEach { ch ->
                    if (ch.group.isNotBlank() && seen.add(ch.group)) {
                        add(OverlayCategoryEntry(ch.group, ch.group, channelsByGroup[ch.group]?.size ?: 0))
                    }
                }
            }
        }

    var selectedCategoryKey by remember(currentChannel.group) {
        mutableStateOf(
            if (currentChannel.group.isNotBlank() && currentChannel.group in channelsByGroup) {
                currentChannel.group
            } else {
                OVERLAY_ALL
            },
        )
    }

    val displayedChannels =
        remember(selectedCategoryKey, allChannels, favoriteChannels, recentChannels, channelsByGroup) {
            when (selectedCategoryKey) {
                OVERLAY_ALL -> allChannels
                OVERLAY_FAVORITES -> favoriteChannels
                OVERLAY_RECENT -> recentChannels
                else -> channelsByGroup[selectedCategoryKey].orEmpty()
            }
        }

    val backFocusRequester = remember { FocusRequester() }
    val channelListState = rememberLazyListState()

    LaunchedEffect(Unit) {
        runCatching { backFocusRequester.requestFocus() }
    }

    LaunchedEffect(selectedCategoryKey, displayedChannels) {
        val currentIdx =
            displayedChannels.indexOfFirst {
                (currentChannel.dbId > 0L && it.dbId == currentChannel.dbId) || it.url == currentChannel.url
            }
        if (currentIdx >= 0) {
            channelListState.scrollToItem(currentIdx)
        } else {
            channelListState.scrollToItem(0)
        }
    }

    val activeHighlight = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
    val panelBackground = Color.Black.copy(alpha = 0.78f)
    val channelPaneBackground = Color.Black.copy(alpha = 0.65f)

    Box(modifier = Modifier.fillMaxSize()) {
        // Clicking the exposed video area on the right dismisses the overlay
        if (isLandscape) {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .clickable(onClick = onDismiss),
            )
        }

        Column(
            modifier =
                Modifier
                    .then(
                        if (isLandscape) {
                            Modifier.fillMaxWidth(0.66f).fillMaxHeight()
                        } else {
                            Modifier.fillMaxSize()
                        },
                    ).background(panelBackground),
        ) {
            // Header
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier =
                        Modifier
                            .size(40.dp)
                            .focusRequester(backFocusRequester)
                            .tvFocusBorder(shape = CircleShape, focusedColor = Color.White),
                    colors =
                        IconButtonDefaults.iconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                            contentColor = Color.White,
                        ),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(id = R.string.back),
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = stringResource(id = R.string.channels_list),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

            if (isLandscape) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Left column: Categories + counts
                    LazyColumn(
                        modifier = Modifier.weight(0.45f).fillMaxHeight(),
                    ) {
                        items(categories, key = { "ov_cat_${it.key}" }) { entry ->
                            val isSelected = entry.key == selectedCategoryKey
                            Row(
                                modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .background(if (isSelected) activeHighlight else Color.Transparent)
                                        .tvFocusBorder(
                                            shape = RoundedCornerShape(4.dp),
                                            borderWidth = 2.dp,
                                            focusedColor = Color.White,
                                            onFocused = { selectedCategoryKey = entry.key },
                                        ).clickable { selectedCategoryKey = entry.key }
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = entry.label,
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = entry.count.toString(),
                                    color = Color.White.copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                        }
                    }

                    VerticalDivider(color = Color.White.copy(alpha = 0.16f))

                    // Middle column: Channels in selected category
                    LazyColumn(
                        state = channelListState,
                        modifier =
                            Modifier
                                .weight(0.55f)
                                .fillMaxHeight()
                                .background(channelPaneBackground),
                    ) {
                        itemsIndexed(
                            items = displayedChannels,
                            key = { index, ch -> "ov_ch_${index}_${ch.url}" },
                        ) { _, ch ->
                            val isCurrent =
                                (currentChannel.dbId > 0L && ch.dbId == currentChannel.dbId) ||
                                    ch.url == currentChannel.url
                            LaunchedEffect(ch.id) {
                                onRequestEpg(ch)
                            }
                            OverlayChannelRow(
                                channel = ch,
                                epg = epgByChannelId[ch.id.lowercase()],
                                isCurrent = isCurrent,
                                activeHighlight = activeHighlight,
                                onClick = {
                                    onSelectChannel(ch)
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
            } else {
                // Portrait: horizontal category strip + vertical channels list
                LazyRow(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(categories, key = { "ov_p_cat_${it.key}" }) { entry ->
                        val isSelected = entry.key == selectedCategoryKey
                        Surface(
                            modifier =
                                Modifier
                                    .tvFocusBorder(
                                        shape = RoundedCornerShape(16.dp),
                                        borderWidth = 2.dp,
                                        focusedColor = Color.White,
                                    ).clickable { selectedCategoryKey = entry.key },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) activeHighlight else Color.White.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = "${entry.label} (${entry.count})",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

                LazyColumn(
                    state = channelListState,
                    modifier = Modifier.fillMaxSize().background(channelPaneBackground),
                ) {
                    itemsIndexed(
                        items = displayedChannels,
                        key = { index, ch -> "ov_p_ch_${index}_${ch.url}" },
                    ) { _, ch ->
                        val isCurrent =
                            (currentChannel.dbId > 0L && ch.dbId == currentChannel.dbId) ||
                                ch.url == currentChannel.url
                        LaunchedEffect(ch.id) {
                            onRequestEpg(ch)
                        }
                        OverlayChannelRow(
                            channel = ch,
                            epg = epgByChannelId[ch.id.lowercase()],
                            isCurrent = isCurrent,
                            activeHighlight = activeHighlight,
                            onClick = {
                                onSelectChannel(ch)
                                onDismiss()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayChannelRow(
    channel: Channel,
    epg: ChannelEpg?,
    isCurrent: Boolean,
    activeHighlight: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(if (isCurrent) activeHighlight else Color.Transparent)
                .tvFocusBorder(
                    shape = RoundedCornerShape(4.dp),
                    borderWidth = 2.dp,
                    focusedColor = Color.White,
                ).clickable(onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (channel.logo.isNotEmpty()) {
            AsyncImage(
                model =
                    ImageRequest
                        .Builder(LocalContext.current)
                        .data(channel.logo)
                        .size(72, 48)
                        .crossfade(false)
                        .build(),
                contentDescription = null,
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(6.dp)),
                contentScale = ContentScale.Fit,
            )
        } else {
            Box(
                modifier =
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = channel.name.take(2).uppercase(),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = channel.name,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val nowProgram = epg?.nowPlaying
            if (nowProgram != null) {
                val progress = nowProgram.progressAt(System.currentTimeMillis())
                Text(
                    text = nowProgram.title,
                    color = Color.White.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearProgressIndicator(
                    progress = { progress },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 3.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp)),
                    color = Color(0xFFFFB300),
                    trackColor = Color.White.copy(alpha = 0.25f),
                )
            } else if (channel.group.isNotEmpty()) {
                Text(
                    text = channel.group,
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
}

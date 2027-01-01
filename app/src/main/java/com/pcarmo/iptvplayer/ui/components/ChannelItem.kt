package com.pcarmo.iptvplayer.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.pcarmo.iptvplayer.R
import com.pcarmo.iptvplayer.model.Channel
import com.pcarmo.iptvplayer.model.ChannelEpg

private val FavoriteStarColor = Color(0xFFFFC107)
private val EpgProgressColor = Color(0xFFFFB300)
private val GridLabelBgColor = Color(0xB8000000)
private val GridCardShape = RoundedCornerShape(10.dp)
private val GridLabelBottomShape = RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp)
private val RowLogoShape = RoundedCornerShape(6.dp)
private val RowFocusShape = RoundedCornerShape(6.dp)

@Composable
fun ChannelItem(
    channel: Channel,
    onChannelClick: (Channel) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    epg: ChannelEpg? = null,
    onToggleFavorite: ((Channel) -> Unit)? = null,
) {
    val outerPaddingH = if (compact) 6.dp else 14.dp
    val outerPaddingV = if (compact) 3.dp else 3.dp
    val innerPadding = if (compact) 8.dp else 14.dp
    val imageSize = if (compact) 34.dp else 44.dp
    val cardShape = RoundedCornerShape(if (compact) 10.dp else 12.dp)

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = outerPaddingH, vertical = outerPaddingV),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Card(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .tvFocusBorder(shape = cardShape)
                    .clip(cardShape)
                    .clickable { onChannelClick(channel) },
            shape = cardShape,
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .padding(innerPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (channel.logo.isNotEmpty()) {
                    AsyncImage(
                        model =
                            ImageRequest
                                .Builder(LocalContext.current)
                                .data(channel.logo)
                                .size(96, 54)
                                .crossfade(false)
                                .build(),
                        contentDescription = "Channel logo",
                        modifier =
                            Modifier
                                .size(imageSize)
                                .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Fit,
                    )
                } else {
                    Surface(
                        modifier =
                            Modifier
                                .size(imageSize)
                                .clip(RoundedCornerShape(8.dp)),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = channel.name.take(2).uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(if (compact) 10.dp else 16.dp))

                Column(
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = channel.name,
                        style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    val nowProgram = epg?.nowPlaying
                    if (nowProgram != null) {
                        val progress = nowProgram.progressAt(System.currentTimeMillis())
                        Text(
                            text = nowProgram.title,
                            style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier =
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 2.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp)),
                        )
                    } else if (channel.group.isNotEmpty()) {
                        Text(
                            text = channel.group,
                            style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (nowProgram == null && (channel.country.isNotEmpty() || channel.language.isNotEmpty())) {
                        Text(
                            text =
                                listOfNotNull(
                                    channel.country.takeIf { it.isNotEmpty() },
                                    channel.language.takeIf { it.isNotEmpty() },
                                ).joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (onToggleFavorite != null) {
            Spacer(modifier = Modifier.width(if (compact) 4.dp else 6.dp))
            IconButton(
                onClick = { onToggleFavorite(channel) },
                modifier =
                    Modifier
                        .then(if (compact) Modifier.size(36.dp) else Modifier)
                        .tvFocusBorder(shape = CircleShape),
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
                    tint =
                        if (channel.isFavorite) {
                            FavoriteStarColor
                        } else {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                        },
                )
            }
        }
    }
}

@Composable
fun ChannelListRow(
    channel: Channel,
    onChannelClick: (Channel) -> Unit,
    modifier: Modifier = Modifier,
    epg: ChannelEpg? = null,
    onToggleFavorite: ((Channel) -> Unit)? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier =
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .tvFocusBorder(shape = RoundedCornerShape(6.dp), borderWidth = 2.dp)
                        .clickable { onChannelClick(channel) }
                        .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (channel.logo.isNotEmpty()) {
                    val context = LocalContext.current
                    val imageRequest =
                        remember(channel.logo) {
                            ImageRequest
                                .Builder(context)
                                .data(channel.logo)
                                .size(84, 54)
                                .crossfade(false)
                                .build()
                        }
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = null,
                        modifier = Modifier.size(38.dp).clip(RowLogoShape),
                        contentScale = ContentScale.Fit,
                    )
                } else {
                    Box(
                        modifier =
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = channel.name.take(2).uppercase(),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    val nowProgram = epg?.nowPlaying
                    if (nowProgram != null) {
                        val progress = nowProgram.progressAt(System.currentTimeMillis())
                        Text(
                            text = nowProgram.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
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
                            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
                        )
                    } else if (channel.group.isNotEmpty()) {
                        Text(
                            text = channel.group,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (onToggleFavorite != null) {
                IconButton(
                    onClick = { onToggleFavorite(channel) },
                    modifier = Modifier.size(34.dp).tvFocusBorder(shape = CircleShape),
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
                        modifier = Modifier.size(18.dp),
                        tint =
                            if (channel.isFavorite) {
                                FavoriteStarColor
                            } else {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f)
                            },
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChannelGridCard(
    channel: Channel,
    onChannelClick: (Channel) -> Unit,
    modifier: Modifier = Modifier,
    epg: ChannelEpg? = null,
    onToggleFavorite: ((Channel) -> Unit)? = null,
) {
    val nowProgram = epg?.nowPlaying
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val dpadState = remember { booleanArrayOf(false, false) }

    Box(
        modifier =
            modifier
                .tvFocusBorder(shape = GridCardShape)
                .background(containerColor, GridCardShape)
                .onPreviewKeyEvent { keyEvent ->
                    val native = keyEvent.nativeKeyEvent
                    val isCenterKey =
                        native.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                            native.keyCode == KeyEvent.KEYCODE_ENTER ||
                            native.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
                    if (!isCenterKey || onToggleFavorite == null) {
                        false
                    } else {
                        when (keyEvent.type) {
                            KeyEventType.KeyDown -> {
                                if (native.repeatCount == 0) {
                                    dpadState[0] = true
                                    dpadState[1] = false
                                } else if (dpadState[0] && !dpadState[1]) {
                                    dpadState[1] = true
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleFavorite(channel)
                                }
                                true
                            }
                            KeyEventType.KeyUp -> {
                                if (!dpadState[0]) {
                                    false
                                } else {
                                    val wasLongPress = dpadState[1]
                                    dpadState[0] = false
                                    dpadState[1] = false
                                    if (!wasLongPress) {
                                        onChannelClick(channel)
                                    }
                                    true
                                }
                            }
                            else -> false
                        }
                    }
                }.combinedClickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { onChannelClick(channel) },
                    onLongClick =
                        if (onToggleFavorite != null) {
                            {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleFavorite(channel)
                            }
                        } else {
                            null
                        },
                ),
    ) {
        if (channel.logo.isNotEmpty()) {
            val imageRequest =
                remember(channel.logo) {
                    ImageRequest
                        .Builder(context)
                        .data(channel.logo)
                        .memoryCacheKey(channel.logo)
                        .size(144, 96)
                        .precision(Precision.INEXACT)
                        .crossfade(false)
                        .build()
                }
            AsyncImage(
                model = imageRequest,
                contentDescription = null,
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 24.dp),
                contentScale = ContentScale.Fit,
            )
        } else {
            Box(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(bottom = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = channel.name.take(3).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (channel.isFavorite) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = null,
                modifier =
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(16.dp),
                tint = FavoriteStarColor,
            )
        }

        Box(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(GridLabelBgColor, GridLabelBottomShape)
                    .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = if (nowProgram != null) 5.dp else 4.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Text(
                text = channel.name,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (nowProgram != null) {
            LinearProgressIndicator(
                progress = { nowProgram.progressAt(System.currentTimeMillis()) },
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(2.5.dp),
                color = EpgProgressColor,
                trackColor = Color.White.copy(alpha = 0.25f),
            )
        }
    }
}

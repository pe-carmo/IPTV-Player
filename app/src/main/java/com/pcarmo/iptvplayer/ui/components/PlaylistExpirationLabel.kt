package com.pcarmo.iptvplayer.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.pcarmo.iptvplayer.R
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit

private val ExpiringSoonColor = Color(0xFFF59E0B)

@Composable
fun PlaylistExpirationLabel(
    expiresAt: Long?,
    modifier: Modifier = Modifier,
) {
    if (expiresAt == null) return

    if (expiresAt <= 0L) {
        Text(
            text = stringResource(id = R.string.expires_unlimited),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = modifier,
        )
        return
    }

    val formattedDate =
        remember(expiresAt) {
            DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(expiresAt))
        }
    val now = System.currentTimeMillis()
    val diffMs = expiresAt - now

    val text: String
    val color: Color
    val fontWeight: FontWeight
    when {
        diffMs < 0L -> {
            text = stringResource(id = R.string.expired_on, formattedDate)
            color = MaterialTheme.colorScheme.error
            fontWeight = FontWeight.SemiBold
        }
        else -> {
            val daysLeft = TimeUnit.MILLISECONDS.toDays(diffMs)
            when {
                daysLeft == 0L -> {
                    text = stringResource(id = R.string.expires_today, formattedDate)
                    color = ExpiringSoonColor
                    fontWeight = FontWeight.SemiBold
                }
                daysLeft == 1L -> {
                    text = stringResource(id = R.string.expires_tomorrow, formattedDate)
                    color = ExpiringSoonColor
                    fontWeight = FontWeight.SemiBold
                }
                daysLeft <= 7L -> {
                    text = stringResource(id = R.string.expires_on_with_days, formattedDate, daysLeft)
                    color = ExpiringSoonColor
                    fontWeight = FontWeight.SemiBold
                }
                else -> {
                    text = stringResource(id = R.string.expires_on_with_days, formattedDate, daysLeft)
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    fontWeight = FontWeight.Normal
                }
            }
        }
    }

    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = fontWeight,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

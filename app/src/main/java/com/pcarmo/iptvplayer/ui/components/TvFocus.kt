package com.pcarmo.iptvplayer.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

fun Modifier.tvFocusBorder(
    shape: Shape = RoundedCornerShape(10.dp),
    borderWidth: Dp = 3.dp,
    focusedColor: Color? = null,
    onFocused: (() -> Unit)? = null,
): Modifier =
    composed {
        var isFocused by remember { mutableStateOf(false) }
        val borderColor = focusedColor ?: MaterialTheme.colorScheme.primary

        this
            .onFocusChanged { state ->
                val nowFocused = state.isFocused
                if (nowFocused && !isFocused) {
                    onFocused?.invoke()
                }
                isFocused = nowFocused
            }.then(
                if (isFocused) {
                    Modifier.border(borderWidth, borderColor, shape)
                } else {
                    Modifier
                },
            )
    }

package com.pcarmo.iptvplayer.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun Modifier.tvFocusBorder(
    shape: Shape = RoundedCornerShape(10.dp),
    borderWidth: Dp = 3.dp,
    focusedColor: Color? = null,
    onFocused: (() -> Unit)? = null,
): Modifier {
    val resolvedColor = focusedColor ?: MaterialTheme.colorScheme.primary
    return this then
        TvFocusBorderElement(
            shape = shape,
            borderWidth = borderWidth,
            color = resolvedColor,
            onFocused = onFocused,
        )
}

private data class TvFocusBorderElement(
    val shape: Shape,
    val borderWidth: Dp,
    val color: Color,
    val onFocused: (() -> Unit)?,
) : ModifierNodeElement<TvFocusBorderNode>() {
    override fun create(): TvFocusBorderNode =
        TvFocusBorderNode(
            shape = shape,
            borderWidth = borderWidth,
            color = color,
            onFocused = onFocused,
        )

    override fun update(node: TvFocusBorderNode) {
        node.shape = shape
        node.borderWidth = borderWidth
        node.color = color
        node.onFocused = onFocused
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "tvFocusBorder"
        properties["borderWidth"] = borderWidth
        properties["color"] = color
    }
}

private class TvFocusBorderNode(
    var shape: Shape,
    var borderWidth: Dp,
    var color: Color,
    var onFocused: (() -> Unit)?,
) : Modifier.Node(),
    FocusEventModifierNode,
    DrawModifierNode {
    private var isFocused: Boolean = false

    override fun onFocusEvent(focusState: FocusState) {
        val nowFocused = focusState.isFocused
        if (nowFocused != isFocused) {
            isFocused = nowFocused
            if (nowFocused) {
                onFocused?.invoke()
            }
            invalidateDraw()
        }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (isFocused) {
            val strokePx = borderWidth.toPx()
            val outline = shape.createOutline(size, layoutDirection, this)
            drawOutline(
                outline = outline,
                color = color,
                style = Stroke(width = strokePx),
            )
        }
    }
}

package com.streamhub.pocket

import androidx.compose.foundation.drawWithContent
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp

/** Draws a consistent controller-focus ring around interactive Compose controls. */
fun Modifier.focusOutline(): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val outlineColor = MaterialTheme.colorScheme.primary
    onFocusChanged { focused = it.isFocused }
        .drawWithContent {
            drawContent()
            if (focused) {
                drawRoundRect(
                    color = outlineColor,
                    cornerRadius = CornerRadius(8.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }
}

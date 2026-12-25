package com.galeria.app.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * One line, as iPhone keeps a tile's title: the text gets a little smaller (down to [minSize]) when
 * it does not fit, before it is cut with "…". Android's Hebrew font is ~15% wider than iPhone's,
 * so "נשמרו לאחרונה" would otherwise break onto two lines where iPhone has one.
 */
@Composable
fun OneLineText(text: String, style: TextStyle, color: Color, modifier: Modifier = Modifier, minSize: TextUnit = 12.5.sp) {
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer()
        val maxW = constraints.maxWidth
        val fitted = remember(text, style, maxW) {
            var s = style
            var size = style.fontSize.value
            while (size > minSize.value && measurer.measure(text, s, maxLines = 1, softWrap = false).size.width > maxW) {
                size -= .5f; s = style.copy(fontSize = size.sp)
            }
            s
        }
        Text(text, style = fitted, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

@Composable
fun JustHappenedLogo(
    modifier: Modifier = Modifier,
    primaryColor: Color = MaterialTheme.colorScheme.primary,
    pulseColor: Color = MaterialTheme.colorScheme.secondary,
    accentColor: Color = MaterialTheme.colorScheme.tertiary
) {
    Canvas(modifier = modifier.size(120.dp)) {
        val width = size.width
        val height = size.height

        // 1. Draw Phone outline (rounded rectangle)
        val phoneWidth = width * 0.55f
        val phoneHeight = height * 0.85f
        val phoneX = (width - phoneWidth) / 2
        val phoneY = (height - phoneHeight) / 2
        val cornerRadius = 16.dp.toPx()

        drawRoundRect(
            color = primaryColor,
            topLeft = Offset(phoneX, phoneY),
            size = Size(phoneWidth, phoneHeight),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            style = Stroke(width = 4.dp.toPx())
        )

        // Draw speaker bar placeholder
        drawLine(
            color = primaryColor,
            start = Offset(width * 0.45f, phoneY + 12.dp.toPx()),
            end = Offset(width * 0.55f, phoneY + 12.dp.toPx()),
            strokeWidth = 3.dp.toPx()
        )

        // 2. Draw Timeline pulse inside the phone screen
        val pulsePath = Path().apply {
            val pulseY = height * 0.5f
            val startX = phoneX + 8.dp.toPx()
            val endX = phoneX + phoneWidth - 8.dp.toPx()
            val midX = width * 0.5f

            moveTo(startX, pulseY)
            lineTo(midX - 25.dp.toPx(), pulseY)
            lineTo(midX - 15.dp.toPx(), pulseY - 20.dp.toPx())
            lineTo(midX - 5.dp.toPx(), pulseY + 25.dp.toPx())
            lineTo(midX + 5.dp.toPx(), pulseY - 30.dp.toPx())
            lineTo(midX + 15.dp.toPx(), pulseY + 15.dp.toPx())
            lineTo(midX + 20.dp.toPx(), pulseY)
            lineTo(endX, pulseY)
        }

        drawPath(
            path = pulsePath,
            color = pulseColor,
            style = Stroke(width = 3.dp.toPx())
        )

        // 3. Draw Magnifying glass overlapping the bottom-right corner
        val glassRadius = 14.dp.toPx()
        val glassCenterX = phoneX + phoneWidth - 4.dp.toPx()
        val glassCenterY = phoneY + phoneHeight - 4.dp.toPx()

        // Draw magnifying glass handle
        drawLine(
            color = accentColor,
            start = Offset(glassCenterX + glassRadius * 0.7f, glassCenterY + glassRadius * 0.7f),
            end = Offset(glassCenterX + glassRadius * 1.8f, glassCenterY + glassRadius * 1.8f),
            strokeWidth = 4.dp.toPx()
        )

        // Draw magnifying glass circle lens
        drawCircle(
            color = accentColor,
            center = Offset(glassCenterX, glassCenterY),
            radius = glassRadius,
            style = Stroke(width = 4.dp.toPx())
        )
    }
}

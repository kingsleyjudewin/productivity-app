package com.dayzero.app.ui.nav

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** Hand-drawn 24-unit line icons so the bar carries no extra icon dependency and stays strictly monochrome. */
@Composable
fun NavIcon(route: String, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(24.dp)) {
        val u = size.width / 24f
        val st = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (route) {
            "home" -> drawPath(Path().apply {
                moveTo(4 * u, 11 * u); lineTo(12 * u, 4 * u); lineTo(20 * u, 11 * u)
                moveTo(6 * u, 10 * u); lineTo(6 * u, 19.5f * u); lineTo(18 * u, 19.5f * u); lineTo(18 * u, 10 * u)
            }, color, style = st)
            "tasks" -> {
                drawCircle(color, 8.5f * u, Offset(12 * u, 12 * u), style = st)
                drawPath(Path().apply { moveTo(8.2f * u, 12.4f * u); lineTo(10.9f * u, 15f * u); lineTo(15.8f * u, 9.4f * u) }, color, style = st)
            }
            "screen" -> {
                drawRoundRect(color, Offset(7 * u, 3.5f * u), Size(10 * u, 17 * u), androidx.compose.ui.geometry.CornerRadius(2.6f * u), style = st)
                drawLine(color, Offset(10.5f * u, 17.5f * u), Offset(13.5f * u, 17.5f * u), 1.8f * u, StrokeCap.Round)
            }
            else -> { // money: coin with a bar
                drawCircle(color, 8.5f * u, Offset(12 * u, 12 * u), style = st)
                drawLine(color, Offset(9 * u, 9.5f * u), Offset(15 * u, 9.5f * u), 1.8f * u, StrokeCap.Round)
                drawLine(color, Offset(9 * u, 13f * u), Offset(15 * u, 13f * u), 1.8f * u, StrokeCap.Round)
                drawLine(color, Offset(11 * u, 13f * u), Offset(14.5f * u, 16.5f * u), 1.8f * u, StrokeCap.Round)
            }
        }
    }
}

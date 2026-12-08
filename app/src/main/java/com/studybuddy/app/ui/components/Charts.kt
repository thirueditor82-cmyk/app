package com.studybuddy.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.studybuddy.app.ui.theme.SbTheme

/** Large circular progress ring (lock screen countdown, Pomodoro). progress: 0..1 remaining. */
@Composable
fun RingProgress(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
    stroke: Dp = 12.dp,
    color: Color = SbTheme.colors.accent,
    track: Color = SbTheme.colors.mintBorder,
    content: @Composable () -> Unit,
) {
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val inset = w / 2
            val arcSize = Size(this.size.width - w, this.size.height - w)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(w))
            drawArc(
                color, -90f, 360f * progress.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize,
                style = Stroke(w, cap = StrokeCap.Round),
            )
        }
        content()
    }
}

/** One day in the weekly chart. Values in minutes. */
data class BarDay(val label: String, val study: Int, val screen: Int)

/** Grouped rounded bars: study time (sage) and screen time (soft warm grey). */
@Composable
fun WeeklyBarChart(days: List<BarDay>, modifier: Modifier = Modifier, chartHeight: Dp = 180.dp) {
    val c = SbTheme.colors
    val max = (days.maxOfOrNull { maxOf(it.study, it.screen) } ?: 0).coerceAtLeast(30)
    val anim = remember { Animatable(0f) }
    LaunchedEffect(days) { anim.snapTo(0f); anim.animateTo(1f, tween(600)) }
    val summary = days.joinToString { "${it.label}: study ${it.study} min, screen ${it.screen} min" }
    Column(modifier.semantics { contentDescription = summary }) {
        Canvas(Modifier.fillMaxWidth().height(chartHeight)) {
            val slot = size.width / days.size.coerceAtLeast(1)
            val barW = (slot * 0.26f).coerceAtMost(14.dp.toPx())
            val gap = 4.dp.toPx()
            val radius = CornerRadius(barW / 2, barW / 2)
            // faint baseline
            drawLine(c.divider, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
            days.forEachIndexed { i, d ->
                val cx = slot * i + slot / 2
                val hStudy = size.height * d.study / max * anim.value
                val hScreen = size.height * d.screen / max * anim.value
                if (hStudy > 0) drawRoundRect(
                    c.accent, Offset(cx - gap / 2 - barW, size.height - hStudy), Size(barW, hStudy), radius,
                )
                if (hScreen > 0) drawRoundRect(
                    c.chartScreen, Offset(cx + gap / 2, size.height - hScreen), Size(barW, hScreen), radius,
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            days.forEach {
                Text(
                    it.label, style = MaterialTheme.typography.bodySmall, color = c.textMuted,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Thin horizontal usage bar (today's usage vs limit). */
@Composable
fun UsageBar(fraction: Float, modifier: Modifier = Modifier, over: Boolean = false) {
    val c = SbTheme.colors
    Canvas(modifier.fillMaxWidth().height(6.dp)) {
        val r = CornerRadius(size.height / 2, size.height / 2)
        drawRoundRect(c.divider, cornerRadius = r)
        drawRoundRect(
            if (over) c.error else c.accent,
            size = Size(size.width * fraction.coerceIn(0f, 1f), size.height), cornerRadius = r,
        )
    }
}

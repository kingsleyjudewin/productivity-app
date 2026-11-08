package com.dayzero.app.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack

/** Small tracked uppercase caption used above every value. */
@Composable
fun DzLabel(text: String, modifier: Modifier = Modifier, color: Color = Dz.Muted) {
    Text(text.uppercase(), modifier, style = MaterialTheme.typography.labelSmall, color = color)
}

/** Label + large value (+ optional sub line). No container: whitespace does the grouping. */
@Composable
fun DzMetric(
    label: String, value: String, modifier: Modifier = Modifier, sub: String? = null,
    valueSize: Int = 30, subColor: Color = Dz.Muted,
) {
    Column(modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DzLabel(label)
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontSize = valueSize.sp, lineHeight = (valueSize + 4).sp), maxLines = 1)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = subColor)
    }
}

/** Legacy tile name; now a plain metric with no grey box. */
@Composable
fun DzStat(label: String, value: String, modifier: Modifier = Modifier, sub: String? = null) =
    DzMetric(label, value, modifier, sub, valueSize = 26)

@Composable
fun DzDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Dz.Hairline))
}

/** Large page title used on the four tabs. */
@Composable
fun DzScreenTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = DzSpace.l), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() })
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Dz.Muted)
        }
        trailing()
    }
}

/** Header for pushed pages: back arrow + title. */
@Composable
fun DzBackHeader(title: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(top = DzSpace.s), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, modifier = Modifier.padding(end = DzSpace.xs)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Dz.Black)
        }
        Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
    }
}

/** Section caption with consistent spacing above/below. */
@Composable
fun DzSection(text: String, modifier: Modifier = Modifier) {
    DzLabel(text, modifier.padding(top = DzSpace.xl, bottom = DzSpace.s).semantics { heading() })
}

/** Reserve space under scrolling content so nothing hides behind the floating navigation bar. */
@Composable
fun DzNavClearance() {
    val bottom = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()
    Spacer(Modifier.height(DzSpace.navClearance + bottom))
}

/** Thin progress bar. Animates with scaleX (transform only), anchored at the leading edge. */
@Composable
fun DzProgressBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 4.dp, description: String? = null) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(DzMotion.RingMs, easing = DzMotion.EaseOut), label = "bar")
    val pct = (fraction.coerceIn(0f, 1f) * 100).toInt()
    Box(
        modifier.fillMaxWidth().height(height).clip(CircleShape).background(Dz.Fill)
            .semantics {
                if (description != null) contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(pct / 100f, 0f..1f)
            },
    ) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth()
                .graphicsLayer { scaleX = f; transformOrigin = TransformOrigin(0f, 0.5f) }
                .background(Dz.Black),
        )
    }
}

/** Large daily progress ring. Thin 8dp stroke, round cap, 700ms ease-out sweep. */
@Composable
fun DzProgressRing(progress: Float, size: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val reduce = LocalReduceMotion.current
    val p by animateFloatAsState(
        progress.coerceIn(0f, 1f),
        if (reduce) tween(0) else tween(DzMotion.RingMs, easing = DzMotion.EaseOut), label = "ring",
    )
    Box(
        modifier.size(size).semantics(mergeDescendants = true) {
            contentDescription = "Daily progress ${(progress.coerceIn(0f, 1f) * 100).toInt()} percent"
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(size)) {
            val stroke = 8.dp.toPx()
            val inset = stroke / 2
            val arc = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(Dz.Fill, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
            if (p > 0f) drawArc(Dz.Black, -90f, 360f * p, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        content()
    }
}

/**
 * iOS-style segmented control; the white thumb glides between segments with a non-bouncing spring.
 *
 * No BoxWithConstraints: that subcomposes, which is costly when one control sits in every task card. The thumb is
 * sized and placed in the layout phase, and the animated position is only read there, so a selection change
 * re-lays-out a single node instead of recomposing the control every frame.
 */
@Composable
fun DzSegmented(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val n = options.size
    val pos by animateFloatAsState(selectedIndex.toFloat(), DzMotion.move(), label = "thumb")
    val thumbShape = remember { RoundedCornerShape(13.dp) }
    Box(modifier.fillMaxWidth().heightIn(min = 44.dp).clip(DzRadius.row).background(Dz.Fill).padding(3.dp)) {
        Box(
            Modifier
                .layout { measurable, c ->
                    val segW = c.maxWidth / n
                    val p = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(segW, 38.dp.roundToPx()))
                    layout(c.maxWidth, p.height) { p.place((pos * segW).roundToInt(), 0) }
                }
                .shadow(2.dp, thumbShape, ambientColor = Color.Black.copy(alpha = 0.08f), spotColor = Color.Black.copy(alpha = 0.14f))
                .clip(thumbShape).background(Dz.White),
        )
        Row(Modifier.height(38.dp)) {
            options.forEachIndexed { i, label ->
                val on = i == selectedIndex
                Box(
                    Modifier.weight(1f).fillMaxHeight()
                        .semantics { selected = on }
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = MaterialTheme.typography.titleSmall, color = if (on) Dz.Black else Dz.Muted, maxLines = 1, textAlign = TextAlign.Center)
                }
            }
        }
    }
}

/** Grouped settings-style list row. [onClick] null = static. */
@Composable
fun DzListRow(
    title: String, modifier: Modifier = Modifier, sub: String? = null, value: String? = null,
    chevron: Boolean = false, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val bg by androidx.compose.animation.animateColorAsState(if (pressed) Dz.Fill else Color.Transparent, DzMotion.fade(), label = "row")
    val click = if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick) else Modifier
    Row(
        modifier.fillMaxWidth().background(bg).then(click).heightIn(min = 56.dp).padding(horizontal = DzSpace.l, vertical = DzSpace.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Dz.Black)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodyMedium, color = Dz.Muted)
        }
        if (value != null) Text(value, style = MaterialTheme.typography.bodyLarge, color = Dz.Muted, modifier = Modifier.padding(start = DzSpace.m))
        trailing?.invoke()
        if (chevron) Text("›", style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp), color = Dz.Faint, modifier = Modifier.padding(start = DzSpace.s))
    }
}

/** White rounded container for a list of [DzListRow]s separated by hairlines. */
@Composable
fun DzGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().dzCard(DzRadius.card)) { content() }
}

@Composable
fun dzFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Dz.Black, unfocusedTextColor = Dz.Black, errorTextColor = Dz.Black,
    focusedBorderColor = Dz.Black, unfocusedBorderColor = Dz.Hairline, errorBorderColor = Dz.Black,
    focusedLabelColor = Dz.Black, unfocusedLabelColor = Dz.Muted, errorLabelColor = Dz.Black,
    cursorColor = Dz.Black, errorCursorColor = Dz.Black,
    focusedContainerColor = Dz.White, unfocusedContainerColor = Dz.White, errorContainerColor = Dz.White,
    focusedPlaceholderColor = Dz.Faint, unfocusedPlaceholderColor = Dz.Faint,
    focusedPrefixColor = Dz.Muted, unfocusedPrefixColor = Dz.Muted, errorPrefixColor = Dz.Muted,
)

@Composable
fun DzField(
    value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier,
    isError: Boolean = false, prefix: String? = null, keyboardType: KeyboardType = KeyboardType.Text,
    placeholder: String? = null,
) {
    OutlinedTextField(
        value = value, onValueChange = onValueChange, modifier = modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = true, isError = isError, shape = DzRadius.row,
        colors = dzFieldColors(), keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        prefix = prefix?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
    )
}

@Composable
fun dzSwitchColors(): SwitchColors = SwitchDefaults.colors(
    checkedTrackColor = Dz.Black, checkedThumbColor = Dz.White, checkedBorderColor = Dz.Black,
    uncheckedTrackColor = Dz.White, uncheckedThumbColor = Dz.Muted, uncheckedBorderColor = Dz.Outline,
)

/** Outlined notice (permission nags, warnings). Never a filled black block. */
@Composable
fun DzNotice(text: String, action: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().dzCard(DzRadius.row).border(1.dp, Dz.Black, DzRadius.row)
            .padding(start = DzSpace.l, top = DzSpace.xs, bottom = DzSpace.xs, end = DzSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f).padding(vertical = DzSpace.s), style = MaterialTheme.typography.bodyMedium)
        DzTextAction(action, onClick)
    }
}

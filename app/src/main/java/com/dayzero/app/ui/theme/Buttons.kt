package com.dayzero.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val GlossTop = Color(0xFF3B3B3B)
private val GlossMid = Color(0xFF111111)
private val GlossBottom = Color(0xFF000000)

/**
 * The DAYZERO primary button: deep glossy black, slightly raised.
 *
 * Layers (all neutral, no colour): a vertical black gradient, a soft sheen over the upper half, a 1px
 * reflective edge along the top, a fine polished border that fades towards the bottom, and a two-colour
 * soft shadow. Pressing compresses it (scale 0.97, 1.5dp down), pulls the shadow in and dims the sheen,
 * driven by one 0..1 value that is only read in graphicsLayer/draw lambdas (no recomposition per frame).
 * Reduced motion: no movement, only the sheen and shadow change.
 *
 * [secondary] renders the quiet outlined variant used for non-primary actions.
 */
@Composable
fun DzButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    secondary: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val p by animateFloatAsState(
        if (pressed && enabled) 1f else 0f,
        if (pressed) DzMotion.press() else DzMotion.release(), label = "press",
    )
    val shape = DzRadius.button
    val density = androidx.compose.ui.platform.LocalDensity.current
    val lift = with(density) { 1.5.dp.toPx() }

    val base = modifier
        .fillMaxWidth()
        .heightIn(min = 54.dp)
        .graphicsLayer {
            val s = if (reduce) 1f else 1f - 0.03f * p
            scaleX = s; scaleY = s
            translationY = if (reduce) 0f else lift * p
            if (!secondary) {
                shadowElevation = (if (enabled) 12.dp.toPx() - 8.dp.toPx() * p else 0f)
                this.shape = shape
                clip = false
                ambientShadowColor = Color.Black.copy(alpha = 0.30f)
                spotShadowColor = Color.Black.copy(alpha = 0.55f)
            }
            alpha = if (enabled) 1f else 0.38f
        }

    if (secondary) {
        val fill by animateColorAsState(if (pressed) Color(0x0F000000) else Color.Transparent, DzMotion.fade(), label = "fill")
        Box(
            base.clip(shape).background(fill).border(1.dp, Dz.Outline, shape)
                .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) { Text(text, style = MaterialTheme.typography.labelLarge, color = Dz.Black) }
        return
    }

    Box(
        base
            .clip(shape)
            .background(Brush.verticalGradient(0f to GlossTop, 0.42f to GlossMid, 1f to GlossBottom))
            .drawWithContent {
                drawContent()
                // Sheen over the upper half, dimmed while pressed.
                val sheen = 0.16f * (1f - 0.6f * p)
                drawRect(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = sheen), Color.Transparent), endY = size.height * 0.55f),
                    size = size.copy(height = size.height * 0.55f),
                )
                // Reflective top edge, fading out to both sides.
                val edge = 1.dp.toPx()
                val inset = 14.dp.toPx()
                drawRect(
                    Brush.horizontalGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = 0.55f * (1f - 0.5f * p)), Color.Transparent),
                        startX = inset, endX = size.width - inset,
                    ),
                    topLeft = Offset(inset, edge * 0.5f), size = androidx.compose.ui.geometry.Size(size.width - inset * 2, edge),
                )
            }
            .border(
                0.75.dp,
                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.04f))),
                shape,
            )
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = MaterialTheme.typography.labelLarge, color = Dz.White) }
}

/** Compact selectable chip for priority, status, durations and filters. */
@Composable
fun DzPill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val s by animateFloatAsState(if (pressed && !reduce) 0.96f else 1f, if (pressed) DzMotion.press() else DzMotion.release(), label = "pill")
    val bg by animateColorAsState(if (selected) Dz.Black else Dz.White, DzMotion.state(), label = "pillBg")
    val fg by animateColorAsState(if (selected) Dz.White else Dz.Muted, DzMotion.state(), label = "pillFg")
    val line by animateColorAsState(if (selected) Dz.Black else Dz.Hairline, DzMotion.state(), label = "pillLine")
    Box(
        modifier.heightIn(min = 44.dp)
            .graphicsLayer { scaleX = s; scaleY = s }
            .clip(DzRadius.pill).background(bg).border(1.dp, line, DzRadius.pill)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = fg, maxLines = 1) }
}

/** Quiet text action ("HISTORY", "SET UP") with a 48dp touch target. */
@Composable
fun DzTextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val a by animateFloatAsState(if (pressed) 0.45f else 1f, DzMotion.fade(), label = "textAction")
    Box(
        modifier.heightIn(min = 48.dp).graphicsLayer { alpha = if (enabled) a else 0.4f }
            .clip(DzRadius.pill)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = Dz.Black) }
}

/** Round outlined button for steppers and toolbar actions. */
@Composable
fun DzRoundButton(label: String, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduce = LocalReduceMotion.current
    val s by animateFloatAsState(if (pressed && !reduce) 0.94f else 1f, if (pressed) DzMotion.press() else DzMotion.release(), label = "round")
    val fill by animateColorAsState(if (pressed) Color(0x0F000000) else Color.Transparent, DzMotion.fade(), label = "roundFill")
    Box(
        modifier.size(size).graphicsLayer { scaleX = s; scaleY = s }
            .clip(androidx.compose.foundation.shape.CircleShape).background(fill)
            .border(1.dp, Dz.Outline, androidx.compose.foundation.shape.CircleShape)
            .semantics { contentDescription = description }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.titleMedium, color = Dz.Black) }
}

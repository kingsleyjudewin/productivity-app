package com.dayzero.app.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Restrained glass: translucent white, a fine white highlight on the top edge, a hairline border and a
 * light shadow. Compose has no backdrop-filter, so this does not blur what is behind it; transparency is
 * kept high enough (0.86+) that text over it stays readable on any content.
 */
fun Modifier.dzGlass(shape: Shape, alpha: Float = 0.88f, elevation: Dp = 18.dp): Modifier = this
    .shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = 0.10f), spotColor = Color.Black.copy(alpha = 0.22f))
    .clip(shape)
    .background(Color.White.copy(alpha = alpha))
    .border(0.75.dp, Brush.verticalGradient(listOf(Color.White, Dz.Hairline)), shape)
    .drawBehind {
        val inset = 20.dp.toPx()
        drawLine(
            Brush.horizontalGradient(listOf(Color.Transparent, Color.White, Color.Transparent), startX = inset, endX = size.width - inset),
            Offset(inset, 0.5f), Offset(size.width - inset, 0.5f), strokeWidth = 1.dp.toPx(),
        )
    }

/** Quiet white card: hairline border and a barely-there shadow. Use sparingly. */
fun Modifier.dzCard(shape: Shape = DzRadius.card): Modifier = this
    .shadow(2.dp, shape, ambientColor = Color.Black.copy(alpha = 0.05f), spotColor = Color.Black.copy(alpha = 0.08f))
    .clip(shape)
    .background(Dz.White)
    .border(1.dp, Dz.Hairline, shape)

/** Bottom sheet: white, 28dp top radius, soft scrim, custom grabber. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DzSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Dz.White.copy(alpha = 0.97f),
        contentColor = Dz.Black,
        shape = DzRadius.sheet,
        tonalElevation = 0.dp,
        scrimColor = Color.Black.copy(alpha = 0.28f),
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 6.dp).width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Dz.Outline))
        },
    ) {
        Column(
            Modifier.fillMaxWidth().imePadding().navigationBarsPadding()
                .padding(horizontal = DzSpace.screen).padding(bottom = DzSpace.l),
            content = content,
        )
    }
}

/**
 * Centered modal. Enters with opacity + scale 0.96 -> 1 (never from zero) in 240ms ease-out; centered origin
 * because it is not anchored to a trigger. Under reduced motion it only fades.
 */
@Composable
fun DzDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmLabel: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    confirmEnabled: Boolean = true,
    dismissLabel: String? = "Cancel",
    onDismissAction: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val reduce = LocalReduceMotion.current
    val t by animateFloatAsState(if (shown) 1f else 0f, androidx.compose.animation.core.tween(DzMotion.EnterMs, easing = DzMotion.EaseOut), label = "dialog")
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier.padding(horizontal = 20.dp).widthIn(max = 420.dp).fillMaxWidth()
                .graphicsLayer {
                    alpha = t
                    val s = if (reduce) 1f else 0.96f + 0.04f * t
                    scaleX = s; scaleY = s
                }
                .dzCard(DzRadius.dialog).padding(DzSpace.xl),
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Dz.Black, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(DzSpace.l))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), content = content)
            Spacer(Modifier.height(DzSpace.xl))
            Row(horizontalArrangement = Arrangement.spacedBy(DzSpace.m), verticalAlignment = Alignment.CenterVertically) {
                if (dismissLabel != null) DzButton(dismissLabel, onClick = onDismissAction ?: onDismiss, secondary = true, modifier = Modifier.weight(1f))
                DzButton(confirmLabel, onClick = onConfirm, enabled = confirmEnabled, modifier = Modifier.weight(1f))
            }
        }
    }
}

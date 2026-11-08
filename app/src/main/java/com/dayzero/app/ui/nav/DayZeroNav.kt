package com.dayzero.app.ui.nav

import com.dayzero.app.ui.theme.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.dayzero.app.ui.home.HomeScreen
import com.dayzero.app.ui.money.MoneyHistoryScreen
import com.dayzero.app.ui.money.MoneyScreen
import com.dayzero.app.ui.money.PaymentSetupScreen
import com.dayzero.app.ui.screen.AppSelectionScreen
import com.dayzero.app.ui.screen.PermissionsScreen
import com.dayzero.app.ui.screen.ScreenTimeScreen
import com.dayzero.app.ui.settings.SettingsScreen
import com.dayzero.app.ui.tasks.HistoryScreen
import com.dayzero.app.ui.tasks.TasksScreen
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzMotion
import com.dayzero.app.ui.theme.DzRadius
import com.dayzero.app.ui.theme.LocalReduceMotion
import com.dayzero.app.ui.theme.dzGlass

private data class Tab(val route: String, val label: String)

private val tabs = listOf(
    Tab("home", "HOME"), Tab("tasks", "TASKS"), Tab("screen", "SCREEN"), Tab("money", "MONEY"),
)
private val subPages = setOf("settings", "history", "screen_apps", "permissions", "money_history", "money_setup")

@Composable
fun DayZeroNav(rescheduleTaskId: Long = -1L, onRescheduleHandled: () -> Unit = {}) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val reduce = LocalReduceMotion.current

    // Jump to TASKS when a notification asks for a reschedule.
    androidx.compose.runtime.LaunchedEffect(rescheduleTaskId) {
        if (rescheduleTaskId > 0) nav.navigate("tasks") { launchSingleTop = true }
    }

    // Tab switches cross-fade (no movement: tabs are peers, switched often). Pushed pages slide a short
    // distance with the iOS drawer curve; under reduced motion everything is a fade.
    val fadeIn = fadeIn(tween(DzMotion.StateMs, delayMillis = 40, easing = DzMotion.EaseOut))
    val fadeOut = fadeOut(tween(DzMotion.ExitMs, easing = DzMotion.EaseOut))
    val push = if (reduce) fadeIn else fadeIn + slideInHorizontally(tween(280, easing = DzMotion.Drawer)) { it / 8 }
    val pop = if (reduce) fadeOut else fadeOut + slideOutHorizontally(tween(220, easing = DzMotion.Drawer)) { it / 8 }

    Box(Modifier.fillMaxSize().background(Dz.White)) {
        Box(Modifier.fillMaxSize().statusBarsPadding()) {
            NavHost(
                nav, startDestination = "home",
                enterTransition = { if (targetState.destination.route in subPages) push else fadeIn },
                exitTransition = { fadeOut },
                popEnterTransition = { fadeIn },
                popExitTransition = { if (initialState.destination.route in subPages) pop else fadeOut },
            ) {
                composable("home") { HomeScreen(onOpenSettings = { nav.navigate("settings") }) }
                composable("tasks") {
                    TasksScreen(rescheduleTaskId, onRescheduleHandled, onOpenHistory = { nav.navigate("history") })
                }
                composable("history") { HistoryScreen(onBack = { nav.popBackStack() }) }
                composable("screen") {
                    ScreenTimeScreen(onManageApps = { nav.navigate("screen_apps") }, onOpenPermissions = { nav.navigate("permissions") })
                }
                composable("screen_apps") { AppSelectionScreen(onBack = { nav.popBackStack() }) }
                composable("permissions") { PermissionsScreen(onBack = { nav.popBackStack() }) }
                composable("money") { MoneyScreen(onHistory = { nav.navigate("money_history") }, onSetup = { nav.navigate("money_setup") }) }
                composable("money_history") { MoneyHistoryScreen(onBack = { nav.popBackStack() }) }
                composable("money_setup") { PaymentSetupScreen(onBack = { nav.popBackStack() }) }
                composable("settings") { SettingsScreen(onBack = { nav.popBackStack() }) }
            }
        }
        AnimatedVisibility(
            visible = route !in subPages,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(DzMotion.StateMs, easing = DzMotion.EaseOut)) + (if (reduce) EnterTransition.None else slideInVertically(tween(260, easing = DzMotion.Drawer)) { it / 2 }),
            exit = fadeOut(tween(DzMotion.ExitMs)) + (if (reduce) ExitTransition.None else slideOutVertically(tween(180, easing = DzMotion.Drawer)) { it / 2 }),
        ) {
            BottomBar(current = route) { target ->
                nav.navigate(target) {
                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
    }
}

/** Floating glass bar: translucent white, hairline highlight, soft shadow. The selected tab gets a thumb that glides. */
@Composable
internal fun BottomBar(current: String?, onSelect: (String) -> Unit) {
    val density = LocalDensity.current
    val selectedIndex = tabs.indexOfFirst { it.route == current }.coerceAtLeast(0)
    // Scroll-edge fade: content dissolves into white under the bar instead of ending in a hard line.
    Box(
        Modifier.fillMaxWidth()
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Dz.White.copy(alpha = 0f), Dz.White.copy(alpha = 0.92f), Dz.White)))
            .navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 8.dp, top = 28.dp),
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(64.dp).dzGlass(DzRadius.bar, alpha = 0.95f).padding(5.dp)) {
            val segW = maxWidth / tabs.size
            val segPx = with(density) { segW.toPx() }
            val x by animateFloatAsState(selectedIndex * segPx, DzMotion.move(), label = "tabThumb")
            Box(
                Modifier.width(segW).fillMaxHeight().graphicsLayer { translationX = x }
                    .clip(RoundedCornerShape(27.dp)).background(Dz.Fill),
            )
            Row(Modifier.fillMaxSize()) {
                tabs.forEach { tab ->
                    val selected = tab.route == current
                    val tint by animateColorAsState(if (selected) Dz.Black else Dz.Muted, DzMotion.state(), label = "tabTint")
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val s by animateFloatAsState(if (pressed) 0.94f else 1f, if (pressed) DzMotion.press() else DzMotion.release(), label = "tabPress")
                    Column(
                        Modifier.weight(1f).fillMaxSize()
                            .semantics { this.selected = selected; contentDescription = tab.label.lowercase().replaceFirstChar { it.uppercase() } }
                            .clickable(interactionSource = interaction, indication = null, role = Role.Tab, onClick = { onSelect(tab.route) })
                            .graphicsLayer { scaleX = s; scaleY = s },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        NavIcon(tab.route, tint)
                        Text(tab.label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.9.sp), color = tint, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
    }
}

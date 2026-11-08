package com.dayzero.app.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Motion tokens, translated from the animation skills (emil-design-eng / animate):
 * strong ease-out curves, never ease-in, UI under 300 ms, springs without bounce.
 */
object DzMotion {
    /** Strong ease-out for entering / exiting UI. */
    val EaseOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
    /** Strong ease-in-out for things that move while staying on screen. */
    val EaseInOut = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)
    /** iOS-like sheet curve. */
    val Drawer = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    const val PressMs = 100
    const val FadeMs = 160
    const val StateMs = 200
    const val EnterMs = 240
    const val ExitMs = 140
    const val RingMs = 700

    /** Press: fast, deliberate. */
    fun <T> press(): FiniteAnimationSpec<T> = tween(PressMs, easing = EaseOut)
    /** Release: system response, springs back with no overshoot, keeps velocity if interrupted. */
    fun <T> release(): FiniteAnimationSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 420f)
    /** Moving things (selection indicator, reordering). */
    fun <T> move(): FiniteAnimationSpec<T> = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    fun <T> state(): FiniteAnimationSpec<T> = tween(StateMs, easing = EaseOut)
    fun <T> fade(): FiniteAnimationSpec<T> = tween(FadeMs, easing = EaseOut)
}

package com.dayzero.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.dayzero.app.ui.nav.BottomBar
import com.dayzero.app.ui.theme.DayZeroTheme
import com.dayzero.app.ui.theme.Dz
import com.dayzero.app.ui.theme.DzButton
import com.dayzero.app.ui.theme.DzDialog
import com.dayzero.app.ui.theme.DzMotion
import com.dayzero.app.ui.theme.DzPill
import com.dayzero.app.ui.theme.DzProgressRing
import com.dayzero.app.ui.theme.DzSegmented
import com.dayzero.app.ui.theme.LocalReduceMotion
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [34])
class DesignSystemTest {
    @get:Rule val rule = createComposeRule()

    // ---- palette -------------------------------------------------------------------------------------

    private fun Color.isNeutral() = red == green && green == blue

    @Test fun palette_isStrictlyBlackWhiteAndNeutralGrey() {
        listOf(Dz.White, Dz.Black, Dz.Muted, Dz.Hairline, Dz.Outline, Dz.Fill, Dz.Faint).forEach {
            assertTrue("$it must have R=G=B (no tint)", it.isNeutral())
        }
        assertEquals(Color(0xFFFFFFFF), Dz.White)
        assertEquals(Color(0xFF000000), Dz.Black)
        assertEquals(Color(0xFF777777), Dz.Muted)
    }

    // ---- motion budget (animation skills: press 100-160ms, UI < 300ms, modals up to 500ms) --------------

    @Test fun motionTokens_stayInsideTheBudget() {
        assertTrue(DzMotion.PressMs in 100..160)
        assertTrue(DzMotion.FadeMs in 100..200)
        assertTrue(DzMotion.StateMs < 300)
        assertTrue(DzMotion.EnterMs < 300)
        assertTrue("exits are faster than enters", DzMotion.ExitMs < DzMotion.EnterMs)
    }

    // ---- button ----------------------------------------------------------------------------------------

    @Test fun primaryButton_isAButton_andFiresOnClick() {
        var clicks = 0
        rule.setContent { DayZeroTheme { DzButton("Add task", onClick = { clicks++ }) } }
        rule.onNodeWithText("Add task")
            .assertHasClickAction()
            .assert(SemanticsMatcher("has Button role") { it.config.getOrNull(SemanticsProperties.Role) == Role.Button })
            .performClick()
        assertEquals(1, clicks)
    }

    @Test fun disabledButton_doesNotFire() {
        var clicks = 0
        rule.setContent { DayZeroTheme { DzButton("Save", onClick = { clicks++ }, enabled = false) } }
        rule.onNodeWithText("Save").assertIsNotEnabled().performClick()
        assertEquals(0, clicks)
    }

    @Test fun secondaryButton_firesToo() {
        var clicks = 0
        rule.setContent { DayZeroTheme { DzButton("Cancel", onClick = { clicks++ }, secondary = true) } }
        rule.onNodeWithText("Cancel").assertIsEnabled().performClick()
        assertEquals(1, clicks)
    }

    @Test fun button_rendersUnderReducedMotion() {
        var clicks = 0
        rule.setContent {
            DayZeroTheme { CompositionLocalProvider(LocalReduceMotion provides true) { DzButton("Go", onClick = { clicks++ }) } }
        }
        rule.onNodeWithText("Go").performClick()
        assertEquals(1, clicks)
    }

    // ---- controls --------------------------------------------------------------------------------------

    @Test fun pill_togglesSelection() {
        var picked = ""
        rule.setContent { DayZeroTheme { Column { DzPill("High", false, { picked = "High" }); DzPill("Low", true, { picked = "Low" }) } } }
        rule.onNodeWithText("HIGH").performClick()
        assertEquals("High", picked)
    }

    @Test fun segmented_reportsIndexAndExposesSelectedState() {
        var idx by mutableStateOf(0)
        rule.setContent { DayZeroTheme { DzSegmented(listOf("To do", "Doing", "Done"), idx, { idx = it }) } }
        rule.onNodeWithText("Done").performClick()
        rule.waitForIdle()
        assertEquals(2, idx)
        rule.onNodeWithText("Done").assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
    }

    @Test fun progressRing_hasAccessibleDescription() {
        rule.setContent { DayZeroTheme { DzProgressRing(0.75f, 120.dp) { Text("75%") } } }
        rule.onNode(SemanticsMatcher("ring description") {
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { d -> d.contains("75 percent") } == true
        }).assertExists()
    }

    @Test fun dialog_confirmAndCancel() {
        var confirmed = 0; var dismissed = 0
        rule.setContent {
            DayZeroTheme { DzDialog("Delete this task?", { dismissed++ }, "Delete", { confirmed++ }) { Text("Body copy") } }
        }
        rule.onNodeWithText("Delete this task?").assertExists()
        rule.onNodeWithText("Delete").performClick()
        rule.onNodeWithText("Cancel").performClick()
        assertEquals(1, confirmed); assertEquals(1, dismissed)
    }

    // ---- navigation ------------------------------------------------------------------------------------

    @Test fun bottomBar_hasExactlyFourTabs_andSelectionIsExposed() {
        val routes = mutableListOf<String>()
        rule.setContent { DayZeroTheme { BottomBar(current = "tasks") { routes += it } } }
        listOf("Home", "Tasks", "Screen", "Money").forEach { rule.onNode(hasContentDescriptionExact(it)).assertExists() }
        rule.onNode(hasContentDescriptionExact("Tasks")).assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
        rule.onNode(hasContentDescriptionExact("Money")).performClick()
        assertEquals(listOf("money"), routes)
    }

    private fun hasContentDescriptionExact(d: String) = SemanticsMatcher("cd=$d") {
        it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains(d) == true
    }
}

package com.glassfinderpro.aakif

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import com.glassfinderpro.aakif.ui.theme.AppThemeMode
import com.glassfinderpro.aakif.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w480dp-h1040dp-xhdpi")
class LiveStepPillsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun buildTenStepPlan(): List<SweepRoundSpec> {
        val base = DisplayComboEngine.buildMaxRecallSweepPlan("Vivo V50", SparePartType.DISPLAY)
        val pivot = DisplayComboEngine.buildCodePivotRoundSpec("V2427", SparePartType.DISPLAY, index = 7)
        val cc1 = DisplayComboEngine.buildVerificationRoundSpec(
            masterModel = "Vivo V50",
            partType = SparePartType.DISPLAY,
            rawCandidates = listOf("iQOO Z10 5G", "Vivo T4 5G"),
            index = 8,
            verificationPass = 1,
            masterSpecHint = "6.77\" Curved AMOLED"
        )
        val cc2 = DisplayComboEngine.buildVerificationRoundSpec(
            masterModel = "Vivo V50",
            partType = SparePartType.DISPLAY,
            rawCandidates = listOf("iQOO Z10 5G", "Vivo T4 5G"),
            index = 9,
            verificationPass = 2,
            masterSpecHint = "6.77\" Curved AMOLED"
        )
        return base + pivot + cc1 + cc2
    }

    @Test
    fun formatCompactStepPillLabel_producesCrispUnclippedLabelsWithCounts() {
        val plan = buildTenStepPlan()
        assertEquals(10, plan.size)

        assertEquals(
            "1 Match +5",
            DisplayComboEngine.formatCompactStepPillLabel(plan[0], 0, SweepRoundStatus.DONE_WITH_MODELS, gainedCount = 5)
        )
        assertEquals(
            "2 List",
            DisplayComboEngine.formatCompactStepPillLabel(plan[1], 1, SweepRoundStatus.DONE_EMPTY, gainedCount = 0)
        )
        assertEquals(
            "3 Size",
            DisplayComboEngine.formatCompactStepPillLabel(plan[2], 2, SweepRoundStatus.RUNNING, gainedCount = 0)
        )
        assertEquals(
            "4 Brand +2",
            DisplayComboEngine.formatCompactStepPillLabel(plan[3], 3, SweepRoundStatus.DONE_WITH_MODELS, gainedCount = 2)
        )
        assertEquals(
            "5 Twins",
            DisplayComboEngine.formatCompactStepPillLabel(plan[4], 4, SweepRoundStatus.PENDING, gainedCount = 0)
        )
        assertEquals(
            "6 OEM",
            DisplayComboEngine.formatCompactStepPillLabel(plan[5], 5, SweepRoundStatus.PENDING, gainedCount = 0)
        )
        assertEquals(
            "7 Spec",
            DisplayComboEngine.formatCompactStepPillLabel(plan[6], 6, SweepRoundStatus.PENDING, gainedCount = 0)
        )
        assertEquals(
            "V2427 +3",
            DisplayComboEngine.formatCompactStepPillLabel(plan[7], 7, SweepRoundStatus.DONE_WITH_MODELS, gainedCount = 3)
        )
        assertEquals(
            "CC 1/2 · 6",
            DisplayComboEngine.formatCompactStepPillLabel(plan[8], 8, SweepRoundStatus.DONE_WITH_MODELS, gainedCount = 6)
        )
        assertEquals(
            "CC 2/2",
            DisplayComboEngine.formatCompactStepPillLabel(plan[9], 9, SweepRoundStatus.RUNNING, gainedCount = 0)
        )
    }

    @Test
    fun computeSmoothSweepProgress_remainsMonotonicWhenDynamicStepsAreAppended() {
        val step7NearEnd = DisplayComboEngine.computeSmoothSweepProgress(
            completedRounds = 6,
            totalRounds = 7,
            activeLaneProgress = 85,
            previousProgress = 0f
        )
        val afterCodePivotAppended = DisplayComboEngine.computeSmoothSweepProgress(
            completedRounds = 7,
            totalRounds = 8,
            activeLaneProgress = 12,
            previousProgress = step7NearEnd
        )
        val afterCrossCheckAppended = DisplayComboEngine.computeSmoothSweepProgress(
            completedRounds = 7,
            totalRounds = 9,
            activeLaneProgress = 25,
            previousProgress = afterCodePivotAppended
        )
        assertTrue(afterCodePivotAppended >= step7NearEnd)
        assertTrue(afterCrossCheckAppended >= afterCodePivotAppended)
    }

    @Test
    fun compactLiveStepPillsRow_autoScrollsToActiveLateStepAndShowsGains() {
        val plan = buildTenStepPlan()
        val statuses = listOf(
            SweepRoundStatus.DONE_WITH_MODELS,
            SweepRoundStatus.DONE_EMPTY,
            SweepRoundStatus.DONE_WITH_MODELS,
            SweepRoundStatus.DONE_EMPTY,
            SweepRoundStatus.DONE_EMPTY,
            SweepRoundStatus.DONE_WITH_MODELS,
            SweepRoundStatus.DONE_EMPTY,
            SweepRoundStatus.DONE_WITH_MODELS,
            SweepRoundStatus.DONE_WITH_MODELS,
            SweepRoundStatus.RUNNING
        )
        val gains = mapOf(
            0 to 5,
            2 to 2,
            5 to 1,
            7 to 3,
            8 to 6
        )

        composeRule.setContent {
            MyApplicationTheme(themeMode = AppThemeMode.SYSTEM.key) {
                CompactLiveStepPillsRow(
                    sweepQueue = plan,
                    sweepStatuses = statuses,
                    sweepRoundGains = gains,
                    inactiveTileBg = Color(0xFF1A2233),
                    reduceMotion = true
                )
            }
        }
        composeRule.waitForIdle()

        // Active step 10 (CC 2/2) should be auto-scrolled into view, along with step 9 (CC 1/2 · 6)
        composeRule.onNodeWithTag("sweep_live_step_pills").assertIsDisplayed()
        composeRule.onNodeWithTag("sweep_segment_9").assertIsDisplayed()
        composeRule.onNodeWithTag("sweep_segment_9").assertTextEquals("CC 2/2")
        composeRule.onNodeWithTag("sweep_segment_8").assertTextEquals("CC 1/2 · 6")

        // Scrolling back to step 1 confirms gained count badge (+5) rendered cleanly
        composeRule.onNodeWithTag("sweep_live_step_pills").performScrollToNode(hasTestTag("sweep_segment_0"))
        composeRule.onNodeWithTag("sweep_segment_0").assertIsDisplayed()
        composeRule.onNodeWithTag("sweep_segment_0").assertTextEquals("1 Match +5")
    }
}

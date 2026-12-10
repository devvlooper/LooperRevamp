package com.looper.music.core.motion

import androidx.compose.ui.unit.dp
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.platform.HapticStrength
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RubberBandTest {

    @Test
    fun rubberBandReturnsZeroForNonPositiveInputs() {
        assertEquals(0f, rubberBand(0f, 120f), 1e-6f)
        assertEquals(0f, rubberBand(-25f, 120f), 1e-6f)
        assertEquals(0f, rubberBand(50f, 0f), 1e-6f)
        assertEquals(0f, rubberBand(50f, -100f), 1e-6f)
        assertEquals(0f, rubberBand(50f, 120f, c = 0f), 1e-6f)
    }

    @Test
    fun rubberBandMatchesFormulaAndTwelvePercentMaxStretchResistance() {
        val viewportHeight = 2000f
        val maxStretch = viewportHeight * LooperScrollPhysics.MAX_STRETCH_FRACTION
        assertEquals(240f, maxStretch, 1e-5f)

        // Exact formula: (x * d * 0.55) / (d + 0.55 * x)
        val x1 = 100f
        val expected1 = (100f * 240f * 0.55f) / (240f + 0.55f * 100f)
        assertEquals(expected1, rubberBand(x1, maxStretch), 1e-5f)

        // Monotonic growth and strict asymptotic bound (< 12% of viewport height)
        val small = rubberBand(50f, maxStretch)
        val medium = rubberBand(300f, maxStretch)
        val huge = rubberBand(50_000f, maxStretch)
        assertTrue(small < medium)
        assertTrue(medium < huge)
        assertTrue(huge < maxStretch)
        assertTrue(huge > maxStretch * 0.98f)
    }

    @Test
    fun inverseRubberBandRoundTripsAndSlopeDecaysFromC() {
        val d = 240f
        for (x in listOf(10f, 60f, 200f, 800f)) {
            val y = rubberBand(x, d)
            val recoveredX = inverseRubberBand(y, d)
            assertEquals(x, recoveredX, 1e-3f)
        }

        assertEquals(kRubberBandC, rubberBandSlope(0f, d), 1e-6f)
        val slopeAt100 = rubberBandSlope(100f, d)
        val slopeAt500 = rubberBandSlope(500f, d)
        assertTrue(slopeAt100 in 0f..kRubberBandC)
        assertTrue(slopeAt500 in 0f..slopeAt100)
    }

    @Test
    fun looperScrollPhysicsMapsInsideAndOutsideBounds() {
        val min = 0f
        val max = 1000f
        val maxStretch = 120f

        // Inside range: identity mapping and unit slope
        assertEquals(400f, LooperScrollPhysics.toFinger(400f, min, max, maxStretch), 1e-5f)
        assertEquals(400f, LooperScrollPhysics.toDisplay(400f, min, max, maxStretch), 1e-5f)
        assertEquals(1f, LooperScrollPhysics.slopeAt(400f, min, max, maxStretch), 1e-5f)

        // Past trailing edge: rubber-banded display displacement
        val fingerPastEnd = max + 120f
        val displayPastEnd = LooperScrollPhysics.toDisplay(fingerPastEnd, min, max, maxStretch)
        assertEquals(max + rubberBand(120f, maxStretch), displayPastEnd, 1e-5f)
        assertEquals(fingerPastEnd, LooperScrollPhysics.toFinger(displayPastEnd, min, max, maxStretch), 1e-3f)
    }

    @Test
    fun motionCurveDurationAndPhysicsConstantsMatchSpec() {
        assertEquals(0.55f, kRubberBandC, 1e-6f)
        assertEquals(0.12f, LooperScrollPhysics.MAX_STRETCH_FRACTION, 1e-6f)
        assertEquals(380f, LooperScrollPhysics.SETTLE_STIFFNESS, 1e-6f)
        assertEquals(0.92f, LooperScrollPhysics.SETTLE_DAMPING_RATIO, 1e-6f)

        assertEquals(AppDurations.Medium2, AppRoutes.DRILL_ENTER_MS)
        assertEquals(AppDurations.Medium1, AppRoutes.DRILL_POP_MS)
        assertEquals(100, AppRoutes.DRILL_REDUCED_MS)
        assertEquals(0.06f, AppRoutes.DRILL_SLIDE_FRACTION, 1e-6f)

        assertEquals(300, AppRoutes.RISE_ENTER_MS)
        assertEquals(250, AppRoutes.RISE_POP_MS)
        assertEquals(120, AppRoutes.RISE_REDUCED_MS)
        assertEquals(0.08f, AppRoutes.RISE_SLIDE_FRACTION, 1e-6f)

        assertEquals(260, AppRoutes.DIALOG_MS)
        assertEquals(100, AppRoutes.DIALOG_REDUCED_MS)
        assertEquals(0.04f, AppRoutes.DIALOG_SLIDE_FRACTION, 1e-6f)

        assertEquals(1000, ListWaveDefaults.TOTAL_DURATION_MS)
        assertEquals(0.45f, ListWaveDefaults.ITEM_SHARE, 1e-6f)
        assertEquals(18.dp, ListWaveDefaults.DISTANCE)
        assertEquals(450, ListWaveDefaults.ITEM_DURATION_MS)
        assertEquals(550, ListWaveDefaults.MAX_DELAY_MS)

        assertEquals(1.02f, ReorderLiftDefaults.LIFT_SCALE, 1e-6f)
        assertEquals(8.dp, ReorderLiftDefaults.SHADOW_ELEVATION)

        assertEquals(0.45f, ScrollStageDefaults.LAG, 1e-6f)
        assertEquals(0.86f, ScrollStageDefaults.END_SCALE, 1e-6f)

        assertEquals(1.0f, HapticStrength.scales[0], 1e-6f)
        assertEquals(1.6f, HapticStrength.scales[1], 1e-6f)
        assertEquals(2.3f, HapticStrength.scales[2], 1e-6f)
    }

    @Test
    fun intervalEasingAndStagePhaseBehaveCorrectly() {
        val sub = intervalEasing(0.4f, 1.0f, AppCurves.emphasizedExit)
        assertEquals(0f, sub.transform(0.2f), 1e-6f)
        assertEquals(0f, sub.transform(0.4f), 1e-6f)
        assertEquals(1f, sub.transform(1.0f), 1e-6f)
        val mid = sub.transform(0.7f)
        assertTrue(mid in 0f..1f)

        val atZero = StagePhase.at(offset = 0f, length = 200f)
        assertEquals(1f, atZero.scale, 1e-6f)
        assertEquals(1f, atZero.opacity, 1e-6f)
        assertEquals(0f, atZero.dy, 1e-6f)

        val atEnd = StagePhase.at(offset = 200f, length = 200f)
        assertEquals(ScrollStageDefaults.END_SCALE, atEnd.scale, 1e-4f)
        assertEquals(0f, atEnd.opacity, 1e-4f)
        assertEquals(200f * ScrollStageDefaults.LAG, atEnd.dy, 1e-4f)
    }
}

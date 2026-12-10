package com.looper.music.core.theme

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiScaleStepsTest {

    @Test
    fun stepsMatchDartSpecification() {
        assertEquals(listOf(0.8f, 0.9f, 1.0f, 1.1f, 1.2f), UiScaleSteps.steps)
    }

    @Test
    fun normalizeHandlesInvalidAndNearestSteps() {
        assertEquals(1.0f, UiScaleSteps.normalize(Float.NaN), 1e-6f)
        assertEquals(1.0f, UiScaleSteps.normalize(Float.POSITIVE_INFINITY), 1e-6f)
        assertEquals(1.0f, UiScaleSteps.normalize(Float.NEGATIVE_INFINITY), 1e-6f)
        assertEquals(1.0f, UiScaleSteps.normalize(0f), 1e-6f)
        assertEquals(1.0f, UiScaleSteps.normalize(-0.5f), 1e-6f)

        assertEquals(0.8f, UiScaleSteps.normalize(0.5f), 1e-6f)
        assertEquals(0.8f, UiScaleSteps.normalize(0.84f), 1e-6f)
        assertEquals(0.9f, UiScaleSteps.normalize(0.86f), 1e-6f)
        assertEquals(1.0f, UiScaleSteps.normalize(1.04f), 1e-6f)
        assertEquals(1.1f, UiScaleSteps.normalize(1.14f), 1e-6f)
        assertEquals(1.2f, UiScaleSteps.normalize(1.5f), 1e-6f)
    }

    @Test
    fun nextAndPreviousStepAndClampAtBounds() {
        assertEquals(0.9f, UiScaleSteps.next(0.8f), 1e-6f)
        assertEquals(1.1f, UiScaleSteps.next(1.0f), 1e-6f)
        assertEquals(1.2f, UiScaleSteps.next(1.2f), 1e-6f)

        assertEquals(0.8f, UiScaleSteps.previous(0.8f), 1e-6f)
        assertEquals(0.9f, UiScaleSteps.previous(1.0f), 1e-6f)
        assertEquals(1.1f, UiScaleSteps.previous(1.2f), 1e-6f)
    }

    @Test
    fun uiUtilsScaleHelpersAndDurationFormattingMatchDart() {
        assertEquals(17.dp.value, 20.s.value, 1e-4f)
        assertEquals((16f * 0.85f).sp.value, 16.ts.value, 1e-4f)
        assertEquals((10f * 0.7f).dp.value, 10.spDp.value, 1e-4f)

        assertEquals("00:00", UiUtils.formatPlaybackDuration(-5000L))
        assertEquals("03:05", UiUtils.formatPlaybackDuration(185_000L))
        assertEquals("1:02:03", UiUtils.formatPlaybackDuration(3_723_000L))

        assertEquals("03:05", UiUtils.formatTotalOrRemaining(60_000L, 185_000L, showRemaining = false))
        assertEquals("-02:05", UiUtils.formatTotalOrRemaining(60_000L, 185_000L, showRemaining = true))
        assertEquals("-0:00:05", UiUtils.formatTotalOrRemaining(3_600_000L, 3_605_000L, showRemaining = true))
    }

    @Test
    fun responsiveBreakpointsMatchDart() {
        assertEquals(WindowClass.COMPACT, Responsive.windowClass(400f))
        assertEquals(WindowClass.MEDIUM, Responsive.windowClass(800f))
        assertEquals(WindowClass.MEDIUM, Responsive.windowClass(1200f))
        assertEquals(WindowClass.EXPANDED, Responsive.windowClass(1400f))

        assertTrue(Responsive.isLandscape(800f, 400f))
        assertFalse(Responsive.isLandscape(400f, 800f))
        assertTrue(Responsive.isShort(430f))
        assertFalse(Responsive.isShort(480f))
    }
}

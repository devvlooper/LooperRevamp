package com.looper.music.core.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ArtworkColorsTest {

    @Test
    fun readableOnDarkLiftsDarkColorToMinToneAndLeavesBrightColorUnchanged() {
        val deepRed = Color(0xFF4A0A0A)
        val lifted = ArtworkColors.readableOnDark(deepRed, minTone = 58f)
        val liftedHct = Hct.fromInt(lifted.toArgb())
        val originalHct = Hct.fromInt(deepRed.toArgb())

        assertTrue("Expected tone >= 57.5, got ${liftedHct.tone}", liftedHct.tone >= 57.5)
        assertTrue(
            "Expected hue preserved, diff=${MaterialMathUtils.differenceDegrees(originalHct.hue, liftedHct.hue)}",
            MaterialMathUtils.differenceDegrees(originalHct.hue, liftedHct.hue) < 5.0,
        )

        // Bright accent (Lime) is already above tone 58 and should be unchanged
        val bright = ArtworkColors.readableOnDark(AppColors.Lime, minTone = 58f)
        assertEquals(AppColors.Lime.toArgb(), bright.toArgb())

        // Alpha is preserved
        val translucentDark = Color(0x804A0A0A)
        val liftedTranslucent = ArtworkColors.readableOnDark(translucentDark, minTone = 58f)
        assertEquals(translucentDark.alpha, liftedTranslucent.alpha, 1e-3f)
    }

    @Test
    fun boostChromaIncreasesChromaAtConstantToneAndSkipsNearGrey() {
        val mutedGreen = Color(0xFF6B8E6B)
        val beforeHct = Hct.fromInt(mutedGreen.toArgb())

        assertEquals(mutedGreen.toArgb(), ArtworkColors.boostChroma(mutedGreen, 0f).toArgb())
        assertEquals(mutedGreen.toArgb(), ArtworkColors.boostChroma(mutedGreen, Float.NaN).toArgb())

        val boosted = ArtworkColors.boostChroma(mutedGreen, 1f)
        val afterHct = Hct.fromInt(boosted.toArgb())
        assertTrue("Expected chroma increase (${beforeHct.chroma} -> ${afterHct.chroma})", afterHct.chroma > beforeHct.chroma + 5.0)
        assertTrue("Expected tone preserved (${beforeHct.tone} vs ${afterHct.tone})", abs(afterHct.tone - beforeHct.tone) < 2.0)

        // Near-grey (chroma < 4) stays unchanged
        val grey = Color(0xFF808080)
        assertEquals(grey.toArgb(), ArtworkColors.boostChroma(grey, 1f).toArgb())
    }

    @Test
    fun lyricsActiveColorLiftsGreyAndStandsOut() {
        val grey = Color(0xFF666666)
        val activeGrey = ArtworkColors.lyricsActiveColor(grey, intensity = 0f)
        assertTrue(Hct.fromInt(activeGrey.toArgb()).tone >= 75.0)

        val blue = Color(0xFF1A3A7A)
        val activeBlue = ArtworkColors.lyricsActiveColor(blue, intensity = 0.5f)
        assertTrue(Hct.fromInt(activeBlue.toArgb()).tone >= 58.0)
    }

    @Test
    fun extractFromRgbaReturnsNullForTransparentImage() {
        val rgba = ByteArray(16) { 0 } // 4 transparent pixels
        assertNull(ArtworkColors.extractFromRgba(rgba))
    }

    @Test
    fun extractFromPixelsHandlesGreyscaleFallback() {
        val grey = 0xFF444444.toInt()
        val pixels = IntArray(100) { grey }
        val result = ArtworkColors.extractFromPixels(pixels)
        assertNotNull(result)
        result!!
        assertEquals(grey, result.dominant.toArgb())
        assertTrue(Hct.fromInt(result.primary.toArgb()).tone > 65.0)
        assertTrue(Hct.fromInt(result.secondary.toArgb()).tone < 55.0)
    }

    @Test
    fun extractFromPixelsRanksProminentHuesAndPicksDistinctSecondary() {
        val red = 0xFFAA1122.toInt()
        val teal = 0xFF118899.toInt()
        val gold = 0xFFF5C469.toInt()

        val pixels = IntArray(1000) { i ->
            when {
                i < 700 -> red
                i < 950 -> teal
                else -> gold
            }
        }
        val result = ArtworkColors.extractFromPixels(pixels)
        assertNotNull(result)
        result!!

        assertEquals(red, result.dominant.toArgb())
        val primaryHct = Hct.fromInt(result.primary.toArgb())
        val secondaryHct = Hct.fromInt(result.secondary.toArgb())
        val redHct = Hct.fromInt(red)
        val tealHct = Hct.fromInt(teal)

        assertTrue(MaterialMathUtils.differenceDegrees(primaryHct.hue, redHct.hue) < 10.0)
        assertTrue(MaterialMathUtils.differenceDegrees(secondaryHct.hue, tealHct.hue) < 15.0)
        assertTrue(result.accents.size >= 2)
    }
}

package com.looper.music.core.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Colors that actually appear in a piece of artwork, ranked the way Android's wallpaper
 * theming (Monet) ranks them: how much of the image a hue covers, plus how colorful it is.
 *
 * Ports `lib/core/utils/artwork_colors.dart` 1:1.
 */
data class ArtworkColors(
    val primary: Color,
    val secondary: Color,
    val accents: List<Color>,
    val dominant: Color,
) {
    companion object {
        /**
         * Extracts `[primary, secondary, dominant, ...accents]` from raw RGBA bytes
         * (`width * height * 4`), skipping pixels with alpha < 200. Returns null for empty images.
         */
        fun extractFromRgba(rgba: ByteArray): ArtworkColors? {
            val pixels = IntArray(rgba.size / 4)
            var count = 0
            var i = 0
            while (i + 3 < rgba.size) {
                val a = rgba[i + 3].toInt() and 0xFF
                if (a >= 200) {
                    val r = rgba[i].toInt() and 0xFF
                    val g = rgba[i + 1].toInt() and 0xFF
                    val b = rgba[i + 2].toInt() and 0xFF
                    pixels[count++] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                }
                i += 4
            }
            if (count == 0) return null
            return extractFromPixels(pixels.copyOf(count))
        }

        /**
         * Extracts [ArtworkColors] from ARGB pixel ints (filtering alpha < 200), matching
         * `artwork_colors.dart`'s `_extract` algorithm.
         */
        fun extractFromPixels(argbPixels: IntArray): ArtworkColors? {
            val opaque = IntArray(argbPixels.size)
            var count = 0
            for (px in argbPixels) {
                val a = (px ushr 24) and 0xFF
                if (a >= 200) {
                    opaque[count++] = (0xFF shl 24) or (px and 0x00FFFFFF)
                }
            }
            if (count == 0) return null
            val pixels = if (count == opaque.size) opaque else opaque.copyOf(count)

            val population = QuantizerCelebi.quantize(pixels, 128)
            if (population.isEmpty()) return null
            val total = population.values.sum().coerceAtLeast(1)

            val dominant = population.entries.reduce { a, b ->
                if (a.value >= b.value) a else b
            }.key

            val hueShare = DoubleArray(360)
            val hcts = LinkedHashMap<Int, Hct>(population.size)
            for ((argb, pop) in population) {
                val hct = Hct.fromInt(argb)
                hcts[argb] = hct
                if (hct.chroma < 10.0 || hct.tone < 8.0) continue
                val share = pop.toDouble() / total
                val hue = floor(hct.hue).toInt()
                for (d in -14 until 16) {
                    hueShare[MaterialMathUtils.sanitizeDegreesInt(hue + d)] += share
                }
            }

            data class RankedEntry(val argb: Int, val hct: Hct, val score: Double)

            val ranked = ArrayList<RankedEntry>()
            for ((argb, hct) in hcts) {
                val share = hueShare[MaterialMathUtils.sanitizeDegreesInt(hct.hue.roundToInt())]
                if (hct.chroma < 8.0 || share <= 0.01) continue
                if (hct.tone < 12.0 || hct.tone > 94.0) continue
                val chromaWeight = if (hct.chroma < 48.0) 0.1 else 0.3
                val score = share * 100.0 * 0.7 + (hct.chroma - 48.0) * chromaWeight
                ranked.add(RankedEntry(argb, hct, score))
            }
            ranked.sortByDescending { it.score }

            if (ranked.isEmpty()) {
                val d = Hct.fromInt(dominant)
                val light = Hct.from(d.hue, d.chroma, 70.0).toInt()
                val mid = Hct.from(d.hue, d.chroma, 50.0).toInt()
                return ArtworkColors(
                    primary = Color(light),
                    secondary = Color(mid),
                    dominant = Color(dominant),
                    accents = listOf(Color(light)),
                )
            }

            val chosen = mutableListOf(ranked.first().hct)
            fun fill(distinct: (Hct, Hct) -> Boolean) {
                for (entry in ranked) {
                    if (chosen.size >= 4) return
                    if (chosen.all { distinct(it, entry.hct) }) {
                        chosen.add(entry.hct)
                    }
                }
            }

            fun hueGap(a: Hct, b: Hct): Double = MaterialMathUtils.differenceDegrees(a.hue, b.hue)

            fill { a, b -> hueGap(a, b) >= 40.0 }
            if (chosen.size < 2) fill { a, b -> hueGap(a, b) >= 25.0 }
            fill { a, b ->
                hueGap(a, b) >= 25.0 ||
                    (hueGap(a, b) >= 8.0 && abs(a.tone - b.tone) >= 22.0)
            }
            if (chosen.size < 2) fill { a, b -> hueGap(a, b) >= 15.0 }

            if (chosen.size > 3) {
                fun distanceTo(a: Hct, b: Hct): Double =
                    hueGap(a, b) + abs(a.tone - b.tone) * 1.5
                fun separation(h: Hct): Double =
                    min(distanceTo(chosen[0], h), distanceTo(chosen[1], h))
                val extra = chosen.subList(2, chosen.size).sortedByDescending { separation(it) }
                while (chosen.size > 2) chosen.removeAt(chosen.lastIndex)
                chosen.addAll(extra)
            }

            val primary = chosen.first()
            val secondary = if (chosen.size > 1) {
                chosen[1]
            } else {
                ranked.map { it.hct }.firstOrNull { abs(it.tone - primary.tone) >= 15.0 }
                    ?: Hct.from(
                        primary.hue,
                        primary.chroma,
                        if (primary.tone > 55.0) primary.tone - 20.0 else primary.tone + 20.0,
                    )
            }

            val accents = buildList {
                for (h in chosen) add(Color(h.toInt()))
                if (chosen.size < 2) add(Color(secondary.toInt()))
            }

            return ArtworkColors(
                primary = Color(primary.toInt()),
                secondary = Color(secondary.toInt()),
                dominant = Color(dominant),
                accents = accents,
            )
        }

        /**
         * Lifts [color] just enough to read as an accent on a black background, keeping its hue
         * and colorfulness (HCT tone). Colors already at or above [minTone] are returned unchanged.
         */
        fun readableOnDark(color: Color, minTone: Float = 58f): Color {
            val hct = Hct.fromInt(color.toArgb())
            if (hct.tone >= minTone.toDouble()) return color
            return Color(Hct.from(hct.hue, hct.chroma, minTone.toDouble()).toInt())
                .copy(alpha = color.alpha)
        }

        /**
         * [color] made more vibrant by [t] (0..1): chroma pushed towards the most this hue can
         * show at the same tone. Near-greys (chroma under 4) stay as they are.
         */
        fun boostChroma(color: Color, t: Float): Color {
            if (t.isNaN() || t <= 0f) return color
            var hct = Hct.fromInt(color.toArgb())
            if (hct.chroma < 4.0) return color
            val maxChroma = Hct.from(hct.hue, 200.0, hct.tone).chroma
            if (maxChroma <= hct.chroma) return color
            val clampedT = t.coerceIn(0f, 1f).toDouble()
            hct = Hct.from(
                hct.hue,
                hct.chroma + (maxChroma - hct.chroma) * clampedT,
                hct.tone,
            )
            return Color(hct.toInt()).copy(alpha = color.alpha)
        }

        /**
         * Active lyric line color: [readableOnDark], guaranteed to stand out from inactive lines.
         */
        fun lyricsActiveColor(color: Color, intensity: Float = 0f): Color {
            val t = if (intensity.isNaN()) 0.35 else intensity.coerceIn(0f, 1f).toDouble()
            var hct = Hct.fromInt(boostChroma(readableOnDark(color), t.toFloat()).toArgb())
            val greyness = ((10.0 - hct.chroma) / 6.0).coerceIn(0.0, 1.0)
            val minTone = 58.0 + (88.0 - 58.0) * greyness
            val baseTone = if (hct.tone < minTone) minTone else hct.tone
            val targetTone = (baseTone + (t - 0.35) * 28.0).coerceIn(38.0, 96.0)
            hct = Hct.from(hct.hue, hct.chroma, targetTone)
            return Color(hct.toInt())
        }
    }
}

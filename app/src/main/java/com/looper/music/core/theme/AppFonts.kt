package com.looper.music.core.theme

import android.content.res.AssetManager
import androidx.compose.material3.Typography
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isUnspecified
import androidx.compose.ui.unit.sp
import java.util.concurrent.ConcurrentHashMap

object AppFonts {
    const val DM_SANS = "DM Sans"
    const val STACK_SANS_TEXT = "Stack Sans Text"
    const val STACK_SANS_HEADLINE = "Stack Sans Headline"
    const val JOST = "Jost"
    const val POPPINS = "Poppins"
    const val SPACE_GROTESK = "Space Grotesk"
    const val PLUS_JAKARTA_SANS = "Plus Jakarta Sans"
    const val SORA = "Sora"
    const val GOOGLE_SANS = "Google Sans"
    const val NOTO_SANS_DEVANAGARI = "Noto Sans Devanagari"
    const val PLAYFAIR_DISPLAY = "Playfair Display"
    const val JETBRAINS_MONO = "JetBrains Mono"
    const val STACK_SANS = STACK_SANS_TEXT
    const val INTER = "Inter"
    const val PLUS_JAKARTA = PLUS_JAKARTA_SANS
    const val OUTFIT = "Outfit"
    const val SYSTEM_DEFAULT = "System Default"

    const val DEFAULT_FONT_FAMILY = DM_SANS
    const val DEFAULT_LETTER_SPACING_PERCENT = -2.0f

    // CamelCase aliases matching Dart `AppFonts` tokens
    const val dmSans = DM_SANS
    const val stackSansText = STACK_SANS_TEXT
    const val stackSansHeadline = STACK_SANS_HEADLINE
    const val jost = JOST
    const val poppins = POPPINS
    const val spaceGrotesk = SPACE_GROTESK
    const val plusJakartaSans = PLUS_JAKARTA_SANS
    const val sora = SORA
    const val googleSans = GOOGLE_SANS
    const val notoSansDevanagari = NOTO_SANS_DEVANAGARI
    const val playfairDisplay = PLAYFAIR_DISPLAY
    const val jetBrainsMono = JETBRAINS_MONO

    /**
     * Ordered fallback font families per script when [family] lacks a glyph (e.g., Devanagari
     * or other Indic scripts). Matches `AppFonts.scriptFallbackFor` in Dart.
     */
    fun scriptFallbackFor(family: String?): List<String> = when (family) {
        GOOGLE_SANS -> emptyList()
        POPPINS -> listOf(GOOGLE_SANS)
        STACK_SANS_TEXT -> listOf(NOTO_SANS_DEVANAGARI, GOOGLE_SANS)
        JOST, DM_SANS, SORA, PLUS_JAKARTA_SANS -> listOf(POPPINS, GOOGLE_SANS)
        else -> listOf(GOOGLE_SANS)
    }

    @Volatile
    var activeFontFamilyName: String = DEFAULT_FONT_FAMILY

    @Volatile
    var appFontWeightDelta: Int = 0

    @Volatile
    var lyricsFontWeightDelta: Int = 0

    @Volatile
    var appLetterSpacingPercent: Float = DEFAULT_LETTER_SPACING_PERCENT

    /** User-selectable families shown in app and lyrics font pickers. */
    val selectableFamilies: List<String> = listOf(
        JOST,
        STACK_SANS_TEXT,
        DM_SANS,
        POPPINS,
        SPACE_GROTESK,
        PLUS_JAKARTA_SANS,
        SORA,
        GOOGLE_SANS,
    )

    /** All bundled font families (8 primary + 4 special). */
    val availableFamilies: List<String> = listOf(
        STACK_SANS_TEXT,
        GOOGLE_SANS,
        PLUS_JAKARTA_SANS,
        DM_SANS,
        POPPINS,
        SPACE_GROTESK,
        SORA,
        JOST,
        STACK_SANS_HEADLINE,
        NOTO_SANS_DEVANAGARI,
        PLAYFAIR_DISPLAY,
        JETBRAINS_MONO,
    )

    private val familyCache = ConcurrentHashMap<String, FontFamily>()

    fun family(familyName: String = activeFontFamilyName): FontFamily =
        familyCache[familyName] ?: FontFamily.SansSerif

    private val orderedWeights = listOf(
        FontWeight.Thin,       // 100
        FontWeight.ExtraLight, // 200
        FontWeight.Light,      // 300
        FontWeight.Normal,     // 400
        FontWeight.Medium,     // 500
        FontWeight.SemiBold,   // 600
        FontWeight.Bold,       // 700
        FontWeight.ExtraBold,  // 800
        FontWeight.Black,      // 900
    )

    fun getAdjustedWeight(baseWeight: FontWeight, delta: Int): FontWeight {
        if (delta == 0) return baseWeight
        val clampedDelta = delta.coerceIn(-2, 2)
        val baseIndex = ((baseWeight.weight / 100) - 1).coerceIn(0, orderedWeights.lastIndex)
        val targetIndex = (baseIndex + clampedDelta).coerceIn(0, orderedWeights.lastIndex)
        return orderedWeights[targetIndex]
    }

    fun spacingFor(
        fontSize: TextUnit,
        letterSpacingPercent: Float = appLetterSpacingPercent,
        base: TextUnit = TextUnit.Unspecified,
    ): TextUnit {
        val sizeSp = if (fontSize.isUnspecified) 14f else fontSize.value
        val baseSp = if (base.isUnspecified) 0f else base.value
        return (baseSp + (letterSpacingPercent / 100f) * sizeSp).sp
    }

    fun loadFontFamily(assets: AssetManager, familyName: String): FontFamily =
        familyCache.getOrPut(familyName) {
            when (familyName) {
                DM_SANS -> FontFamily(
                    Font("fonts/dm_sans/DMSans-Thin.ttf", assets, FontWeight.Thin),
                    Font("fonts/dm_sans/DMSans-ExtraLight.ttf", assets, FontWeight.ExtraLight),
                    Font("fonts/dm_sans/DMSans-Light.ttf", assets, FontWeight.Light),
                    Font("fonts/dm_sans/DMSans-Regular.ttf", assets, FontWeight.Normal),
                    Font("fonts/dm_sans/DMSans-Medium.ttf", assets, FontWeight.Medium),
                    Font("fonts/dm_sans/DMSans-SemiBold.ttf", assets, FontWeight.SemiBold),
                    Font("fonts/dm_sans/DMSans-Bold.ttf", assets, FontWeight.Bold),
                    Font("fonts/dm_sans/DMSans-ExtraBold.ttf", assets, FontWeight.ExtraBold),
                    Font("fonts/dm_sans/DMSans-Black.ttf", assets, FontWeight.Black),
                )
                JOST -> FontFamily(
                    Font("fonts/jost/Jost-Thin.ttf", assets, FontWeight.Thin),
                    Font("fonts/jost/Jost-ExtraLight.ttf", assets, FontWeight.ExtraLight),
                    Font("fonts/jost/Jost-Light.ttf", assets, FontWeight.Light),
                    Font("fonts/jost/Jost-Regular.ttf", assets, FontWeight.Normal),
                    Font("fonts/jost/Jost-Medium.ttf", assets, FontWeight.Medium),
                    Font("fonts/jost/Jost-SemiBold.ttf", assets, FontWeight.SemiBold),
                    Font("fonts/jost/Jost-Bold.ttf", assets, FontWeight.Bold),
                    Font("fonts/jost/Jost-ExtraBold.ttf", assets, FontWeight.ExtraBold),
                    Font("fonts/jost/Jost-Black.ttf", assets, FontWeight.Black),
                )
                POPPINS -> FontFamily(
                    Font("fonts/poppins/Poppins-Thin.ttf", assets, FontWeight.Thin),
                    Font("fonts/poppins/Poppins-ExtraLight.ttf", assets, FontWeight.ExtraLight),
                    Font("fonts/poppins/Poppins-Light.ttf", assets, FontWeight.Light),
                    Font("fonts/poppins/Poppins-Regular.ttf", assets, FontWeight.Normal),
                    Font("fonts/poppins/Poppins-Medium.ttf", assets, FontWeight.Medium),
                    Font("fonts/poppins/Poppins-SemiBold.ttf", assets, FontWeight.SemiBold),
                    Font("fonts/poppins/Poppins-Bold.ttf", assets, FontWeight.Bold),
                    Font("fonts/poppins/Poppins-ExtraBold.ttf", assets, FontWeight.ExtraBold),
                    Font("fonts/poppins/Poppins-Black.ttf", assets, FontWeight.Black),
                )
                SORA -> FontFamily(
                    Font("fonts/sora/Sora-Thin.ttf", assets, FontWeight.Thin),
                    Font("fonts/sora/Sora-ExtraLight.ttf", assets, FontWeight.ExtraLight),
                    Font("fonts/sora/Sora-Light.ttf", assets, FontWeight.Light),
                    Font("fonts/sora/Sora-Regular.ttf", assets, FontWeight.Normal),
                    Font("fonts/sora/Sora-Medium.ttf", assets, FontWeight.Medium),
                    Font("fonts/sora/Sora-SemiBold.ttf", assets, FontWeight.SemiBold),
                    Font("fonts/sora/Sora-Bold.ttf", assets, FontWeight.Bold),
                    Font("fonts/sora/Sora-ExtraBold.ttf", assets, FontWeight.ExtraBold),
                )
                PLUS_JAKARTA_SANS -> FontFamily(
                    Font("fonts/plus_jakarta_sans/PlusJakartaSans-ExtraLight.ttf", assets, FontWeight.ExtraLight),
                    Font("fonts/plus_jakarta_sans/PlusJakartaSans-Light.ttf", assets, FontWeight.Light),
                    Font("fonts/plus_jakarta_sans/PlusJakartaSans-Regular.ttf", assets, FontWeight.Normal),
                    Font("fonts/plus_jakarta_sans/PlusJakartaSans-Medium.ttf", assets, FontWeight.Medium),
                    Font("fonts/plus_jakarta_sans/PlusJakartaSans-SemiBold.ttf", assets, FontWeight.SemiBold),
                    Font("fonts/plus_jakarta_sans/PlusJakartaSans-Bold.ttf", assets, FontWeight.Bold),
                    Font("fonts/plus_jakarta_sans/PlusJakartaSans-ExtraBold.ttf", assets, FontWeight.ExtraBold),
                )
                SPACE_GROTESK -> FontFamily(
                    Font("fonts/space_grotesk/SpaceGrotesk-Light.ttf", assets, FontWeight.Light),
                    Font("fonts/space_grotesk/SpaceGrotesk-Regular.ttf", assets, FontWeight.Normal),
                    Font("fonts/space_grotesk/SpaceGrotesk-Medium.ttf", assets, FontWeight.Medium),
                    Font("fonts/space_grotesk/SpaceGrotesk-SemiBold.ttf", assets, FontWeight.SemiBold),
                    Font("fonts/space_grotesk/SpaceGrotesk-Bold.ttf", assets, FontWeight.Bold),
                )
                GOOGLE_SANS -> FontFamily(
                    Font("fonts/google_sans/GoogleSans-Regular.ttf", assets, FontWeight.Normal),
                    Font("fonts/google_sans/GoogleSans-Medium.ttf", assets, FontWeight.Medium),
                    Font("fonts/google_sans/GoogleSans-SemiBold.ttf", assets, FontWeight.SemiBold),
                    Font("fonts/google_sans/GoogleSans-Bold.ttf", assets, FontWeight.Bold),
                )
                NOTO_SANS_DEVANAGARI -> FontFamily(
                    Font("fonts/noto_sans_devanagari/NotoSansDevanagari-Regular.ttf", assets, FontWeight.Normal),
                    Font("fonts/noto_sans_devanagari/NotoSansDevanagari-Medium.ttf", assets, FontWeight.Medium),
                    Font("fonts/noto_sans_devanagari/NotoSansDevanagari-SemiBold.ttf", assets, FontWeight.SemiBold),
                    Font("fonts/noto_sans_devanagari/NotoSansDevanagari-Bold.ttf", assets, FontWeight.Bold),
                    Font("fonts/noto_sans_devanagari/NotoSansDevanagari-ExtraBold.ttf", assets, FontWeight.ExtraBold),
                )
                STACK_SANS_HEADLINE -> FontFamily(
                    orderedWeights.map { weight ->
                        Font(
                            path = "fonts/stack_sans_headline/StackSansHeadline-Variable.ttf",
                            assetManager = assets,
                            weight = weight,
                            variationSettings = FontVariation.Settings(
                                FontVariation.weight(weight.weight),
                            ),
                        )
                    },
                )
                PLAYFAIR_DISPLAY -> FontFamily(
                    Font("fonts/playfair_display/PlayfairDisplay-Medium.ttf", assets, FontWeight.Normal),
                    Font("fonts/playfair_display/PlayfairDisplay-Medium.ttf", assets, FontWeight.Medium),
                    Font("fonts/playfair_display/PlayfairDisplay-Medium.ttf", assets, FontWeight.SemiBold),
                    Font("fonts/playfair_display/PlayfairDisplay-Medium.ttf", assets, FontWeight.Bold),
                )
                JETBRAINS_MONO -> FontFamily(
                    Font("fonts/jetbrains_mono/JetBrainsMono-Regular.ttf", assets, FontWeight.Normal),
                    Font("fonts/jetbrains_mono/JetBrainsMono-Regular.ttf", assets, FontWeight.Medium),
                    Font("fonts/jetbrains_mono/JetBrainsMono-Regular.ttf", assets, FontWeight.SemiBold),
                    Font("fonts/jetbrains_mono/JetBrainsMono-Regular.ttf", assets, FontWeight.Bold),
                )
                else -> FontFamily(
                    Font("fonts/stack_sans_text/StackSansText-ExtraLight.ttf", assets, FontWeight.ExtraLight),
                    Font("fonts/stack_sans_text/StackSansText-Light.ttf", assets, FontWeight.Light),
                    Font("fonts/stack_sans_text/StackSansText-Regular.ttf", assets, FontWeight.Normal),
                    Font("fonts/stack_sans_text/StackSansText-Medium.ttf", assets, FontWeight.Medium),
                    Font("fonts/stack_sans_text/StackSansText-SemiBold.ttf", assets, FontWeight.SemiBold),
                    Font("fonts/stack_sans_text/StackSansText-Bold.ttf", assets, FontWeight.Bold),
                )
            }
        }

    fun typographyFor(
        family: FontFamily,
        customFontWeightDelta: Int = 0,
        letterSpacingPercent: Float = DEFAULT_LETTER_SPACING_PERCENT,
    ): Typography {
        fun style(
            baseWeight: FontWeight,
            sizeSp: Float,
            lineHeightSp: Float,
        ): TextStyle {
            val weight = getAdjustedWeight(baseWeight, customFontWeightDelta)
            val tracking = ((letterSpacingPercent / 100f) * sizeSp).sp
            return TextStyle(
                fontFamily = family,
                fontWeight = weight,
                fontSize = sizeSp.sp,
                lineHeight = lineHeightSp.sp,
                letterSpacing = tracking,
            )
        }
        return Typography(
            displayLarge = style(FontWeight.Bold, 40f, 46f),
            displayMedium = style(FontWeight.Bold, 34f, 40f),
            displaySmall = style(FontWeight.Bold, 30f, 36f),
            headlineLarge = style(FontWeight.Bold, 28f, 34f),
            headlineMedium = style(FontWeight.Bold, 24f, 30f),
            headlineSmall = style(FontWeight.SemiBold, 20f, 26f),
            titleLarge = style(FontWeight.SemiBold, 18f, 24f),
            titleMedium = style(FontWeight.Medium, 16f, 22f),
            titleSmall = style(FontWeight.Medium, 14f, 20f),
            bodyLarge = style(FontWeight.Normal, 15f, 22f),
            bodyMedium = style(FontWeight.Normal, 13f, 18f),
            bodySmall = style(FontWeight.Normal, 12f, 16f),
            labelLarge = style(FontWeight.SemiBold, 13f, 18f),
            labelMedium = style(FontWeight.Medium, 11f, 14f),
            labelSmall = style(FontWeight.Medium, 10f, 12f),
        )
    }

    /**
     * Settings screen text style: always locked to DM Sans at delta 0 and 0 letter spacing,
     * regardless of experimental user font choices.
     */
    fun settingsTextStyle(
        assets: AssetManager,
        color: Color = Color.Unspecified,
        fontSize: TextUnit = 15.sp,
        fontWeight: FontWeight = FontWeight.Normal,
        fontStyle: FontStyle = FontStyle.Normal,
        lineHeight: TextUnit = TextUnit.Unspecified,
    ): TextStyle = TextStyle(
        fontFamily = loadFontFamily(assets, DM_SANS),
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        fontStyle = fontStyle,
        lineHeight = lineHeight,
        letterSpacing = 0.sp,
    )

    /**
     * Home display hero/heading text style: always locked to Stack Sans Text at delta 0
     * with app letter spacing.
     */
    fun homeDisplayStyle(
        assets: AssetManager,
        color: Color = Color.Unspecified,
        fontSize: TextUnit = 34.sp,
        fontWeight: FontWeight = FontWeight.Bold,
        lineHeight: TextUnit = TextUnit.Unspecified,
        letterSpacingPercent: Float = appLetterSpacingPercent,
    ): TextStyle = TextStyle(
        fontFamily = loadFontFamily(assets, STACK_SANS_TEXT),
        color = color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        lineHeight = lineHeight,
        letterSpacing = spacingFor(fontSize, letterSpacingPercent),
    )

    fun homeCardTitleStyle(
        assets: AssetManager,
        fontSize: TextUnit = 16.sp,
        color: Color = Color.White,
    ): TextStyle = TextStyle(
        fontFamily = loadFontFamily(assets, DM_SANS),
        color = color,
        fontSize = fontSize,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp,
    )

    fun homeCardSubStyle(
        assets: AssetManager,
        fontSize: TextUnit = 14.sp,
        color: Color = AppColors.Grey80,
    ): TextStyle = TextStyle(
        fontFamily = loadFontFamily(assets, DM_SANS),
        color = color,
        fontSize = fontSize,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.sp,
    )

    fun familyStyle(
        assets: AssetManager,
        familyName: String,
        weightDelta: Int? = null,
        color: Color = Color.Unspecified,
        fontSize: TextUnit = 15.sp,
        fontWeight: FontWeight = FontWeight.Normal,
        fontStyle: FontStyle = FontStyle.Normal,
        lineHeight: TextUnit = TextUnit.Unspecified,
        letterSpacing: TextUnit = TextUnit.Unspecified,
    ): TextStyle {
        val isLyricsOnly = familyName == SPACE_GROTESK ||
            familyName == SORA ||
            familyName == GOOGLE_SANS ||
            familyName == PLUS_JAKARTA_SANS
        val delta = weightDelta ?: if (isLyricsOnly) lyricsFontWeightDelta else appFontWeightDelta
        val resolvedWeight = getAdjustedWeight(fontWeight, delta)
        val resolvedTracking = if (letterSpacing.isUnspecified) {
            spacingFor(fontSize)
        } else {
            letterSpacing
        }
        return TextStyle(
            fontFamily = loadFontFamily(assets, familyName),
            color = color,
            fontSize = fontSize,
            fontWeight = resolvedWeight,
            fontStyle = fontStyle,
            lineHeight = lineHeight,
            letterSpacing = resolvedTracking,
        )
    }

    fun getLyricsStyle(
        assets: AssetManager,
        useNewFontLyrics: Boolean,
        family: String?,
        activeWeightDelta: Int,
        fontWeight: FontWeight? = null,
        fontStyle: FontStyle = FontStyle.Normal,
        letterSpacing: TextUnit = TextUnit.Unspecified,
        color: Color = Color.Unspecified,
        fontSize: TextUnit = 18.sp,
        lineHeight: TextUnit = TextUnit.Unspecified,
    ): TextStyle {
        val activeFamily = if (useNewFontLyrics) (family ?: SPACE_GROTESK) else STACK_SANS_TEXT
        val delta = if (useNewFontLyrics) activeWeightDelta else 0
        val resolvedWeight = fontWeight ?: getAdjustedWeight(FontWeight.SemiBold, delta)
        val resolvedTracking = if (letterSpacing.isUnspecified) {
            spacingFor(fontSize)
        } else {
            letterSpacing
        }
        return TextStyle(
            fontFamily = loadFontFamily(assets, activeFamily),
            color = color,
            fontSize = fontSize,
            fontWeight = resolvedWeight,
            fontStyle = fontStyle,
            lineHeight = lineHeight,
            letterSpacing = resolvedTracking,
        )
    }
}

package com.looper.music.core.theme

import android.content.Context
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

object AppRadius {
    // Scale
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 6.dp
    val md = 8.dp
    val ml = 10.dp
    val lg = 12.dp
    val xl = 16.dp
    val xxl = 20.dp
    val xxxl = 24.dp
    val x4l = 28.dp
    val x5l = 32.dp
    val x6l = 36.dp
    val x7l = 40.dp
    val full = 999.dp

    // Roles
    val sheet = x4l
    val dialog = x4l
    val card = xl
    val tile = lg
    val chip = md
    val pill = full

    val r8 = 8.dp
    val r10 = 10.dp
    val r12 = 12.dp
    val r14 = 14.dp
    val r16 = 16.dp
    val r20 = 20.dp
    val r24 = 24.dp

    val sheetTop = RoundedCornerShape(topStart = sheet, topEnd = sheet)
}

object AppSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val s2 = 2.dp
    val s3 = 3.dp
    val s4 = 4.dp
    val s5 = 5.dp
    val s6 = 6.dp
    val s7 = 7.dp
    val s8 = 8.dp
    val s9 = 9.dp
    val s10 = 10.dp
    val s11 = 11.dp
    val s12 = 12.dp
    val s13 = 13.dp
    val s14 = 14.dp
    val s15 = 15.dp
    val s16 = 16.dp
    val s17 = 17.dp
    val s18 = 18.dp
    val s19 = 19.dp
    val s20 = 20.dp
    val s21 = 21.dp
    val s22 = 22.dp
    val s23 = 23.dp
    val s24 = 24.dp
    val s28 = 28.dp
    val s30 = 30.dp
    val s32 = 32.dp
    val s36 = 36.dp
    val s40 = 40.dp
}

object AppDurations {
    const val Short1 = 50
    const val Short2 = 100
    const val Short3 = 150
    const val Short4 = 200
    const val Medium1 = 250
    const val Medium2 = 300
    const val Medium3 = 350
    const val Medium4 = 400
    const val Long1 = 450
    const val Long2 = 500
    const val Long3 = 550
    const val Long4 = 600
    const val ExtraLong1 = 700
    const val ExtraLong2 = 800
    const val ExtraLong3 = 900
    const val ExtraLong4 = 1000

    // Lowercase aliases matching doc / Dart naming
    const val short1 = Short1
    const val short2 = Short2
    const val short3 = Short3
    const val short4 = Short4
    const val medium1 = Medium1
    const val medium2 = Medium2
    const val medium3 = Medium3
    const val medium4 = Medium4
    const val long1 = Long1
    const val long2 = Long2
    const val long3 = Long3
    const val long4 = Long4
    const val extraLong1 = ExtraLong1
    const val extraLong2 = ExtraLong2
    const val extraLong3 = ExtraLong3
    const val extraLong4 = ExtraLong4
}

object AppCurves {
    /** Default enter/settle curve (easeOutCubic). */
    val standard: Easing = CubicBezierEasing(0.33f, 1f, 0.68f, 1f)

    /** Exit curve (easeInCubic). */
    val exit: Easing = CubicBezierEasing(0.32f, 0f, 0.67f, 0f)

    val inOut: Easing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
    val inOutCubic: Easing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
    val easeOut: Easing = CubicBezierEasing(0f, 0f, 0.58f, 1f)
    val easeIn: Easing = CubicBezierEasing(0.42f, 0f, 1f, 1f)
    val overshoot: Easing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

    /** Strong ease-out for screen changes: moves at once, settles long. */
    val emphasized: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    /** Flipped [emphasized] for pop/reverse transitions. */
    val emphasizedExit: Easing = CubicBezierEasing(0.68f, 0f, 0.77f, 0f)

    /** iOS-style drawer curve for full-screen panels rising from bottom. */
    val drawer: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    /** Flipped [drawer] for reverse transitions. */
    val drawerExit: Easing = CubicBezierEasing(1f, 0f, 0.68f, 0.28f)
}

object AppSprings {
    val standard: SpringSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium,
    )

    val rubberBand: SpringSpec<Float> = spring(
        dampingRatio = 0.92f,
        stiffness = 380f,
    )

    val fluid: SpringSpec<Float> = spring(
        dampingRatio = 0.88f,
        stiffness = 360f,
    )

    val snappy: SpringSpec<Float> = spring(
        dampingRatio = 0.85f,
        stiffness = 500f,
    )

    val gentle: SpringSpec<Float> = spring(
        dampingRatio = 0.90f,
        stiffness = 260f,
    )

    fun <T> rubberBandSpec(): SpringSpec<T> = spring(
        dampingRatio = 0.92f,
        stiffness = 380f,
    )

    fun <T> fluidSpec(): SpringSpec<T> = spring(
        dampingRatio = 0.88f,
        stiffness = 360f,
    )
}

/**
 * Accessibility reduced-motion detection and centralized blur policy helpers.
 */
object AppMotion {
    fun isReducedMotion(context: Context): Boolean {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        if (scale <= 0f) return true
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        return am != null && am.isEnabled && am.isTouchExplorationEnabled && scale <= 0.1f
    }

    @Composable
    @ReadOnlyComposable
    fun isReducedMotion(): Boolean = isReducedMotion(LocalContext.current)
}

object SheetBlurHelper {
    fun sheetShouldBlur(
        enableDynamicTheming: Boolean,
        disableBlur: Boolean,
        alwaysBlurSheets: Boolean,
    ): Boolean = if (enableDynamicTheming) !disableBlur else alwaysBlurSheets

    fun musicBarShouldBlur(
        enableDynamicTheming: Boolean,
        disableBlur: Boolean,
        blurMusicBar: Boolean,
    ): Boolean = if (enableDynamicTheming) !disableBlur else blurMusicBar

    fun navbarShouldBlur(
        enableDynamicTheming: Boolean,
        disableBlur: Boolean,
        blurNavbar: Boolean,
    ): Boolean = if (enableDynamicTheming) !disableBlur else blurNavbar

    fun pageHeaderBlur(
        pageHeaderBlurPref: Boolean?,
        enableDynamicTheming: Boolean,
        disableBlur: Boolean,
        alwaysBlurSheets: Boolean,
    ): Boolean = pageHeaderBlurPref ?: sheetShouldBlur(
        enableDynamicTheming = enableDynamicTheming,
        disableBlur = disableBlur,
        alwaysBlurSheets = alwaysBlurSheets,
    )

    fun clampStatusBarSigma(v: Float, fallback: Float = 3f): Float =
        (if (v.isNaN() || v.isInfinite()) fallback else v).coerceIn(0f, 20f)

    fun clampHeaderSigma(v: Float, fallback: Float = 24f): Float =
        (if (v.isNaN() || v.isInfinite()) fallback else v).coerceIn(0f, 40f)

    fun clampMusicBarSigma(v: Float, fallback: Float = 16f): Float =
        (if (v.isNaN() || v.isInfinite()) fallback else v).coerceIn(0f, 32f)

    fun clampNavbarSigma(v: Float, fallback: Float = 16f): Float =
        (if (v.isNaN() || v.isInfinite()) fallback else v).coerceIn(0f, 32f)

    fun clampSheetSigma(v: Float, fallback: Float = 16f): Float =
        (if (v.isNaN() || v.isInfinite()) fallback else v).coerceIn(0f, 32f)

    fun clampPlayerSigma(v: Float, fallback: Float = 18f): Float =
        (if (v.isNaN() || v.isInfinite()) fallback else v).coerceIn(0f, 40f)

    fun clampLyricsSigma(v: Float, fallback: Float = 20f): Float =
        (if (v.isNaN() || v.isInfinite()) fallback else v).coerceIn(0f, 40f)
}

object AppColors {
    // Accents
    val Lime = Color(0xFFC0E200)
    val Sand = Color(0xFFF1D9AE)
    val Gold = Color(0xFFF5C469)
    val GoldMuted = Color(0xFFD9B97F)
    val GoldPale = Color(0xFFF7EAA6)
    val Amber = Color(0xFFFFD54F)
    val Green = Color(0xFF41C25E)
    val Red = Color(0xFFFF5252)
    val Purple30 = Color(0x4D973BB3)
    val PinkGlow = Color(0x05FFAAAA)

    // Near-black and greys
    val Black05 = Color(0xFF050403)
    val Grey08 = Color(0xFF080808)
    val Grey0A = Color(0xFF0A0A0A)
    val Grey0D = Color(0xFF0D0D0D)
    val Warm0F = Color(0xFF0F0F0C)
    val Grey10 = Color(0xFF101010)
    val Warm11 = Color(0xFF11110E)
    val Grey11 = Color(0xFF111111)
    val Grey14 = Color(0xFF141414)
    val Grey15 = Color(0xFF151515)
    val Grey16 = Color(0xFF161616)
    val Grey18 = Color(0xFF181818)
    val Grey1A = Color(0xFF1A1A1A)
    val IosGrey1C = Color(0xFF1C1C1E)
    val Grey1D = Color(0xFF1D1D1D)
    val Warm1E = Color(0xFF1E1E1B)
    val Grey1E = Color(0xFF1E1E1E)
    val Grey1F = Color(0xFF1F1F1F)
    val Grey23 = Color(0xFF232323)
    val Grey26 = Color(0xFF262626)
    val Grey28 = Color(0xFF282828)
    val Grey2A = Color(0xFF2A2A2A)
    val Grey38 = Color(0xFF383838)
    val Grey3A = Color(0xFF3A3A3A)
    val Grey43 = Color(0xFF434343)
    val Grey4D = Color(0xFF4D4D4D)
    val Grey80 = Color(0xFF808080)
    val Grey88 = Color(0xFF888888)
    val GreyD9 = Color(0xFFD9D9D9)
    val GreyE9 = Color(0xFFE9E9E9)
    val Grey61a30 = Color(0x4D616161)
    val Grey73Clear = Color(0x00737373)

    // Overlays
    val WhiteClear = Color(0x00FFFFFF)
    val White5 = Color(0x0DFFFFFF)
    val White6 = Color(0x0FFFFFFF)
    val White7 = Color(0x12FFFFFF)
    val White8 = Color(0x14FFFFFF)
    val White9 = Color(0x17FFFFFF)
    val White10 = Color(0x1AFFFFFF)
    val White12 = Color(0x1FFFFFFF)
    val White50 = Color(0x80FFFFFF)
    val White72 = Color(0xB8FFFFFF)
    val Black20 = Color(0x33000000)
    val Black35 = Color(0x59000000)

    // Lowercase & semantic aliases used by UI modules
    @get:JvmName("getLimeLower")
    val lime = Lime
    @get:JvmName("getGrey0ALower")
    val grey0A = Grey0A
    @get:JvmName("getGrey23Lower")
    val grey23 = Grey23
    @get:JvmName("getGrey4DLower")
    val grey4D = Grey4D
    val textMuted = Color(0x99FFFFFF)
    val textSub = Color(0xB8FFFFFF)
    val glassTile = Color(0x14FFFFFF)
    val error = Red
    val surface = Grey14
}

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        } catch (_: Throwable) {
            false
        }
    }
}

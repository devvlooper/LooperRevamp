package com.looper.music.ui.shaders

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import com.looper.music.core.theme.AppColors
import com.looper.music.playback.dsp.SpectrumFrame
import kotlin.math.cos
import kotlin.math.sin

private const val AMBIENT_NOISE_AGSL = """
uniform float2 uSize;
uniform float uTime;
uniform float uGrain;
uniform float3 uColor0;
uniform float3 uColor1;
uniform float3 uColor2;
uniform float3 uColor3;
uniform float3 uColor4;
uniform float3 uColor5;

float hash(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float valueNoise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + float2(1.0, 0.0));
    float c = hash(i + float2(0.0, 1.0));
    float d = hash(i + float2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(float2 p) {
    float sum = 0.0;
    float amp = 0.5;
    float2x2 rot = float2x2(0.866, -0.5, 0.5, 0.866);
    for (int i = 0; i < 4; i++) {
        sum += amp * valueNoise(p);
        p = rot * (p * 2.02);
        amp *= 0.55;
    }
    return sum;
}

float3 ramp(float t) {
    float s = clamp(t, 0.0, 1.0) * 5.0;
    float inv2s2 = 1.0 / (2.0 * 0.85 * 0.85);
    float w0 = exp(-(s - 0.0) * (s - 0.0) * inv2s2);
    float w1 = exp(-(s - 1.0) * (s - 1.0) * inv2s2);
    float w2 = exp(-(s - 2.0) * (s - 2.0) * inv2s2);
    float w3 = exp(-(s - 3.0) * (s - 3.0) * inv2s2);
    float w4 = exp(-(s - 4.0) * (s - 4.0) * inv2s2);
    float w5 = exp(-(s - 5.0) * (s - 5.0) * inv2s2);
    float total = max(w0 + w1 + w2 + w3 + w4 + w5, 0.0001);
    float3 c = (uColor0 * w0 + uColor1 * w1 + uColor2 * w2 + uColor3 * w3 + uColor4 * w4 + uColor5 * w5) / total;
    float luma = dot(c, float3(0.299, 0.587, 0.114));
    return mix(float3(luma), c, 1.18);
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uSize, float2(1.0));
    float aspect = uSize.x / max(uSize.y, 1.0);
    float2 p = float2((uv.x - 0.5) * aspect, uv.y - 0.5) * 1.7;
    float t = uTime * 0.028;
    float2x2 rot = float2x2(0.866, -0.5, 0.5, 0.866);
    float2 q = rot * p;
    float2 flow = float2(
        fbm(q * 0.85 + float2(0.73 * t, -0.61 * t)),
        fbm(q.yx * 0.85 + float2(-0.47 * t, 0.83 * t))
    );
    float n1 = fbm(q * 1.05 + flow * 1.35 + float2(0.31 * t, 0.23 * t));
    float n2 = fbm(rot * (p * 0.5 + flow.yx * 0.2) - float2(0.17 * t, 0.11 * t) + 47.0);
    float mixT = clamp(0.65 * n1 + 0.35 * n2, 0.0, 1.0);
    float3 col = ramp(mixT);
    float grainStep = floor(uTime * 14.0);
    float g = hash(fragCoord * 0.6 + grainStep * 91.37) - 0.5;
    col = clamp(col + g * uGrain, 0.0, 1.0);
    return half4(half3(col), 1.0h);
}
"""

private const val PLAYER_GRADIENT_AGSL = """
uniform float2 uSize;
uniform float uDarkness;
uniform float3 uBaseTop;
uniform float3 uBaseBottom;
uniform float4 uBlob0PosRot;
uniform float2 uBlob0InvR;
uniform float4 uBlob0Color;
uniform float4 uBlob1PosRot;
uniform float2 uBlob1InvR;
uniform float4 uBlob1Color;
uniform float4 uBlob2PosRot;
uniform float2 uBlob2InvR;
uniform float4 uBlob2Color;
uniform float4 uBlob3PosRot;
uniform float2 uBlob3InvR;
uniform float4 uBlob3Color;
uniform float4 uBlob4PosRot;
uniform float2 uBlob4InvR;
uniform float4 uBlob4Color;

float3 applyBlob(float3 col, float2 fragCoord, float4 posRot, float2 invR, float4 bCol) {
    float2 d = fragCoord - posRot.xy;
    float2 rot = float2(d.x * posRot.z - d.y * posRot.w, d.x * posRot.w + d.y * posRot.z);
    float2 local = rot * invR;
    float d2 = dot(local, local);
    float t = clamp(1.0 - d2, 0.0, 1.0);
    float falloff = t * t;
    return mix(col, bCol.rgb, falloff * bCol.a);
}

float ign(float2 p) {
    return fract(52.9829189 * fract(dot(p, float2(0.06711056, 0.00583715))));
}

half4 main(float2 fragCoord) {
    float v = clamp(fragCoord.y / max(uSize.y, 1.0), 0.0, 1.0);
    float3 col = mix(uBaseTop, uBaseBottom, v);
    col = applyBlob(col, fragCoord, uBlob0PosRot, uBlob0InvR, uBlob0Color);
    col = applyBlob(col, fragCoord, uBlob1PosRot, uBlob1InvR, uBlob1Color);
    col = applyBlob(col, fragCoord, uBlob2PosRot, uBlob2InvR, uBlob2Color);
    col = applyBlob(col, fragCoord, uBlob3PosRot, uBlob3InvR, uBlob3Color);
    col = applyBlob(col, fragCoord, uBlob4PosRot, uBlob4InvR, uBlob4Color);
    col *= (1.0 - clamp(uDarkness, 0.0, 1.0));
    float tri = ign(fragCoord) - ign(fragCoord + float2(17.0, 31.0));
    col = clamp(col + float3(tri * 0.015), 0.0, 1.0);
    return half4(half3(col), 1.0h);
}
"""

@Composable
fun AmbientFluidBackground(
    primaryColor: Color,
    secondaryColor: Color,
    animate: Boolean = true,
    darkness: Float = 0.25f,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "ambient_time")
    val timeSec by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (animate) 60f else 0f,
        animationSpec = infiniteRepeatable(tween(60_000, easing = LinearEasing), RepeatMode.Restart),
        label = "time",
    )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslAmbientCanvas(
            primary = primaryColor,
            secondary = secondaryColor,
            timeSec = timeSec,
            darkness = darkness,
            modifier = modifier,
        )
    } else {
        val top = lerp(AppColors.Grey0A, primaryColor, 0.35f * (1f - darkness))
        val mid = lerp(Color.Black, secondaryColor, 0.25f * (1f - darkness))
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(top, mid, Color.Black))),
        )
    }
}

/**
 * Audio energy snapshot for driving 5-blob player gradient drift & scale at 30fps.
 * Derived from [SpectrumFrame] (attack 0.28s, release 0.90s, avg 3.0s).
 */
data class GradientAudioEnergy(
    val bass: Float = 0f,
    val mid: Float = 0f,
    val high: Float = 0f,
    val bassPulse: Float = 0f,
    val energy: Float = 0f,
    val speed: Float = 0f,
) {
    companion object {
        fun fromSpectrum(frame: SpectrumFrame?): GradientAudioEnergy {
            if (frame == null) return GradientAudioEnergy()
            return GradientAudioEnergy(
                bass = frame.gradientBass,
                mid = frame.gradientMid,
                high = frame.gradientHigh,
                bassPulse = frame.gradientBassPulse,
                energy = frame.gradientEnergy,
                speed = frame.gradientSpeed,
            )
        }
    }
}

/**
 * 900ms crossfade background switcher that holds the outgoing layer opaque
 * while the incoming layer fades in smoothly on top.
 */
@Composable
fun <T> PlayerBackgroundSwitcher(
    targetKey: T,
    modifier: Modifier = Modifier,
    durationMs: Int = 900,
    content: @Composable (T) -> Unit,
) {
    var previousKey by remember { mutableStateOf<T?>(null) }
    var currentKey by remember { mutableStateOf(targetKey) }
    val fade = remember { Animatable(1f) }

    LaunchedEffect(targetKey) {
        if (targetKey != currentKey) {
            previousKey = currentKey
            currentKey = targetKey
            fade.snapTo(0f)
            fade.animateTo(1f, tween(durationMs))
            previousKey = null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        val outgoing = previousKey
        if (outgoing != null) {
            Box(modifier = Modifier.fillMaxSize()) {
                content(outgoing)
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = fade.value },
        ) {
            content(currentKey)
        }
    }
}

@Composable
fun DitheredPlayerGradientBackground(
    primaryColor: Color,
    secondaryColor: Color,
    darkness: Float = 0.2f,
    animate: Boolean = true,
    modifier: Modifier = Modifier,
    audioEnergy: GradientAudioEnergy = GradientAudioEnergy(),
) {
    val transition = rememberInfiniteTransition(label = "blob_orbit")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = if (animate) (2f * Math.PI).toFloat() else 0f,
        animationSpec = infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Restart),
        label = "phase",
    )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslPlayerGradientCanvas(
            primary = primaryColor,
            secondary = secondaryColor,
            darkness = darkness,
            phase = phase,
            audioEnergy = audioEnergy,
            modifier = modifier,
        )
    } else {
        val bassScale = 1f + audioEnergy.bassPulse * 0.14f
        val midScale = 1f + audioEnergy.mid * 0.12f
        val highScale = 1f + audioEnergy.high * 0.10f
        val c0 = primaryColor.copy(alpha = (0.42f * (1f - darkness)).coerceIn(0f, 1f))
        val c1 = secondaryColor.copy(alpha = (0.30f * (1f - darkness)).coerceIn(0f, 1f))
        val c2 = primaryColor.copy(alpha = (0.24f * (1f - darkness)).coerceIn(0f, 1f))
        val c3 = lerp(primaryColor, secondaryColor, 0.5f).copy(alpha = (0.20f * (1f - darkness)).coerceIn(0f, 1f))
        val c4 = secondaryColor.copy(alpha = (0.18f * (1f - darkness)).coerceIn(0f, 1f))
        Canvas(modifier = modifier.fillMaxSize()) {
            drawRect(Color.Black)
            drawRect(
                Brush.radialGradient(
                    colors = listOf(c0, Color.Transparent),
                    center = Offset(size.width * (0.5f + 0.2f * cos(phase)), size.height * 0.25f),
                    radius = size.maxDimension * 0.65f * bassScale,
                )
            )
            drawRect(
                Brush.radialGradient(
                    colors = listOf(c1, Color.Transparent),
                    center = Offset(size.width * (0.35f - 0.18f * sin(phase)), size.height * 0.58f),
                    radius = size.maxDimension * 0.65f * midScale,
                )
            )
            drawRect(
                Brush.radialGradient(
                    colors = listOf(c2, Color.Transparent),
                    center = Offset(size.width * (0.72f + 0.12f * sin(phase * 0.7f)), size.height * 0.80f),
                    radius = size.maxDimension * 0.55f * bassScale,
                )
            )
            drawRect(
                Brush.radialGradient(
                    colors = listOf(c3, Color.Transparent),
                    center = Offset(size.width * (0.20f + 0.15f * cos(phase * 1.3f)), size.height * 0.16f),
                    radius = size.maxDimension * 0.48f * highScale,
                )
            )
            drawRect(
                Brush.radialGradient(
                    colors = listOf(c4, Color.Transparent),
                    center = Offset(size.width * (0.82f - 0.14f * cos(phase * 0.9f)), size.height * 0.42f),
                    radius = size.maxDimension * 0.50f * midScale,
                )
            )
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslAmbientCanvas(
    primary: Color,
    secondary: Color,
    timeSec: Float,
    darkness: Float,
    modifier: Modifier,
) {
    val shader = remember { RuntimeShader(AMBIENT_NOISE_AGSL) }
    val c0 = Color(0xFF060606)
    val c1 = lerp(c0, primary, 0.45f)
    val c2 = lerp(c0, secondary, 0.55f)
    val c3 = lerp(c0, primary, 0.70f)
    val c4 = lerp(c0, secondary, 0.35f)
    val c5 = lerp(c0, c4, 0.35f)

    Canvas(modifier = modifier.fillMaxSize()) {
        shader.setFloatUniform("uSize", size.width, size.height)
        shader.setFloatUniform("uTime", timeSec)
        shader.setFloatUniform("uGrain", 0.028f)
        fun setRgb(name: String, c: Color) = shader.setFloatUniform(name, c.red, c.green, c.blue)
        setRgb("uColor0", c0)
        setRgb("uColor1", c1)
        setRgb("uColor2", c2)
        setRgb("uColor3", c3)
        setRgb("uColor4", c4)
        setRgb("uColor5", c5)
        drawRect(ShaderBrush(shader))
        if (darkness > 0f) {
            drawRect(Color.Black.copy(alpha = darkness.coerceIn(0f, 0.9f)))
        }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslPlayerGradientCanvas(
    primary: Color,
    secondary: Color,
    darkness: Float,
    phase: Float,
    audioEnergy: GradientAudioEnergy,
    modifier: Modifier,
) {
    val shader = remember { RuntimeShader(PLAYER_GRADIENT_AGSL) }
    val blend = lerp(primary, secondary, 0.5f)
    val bassScale = 1f + audioEnergy.bassPulse * 0.16f
    val midScale = 1f + audioEnergy.mid * 0.14f
    val highScale = 1f + audioEnergy.high * 0.12f

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        shader.setFloatUniform("uSize", w, h)
        shader.setFloatUniform("uDarkness", darkness)
        shader.setFloatUniform("uBaseTop", 0.05f, 0.05f, 0.06f)
        shader.setFloatUniform("uBaseBottom", 0.01f, 0.01f, 0.01f)

        shader.setFloatUniform(
            "uBlob0PosRot",
            w * (0.50f + 0.20f * cos(phase)),
            h * (0.25f + 0.08f * sin(phase)),
            cos(0.3f),
            sin(0.3f),
        )
        shader.setFloatUniform("uBlob0InvR", 1f / (w * 0.70f * bassScale), 1f / (h * 0.45f * bassScale))
        shader.setFloatUniform("uBlob0Color", primary.red, primary.green, primary.blue, 0.55f + audioEnergy.bass * 0.10f)

        shader.setFloatUniform(
            "uBlob1PosRot",
            w * (0.35f - 0.18f * sin(phase)),
            h * (0.58f + 0.10f * cos(phase)),
            cos(-0.4f),
            sin(-0.4f),
        )
        shader.setFloatUniform("uBlob1InvR", 1f / (w * 0.75f * midScale), 1f / (h * 0.50f * midScale))
        shader.setFloatUniform("uBlob1Color", secondary.red, secondary.green, secondary.blue, 0.42f + audioEnergy.mid * 0.08f)

        shader.setFloatUniform(
            "uBlob2PosRot",
            w * (0.72f + 0.12f * sin(phase * 0.7f)),
            h * 0.82f,
            1f,
            0f,
        )
        shader.setFloatUniform("uBlob2InvR", 1f / (w * 0.65f * bassScale), 1f / (h * 0.40f * bassScale))
        shader.setFloatUniform("uBlob2Color", primary.red, primary.green, primary.blue, 0.28f)

        shader.setFloatUniform(
            "uBlob3PosRot",
            w * (0.20f + 0.14f * cos(phase * 1.3f)),
            h * (0.16f + 0.07f * sin(phase * 1.1f)),
            cos(0.6f),
            sin(0.6f),
        )
        shader.setFloatUniform("uBlob3InvR", 1f / (w * 0.55f * highScale), 1f / (h * 0.36f * highScale))
        shader.setFloatUniform("uBlob3Color", blend.red, blend.green, blend.blue, 0.30f + audioEnergy.high * 0.10f)

        shader.setFloatUniform(
            "uBlob4PosRot",
            w * (0.82f - 0.14f * cos(phase * 0.9f)),
            h * (0.44f - 0.09f * sin(phase * 0.8f)),
            cos(-0.55f),
            sin(-0.55f),
        )
        shader.setFloatUniform("uBlob4InvR", 1f / (w * 0.60f * midScale), 1f / (h * 0.42f * midScale))
        shader.setFloatUniform("uBlob4Color", secondary.red, secondary.green, secondary.blue, 0.24f)

        drawRect(ShaderBrush(shader))
    }
}

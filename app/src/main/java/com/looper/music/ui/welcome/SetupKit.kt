package com.looper.music.ui.welcome

import android.graphics.PathMeasure
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppRadius
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.theme.rememberReducedMotion
import com.looper.music.platform.TouchHaptics
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

val kSetupAccent: Color = AppColors.lime
val kSetupBg: Color = AppColors.grey0A
val kSetupCard: Color = Color(0xFF161615)
val kSetupInner: Color = AppColors.grey23
val kSetupLine: Color = Color(0xFF222222)
val kSetupMuted: Color = AppColors.grey4D

fun setupTitleStyle(): TextStyle = TextStyle(
    fontFamily = AppFonts.family(AppFonts.STACK_SANS_TEXT),
    fontSize = 40.sp,
    lineHeight = 42.sp,
    letterSpacing = (-0.8).sp,
    fontWeight = FontWeight.Normal,
    color = Color.White,
)

fun setupBody(
    size: Float = 16f,
    color: Color = kSetupMuted,
    weight: FontWeight = FontWeight.Medium,
    heightRatio: Float = 22f / 16f,
): TextStyle = TextStyle(
    fontFamily = AppFonts.family(AppFonts.DM_SANS),
    fontSize = size.sp,
    lineHeight = (size * heightRatio).sp,
    fontWeight = weight,
    letterSpacing = (-0.02f * size).sp,
    color = color,
)

private val kSetupGlows = listOf(
    Triple(0, 1, 0.0f),
    Triple(1, 0, 0.35f),
    Triple(2, 1, 0.7f),
)

/** Matches Flutter's `Curves.elasticOut` (`ElasticOutCurve(0.4)`). */
private val ElasticOutEasing = Easing { t ->
    when {
        t <= 0f -> 0f
        t >= 1f -> 1f
        else -> {
            val s = 0.4 / 4.0
            (2.0.pow(-10.0 * t) * sin((t - s) * (2.0 * PI) / 0.4) + 1.0).toFloat()
        }
    }
}

/**
 * Dark backdrop with three dim Looper-logo outlines; a soft grey light
 * travels along each one on a 9-second continuous loop.
 */
@Composable
fun SetupBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    val progress by if (reducedMotion) {
        remember { mutableFloatStateOf(0f) }
    } else {
        val transition = rememberInfiniteTransition(label = "setupBgFlow")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 9000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "flowProgress",
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(kSetupBg),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    if (size.isEmpty()) {
                        onDrawBehind {}
                    } else {
                        val s = max(size.width / 402f, size.height / 874f)
                        val dx = (size.width - 402f * s) / 2f
                        val strokeWidth = 10f * s
                        val stroke = Stroke(width = strokeWidth)
                        val paths = SetupLogoShapes.shapes.map { SetupLogoShapes.buildPath(it, s, dx) }
                        val outlineBrushes = SetupLogoShapes.spans.map { (top, bottom) ->
                            Brush.verticalGradient(
                                colors = listOf(AppColors.Grey14, Color(0xFF0E0E0E)),
                                startY = top * s,
                                endY = bottom * s,
                            )
                        }
                        val spots = kSetupGlows.map { (logo, part, phase) ->
                            val ridePath = paths[logo * 2 + part]
                            Triple(logo, PathMeasure(ridePath.asAndroidPath(), false), phase)
                        }
                        val radius = 86f * s

                        onDrawBehind {
                            paths.forEachIndexed { i, shape ->
                                clipPath(shape) {
                                    drawPath(
                                        path = shape,
                                        brush = outlineBrushes[i / 2],
                                        style = stroke,
                                    )
                                }
                            }

                            val pos = FloatArray(2)
                            for ((logo, measure, phase) in spots) {
                                val length = measure.length
                                if (length <= 0f) continue
                                val dist = ((progress + phase) % 1f) * length
                                measure.getPosTan(dist, pos, null)
                                val c = Offset(pos[0], pos[1])
                                val litBrush = Brush.radialGradient(
                                    0.0f to AppColors.Grey26,
                                    0.38f to Color(0xCC262626),
                                    1.0f to Color(0x00262626),
                                    center = c,
                                    radius = radius,
                                )
                                for (partIdx in 0..1) {
                                    val shape = paths[logo * 2 + partIdx]
                                    clipPath(shape) {
                                        drawPath(
                                            path = shape,
                                            brush = litBrush,
                                            style = stroke,
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
        )
        content()
    }
}

/**
 * One setup screen: step label, title, description, body, bottom bar.
 * Short bodies sit low on the screen like the design; [expand] lets a long
 * body (the genre/artist grid) take all the room left.
 */
@Composable
fun SetupPage(
    step: String? = null,
    title: String? = null,
    description: String? = null,
    expand: Boolean = false,
    bottom: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    body: @Composable () -> Unit,
) {
    val header: @Composable ColumnScope.() -> Unit = {
        if (title != null) {
            Text(
                text = title,
                style = setupTitleStyle(),
                modifier = Modifier.padding(horizontal = AppSpacing.s12),
            )
        }
        if (description != null) {
            Spacer(Modifier.height(AppSpacing.s4))
            Text(
                text = description,
                style = setupBody(),
                modifier = Modifier.padding(horizontal = AppSpacing.s12),
            )
        }
        if (title != null || description != null) {
            Spacer(Modifier.height(AppSpacing.s24))
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(start = AppSpacing.s21, end = AppSpacing.s21, bottom = AppSpacing.s20),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (step != null) {
                Text(
                    text = step,
                    style = setupBody(size = 13f, color = Color(0xFF333333)),
                )
            }
        }

        if (expand) {
            Spacer(Modifier.height(AppSpacing.s28))
            header()
            Box(modifier = Modifier.weight(1f)) {
                body()
            }
        } else {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                val viewportHeight = maxHeight
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = viewportHeight),
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    header()
                    body()
                }
            }
        }

        Spacer(Modifier.height(AppSpacing.s24))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = AppSpacing.s4),
        ) {
            bottom()
        }
    }
}

/**
 * Material Shared Axis X transition (500ms, slide + fade) between setup steps.
 */
@Composable
fun <T> SetupSwitcher(
    targetState: T,
    reverse: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val reducedMotion = rememberReducedMotion()
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            if (reducedMotion) {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else {
                val dir = if (reverse) -1 else 1
                val enter = slideInHorizontally(
                    animationSpec = tween(AppDurations.long2, easing = AppCurves.emphasized),
                    initialOffsetX = { fullWidth -> dir * (fullWidth / 4) },
                ) + fadeIn(
                    animationSpec = tween(AppDurations.long2, easing = AppCurves.emphasized),
                )
                val exit = slideOutHorizontally(
                    animationSpec = tween(AppDurations.long2, easing = AppCurves.emphasized),
                    targetOffsetX = { fullWidth -> -dir * (fullWidth / 4) },
                ) + fadeOut(
                    animationSpec = tween(AppDurations.medium1, easing = AppCurves.exit),
                )
                ContentTransform(enter, exit)
            }
        },
        label = "setupSwitcher",
    ) { state ->
        content(state)
    }
}

/** Soft press-scale (0.96x) with a light haptic. */
@Composable
fun SetupPressable(
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    val reducedMotion = rememberReducedMotion()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.96f else 1f,
        animationSpec = tween(
            durationMillis = if (reducedMotion) 0 else AppDurations.short3,
            easing = AppCurves.easeOut,
        ),
        label = "setupPressScale",
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                    ) {
                        TouchHaptics.light(view)
                        onClick()
                    }
                } else {
                    Modifier
                }
            ),
    ) {
        content()
    }
}

/** Rounded dark card holding rows, each its own inner card, 9dp apart. */
@Composable
fun SetupCard(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(AppSpacing.s11),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(AppRadius.xl))
            .background(kSetupCard)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.s9),
        content = content,
    )
}

@Composable
fun SetupRow(
    title: String,
    description: String? = null,
    subtitle: String? = description,
    icon: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = icon,
    trailing: (@Composable () -> Unit)? = null,
    filled: Boolean = true,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val bg by animateColorAsState(
        targetValue = if (filled) kSetupInner else kSetupInner.copy(alpha = 0f),
        animationSpec = tween(AppDurations.medium1, easing = AppCurves.standard),
        label = "setupRowFill",
    )

    SetupPressable(
        onClick = onClick,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(AppRadius.ml))
                .background(bg)
                .padding(horizontal = AppSpacing.s16, vertical = AppSpacing.s16),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (leading != null) {
                        leading()
                        Spacer(Modifier.width(AppSpacing.s8))
                    }
                    Text(
                        text = title,
                        style = setupBody(size = 15f, color = Color.White),
                    )
                }
                if (!subtitle.isNullOrBlank()) {
                    Spacer(Modifier.height(AppSpacing.s6))
                    Text(
                        text = subtitle,
                        style = setupBody(size = 13f, heightRatio = 15f / 13f),
                    )
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(AppSpacing.s24))
                trailing()
            }
        }
    }
}

@Composable
fun SetupCheck(
    checked: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    val bg by animateColorAsState(
        targetValue = if (checked) kSetupAccent else AppColors.Grey3A,
        animationSpec = tween(AppDurations.medium1, easing = AppCurves.standard),
        label = "setupCheckBg",
    )
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            tint = if (checked) Color.Black else AppColors.Grey1A,
            modifier = Modifier.size(size * 0.7f),
        )
    }
}

/** Round grey button (back arrow, language globe) + white pill action. */
@Composable
fun SetupBottomBar(
    label: String,
    onNext: (() -> Unit)?,
    onBack: (() -> Unit)? = null,
    skipLabel: String? = null,
    onSkip: (() -> Unit)? = null,
    leadingIcon: ImageVector = Icons.AutoMirrored.Rounded.ArrowBack,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            SetupPressable(onClick = onBack) {
                Box(
                    modifier = Modifier
                        .size(63.dp)
                        .clip(CircleShape)
                        .background(AppColors.White10),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(Modifier.width(AppSpacing.s9))
        }
        if (onSkip != null && skipLabel != null) {
            SetupPressable(onClick = onSkip) {
                Box(
                    modifier = Modifier
                        .height(63.dp)
                        .clip(RoundedCornerShape(31.5.dp))
                        .background(AppColors.White10)
                        .padding(horizontal = AppSpacing.s22),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = skipLabel,
                        style = setupBody(size = 16f, color = Color.White, heightRatio = 1f),
                    )
                }
            }
            Spacer(Modifier.width(AppSpacing.s9))
        }
        SetupPressable(
            onClick = onNext,
            modifier = Modifier.weight(1f),
        ) {
            val alpha by animateFloatAsState(
                targetValue = if (onNext == null) 0.4f else 1f,
                animationSpec = tween(AppDurations.short4),
                label = "setupNextAlpha",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(63.dp)
                    .alpha(alpha)
                    .clip(RoundedCornerShape(31.5.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = label,
                        style = setupBody(size = 18f, color = Color.Black, heightRatio = 1f),
                    )
                    Spacer(Modifier.width(AppSpacing.s8))
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SetupBottomBar(
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = AppSpacing.s20, vertical = AppSpacing.s16),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s12),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/**
 * 80.dp lime circle with `elasticOut` pop + 12s rotating 18-dash ring (96.dp).
 */
@Composable
fun SetupDoneBadge(
    modifier: Modifier = Modifier,
    size: Dp = 80.dp,
) {
    val reducedMotion = rememberReducedMotion()
    val popProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }

    LaunchedEffect(reducedMotion) {
        if (!reducedMotion) {
            popProgress.snapTo(0f)
            popProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = AppDurations.extraLong3, // 900ms
                    easing = LinearEasing,
                ),
            )
        } else {
            popProgress.snapTo(1f)
        }
    }

    val ringRotation by if (reducedMotion) {
        remember { mutableFloatStateOf(0f) }
    } else {
        val transition = rememberInfiniteTransition(label = "doneRing")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "ringRotation",
        )
    }

    val popFraction = popProgress.value.coerceIn(0f, 1f)
    val popScale = if (reducedMotion) 1f else ElasticOutEasing.transform(popFraction)

    Box(
        modifier = modifier.size(96.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(96.dp)
                .graphicsLayer {
                    alpha = popFraction
                    rotationZ = ringRotation
                },
        ) {
            val radius = this.size.minDimension / 2f - 1.dp.toPx()
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val dashCount = 18
            val stepRad = (2.0 * PI / dashCount).toFloat()
            val dashSpan = stepRad * 0.55f
            for (i in 0 until dashCount) {
                val startAngle = i * stepRad
                val endAngle = startAngle + dashSpan
                drawLine(
                    color = kSetupAccent,
                    start = Offset(
                        center.x + radius * cos(startAngle),
                        center.y + radius * sin(startAngle),
                    ),
                    end = Offset(
                        center.x + radius * cos(endAngle),
                        center.y + radius * sin(endAngle),
                    ),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        Box(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = popScale
                    scaleY = popScale
                }
                .clip(CircleShape)
                .background(kSetupAccent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Setup complete",
                tint = AppColors.Grey11,
                modifier = Modifier.size(46.dp),
            )
        }
    }
}

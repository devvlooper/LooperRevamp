package com.looper.music.ui.screens.home

import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.looper.music.R
import com.looper.music.core.theme.AppColors
import com.looper.music.core.theme.AppCurves
import com.looper.music.core.theme.AppDurations
import com.looper.music.core.theme.AppFonts
import com.looper.music.core.theme.AppSpacing
import com.looper.music.core.theme.LooperImageLoader
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import kotlin.math.roundToInt

/**
 * Pieces of the Home design (Figma "iPhone 17 - 617…621"), shared by the
 * hero, the local sections and the online shelves.
 */

/** Secondary text on Home: song artists, card subtitles, section labels. */
val kHomeGrey: Color = AppColors.Grey80

/** The pale pill / circle behind the hero's Play and dice buttons. */
val kHomeHeroButton: Color = AppColors.GreyE9
val kHomeHeroButtonInk: Color = AppColors.Grey1D

private const val LOGO_SVG =
    "<svg viewBox=\"32.9 74.7 18.2 12.6\" xmlns=\"http://www.w3.org/2000/svg\">" +
        "<path d=\"M33 80.9988C33 77.8122 33 76.2189 33.9135 75.5224C34.1596 75.3348 34.4415 75.1946 34.7436 75.1097C35.8651 74.7946 37.2321 75.7083 39.9662 77.5357C42.0776 78.947 43.1334 79.6526 43.3052 80.605C43.3523 80.8656 43.3523 81.132 43.3052 81.3927C43.1334 82.3451 42.0776 83.0507 39.9662 84.462C37.2321 86.2894 35.8651 87.2031 34.7436 86.8879C34.4415 86.803 34.1596 86.6629 33.9135 86.4752C33 85.7787 33 84.1854 33 80.9988Z\" fill=\"white\"/>" +
        "<path d=\"M43.7772 75.0103C44.843 74.8848 46.0909 75.9087 48.5868 77.9558C50.0305 79.1399 50.7528 79.7319 50.9347 80.4658C51.0218 80.8171 51.0218 81.1829 50.9347 81.5342C50.7528 82.2681 50.0305 82.8601 48.5868 84.0442C46.0909 86.0914 44.843 87.1152 43.7772 86.9897C43.2785 86.931 42.8111 86.7259 42.4395 86.403C41.9578 85.9844 41.7686 85.242 41.694 84.0216C43.3788 82.7404 44.2218 81.9792 44.2218 81.0014C44.2218 80.0234 43.3791 79.2616 41.694 77.9802C41.7686 76.7588 41.9576 76.0158 42.4395 75.597C42.8111 75.2741 43.2785 75.069 43.7772 75.0103Z\" fill=\"white\"/>" +
        "</svg>"

private const val SEARCH_SVG =
    "<svg viewBox=\"303.3 73.8 15.4 14.4\" xmlns=\"http://www.w3.org/2000/svg\">" +
        "<path d=\"M317.461 86.9999L314.691 84.2305\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\" stroke=\"white\" fill=\"none\"/>" +
        "<path d=\"M315.617 80.5389C315.617 83.5979 313.137 86.0778 310.078 86.0778C307.019 86.0778 304.539 83.5979 304.539 80.5389C304.539 77.4798 307.019 75 310.078 75C313.137 75 315.617 77.4798 315.617 80.5389Z\" stroke-width=\"2\" stroke-linecap=\"round\" stroke-linejoin=\"round\" stroke=\"white\" fill=\"none\"/>" +
        "</svg>"

private const val PROFILE_SVG =
    "<svg viewBox=\"351.5 73.5 15 15\" xmlns=\"http://www.w3.org/2000/svg\">" +
        "<path d=\"M355.667 76.8333C355.667 75.9493 356.018 75.1014 356.643 74.4763C357.268 73.8512 358.116 73.5 359 73.5C359.884 73.5 360.732 73.8512 361.357 74.4763C361.982 75.1014 362.333 75.9493 362.333 76.8333C362.333 77.7174 361.982 78.5652 361.357 79.1904C360.732 79.8155 359.884 80.1667 359 80.1667C358.116 80.1667 357.268 79.8155 356.643 79.1904C356.018 78.5652 355.667 77.7174 355.667 76.8333ZM355.667 81.8333C354.562 81.8333 353.502 82.2723 352.72 83.0537C351.939 83.8351 351.5 84.8949 351.5 86C351.5 86.663 351.763 87.2989 352.232 87.7678C352.701 88.2366 353.337 88.5 354 88.5H364C364.663 88.5 365.299 88.2366 365.768 87.7678C366.237 87.2989 366.5 86.663 366.5 86C366.5 84.8949 366.061 83.8351 365.28 83.0537C364.498 82.2723 363.438 81.8333 362.333 81.8333H355.667Z\" fill-rule=\"evenodd\" fill=\"white\"/>" +
        "</svg>"

private const val PLAY_SVG =
    "<svg viewBox=\"300 327.9 13 14.2\" xmlns=\"http://www.w3.org/2000/svg\">" +
        "<path d=\"M301.58 328.178C302.872 327.577 304.537 328.537 307.869 330.459C311.2 332.382 312.865 333.343 312.99 334.762C313.003 334.92 313.003 335.08 312.99 335.238C312.865 336.657 311.2 337.618 307.869 339.541C304.537 341.463 302.872 342.423 301.58 341.822C301.436 341.754 301.298 341.674 301.167 341.583C300 340.766 300 338.844 300 335C300 331.156 300 329.234 301.167 328.417C301.298 328.326 301.436 328.246 301.58 328.178Z\" fill=\"#1D1D1D\"/>" +
        "</svg>"

private const val DICE_SVG =
    "<svg viewBox=\"342.9 311.5 18.9 19\" xmlns=\"http://www.w3.org/2000/svg\">" +
        "<path d=\"M360.216 314.831L348.626 311.721C348.115 311.583 347.569 311.655 347.11 311.919C346.65 312.183 346.315 312.619 346.176 313.131L343.066 324.721C342.786 325.781 343.416 326.881 344.476 327.171L356.066 330.281C356.236 330.331 356.406 330.351 356.576 330.351C357.456 330.351 358.266 329.761 358.506 328.871L361.616 317.281C361.896 316.221 361.266 315.121 360.206 314.831H360.216ZM351.386 320.751C351.176 321.551 350.346 322.031 349.546 321.811C348.746 321.601 348.276 320.771 348.486 319.971C348.696 319.171 349.526 318.691 350.326 318.911C351.126 319.121 351.596 319.951 351.386 320.751ZM356.216 322.041C356.006 322.841 355.176 323.311 354.376 323.101C353.576 322.891 353.096 322.061 353.316 321.261C353.526 320.461 354.356 319.991 355.156 320.201C355.956 320.411 356.436 321.241 356.216 322.041Z\" fill=\"black\"/>" +
        "</svg>"

@Composable
private fun InlineSvgBox(
    key: String,
    svg: String,
    width: Dp,
    aspectRatio: Float,
    contentDescription: String? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val request = remember(key, svg) {
        ImageRequest.Builder(context)
            .data(ByteBuffer.wrap(svg.toByteArray(Charsets.UTF_8)))
            .memoryCacheKey(key)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = contentDescription,
        imageLoader = LooperImageLoader.get(context),
        contentScale = ContentScale.Fit,
        modifier = modifier.size(width = width, height = width / aspectRatio),
    )
}

object HomeIcons {
    @Composable
    fun Logo(width: Dp = 18.dp, contentDescription: String? = "Looper", modifier: Modifier = Modifier) {
        InlineSvgBox(
            key = "home_icon_logo",
            svg = LOGO_SVG,
            width = width,
            aspectRatio = 18.2f / 12.6f,
            contentDescription = contentDescription,
            modifier = modifier,
        )
    }

    @Composable
    fun Search(width: Dp = 15.dp, modifier: Modifier = Modifier) {
        InlineSvgBox(
            key = "home_icon_search",
            svg = SEARCH_SVG,
            width = width,
            aspectRatio = 15.4f / 14.4f,
            modifier = modifier,
        )
    }

    @Composable
    fun Profile(width: Dp = 15.dp, modifier: Modifier = Modifier) {
        InlineSvgBox(
            key = "home_icon_profile",
            svg = PROFILE_SVG,
            width = width,
            aspectRatio = 1f,
            modifier = modifier,
        )
    }

    @Composable
    fun Play(width: Dp = 13.dp, modifier: Modifier = Modifier) {
        InlineSvgBox(
            key = "home_icon_play",
            svg = PLAY_SVG,
            width = width,
            aspectRatio = 13f / 14.2f,
            modifier = modifier,
        )
    }

    @Composable
    fun Dice(width: Dp = 19.dp, modifier: Modifier = Modifier) {
        InlineSvgBox(
            key = "home_icon_dice",
            svg = DICE_SVG,
            width = width,
            aspectRatio = 18.9f / 19f,
            modifier = modifier,
        )
    }
}

/**
 * A round button: the 42dp 20%-black header buttons over the hero, and the
 * 41dp 10%-white play / arrow buttons beside section titles.
 */
@Composable
fun HomeRoundButton(
    onTap: (() -> Unit)?,
    modifier: Modifier = Modifier,
    size: Dp = 41.dp,
    color: Color = AppColors.White10,
    semanticLabel: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .size(size)
            .semantics {
                role = Role.Button
                if (semanticLabel != null) contentDescription = semanticLabel
            }
            .clip(CircleShape)
            .background(color)
            .then(if (onTap != null) Modifier.clickable(onClick = onTap) else Modifier),
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** The "View All →" pill beside section titles: 41dp, 10% white. */
@Composable
fun HomeViewAllPill(
    label: String,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(41.dp)
            .clip(CircleShape)
            .background(AppColors.White10)
            .clickable(onClick = onTap)
            .padding(horizontal = AppSpacing.s18),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = homeDisplay(
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
        Spacer(Modifier.width(AppSpacing.s4))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(16.dp),
        )
    }
}

/** Card and row text in the design: DM Sans at its regular weight, white titles over grey subtitles. */
@Composable
fun homeCardTitle(size: TextUnit = 16.sp): TextStyle {
    val assets = LocalContext.current.assets
    return remember(assets, size) {
        AppFonts.homeCardTitleStyle(assets = assets, fontSize = size, color = Color.White)
    }
}

@Composable
fun homeCardSub(size: TextUnit = 14.sp): TextStyle {
    val assets = LocalContext.current.assets
    return remember(assets, size) {
        AppFonts.homeCardSubStyle(assets = assets, fontSize = size, color = kHomeGrey)
    }
}

/** Headings, buttons and hero titles in the design: Stack Sans Text at delta 0. */
@Composable
fun homeDisplay(
    color: Color = Color.White,
    fontSize: TextUnit = 34.sp,
    fontWeight: FontWeight = FontWeight.Normal,
    height: TextUnit = TextUnit.Unspecified,
): TextStyle {
    val assets = LocalContext.current.assets
    return remember(assets, color, fontSize, fontWeight, height) {
        AppFonts.homeDisplayStyle(
            assets = assets,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            lineHeight = height,
        )
    }
}

private val forYouRegex = Regex("^(.+?)\\s+for you$", RegexOption.IGNORE_CASE)
private val whitespaceRegex = Regex("\\s+")

/**
 * A section title split the design's way: a grey label over a big title.
 * "Mixed for you" -> "Mixed" / "For You"; with [name] (an artist the shelf is about)
 * "More from Drake" -> "More From" / "Drake"; otherwise the first word is the label:
 * "Listen again" -> "Listen" / "Again". One word stays a plain title.
 */
fun splitShelfTitle(title: String, name: String? = null): Pair<String?, String> {
    val t = title.trim()
    val n = name?.trim()
    if (!n.isNullOrEmpty() && t.length > n.length) {
        val i = t.lowercase().lastIndexOf(n.lowercase())
        if (i >= 0) {
            val label = (t.substring(0, i) + t.substring(i + n.length)).trim()
            if (label.isNotEmpty()) {
                return titleCase(label) to t.substring(i, i + n.length)
            }
        }
    }
    val forYou = forYouRegex.find(t)
    if (forYou != null) return titleCase(forYou.groupValues[1]) to "For You"
    val words = t.split(whitespaceRegex)
    if (words.size < 2) return null to t
    val lead = if (words.first().lowercase() == "from" && words.size > 2) 2 else 1
    return titleCase(words.take(lead).joinToString(" ")) to
        titleCase(words.drop(lead).joinToString(" "))
}

private fun titleCase(s: String): String = s
    .split(' ')
    .joinToString(" ") { w ->
        if (w.isEmpty()) w else w[0].uppercaseChar() + w.substring(1)
    }

/** The small white play glyph in a 41dp section button. */
@Composable
fun HomeSectionPlayIcon(modifier: Modifier = Modifier) {
    Icon(
        imageVector = Icons.Rounded.PlayArrow,
        contentDescription = null,
        tint = Color.White,
        modifier = modifier.size(22.dp),
    )
}

/**
 * A section title as in the design: a bold title (20sp), or a grey
 * [label] over a larger title ("Picks" / "For You"), with [trailing]
 * buttons at the right.
 */
@Composable
fun HomeSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    padding: PaddingValues = PaddingValues(
        start = AppSpacing.s23,
        top = AppSpacing.s36,
        end = AppSpacing.s16,
        bottom = AppSpacing.s16,
    ),
) {
    val titleSize = if (label == null) 20.sp else 28.sp
    val titleLineHeight = (titleSize.value * if (label == null) 1.15f else 1.0f).sp
    Row(
        modifier = modifier
            .padding(padding),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (label != null) {
                Text(
                    text = label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = homeDisplay(
                        color = kHomeGrey,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        height = 15.sp,
                    ),
                )
            }
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = homeDisplay(
                    color = Color.White,
                    fontSize = titleSize,
                    fontWeight = FontWeight.Bold,
                    height = titleLineHeight,
                ),
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(AppSpacing.s12))
            trailing()
        }
    }
}

/** ← → buttons that page a horizontal row, as on "Discover New Artists". */
@Composable
fun HomeRowArrows(
    listState: LazyListState,
    extentPx: Float? = null,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val prevDesc = stringResource(R.string.previousLabel)
    val nextDesc = stringResource(R.string.nextLabel)

    fun page(dir: Int) {
        scope.launch {
            val layout = listState.layoutInfo
            val viewport = (layout.viewportEndOffset - layout.viewportStartOffset)
                .toFloat()
                .coerceAtLeast(1f)
            var delta = dir * viewport * 0.8f
            if (extentPx != null && extentPx > 0f) {
                val approxSteps = (delta / extentPx).roundToInt()
                val steps = if (approxSteps == 0) dir else approxSteps
                delta = steps * extentPx
            }
            listState.animateScrollBy(
                value = delta,
                animationSpec = tween(
                    durationMillis = AppDurations.medium4,
                    easing = AppCurves.standard,
                ),
            )
        }
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.s6),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HomeRoundButton(
            semanticLabel = prevDesc,
            onTap = { page(-1) },
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
        HomeRoundButton(
            semanticLabel = nextDesc,
            onTap = { page(1) },
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * Owns a [LazyListState] for [content]: lets a stateless row hand the
 * same state to its list and to its [HomeRowArrows].
 */
@Composable
fun ScrollControllerScope(
    content: @Composable (LazyListState) -> Unit,
) {
    val state = rememberLazyListState()
    content(state)
}

package id.yonbox.app.ui.screens

import android.content.Context
import android.graphics.Matrix
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.yonbox.app.BuildConfig
import id.yonbox.app.R
import id.yonbox.app.ui.components.YonboxBrandPaths
import id.yonbox.app.ui.components.YonboxVelocityBar
import id.yonbox.app.ui.theme.YonboxColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * 1:1 Port of the approved Remotion 60fps "Snake-Up-Into-Strip" Splash + Synced Stereo Audio SFX (`R.raw.yonbox_splash_sfx`):
 *   0.00s - 0.85s : Aerodynamic `Yx` entrance (`speed-swoosh` climbs diagonally like a snake + bouncy gamepad + tail speed lines)
 *   0.98s - 1.85s : Snake-Up-Into-Strip exit (tail climbs up the diagonal curve into top-right crest, shooting out as 3 sleek horizontal strips)
 *   1.23s - 2.25s : Seamless `Yx` -> `Yonbox` liquid horizontal morph + twin trailing speed streaks
 *   2.13s - 2.90s : Masked specular light sheen inside `Yonbox` letters + slanted electric-blue velocity bar + creator credit
 *   3.57s - 4.00s : Smooth zoom-fade exit
 */
@Composable
fun YonboxSplashScreen(
    isConsoleBoot: Boolean = false,
    bootStatusText: String = "",
    isBootReady: Boolean = true,
    onFinished: () -> Unit
) {
    val context = LocalContext.current
    val isDark = if (isConsoleBoot) true else MaterialTheme.colorScheme.background.red < 0.5f
    var minAnimDone by remember { mutableStateOf(false) }

    // Synced futuristic audio SFX (plays automatically unless ringer mode is strictly SILENT)
    val mediaPlayer = remember {
        runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am?.ringerMode == AudioManager.RINGER_MODE_SILENT) {
                null
            } else {
                MediaPlayer.create(context, R.raw.yonbox_splash_sfx)?.apply {
                    setVolume(0.88f, 0.88f)
                }
            }
        }.getOrNull()
    }

    DisposableEffect(mediaPlayer) {
        onDispose {
            runCatching {
                if (mediaPlayer?.isPlaying == true) mediaPlayer.stop()
                mediaPlayer?.release()
            }
        }
    }

    // Monogram (Yx) paths
    val monoY = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_LETTER_Y) }
    val monoX = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_LETTER_X) }
    val monoSwoosh = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_SPEED_SWOOSH) }
    val monoGamepadBody = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_GAMEPAD_BODY) }
    val monoGamepadDpad = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_GAMEPAD_DPAD) }
    val monoGamepadBtns = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_GAMEPAD_BUTTONS) }
    val monoLine5 = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_SPEED_LINE_5) }
    val monoLine6 = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_SPEED_LINE_6) }

    // Wordmark (Yonbox) paths
    val wordY = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_Y) }
    val wordO1 = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_O1) }
    val wordN = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_N) }
    val wordB = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_B) }
    val wordO2 = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_O2) }
    val wordX = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_X) }
    val wordSpeed1 = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_SPEED_1) }
    val wordSpeed2 = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_SPEED_2) }

    // Act 1 animatables (immediate Yx arrival at t=0 -> no blank frame)
    val yEnter = remember { Animatable(0.06f) }
    val xEnter = remember { Animatable(0f) }
    val snakeHead = remember { Animatable(0f) }
    val tailLinesIn = remember { Animatable(0f) }
    val gamepadIn = remember { Animatable(0f) }

    // Act 2A animatables (Snake-Up-Into-Strip exit)
    val tailLinesClimb = remember { Animatable(0f) }
    val snakeTail = remember { Animatable(0f) }
    val gamepadExit = remember { Animatable(0f) }
    val stripLaunch = remember { Animatable(0f) }

    // Act 2B animatables (Liquid Morph Yx -> Yonbox)
    val morph = remember { Animatable(0f) }
    val monoFadeOut = remember { Animatable(1f) }
    val wordAnchorsAlpha = remember { Animatable(0f) }
    val anchorSettle = remember { Animatable(0f) }
    val o1Spring = remember { Animatable(0f) }
    val nSpring = remember { Animatable(0f) }
    val bSpring = remember { Animatable(0f) }
    val o2Spring = remember { Animatable(0f) }
    val wordSpeedSpring = remember { Animatable(0f) }

    // Act 3 & 4 animatables
    val sheenAnim = remember { Animatable(0f) }
    val barReveal = remember { Animatable(0f) }
    val creatorReveal = remember { Animatable(0f) }
    val exitAnim = remember { Animatable(0f) }

    // Exact Bezier curves from Remotion YonboxSplash.tsx
    val snakeHeadEase = remember { CubicBezierEasing(0.2f, 0.9f, 0.25f, 1f) }
    val snakeTailEase = remember { CubicBezierEasing(0.42f, 0f, 0.18f, 1f) }
    val climbEase = remember { CubicBezierEasing(0.45f, 0f, 0.25f, 1f) }
    val stripEase = remember { CubicBezierEasing(0.28f, 0.04f, 0.16f, 1f) }
    val morphEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val accelEase = remember { CubicBezierEasing(0.42f, 0f, 1f, 1f) }

    LaunchedEffect(Unit) {
        runCatching { mediaPlayer?.start() }

        // Act 1: Yx + Snake-Up + Gamepad Pop (0..850ms)
        launch { yEnter.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 360f)) }
        launch {
            delay(83)
            xEnter.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 360f))
        }
        launch {
            delay(133)
            snakeHead.animateTo(1f, tween(534, easing = snakeHeadEase))
        }
        launch {
            delay(233)
            tailLinesIn.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = 400f))
        }
        launch {
            delay(433)
            gamepadIn.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 420f))
        }

        // Act 2A: Snake-Up-Into-Strip Exit (967..1833ms)
        launch {
            delay(967)
            tailLinesClimb.animateTo(1f, tween(400, easing = climbEase))
        }
        launch {
            delay(1000)
            snakeTail.animateTo(1f, tween(567, easing = snakeTailEase))
        }
        launch {
            delay(1200)
            gamepadExit.animateTo(1f, tween(233, easing = accelEase))
        }
        launch {
            delay(1133)
            stripLaunch.animateTo(1f, tween(700, easing = stripEase))
        }

        // Act 2B: Yx -> Yonbox Liquid Horizontal Morph (1233..2200ms)
        launch {
            delay(1233)
            morph.animateTo(1f, tween(800, easing = morphEase))
        }
        launch {
            delay(1300)
            monoFadeOut.animateTo(0f, tween(333, easing = FastOutSlowInEasing))
        }
        launch {
            delay(1300)
            anchorSettle.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 330f))
        }
        launch {
            delay(1333)
            wordAnchorsAlpha.animateTo(1f, tween(367, easing = morphEase))
        }
        launch {
            delay(1400)
            o1Spring.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 380f))
        }
        launch {
            delay(1450)
            nSpring.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 380f))
        }
        launch {
            delay(1500)
            bSpring.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 380f))
        }
        launch {
            delay(1550)
            o2Spring.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = 380f))
        }
        launch {
            delay(1700)
            wordSpeedSpring.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 440f))
        }

        // Act 3: Masked Glossy Sheen + Velocity Bar + Creator Credit
        launch {
            delay(2033)
            barReveal.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 340f))
        }
        launch {
            delay(2133)
            sheenAnim.animateTo(1f, tween(634, easing = FastOutSlowInEasing))
        }
        launch {
            delay(2300)
            creatorReveal.animateTo(1f, tween(533, easing = morphEase))
        }

        // Act 4: Hold & Smooth Zoom-Fade Exit (~4.0s exact audio sync; Console Boot waits until ADB ready)
        delay(if (isConsoleBoot) 3150L else 3567L)
        minAnimDone = true
    }

    LaunchedEffect(minAnimDone, isBootReady) {
        if (minAnimDone && isBootReady) {
            exitAnim.animateTo(1f, tween(433, easing = FastOutSlowInEasing))
            onFinished()
        }
    }

    val bgColor = if (isDark) YonboxColors.BrandNavy else YonboxColors.NeutralWhite
    val letterColor = if (isDark) YonboxColors.NeutralWhite else YonboxColors.BrandNavy
    val blueColor = YonboxColors.BrandBlue
    val brightBlue = YonboxColors.BrandBlueBright
    val iceBlue = Color(0xFF93C5FD)
    val mutedColor = if (isDark) Color(0xFF98A7D1) else YonboxColors.Slate

    val overallAlpha = (1f - exitAnim.value).coerceIn(0f, 1f)
    val overallScale = 1f + exitAnim.value * 0.045f

    // Reusable matrix & mask path for letter-clipped glossy sheen
    val matrix = remember { Matrix() }
    val rawMaskAndroid = remember { android.graphics.Path() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .alpha(overallAlpha)
            .scale(overallScale)
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (isConsoleBoot) 142.dp else 210.dp)
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val m = morph.value.coerceIn(0f, 1f)

                val monoTargetW = (size.width * 0.62f).coerceAtMost(242.dp.toPx())
                val monoScale = monoTargetW / YonboxBrandPaths.MONO_WIDTH
                val monoOx = cx - (YonboxBrandPaths.MONO_WIDTH * monoScale) / 2f
                val monoOy = cy - (YonboxBrandPaths.MONO_HEIGHT * monoScale) / 2f

                val wordTargetW = (size.width * 0.94f).coerceAtMost(336.dp.toPx())
                val wordScale = wordTargetW / YonboxBrandPaths.WORD_WIDTH
                val wordOx = cx - (YonboxBrandPaths.WORD_WIDTH * wordScale) / 2f
                val wordOy = cy - (YonboxBrandPaths.WORD_HEIGHT * wordScale) / 2f

                // Exact screen-space travel from Monogram Y/X to Wordmark Y/X
                val monoYScreenX = monoOx + 315f * monoScale
                val wordYScreenX = wordOx + 205f * wordScale
                val yMorphTravelPx = wordYScreenX - monoYScreenX

                val monoXScreenX = monoOx + 632f * monoScale
                val wordXScreenX = wordOx + 1415f * wordScale
                val xMorphTravelPx = wordXScreenX - monoXScreenX

                val crestProgress = snakeTail.value.coerceIn(0f, 1f)
                val crestFlash = sin(crestProgress * Math.PI).toFloat()

                // 1. Ambient Electric-Blue Velocity Aura
                val auraAlpha = (if (isDark) 0.25f else 0.11f) + crestFlash * (if (isDark) 0.14f else 0.06f)
                val auraR = size.width * (0.42f + m * 0.12f) + crestFlash * 22.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            blueColor.copy(alpha = auraAlpha),
                            brightBlue.copy(alpha = auraAlpha * 0.28f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = auraR
                    ),
                    radius = auraR,
                    center = Offset(cx, cy)
                )

                // === ACT 1 -> ACT 2A: Yx MONOGRAM LETTERS ===
                val monoAlpha = monoFadeOut.value.coerceIn(0f, 1f)
                if (monoAlpha > 0.01f) {
                    val ye = yEnter.value
                    if (ye > 0.01f) {
                        val dx = (1f - ye) * -42.dp.toPx() + yMorphTravelPx * m
                        val dy = (1f - ye) * -14.dp.toPx()
                        val sc = monoScale * (1f - m * 0.12f)
                        val yA = (ye * 1.4f).coerceIn(0f, 1f) * monoAlpha
                        withTransform({
                            translate(left = monoOx + dx, top = monoOy + dy)
                            scale(sc, sc, pivot = Offset.Zero)
                            translate(left = YonboxBrandPaths.MONO_OFFSET_X, top = YonboxBrandPaths.MONO_OFFSET_Y)
                        }) {
                            drawPath(monoY, color = letterColor.copy(alpha = yA))
                        }
                    }

                    val xe = xEnter.value
                    if (xe > 0.01f) {
                        val dx = (1f - xe) * 42.dp.toPx() + xMorphTravelPx * m
                        val dy = (1f - xe) * 14.dp.toPx()
                        val sc = monoScale * (1f - m * 0.12f)
                        val xA = (xe * 1.4f).coerceIn(0f, 1f) * monoAlpha
                        val xCol = lerpColor(letterColor, blueColor, (m / 0.45f).coerceIn(0f, 1f))
                        withTransform({
                            translate(left = monoOx + dx, top = monoOy + dy)
                            scale(sc, sc, pivot = Offset.Zero)
                            translate(left = YonboxBrandPaths.MONO_OFFSET_X, top = YonboxBrandPaths.MONO_OFFSET_Y)
                        }) {
                            drawPath(monoX, color = xCol.copy(alpha = xA))
                        }
                    }
                }

                // === ACT 1 -> ACT 2A: BLUE SNAKE SWOOSH (climbs UP along its diagonal curve!) ===
                val diagStart = -620f
                val diagEnd = 640f
                val diagSpan = diagEnd - diagStart
                val clipLeftX = diagStart + snakeTail.value.coerceIn(0f, 1f) * diagSpan
                val clipRightX = diagStart + snakeHead.value.coerceIn(0f, 1f) * diagSpan
                val clipWidth = (clipRightX - clipLeftX).coerceAtLeast(0f)

                withTransform({
                    translate(left = monoOx, top = monoOy)
                    scale(monoScale, monoScale, pivot = Offset.Zero)
                }) {
                    // Dual-end -27deg rotated snake trim mask
                    if (clipWidth > 2f) {
                        val trimPath = buildSnakeTrimPath(
                            left = clipLeftX,
                            top = -500f,
                            right = clipRightX,
                            bottom = 1000f
                        )
                        val swooshCol = lerpColor(blueColor, brightBlue, crestFlash)
                        clipPath(trimPath) {
                            withTransform({
                                translate(left = YonboxBrandPaths.MONO_OFFSET_X, top = YonboxBrandPaths.MONO_OFFSET_Y)
                            }) {
                                drawPath(monoSwoosh, color = swooshCol)
                            }
                        }
                    }

                    // Twin bottom-left speed lines climb diagonally UP into the snake's tail
                    val tlClimb = tailLinesClimb.value.coerceIn(0f, 1f)
                    val tlIn = tailLinesIn.value
                    if (tlClimb < 0.99f && tlIn > 0.01f) {
                        val lineAlpha = (tlIn * 1.4f).coerceIn(0f, 1f) * (1f - tlClimb)
                        val lineDx = (1f - tlIn) * -120f + tlClimb * 420f
                        val lineDy = -tlClimb * 215f
                        withTransform({
                            translate(
                                left = YonboxBrandPaths.MONO_OFFSET_X + lineDx,
                                top = YonboxBrandPaths.MONO_OFFSET_Y + lineDy
                            )
                        }) {
                            drawPath(monoLine5, color = blueColor.copy(alpha = lineAlpha))
                            drawPath(monoLine6, color = blueColor.copy(alpha = lineAlpha))
                        }
                    }

                    // Gamepad pops in, then shrinks/dissolves smoothly into blue crest spark
                    val gpIn = gamepadIn.value
                    val gpEx = gamepadExit.value.coerceIn(0f, 1f)
                    val gpAlpha = (gpIn * 1.4f).coerceIn(0f, 1f) * (1f - gpEx)
                    if (gpAlpha > 0.01f) {
                        val gpScaleBase = 0.45f + 0.55f * gpIn
                        val gpSx = gpScaleBase * (1f - gpEx * 0.45f)
                        val gpSy = gpScaleBase * (1f - gpEx * 0.72f)
                        val pivX = 950f + YonboxBrandPaths.MONO_OFFSET_X
                        val pivY = 442f + YonboxBrandPaths.MONO_OFFSET_Y
                        withTransform({
                            translate(left = gpEx * 70f, top = 0f)
                            scale(gpSx, gpSy, pivot = Offset(pivX, pivY))
                            translate(left = YonboxBrandPaths.MONO_OFFSET_X, top = YonboxBrandPaths.MONO_OFFSET_Y)
                        }) {
                            drawPath(monoGamepadBody, color = YonboxColors.NeutralWhite.copy(alpha = gpAlpha))
                            drawPath(monoGamepadDpad, color = YonboxColors.BrandNavy.copy(alpha = gpAlpha))
                            drawPath(monoGamepadBtns, color = blueColor.copy(alpha = gpAlpha))
                        }
                    }
                }

                // === ACT 2A FINALE: 3 SLEEK HORIZONTAL STRIPS SHOOTING RIGHT FROM THE CREST! ===
                val stLaunch = stripLaunch.value.coerceIn(0f, 1f)
                if (stLaunch in 0.01f..0.99f) {
                    val crestX = monoOx + (950f + YonboxBrandPaths.MONO_OFFSET_X) * monoScale
                    val crestY = monoOy + (440f + YonboxBrandPaths.MONO_OFFSET_Y) * monoScale
                    val specs = listOf(
                        StripSpec(dyDp = -1f, maxLenDp = 170f, baseHDp = 9.5f, endHDp = 2.4f, delay = 0.00f, speed = 1.00f, op = 1.00f),
                        StripSpec(dyDp = -11f, maxLenDp = 110f, baseHDp = 4.0f, endHDp = 1.2f, delay = 0.08f, speed = 1.15f, op = 0.80f),
                        StripSpec(dyDp = 10f, maxLenDp = 130f, baseHDp = 4.5f, endHDp = 1.4f, delay = 0.05f, speed = 1.08f, op = 0.85f)
                    )
                    specs.forEach { sp ->
                        val t = ((stLaunch - sp.delay) / (1f - sp.delay)).coerceIn(0f, 1f)
                        if (t > 0f) {
                            val headX = crestX - 18.dp.toPx() + t.pow(1.3f) * (size.width * 0.72f) * sp.speed
                            val curLen = sp.maxLenDp.dp.toPx() *
                                sin((t * 1.1f).coerceAtMost(1f) * Math.PI * 0.72).toFloat() *
                                (1f - t * 0.35f)
                            val tailX = headX - curLen.coerceAtLeast(6.dp.toPx())
                            val h = (sp.baseHDp + (sp.endHDp - sp.baseHDp) * t).dp.toPx()
                            val slant = h * 1.8f
                            val yMid = crestY + sp.dyDp.dp.toPx() - t * 3.dp.toPx()
                            val fade = (1f - ((t - 0.62f) / 0.38f).coerceAtLeast(0f)) * sp.op
                            val stripPath = Path().apply {
                                moveTo(tailX, yMid + h * 0.25f)
                                lineTo(tailX + slant * 0.9f, yMid - h * 0.25f)
                                lineTo(headX + slant, yMid - h * 0.5f)
                                lineTo(headX, yMid + h * 0.5f)
                                close()
                            }
                            drawPath(
                                path = stripPath,
                                brush = Brush.horizontalGradient(
                                    colors = listOf(Color.Transparent, blueColor.copy(alpha = fade), brightBlue.copy(alpha = fade), iceBlue.copy(alpha = fade)),
                                    startX = tailX,
                                    endX = headX + slant
                                )
                            )
                        }
                    }
                }

                // === ACT 2B: PIXEL-PERFECT YONBOX SVG WORDMARK ===
                val wAlpha = wordAnchorsAlpha.value.coerceIn(0f, 1f)
                if (wAlpha > 0.01f || o1Spring.value > 0.01f) {
                    val aSettle = anchorSettle.value
                    drawWordGlyph(wordY, false, wordOx, wordOy, wordScale, (1f - aSettle) * 200f, 0.78f + 0.22f * aSettle, 205f, 185f, letterColor.copy(alpha = wAlpha))
                    drawWordGlyph(wordO1, false, wordOx, wordOy, wordScale, (1f - o1Spring.value) * -135f, 0.78f + 0.22f * o1Spring.value, 402f, 205f, letterColor.copy(alpha = (o1Spring.value * 1.4f).coerceIn(0f, 1f)))
                    drawWordGlyph(wordN, false, wordOx, wordOy, wordScale, (1f - nSpring.value) * -125f, 0.78f + 0.22f * nSpring.value, 655f, 205f, letterColor.copy(alpha = (nSpring.value * 1.4f).coerceIn(0f, 1f)))
                    drawWordGlyph(wordB, true, wordOx, wordOy, wordScale, (1f - bSpring.value) * -115f, 0.78f + 0.22f * bSpring.value, 911f, 185f, letterColor.copy(alpha = (bSpring.value * 1.4f).coerceIn(0f, 1f)))
                    drawWordGlyph(wordO2, true, wordOx, wordOy, wordScale, (1f - o2Spring.value) * -105f, 0.78f + 0.22f * o2Spring.value, 1180f, 205f, letterColor.copy(alpha = (o2Spring.value * 1.4f).coerceIn(0f, 1f)))
                    drawWordGlyph(wordX, true, wordOx, wordOy, wordScale, (1f - aSettle) * -230f, 0.78f + 0.22f * aSettle, 1415f, 215f, blueColor.copy(alpha = wAlpha))

                    val wsp = wordSpeedSpring.value
                    if (wsp > 0.01f) {
                        val wspAlpha = (wsp * 1.4f).coerceIn(0f, 1f)
                        drawWordGlyph(wordSpeed1, true, wordOx, wordOy, wordScale, (1f - wsp) * -160f, 0.78f + 0.22f * wsp, 1600f, 200f, blueColor.copy(alpha = wspAlpha))
                        drawWordGlyph(wordSpeed2, true, wordOx, wordOy, wordScale, (1f - wsp) * -210f, 0.78f + 0.22f * wsp, 1600f, 240f, blueColor.copy(alpha = wspAlpha))
                    }

                    // Act 3: Masked Specular Glossy Sheen sweeping ONLY inside the Yonbox letters!
                    val sh = sheenAnim.value
                    if (sh in 0.01f..0.99f) {
                        rawMaskAndroid.reset()
                        matrix.reset()
                        matrix.postTranslate(YonboxBrandPaths.WORD_OFFSET_X, YonboxBrandPaths.WORD_OFFSET_Y)
                        matrix.postScale(wordScale, wordScale)
                        matrix.postTranslate(wordOx, wordOy)
                        rawMaskAndroid.addPath(wordY.asAndroidPath(), matrix)
                        rawMaskAndroid.addPath(wordO1.asAndroidPath(), matrix)
                        rawMaskAndroid.addPath(wordN.asAndroidPath(), matrix)

                        matrix.reset()
                        matrix.postTranslate(YonboxBrandPaths.WORD_OFFSET_X + YonboxBrandPaths.WORD_RIGHT_GROUP_DX, YonboxBrandPaths.WORD_OFFSET_Y)
                        matrix.postScale(wordScale, wordScale)
                        matrix.postTranslate(wordOx, wordOy)
                        rawMaskAndroid.addPath(wordB.asAndroidPath(), matrix)
                        rawMaskAndroid.addPath(wordO2.asAndroidPath(), matrix)
                        rawMaskAndroid.addPath(wordX.asAndroidPath(), matrix)
                        rawMaskAndroid.addPath(wordSpeed1.asAndroidPath(), matrix)
                        rawMaskAndroid.addPath(wordSpeed2.asAndroidPath(), matrix)

                        val wordClip = rawMaskAndroid.asComposePath().apply {
                            fillType = PathFillType.EvenOdd
                        }

                        val shProgress = -0.25f + sh * 1.50f
                        val sheenX = wordOx + shProgress * wordTargetW
                        val sheenW = 54.dp.toPx()
                        val slant = 24.dp.toPx()
                        val wordTop = wordOy - 8.dp.toPx()
                        val wordBottom = wordOy + YonboxBrandPaths.WORD_HEIGHT * wordScale + 8.dp.toPx()

                        val sheenPath = Path().apply {
                            moveTo(sheenX + slant, wordTop)
                            lineTo(sheenX + sheenW + slant, wordTop)
                            lineTo(sheenX + sheenW, wordBottom)
                            lineTo(sheenX, wordBottom)
                            close()
                        }

                        clipPath(wordClip) {
                            drawPath(
                                path = sheenPath,
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = if (isDark) 0.65f else 0.78f),
                                        iceBlue.copy(alpha = 0.45f),
                                        Color.Transparent
                                    ),
                                    startX = sheenX,
                                    endX = sheenX + sheenW + slant
                                )
                            )
                        }
                    }
                }
            }

            if (isConsoleBoot) {
                val badgeAlpha = barReveal.value.coerceIn(0f, 1f)
                val dynamicSpacing = (7.5f - badgeAlpha * 3.5f).sp
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = YonboxColors.BrandBlue.copy(alpha = 0.22f),
                    border = BorderStroke(1.2.dp, YonboxColors.BrandBlueBright.copy(alpha = 0.75f)),
                    modifier = Modifier
                        .alpha(badgeAlpha)
                        .offset(y = ((1f - badgeAlpha) * 10f).dp)
                ) {
                    Text(
                        text = "CONSOLE",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = dynamicSpacing,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
            } else {
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Official Slanted Electric-Blue Velocity Loading Bar
            Box(
                modifier = Modifier
                    .alpha(barReveal.value.coerceIn(0f, 1f))
                    .offset(y = ((1f - barReveal.value) * 8f).dp)
            ) {
                YonboxVelocityBar(width = if (isConsoleBoot) 220.dp else 172.dp, height = 7.dp)
            }

            if (isConsoleBoot && bootStatusText.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = bootStatusText,
                    fontSize = 12.sp,
                    color = Color(0xFFB7C7EA),
                    modifier = Modifier.alpha(barReveal.value.coerceIn(0f, 1f))
                )
            }
        }

        // Bottom Creator Signature (shown cleanly in portrait splash; kept ultra-minimal in landscape console boot)
        if (!isConsoleBoot) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 36.dp)
                    .alpha(creatorReveal.value.coerceIn(0f, 1f))
                    .offset(y = ((1f - creatorReveal.value) * 8f).dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Crafted by",
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                    color = mutedColor
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Karisyono",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp,
                    color = letterColor
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "@kryn.yon  ·  v${BuildConfig.VERSION_NAME}",
                    fontSize = 11.sp,
                    color = mutedColor
                )
            }
        }
    }
}

private data class StripSpec(
    val dyDp: Float,
    val maxLenDp: Float,
    val baseHDp: Float,
    val endHDp: Float,
    val delay: Float,
    val speed: Float,
    val op: Float
)

private fun buildSnakeTrimPath(left: Float, top: Float, right: Float, bottom: Float): Path {
    val rad = Math.toRadians(-27.0)
    val cos = cos(rad).toFloat()
    val sin = sin(rad).toFloat()
    fun xform(x: Float, y: Float): Pair<Float, Float> =
        (520f + x * cos - y * sin) to (245f + x * sin + y * cos)
    val (x1, y1) = xform(left, top)
    val (x2, y2) = xform(right, top)
    val (x3, y3) = xform(right, bottom)
    val (x4, y4) = xform(left, bottom)
    return Path().apply {
        moveTo(x1, y1)
        lineTo(x2, y2)
        lineTo(x3, y3)
        lineTo(x4, y4)
        close()
    }
}

private fun DrawScope.drawWordGlyph(
    path: Path,
    rightGroup: Boolean,
    wordOx: Float,
    wordOy: Float,
    wordScale: Float,
    offsetXUnits: Float,
    popScale: Float,
    centerXUnits: Float,
    centerYUnits: Float,
    color: Color
) {
    withTransform({
        translate(left = wordOx, top = wordOy)
        scale(wordScale, wordScale, pivot = Offset.Zero)
        if (offsetXUnits != 0f) {
            translate(left = offsetXUnits, top = 0f)
        }
        if (popScale != 1f) {
            scale(popScale, popScale, pivot = Offset(centerXUnits, centerYUnits))
        }
        translate(
            left = YonboxBrandPaths.WORD_OFFSET_X + (if (rightGroup) YonboxBrandPaths.WORD_RIGHT_GROUP_DX else 0f),
            top = YonboxBrandPaths.WORD_OFFSET_Y
        )
    }) {
        drawPath(path = path, color = color)
    }
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * t,
        green = start.green + (end.green - start.green) * t,
        blue = start.blue + (end.blue - start.blue) * t,
        alpha = start.alpha + (end.alpha - start.alpha) * t
    )
}

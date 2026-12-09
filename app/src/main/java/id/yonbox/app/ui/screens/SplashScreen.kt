package id.yonbox.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.yonbox.app.BuildConfig
import id.yonbox.app.ui.components.YonboxBrandPaths
import id.yonbox.app.ui.components.YonboxVelocityBar
import id.yonbox.app.ui.theme.YonboxColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Choreographed ~4.05s Yonbox Branding Kit v2 Splash Animation:
 *   Act 1 (0.00s - 1.20s): Instant `Yx` arrival (zero blank screen) + diagonal speed-swoosh sweep + gamepad pop
 *   Act 2 (1.22s - 2.35s): Blue `speed-swoosh` + gamepad ROCKETS OFF TO THE RIGHT with motion-blur velocity trails,
 *                          triggering a seamless horizontal morph where `Yx` widens into pixel-perfect `Yonbox`
 *                          (`Y` slides left, `x` slides right & turns Electric Blue, `o-n-b-o` unfold in the wake)
 *   Act 3 (2.15s - 3.60s): Twin blue speed streaks lock behind `x` + glossy light sheen sweeps across `Yonbox`
 *                          + official slanted velocity bar & creator signature fade in
 *   Act 4 (3.65s - 4.05s): Smooth zoom-fade exit straight into Permainan
 */
@Composable
fun YonboxSplashScreen(
    onFinished: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.red < 0.5f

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

    // Act 1 animatables (start immediately at t=0ms so there is never a blank white flash)
    val haloAnim = remember { Animatable(0.35f) }
    val introStreaks = remember { Animatable(0f) }
    val yEnter = remember { Animatable(0.05f) }
    val xEnter = remember { Animatable(0f) }
    val swooshSweep = remember { Animatable(0f) }
    val monoSpeedLines = remember { Animatable(0f) }
    val gamepadPop = remember { Animatable(0f) }

    // Act 2 animatables (blue swoosh rockets right + Yx expands into Yonbox)
    val swooshLaunch = remember { Animatable(0f) }
    val expandAnim = remember { Animatable(0f) }
    val morphWave = remember { Animatable(0f) }
    val wordSpeedAnim = remember { Animatable(0f) }
    val sheenAnim = remember { Animatable(0f) }

    // Act 3 & 4 animatables
    val barReveal = remember { Animatable(0f) }
    val creatorAnim = remember { Animatable(0f) }
    val exitAnim = remember { Animatable(0f) }

    val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val velocityOut = remember { CubicBezierEasing(0.16f, 1f, 0.3f, 1f) }
    val rocketAccel = remember { CubicBezierEasing(0.35f, 0f, 0.15f, 1f) }

    LaunchedEffect(Unit) {
        // Act 1: Instant Yx high-speed entrance
        launch { haloAnim.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
        launch { introStreaks.animateTo(1f, tween(850, easing = velocityOut)) }
        launch {
            yEnter.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMedium))
        }
        launch {
            delay(90)
            xEnter.animateTo(1f, spring(dampingRatio = 0.74f, stiffness = Spring.StiffnessMedium))
        }
        launch {
            delay(200)
            swooshSweep.animateTo(1f, tween(560, easing = velocityOut))
        }
        launch {
            delay(380)
            monoSpeedLines.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium))
        }
        launch {
            delay(520)
            gamepadPop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
        }

        // Act 2: Blue speed-swoosh launches violently to the RIGHT -> triggers Yx -> Yonbox morph!
        launch {
            delay(1240)
            swooshLaunch.animateTo(1f, tween(680, easing = rocketAccel))
        }
        launch {
            delay(1280)
            morphWave.animateTo(1f, tween(760, easing = velocityOut))
        }
        launch {
            delay(1340)
            expandAnim.animateTo(1f, tween(900, easing = smoothOut))
        }
        launch {
            delay(1960)
            wordSpeedAnim.animateTo(1f, spring(dampingRatio = 0.64f, stiffness = Spring.StiffnessMedium))
        }
        launch {
            delay(2180)
            sheenAnim.animateTo(1f, tween(650, easing = smoothOut))
        }

        // Act 3: Velocity bar & creator credit
        launch {
            delay(2300)
            barReveal.animateTo(1f, tween(520, easing = smoothOut))
        }
        launch {
            delay(2520)
            creatorAnim.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
        }

        // Act 4: Hold & smooth zoom-fade exit (~4.05s total)
        delay(3650)
        exitAnim.animateTo(1f, tween(400, easing = FastOutSlowInEasing))
        onFinished()
    }

    val bgColor = if (isDark) YonboxColors.BrandNavy else YonboxColors.NeutralWhite
    val letterColor = if (isDark) YonboxColors.NeutralWhite else YonboxColors.BrandNavy
    val blueColor = YonboxColors.BrandBlue
    val brightBlue = Color(0xFF4D8DFF)
    val iceGlow = if (isDark) Color(0xFF93C5FD) else Color(0xFF3B82F6)
    val mutedColor = if (isDark) Color(0xFF98A7D1) else YonboxColors.Slate

    val overallAlpha = (1f - exitAnim.value).coerceIn(0f, 1f)
    val overallScale = 1f + exitAnim.value * 0.05f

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
                    .height(210.dp)
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val exp = expandAnim.value.coerceIn(0f, 1f)
                val launch = swooshLaunch.value.coerceIn(0f, 1f)

                // 1. Ambient Electric-Blue Velocity Aura
                val haloRadius = size.width * (0.34f + exp * 0.14f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            blueColor.copy(alpha = (if (isDark) 0.28f else 0.11f) * haloAnim.value),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy),
                        radius = haloRadius
                    ),
                    radius = haloRadius,
                    center = Offset(cx, cy)
                )

                // 2. Act 1 Intro Kinetic Speed Streaks
                val st1 = introStreaks.value
                if (st1 in 0.01f..0.99f) {
                    val streakFade = (1f - st1) * (if (isDark) 0.48f else 0.28f)
                    val streaks = listOf(
                        Triple(-0.30f, 0.22f, 3.0.dp.toPx()),
                        Triple(-0.10f, 0.34f, 2.0.dp.toPx()),
                        Triple(0.12f, 0.26f, 3.6.dp.toPx()),
                        Triple(0.28f, 0.18f, 2.0.dp.toPx())
                    )
                    streaks.forEachIndexed { idx, (yFrac, lenFrac, thickness) ->
                        val shift = (-0.52f + st1 * 1.42f) * size.width
                        val yPos = cy + yFrac * size.height
                        val len = size.width * lenFrac
                        val xStart = cx + shift - len / 2f - idx * 12f
                        drawSlantedStreak(
                            x = xStart,
                            y = yPos,
                            length = len,
                            thickness = thickness,
                            color = (if (idx % 2 == 0) blueColor else brightBlue).copy(alpha = streakFade)
                        )
                    }
                }

                // 3. Act 2 Horizontal Sonic Shockwave & Velocity Ribbons flying RIGHT in the wake of the blue swoosh
                val wave = morphWave.value
                if (wave in 0.01f..0.99f) {
                    val waveFade = ((1f - wave) * (if (isDark) 0.78f else 0.55f)).coerceIn(0f, 1f)
                    val lanes = listOf(
                        Triple(-34f, 0.42f, 2.4f),
                        Triple(-14f, 0.62f, 3.8f),
                        Triple(6f, 0.74f, 4.4f),
                        Triple(24f, 0.52f, 2.8f),
                        Triple(40f, 0.36f, 2.0f)
                    )
                    lanes.forEachIndexed { i, (dyDp, lenFrac, hDp) ->
                        val travelX = (-0.28f + wave * 1.45f) * size.width
                        val len = size.width * lenFrac * (1f - wave * 0.35f)
                        val yPos = cy + dyDp.dp.toPx() * 0.6f
                        drawSlantedStreak(
                            x = cx + travelX - len * 0.65f,
                            y = yPos,
                            length = len,
                            thickness = hDp.dp.toPx(),
                            color = (if (i == 2) iceGlow else if (i % 2 == 0) blueColor else brightBlue)
                                .copy(alpha = waveFade * (if (i == 2) 1f else 0.78f))
                        )
                    }
                }

                // Exact Monogram & Wordmark base transforms
                val monoTargetW = (size.width * 0.62f).coerceAtMost(242.dp.toPx())
                val monoScale = monoTargetW / YonboxBrandPaths.MONO_WIDTH
                val monoOx = cx - (YonboxBrandPaths.MONO_WIDTH * monoScale) / 2f
                val monoOy = cy - (YonboxBrandPaths.MONO_HEIGHT * monoScale) / 2f

                val wordTargetW = (size.width * 0.94f).coerceAtMost(336.dp.toPx())
                val wordScale = wordTargetW / YonboxBrandPaths.WORD_WIDTH
                val wordOx = cx - (YonboxBrandPaths.WORD_WIDTH * wordScale) / 2f
                val wordOy = cy - (YonboxBrandPaths.WORD_HEIGHT * wordScale) / 2f

                // Exact distance from Monogram Y/X centers to Wordmark Y/X centers on screen!
                val monoYCenterScreenX = monoOx + (315f * monoScale)
                val wordYCenterScreenX = wordOx + (205f * wordScale)
                val yTravelPx = wordYCenterScreenX - monoYCenterScreenX // glides cleanly LEFT

                val monoXCenterScreenX = monoOx + (632f * monoScale)
                val wordXCenterScreenX = wordOx + (1415f * wordScale)
                val xTravelPx = wordXCenterScreenX - monoXCenterScreenX // glides cleanly RIGHT

                // === ACT 1 -> ACT 2A: Yx MONOGRAM ===
                val monoLetterAlpha = (1f - ((exp - 0.08f) / 0.36f).coerceIn(0f, 1f))
                if (monoLetterAlpha > 0.01f) {
                    // Monogram Y enters from top-left, then glides directly into Wordmark Y's exact slot
                    val yp = yEnter.value
                    if (yp > 0.01f) {
                        val enterDx = (1f - yp) * -38.dp.toPx()
                        val enterDy = (1f - yp) * -14.dp.toPx()
                        val yAlpha = yp.coerceIn(0f, 1f) * monoLetterAlpha
                        val yScaleMorph = 1f - exp * 0.14f
                        withTransform({
                            translate(left = monoOx + enterDx + yTravelPx * exp, top = monoOy + enterDy)
                            scale(monoScale * yScaleMorph, monoScale * yScaleMorph, pivot = Offset.Zero)
                            translate(left = YonboxBrandPaths.MONO_OFFSET_X, top = YonboxBrandPaths.MONO_OFFSET_Y)
                        }) {
                            drawPath(monoY, color = letterColor.copy(alpha = yAlpha))
                        }
                    }

                    // Monogram X enters from bottom-right, shifts Electric Blue & glides directly into Wordmark X's exact slot
                    val xp = xEnter.value
                    if (xp > 0.01f) {
                        val enterDx = (1f - xp) * 38.dp.toPx()
                        val enterDy = (1f - xp) * 14.dp.toPx()
                        val xAlpha = xp.coerceIn(0f, 1f) * monoLetterAlpha
                        val xColor = lerpColor(letterColor, blueColor, (exp * 2.4f).coerceIn(0f, 1f))
                        val xScaleMorph = 1f - exp * 0.14f
                        withTransform({
                            translate(left = monoOx + enterDx + xTravelPx * exp, top = monoOy + enterDy)
                            scale(monoScale * xScaleMorph, monoScale * xScaleMorph, pivot = Offset.Zero)
                            translate(left = YonboxBrandPaths.MONO_OFFSET_X, top = YonboxBrandPaths.MONO_OFFSET_Y)
                        }) {
                            drawPath(monoX, color = xColor.copy(alpha = xAlpha))
                        }
                    }
                }

                // === BLUE SPEED SWOOSH + GAMEPAD + TWIN LINES: ROCKETS OUT TO THE RIGHT! ===
                val swooshAlpha = (1f - ((launch - 0.55f) / 0.45f).coerceIn(0f, 1f))
                if (swooshAlpha > 0.01f) {
                    val rocketDx = launch * size.width * 1.18f
                    val rocketStretchX = 1f + launch * 0.36f
                    val sw = swooshSweep.value.coerceIn(0f, 1f)

                    // Motion-blur ghost trails behind the launching blue swoosh!
                    if (launch in 0.04f..0.95f) {
                        val ghosts = listOf(0.12f to 0.34f, 0.24f to 0.16f)
                        ghosts.forEach { (lag, gAlpha) ->
                            val ghostDx = (launch - lag).coerceAtLeast(0f) * size.width * 1.18f
                            withTransform({
                                translate(left = monoOx + ghostDx, top = monoOy)
                                scale(monoScale * rocketStretchX, monoScale, pivot = Offset.Zero)
                                translate(left = YonboxBrandPaths.MONO_OFFSET_X, top = YonboxBrandPaths.MONO_OFFSET_Y)
                            }) {
                                drawPath(monoSwoosh, color = brightBlue.copy(alpha = gAlpha * swooshAlpha))
                                drawPath(monoLine5, color = brightBlue.copy(alpha = gAlpha * swooshAlpha))
                                drawPath(monoLine6, color = brightBlue.copy(alpha = gAlpha * swooshAlpha))
                            }
                        }
                    }

                    // Primary Blue Speed Swoosh (sweeps in during Act 1, then rockets right during Act 2)
                    if (sw > 0.01f) {
                        withTransform({
                            translate(left = monoOx + rocketDx, top = monoOy)
                            scale(monoScale * rocketStretchX, monoScale, pivot = Offset.Zero)
                        }) {
                            clipRect(
                                left = 0f,
                                top = 0f,
                                right = YonboxBrandPaths.MONO_WIDTH * sw,
                                bottom = YonboxBrandPaths.MONO_HEIGHT
                            ) {
                                withTransform({
                                    translate(left = YonboxBrandPaths.MONO_OFFSET_X, top = YonboxBrandPaths.MONO_OFFSET_Y)
                                }) {
                                    drawPath(monoSwoosh, color = blueColor.copy(alpha = swooshAlpha))
                                }
                            }
                        }
                    }

                    // Twin trailing speed lines also rocket right with the swoosh
                    val sl = monoSpeedLines.value
                    if (sl > 0.01f) {
                        val enterLineDx = (1f - sl) * -32.dp.toPx()
                        val slAlpha = sl.coerceIn(0f, 1f) * swooshAlpha
                        withTransform({
                            translate(left = monoOx + enterLineDx + rocketDx * 1.08f, top = monoOy)
                            scale(monoScale * rocketStretchX, monoScale, pivot = Offset.Zero)
                            translate(left = YonboxBrandPaths.MONO_OFFSET_X, top = YonboxBrandPaths.MONO_OFFSET_Y)
                        }) {
                            drawPath(monoLine5, color = blueColor.copy(alpha = slAlpha))
                            drawPath(monoLine6, color = blueColor.copy(alpha = slAlpha))
                        }
                    }

                    // Gamepad pops in cleanly and launches out to the right riding on the swoosh!
                    val gp = gamepadPop.value
                    if (gp > 0.01f) {
                        val gpAlpha = gp.coerceIn(0f, 1f) * swooshAlpha
                        val gpScale = 0.45f + 0.55f * gp
                        val pivotX = monoOx + rocketDx + (950f + YonboxBrandPaths.MONO_OFFSET_X) * monoScale * rocketStretchX
                        val pivotY = monoOy + (442f + YonboxBrandPaths.MONO_OFFSET_Y) * monoScale
                        withTransform({
                            scale(gpScale, gpScale, pivot = Offset(pivotX, pivotY))
                            translate(left = monoOx + rocketDx, top = monoOy)
                            scale(monoScale * rocketStretchX, monoScale, pivot = Offset.Zero)
                            translate(left = YonboxBrandPaths.MONO_OFFSET_X, top = YonboxBrandPaths.MONO_OFFSET_Y)
                        }) {
                            drawPath(monoGamepadBody, color = YonboxColors.NeutralWhite.copy(alpha = gpAlpha))
                            drawPath(monoGamepadDpad, color = YonboxColors.BrandNavy.copy(alpha = gpAlpha))
                            drawPath(monoGamepadBtns, color = blueColor.copy(alpha = gpAlpha))
                        }
                    }
                }

                // === ACT 2B: YONBOX SVG WORDMARK (100% EXACT SVG KERNING — ZERO OVERLAP!) ===
                if (exp > 0.12f) {
                    val anchorP = ((exp - 0.12f) / 0.52f).coerceIn(0f, 1f)
                    val anchorEase = smoothOut.transform(anchorP)

                    // Left anchor: `Y` slides smoothly from slightly right (+220 units) into exact slot (0f)
                    drawWordGlyph(
                        path = wordY,
                        rightGroup = false,
                        wordOx = wordOx,
                        wordOy = wordOy,
                        wordScale = wordScale,
                        offsetXUnits = (1f - anchorEase) * 220f,
                        popScale = 0.92f + 0.08f * anchorEase,
                        centerXUnits = 205f,
                        centerYUnits = 185f,
                        color = letterColor.copy(alpha = anchorP)
                    )

                    // Middle letters unfold left-to-right in a crisp kinetic wave right behind the racing swoosh!
                    val o1P = ((exp - 0.22f) / 0.40f).coerceIn(0f, 1f)
                    val nP = ((exp - 0.30f) / 0.40f).coerceIn(0f, 1f)
                    val bP = ((exp - 0.38f) / 0.40f).coerceIn(0f, 1f)
                    val o2P = ((exp - 0.46f) / 0.40f).coerceIn(0f, 1f)

                    if (o1P > 0.01f) {
                        val e = smoothOut.transform(o1P)
                        drawWordGlyph(
                            path = wordO1,
                            rightGroup = false,
                            wordOx = wordOx,
                            wordOy = wordOy,
                            wordScale = wordScale,
                            offsetXUnits = (1f - e) * -130f,
                            popScale = 0.78f + 0.22f * e,
                            centerXUnits = 402f,
                            centerYUnits = 205f,
                            color = letterColor.copy(alpha = o1P)
                        )
                    }

                    if (nP > 0.01f) {
                        val e = smoothOut.transform(nP)
                        drawWordGlyph(
                            path = wordN,
                            rightGroup = false,
                            wordOx = wordOx,
                            wordOy = wordOy,
                            wordScale = wordScale,
                            offsetXUnits = (1f - e) * -120f,
                            popScale = 0.78f + 0.22f * e,
                            centerXUnits = 655f,
                            centerYUnits = 205f,
                            color = letterColor.copy(alpha = nP)
                        )
                    }

                    if (bP > 0.01f) {
                        val e = smoothOut.transform(bP)
                        drawWordGlyph(
                            path = wordB,
                            rightGroup = true,
                            wordOx = wordOx,
                            wordOy = wordOy,
                            wordScale = wordScale,
                            offsetXUnits = (1f - e) * -110f,
                            popScale = 0.78f + 0.22f * e,
                            centerXUnits = 911f,
                            centerYUnits = 185f,
                            color = letterColor.copy(alpha = bP)
                        )
                    }

                    if (o2P > 0.01f) {
                        val e = smoothOut.transform(o2P)
                        drawWordGlyph(
                            path = wordO2,
                            rightGroup = true,
                            wordOx = wordOx,
                            wordOy = wordOy,
                            wordScale = wordScale,
                            offsetXUnits = (1f - e) * -100f,
                            popScale = 0.78f + 0.22f * e,
                            centerXUnits = 1180f,
                            centerYUnits = 205f,
                            color = letterColor.copy(alpha = o2P)
                        )
                    }

                    // Right anchor: Electric-Blue `x` glides smoothly from slightly left (-260 units) into exact slot (0f)
                    drawWordGlyph(
                        path = wordX,
                        rightGroup = true,
                        wordOx = wordOx,
                        wordOy = wordOy,
                        wordScale = wordScale,
                        offsetXUnits = (1f - anchorEase) * -260f,
                        popScale = 0.92f + 0.08f * anchorEase,
                        centerXUnits = 1415f,
                        centerYUnits = 215f,
                        color = blueColor.copy(alpha = anchorP)
                    )

                    // Twin trailing speed streaks shoot sharply out behind `x`
                    val wsp = wordSpeedAnim.value
                    if (wsp > 0.01f) {
                        val wspAlpha = wsp.coerceIn(0f, 1f)
                        val streakSlide = (1f - wsp) * -140f
                        drawWordGlyph(
                            path = wordSpeed1,
                            rightGroup = true,
                            wordOx = wordOx,
                            wordOy = wordOy,
                            wordScale = wordScale,
                            offsetXUnits = streakSlide,
                            popScale = 1f,
                            centerXUnits = 1600f,
                            centerYUnits = 200f,
                            color = blueColor.copy(alpha = wspAlpha)
                        )
                        drawWordGlyph(
                            path = wordSpeed2,
                            rightGroup = true,
                            wordOx = wordOx,
                            wordOy = wordOy,
                            wordScale = wordScale,
                            offsetXUnits = streakSlide * 1.25f,
                            popScale = 1f,
                            centerXUnits = 1600f,
                            centerYUnits = 240f,
                            color = blueColor.copy(alpha = wspAlpha)
                        )
                    }

                    // Act 3 Glossy Electric-Blue Sheen Flash sweeping across completed "Yonbox"
                    val sh = sheenAnim.value
                    if (sh in 0.01f..0.99f) {
                        val sheenX = wordOx - 40.dp.toPx() + sh * (wordTargetW + 80.dp.toPx())
                        val sheenW = 46.dp.toPx()
                        val sheenH = YonboxBrandPaths.WORD_HEIGHT * wordScale * 1.15f
                        val sheenTop = cy - sheenH / 2f
                        val sheenAlpha = (kotlin.math.sin(sh * Math.PI).toFloat() * (if (isDark) 0.42f else 0.30f)).coerceIn(0f, 1f)
                        val slant = 24.dp.toPx()
                        val sheenPath = Path().apply {
                            moveTo(sheenX + slant, sheenTop)
                            lineTo(sheenX + sheenW + slant, sheenTop)
                            lineTo(sheenX + sheenW, sheenTop + sheenH)
                            lineTo(sheenX, sheenTop + sheenH)
                            close()
                        }
                        drawPath(
                            path = sheenPath,
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, iceGlow.copy(alpha = sheenAlpha), Color.Transparent),
                                startX = sheenX,
                                endX = sheenX + sheenW + slant
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Official Slanted Electric-Blue Velocity Loading Bar
            Box(
                modifier = Modifier
                    .alpha(barReveal.value.coerceIn(0f, 1f))
                    .offset(y = ((1f - barReveal.value) * 8f).dp)
            ) {
                YonboxVelocityBar(width = 172.dp, height = 7.dp)
            }
        }

        // Bottom Creator Signature
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 36.dp)
                .alpha(creatorAnim.value.coerceIn(0f, 1f))
                .offset(y = ((1f - creatorAnim.value) * 8f).dp),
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

/**
 * Draws a single Yonbox wordmark glyph with guaranteed exact `wordmark_dark.svg` kerning:
 * `wordScale` ALWAYS uses `pivot = Offset.Zero`, and any animation scale is applied in SVG units
 * around the glyph's own center `(centerXUnits, centerYUnits)` — zero drift or overlap!
 */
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

private fun DrawScope.drawSlantedStreak(
    x: Float,
    y: Float,
    length: Float,
    thickness: Float,
    color: Color
) {
    val slant = thickness * 2.4f
    val p = Path().apply {
        moveTo(x + slant, y)
        lineTo(x + length + slant, y)
        lineTo(x + length, y + thickness)
        lineTo(x, y + thickness)
        close()
    }
    drawPath(path = p, color = color)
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

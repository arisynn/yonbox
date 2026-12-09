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
 * Choreographed ~4.1s Yonbox Branding Kit v2 Splash Animation:
 *   Act 1 (0.00s - 1.35s): High-speed `Yx` monogram slams in (Y + X + diagonal speed-swoosh sweep + gamepad pop + speed lines)
 *   Act 2 (1.45s - 2.40s): `Yx` splits & expands horizontally into the full `Yonbox` SVG wordmark while `o-n-b-o` unfold from the center gap and twin electric-blue speed streaks fire behind `x`
 *   Act 3 (2.40s - 3.65s): Official slanted electric-blue velocity loading bar charges cleanly below + Creator signature fades in
 *   Act 4 (3.70s - 4.10s): Smooth zoom-fade exit into Permainan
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

    // Act 1 animatables (Yx assembly)
    val haloAnim = remember { Animatable(0f) }
    val introStreaks = remember { Animatable(0f) }
    val yEnter = remember { Animatable(0f) }
    val xEnter = remember { Animatable(0f) }
    val swooshSweep = remember { Animatable(0f) }
    val gamepadPop = remember { Animatable(0f) }
    val monoSpeedLines = remember { Animatable(0f) }

    // Act 2 animatables (Yx -> Yonbox horizontal morph + velocity burst)
    val expandAnim = remember { Animatable(0f) }
    val morphBurst = remember { Animatable(0f) }
    val wordSpeedAnim = remember { Animatable(0f) }

    // Act 3 & 4 animatables (velocity bar + creator + exit)
    val barReveal = remember { Animatable(0f) }
    val creatorAnim = remember { Animatable(0f) }
    val exitAnim = remember { Animatable(0f) }

    val smoothOut = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val velocityEase = remember { CubicBezierEasing(0.16f, 1f, 0.3f, 1f) }

    LaunchedEffect(Unit) {
        // Act 1: Yx high-speed entrance
        launch { haloAnim.animateTo(1f, tween(850, easing = FastOutSlowInEasing)) }
        launch { introStreaks.animateTo(1f, tween(950, easing = velocityEase)) }
        launch {
            delay(100)
            yEnter.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
        }
        launch {
            delay(200)
            xEnter.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
        }
        launch {
            delay(360)
            swooshSweep.animateTo(1f, tween(600, easing = velocityEase))
        }
        launch {
            delay(540)
            monoSpeedLines.animateTo(1f, spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium))
        }
        launch {
            delay(680)
            gamepadPop.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow))
        }

        // Act 2: Yx expands horizontally into Yonbox with velocity burst
        launch {
            delay(1480)
            morphBurst.animateTo(1f, tween(780, easing = velocityEase))
        }
        launch {
            delay(1520)
            expandAnim.animateTo(1f, tween(860, easing = smoothOut))
        }
        launch {
            delay(2040)
            wordSpeedAnim.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium))
        }

        // Act 3: Velocity bar + creator credit
        launch {
            delay(2320)
            barReveal.animateTo(1f, tween(520, easing = smoothOut))
        }
        launch {
            delay(2560)
            creatorAnim.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        }

        // Act 4: Hold & smooth zoom-fade exit (~4.1s total)
        delay(3680)
        exitAnim.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        onFinished()
    }

    val bgColor = if (isDark) YonboxColors.BrandNavy else YonboxColors.NeutralWhite
    val letterColor = if (isDark) YonboxColors.NeutralWhite else YonboxColors.BrandNavy
    val blueColor = YonboxColors.BrandBlue
    val brightBlue = Color(0xFF4D8DFF)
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
            // Main Hero Motion Canvas: Yx -> Speed Morph -> Yonbox
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val exp = expandAnim.value.coerceIn(0f, 1f)

                // 1. Ambient Electric-Blue Velocity Aura
                if (haloAnim.value > 0f) {
                    val haloRadius = size.width * (0.34f + exp * 0.14f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                blueColor.copy(alpha = (if (isDark) 0.28f else 0.12f) * haloAnim.value),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = haloRadius
                        ),
                        radius = haloRadius,
                        center = Offset(cx, cy)
                    )
                }

                // 2. Act 1 Diagonal Kinetic Speed Streaks behind Yx
                val st1 = introStreaks.value
                if (st1 in 0.01f..0.99f) {
                    val streakFade = (1f - st1) * (if (isDark) 0.45f else 0.3f)
                    val streaks = listOf(
                        Triple(-0.34f, 0.22f, 3.2.dp.toPx()),
                        Triple(-0.14f, 0.36f, 2.0.dp.toPx()),
                        Triple(0.10f, 0.28f, 4.0.dp.toPx()),
                        Triple(0.28f, 0.18f, 2.2.dp.toPx())
                    )
                    streaks.forEachIndexed { idx, (yFrac, lenFrac, thickness) ->
                        val shift = (-0.55f + st1 * 1.45f) * size.width
                        val yPos = cy + yFrac * size.height
                        val len = size.width * lenFrac
                        val xStart = cx + shift - len / 2f - idx * 14f
                        val p = Path().apply {
                            moveTo(xStart + thickness * 2.2f, yPos)
                            lineTo(xStart + len + thickness * 2.2f, yPos)
                            lineTo(xStart + len, yPos + thickness)
                            lineTo(xStart, yPos + thickness)
                            close()
                        }
                        drawPath(
                            path = p,
                            color = (if (idx % 2 == 0) blueColor else brightBlue).copy(alpha = streakFade)
                        )
                    }
                }

                // 3. Act 2 Horizontal Velocity Burst Lines as Yx expands into Yonbox
                val burst = morphBurst.value
                if (burst in 0.01f..0.99f) {
                    val burstAlpha = ((1f - burst) * (if (isDark) 0.72f else 0.48f)).coerceIn(0f, 1f)
                    val lanes = listOf(-46f, -22f, 4f, 28f, 48f)
                    lanes.forEachIndexed { i, dyPx ->
                        val dir = if (i % 2 == 0) 1f else -1f
                        val travel = burst * size.width * 0.52f * dir
                        val segW = size.width * (0.28f - burst * 0.16f).coerceAtLeast(0.05f)
                        val h = (if (i == 2) 3.4f else 2.2f).dp.toPx()
                        val slant = h * 2.6f
                        val x0 = cx + travel - segW / 2f
                        val y0 = cy + dyPx.dp.toPx() * 0.55f
                        val streakPath = Path().apply {
                            moveTo(x0 + slant, y0)
                            lineTo(x0 + segW + slant, y0)
                            lineTo(x0 + segW, y0 + h)
                            lineTo(x0, y0 + h)
                            close()
                        }
                        drawPath(
                            path = streakPath,
                            color = (if (i % 2 == 0) blueColor else brightBlue).copy(alpha = burstAlpha)
                        )
                    }
                }

                // === ACT 1 -> ACT 2A: Yx MONOGRAM (splits outward as expandAnim rises) ===
                val monoTargetW = (size.width * 0.62f).coerceAtMost(245.dp.toPx())
                val monoScale = monoTargetW / YonboxBrandPaths.MONO_WIDTH
                val monoOx = cx - (YonboxBrandPaths.MONO_WIDTH * monoScale) / 2f
                val monoOy = cy - (YonboxBrandPaths.MONO_HEIGHT * monoScale) / 2f

                // Wordmark target scale & origin (used to compute exact morph targets for Y and X!)
                val wordTargetW = (size.width * 0.94f).coerceAtMost(336.dp.toPx())
                val wordScale = wordTargetW / YonboxBrandPaths.WORD_WIDTH
                val wordOx = cx - (YonboxBrandPaths.WORD_WIDTH * wordScale) / 2f
                val wordOy = cy - (YonboxBrandPaths.WORD_HEIGHT * wordScale) / 2f

                // Distance Y and X travel outward as Yx widens into Yonbox
                val splitSpread = (wordTargetW - monoTargetW) * 0.56f * exp

                // Fade monogram letters seamlessly during morph window (0.12..0.52)
                val monoLetterAlpha = (1f - ((exp - 0.10f) / 0.40f).coerceIn(0f, 1f))
                // Swoosh & gamepad dissolve faster into speed burst (0.00..0.34)
                val monoAccessoryAlpha = (1f - (exp / 0.34f).coerceIn(0f, 1f))

                if (monoLetterAlpha > 0.01f) {
                    // Letter Y (enters from top-left, then glides LEFT into Yonbox's Y)
                    val yp = yEnter.value
                    if (yp > 0.01f) {
                        val enterDx = (1f - yp) * -42.dp.toPx()
                        val enterDy = (1f - yp) * -18.dp.toPx()
                        val yAlpha = yp.coerceIn(0f, 1f) * monoLetterAlpha
                        withTransform({
                            translate(left = monoOx + enterDx - splitSpread, top = monoOy + enterDy)
                            scale(monoScale, monoScale, pivot = Offset.Zero)
                            translate(left = YonboxBrandPaths.MONO_OFFSET_X, top = YonboxBrandPaths.MONO_OFFSET_Y)
                        }) {
                            drawPath(monoY, color = letterColor.copy(alpha = yAlpha))
                        }
                    }

                    // Letter X (enters from bottom-right, then glides RIGHT into Yonbox's blue X)
                    val xp = xEnter.value
                    if (xp > 0.01f) {
                        val enterDx = (1f - xp) * 42.dp.toPx()
                        val enterDy = (1f - xp) * 18.dp.toPx()
                        val xAlpha = xp.coerceIn(0f, 1f) * monoLetterAlpha
                        // Subtle blue color shift right as X starts moving into Yonbox's blue X!
                        val xColor = lerpColor(letterColor, blueColor, (exp * 2.2f).coerceIn(0f, 1f))
                        withTransform({
                            translate(left = monoOx + enterDx + splitSpread, top = monoOy + enterDy)
                            scale(monoScale, monoScale, pivot = Offset.Zero)
                            translate(left = YonboxBrandPaths.MONO_OFFSET_X, top = YonboxBrandPaths.MONO_OFFSET_Y)
                        }) {
                            drawPath(monoX, color = xColor.copy(alpha = xAlpha))
                        }
                    }
                }

                if (monoAccessoryAlpha > 0.01f) {
                    // Speed Swoosh diagonal/horizontal reveal sweep
                    val sw = swooshSweep.value.coerceIn(0f, 1f)
                    if (sw > 0.01f) {
                        val liftY = -exp * 22.dp.toPx()
                        val boostX = exp * 28.dp.toPx()
                        withTransform({
                            translate(left = monoOx + boostX, top = monoOy + liftY)
                            scale(monoScale, monoScale, pivot = Offset.Zero)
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
                                    drawPath(monoSwoosh, color = blueColor.copy(alpha = monoAccessoryAlpha))
                                }
                            }
                        }
                    }

                    // Twin trailing speed lines bottom-left
                    val sl = monoSpeedLines.value
                    if (sl > 0.01f) {
                        val lineDx = (1f - sl) * -36.dp.toPx() - exp * 48.dp.toPx()
                        val slAlpha = sl.coerceIn(0f, 1f) * monoAccessoryAlpha
                        withTransform({
                            translate(left = monoOx + lineDx, top = monoOy)
                            scale(monoScale, monoScale, pivot = Offset.Zero)
                            translate(left = YonboxBrandPaths.MONO_OFFSET_X, top = YonboxBrandPaths.MONO_OFFSET_Y)
                        }) {
                            drawPath(monoLine5, color = blueColor.copy(alpha = slAlpha))
                            drawPath(monoLine6, color = blueColor.copy(alpha = slAlpha))
                        }
                    }

                    // Gamepad pops into the swoosh cradle with snappy spring
                    val gp = gamepadPop.value
                    if (gp > 0.01f) {
                        val gpAlpha = gp.coerceIn(0f, 1f) * monoAccessoryAlpha
                        val gpScale = 0.45f + 0.55f * gp
                        val liftY = -exp * 26.dp.toPx()
                        val pivotX = monoOx + (950f + YonboxBrandPaths.MONO_OFFSET_X) * monoScale
                        val pivotY = monoOy + (442f + YonboxBrandPaths.MONO_OFFSET_Y) * monoScale + liftY
                        withTransform({
                            scale(gpScale, gpScale, pivot = Offset(pivotX, pivotY))
                            translate(left = monoOx, top = monoOy + liftY)
                            scale(monoScale, monoScale, pivot = Offset.Zero)
                            translate(left = YonboxBrandPaths.MONO_OFFSET_X, top = YonboxBrandPaths.MONO_OFFSET_Y)
                        }) {
                            drawPath(monoGamepadBody, color = YonboxColors.NeutralWhite.copy(alpha = gpAlpha))
                            drawPath(monoGamepadDpad, color = YonboxColors.BrandNavy.copy(alpha = gpAlpha))
                            drawPath(monoGamepadBtns, color = blueColor.copy(alpha = gpAlpha))
                        }
                    }
                }

                // === ACT 2B: YONBOX SVG WORDMARK EXPANDING OUT OF Yx ===
                if (exp > 0.14f) {
                    // Outer anchors Y (left) & X (right) glide from narrow Yx width out to full Yonbox width
                    val anchorP = ((exp - 0.14f) / 0.54f).coerceIn(0f, 1f)
                    val anchorPull = (1f - anchorP) * (wordTargetW * 0.16f)

                    // Left anchor: glyph-Y
                    withTransform({
                        translate(left = wordOx + anchorPull, top = wordOy)
                        scale(wordScale, wordScale, pivot = Offset.Zero)
                        translate(left = YonboxBrandPaths.WORD_OFFSET_X, top = YonboxBrandPaths.WORD_OFFSET_Y)
                    }) {
                        drawPath(wordY, color = letterColor.copy(alpha = anchorP))
                    }

                    // Inner letters o - n - b - o unfold smoothly from the center gap!
                    val o1P = ((exp - 0.28f) / 0.44f).coerceIn(0f, 1f)
                    val nP = ((exp - 0.34f) / 0.44f).coerceIn(0f, 1f)
                    val bP = ((exp - 0.38f) / 0.44f).coerceIn(0f, 1f)
                    val o2P = ((exp - 0.32f) / 0.44f).coerceIn(0f, 1f)

                    if (o1P > 0.01f) {
                        val pullX = (1f - o1P) * 34.dp.toPx()
                        withTransform({
                            translate(left = wordOx + pullX, top = wordOy)
                            scale(wordScale * (0.86f + 0.14f * o1P), wordScale, pivot = Offset(cx - wordOx, 0f))
                            translate(left = YonboxBrandPaths.WORD_OFFSET_X, top = YonboxBrandPaths.WORD_OFFSET_Y)
                        }) {
                            drawPath(wordO1, color = letterColor.copy(alpha = o1P))
                        }
                    }

                    if (nP > 0.01f) {
                        val pullX = (1f - nP) * 14.dp.toPx()
                        withTransform({
                            translate(left = wordOx + pullX, top = wordOy)
                            scale(wordScale * (0.84f + 0.16f * nP), wordScale, pivot = Offset(cx - wordOx, 0f))
                            translate(left = YonboxBrandPaths.WORD_OFFSET_X, top = YonboxBrandPaths.WORD_OFFSET_Y)
                        }) {
                            drawPath(wordN, color = letterColor.copy(alpha = nP))
                        }
                    }

                    if (bP > 0.01f) {
                        val pullX = (1f - bP) * -14.dp.toPx()
                        withTransform({
                            translate(left = wordOx + pullX, top = wordOy)
                            scale(wordScale * (0.84f + 0.16f * bP), wordScale, pivot = Offset(cx - wordOx, 0f))
                            translate(
                                left = YonboxBrandPaths.WORD_OFFSET_X + YonboxBrandPaths.WORD_RIGHT_GROUP_DX,
                                top = YonboxBrandPaths.WORD_OFFSET_Y
                            )
                        }) {
                            drawPath(wordB, color = letterColor.copy(alpha = bP))
                        }
                    }

                    if (o2P > 0.01f) {
                        val pullX = (1f - o2P) * -34.dp.toPx()
                        withTransform({
                            translate(left = wordOx + pullX, top = wordOy)
                            scale(wordScale * (0.86f + 0.14f * o2P), wordScale, pivot = Offset(cx - wordOx, 0f))
                            translate(
                                left = YonboxBrandPaths.WORD_OFFSET_X + YonboxBrandPaths.WORD_RIGHT_GROUP_DX,
                                top = YonboxBrandPaths.WORD_OFFSET_Y
                            )
                        }) {
                            drawPath(wordO2, color = letterColor.copy(alpha = o2P))
                        }
                    }

                    // Right anchor: electric-blue glyph-x
                    withTransform({
                        translate(left = wordOx - anchorPull, top = wordOy)
                        scale(wordScale, wordScale, pivot = Offset.Zero)
                        translate(
                            left = YonboxBrandPaths.WORD_OFFSET_X + YonboxBrandPaths.WORD_RIGHT_GROUP_DX,
                            top = YonboxBrandPaths.WORD_OFFSET_Y
                        )
                    }) {
                        drawPath(wordX, color = blueColor.copy(alpha = anchorP))
                    }

                    // Twin electric-blue trailing speed streaks shooting behind `x`
                    val wsp = wordSpeedAnim.value
                    if (wsp > 0.01f) {
                        val wspAlpha = wsp.coerceIn(0f, 1f)
                        val streakDx = (1f - wsp) * -28.dp.toPx()
                        withTransform({
                            translate(left = wordOx + streakDx, top = wordOy)
                            scale(wordScale, wordScale, pivot = Offset.Zero)
                            translate(
                                left = YonboxBrandPaths.WORD_OFFSET_X + YonboxBrandPaths.WORD_RIGHT_GROUP_DX,
                                top = YonboxBrandPaths.WORD_OFFSET_Y
                            )
                        }) {
                            drawPath(wordSpeed1, color = blueColor.copy(alpha = wspAlpha))
                            drawPath(wordSpeed2, color = blueColor.copy(alpha = wspAlpha))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Official Slanted Electric-Blue Velocity Loading Bar (from 05_Loading)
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

private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = start.red + (end.red - start.red) * t,
        green = start.green + (end.green - start.green) * t,
        blue = start.blue + (end.blue - start.blue) * t,
        alpha = start.alpha + (end.alpha - start.alpha) * t
    )
}

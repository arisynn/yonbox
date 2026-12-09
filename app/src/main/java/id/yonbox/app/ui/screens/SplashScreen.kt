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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.yonbox.app.BuildConfig
import id.yonbox.app.ui.components.YonboxBrandPaths
import id.yonbox.app.ui.theme.YonboxColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Choreographed ~3.6-second brand splash using the official Yonbox SVG monogram layers:
 *   0.00s - 0.90s : Mint ambient halo + dual expanding rings + sharp diagonal slash of `letter-y`
 *   0.55s - 1.35s : `letter-b` slides in cleanly and locks with `Y`
 *   0.95s - 1.75s : `gamer-silhouette` & `gamepad-headset` rise smoothly into place
 *   1.25s - 2.00s : `speed-orbit` & `speed-highlight` whip around with luminous mint glow
 *   1.55s - 2.30s : "YONBOX" wordmark reveals with contracting letter-spacing + mint hairline
 *   2.05s - 2.80s : Creator signature ("Crafted by Karisyono · @kryn.yon") fades in
 *   3.20s - 3.62s : Smooth scale-fade exit directly into Permainan
 */
@Composable
fun YonboxSplashScreen(
    onFinished: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.red < 0.5f

    val speedOrbitPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.SPEED_ORBIT) }
    val speedHighlightPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.SPEED_HIGHLIGHT) }
    val letterYPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.LETTER_Y) }
    val letterBPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.LETTER_B) }
    val silhouettePath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.GAMER_SILHOUETTE) }
    val gamepadPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.GAMEPAD_HEADSET) }

    val haloAlpha = remember { Animatable(0f) }
    val ripple1 = remember { Animatable(0f) }
    val ripple2 = remember { Animatable(0f) }
    val yAnim = remember { Animatable(0f) }
    val bAnim = remember { Animatable(0f) }
    val charAnim = remember { Animatable(0f) }
    val orbitAnim = remember { Animatable(0f) }
    val wordmarkAnim = remember { Animatable(0f) }
    val dividerAnim = remember { Animatable(0f) }
    val creatorAnim = remember { Animatable(0f) }
    val exitAnim = remember { Animatable(0f) }

    val smoothEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    LaunchedEffect(Unit) {
        launch { haloAlpha.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
        launch { ripple1.animateTo(1f, tween(1350, easing = smoothEase)) }
        launch {
            delay(280)
            ripple2.animateTo(1f, tween(1350, easing = smoothEase))
        }

        // Layer 1: Mint Letter Y slashes in
        launch {
            delay(180)
            yAnim.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        }
        // Layer 2: Bold Letter B slides in
        launch {
            delay(540)
            bAnim.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        }
        // Layer 3: Silhouette + Gamepad Headset materialize cleanly
        launch {
            delay(920)
            charAnim.animateTo(1f, tween(780, easing = smoothEase))
        }
        // Layer 4: Speed Orbit whips around
        launch {
            delay(1240)
            orbitAnim.animateTo(1f, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow))
        }
        // Layer 5: Wordmark + Mint Hairline
        launch {
            delay(1520)
            wordmarkAnim.animateTo(1f, tween(760, easing = smoothEase))
        }
        launch {
            delay(1780)
            dividerAnim.animateTo(1f, tween(580, easing = smoothEase))
        }
        // Layer 6: Creator Signature
        launch {
            delay(2060)
            creatorAnim.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
        }

        // Hold & Smooth Exit (~3.6s total)
        delay(3220)
        exitAnim.animateTo(1f, tween(400, easing = FastOutSlowInEasing))
        onFinished()
    }

    val bgColor = if (isDark) YonboxColors.DeepNavy else YonboxColors.OffWhite
    val mintColor = if (isDark) YonboxColors.Mint else YonboxColors.LightAccent
    val bodyColor = if (isDark) YonboxColors.OffWhite else YonboxColors.DeepNavy
    val mutedColor = if (isDark) Color(0xFF91A3B3) else YonboxColors.Slate

    val overallAlpha = (1f - exitAnim.value).coerceIn(0f, 1f)
    val overallScale = 1f + exitAnim.value * 0.045f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .alpha(overallAlpha)
            .scale(overallScale)
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(230.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f

                    // Ambient Mint Halo
                    if (haloAlpha.value > 0f) {
                        val haloR = size.minDimension * 0.56f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    mintColor.copy(alpha = (if (isDark) 0.24f else 0.14f) * haloAlpha.value),
                                    Color.Transparent
                                ),
                                center = Offset(cx, cy),
                                radius = haloR
                            ),
                            radius = haloR,
                            center = Offset(cx, cy)
                        )
                    }

                    // Dual Expanding Hairline Ripples
                    if (ripple1.value in 0.01f..0.99f) {
                        drawCircle(
                            color = mintColor.copy(alpha = (1f - ripple1.value) * 0.3f),
                            radius = size.minDimension * (0.22f + ripple1.value * 0.32f),
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.3.dp.toPx())
                        )
                    }
                    if (ripple2.value in 0.01f..0.99f) {
                        drawCircle(
                            color = bodyColor.copy(alpha = (1f - ripple2.value) * 0.16f),
                            radius = size.minDimension * (0.22f + ripple2.value * 0.36f),
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }

                    val avail = size.minDimension * 0.84f
                    val s = avail / 500f
                    val ox = (size.width - 500f * s) / 2f
                    val oy = (size.height - 360f * s) / 2f

                    // Layer 3: Silhouette + Gamepad Headset (back layer)
                    val cP = charAnim.value.coerceIn(0f, 1f)
                    if (cP > 0.01f) {
                        val dy = (1f - cP) * 26f
                        withTransform({
                            translate(left = ox, top = oy + dy * s)
                            scale(s, s, pivot = Offset.Zero)
                        }) {
                            drawPath(silhouettePath, color = bodyColor.copy(alpha = 0.9f * cP))
                            drawPath(gamepadPath, color = bodyColor.copy(alpha = cP))
                        }
                    }

                    // Layer 2: Letter B
                    val bP = bAnim.value
                    if (bP > 0.01f) {
                        val dx = (1f - bP) * 44f
                        val bAlpha = bP.coerceIn(0f, 1f)
                        withTransform({
                            translate(left = ox + dx * s, top = oy)
                            scale(s, s, pivot = Offset.Zero)
                        }) {
                            drawPath(letterBPath, color = bodyColor.copy(alpha = bAlpha))
                        }
                    }

                    // Layer 4: Speed Orbit & Highlight
                    val oP = orbitAnim.value
                    if (oP > 0.01f) {
                        val oAlpha = oP.coerceIn(0f, 1f)
                        val oScale = 0.86f + 0.14f * oP
                        withTransform({
                            scale(oScale, oScale, pivot = Offset(cx, cy + 40f * s))
                            translate(left = ox, top = oy)
                            scale(s, s, pivot = Offset.Zero)
                        }) {
                            drawPath(speedHighlightPath, color = bodyColor.copy(alpha = 0.78f * oAlpha))
                            drawPath(speedOrbitPath, color = mintColor.copy(alpha = oAlpha))
                        }
                    }

                    // Layer 1: Mint Letter Y (front hero accent)
                    val yP = yAnim.value
                    if (yP > 0.01f) {
                        val dx = (1f - yP) * -42f
                        val dy = (1f - yP) * -28f
                        val yAlpha = yP.coerceIn(0f, 1f)
                        withTransform({
                            translate(left = ox + dx * s, top = oy + dy * s)
                            scale(s, s, pivot = Offset.Zero)
                        }) {
                            drawPath(letterYPath, color = mintColor.copy(alpha = yAlpha))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val wm = wordmarkAnim.value
            Text(
                text = "YONBOX",
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (11f - 6.5f * wm).sp,
                color = bodyColor,
                modifier = Modifier
                    .offset(y = ((1f - wm) * 10f).dp)
                    .alpha(wm.coerceIn(0f, 1f))
            )

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .width((52f * dividerAnim.value).dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(mintColor, mintColor.copy(alpha = 0.35f))
                        )
                    )
            )
        }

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
                color = bodyColor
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

package id.yonbox.app.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.yonbox.app.BuildConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Choreographed ~3.6-second minimalist brand splash screen.
 * Timeline:
 *  0.00s - 0.95s : Ambient radial glow + expanding geometric hairline ripple + PathMeasure hexagon draw
 *  0.65s - 1.50s : 3 isometric "Y" ribbons glide along 30° axes with spring precision
 *  1.30s - 2.15s : "YONBOX" wordmark reveals with contracting letter-spacing + gradient hairline + glint sweep
 *  1.95s - 2.75s : Creator signature ("Crafted by Karisyono · @kryn.yon") fades in cleanly
 *  3.20s - 3.60s : Smooth scale-fade exit directly into Beranda
 */
@Composable
fun YonboxSplashScreen(
    onFinished: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.red < 0.5f

    val haloAlpha = remember { Animatable(0f) }
    val ripple1 = remember { Animatable(0f) }
    val ripple2 = remember { Animatable(0f) }
    val hexDraw = remember { Animatable(0f) }
    val topRibbon = remember { Animatable(0f) }
    val leftRibbon = remember { Animatable(0f) }
    val rightRibbon = remember { Animatable(0f) }
    val glintSweep = remember { Animatable(0f) }
    val wordmarkProgress = remember { Animatable(0f) }
    val dividerWidth = remember { Animatable(0f) }
    val creatorAlpha = remember { Animatable(0f) }
    val exitProgress = remember { Animatable(0f) }

    val smoothEase = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }

    LaunchedEffect(Unit) {
        // Stage 1: Halo + Ripples + Hexagon Trace
        launch { haloAlpha.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
        launch { ripple1.animateTo(1f, tween(1350, easing = smoothEase)) }
        launch {
            delay(260)
            ripple2.animateTo(1f, tween(1350, easing = smoothEase))
        }
        launch {
            delay(100)
            hexDraw.animateTo(1f, tween(850, easing = smoothEase))
        }

        // Stage 2: Staggered 30° Isometric "Y" Ribbon Assembly
        launch {
            delay(650)
            topRibbon.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        }
        launch {
            delay(780)
            leftRibbon.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        }
        launch {
            delay(910)
            rightRibbon.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
        }

        // Stage 3: Energy Sweep + Wordmark + Hairline Divider
        launch {
            delay(1250)
            glintSweep.animateTo(1f, tween(1650, easing = LinearEasing))
        }
        launch {
            delay(1320)
            wordmarkProgress.animateTo(1f, tween(780, easing = smoothEase))
        }
        launch {
            delay(1600)
            dividerWidth.animateTo(1f, tween(600, easing = smoothEase))
        }

        // Stage 4: Creator Signature
        launch {
            delay(1920)
            creatorAlpha.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
        }

        // Stage 5: Hold & Silky Exit (~3.6s total)
        delay(3200)
        exitProgress.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        onFinished()
    }

    val bgColor = if (isDark) Color(0xFF070B12) else Color(0xFFF8FAFC)
    val hexPrimary = if (isDark) Color(0xFF1CB4F8) else Color(0xFF0284C7)
    val hexGlint = if (isDark) Color(0xFFCCFBF1) else Color(0xFF38BDF8)
    val topColor = if (isDark) Color(0xFF22B8FF) else Color(0xFF0EA5E9)
    val leftTop = if (isDark) Color(0xFF47D1FF) else Color(0xFF38BDF8)
    val leftBottom = if (isDark) Color(0xFF14A6F0) else Color(0xFF0284C7)
    val rightTop = if (isDark) Color(0xFF7B6BFF) else Color(0xFF6366F1)
    val rightBottom = if (isDark) Color(0xFF4F46E5) else Color(0xFF4338CA)
    val titleColor = if (isDark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
    val mutedColor = if (isDark) Color(0xFF94A3B8) else Color(0xFF64748B)

    val overallAlpha = (1f - exitProgress.value).coerceIn(0f, 1f)
    val overallScale = 1f + exitProgress.value * 0.045f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .alpha(overallAlpha)
            .scale(overallScale)
    ) {
        // Center Brand Mark + Wordmark
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(188.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f

                    // Soft radial halo behind mark
                    if (haloAlpha.value > 0f) {
                        val haloRadius = size.minDimension * 0.56f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    hexPrimary.copy(alpha = (if (isDark) 0.22f else 0.14f) * haloAlpha.value),
                                    rightTop.copy(alpha = (if (isDark) 0.10f else 0.06f) * haloAlpha.value),
                                    Color.Transparent
                                ),
                                center = Offset(cx, cy),
                                radius = haloRadius
                            ),
                            radius = haloRadius,
                            center = Offset(cx, cy)
                        )
                    }

                    // Dual minimal expanding hairline ripples
                    if (ripple1.value in 0.01f..0.99f) {
                        drawCircle(
                            color = hexPrimary.copy(alpha = (1f - ripple1.value) * 0.28f),
                            radius = size.minDimension * (0.24f + ripple1.value * 0.30f),
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.2.dp.toPx())
                        )
                    }
                    if (ripple2.value in 0.01f..0.99f) {
                        drawCircle(
                            color = rightTop.copy(alpha = (1f - ripple2.value) * 0.22f),
                            radius = size.minDimension * (0.24f + ripple2.value * 0.34f),
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }

                    // Draw 108x108 SVG mark centered inside 136dp inner box
                    val markSize = size.minDimension * 0.72f
                    val ox = (size.width - markSize) / 2f
                    val oy = (size.height - markSize) / 2f
                    val s = markSize / 108f

                    fun px(x: Float) = ox + x * s
                    fun py(y: Float) = oy + y * s

                    val hexPath = Path().apply {
                        moveTo(px(50.1f), py(26.25f))
                        quadraticTo(px(54f), py(24f), px(57.9f), py(26.25f))
                        lineTo(px(76.1f), py(36.75f))
                        quadraticTo(px(80f), py(39f), px(80f), py(43.5f))
                        lineTo(px(80f), py(64.5f))
                        quadraticTo(px(80f), py(69f), px(76.1f), py(71.25f))
                        lineTo(px(57.9f), py(81.75f))
                        quadraticTo(px(54f), py(84f), px(50.1f), py(81.75f))
                        lineTo(px(31.9f), py(71.25f))
                        quadraticTo(px(28f), py(69f), px(28f), py(64.5f))
                        lineTo(px(28f), py(43.5f))
                        quadraticTo(px(28f), py(39f), px(31.9f), py(36.75f))
                        close()
                    }

                    val measure = PathMeasure().apply { setPath(hexPath, forceClosed = true) }
                    val totalLen = measure.length
                    val strokeW = 4.5f * s

                    if (hexDraw.value >= 0.998f) {
                        drawPath(
                            path = hexPath,
                            brush = Brush.linearGradient(
                                colors = listOf(hexPrimary, topColor, rightTop),
                                start = Offset(px(28f), py(24f)),
                                end = Offset(px(80f), py(84f))
                            ),
                            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    } else if (hexDraw.value > 0f) {
                        val partial = Path()
                        measure.getSegment(0f, totalLen * hexDraw.value, partial, true)
                        drawPath(
                            path = partial,
                            color = hexPrimary,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // Energy glint sweep around hexagon perimeter
                    if (glintSweep.value in 0.01f..0.99f && totalLen > 0f) {
                        val glintLen = totalLen * 0.22f
                        val startD = totalLen * glintSweep.value
                        val endD = startD + glintLen
                        val gPath = Path()
                        if (endD <= totalLen) {
                            measure.getSegment(startD, endD, gPath, true)
                        } else {
                            measure.getSegment(startD, totalLen, gPath, true)
                            measure.getSegment(0f, endD - totalLen, gPath, true)
                        }
                        val fadeEnv = kotlin.math.sin(glintSweep.value * Math.PI).toFloat().coerceIn(0f, 1f)
                        drawPath(
                            path = gPath,
                            color = hexGlint.copy(alpha = 0.92f * fadeEnv),
                            style = Stroke(width = strokeW * 0.9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }

                    // Top Isometric V Ribbon (slides down cleanly from above)
                    val tP = topRibbon.value
                    if (tP > 0.01f) {
                        val dy = (1f - tP) * -10f * s
                        val alpha = tP.coerceIn(0f, 1f)
                        val p = Path().apply {
                            moveTo(px(37.0f), py(40.5f) + dy)
                            lineTo(px(40.5f), py(38.5f) + dy)
                            lineTo(px(54.0f), py(46.3f) + dy)
                            lineTo(px(67.5f), py(38.5f) + dy)
                            lineTo(px(71.0f), py(40.5f) + dy)
                            lineTo(px(54.0f), py(50.3f) + dy)
                            close()
                        }
                        drawPath(path = p, color = topColor.copy(alpha = alpha))
                    }

                    // Left-Bottom Isometric Ribbon (slides along 30° axis from bottom-left)
                    val lP = leftRibbon.value
                    if (lP > 0.01f) {
                        val dx = (1f - lP) * -9f * s
                        val dy = (1f - lP) * 5.2f * s
                        val alpha = lP.coerceIn(0f, 1f)
                        val p = Path().apply {
                            moveTo(px(35.5f) + dx, py(43.3f) + dy)
                            lineTo(px(52.2f) + dx, py(53.0f) + dy)
                            lineTo(px(52.2f) + dx, py(72.5f) + dy)
                            lineTo(px(48.4f) + dx, py(70.3f) + dy)
                            lineTo(px(48.4f) + dx, py(55.2f) + dy)
                            lineTo(px(35.5f) + dx, py(47.7f) + dy)
                            close()
                        }
                        drawPath(
                            path = p,
                            brush = Brush.verticalGradient(
                                colors = listOf(leftTop.copy(alpha = alpha), leftBottom.copy(alpha = alpha)),
                                startY = py(43f),
                                endY = py(73f)
                            )
                        )
                    }

                    // Right-Bottom Isometric Ribbon (slides along 30° axis from bottom-right)
                    val rP = rightRibbon.value
                    if (rP > 0.01f) {
                        val dx = (1f - rP) * 9f * s
                        val dy = (1f - rP) * 5.2f * s
                        val alpha = rP.coerceIn(0f, 1f)
                        val p = Path().apply {
                            moveTo(px(72.5f) + dx, py(43.3f) + dy)
                            lineTo(px(55.8f) + dx, py(53.0f) + dy)
                            lineTo(px(55.8f) + dx, py(72.5f) + dy)
                            lineTo(px(59.6f) + dx, py(70.3f) + dy)
                            lineTo(px(59.6f) + dx, py(55.2f) + dy)
                            lineTo(px(72.5f) + dx, py(47.7f) + dy)
                            close()
                        }
                        drawPath(
                            path = p,
                            brush = Brush.linearGradient(
                                colors = listOf(rightTop.copy(alpha = alpha), rightBottom.copy(alpha = alpha)),
                                start = Offset(px(72f), py(43f)),
                                end = Offset(px(56f), py(73f))
                            )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Wordmark "YONBOX" with contracting letter-spacing
            val wm = wordmarkProgress.value
            val spacingSp = (11f - 6.5f * wm).sp
            Text(
                text = "YONBOX",
                fontSize = 24.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = spacingSp,
                color = titleColor,
                modifier = Modifier
                    .offset(y = ((1f - wm) * 10f).dp)
                    .alpha(wm.coerceIn(0f, 1f))
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Expanding gradient hairline divider
            Box(
                modifier = Modifier
                    .width((48f * dividerWidth.value).dp)
                    .height(2.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(hexPrimary, rightTop)
                        )
                    )
            )
        }

        // Bottom Creator Signature
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 36.dp)
                .alpha(creatorAlpha.value.coerceIn(0f, 1f))
                .offset(y = ((1f - creatorAlpha.value) * 8f).dp),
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
                color = titleColor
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

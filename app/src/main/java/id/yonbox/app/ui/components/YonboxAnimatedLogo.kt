package id.yonbox.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Animated SVG-derived Yonbox geometric logo (exact 108x108 coordinates from branding/yonbox_logo.svg).
 *
 * Animation layers:
 * 1. Smooth stroke-draw intro of the outer rounded hexagon via PathMeasure.
 * 2. Staggered isometric ribbon bloom (Top V -> Left-Bottom -> Right-Bottom).
 * 3. Continuous silky energy glint orbiting the hexagon frame + gentle core breathing when active.
 */
@Composable
fun YonboxAnimatedLogo(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    isActive: Boolean = true,
    showContainerBg: Boolean = false
) {
    val isDark = MaterialTheme.colorScheme.background.red < 0.5f || isSystemInDarkTheme() && MaterialTheme.colorScheme.surface.red < 0.5f

    val hexDraw = remember { Animatable(0f) }
    val topRibbonAnim = remember { Animatable(0f) }
    val leftRibbonAnim = remember { Animatable(0f) }
    val rightRibbonAnim = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch {
            hexDraw.animateTo(1f, tween(durationMillis = 750, easing = FastOutSlowInEasing))
        }
        launch {
            delay(180)
            topRibbonAnim.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
        }
        launch {
            delay(280)
            leftRibbonAnim.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
        }
        launch {
            delay(380)
            rightRibbonAnim.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
        }
    }

    val infinite = rememberInfiniteTransition(label = "yonbox_logo_ambient")
    val orbitProgress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive) 3400 else 6500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "hex_orbit"
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_pulse"
    )

    val hexPrimary = if (isDark) Color(0xFF1CB4F8) else Color(0xFF0284C7)
    val hexGlint = if (isDark) Color(0xFFA5F3FC) else Color(0xFF38BDF8)
    val topColor = if (isDark) Color(0xFF22B8FF) else Color(0xFF0EA5E9)
    val leftColorTop = if (isDark) Color(0xFF47D1FF) else Color(0xFF38BDF8)
    val leftColorBottom = if (isDark) Color(0xFF14A6F0) else Color(0xFF0284C7)
    val rightColorTop = if (isDark) Color(0xFF7B6BFF) else Color(0xFF6366F1)
    val rightColorBottom = if (isDark) Color(0xFF4F46E5) else Color(0xFF4338CA)
    val bgFill = if (isDark) Color(0xFF0B0F17) else Color(0xFFF1F5F9)

    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension / 108f

        fun pt(x: Float, y: Float) = Offset(x * s, y * s)

        if (showContainerBg) {
            drawRoundRect(
                color = bgFill,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(24f * s, 24f * s)
            )
        }

        // 1. Build outer rounded hexagon path (exact SVG coordinates)
        val hexPath = Path().apply {
            moveTo(50.1f * s, 26.25f * s)
            quadraticTo(54f * s, 24f * s, 57.9f * s, 26.25f * s)
            lineTo(76.1f * s, 36.75f * s)
            quadraticTo(80f * s, 39f * s, 80f * s, 43.5f * s)
            lineTo(80f * s, 64.5f * s)
            quadraticTo(80f * s, 69f * s, 76.1f * s, 71.25f * s)
            lineTo(57.9f * s, 81.75f * s)
            quadraticTo(54f * s, 84f * s, 50.1f * s, 81.75f * s)
            lineTo(31.9f * s, 71.25f * s)
            quadraticTo(28f * s, 69f * s, 28f * s, 64.5f * s)
            lineTo(28f * s, 43.5f * s)
            quadraticTo(28f * s, 39f * s, 31.9f * s, 36.75f * s)
            close()
        }

        val measure = PathMeasure().apply { setPath(hexPath, forceClosed = true) }
        val totalLen = measure.length
        val strokeWidth = 4.6f * s

        // Animated draw segment of hexagon
        if (hexDraw.value >= 0.999f) {
            drawPath(
                path = hexPath,
                brush = Brush.linearGradient(
                    colors = listOf(hexPrimary, topColor, rightColorTop),
                    start = pt(28f, 24f),
                    end = pt(80f, 84f)
                ),
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        } else if (hexDraw.value > 0f) {
            val partial = Path()
            measure.getSegment(0f, totalLen * hexDraw.value, partial, true)
            drawPath(
                path = partial,
                color = hexPrimary,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Orbiting energy glint along hexagon perimeter
        if (hexDraw.value >= 0.95f && totalLen > 0f) {
            val glintLen = totalLen * 0.16f
            val startDist = totalLen * orbitProgress
            val endDist = startDist + glintLen
            val glintPath = Path()
            if (endDist <= totalLen) {
                measure.getSegment(startDist, endDist, glintPath, true)
            } else {
                measure.getSegment(startDist, totalLen, glintPath, true)
                measure.getSegment(0f, endDist - totalLen, glintPath, true)
            }
            drawPath(
                path = glintPath,
                color = hexGlint.copy(alpha = if (isActive) 0.85f else 0.4f),
                style = Stroke(width = strokeWidth * 0.85f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Inner isometric "Y" ribbons with gentle breathing scale when active
        val coreScale = if (isActive && rightRibbonAnim.value >= 0.99f) pulse else 1f
        withTransform({
            scale(scaleX = coreScale, scaleY = coreScale, pivot = pt(54f, 54f))
        }) {
            // 2. Top Isometric V Ribbon
            val tAlpha = topRibbonAnim.value
            if (tAlpha > 0f) {
                val dy = (1f - tAlpha) * -5f * s
                val topPath = Path().apply {
                    moveTo(37.0f * s, 40.5f * s + dy)
                    lineTo(40.5f * s, 38.5f * s + dy)
                    lineTo(54.0f * s, 46.3f * s + dy)
                    lineTo(67.5f * s, 38.5f * s + dy)
                    lineTo(71.0f * s, 40.5f * s + dy)
                    lineTo(54.0f * s, 50.3f * s + dy)
                    close()
                }
                drawPath(path = topPath, color = topColor.copy(alpha = tAlpha))
            }

            // 3. Left-Bottom Isometric Ribbon
            val lAlpha = leftRibbonAnim.value
            if (lAlpha > 0f) {
                val dx = (1f - lAlpha) * -4.5f * s
                val dy = (1f - lAlpha) * 3f * s
                val leftPath = Path().apply {
                    moveTo(35.5f * s + dx, 43.3f * s + dy)
                    lineTo(52.2f * s + dx, 53.0f * s + dy)
                    lineTo(52.2f * s + dx, 72.5f * s + dy)
                    lineTo(48.4f * s + dx, 70.3f * s + dy)
                    lineTo(48.4f * s + dx, 55.2f * s + dy)
                    lineTo(35.5f * s + dx, 47.7f * s + dy)
                    close()
                }
                drawPath(
                    path = leftPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(leftColorTop.copy(alpha = lAlpha), leftColorBottom.copy(alpha = lAlpha)),
                        startY = 43f * s,
                        endY = 73f * s
                    )
                )
            }

            // 4. Right-Bottom Isometric Ribbon
            val rAlpha = rightRibbonAnim.value
            if (rAlpha > 0f) {
                val dx = (1f - rAlpha) * 4.5f * s
                val dy = (1f - rAlpha) * 3f * s
                val rightPath = Path().apply {
                    moveTo(72.5f * s + dx, 43.3f * s + dy)
                    lineTo(55.8f * s + dx, 53.0f * s + dy)
                    lineTo(55.8f * s + dx, 72.5f * s + dy)
                    lineTo(59.6f * s + dx, 70.3f * s + dy)
                    lineTo(59.6f * s + dx, 55.2f * s + dy)
                    lineTo(72.5f * s + dx, 47.7f * s + dy)
                    close()
                }
                drawPath(
                    path = rightPath,
                    brush = Brush.linearGradient(
                        colors = listOf(rightColorTop.copy(alpha = rAlpha), rightColorBottom.copy(alpha = rAlpha)),
                        start = pt(72f, 43f),
                        end = pt(56f, 73f)
                    )
                )
            }
        }
    }
}

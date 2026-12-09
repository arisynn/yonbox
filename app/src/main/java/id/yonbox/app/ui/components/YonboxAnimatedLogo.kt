package id.yonbox.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.yonbox.app.ui.theme.YonboxColors

/**
 * Exact parsed official Yonbox Branding Kit v2 SVG paths:
 * - Monogram (`Yx` + speed swoosh + gamepad): viewBox `0 0 980 490`, inner offset `(-148, -375)`
 * - Wordmark (`Yonbox` + twin velocity streaks): viewBox `0 0 1700 370`, inner offset `(-145, -177)`
 */
object YonboxBrandPaths {
    // === Monogram (Yx) ===
    const val MONO_OFFSET_X = -148f
    const val MONO_OFFSET_Y = -375f
    const val MONO_WIDTH = 980f
    const val MONO_HEIGHT = 490f

    const val MONO_LETTER_Y =
        "M319,814 L353,813 L354,812 L383,810 L408,803 L424,794 L437,782 L447,769 L487,703 L363,572 L355,566 L341,560 L295,553 L294,552 L296,550 L404,550 L416,553 L423,557 L432,565 L474,613 L513,655 L596,563 L607,556 L617,553 L658,553 L710,498 L616,498 L602,500 L589,504 L577,510 L562,521 L514,573 L512,573 L462,518 L447,507 L428,499 L414,496 L217,496 L414,695 L414,704 L358,773 L325,809 Z"

    const val MONO_LETTER_X =
        "M985,514 L983,515 L982,514 L975,514 L974,515 L964,515 L963,514 L956,515 L931,515 L930,514 L905,515 L896,517 L884,522 L878,526 L765,639 L871,744 L889,750 L911,753 L913,755 L912,756 L818,756 L806,753 L796,747 L727,679 L659,747 L649,753 L636,756 L587,756 L532,812 L658,812 L672,809 L683,804 L693,797 L727,762 L766,800 L783,809 L797,812 L1029,812 L855,640 L866,628 Z"

    const val MONO_SPEED_SWOOSH =
        "M1116,386 L907,386 L906,387 L891,387 L862,393 L845,399 L827,408 L806,422 L788,438 L669,573 L697,547 L744,507 L776,484 L793,475 L813,468 L825,466 L850,467 L873,474 L872,475 L856,475 L855,476 L837,477 L812,484 L787,496 L758,516 L724,544 L685,579 L492,768 L459,796 L443,807 L422,818 L398,826 L377,829 L352,830 L351,831 L340,831 L339,832 L303,835 L265,841 L218,851 L413,851 L414,850 L425,850 L443,847 L472,837 L496,821 L776,543 L802,521 L815,513 L832,505 L860,498 L867,498 L868,497 L1003,497 L1014,494 L1022,489 L1037,474 L1075,431 L1110,394 Z " +
        "M870,448 L873,434 L880,418 L889,408 L896,404 L904,402 L913,402 L928,408 L972,408 L982,403 L995,402 L1009,407 L1019,417 L1027,436 L1030,451 L1030,461 L1029,466 L1025,473 L1019,478 L1012,481 L1000,480 L994,477 L985,469 L973,465 L926,465 L918,467 L907,476 L900,480 L887,481 L879,477 L874,472 L870,462 Z"

    const val MONO_GAMEPAD_BODY =
        "M870,448 L873,434 L880,418 L889,408 L896,404 L904,402 L913,402 L928,408 L972,408 L982,403 L995,402 L1009,407 L1019,417 L1027,436 L1030,451 L1030,461 L1029,466 L1025,473 L1019,478 L1012,481 L1000,480 L994,477 L985,469 L973,465 L926,465 L918,467 L907,476 L900,480 L887,481 L879,477 L874,472 L870,462 Z"

    const val MONO_GAMEPAD_DPAD =
        "M906,422 L904,424 L904,432 L894,434 L894,442 L895,443 L902,443 L904,445 L904,453 L905,454 L914,454 L915,445 L917,443 L924,443 L925,442 L925,434 L924,433 L916,433 L914,423 L913,422 Z"

    const val MONO_GAMEPAD_BUTTONS =
        "M989,416 L985,421 L985,425 L988,429 L993,430 L997,428 L999,421 L995,416 Z " +
        "M979,431 L973,432 L970,437 L971,442 L977,445 L982,443 L984,440 L983,434 Z " +
        "M1004,431 L1000,436 L1000,440 L1002,443 L1007,445 L1013,441 L1014,437 L1011,432 Z " +
        "M989,446 L985,451 L985,455 L988,459 L993,460 L997,458 L999,451 L995,446 Z"

    const val MONO_SPEED_LINE_5 = "M233,781 L325,781 L338,768 L251,768 Z"
    const val MONO_SPEED_LINE_6 = "M159,815 L172,815 L173,814 L294,814 L313,794 L184,794 L161,812 Z"

    // === Wordmark (Yonbox + twin speed lines) ===
    const val WORD_OFFSET_X = -145f
    const val WORD_OFFSET_Y = -177f
    const val WORD_WIDTH = 1700f
    const val WORD_HEIGHT = 370f
    const val WORD_RIGHT_GROUP_DX = -264f

    const val WORD_Y =
        "M229,501 L266,501 L279,498 L295,491 L310,480 L322,466 L332,449 L350,395 L362,354 L535,199 L547,186 L456,186 L453,187 L423,212 L334,292 L327,285 L265,194 L258,188 L251,186 L153,186 L176,219 L231,292 L274,352 L272,364 L266,380 L266,383 L261,396 L261,399 Z"

    const val WORD_O1 =
        "M681,288 L672,279 L666,275 L657,271 L641,268 L522,268 L521,269 L512,269 L492,275 L471,287 L451,306 L438,325 L431,341 L427,358 L417,389 L416,396 L409,416 L404,437 L405,455 L410,470 L414,477 L426,490 L440,498 L453,501 L580,501 L602,495 L618,486 L633,474 L646,459 L656,442 L661,428 L690,328 L689,304 L687,298 Z " +
        "M515,339 L525,335 L601,335 L606,337 L609,340 L611,348 L591,410 L591,413 L588,420 L581,427 L573,430 L495,430 L489,426 L487,422 L487,417 L498,382 L500,372 L502,369 L505,355 L508,347 Z"

    const val WORD_N =
        "M729,269 L706,340 L704,350 L700,359 L698,369 L692,385 L690,395 L679,428 L675,445 L668,465 L658,501 L729,501 L753,422 L757,405 L760,398 L763,384 L769,367 L776,339 L778,336 L785,336 L786,335 L849,335 L856,336 L861,342 L861,348 L846,395 L844,405 L837,425 L815,501 L889,501 L893,491 L902,457 L908,441 L912,424 L941,329 L942,309 L939,297 L933,287 L927,280 L920,275 L911,271 L896,268 L832,268 L831,269 L735,268 Z"

    // Note: WORD_B, WORD_O2, WORD_X, WORD_SPEED_1, WORD_SPEED_2 sit inside translate(-264, 0) in wordmark_dark.svg
    const val WORD_B =
        "M1266,186 L1252,231 L1250,241 L1246,251 L1244,261 L1239,274 L1237,285 L1234,291 L1232,301 L1224,324 L1222,335 L1206,385 L1205,392 L1191,436 L1184,464 L1176,487 L1173,501 L1358,501 L1377,496 L1391,489 L1406,478 L1423,460 L1432,444 L1438,428 L1453,372 L1456,366 L1457,359 L1465,334 L1467,315 L1463,298 L1457,288 L1445,277 L1435,272 L1424,269 L1417,269 L1416,268 L1316,268 L1315,267 L1316,259 L1318,255 L1320,244 L1324,235 L1329,214 L1333,204 L1337,186 Z " +
        "M1295,336 L1299,335 L1317,335 L1318,336 L1378,335 L1384,337 L1387,340 L1388,349 L1368,413 L1368,416 L1359,427 L1352,430 L1269,430 L1268,429 L1273,407 L1279,391 L1287,360 Z"

    const val WORD_O2 =
        "M1714,285 L1705,277 L1698,273 L1679,268 L1661,268 L1660,269 L1657,268 L1650,269 L1639,269 L1638,268 L1632,269 L1626,268 L1565,268 L1552,270 L1540,274 L1528,280 L1515,289 L1497,307 L1484,330 L1453,435 L1453,459 L1456,469 L1462,480 L1477,494 L1485,498 L1498,501 L1621,501 L1638,496 L1652,489 L1667,478 L1682,462 L1694,441 L1701,418 L1712,373 L1715,366 L1716,359 L1724,333 L1725,319 L1726,318 L1725,308 L1723,300 L1718,290 Z " +
        "M1558,339 L1561,337 L1569,335 L1604,335 L1605,336 L1642,336 L1647,340 L1648,350 L1635,391 L1630,411 L1627,419 L1620,427 L1613,430 L1538,430 L1532,426 L1530,422 L1530,417 L1540,386 L1544,369 L1551,347 Z"

    const val WORD_X =
        "M1625,537 L1724,537 L1833,436 L1838,440 L1882,502 L1898,502 L1899,501 L1906,501 L1907,502 L1933,502 L1934,501 L1936,502 L1977,502 L1977,500 L1972,492 L1931,436 L1930,433 L1917,416 L1910,404 L1905,399 L1895,383 L2003,285 L2024,264 L2023,265 L2022,264 L1923,265 L1857,325 L1819,271 L1816,265 L1814,264 L1801,264 L1800,265 L1793,264 L1724,264 L1719,265 L1793,371 L1796,378 Z"

    const val WORD_SPEED_1 = "M1930,394 L2034,394 L2061,364 L1961,364 L1953,370 Z"
    const val WORD_SPEED_2 =
        "M1938,408 L1950,427 L1961,441 L2062,441 L2093,409 L2090,407 L2033,407 L2032,408 L2029,407 L1948,407 L1947,408 Z"

    fun parseEvenOdd(d: String): Path {
        return PathParser().parsePathString(d).toPath().apply {
            fillType = PathFillType.EvenOdd
        }
    }
}

/**
 * Official Yonbox Branding Kit v2 Monogram (`Yx` + Electric Blue Speed Swoosh + Gamepad).
 */
@Composable
fun YonboxAnimatedLogo(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    isActive: Boolean = true,
    showContainerBg: Boolean = false
) {
    val isDark = MaterialTheme.colorScheme.background.red < 0.5f

    val letterYPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_LETTER_Y) }
    val letterXPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_LETTER_X) }
    val swooshPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_SPEED_SWOOSH) }
    val gamepadBodyPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_GAMEPAD_BODY) }
    val gamepadDpadPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_GAMEPAD_DPAD) }
    val gamepadButtonsPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_GAMEPAD_BUTTONS) }
    val speedLine5Path = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_SPEED_LINE_5) }
    val speedLine6Path = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.MONO_SPEED_LINE_6) }

    val infinite = rememberInfiniteTransition(label = "yonbox_yx_ambient")
    val pulse by infinite.animateFloat(
        initialValue = 0.98f,
        targetValue = 1.025f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "yx_pulse"
    )
    val speedGlow by infinite.animateFloat(
        initialValue = 0.82f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "yx_speed_glow"
    )

    val letterColor = if (isDark) YonboxColors.NeutralWhite else YonboxColors.BrandNavy
    val blueColor = YonboxColors.BrandBlue
    val containerColor = if (isDark) Color(0xFF0E1742) else YonboxColors.NeutralWhite
    val containerBorder = if (isDark) Color(0xFF233375) else Color(0xFFD5E0F5)

    val canvasModifier = if (showContainerBg) {
        modifier.size(size)
    } else {
        modifier
            .width(size * 1.82f)
            .height(size)
    }

    Canvas(modifier = canvasModifier) {
        if (showContainerBg) {
            val cr = this.size.minDimension * 0.24f
            drawRoundRect(
                color = containerColor,
                cornerRadius = CornerRadius(cr, cr)
            )
            drawRoundRect(
                color = containerBorder,
                cornerRadius = CornerRadius(cr, cr),
                style = Stroke(width = 1.dp.toPx())
            )
        }

        val padX = if (showContainerBg) this.size.width * 0.12f else 0f
        val padY = if (showContainerBg) this.size.height * 0.12f else 0f
        val availW = this.size.width - padX * 2f
        val availH = this.size.height - padY * 2f
        val scaleFactor = minOf(availW / YonboxBrandPaths.MONO_WIDTH, availH / YonboxBrandPaths.MONO_HEIGHT)
        val ox = (this.size.width - YonboxBrandPaths.MONO_WIDTH * scaleFactor) / 2f
        val oy = (this.size.height - YonboxBrandPaths.MONO_HEIGHT * scaleFactor) / 2f

        val activeScale = if (isActive) pulse else 1f
        withTransform({
            scale(activeScale, activeScale, pivot = center)
            translate(left = ox, top = oy)
            scale(scaleFactor, scaleFactor, pivot = Offset.Zero)
            translate(left = YonboxBrandPaths.MONO_OFFSET_X, top = YonboxBrandPaths.MONO_OFFSET_Y)
        }) {
            drawPath(letterYPath, color = letterColor)
            drawPath(letterXPath, color = letterColor)
            drawPath(swooshPath, color = blueColor.copy(alpha = speedGlow))
            drawPath(speedLine5Path, color = blueColor.copy(alpha = speedGlow))
            drawPath(speedLine6Path, color = blueColor.copy(alpha = speedGlow))
            drawPath(gamepadBodyPath, color = YonboxColors.NeutralWhite)
            drawPath(gamepadDpadPath, color = YonboxColors.BrandNavy)
            drawPath(gamepadButtonsPath, color = blueColor)
        }
    }
}

/**
 * Official Yonbox Branding Kit v2 SVG Wordmark ("Yonbox" + twin electric-blue speed streaks).
 */
@Composable
fun YonboxWordmark(
    modifier: Modifier = Modifier,
    height: Dp = 20.dp
) {
    val isDark = MaterialTheme.colorScheme.background.red < 0.5f
    val letterColor = if (isDark) YonboxColors.NeutralWhite else YonboxColors.BrandNavy
    val blueColor = YonboxColors.BrandBlue

    val glyphY = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_Y) }
    val glyphO1 = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_O1) }
    val glyphN = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_N) }
    val glyphB = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_B) }
    val glyphO2 = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_O2) }
    val glyphX = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_X) }
    val speed1 = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_SPEED_1) }
    val speed2 = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_SPEED_2) }

    val computedWidth = height * (YonboxBrandPaths.WORD_WIDTH / YonboxBrandPaths.WORD_HEIGHT)

    Canvas(
        modifier = modifier
            .width(computedWidth)
            .height(height)
    ) {
        val s = minOf(size.width / YonboxBrandPaths.WORD_WIDTH, size.height / YonboxBrandPaths.WORD_HEIGHT)
        val ox = (size.width - YonboxBrandPaths.WORD_WIDTH * s) / 2f
        val oy = (size.height - YonboxBrandPaths.WORD_HEIGHT * s) / 2f

        withTransform({
            translate(left = ox, top = oy)
            scale(s, s, pivot = Offset.Zero)
            translate(left = YonboxBrandPaths.WORD_OFFSET_X, top = YonboxBrandPaths.WORD_OFFSET_Y)
        }) {
            drawPath(glyphY, color = letterColor)
            drawPath(glyphO1, color = letterColor)
            drawPath(glyphN, color = letterColor)

            withTransform({
                translate(left = YonboxBrandPaths.WORD_RIGHT_GROUP_DX, top = 0f)
            }) {
                drawPath(glyphB, color = letterColor)
                drawPath(glyphO2, color = letterColor)
                drawPath(glyphX, color = blueColor)
                drawPath(speed1, color = blueColor)
                drawPath(speed2, color = blueColor)
            }
        }
    }
}

/**
 * Slanted Electric-Blue Velocity Loading Bar matching `05_Loading/loading_animated_portrait_dark.svg`.
 */
@Composable
fun YonboxVelocityBar(
    modifier: Modifier = Modifier,
    width: Dp = 180.dp,
    height: Dp = 7.dp
) {
    val isDark = MaterialTheme.colorScheme.background.red < 0.5f
    val infinite = rememberInfiniteTransition(label = "yonbox_velocity_bar")
    val sweep by infinite.animateFloat(
        initialValue = -0.45f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "velocity_sweep"
    )

    val trackColor = if (isDark) YonboxColors.NeutralWhite.copy(alpha = 0.18f) else YonboxColors.BrandNavy.copy(alpha = 0.12f)
    val beamStart = YonboxColors.BrandBlue.copy(alpha = 0.2f)
    val beamCore = YonboxColors.BrandBlue
    val beamTip = Color(0xFF60A5FA)

    Canvas(
        modifier = modifier
            .width(width)
            .height(height)
    ) {
        val slant = size.height * 0.72f
        val trackPath = Path().apply {
            moveTo(slant, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width - slant, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(trackPath, color = trackColor)

        clipPath(trackPath) {
            val fillW = size.width * 0.56f
            val x = sweep * size.width
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(beamStart, beamCore, beamTip),
                    startX = x,
                    endX = x + fillW
                ),
                topLeft = Offset(x, 0f),
                size = Size(fillW, size.height)
            )
        }
    }
}

/**
 * Compact busy indicator used inside the Top Bar busy banner (slanted dual-speed beam).
 */
@Composable
fun YonboxLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 22.dp
) {
    val infinite = rememberInfiniteTransition(label = "yonbox_loader")
    val sweep by infinite.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(850, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "compact_loader"
    )

    val isDark = MaterialTheme.colorScheme.background.red < 0.5f
    val track = if (isDark) YonboxColors.NeutralWhite.copy(alpha = 0.18f) else YonboxColors.BrandNavy.copy(alpha = 0.12f)

    Canvas(modifier = modifier.width(size * 1.9f).height(size * 0.42f)) {
        val slant = this.size.height * 0.65f
        val path = Path().apply {
            moveTo(slant, 0f)
            lineTo(this.size.width, 0f)
            lineTo(this.size.width - slant, this.size.height)
            lineTo(0f, this.size.height)
            close()
        }
        drawPath(path, color = track)
        clipPath(path) {
            val fillW = this.size.width * 0.55f
            val x = sweep * this.size.width
            drawRect(
                color = YonboxColors.BrandBlue,
                topLeft = Offset(x, 0f),
                size = Size(fillW, this.size.height)
            )
        }
    }
}

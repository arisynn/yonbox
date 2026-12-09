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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.yonbox.app.ui.theme.YonboxColors

/**
 * Exact parsed official Yonbox SVG monogram paths from `Yonbox_SVG_Assets/android/adaptive-foreground-dark.svg`.
 */
object YonboxBrandPaths {
    const val SPEED_ORBIT =
        "M43 260 C17 287 26 320 113 315 C66 324 28 315 24 295 C19 281 32 270 43 260 Z " +
        "M413 250 C463 272 481 306 370 345 C433 309 464 293 413 250 Z " +
        "M39 265 C35 288 54 300 85 307 C49 306 35 294 39 265 Z"

    const val SPEED_HIGHLIGHT =
        "M113,226 L101,232 L99,234 L96,235 L93,238 L92,238 L85,244 L84,244 L75,253 L75,254 L72,257 L66,269 L68,264 L70,262 L72,258 L83,246 L84,246 L93,238 L94,238 L102,232 L105,231 L107,229 Z " +
        "M99,202 L89,209 L88,209 L85,212 L78,216 L70,223 L69,223 L66,226 L65,226 L59,232 L58,232 L42,248 L42,249 L38,253 L36,257 L33,260 L33,261 L31,263 L30,266 L28,268 L26,272 L26,274 L24,277 L24,281 L23,282 L23,291 L24,293 L25,286 L26,285 L27,280 L29,277 L31,269 L36,259 L41,253 L41,252 L44,249 L45,250 L41,257 L41,259 L39,263 L39,267 L38,268 L38,273 L39,274 L39,277 L39,275 L43,271 L44,269 L47,268 L48,270 L49,260 L50,259 L51,254 L57,242 L62,236 L62,235 L69,228 L69,227 L83,214 L84,214 L88,210 L89,210 Z"

    const val LETTER_Y =
        "M49 100 L123 100 L192 178 L252 92 C252 119 260 137 275 156 C237 187 205 241 172 288 L142 326 L164 282 L92 347 L163 217 Z"

    const val LETTER_B =
        "M397,139 L397,142 L394,151 L391,157 L385,165 L373,176 L371,177 L370,176 L367,179 L358,184 L352,186 L348,186 L347,187 L262,187 L256,190 L236,215 L218,240 L223,235 L234,227 L246,222 L273,222 L274,221 L337,221 L342,223 L348,229 L350,233 L348,239 L344,243 L334,248 L248,248 L242,250 L190,299 L182,305 L161,324 L132,347 L132,348 L339,348 L340,347 L345,347 L357,342 L362,338 L390,309 L395,303 L397,298 L397,293 L398,291 L397,290 L396,282 L388,273 L381,268 L373,264 L374,262 L380,259 L387,253 L393,243 L393,240 L394,239 L394,226 L393,223 L387,213 L375,200 L375,199 L368,192 L358,187 L364,185 L374,179 L380,174 L386,167 L393,155 L396,146 Z " +
        "M232,308 L241,291 L241,289 L250,272 L250,270 L259,252 L261,250 L265,250 L266,251 L265,252 L265,255 L264,256 L264,259 L263,260 L263,263 L262,264 L262,267 L261,268 L261,271 L260,272 L260,275 L258,281 L338,281 L344,284 L348,288 L350,292 L349,297 L340,306 L334,309 L233,309 Z"

    const val GAMEPAD_HEADSET =
        "M353,128 L351,128 L349,130 L349,132 L352,134 L354,133 L355,130 Z " +
        "M342,123 L341,124 L341,127 L342,128 L345,128 L346,126 L346,124 L345,123 Z " +
        "M309,123 L309,125 L310,126 L310,129 L309,130 L306,130 L304,131 L305,134 L311,134 L312,135 L312,139 L316,139 L316,137 L315,136 L315,133 L316,132 L320,132 L321,131 L320,130 L320,128 L317,128 L315,129 L314,128 L313,123 Z " +
        "M357,120 L355,122 L355,124 L356,125 L360,125 L361,122 L359,120 Z " +
        "M349,114 L347,116 L347,119 L350,120 L352,118 L352,116 L350,114 Z " +
        "M370,108 L363,101 L357,98 L354,98 L353,97 L347,97 L346,98 L343,98 L342,99 L340,99 L335,104 L331,104 L330,105 L325,105 L324,106 L319,106 L315,104 L310,104 L309,105 L306,105 L305,106 L303,106 L301,107 L299,109 L298,109 L293,114 L291,118 L291,120 L290,121 L290,125 L289,126 L289,133 L288,134 L288,156 L289,157 L289,159 L290,161 L296,167 L298,167 L299,168 L309,168 L313,165 L314,165 L319,160 L319,159 L322,156 L322,155 L326,151 L330,151 L331,150 L335,150 L336,149 L340,149 L341,148 L347,148 L351,150 L353,152 L363,157 L373,157 L377,155 L381,151 L383,147 L383,144 L384,143 L384,141 L383,140 L383,136 L382,135 L381,130 Z " +
        "M366,112 L366,113 L368,115 L376,131 L376,133 L378,137 L378,146 L376,148 L376,149 L372,152 L364,152 L358,149 L356,147 L353,146 L351,144 L349,144 L348,143 L344,143 L343,144 L338,144 L337,145 L333,145 L332,146 L327,146 L326,147 L323,147 L321,149 L320,149 L320,150 L313,158 L313,159 L308,163 L305,163 L304,164 L302,163 L299,163 L294,158 L293,156 L293,152 L292,151 L292,146 L293,145 L293,134 L294,133 L294,127 L295,126 L295,122 L297,118 L304,111 L306,110 L308,110 L309,109 L314,109 L317,111 L323,111 L324,110 L329,110 L330,109 L334,109 L335,108 L338,108 L343,103 L346,103 L347,102 L352,102 L353,103 L355,103 L359,105 Z " +
        "M305,93 L303,103 L308,102 L308,100 L309,99 L310,94 L316,86 L320,84 L324,84 L325,83 L336,83 L337,84 L340,84 L343,87 L345,91 L345,93 L346,95 L357,95 L365,99 L373,107 L382,125 L382,127 L383,129 L383,124 L382,123 L382,118 L381,117 L381,115 L376,105 L372,101 L372,100 L371,100 L364,94 L362,94 L358,92 L355,92 L354,91 L350,91 L347,85 L341,79 L339,78 L325,78 L321,80 L318,80 L312,83 L309,86 L309,87 L307,89 Z"

    const val GAMER_SILHOUETTE =
        "M435,76 L434,78 L434,82 L433,83 L432,88 L429,94 L427,96 L427,97 L432,97 L433,98 L435,98 L440,103 L440,105 L439,106 L433,101 L431,101 L430,100 L427,100 L426,99 L424,101 L424,102 L417,109 L419,109 L423,107 L433,107 L435,109 L435,111 L437,112 L437,114 L438,115 L437,116 L434,116 L434,119 L433,120 L433,122 L434,123 L433,124 L432,124 L429,121 L429,118 L428,117 L428,114 L427,113 L421,113 L418,115 L414,112 L408,118 L407,118 L402,122 L402,125 L403,126 L403,144 L402,145 L402,150 L401,151 L401,154 L400,155 L400,157 L398,160 L398,162 L395,168 L393,170 L391,174 L387,178 L387,180 L388,181 L388,183 L389,184 L390,189 L393,195 L395,197 L395,198 L398,201 L398,202 L405,209 L406,209 L413,215 L411,216 L407,214 L405,212 L401,210 L392,202 L404,214 L405,214 L414,222 L418,224 L422,228 L423,228 L426,231 L427,231 L430,234 L431,234 L441,243 L442,243 L448,249 L448,250 L453,255 L456,261 L458,263 L458,265 L462,273 L462,276 L463,277 L463,286 L462,287 L462,290 L460,294 L456,299 L456,300 L448,308 L447,308 L445,310 L449,307 L450,307 L455,302 L456,302 L462,295 L463,296 L463,301 L462,302 L462,304 L461,305 L461,307 L460,308 L459,313 L456,319 L454,321 L453,324 L450,327 L450,328 L437,341 L436,341 L434,343 L438,341 L441,338 L442,338 L449,332 L450,332 L460,322 L460,321 L466,315 L467,312 L469,310 L470,308 L470,306 L473,301 L473,298 L474,297 L474,292 L475,291 L475,279 L474,278 L474,274 L473,273 L473,271 L474,270 L481,284 L481,288 L482,289 L482,297 L481,298 L481,301 L480,302 L480,304 L479,305 L479,307 L477,311 L475,313 L473,317 L469,321 L469,322 L463,328 L469,322 L469,321 L473,317 L473,316 L477,311 L480,305 L480,303 L482,299 L482,294 L483,293 L483,289 L482,288 L482,270 L481,269 L481,266 L477,258 L475,256 L475,255 L465,245 L464,245 L456,239 L447,235 L445,233 L439,230 L437,230 L427,225 L425,223 L419,220 L409,210 L406,204 L406,192 L408,188 L406,187 L404,187 L402,185 L399,184 L397,182 L396,182 L392,179 L393,180 L393,182 L392,183 L390,180 L390,177 L389,176 L391,175 L395,177 L397,179 L399,179 L402,181 L404,181 L410,184 L413,184 L414,185 L416,185 L420,187 L427,188 L428,189 L433,189 L434,190 L442,190 L446,187 L446,185 L447,184 L447,181 L446,180 L446,174 L451,167 L449,164 L447,164 L446,163 L447,162 L449,162 L451,161 L454,158 L452,154 L452,150 L453,148 L459,142 L459,139 L458,139 L456,137 L452,135 L447,130 L447,129 L444,126 L443,124 L442,119 L443,118 L443,114 L444,113 L444,99 L442,95 L442,92 L441,91 L440,86 Z " +
        "M348,16 L346,16 L345,15 L342,15 L341,14 L338,14 L337,13 L332,13 L331,12 L303,12 L302,13 L297,13 L296,14 L293,14 L292,15 L289,15 L288,16 L286,16 L285,17 L280,18 L270,23 L267,23 L266,24 L264,24 L254,29 L252,29 L248,31 L246,33 L243,34 L241,36 L240,36 L238,38 L234,40 L230,44 L229,44 L219,54 L219,55 L215,59 L215,60 L212,63 L211,66 L209,68 L189,78 L186,81 L185,81 L182,84 L181,84 L172,93 L166,105 L166,113 L167,115 L172,120 L174,120 L175,121 L184,121 L190,118 L192,119 L188,123 L187,123 L182,127 L178,129 L176,129 L173,131 L171,131 L167,133 L164,133 L166,134 L168,134 L169,135 L174,135 L175,134 L180,134 L182,132 L183,133 L185,133 L186,132 L188,132 L192,130 L199,124 L200,124 L199,124 L195,128 L194,128 L192,130 L188,132 L186,132 L185,133 L183,133 L182,132 L186,130 L197,119 L197,118 L201,114 L202,115 L202,117 L203,114 L205,112 L206,109 L208,107 L210,103 L212,101 L213,102 L212,105 L213,104 L214,101 L216,99 L218,95 L221,92 L223,88 L226,85 L226,84 L229,81 L229,80 L239,70 L239,69 L241,68 L251,58 L252,58 L256,54 L257,54 L260,51 L261,51 L266,47 L278,41 L282,38 L284,38 L289,35 L291,36 L289,38 L284,40 L282,42 L281,42 L279,44 L275,46 L271,50 L270,50 L266,54 L265,54 L259,60 L263,56 L264,56 L272,49 L273,49 L281,43 L286,41 L288,39 L296,35 L298,35 L301,33 L303,33 L309,30 L312,30 L313,29 L316,29 L317,28 L320,28 L321,27 L327,27 L328,26 L336,26 L336,25 L330,25 L329,24 L312,24 L311,23 L312,22 L315,22 L316,21 L321,21 L322,20 L339,20 L341,21 L344,18 Z " +
        "M340,27 L340,28 L336,33 L335,36 L333,38 L327,50 L327,52 L324,58 L324,60 L322,64 L322,67 L320,71 L320,75 L325,75 L326,74 L337,74 L338,75 L348,75 L349,68 L350,67 L350,65 L351,64 L352,59 L354,56 L355,51 L359,43 L361,41 L362,38 L364,36 L366,32 L371,27 L371,26 L378,20 L384,17 L386,17 L387,16 L396,16 L397,17 L402,18 L405,20 L404,21 L396,21 L395,22 L391,22 L390,23 L388,23 L386,25 L379,25 L376,27 L381,27 L382,28 L387,28 L388,29 L395,30 L396,31 L401,32 L404,34 L406,34 L414,38 L416,40 L420,42 L423,45 L423,48 L424,49 L424,58 L423,59 L423,61 L422,62 L422,64 L421,66 L416,72 L416,73 L404,85 L403,85 L400,88 L394,91 L392,93 L388,95 L386,95 L386,96 L400,89 L402,87 L406,85 L414,78 L414,77 L418,73 L419,70 L421,68 L423,64 L423,62 L424,61 L424,58 L425,57 L425,49 L424,48 L426,47 L427,49 L428,49 L445,66 L445,67 L449,71 L449,72 L453,77 L454,80 L456,82 L458,87 L460,89 L463,95 L463,97 L465,100 L465,102 L466,103 L466,106 L467,107 L467,123 L466,124 L466,126 L465,127 L465,129 L464,131 L460,136 L461,136 L466,131 L467,128 L469,126 L471,122 L472,123 L471,128 L471,126 L472,125 L472,120 L473,119 L473,115 L476,112 L478,108 L478,105 L479,104 L479,92 L478,91 L478,88 L476,85 L476,83 L473,77 L471,75 L469,71 L466,68 L466,67 L454,55 L453,55 L449,51 L443,48 L441,46 L438,39 L430,30 L429,30 L427,28 L419,24 L417,24 L416,23 L413,23 L412,22 L409,22 L404,17 L403,17 L399,14 L397,14 L391,11 L387,11 L386,10 L381,10 L380,9 L372,9 L371,10 L366,10 L365,11 L362,11 L359,13 L357,13 L353,15 L351,17 L350,17 Z"

    // Exact parsed official Yonbox SVG wordmark paths from `Yonbox_SVG_Assets/logo/wordmark-dark.svg`
    // Native bounding box: x=[15..878] (w=863), y=[19..183] (h=164)
    const val WORD_Y =
        "M40,183 L100,136 L119,88 L195,19 L150,19 L102,63 L95,57 L64,19 L15,19 L23,24 L38,38 L41,43 L66,73 L77,88 L86,96 L85,97 L78,97 L77,98 L77,100 L73,107 L68,121 L64,128 L61,137 L57,144 L57,146 L53,153 L53,155 Z"

    const val WORD_O1 =
        "M288,69 L269,46 L265,43 L193,43 L190,44 L152,75 L151,81 L146,93 L135,128 L152,149 L155,151 L232,150 L270,123 Z " +
        "M168,120 L182,77 L186,73 L191,70 L254,70 L256,72 L256,75 L242,117 L237,121 L169,121 Z"

    const val WORD_N =
        "M433,43 L392,43 L399,53 L400,57 L383,108 L381,111 L356,70 L336,44 L307,44 L292,89 L292,92 L272,150 L275,151 L316,150 L310,143 L307,137 L319,102 L319,99 L322,90 L324,87 L326,88 L347,124 L364,147 L369,150 L399,150 L419,90 L419,87 L421,84 L421,81 L428,62 L428,59 L433,46 Z"

    const val WORD_B =
        "M410,150 L510,150 L541,126 L546,109 L535,96 L549,87 L552,84 L556,72 L555,66 L538,45 L533,43 L445,43 L429,91 L429,94 L423,110 L423,113 L412,144 L412,147 Z " +
        "M448,125 L452,111 L455,107 L456,108 L458,107 L509,107 L511,108 L516,114 L515,118 L505,126 L449,126 Z " +
        "M461,84 L462,77 L466,67 L520,67 L525,74 L525,76 L514,85 L462,85 Z"

    const val WORD_O2 =
        "M601,43 L568,69 L557,102 L557,105 L549,127 L568,150 L647,150 L673,130 L681,125 L685,121 L695,91 L695,88 L699,78 L701,69 L680,44 L678,43 Z " +
        "M582,120 L587,105 L587,102 L595,80 L595,77 L604,70 L667,70 L670,73 L660,102 L660,105 L656,117 L654,119 L650,121 L583,121 Z"

    const val WORD_X =
        "M701 42 L740 42 L765 67 L823 23 L878 23 L712 151 L650 170 L741 92 Z " +
        "M786 98 L849 156 L790 153 L762 119 Z"

    fun parseEvenOdd(d: String): Path {
        return PathParser().parsePathString(d).toPath().apply {
            fillType = PathFillType.EvenOdd
        }
    }
}

/**
 * Official SVG Wordmark ("YONBOX") rendered directly from `logo/wordmark-dark.svg`.
 * Supports smooth staggered per-letter reveal via [revealProgress] (0f..1f).
 */
@Composable
fun YonboxWordmark(
    modifier: Modifier = Modifier,
    height: Dp = 22.dp,
    revealProgress: Float = 1f
) {
    val isDark = MaterialTheme.colorScheme.background.red < 0.5f
    val bodyColor = if (isDark) YonboxColors.OffWhite else YonboxColors.DeepNavy
    val mintColor = if (isDark) YonboxColors.Mint else YonboxColors.LightAccent

    val letters = remember {
        listOf(
            YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_Y) to false,
            YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_O1) to false,
            YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_N) to false,
            YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_B) to false,
            YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_O2) to false,
            YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.WORD_X) to true
        )
    }

    // Native wordmark aspect ratio: width 868 / height 168 ≈ 5.1667
    val computedWidth = height * 5.17f

    Canvas(
        modifier = modifier
            .width(computedWidth)
            .height(height)
    ) {
        val sx = size.width / 868f
        val sy = size.height / 168f
        val s = minOf(sx, sy)
        val ox = (size.width - 868f * s) / 2f - 13f * s
        val oy = (size.height - 168f * s) / 2f - 17f * s

        letters.forEachIndexed { idx, (path, isAccent) ->
            // Stagger each letter cleanly across revealProgress 0..1
            val start = idx * 0.11f
            val span = 0.45f
            val p = ((revealProgress - start) / span).coerceIn(0f, 1f)
            if (p > 0.01f) {
                val dy = (1f - p) * 24f * s
                val color = (if (isAccent) mintColor else bodyColor).copy(alpha = p)
                withTransform({
                    translate(left = ox, top = oy + dy)
                    scale(s, s, pivot = Offset.Zero)
                }) {
                    drawPath(path = path, color = color)
                }
            }
        }
    }
}

/**
 * Animated Official Yonbox SVG Brand Logo (adapts to Light & Dark theme automatically).
 */
@Composable
fun YonboxAnimatedLogo(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    isActive: Boolean = true,
    showContainerBg: Boolean = false
) {
    val isDark = MaterialTheme.colorScheme.background.red < 0.5f

    val speedOrbitPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.SPEED_ORBIT) }
    val speedHighlightPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.SPEED_HIGHLIGHT) }
    val letterYPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.LETTER_Y) }
    val letterBPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.LETTER_B) }
    val silhouettePath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.GAMER_SILHOUETTE) }
    val gamepadPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.GAMEPAD_HEADSET) }

    val infinite = rememberInfiniteTransition(label = "yonbox_brand_ambient")
    val pulse by infinite.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "brand_pulse"
    )
    val orbitAlpha by infinite.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbit_glow"
    )

    val mintColor = if (isDark) YonboxColors.Mint else YonboxColors.LightAccent
    val bodyColor = if (isDark) YonboxColors.OffWhite else YonboxColors.DeepNavy
    val containerColor = if (isDark) YonboxColors.DeepNavy else Color(0xFFEAF3F1)

    Canvas(modifier = modifier.size(size)) {
        val dim = this.size.minDimension
        if (showContainerBg) {
            drawRoundRect(
                color = containerColor,
                cornerRadius = CornerRadius(dim * 0.24f, dim * 0.24f)
            )
        }

        val padding = if (showContainerBg) dim * 0.12f else dim * 0.04f
        val avail = dim - padding * 2f
        val scaleFactor = avail / 500f
        val ox = (this.size.width - 500f * scaleFactor) / 2f
        val oy = (this.size.height - 360f * scaleFactor) / 2f

        val activeScale = if (isActive) pulse else 1f
        withTransform({
            scale(activeScale, activeScale, pivot = center)
            translate(left = ox, top = oy)
            scale(scaleFactor, scaleFactor, pivot = Offset.Zero)
        }) {
            drawPath(silhouettePath, color = bodyColor.copy(alpha = 0.92f))
            drawPath(gamepadPath, color = bodyColor)
            drawPath(letterBPath, color = bodyColor)
            drawPath(speedHighlightPath, color = bodyColor.copy(alpha = 0.75f * orbitAlpha))
            drawPath(speedOrbitPath, color = mintColor.copy(alpha = orbitAlpha))
            drawPath(letterYPath, color = mintColor)
        }
    }
}

/**
 * Custom Yonbox SVG Loading Spinner built directly from the official `letter-y` mark
 * surrounded by an animated mint orbital arc.
 */
@Composable
fun YonboxLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 26.dp
) {
    val isDark = MaterialTheme.colorScheme.background.red < 0.5f
    val letterYPath = remember { YonboxBrandPaths.parseEvenOdd(YonboxBrandPaths.LETTER_Y) }

    val infinite = rememberInfiniteTransition(label = "yonbox_loader")
    val angle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "loader_spin"
    )
    val yPulse by infinite.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "loader_pulse"
    )

    val mintColor = if (isDark) YonboxColors.Mint else YonboxColors.LightAccent
    val trackColor = mintColor.copy(alpha = 0.2f)

    Canvas(modifier = modifier.size(size)) {
        val strokeW = (this.size.minDimension * 0.1f).coerceAtLeast(2.dp.toPx())
        val inset = strokeW / 2f
        val arcSize = Size(this.size.width - strokeW, this.size.height - strokeW)

        // Subtle track ring
        drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Round)
        )

        // Sweeping mint arc
        drawArc(
            color = mintColor,
            startAngle = angle,
            sweepAngle = 115f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokeW, cap = StrokeCap.Round)
        )

        // Center official 'Y' mark pulsing cleanly
        val innerDim = this.size.minDimension * 0.56f
        val scale = innerDim / 260f
        val ox = center.x - 160f * scale
        val oy = center.y - 215f * scale

        withTransform({
            scale(yPulse, yPulse, pivot = center)
            translate(left = ox, top = oy)
            scale(scale, scale, pivot = Offset.Zero)
        }) {
            drawPath(letterYPath, color = mintColor)
        }
    }
}

package id.yonbox.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Refined pure-SVG Lucide-precision icon system for Yonbox.
 * Every icon uses a strict 24x24 optical grid, 1.85dp rounded strokes,
 * mathematically centered arcs, and crisp filled dots where appropriate.
 */
object YonboxIcons {

    private fun svgIcon(
        name: String,
        strokePaths: List<String> = emptyList(),
        fillPaths: List<String> = emptyList(),
        strokeWidth: Float = 1.85f
    ): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
        for (d in strokePaths) {
            val nodes = PathParser().parsePathString(d).toNodes()
            builder.addPath(
                pathData = nodes,
                stroke = SolidColor(Color.White),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        for (d in fillPaths) {
            val nodes = PathParser().parsePathString(d).toNodes()
            builder.addPath(
                pathData = nodes,
                fill = SolidColor(Color.White),
                pathFillType = PathFillType.NonZero
            )
        }
        return builder.build()
    }

    private fun dot(cx: Float, cy: Float, r: Float = 1.05f): String =
        "M${cx - r},$cy a$r,$r 0 1,0 ${r * 2},0 a$r,$r 0 1,0 ${-r * 2},0"

    // === Navigation & Core Brand Icons ===

    /** Sleek ergonomic gamepad (Permainan tab) */
    val Gamepad: ImageVector by lazy {
        svgIcon(
            name = "Gamepad",
            strokePaths = listOf(
                "M17.32 5H6.68a4 4 0 0 0-3.978 3.59c-.006.052-.01.101-.017.152C2.604 9.416 2 14.456 2 16a3 3 0 0 0 3 3c1 0 1.5-.5 2-1l1.414-1.414A2 2 0 0 1 9.828 16h4.344a2 2 0 0 1 1.414.586L17 18c.5.5 1 1 2 1a3 3 0 0 0 3-3c0-1.545-.604-6.584-.685-7.258-.007-.05-.011-.1-.017-.151A4 4 0 0 0 17.32 5Z",
                "M6 11h4",
                "M8 9v4"
            ),
            fillPaths = listOf(
                dot(15.2f, 12.2f, 1.05f),
                dot(18.0f, 10.2f, 1.05f)
            )
        )
    }

    /** Crisp system tuning sliders (Sistem tab — distinct from Sun) */
    val Settings: ImageVector by lazy {
        svgIcon(
            name = "Settings",
            strokePaths = listOf(
                "M21 5h-7",
                "M10 5H3",
                "M14 3v4",
                "M21 12h-9",
                "M8 12H3",
                "M8 10v4",
                "M21 19h-5",
                "M12 19H3",
                "M16 17v4"
            )
        )
    }

    /** Clean symmetrical link/bridge icon (Koneksi tab) */
    val Connection: ImageVector by lazy {
        svgIcon(
            name = "Connection",
            strokePaths = listOf(
                "M9 17H7A5 5 0 0 1 7 7h2",
                "M15 7h2a5 5 0 1 1 0 10h-2",
                "M8 12h8"
            )
        )
    }

    /** Centered charging/power battery icon */
    val Battery: ImageVector by lazy {
        svgIcon(
            name = "Battery",
            strokePaths = listOf(
                "M15 7h1a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2h-2",
                "M6 7H4a2 2 0 0 0-2 2v6a2 2 0 0 0 2 2h1",
                "M11 7l-3 5h4l-3 5",
                "M22 11v2"
            )
        )
    }

    /** Precision thermometer with filled bulb */
    val Thermal: ImageVector by lazy {
        svgIcon(
            name = "Thermal",
            strokePaths = listOf(
                "M14 4v10.54a4 4 0 1 1-4 0V4a2 2 0 0 1 4 0Z",
                "M12 9v6"
            ),
            fillPaths = listOf(
                dot(12f, 17.5f, 1.6f)
            )
        )
    }

    /** Mathematically centered speedometer / FPS gauge */
    val Fps: ImageVector by lazy {
        svgIcon(
            name = "Fps",
            strokePaths = listOf(
                "M3.34 19a10 10 0 1 1 17.32 0",
                "M12 14l4.2-4.2"
            ),
            fillPaths = listOf(
                dot(12f, 14f, 1.45f)
            )
        )
    }

    /** Clean Focus / Do-Not-Disturb bell-off */
    val Focus: ImageVector by lazy {
        svgIcon(
            name = "Focus",
            strokePaths = listOf(
                "M8.7 3A6 6 0 0 1 18 8a21.3 21.3 0 0 0 .6 5",
                "M17 17H3s3-2 3-9a4.67 4.67 0 0 1 .3-1.7",
                "M10.3 21a1.94 1.94 0 0 0 3.4 0",
                "M2 2l20 20"
            )
        )
    }

    /** Clean Wi-Fi / Ping signal waves with crisp filled origin dot */
    val Network: ImageVector by lazy {
        svgIcon(
            name = "Network",
            strokePaths = listOf(
                "M2 8.82a15 15 0 0 1 20 0",
                "M5 12.86a10 10 0 0 1 14 0",
                "M8.5 16.43a5 5 0 0 1 7 0"
            ),
            fillPaths = listOf(
                dot(12f, 19.6f, 1.25f)
            )
        )
    }

    /** Clean security shield-check (Anti-Ban / Non-Root) */
    val NonRoot: ImageVector by lazy {
        svgIcon(
            name = "NonRoot",
            strokePaths = listOf(
                "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1Z",
                "M9 12l2 2 4-4"
            )
        )
    }

    /** Crisp focus-target per-app frame */
    val PerApp: ImageVector by lazy {
        svgIcon(
            name = "PerApp",
            strokePaths = listOf(
                "M3 7V5a2 2 0 0 1 2-2h2",
                "M17 3h2a2 2 0 0 1 2 2v2",
                "M21 17v2a2 2 0 0 1-2 2h-2",
                "M7 21H5a2 2 0 0 1-2-2v-2",
                "M9 7h6a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2Z"
            )
        )
    }

    /** Crisp 3-layer render scale stack */
    val RenderScale: ImageVector by lazy {
        svgIcon(
            name = "RenderScale",
            strokePaths = listOf(
                "M12.83 2.18a2 2 0 0 0-1.66 0L2.6 6.08a1 1 0 0 0 0 1.83l8.58 3.91a2 2 0 0 0 1.66 0l8.58-3.9a1 1 0 0 0 0-1.83Z",
                "M2 12a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 12",
                "M2 17a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 17"
            )
        )
    }

    /** Exact geometric Lucide rotate-ccw */
    val Restore: ImageVector by lazy {
        svgIcon(
            name = "Restore",
            strokePaths = listOf(
                "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
                "M3 3v5h5"
            )
        )
    }

    // === Utility & Action Icons ===

    val Play: ImageVector by lazy {
        svgIcon(
            name = "Play",
            strokePaths = listOf("M6 4l14 8-14 8V4Z")
        )
    }

    val Plus: ImageVector by lazy {
        svgIcon("Plus", listOf("M12 5v14", "M5 12h14"))
    }

    val Search: ImageVector by lazy {
        svgIcon(
            "Search",
            listOf(
                "M11 3a8 8 0 1 0 0 16a8 8 0 1 0 0 -16",
                "M21 21l-4.35-4.35"
            )
        )
    }

    val Close: ImageVector by lazy {
        svgIcon("Close", listOf("M18 6L6 18", "M6 6l12 12"))
    }

    val ChevronDown: ImageVector by lazy {
        svgIcon("ChevronDown", listOf("M6 9l6 6 6-6"))
    }

    val ChevronUp: ImageVector by lazy {
        svgIcon("ChevronUp", listOf("M18 15l-6-6-6 6"))
    }

    val Sun: ImageVector by lazy {
        svgIcon(
            "Sun",
            listOf(
                "M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0 -8",
                "M12 2v2",
                "M12 20v2",
                "M4.93 4.93l1.41 1.41",
                "M17.66 17.66l1.41 1.41",
                "M2 12h2",
                "M20 12h2",
                "M6.34 17.66l-1.41 1.41",
                "M19.07 4.93l-1.41 1.41"
            )
        )
    }

    val Moon: ImageVector by lazy {
        svgIcon("Moon", listOf("M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z"))
    }

    /** Crisp Lucide contrast icon for Auto System Theme */
    val AutoTheme: ImageVector by lazy {
        svgIcon(
            "AutoTheme",
            strokePaths = listOf("M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0 -20"),
            fillPaths = listOf("M12 18a6 6 0 0 0 0-12v12Z")
        )
    }

    val Info: ImageVector by lazy {
        svgIcon(
            "Info",
            strokePaths = listOf(
                "M12 2a10 10 0 1 0 0 20a10 10 0 1 0 0 -20",
                "M12 16v-4"
            ),
            fillPaths = listOf(dot(12f, 8.2f, 1.05f))
        )
    }

    val Bolt: ImageVector by lazy {
        svgIcon(
            "Bolt",
            listOf("M4 14a1 1 0 0 1-.78-1.63l9.9-10.2a.5.5 0 0 1 .86.46l-1.92 6.02A1 1 0 0 0 13 10h7a1 1 0 0 1 .78 1.63l-9.9 10.2a.5.5 0 0 1-.86-.46l1.92-6.02A1 1 0 0 0 11 14Z")
        )
    }

    val Sparkles: ImageVector by lazy {
        svgIcon(
            "Sparkles",
            listOf(
                "M9.937 15.5A2 2 0 0 0 8.5 14.063l-6.135-1.582a.5.5 0 0 1 0-.962L8.5 9.936A2 2 0 0 0 9.937 8.5l1.582-6.135a.5.5 0 0 1 .963 0L14.063 8.5A2 2 0 0 0 15.5 9.937l6.135 1.581a.5.5 0 0 1 0 .964L15.5 14.063a2 2 0 0 0-1.437 1.437l-1.582 6.135a.5.5 0 0 1-.963 0Z",
                "M20 3v4",
                "M22 5h-4"
            )
        )
    }

    val EyeOff: ImageVector by lazy {
        svgIcon(
            "EyeOff",
            listOf(
                "M10.733 5.076a10.744 10.744 0 0 1 11.205 6.575 1 1 0 0 1 0 .696 10.747 10.747 0 0 1-1.444 2.49",
                "M14.084 14.158a3 3 0 0 1-4.242-4.242",
                "M17.479 17.499a10.75 10.75 0 0 1-15.417-5.151 1 1 0 0 1 0-.696 10.75 10.75 0 0 1 4.446-5.143",
                "M2 2l20 20"
            )
        )
    }

    /** Crisp RAM/Cache cleaner icon (Lucide brush-cleaning) */
    val Broom: ImageVector by lazy {
        svgIcon(
            "Broom",
            listOf(
                "M16 22l-1-4",
                "M19 13.99a1 1 0 0 0 1-1V12a2 2 0 0 0-2-2h-3a1 1 0 0 1-1-1V4a2 2 0 0 0-4 0v5a1 1 0 0 1-1 1H6a2 2 0 0 0-2 2v.99a1 1 0 0 0 1 1",
                "M5 14h14l1.973 6.767A1 1 0 0 1 20 22H4a1 1 0 0 1-.973-1.233Z",
                "M8 22l1-4"
            )
        )
    }

    /** Crisp Snowflake icon for Frozen Apps */
    val Snowflake: ImageVector by lazy {
        svgIcon(
            "Snowflake",
            listOf(
                "M12 2v20",
                "M2 12h20",
                "M20 16l-4-4 4-4",
                "M4 8l4 4-4 4",
                "M16 4l-4 4-4-4",
                "M8 20l4-4 4 4"
            )
        )
    }

    /** Crisp Timer icon for "Buka 5 Menit" */
    val Timer: ImageVector by lazy {
        svgIcon(
            "Timer",
            listOf(
                "M10 2h4",
                "M12 14l3-3",
                "M12 6a8 8 0 1 0 0 16a8 8 0 1 0 0 -16"
            )
        )
    }

    val BellRing: ImageVector by lazy {
        svgIcon(
            "BellRing",
            listOf(
                "M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9",
                "M10.3 21a1.94 1.94 0 0 0 3.4 0",
                "M4 2C2.8 3.7 2 5.7 2 8",
                "M22 8c0-2.3-.8-4.3-2-6"
            )
        )
    }

    val Terminal: ImageVector by lazy {
        svgIcon(
            "Terminal",
            listOf(
                "M4 4h16a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2Z",
                "M7 9l3 3-3 3",
                "M12 15h5"
            )
        )
    }

    val Trash: ImageVector by lazy {
        svgIcon(
            "Trash",
            listOf(
                "M3 6h18",
                "M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6",
                "M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2",
                "M10 11v6",
                "M14 11v6"
            )
        )
    }

    val Unlink: ImageVector by lazy {
        svgIcon(
            "Unlink",
            listOf(
                "M18.84 12.25l1.72-1.71h-.02a5.004 5.004 0 0 0-.12-7.07 5.006 5.006 0 0 0-6.95 0l-1.72 1.71",
                "M5.17 11.75l-1.71 1.71a5.004 5.004 0 0 0 .12 7.07 5.006 5.006 0 0 0 6.95 0l1.71-1.71",
                "M8 2v3",
                "M2 8h3",
                "M16 19v3",
                "M19 16h3"
            )
        )
    }

    val Refresh: ImageVector by lazy {
        svgIcon(
            "Refresh",
            listOf(
                "M21 12a9 9 0 0 0-9-9 9.75 9.75 0 0 0-6.74 2.74L3 8",
                "M3 3v5h5",
                "M3 12a9 9 0 0 0 9 9 9.75 9.75 0 0 0 6.74-2.74L21 16",
                "M16 16h5v5"
            )
        )
    }

    val Heart: ImageVector by lazy {
        svgIcon(
            "Heart",
            listOf("M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7Z")
        )
    }

    val User: ImageVector by lazy {
        svgIcon(
            "User",
            listOf(
                "M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2",
                "M12 3a4 4 0 1 0 0 8a4 4 0 1 0 0 -8"
            )
        )
    }

    val Instagram: ImageVector by lazy {
        svgIcon(
            "Instagram",
            strokePaths = listOf(
                "M7 2h10a5 5 0 0 1 5 5v10a5 5 0 0 1-5 5H7a5 5 0 0 1-5-5V7a5 5 0 0 1 5-5Z",
                "M16 11.37A4 4 0 1 1 12.63 8 4 4 0 0 1 16 11.37Z"
            ),
            fillPaths = listOf(dot(17.5f, 6.5f, 1.0f))
        )
    }

    val Mail: ImageVector by lazy {
        svgIcon(
            "Mail",
            listOf(
                "M4 4h16a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2Z",
                "M22 7l-8.97 5.7a1.94 1.94 0 0 1-2.06 0L2 7"
            )
        )
    }

    val ExternalLink: ImageVector by lazy {
        svgIcon(
            "ExternalLink",
            listOf(
                "M15 3h6v6",
                "M10 14L21 3",
                "M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"
            )
        )
    }

    val Download: ImageVector by lazy {
        svgIcon(
            "Download",
            listOf(
                "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4",
                "M7 10l5 5 5-5",
                "M12 15V3"
            )
        )
    }

    val Update: ImageVector by lazy {
        svgIcon(
            "Update",
            listOf(
                "M12 3v12",
                "M7 10l5 5 5-5",
                "M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2"
            )
        )
    }

    val Check: ImageVector by lazy {
        svgIcon("Check", listOf("M20 6L9 17l-5-5"))
    }

    val Lock: ImageVector by lazy {
        svgIcon(
            "Lock",
            listOf(
                "M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2Z",
                "M7 11V7a5 5 0 0 1 10 0v4"
            )
        )
    }

    val Unlock: ImageVector by lazy {
        svgIcon(
            "Unlock",
            listOf(
                "M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2Z",
                "M7 11V7a5 5 0 0 1 9.9-1"
            )
        )
    }

    /** Crisp Lucide crown icon for free ADB-unlocked Premium tier */
    val Crown: ImageVector by lazy {
        svgIcon(
            "Crown",
            listOf(
                "M11.562 3.266a.5.5 0 0 1 .876 0L15.39 8.87a1 1 0 0 0 1.516.294L21.183 5.5a.5.5 0 0 1 .798.519l-2.834 10.246a1 1 0 0 1-.956.734H5.81a1 1 0 0 1-.957-.734L2.02 6.02a.5.5 0 0 1 .798-.519l4.276 3.664a1 1 0 0 0 1.516-.294Z",
                "M5 21h14"
            )
        )
    }

    val Image: ImageVector by lazy {
        svgIcon(
            "Image",
            listOf(
                "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2Z",
                "M21 15l-3.086-3.086a2 2 0 0 0-2.828 0L6 21"
            ),
            fillPaths = listOf(dot(9f, 9f, 1.5f))
        )
    }

    val Gauge: ImageVector by lazy { Fps }
}

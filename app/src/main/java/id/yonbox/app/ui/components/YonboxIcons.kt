package id.yonbox.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Custom Yonbox SVG Icon Set (12 official Yonbox brand icons + cohesive Lucide-style 1.65dp stroke icons).
 * All icons share a 24x24 viewport with crisp rounded caps & joins for a unified minimalist aesthetic.
 */
object YonboxIcons {

    private fun strokeIcon(name: String, vararg paths: String, strokeWidth: Float = 1.65f): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        )
        for (d in paths) {
            val nodes = PathParser().parsePathString(d).toNodes()
            builder.addPath(
                pathData = nodes,
                stroke = SolidColor(Color.White),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        return builder.build()
    }

    // === 12 Official Yonbox Custom SVG Icons ===

    val Gamepad: ImageVector by lazy {
        strokeIcon(
            "Gamepad",
            "M7 7h10c2 0 3 2 4 6l1 4c.4 2-2 3-3.5 1L16 15H8l-2.5 3C4 20 1.6 19 2 17l1-4c1-4 2-6 4-6Z",
            "M6 11v4M4 13h4",
            "M16 10.3a.7 .7 0 1 0 0 1.4a.7 .7 0 1 0 0 -1.4",
            "M19 12.3a.7 .7 0 1 0 0 1.4a.7 .7 0 1 0 0 -1.4"
        )
    }

    val Settings: ImageVector by lazy {
        strokeIcon(
            "Settings",
            "M12 9a3 3 0 1 0 0 6a3 3 0 1 0 0 -6",
            "M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M5 19l2-2M17 7l2-2"
        )
    }

    val Connection: ImageVector by lazy {
        strokeIcon(
            "Connection",
            "M9 15l6-6",
            "M8 17l-2 2a3.5 3.5 0 0 1-5-5l5-5a3.5 3.5 0 0 1 5 0",
            "M16 7l2-2a3.5 3.5 0 0 1 5 5l-5 5a3.5 3.5 0 0 1-5 0"
        )
    }

    val Battery: ImageVector by lazy {
        strokeIcon(
            "Battery",
            "M5 7h13a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2Z",
            "M22 10v4",
            "M11 9l-3 4h4l-2 3"
        )
    }

    val Thermal: ImageVector by lazy {
        strokeIcon(
            "Thermal",
            "M9 14V5a3 3 0 0 1 6 0v9a5 5 0 1 1-6 0Z",
            "M12 8v9M17 7h3M17 11h3",
            "M12 15.5a1.5 1.5 0 1 0 0 3a1.5 1.5 0 1 0 0 -3"
        )
    }

    val Fps: ImageVector by lazy {
        strokeIcon(
            "Fps",
            "M4 18a9 9 0 1 1 16 0",
            "M12 12l5-5M4 12h2M12 3v2M18 12h2",
            "M12 10.5a1.5 1.5 0 1 0 0 3a1.5 1.5 0 1 0 0 -3"
        )
    }

    val Focus: ImageVector by lazy {
        strokeIcon(
            "Focus",
            "M5 16h14l-2-3V9a5 5 0 0 0-10 0v4l-2 3Z",
            "M10 19a2 2 0 0 0 4 0",
            "M3 3l18 18"
        )
    }

    val Network: ImageVector by lazy {
        strokeIcon(
            "Network",
            "M3 9a14 14 0 0 1 18 0",
            "M6 12a9 9 0 0 1 12 0",
            "M9 15a5 5 0 0 1 6 0",
            "M12 18a1 1 0 1 0 0 2a1 1 0 1 0 0 -2"
        )
    }

    val NonRoot: ImageVector by lazy {
        strokeIcon(
            "NonRoot",
            "M12 3l9 4v5c0 5-4 8-9 10-5-2-9-5-9-10V7l9-4Z",
            "M8 12l3 3 5-6"
        )
    }

    val PerApp: ImageVector by lazy {
        strokeIcon(
            "PerApp",
            "M9 6h6a3 3 0 0 1 3 3v6a3 3 0 0 1-3 3H9a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3Z",
            "M9 12h6M12 9v6M3 9V5a2 2 0 0 1 2-2h4M21 15v4a2 2 0 0 1-2 2h-4"
        )
    }

    val RenderScale: ImageVector by lazy {
        strokeIcon(
            "RenderScale",
            "M12 3l9 5-9 5-9-5 9-5Z",
            "M3 12l9 5 9-5",
            "M3 16l9 5 9-5"
        )
    }

    val Restore: ImageVector by lazy {
        strokeIcon(
            "Restore",
            "M3 11a9 9 0 1 1 3 8",
            "M3 5v6h6",
            "M12 7v6l4 2"
        )
    }

    // === Matching Lucide-Style 1.65dp Minimal Utility Icons ===

    val Play: ImageVector by lazy {
        strokeIcon("Play", "M7 5.5l11 6.5-11 6.5V5.5Z")
    }

    val Plus: ImageVector by lazy {
        strokeIcon("Plus", "M12 5v14M5 12h14")
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search", "M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0 -14", "M20 20l-3.5-3.5")
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close", "M18 6L6 18M6 6l12 12")
    }

    val ChevronDown: ImageVector by lazy {
        strokeIcon("ChevronDown", "M6 9l6 6 6-6")
    }

    val ChevronUp: ImageVector by lazy {
        strokeIcon("ChevronUp", "M18 15l-6-6-6 6")
    }

    val Sun: ImageVector by lazy {
        strokeIcon(
            "Sun",
            "M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0 -8",
            "M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"
        )
    }

    val Moon: ImageVector by lazy {
        strokeIcon("Moon", "M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5Z")
    }

    val AutoTheme: ImageVector by lazy {
        strokeIcon("AutoTheme", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0 -18", "M12 3v18M12 8l5-2.5M12 12l6.5-3M12 16l5-2.5")
    }

    val Info: ImageVector by lazy {
        strokeIcon("Info", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0 -18", "M12 16v-4M12 8h.01")
    }

    val Bolt: ImageVector by lazy {
        strokeIcon("Bolt", "M13 2L4 14h7l-1 8 9-12h-7l1-8Z")
    }

    val Sparkles: ImageVector by lazy {
        strokeIcon(
            "Sparkles",
            "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8L12 3Z",
            "M19 16v4M17 18h4"
        )
    }

    val EyeOff: ImageVector by lazy {
        strokeIcon(
            "EyeOff",
            "M10.6 10.6a2 2 0 0 0 2.8 2.8",
            "M9.9 5.2A9.5 9.5 0 0 1 12 5c5 0 8.5 4.5 9.5 7-.4 1-1.3 2.5-2.7 3.8M6.6 6.6C4.4 8 3 10.2 2.5 12c1 2.5 4.5 7 9.5 7 1.6 0 3-.4 4.2-1",
            "M3 3l18 18"
        )
    }

    val Broom: ImageVector by lazy {
        strokeIcon(
            "Broom",
            "M19 3l-7 7",
            "M5 19l4-4M10 9l5 5-6 7H4v-5l6-7Z"
        )
    }

    val BellRing: ImageVector by lazy {
        strokeIcon(
            "BellRing",
            "M6 15h12l-1.5-2.5V9a4.5 4.5 0 0 0-9 0v3.5L6 15Z",
            "M10 18a2 2 0 0 0 4 0",
            "M4 8a8 8 0 0 1 2-3.5M20 8a8 8 0 0 0-2-3.5"
        )
    }

    val Terminal: ImageVector by lazy {
        strokeIcon("Terminal", "M4 6h16a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2Z", "M7 10l3 2.5L7 15M12 15h5")
    }

    val Trash: ImageVector by lazy {
        strokeIcon("Trash", "M4 7h16M10 11v6M14 11v6M6 7l1 12a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-12M9 7V4h6v3")
    }

    val Unlink: ImageVector by lazy {
        strokeIcon("Unlink", "M10 14l-2 2a3 3 0 0 1-4.2-4.2l2-2M14 10l2-2a3 3 0 0 1 4.2 4.2l-2 2M4 4l16 16")
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("Refresh", "M20 11a8 8 0 0 0-14.9-4M4 4v4h4M4 13a8 8 0 0 0 14.9 4M20 20v-4h-4")
    }

    val Heart: ImageVector by lazy {
        strokeIcon("Heart", "M12 20s-7.5-4.8-9-9.5C1.8 7 4.2 4 7.5 4c2 0 3.5 1 4.5 2.5C13 5 14.5 4 16.5 4c3.3 0 5.7 3 4.5 6.5C19.5 15.2 12 20 12 20Z")
    }

    val User: ImageVector by lazy {
        strokeIcon("User", "M12 5a4 4 0 1 0 0 8a4 4 0 1 0 0 -8", "M5 20a7 7 0 0 1 14 0")
    }

    val Instagram: ImageVector by lazy {
        strokeIcon(
            "Instagram",
            "M6 3h12a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3Z",
            "M12 8.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0 -7",
            "M17.2 6.8h.01"
        )
    }

    val ExternalLink: ImageVector by lazy {
        strokeIcon("ExternalLink", "M14 4h6v6M10 14L20 4M19 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1h5")
    }

    val Download: ImageVector by lazy {
        strokeIcon("Download", "M12 4v12M7 11l5 5 5-5M4 20h16")
    }

    val Update: ImageVector by lazy {
        strokeIcon("Update", "M12 3v9M8 8l4 4 4-4M4 16v3a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-3")
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check", "M5 13l4 4L19 7")
    }

    val Gauge: ImageVector by lazy { Fps }
}

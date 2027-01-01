package io.github.derlocke_ng.kiwi.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The network's line drawings, as the control page and Kiwi Server draw them (kiwi-server's
 * `lib/kiwiserver/areas.py`, ICONS): 24 by 24, stroked 1.8, round. Made from that file by a
 * script; who knows one knows the other.
 */
object AreaIcons {
    private val paths: Map<String, List<Pair<String, Float>>> = mapOf(
        "home" to listOf("M3 11l9-7 9 7" to 1.8f, "M5 10v10h14V10" to 1.8f, "M10 20v-6h4v6" to 1.8f),
        "people" to listOf("M5.8,8a3.2,3.2 0 1,0 6.4,0a3.2,3.2 0 1,0 -6.4,0" to 1.8f, "M3.5 19c.6-3.2 2.8-5 5.5-5s4.9 1.8 5.5 5" to 1.8f, "M14.5,9a2.5,2.5 0 1,0 5,0a2.5,2.5 0 1,0 -5,0" to 1.8f, "M15.5 14.2c2.4.2 4.2 1.9 4.8 4.8" to 1.8f),
        "phone" to listOf("M9,3h6a2,2 0 0 1 2,2v14a2,2 0 0 1 -2,2h-6a2,2 0 0 1 -2,-2v-14a2,2 0 0 1 2,-2z" to 1.8f, "M11 17.5h2" to 1.8f),
        "box" to listOf("M3 5h18v4H3z" to 1.8f, "M5 9v10h14V9" to 1.8f, "M10 13h4" to 1.8f),
        "shield" to listOf("M12 3l8 3v6c0 4.5-3.2 7.8-8 9-4.8-1.2-8-4.5-8-9V6z" to 1.8f),
        "link" to listOf("M10 14a4 4 0 0 0 5.7 0l3-3A4 4 0 0 0 13 5.3l-1 1" to 1.8f, "M14 10a4 4 0 0 0-5.7 0l-3 3A4 4 0 0 0 11 18.7l1-1" to 1.8f),
        "buoy" to listOf("M3,12a9,9 0 1,0 18,0a9,9 0 1,0 -18,0" to 1.8f, "M8,12a4,4 0 1,0 8,0a4,4 0 1,0 -8,0" to 1.8f, "M5.6 5.6l3.6 3.6M14.8 14.8l3.6 3.6M18.4 5.6l-3.6 3.6M9.2 14.8l-3.6 3.6" to 1.8f),
        "lock" to listOf("M7,11h10a2,2 0 0 1 2,2v6a2,2 0 0 1 -2,2h-10a2,2 0 0 1 -2,-2v-6a2,2 0 0 1 2,-2z" to 1.8f, "M8 11V8a4 4 0 0 1 8 0v3" to 1.8f),
        "screen" to listOf("M4.5,5h15a1.5,1.5 0 0 1 1.5,1.5v8a1.5,1.5 0 0 1 -1.5,1.5h-15a1.5,1.5 0 0 1 -1.5,-1.5v-8a1.5,1.5 0 0 1 1.5,-1.5z" to 1.8f, "M8 20h8M12 16v4" to 1.8f),
        "pulse" to listOf("M3 12h4l3-7 4 14 3-7h4" to 1.8f),
        "sliders" to listOf("M4 7h10M18 7h2M4 17h2M10 17h10" to 1.8f, "M14,7a2,2 0 1,0 4,0a2,2 0 1,0 -4,0" to 1.8f, "M6,17a2,2 0 1,0 4,0a2,2 0 1,0 -4,0" to 1.8f),
        "help" to listOf("M3,12a9,9 0 1,0 18,0a9,9 0 1,0 -18,0" to 1.8f, "M9.6 9.5a2.5 2.5 0 1 1 3.6 2.2c-.8.5-1.2 1-1.2 1.9M12 17h.01" to 1.8f),
        "more" to listOf("M5 12h.01M12 12h.01M19 12h.01" to 3f),
        "grid" to listOf("M5.5,4h4a1.5,1.5 0 0 1 1.5,1.5v4a1.5,1.5 0 0 1 -1.5,1.5h-4a1.5,1.5 0 0 1 -1.5,-1.5v-4a1.5,1.5 0 0 1 1.5,-1.5z" to 1.8f, "M14.5,4h4a1.5,1.5 0 0 1 1.5,1.5v4a1.5,1.5 0 0 1 -1.5,1.5h-4a1.5,1.5 0 0 1 -1.5,-1.5v-4a1.5,1.5 0 0 1 1.5,-1.5z" to 1.8f, "M5.5,13h4a1.5,1.5 0 0 1 1.5,1.5v4a1.5,1.5 0 0 1 -1.5,1.5h-4a1.5,1.5 0 0 1 -1.5,-1.5v-4a1.5,1.5 0 0 1 1.5,-1.5z" to 1.8f, "M14.5,13h4a1.5,1.5 0 0 1 1.5,1.5v4a1.5,1.5 0 0 1 -1.5,1.5h-4a1.5,1.5 0 0 1 -1.5,-1.5v-4a1.5,1.5 0 0 1 1.5,-1.5z" to 1.8f),
        "moon" to listOf("M20 14.5A8 8 0 0 1 9.5 4 8 8 0 1 0 20 14.5z" to 1.8f),
        "server" to listOf("M4.5,4h15a1.5,1.5 0 0 1 1.5,1.5v4a1.5,1.5 0 0 1 -1.5,1.5h-15a1.5,1.5 0 0 1 -1.5,-1.5v-4a1.5,1.5 0 0 1 1.5,-1.5z" to 1.8f, "M4.5,13h15a1.5,1.5 0 0 1 1.5,1.5v4a1.5,1.5 0 0 1 -1.5,1.5h-15a1.5,1.5 0 0 1 -1.5,-1.5v-4a1.5,1.5 0 0 1 1.5,-1.5z" to 1.8f, "M7 7.5h.01M7 16.5h.01" to 1.8f),
        "stack" to listOf("M12 3l9 5-9 5-9-5z" to 1.8f, "M3 12l9 5 9-5" to 1.8f, "M3 16l9 5 9-5" to 1.8f),
        "plus" to listOf("M12 5v14M5 12h14" to 1.8f),
        "dots" to listOf("M12 5h.01M12 12h.01M12 19h.01" to 3f),
        // not in areas.py: a page that opens outside (the browser, the control page)
        "menu" to listOf("M4 7h16M4 12h16M4 17h16" to 2f),
        "refresh" to listOf("M19.5 12a7.5 7.5 0 1 1-2.2-5.3" to 1.8f, "M19.5 4.5v4h-4" to 1.8f),
        "go" to listOf("M9 5l7 7-7 7" to 1.8f),
        // what lies in a folder of a backup, as the page draws it (uihtml.py, FILE_ICONS)
        "folder" to listOf("M3 6.5h6l2 2.2h10v10H3z" to 1.8f),
        "image" to listOf("M5,4.5h14a1.5,1.5 0 0 1 1.5,1.5v12a1.5,1.5 0 0 1 -1.5,1.5h-14a1.5,1.5 0 0 1 -1.5,-1.5v-12a1.5,1.5 0 0 1 1.5,-1.5z" to 1.8f, "M7.1,9.4a1.5,1.5 0 1,0 3,0a1.5,1.5 0 1,0 -3,0" to 1.8f, "M4 17l5-4.6 3.4 3 3.2-3.6 5 5" to 1.8f),
        "video" to listOf("M5,5h14a1.5,1.5 0 0 1 1.5,1.5v11a1.5,1.5 0 0 1 -1.5,1.5h-14a1.5,1.5 0 0 1 -1.5,-1.5v-11a1.5,1.5 0 0 1 1.5,-1.5z" to 1.8f, "M10 9.3v5.4l4.6-2.7z" to 1.8f),
        "doc" to listOf("M6 3.5h8l4 4v13H6zM14 3.5v4h4M9 12h6M9 15.5h6" to 1.8f),
        "out" to listOf("M14 4h6v6" to 1.8f, "M20 4l-9 9" to 1.8f, "M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5" to 1.8f),
    )

    private val made = mutableMapOf<String, ImageVector>()

    /** The drawing [name] (home, server, grid, phone, people, shield, link, box, buoy, lock, screen, pulse, sliders, stack, help, plus, dots…). */
    operator fun get(name: String): ImageVector = made.getOrPut(name) {
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            // a name Kiwi does not know yet (a new area of the control node): a plain dot
            (paths[name] ?: listOf("M12 12m-3 0a3 3 0 1 0 6 0a3 3 0 1 0-6 0" to 1.8f)).forEach { (d, wide) ->
                addPath(
                    PathParser().parsePathString(d).toNodes(),
                    fill = null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = wide,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
    }
}

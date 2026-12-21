package com.stickerbook.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** Thin line icons, drawn from SVG paths (24 × 24). */
object Icons {
    private fun line(name: String, vararg paths: String): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
            for (d in paths) addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()

    val Gear = line(
        "gear",
        "M12 8.8a3.2 3.2 0 1 0 0 6.4a3.2 3.2 0 1 0 0-6.4z",
        "M12 5a7 7 0 1 0 0 14a7 7 0 1 0 0-14z",
        "M12 2.8v2.2M12 19v2.2M2.8 12h2.2M19 12h2.2M5.5 5.5l1.6 1.6M16.9 16.9l1.6 1.6M5.5 18.5l1.6-1.6M16.9 7.1l1.6-1.6",
    )
    val Gallery = line(
        "gallery",
        "M6 3h12a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3z",
        "M8.5 6.7a1.8 1.8 0 1 0 0 3.6a1.8 1.8 0 1 0 0-3.6z",
        "M21 15.5l-5-5L5 21",
    )
    val Camera = line(
        "camera",
        "M3 8.5A2.5 2.5 0 0 1 5.5 6h2l1.6-2h5.8l1.6 2h2A2.5 2.5 0 0 1 21 8.5v9a2.5 2.5 0 0 1-2.5 2.5h-13A2.5 2.5 0 0 1 3 17.5z",
        "M12 9.2a3.8 3.8 0 1 0 0 7.6a3.8 3.8 0 1 0 0-7.6z",
    )
    val Download = line("download", "M12 4v11", "M7 10.5l5 5l5-5", "M5 20h14")
    val Share = line(
        "share",
        "M18 3.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5z",
        "M6 9.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5z",
        "M18 15.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5z",
        "M8.2 10.8l7.6-4.1M8.2 13.2l7.6 4.1",
    )
    val Trash = line("trash", "M4 7h16", "M10 11v6M14 11v6", "M6 7l1 12a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2l1-12", "M9 7V4h6v3")

    val Flip = line("flip", "M4 12a8 8 0 0 1 13.7-5.6L20 8.5", "M20 4v4.5h-4.5", "M20 12a8 8 0 0 1-13.7 5.6L4 15.5", "M4 20v-4.5h4.5")
    val Expand = line("expand", "M14 4h6v6", "M10 20H4v-6", "M20 4l-6.5 6.5", "M4 20l6.5-6.5")
    val Shrink = line("shrink", "M20 10h-6V4", "M4 14h6v6", "M14 10l6.5-6.5", "M10 14l-6.5 6.5")
    val Plus = line("plus", "M12 5v14", "M5 12h14")
    val Search = line("search", "M11 4.5a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0-13z", "M20 20l-4.2-4.2")
    val Back = line("back", "M15 5l-7 7l7 7")
    val Close = line("close", "M7 7l10 10", "M17 7L7 17")
    val Pen = line("pen", "M14.5 5.5l4 4", "M4 20l1-4.5L15.8 4.7a2.1 2.1 0 0 1 3 0l.5.5a2.1 2.1 0 0 1 0 3L8.5 19L4 20z")
    val Bullets = line("bullets", "M10 6h10M10 12h10M10 18h10", "M4.5 5.2a0.8 0.8 0 1 0 0 1.6a0.8 0.8 0 1 0 0-1.6z", "M4.5 11.2a0.8 0.8 0 1 0 0 1.6a0.8 0.8 0 1 0 0-1.6z", "M4.5 17.2a0.8 0.8 0 1 0 0 1.6a0.8 0.8 0 1 0 0-1.6z")
    val Checklist = line("checklist", "M4.6 4h3.8A1.6 1.6 0 0 1 10 5.6v3.8A1.6 1.6 0 0 1 8.4 11H4.6A1.6 1.6 0 0 1 3 9.4V5.6A1.6 1.6 0 0 1 4.6 4z", "M4.8 7.6l1.4 1.4l2.4-2.6", "M13 7.5h8", "M3 14h7v7H3z", "M13 17.5h8")
    val Open = line("open", "M14 4h6v6", "M20 4l-9 9", "M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5")
    val LinkIcon = line("link", "M10 14a4.5 4.5 0 0 0 6.4 0l3.2-3.2a4.5 4.5 0 0 0-6.4-6.4L12 5.6", "M14 10a4.5 4.5 0 0 0-6.4 0l-3.2 3.2a4.5 4.5 0 0 0 6.4 6.4l1.2-1.2")
    val Check = line("check", "M5 12.5l4.5 4.5L19 7")
    val Star = line("star", "M12 3.6l2.6 5.3 5.8 0.8-4.2 4.1 1 5.8L12 16.9l-5.2 2.7 1-5.8-4.2-4.1 5.8-0.8z")
    val Split = line("split", "M5 3h6a2 2 0 0 1 2 2v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z", "M13 13h6a2 2 0 0 1 2 2v4a2 2 0 0 1-2 2h-4a2 2 0 0 1-2-2z")
}

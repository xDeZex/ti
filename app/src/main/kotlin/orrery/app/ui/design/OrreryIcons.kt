package orrery.app.ui.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** [lines] are SVG paths on a 24 by 24 grid, drawn as 2 dp strokes; `Icon` gives them their colour. */
private fun icon(name: String, vararg lines: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        lines.forEach {
            addPath(
                addPathNodes(it),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

/** A ring. */
private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

/** A disc: its stroke fills all but the very middle, which the second line does. */
private fun dot(x: Float, y: Float, r: Float) = circle(x, y, r - 1) + "M$x ${y}h0.01"

/** The app's own icons. They stand beside a label or carry a description; none says anything by itself. */
object OrreryIcons {
    val Back = icon("Back", "M20 12H4", "M11 5l-7 7 7 7")
    val Close = icon("Close", "M6 6l12 12", "M18 6L6 18")
    val More = icon("More", dot(12f, 5f, 1.8f), dot(12f, 12f, 1.8f), dot(12f, 19f, 1.8f))
    val Chevron = icon("Chevron", "M9 5l7 7-7 7")
    val ChevronDown = icon("ChevronDown", "M5 9l7 7 7-7")

    /** Takes the last digit back. */
    val Backspace = icon("Backspace", "M8 5h13v14H8l-6-7z", "M11 9l6 6", "M17 9l-6 6")

    val Tick = icon("Tick", "M4 12.5l5.5 5.5L20 6.5")
    val Undo = icon("Undo", "M8 4L3 9l5 5", "M3 9h11a5.5 5.5 0 0 1 0 11h-4")
    val Redo = icon("Redo", "M16 4l5 5-5 5", "M21 9H10a5.5 5.5 0 0 0 0 11h4")

    /** A ring with its middle marked: here and now. */
    val Now = icon("Now", circle(12f, 12f, 9f), dot(12f, 12f, 2.5f))

    /** A star. */
    val Score = icon("Score", "M12 3l2.7 5.7 6.3 .8-4.6 4.3 1.2 6.2L12 17l-5.6 3 1.2-6.2L3 9.5l6.3-.8z")

    /** Two people. */
    val Players = icon(
        "Players",
        circle(9f, 7.5f, 3.5f),
        "M2.5 20v-1a5 5 0 0 1 5-5h3a5 5 0 0 1 5 5v1",
        "M16 4.3a3.5 3.5 0 0 1 0 6.4",
        "M18.5 14.4a5 5 0 0 1 3 4.6v1",
    )

    /** A toolbox. */
    val Tools = icon("Tools", "M3 9h18v11H3z", "M8 9V5h8v4", "M3 14h18", "M12 12.5v3")

    /** A stopwatch. */
    val Timer = icon("Timer", circle(12f, 13.5f, 7.5f), "M12 13.5V9.5", "M10 2.5h4", "M12 2.5V6", "M18 7.5l1.5-1.5")

    /** A table from above, with a seat on each side. */
    val Table = icon("Table", "M7 7h10v10H7z", "M10 3h4", "M10 21h4", "M3 10v4", "M21 10v4")

    /** A die. */
    val Odds = icon("Odds", "M4 4h16v16H4z", dot(8.5f, 8.5f, 1.8f), dot(12f, 12f, 1.8f), dot(15.5f, 15.5f, 1.8f))

    /** Crossed swords. */
    val Combat = icon("Combat", "M4 4l16 16", "M18.5 13.5l-5 5", "M20 4L4 20", "M5.5 13.5l5 5")

    /** An open book. */
    val Rules =
        icon("Rules", "M12 6.5C10 5 7 4.5 3 5v14c4-.5 7 0 9 1.5 2-1.5 5-2 9-1.5V5c-4-.5-7 0-9 1.5z", "M12 6.5v14")

    /** A pair of scales. */
    val Laws = icon(
        "Laws",
        "M12 3v18",
        "M8 21h8",
        "M5 6h14",
        "M5 6l-3 8a3 3 0 0 0 6 0z",
        "M19 6l-3 8a3 3 0 0 0 6 0z",
    )

    /** Points on a line, with what happened beside them. */
    val Timeline =
        icon("Timeline", circle(5f, 5f, 2f), "M5 7v10", circle(5f, 19f, 2f), "M11 5h10", "M11 12h6", "M11 19h10")

    /** A chair from the side. */
    val Seats = icon("Seats", "M6 3v18", "M6 13h12v8")

    /** A flag planted. */
    val Expedition = icon("Expedition", "M5 21V4h14l-3.5 4.5L19 13H5")

    /** A die. */
    val Devices = icon("Devices", "M3 6h11v12H3z", "M17 9h4v11h-4z")

    val Games = icon(
        "Games",
        "M6.5 3h11a3.5 3.5 0 0 1 3.5 3.5v11a3.5 3.5 0 0 1-3.5 3.5h-11A3.5 3.5 0 0 1 3 17.5v-11A3.5 3.5 0 0 1 6.5 3z",
        dot(8f, 8f, 1.5f),
        dot(12f, 12f, 1.5f),
        dot(16f, 16f, 1.5f),
    )

    /** Three tiles of the map. */
    val Galaxy = icon(
        "Galaxy",
        "M12 3.5l4 2.3v4.6l-4 2.3-4-2.3V5.8z",
        "M8 10.4l4 2.3v4.6l-4 2.3-4-2.3v-4.6z",
        "M16 10.4l4 2.3v4.6l-4 2.3-4-2.3v-4.6z",
    )

    /** A box with a lid. */
    val Archive = icon("Archive", "M3 4h18v5H3z", "M5 9v11h14V9", "M10 13h4")
    val About = icon("About", circle(12f, 12f, 9f), "M12 11v5.5", dot(12f, 7.5f, 1.3f))
    val Pause = icon("Pause", "M9 5v14", "M15 5v14")
    val Resume = icon("Resume", "M8 5l11 7-11 7z")
    val Sun = icon(
        "Sun",
        circle(12f, 12f, 4f),
        "M12 2v2",
        "M12 20v2",
        "M2 12h2",
        "M20 12h2",
        "M4.9 4.9l1.4 1.4",
        "M17.7 17.7l1.4 1.4",
        "M4.9 19.1l1.4-1.4",
        "M17.7 6.3l1.4-1.4",
    )
    val Moon = icon("Moon", "M20.5 14.5A9 9 0 1 1 9.5 3.5a7 7 0 0 0 11 11z")

    /** Turn the middle of the table round. */
    val Turn = icon("Turn", "M20 12a8 8 0 1 1-2.5-5.8L20 8.5", "M20 3.5v5h-5")

    /** Move everything one place along. */
    val Shift = icon("Shift", "M3 8h17", "M16 4l4 4-4 4", "M21 16H4", "M8 12l-4 4 4 4")
    val Search = icon("Search", circle(10.5f, 10.5f, 6.5f), "M15.5 15.5L21 21")
    val Add = icon("Add", "M12 4v16", "M4 12h16")
    val Share =
        icon(
            "Share",
            circle(18f, 5f, 2.5f),
            circle(6f, 12f, 2.5f),
            circle(18f, 19f, 2.5f),
            "M8.2 10.7l7.6-4.4",
            "M8.2 13.3l7.6 4.4",
        )

    /** A bin. */
    val Delete = icon("Delete", "M4 6h16", "M9 6V3h6v3", "M6 6l1 15h10l1-15", "M10 10.5v6", "M14 10.5v6")

    /** Out of the tray. */
    val Export = icon("Export", "M12 15V3", "M7 8l5-5 5 5", "M4 15v5h16v-5")
}

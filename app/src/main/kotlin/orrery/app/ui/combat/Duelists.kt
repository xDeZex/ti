package orrery.app.ui.combat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import orrery.app.ui.design.NameSize
import orrery.app.ui.design.SeatGlyph
import orrery.app.ui.design.forName
import orrery.app.ui.design.playerColor
import orrery.combat.Matchup
import orrery.combat.Side
import orrery.game.Seat
import orrery.game.log.GameState

/** The two who fight, as far as the game knows them. A side nobody is known for goes by what it does. */
internal class Duelists(private val seats: Map<Side, Seat> = emptyMap()) {
    fun seat(side: Side): Seat? = seats[side]

    fun name(side: Side): String = seats[side]?.name ?: side.label

    /** For where only words say which side that is. */
    fun inFull(side: Side): String = seats[side]?.let { "${it.name} (${side.label.lowercase()})" } ?: side.label
}

/** Who fights [matchup]. One player on both sides would tell nobody which is which. */
internal fun GameState?.duelists(matchup: Matchup): Duelists {
    val game = this ?: return Duelists()
    val seats = Side.entries.mapNotNull { side -> game.playerOf(matchup.party(side))?.let { side to it } }.toMap()
    return if (seats.values.distinctBy { it.id }.size == seats.size) Duelists(seats) else Duelists()
}

/** For all that is said and rolled on the battle screen. */
internal val LocalDuelists = compositionLocalOf { Duelists() }

/** The colour of who plays [side], for what is theirs; null where nobody is known. */
@Composable
internal fun tintOf(side: Side): Color? = LocalDuelists.current.seat(side)?.let { playerColor(it.color) }

/** [text] about [side], behind the glyph of its player. It shrinks before a word breaks, and is cut last of all. */
@Composable
internal fun OfSide(
    side: Side,
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    lines: Int = 2,
) = Row(modifier, Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    LocalDuelists.current.seat(side)?.let { seat ->
        val glyph = with(LocalDensity.current) { style.fontSize.toDp() * 0.8f }
        SeatGlyph(seat.color, Modifier.size(glyph))
    }
    Text(
        text,
        color = color,
        maxLines = lines,
        autoSize = if (lines == 1) {
            TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = style.fontSize)
        } else {
            NameSize(style.fontSize)
        },
        style = style.forName(),
    )
}

package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.StillTheme
import orrery.app.TABLET
import orrery.app.shoot
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.Advice

/** A phone's width, and tall enough for every component on one sheet. */
private const val TALL_PHONE = "w411dp-h1400dp-port-420dpi"

private val Seats = listOf("Anna", "Ben", "Cleo", "Dag", "Maximiliana Featherstone", "Finn", "Gro", "Hugo")
    .mapIndexed { index, name -> Seat(SeatId(index), name, PlayerColor.entries[index]) }

private val Passed = setOf(SeatId(3), SeatId(4), SeatId(6))

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignShots {
    @get:Rule
    val compose = createComposeRule()

    @Test
    @Config(qualifiers = TALL_PHONE)
    fun phone() = shoot("design-phone", day = false)

    @Test
    @Config(qualifiers = TALL_PHONE)
    fun phoneDay() = shoot("design-phone-day", day = true)

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("design-tablet", day = false)

    @Test
    @Config(qualifiers = TABLET)
    fun tabletDay() = shoot("design-tablet-day", day = true)

    private fun shoot(name: String, day: Boolean) {
        compose.setContent { StillTheme(day) { Window { Sheet() } } }
        compose.shoot(name)
    }
}

@Composable
private fun Sheet() {
    if (LocalExpanded.current) {
        Row(Modifier.padding(24.dp), Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) { SeatsPart() }
            Column(Modifier.weight(1f), Arrangement.spacedBy(16.dp)) {
                RingsPart()
                InputPart()
            }
            Column(Modifier.width(320.dp), Arrangement.spacedBy(16.dp)) { PadPart() }
        }
    } else {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
            SeatsPart()
            RingsPart()
            InputPart()
            PadPart()
        }
    }
}

@Composable
private fun SeatsPart() {
    Text("Orrery 0123456789", style = MaterialTheme.typography.headlineLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PlayerColor.entries.forEach { SeatGlyph(it, Modifier.size(32.dp)) }
    }
    Seats.take(if (LocalExpanded.current) Seats.size else 5).forEach { seat ->
        SeatTile(seat, active = seat.id == SeatId(1), passed = seat.id in Passed, Modifier.fillMaxWidth()) {
            Text("${seat.id.index + 3}", style = MaterialTheme.typography.headlineLarge)
        }
    }
}

@Composable
private fun RingsPart() {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        InitiativeRing(Seats, SeatId(1), SeatId(2), Passed, Modifier.size(96.dp))
        InitiativeRing(Seats, SeatId(1), SeatId(2), Passed, Modifier.size(240.dp))
    }
}

@Composable
private fun InputPart() {
    Stepper("Command tokens", 3, {}, 0..16, Modifier.fillMaxWidth())
    Stepper("Trade goods", 0, {}, 0..99, Modifier.fillMaxWidth())
    AdviceSheet(listOf(Advice("passed", "Ben has passed this round.")), {}, {})
}

@Composable
private fun PadPart() {
    NumberPad(42, {})
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (turns in 0..3) {
            Rotated(turns) { Text("Turn $turns", style = MaterialTheme.typography.titleLarge) }
        }
    }
}

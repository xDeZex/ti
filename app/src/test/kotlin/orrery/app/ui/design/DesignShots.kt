package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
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
import orrery.app.PHONE
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.StillTheme
import orrery.app.TABLET
import orrery.app.shoot
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId
import orrery.game.log.Advice

/** A phone's width, and tall enough for every component on one sheet. */
private const val TALL_PHONE = "w411dp-h1400dp-port-420dpi"

/** For the sheet that is longer still. */
private const val TALLER_PHONE = "w411dp-h1800dp-port-420dpi"

/** A tablet's width, as tall as a sheet of rows at 64 dp needs. */
private const val TALL_TABLET = "w1280dp-h1200dp-land-hdpi"

private val Seats = listOf("Anna", "Ben", "Cleo", "Dag", "Maximiliana Featherstone", "Finn", "Gro", "Hugo")
    .mapIndexed { index, name -> Seat(SeatId(index), name, PlayerColor.entries[index]) }

private val Passed = setOf(SeatId(3), SeatId(4), SeatId(6))

private val Phases = listOf("Strategy", "Action", "Status", "Agenda")

private val LookUps = listOf(
    MenuAct("Table view", OrreryIcons.Table) {},
    MenuAct("Combat odds", OrreryIcons.Combat) {},
    MenuAct("Rules", OrreryIcons.Rules) {},
)

/** Every component in every state, over several sheets. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DesignShots {
    @get:Rule
    val compose = createComposeRule()

    private fun shoot(name: String, day: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { StillTheme(day) { Window(content) } }
        compose.shoot(name)
    }

    @Test
    @Config(qualifiers = TALL_PHONE)
    fun phone() = shoot("design-phone") { Sheet() }

    @Test
    @Config(qualifiers = TALL_PHONE)
    fun phoneDay() = shoot("design-phone-day", day = true) { Sheet() }

    @Test
    @Config(qualifiers = TABLET)
    fun tablet() = shoot("design-tablet") { Sheet() }

    @Test
    @Config(qualifiers = TABLET)
    fun tabletDay() = shoot("design-tablet-day", day = true) { Sheet() }

    @Test
    @Config(qualifiers = TALL_PHONE)
    fun rowsPhone() = shoot("design-rows-phone") { Rows() }

    @Test
    @Config(qualifiers = TALL_PHONE)
    fun rowsPhoneDay() = shoot("design-rows-phone-day", day = true) { Rows() }

    @Test
    @Config(qualifiers = TALL_TABLET)
    fun rowsTablet() = shoot("design-rows-tablet") { Rows() }

    @Test
    @Config(qualifiers = TALL_TABLET)
    fun rowsTabletDay() = shoot("design-rows-tablet-day", day = true) { Rows() }

    @Test
    @Config(qualifiers = TALLER_PHONE)
    fun choicesPhone() = shoot("design-choices-phone") { Choices() }

    @Test
    @Config(qualifiers = TALLER_PHONE)
    fun choicesPhoneDay() = shoot("design-choices-phone-day", day = true) { Choices() }

    @Test
    @Config(qualifiers = TALL_TABLET)
    fun choicesTablet() = shoot("design-choices-tablet") { Choices() }

    @Test
    @Config(qualifiers = TALL_TABLET)
    fun choicesTabletDay() = shoot("design-choices-tablet-day", day = true) { Choices() }

    @Test
    @Config(qualifiers = TALL_PHONE)
    fun stagePhone() = shoot("design-stage-phone") { Stages() }

    @Test
    @Config(qualifiers = TALL_PHONE)
    fun stagePhoneDay() = shoot("design-stage-phone-day", day = true) { Stages() }

    @Test
    @Config(qualifiers = TALL_TABLET)
    fun stageTablet() = shoot("design-stage-tablet") { Stages() }

    @Test
    @Config(qualifiers = TALL_TABLET)
    fun stageTabletDay() = shoot("design-stage-tablet-day", day = true) { Stages() }

    /** With a large font the bar writes the current phase alone. */
    @Test
    @Config(qualifiers = TALL_PHONE, fontScale = 1.5f)
    fun stageLargePhone() = shoot("design-stage-large-phone") { Stages() }

    @Test
    @Config(qualifiers = PHONE)
    fun framePhone() = shoot("design-frame-phone") { Frame() }

    @Test
    @Config(qualifiers = PHONE)
    fun framePhoneDay() = shoot("design-frame-phone-day", day = true) { Frame() }

    @Test
    @Config(qualifiers = TABLET)
    fun frameTablet() = shoot("design-frame-tablet") { Frame() }

    @Test
    @Config(qualifiers = TABLET)
    fun frameTabletDay() = shoot("design-frame-tablet-day", day = true) { Frame() }

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun frameSidewaysPhone() = shoot("design-frame-sideways-phone") { Frame() }

    @Test
    @Config(qualifiers = PHONE)
    fun advicePhone() = shoot("design-advice-phone") { Advised() }

    @Test
    @Config(qualifiers = PHONE)
    fun advicePhoneDay() = shoot("design-advice-phone-day", day = true) { Advised() }

    @Test
    @Config(qualifiers = TABLET)
    fun adviceTablet() = shoot("design-advice-tablet") { Advised() }

    @Test
    @Config(qualifiers = TABLET)
    fun adviceTabletDay() = shoot("design-advice-tablet-day", day = true) { Advised() }
}

/** The parts side by side on a tablet, one under the other on a phone. */
@Composable
private fun Parts(vararg parts: @Composable ColumnScope.() -> Unit) {
    val gap = Arrangement.spacedBy(24.dp)
    if (LocalExpanded.current) {
        Row(Modifier.padding(24.dp), gap) { parts.forEach { Column(Modifier.weight(1f), gap, content = it) } }
    } else {
        Column(Modifier.padding(16.dp), gap) { parts.forEach { it() } }
    }
}

/** What there was before the redesign, and stays. */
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
    Section("Tokens") {
        Stepper("Command tokens", 3, {}, 0..16)
        Stepper("Trade goods", 0, {}, 0..99)
    }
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

@Composable
private fun Rows() = Parts(
    {
        Section("Turn order", action = { TextAction("Edit", {}) }) {
            val states = listOf(
                SeatState.Waiting to "1 Leadership (used) · 8 Imperial",
                SeatState.Active to "3 Politics · 7 Technology",
                SeatState.Next to "5 Trade · 6 Warfare",
                SeatState.Passed to "2 Diplomacy (used)",
                SeatState.Out to null,
            )
            states.forEachIndexed { index, (state, cards) ->
                SeatRow(Seats[index], state, support = cards, points = index + 3, onClick = {})
            }
        }
        Section("Who follows?") {
            SeatRow(Seats[5], SeatState.Waiting, trailing = { Segments(listOf("Done", "Skip"), null, { it }, {}) })
            SeatRow(Seats[6], SeatState.Active, trailing = { Segments(listOf("Done", "Skip"), "Done", { it }, {}) })
            SeatRow(Seats[7], SeatState.Passed, points = 4)
        }
    },
    {
        Section("Look up") {
            ListRow("Combat odds", {}, trailing = { Chevron() })
            ListRow("Laws", {}, support = "2 in play", leading = { Icon(OrreryIcons.Laws, null) })
            ListRow("Minister of War", {}, trailing = { RowMenu("Minister of War", listOf(MenuAct("Remove") {})) })
            ListRow("The one that is open", {}, support = "Chosen", selected = true)
            ListRow("Expedition", {}, support = "Not in this game", enabled = false)
            ListRow("Repair damaged units", null, support = "This only informs")
        }
        Section(null) {
            SwitchRow("Prophecy of Kings", true, {})
            SwitchRow("Thunder's Edge", false, {}, support = "With the Fracture")
        }
    },
)

@Composable
private fun Choices() = Parts(
    {
        Section("Strategy cards") {
            Padded {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceTile("Leadership", {}, Modifier.weight(1f), number = 1)
                    ChoiceTile("Diplomacy", {}, Modifier.weight(1f), number = 2, seat = Seats[2], enabled = false)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceTile("Politics", {}, Modifier.weight(1f), number = 3, selected = true)
                    ChoiceTile("Imperial", {}, Modifier.weight(1f), number = 8, support = "+1 trade good")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceTile("Trade", {}, Modifier.weight(1f), number = 5, seat = Seats[4])
                    ChoiceTile("Warfare", {}, Modifier.weight(1f), number = 6, enabled = false)
                }
            }
        }
        Section("Corner the Market · 1 VP") {
            Padded {
                SeatChips(
                    Seats,
                    {},
                    chosen = setOf(SeatId(1), SeatId(4)),
                    enabled = { it.id != SeatId(6) },
                    hint = { seat -> "3/4".takeIf { seat.id == SeatId(0) } },
                )
            }
        }
        Section("Buttons") {
            Padded {
                PrimaryButton("End turn", {}, Modifier.fillMaxWidth())
                PrimaryButton("Cast", {}, Modifier.fillMaxWidth(), enabled = false)
                SecondaryButton("Pass", {}, Modifier.fillMaxWidth())
                SecondaryButton("Undo", {}, Modifier.fillMaxWidth(), enabled = false)
            }
        }
    },
    {
        Section("Players") {
            Padded {
                Segments((3..8).toList(), 6, { "$it" }, {}, Modifier.fillMaxWidth())
                Segments(listOf("Map", "Draft"), null, { it }, {})
                Segments(listOf("Space", "Ground"), "Space", { it }, {}, enabled = false)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToggleChip("Blue", true) {}
                    ToggleChip("Red", false) {}
                }
            }
        }
        Section("Icons") {
            Padded {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) { AllIcons.forEach { Icon(it, contentDescription = null) } }
            }
        }
    },
)

private val AllIcons = OrreryIcons.run {
    listOf(
        Back, Close, More, Chevron, ChevronDown, Tick, Undo, Redo, Now, Score, Players, Tools, Table, Combat, Rules,
        Laws, Timeline, Seats, Expedition, Games, Galaxy, Archive, About, Pause, Sun, Moon, Turn, Shift, Search, Add,
        Share, Delete, Export,
    )
}

@Composable
private fun Stages() = Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
    StageBar(2, Phases, 1, actions = LookUps)
    StageBar(12, Phases.take(3), 0, note = "Paused", actions = LookUps)
    TopBar("Combat odds", {}, support = "Round 2 · Action", actions = LookUps.take(1))
    TopBar("Galaxy", null)
    Column(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(24.dp)) {
        StageHead(Seats[2], "The Federation of Sol", "Next: Dag") {
            InitiativeRing(Seats, SeatId(2), SeatId(3), emptySet(), Modifier.size(96.dp))
        }
        StageHead(Seats[4], "The Emirates of Hacan", null) {
            InitiativeRing(Seats, SeatId(4), SeatId(5), emptySet(), Modifier.size(96.dp))
        }
        StageHead(Seats[5].copy(name = "Finn picks"), null, null)
        StageTitle("1 · Score objectives", "In this order: Anna, Ben, Cleo, Dag, Finn")
        StageTitle("Everyone has passed")
    }
}

/** A turn with all that stands around it: the rail or the bar, the undo bar and the dock, over a list that goes on. */
@Composable
private fun Frame() {
    val names = listOf("Now", "Score", "Players", "Tools")
    val order = @Composable {
        Section("Turn order") {
            Seats.forEachIndexed { index, seat ->
                val state = when (index) {
                    1 -> SeatState.Active
                    2 -> SeatState.Next
                    3, 6 -> SeatState.Passed
                    else -> SeatState.Waiting
                }
                SeatRow(seat, state, support = "3 Politics · 7 Technology", points = index, onClick = {})
            }
        }
    }
    Row {
        if (LocalRail.current) Destinations(names, 0) {}
        Column(Modifier.weight(1f)) {
            StageBar(2, Phases, 1, actions = LookUps)
            Box(Modifier.weight(1f)) {
                TwoPanes(side = order) {
                    ActionPane(
                        dock = {
                            Tiles {
                                ChoiceTile("Play Politics", {}, number = 3)
                                ChoiceTile("Play Technology", {}, number = 7)
                            }
                            Acts({ SecondaryButton("Pass", {}) }) { PrimaryButton("End turn", {}) }
                        },
                        hint = "Politics or Technology is still to be played.",
                    ) { expanded ->
                        StageHead(Seats[1], "The Federation of Sol", "Next: Cleo")
                        if (!expanded) order()
                    }
                }
            }
            UndoBar("Anna ended turn", null, {}, {})
            if (!LocalRail.current) Destinations(names, 0) {}
        }
    }
}

@Composable
private fun Advised() = Box(Modifier.fillMaxSize()) {
    // Nothing written beneath it: what lies under the scrim is faint on purpose.
    AdviceSheet(
        listOf(Advice("passed", "Ben has passed this round.")),
        {},
        {},
        Modifier.padding(16.dp).widthIn(max = 560.dp),
    )
}

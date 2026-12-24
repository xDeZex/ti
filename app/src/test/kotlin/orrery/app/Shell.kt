package orrery.app

import android.view.View
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsCompat.Type
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.math.abs
import kotlin.random.Random
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.Source
import okio.buffer
import okio.fakefilesystem.FakeFileSystem
import orrery.app.platform.TimerAlarm
import orrery.app.ui.design.OrreryTheme
import orrery.app.update.UpdateState
import orrery.game.GameId
import orrery.game.SeatId
import orrery.game.clock.TimerRules
import orrery.game.clock.TimerSignal
import orrery.game.event.TimerSet
import orrery.store.BattleFile
import orrery.store.GameFiles
import orrery.store.MembershipFile
import orrery.store.SettingsFile
import orrery.store.Theme
import orrery.store.TimerSignals
import orrery.testkit.CATALOG
import orrery.testkit.FakeClock
import orrery.testkit.Script

const val PHONE = "w411dp-h914dp-port-420dpi"

/** The phone on its side, and what its status bar, navigation bar and camera leave of either. */
const val PHONE_SIDEWAYS = "w914dp-h411dp-land-420dpi"
const val PHONE_SIDEWAYS_INSET = "w865dp-h363dp-land-420dpi"
const val PHONE_INSET = "w411dp-h838dp-port-420dpi"

const val TABLET = "w1280dp-h800dp-land-hdpi"

/** Keeps what the turn timer called, in order. */
class FakeAlarm : TimerAlarm {
    val calls = mutableListOf<Pair<TimerSignal, TimerSignals>>()
    val signals get() = calls.map { it.first }

    override fun call(signal: TimerSignal, how: TimerSignals) {
        calls += signal to how
    }
}

/** A lifecycle that a test moves in and out of sight, without the activity and its paused frames. */
class Backgrounding : LifecycleOwner {
    private val registry = LifecycleRegistry.createUnsafe(this)
    override val lifecycle: Lifecycle get() = registry

    init {
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun leave() {
        registry.currentState = Lifecycle.State.CREATED
    }

    fun comeBack() {
        registry.currentState = Lifecycle.State.RESUMED
    }
}

/** The screen saved under [name]; one that is saved with more than its name is given that too. */
fun screenNamed(name: String): Screen {
    val more = if (name == "faction-entry") ""","faction":"sol","seat":0""" else ""
    return checkNotNull(Navigator.read("""[{"type":"$name"$more}]""")) { name }.single()
}

/** A device's files. Each [start] is a new process that finds what the last one left. */
class Device {
    val fileSystem = FakeFileSystem()
    val clock = FakeClock(1_800_000_000_000)
    val alarm = FakeAlarm()

    /**
     * [crashedAt] is when the process before died of a crash, [games] what the game files are read through, and [means]
     * what it shares games with.
     */
    fun start(crashedAt: Long = 0, games: FileSystem = fileSystem, means: SharingMeans? = null) = AppState(
        catalog = CATALOG,
        files = GameFiles(games, "/files/games".toPath()),
        members = MembershipFile(fileSystem, "/files/sharing.json".toPath()),
        settings = SettingsFile(fileSystem, "/files/settings.json".toPath()),
        battle = BattleFile(fileSystem, "/files/battle.json".toPath()),
        sides = BattleFile(fileSystem, "/files/sides.json".toPath()),
        aside = BattleFile(fileSystem, "/files/aside.json".toPath()),
        sharedBattle = { BattleFile(fileSystem, "/files/battles/${it.value}.json".toPath()) },
        clock = clock,
        random = Random(1),
        alarm = alarm,
        crashedAt = crashedAt,
        means = means,
    )

    /** The files, with every read of the game [id] failing as a fault nobody has foreseen would. */
    fun failing(id: GameId): FileSystem = object : ForwardingFileSystem(fileSystem) {
        override fun source(file: Path): Source {
            check(!file.name.startsWith(id.value)) { "a fault nobody has foreseen" }
            return super.source(file)
        }
    }

    /** A process that has [play] open on [screen], from the first act on the clock where there is a [timer]. */
    fun start(
        play: Script,
        screen: Screen.InGame = Screen.Now,
        timer: TimerRules? = null,
        means: SharingMeans? = null,
    ) = start(means = means).also { app ->
        app.navigator.home()
        app.startGame(play.log.liveActs.first().events + listOfNotNull(timer?.let(::TimerSet)))
        play.log.liveActs.drop(1).forEach { app.session.perform { it.events } }
        app.navigator.switchTo(Screen.Now)
        if (screen != Screen.Now) app.navigator.open(screen)
    }

    /** A line no Orrery can read, so that the next [start] opens the game read-only. */
    fun damageOpenGame() {
        val file = fileSystem.list("/files/games".toPath()).single()
        fileSystem.appendingSink(file).buffer().use { it.writeUtf8("not a record\n") }
    }
}

/** The theme for pictures: Android's ripple sparkles at random, so a picture after a tap would never be the same twice. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StillTheme(day: Boolean = false, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalRippleConfiguration provides null) { OrreryTheme(day || auditDay, content) }
}

/** The app as the activity shows it. */
@Composable
fun Shell(
    app: AppState,
    update: UpdateState = UpdateState.Idle,
    onCheck: () -> Unit = {},
    onUpdate: () -> Unit = {},
    sharing: SharingActs = app.sharing,
    nearby: Nearby = app.nearby,
    io: CoroutineDispatcher = Dispatchers.Unconfined,
) {
    StillTheme(day = app.theme == Theme.Day) {
        OrreryApp("Orrery", "0.56", app, update, io, onCheck, onUpdate, sharing, nearby)
    }
}

/** Sharing that stands as [now] says, and only writes down what is asked of it. */
class FakeSharing(now: SharingState = SharingState.Alone(), claims: Claims = Claims()) : SharingActs {
    override val state = MutableStateFlow(now)
    override val claims = MutableStateFlow(claims)
    val asked = mutableListOf<String>()

    override fun host() = note("host")

    override fun stop() = note("stop")

    override fun join(addresses: List<String>, code: String) = note("join ${addresses.joinToString(",")} $code")

    override fun cancelJoin() = note("cancel join")

    override fun leave() = note("leave")

    var refreshed = 0

    override fun refresh() {
        refreshed++
    }

    override fun takeOver() = note("take over")

    override fun newCode() = note("new code")

    override fun askedForLost() {
        (state.value as? SharingState.Hosting)?.let { state.value = it.copy(lostAt = null) }
    }

    override fun claim(seats: Set<SeatId>) = note("claim ${seats.joinToString(",") { "${it.index}" }}")

    private fun note(act: String) {
        asked += act
    }
}

/** A network on which [hosts] are seen, and which counts who is looking. */
class FakeNearby(vararg hosts: NearbyHost) : Nearby by Nearby.None {
    val hosts = MutableStateFlow(hosts.toList())
    val searches get() = this.hosts.subscriptionCount.value

    override fun find(): Flow<List<NearbyHost>> = hosts
}

val HOSTING = SharingState.Hosting("K7QM-2XRP", listOf("192.168.1.20:47800"), guests = 2)

/** A seat of setup or of Seats by what its row says; an open seat also holds the name in its field. */
fun ComposeContentTestRule.seatRow(name: String) = onNode(hasText(name) and hasClickAction() and !hasSetTextAction())

/** Opens the seat [number] by a tap on its row, unless it is the open one. */
fun ComposeContentTestRule.openSeat(number: Int, name: String = "Player $number") {
    val field = onAllNodesWithContentDescription("Name of player $number")
    if (field.fetchSemanticsNodes().isEmpty()) seatRow(name).performScrollTo().performClick()
}

/** What the system lays over an edge-to-edge window, in pixels; a [keyboard] of 0 is down. */
fun View.cover(top: Int = 0, bottom: Int = 0, keyboard: Int = 0) {
    val insets = WindowInsetsCompat.Builder()
        .setInsets(Type.statusBars(), Insets.of(0, top, 0, 0))
        .setInsets(Type.navigationBars(), Insets.of(0, 0, 0, bottom))
        .setInsets(Type.ime(), Insets.of(0, 0, 0, keyboard))
        .setVisible(Type.ime(), keyboard > 0)
        .build()
    ViewCompat.dispatchApplyWindowInsets(this, insets)
}

/** The bars and the keyboard of the emulator's phone, as measured on it. */
fun View.typeOnPhone() = cover(top = 136, bottom = 63, keyboard = 883)

/** The golden picture of this name; without one, or with another picture, CI fails (docs/dev-environment.md). */
fun golden(name: String) = "src/test/screens/$name.png"

/** Phones at half their pixels: sharp enough to compare and read, and a third of the bytes in the repo. */
private fun SemanticsNodeInteraction.pictured(): RoborazziOptions {
    val phone = fetchSemanticsNode().layoutInfo.density.density > 2
    return RoborazziOptions(recordOptions = RoborazziOptions.RecordOptions(resizeScale = if (phone) 0.5 else 1.0))
}

/**
 * The picture of [node] against its golden, and what every screen must hold: targets large enough, and text that reads
 * in both themes. [covered] is a text that something floats over, so that its pixels say nothing. A cursor's handle is a
 * root of its own, after the screen's. What is wrong fails the test at its end ([failAtEnd]).
 */
fun ComposeContentTestRule.shoot(
    name: String,
    node: SemanticsNodeInteraction = onAllNodes(isRoot()).onFirst(),
    covered: String? = null,
) {
    failAtEnd { node.captureRoboImage(golden(name), roborazziOptions = node.pictured()) }
    failAtEnd((node.smallTargets() + node.faintTexts(covered)).map { "$name: $it" })
    runOnIdle { auditDay = true }
    try {
        waitForIdle()
        failAtEnd(node.faintTexts(covered).map { "$name by day: $it" })
    } finally {
        runOnIdle { auditDay = false }
    }
}

/** All of it, whichever way it is turned: [assertIsDisplayed] is content with one row of pixels. */
fun SemanticsNodeInteraction.assertWhole() = assertIsDisplayed().also {
    val node = fetchSemanticsNode()
    val seen = node.boundsInRoot.run { width * height }
    val whole = node.size.run { width * height }.toFloat()
    assertTrue(abs(seen - whole) <= whole * 0.02f, "$seen of $whole square pixels in sight: ${node.config}")
}

/** Something to tap that is there without scrolling, and large enough for a finger. */
fun SemanticsNodeInteraction.assertInReach() = assertWhole().also {
    val node = fetchSemanticsNode()
    val least = with(node.layoutInfo.density) { 47.5.dp.toPx() }
    assertTrue(node.size.run { minOf(width, height) } >= least, "${node.size} is too small: ${node.config}")
}

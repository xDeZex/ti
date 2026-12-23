package orrery.app.ui.archive

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import orrery.app.Device
import orrery.game.GameId
import orrery.store.ArchiveStatistics
import orrery.store.PointsKind
import orrery.store.Statistics
import orrery.store.Tally

@RunWith(RobolectricTestRunner::class)
class StatisticsSectionTest {
    @get:Rule
    val compose = createComposeRule()

    private val catalog = Device().start().catalog

    private fun show(archive: ArchiveStatistics) = compose.setContent { StatisticsSection(archive, catalog) }

    private fun says(text: String) = compose.onNodeWithText(text).assertExists()

    @Test
    fun `names players, factions and point sources, and counts the damaged games apart`() {
        val faction = catalog.factions.first()
        val source = catalog.vpSources.first()
        show(
            ArchiveStatistics(
                Statistics(
                    finished = 2,
                    running = 1,
                    players = listOf(Tally("Ben", games = 2, wins = 1)),
                    factions = listOf(Tally(faction.id, games = 1, wins = 0)),
                    averageRounds = 4.5,
                    points = mapOf(PointsKind.Objectives to 12, PointsKind.Named(source.id) to 1),
                ),
                damaged = listOf(GameId("a"), GameId("b")),
            ),
        )
        says("2 finished, 1 running")
        says("2 damaged games are not counted.")
        says("Average length: 4.5 rounds")
        says("Ben: 1 win in 2 games")
        says("${faction.name}: 0 wins in 1 game")
        says("Objectives: 12")
        says("${source.name}: 1")
    }

    @Test
    fun `says nothing without a saved game`() {
        show(ArchiveStatistics(Statistics(0, 0, emptyList(), emptyList(), null, emptyMap()), emptyList()))
        compose.onNodeWithText("Statistics").assertDoesNotExist()
    }
}

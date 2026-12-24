package orrery.app.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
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
import orrery.app.assertWordsWhole
import orrery.game.PlayerColor
import orrery.game.Seat
import orrery.game.SeatId

private const val SMALL_PHONE = "w360dp-h780dp-port-420dpi"
private val NAMES = listOf("Maximilian-Johannes", "Christopher-James")

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // Measures the text for real.
class NamesTest {
    @get:Rule
    val compose = createComposeRule()

    private fun show(content: @Composable () -> Unit) =
        compose.setContent { OrreryTheme { Window { Box(Modifier.padding(horizontal = 16.dp)) { content() } } } }

    private fun seat(name: String) = Seat(SeatId(0), name, PlayerColor.Blue)

    /** As the turn header has them: the name beside the initiative ring. */
    private fun heads() = show {
        androidx.compose.foundation.layout.Column {
            NAMES.forEach {
                StageHead(seat(it), support = null, next = null, trailing = { Box(Modifier.size(96.dp)) })
            }
        }
    }

    /** Two card tiles side by side, as the strategy phase and the corrections have them. */
    private fun tiles() = show {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            listOf("Construction", "Leadership").zip(NAMES).forEachIndexed { index, (card, name) ->
                ChoiceTile(card, {}, Modifier.weight(1f), number = index + 1, seat = seat(name), enabled = false)
            }
        }
    }

    private fun assertWhole(words: List<String>) = words.forEach { compose.assertWordsWhole(it) }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun `a turn header keeps the words of a long name whole`() {
        heads()
        assertWhole(NAMES)
    }

    @Test
    @Config(qualifiers = SMALL_PHONE, fontScale = 2f)
    fun `a turn header keeps them whole with large text`() {
        heads()
        assertWhole(NAMES)
    }

    @Test
    @Config(qualifiers = SMALL_PHONE)
    fun `a card tile keeps its name and its holder's whole`() {
        tiles()
        assertWhole(NAMES + "Construction" + "Leadership")
    }

    @Test
    @Config(qualifiers = PHONE)
    fun `a card tile keeps them whole on a wider phone`() {
        tiles()
        assertWhole(NAMES + "Construction" + "Leadership")
    }

    @Test
    @Config(qualifiers = SMALL_PHONE, fontScale = 2f)
    fun `a chip keeps a long name whole with large text`() {
        show { SeatChips(NAMES.map(::seat), {}, chosen = setOf(SeatId(0)), hint = { "eliminated" }) }
        assertWhole(NAMES)
    }
}

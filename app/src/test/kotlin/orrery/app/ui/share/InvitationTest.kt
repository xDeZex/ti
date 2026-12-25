package orrery.app.ui.share

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import orrery.app.AppState
import orrery.app.Device
import orrery.app.FakeSharing
import orrery.app.HOSTING
import orrery.app.PHONE
import orrery.app.PHONE_SIDEWAYS_INSET
import orrery.app.Screen
import orrery.app.SharingState
import orrery.app.Shell
import orrery.app.TABLET
import orrery.app.assertWhole
import orrery.app.tap
import orrery.testkit.game

private const val AT = "192.168.1.20:47800"
private const val LINK = "orrery://join/1/K7QM2XRP/$AT"
private const val QR = "QR code to join this game"
private const val DOWNLOAD = "QR code to download Orrery"

/** What a camera that sees [this] reads in it, by a decoder that did not write it. */
private fun Bitmap.scanned(): String {
    val pixels = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
    val picture = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(width, height, pixels)))
    return QRCodeReader().decode(picture, mapOf(DecodeHintType.TRY_HARDER to true)).text
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = PHONE)
class InvitationTest {
    @get:Rule
    val compose = createComposeRule()

    private val sharing = FakeSharing()

    private fun show(app: AppState) = app.also { compose.setContent { Shell(it, sharing = sharing) } }

    /** The whole window, as a camera held before it sees it, from [farther] away than the pixels allow. */
    private fun scan(
        state: SharingState.Hosting = HOSTING,
        farther: Int = 1,
        scrolls: Boolean = false,
        download: Boolean = false,
    ): String {
        sharing.state.value = state
        show(Device().start(game(seats = 3), Screen.Devices))
        if (download) compose.tap("Orrery is not on their phone yet?")
        val symbol = compose.onNodeWithContentDescription(if (download) DOWNLOAD else QR)
        if (scrolls) symbol.performScrollTo()
        symbol.assertWhole()
        val window = (compose.onRoot().fetchSemanticsNode().root as ViewRootForTest).view
        val seen = compose.runOnIdle {
            Bitmap.createBitmap(window.width, window.height, Bitmap.Config.ARGB_8888).also { window.draw(Canvas(it)) }
        }
        return Bitmap.createScaledBitmap(seen, seen.width / farther, seen.height / farther, true).scanned()
    }

    @Test
    fun `the host's QR code holds the link to join`() = assertEquals(LINK, scan())

    @Test
    fun `whoever has no Orrery scans where to download it, and no other code is in sight`() {
        assertEquals("https://github.com/xDeZex/ti/releases/latest", scan(download = true, farther = 2))
        compose.onNodeWithContentDescription(QR).assertDoesNotExist()
        compose.tap("Back to the code to join")
        compose.onNodeWithContentDescription(QR).assertExists()
        compose.onNodeWithContentDescription(DOWNLOAD).assertDoesNotExist()
    }

    @Test
    fun `the bar's back arrow closes the download code, not the screen`() {
        scan(download = true, farther = 2)
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription(QR).assertExists()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `on a tablet the download code is alone too`() {
        assertEquals("https://github.com/xDeZex/ti/releases/latest", scan(download = true, farther = 2))
        compose.onNodeWithContentDescription(QR).assertDoesNotExist()
    }

    @Test
    fun `it is read from a third of the picture`() = assertEquals(LINK, scan(farther = 3))

    @Test
    fun `four long addresses are read too`() {
        val addresses = (251..254).map { "192.168.100.$it:47800" }
        val link = "orrery://join/1/K7QM2XRP/${addresses.joinToString(",")}"
        assertEquals(link, scan(HOSTING.copy(addresses = addresses), farther = 2))
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `it is read on a tablet`() = assertEquals(LINK, scan(farther = 2))

    @Test
    @Config(qualifiers = PHONE_SIDEWAYS_INSET)
    fun `it is read on a phone on its side`() = assertEquals(LINK, scan(farther = 2, scrolls = true))

    @Test
    fun `an opened link joins only after a tap`() {
        val app = show(Device().start())
        compose.runOnIdle { app.invite(LINK) }
        compose.onNodeWithText("Code K7QM-2XRP, at $AT.").assertIsDisplayed()
        compose.runOnIdle { assertEquals(emptyList(), sharing.asked) }
        compose.onNodeWithText("Join the game").performClick()
        compose.runOnIdle {
            assertEquals(listOf("join $AT K7QM-2XRP"), sharing.asked)
            assertEquals(Screen.Join, app.navigator.current)
            assertEquals(null, app.invitation)
        }
    }

    @Test
    fun `an invitation that could not be joined is held, and tried again with all its addresses`() {
        val both = "$AT,10.0.0.2:47800"
        val app = show(Device().start())
        compose.runOnIdle { app.navigator.open(Screen.Join) }
        compose.onNodeWithContentDescription("Code").performTextInput("K7QM")
        compose.onNodeWithContentDescription("Address").performTextInput("10.9.9.9:47800")
        compose.onNode(hasText("Join") and hasClickAction()).performClick()
        compose.onNodeWithText("That is not a code", substring = true).assertExists()

        compose.runOnIdle { app.invite("orrery://join/1/K7QM2XRP/$both") }
        compose.onNodeWithText("Join the game").performClick()
        compose.runOnIdle { sharing.state.value = SharingState.Alone("No device answers.") }

        compose.onNodeWithText("No device answers.").assertIsDisplayed()
        compose.onNodeWithText("That is not a code", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Address").assertTextContains(AT)
        compose.onNodeWithContentDescription("Code").assertTextContains("K7QM-2XRP")
        compose.onNode(hasText("Join") and hasClickAction()).assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(List(2) { "join $both K7QM-2XRP" }, sharing.asked) }

        compose.onNodeWithContentDescription("Address").performTextReplacement("10.9.9.9:47800")
        compose.onNode(hasText("Join") and hasClickAction()).performClick()
        compose.runOnIdle { assertEquals("join 10.9.9.9:47800 K7QM-2XRP", sharing.asked.last()) }
    }

    @Test
    fun `not now leaves everything as it is`() {
        val app = show(Device().start(game(seats = 3)))
        compose.runOnIdle { app.invite(LINK) }
        compose.onNodeWithText("Not now").performClick()
        compose.onNodeWithText("Join the game").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(emptyList(), sharing.asked)
            assertEquals(Screen.Now, app.navigator.current)
        }
    }

    private fun joinedWhile(state: SharingState, says: String, vararg asked: String) {
        sharing.state.value = state
        val app = show(Device().start(game(seats = 3)))
        compose.runOnIdle { app.invite(LINK) }
        compose.onNodeWithText(says).assertIsDisplayed()
        compose.onNodeWithText("Join the game").performClick()
        compose.runOnIdle { assertEquals(asked.toList() + "join $AT K7QM-2XRP", sharing.asked) }
    }

    @Test
    fun `a host is told that it stops sharing`() =
        joinedWhile(HOSTING, "This device stops sharing its game. The game stays on it.", "stop")

    @Test
    fun `a connected follower is told what becomes of its game, and is not made to leave first`() = joinedWhile(
        SharingState.Following(connected = true),
        "If this is another game, the one joined before stays on this device as it was.",
    )

    @Test
    fun `a follower that lost its host is not made to leave first`() = joinedWhile(
        SharingState.Following(connected = false),
        "If this is another game, the one joined before stays on this device as it was.",
    )

    @Test
    fun `a link of a newer Orrery or a broken one says so and asks nothing`() {
        val app = show(Device().start())
        compose.runOnIdle { app.invite("orrery://join/2/more") }
        compose.onNodeWithText("made by a newer Orrery", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.runOnIdle { app.invite("orrery://join/1/K7QM2XRP/example.com:47800") }
        compose.onNodeWithText("no invitation Orrery can read", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Close").performClick()
        compose.runOnIdle { assertEquals(emptyList(), sharing.asked) }
    }
}

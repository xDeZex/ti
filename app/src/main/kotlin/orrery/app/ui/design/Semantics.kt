package orrery.app.ui.design

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription

/** On a brass button that can be used, so that a test can count them: a window has at most one. */
val Brass = SemanticsPropertyKey<Unit>("Brass")

/** On what gives a control its place: a section, the dock or a bar. A test finds what stands on the bare ground. */
val Grouped = SemanticsPropertyKey<Unit>("Grouped")

/** See [Grouped]. */
fun Modifier.grouped(): Modifier = semantics { this[Grouped] = Unit }

/** What TalkBack says of the seat that has the turn. "Selected" would sound like something to tick. */
const val THEIR_TURN = "Their turn"

/** Says [says] where it is [active], and nothing of the others. */
fun Modifier.onTurn(active: Boolean, says: String = THEIR_TURN): Modifier =
    if (active) semantics { stateDescription = says } else this

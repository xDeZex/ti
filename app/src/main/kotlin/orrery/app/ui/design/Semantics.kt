package orrery.app.ui.design

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics

/** On a brass button that can be used, so that a test can count them: a window has at most one. */
val Brass = SemanticsPropertyKey<Unit>("Brass")

/** On what gives a control its place: a section, the dock or a bar. A test finds what stands on the bare ground. */
val Grouped = SemanticsPropertyKey<Unit>("Grouped")

/** See [Grouped]. */
fun Modifier.grouped(): Modifier = semantics { this[Grouped] = Unit }

package orrery.app.ui.share

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import orrery.app.NO_CODE
import orrery.app.NearbyHost
import orrery.app.SharingState
import orrery.app.ui.design.ActionPane
import orrery.app.ui.design.Padded
import orrery.app.ui.design.PrimaryButton
import orrery.app.ui.design.Problem
import orrery.app.ui.design.Section
import orrery.app.ui.design.TopBar
import orrery.app.ui.design.Window
import orrery.app.ui.design.fieldColors
import orrery.app.ui.design.isCrowded
import orrery.app.ui.design.tappable
import orrery.sync.Invitation
import orrery.sync.JoinCode

/**
 * The host's address, typed or picked from [hosts], and its code. What was typed stays when joining comes to nothing.
 * An [invitation] that was said yes to is filled in, so that trying it again takes one tap.
 */
@Composable
fun JoinScreen(
    state: SharingState,
    onJoin: (address: String, code: String) -> Unit,
    onBack: () -> Unit,
    hosts: List<NearbyHost> = emptyList(),
    invitation: Invitation? = null,
) = Window {
    var address by rememberSaveable(invitation) { mutableStateOf(invitation?.addresses?.first().orEmpty()) }
    var code by rememberSaveable(invitation) { mutableStateOf(invitation?.code?.toString().orEmpty()) }
    val codeFocus = remember { FocusRequester() }
    // Found out here, before anything is ended for it.
    var noCode by remember { mutableStateOf(false) }
    val joining = state.joining
    val filled = address.isNotBlank() && code.isNotBlank()
    fun join() {
        if (!filled || joining) return
        noCode = JoinCode.parse(code) == null
        if (!noCode) onJoin(address.trim(), code.trim())
    }
    Column(Modifier.safeDrawingPadding()) {
        val crowded = isCrowded()
        if (!crowded) TopBar("Join a game", onBack)
        Box(Modifier.weight(1f)) {
            ActionPane(
                dock = if (crowded) {
                    null // the keyboard's Done joins
                } else {
                    { Acts(null) { PrimaryButton("Join", ::join, enabled = filled && !joining) } }
                },
                hint = when {
                    crowded -> null
                    joining -> "Joining…"
                    filled -> null
                    address.isNotBlank() -> "Type the code"
                    else -> "Type the address and the code"
                },
            ) {
                val problem = when (state) {
                    is SharingState.Alone -> state.problem
                    is SharingState.Following -> state.problem
                    is SharingState.Hosting, SharingState.Joining -> null
                }
                (if (noCode) NO_CODE else problem)?.let { Problem(it) }
                OnThisNetwork(
                    hosts,
                    {
                        address = it
                        codeFocus.requestFocus()
                    },
                    Modifier.widthIn(max = ColumnWidth),
                )
                Section(null, Modifier.widthIn(max = ColumnWidth)) {
                    Padded {
                        Paragraph("Quickest: point this ${deviceWord()}'s camera at the QR code on the other device.")
                        Paragraph("Or type both from there: Tools, Several devices.")
                        Field(
                            "Address",
                            address,
                            { address = it },
                            KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                        )
                        Field(
                            "Code",
                            code,
                            { code = it },
                            KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                autoCorrectEnabled = false,
                                imeAction = ImeAction.Done,
                            ),
                            Modifier.focusRequester(codeFocus),
                            KeyboardActions(onDone = { join() }),
                        )
                    }
                }
            }
        }
    }
}

/** Its name is also its content description, which tests and scripts find it by. */
@Composable
private fun Field(
    name: String,
    value: String,
    onValue: (String) -> Unit,
    keyboard: KeyboardOptions,
    modifier: Modifier = Modifier,
    actions: KeyboardActions = KeyboardActions.Default,
) = OutlinedTextField(
    value,
    onValue,
    modifier.fillMaxWidth().tappable().semantics { contentDescription = name },
    label = { Text(name) },
    singleLine = true,
    keyboardOptions = keyboard,
    keyboardActions = actions,
    colors = fieldColors(),
)

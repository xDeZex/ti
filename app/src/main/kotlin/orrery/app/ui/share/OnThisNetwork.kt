package orrery.app.ui.share

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.launch
import orrery.app.Nearby
import orrery.app.NearbyHost
import orrery.app.ui.design.ListRow
import orrery.app.ui.design.Section

/** The hosts that can be seen, searched for only while this is shown and the app is in front. */
@Composable
fun hostsNearby(nearby: Nearby): List<NearbyHost> {
    var hosts by remember { mutableStateOf(emptyList<NearbyHost>()) }
    val scope = rememberCoroutineScope()
    LifecycleStartEffect(nearby) {
        val search = scope.launch { nearby.find().collect { hosts = it } }
        onStopOrDispose {
            search.cancel()
            hosts = emptyList()
        }
    }
    return hosts
}

/** The games found on the network. Nothing is known of them but where they are. With none there is nothing to see. */
@Composable
fun OnThisNetwork(hosts: List<NearbyHost>, onPick: (address: String) -> Unit, modifier: Modifier = Modifier) {
    if (hosts.isEmpty()) return
    Section("On this network", modifier) {
        hosts.forEachIndexed { index, host ->
            val name = if (hosts.size == 1) "A game on this network" else "Game ${index + 1} on this network"
            ListRow(name, { onPick(host.addresses.first()) })
        }
    }
}

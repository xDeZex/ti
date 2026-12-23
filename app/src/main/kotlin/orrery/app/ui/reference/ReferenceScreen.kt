package orrery.app.ui.reference

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import orrery.app.ui.design.ScrollingPane
import orrery.catalog.Catalog

@Composable
fun ReferenceScreen(catalog: Catalog) = ScrollingPane {
    Text("Strategy cards", style = MaterialTheme.typography.headlineLarge)
    catalog.strategyCards.filter { it.current }.forEach {
        Text(it.name, style = MaterialTheme.typography.titleLarge)
    }
}

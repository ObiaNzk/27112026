package ar.edu.anden.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ar.edu.anden.domain.LOW_BATTERY_LIMIT
import ar.edu.anden.domain.Robot

@Composable
fun Board(
    state: PanelState,
    refresh: () -> Unit,
    inspect: (Robot) -> Unit,
    onlyLowBattery: (Boolean) -> Unit,
    markInspected: (String) -> Unit,
) {
    MaterialTheme {
      Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                if (state.busy) Text("Leyendo…")
                else Text(
                    state.notice.text,
                    color = if (state.notice.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )
            }
            state.detail?.let { robot ->
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Text("Ficha · ${robot.id}", style = MaterialTheme.typography.titleLarge)
                            Text("${robot.sector} · Batería ${robot.battery}%")
                            Spacer(Modifier.height(8.dp))
                            if (state.detailInspected) {
                                Text("✓ Revisada", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                            } else {
                                Button(onClick = { markInspected(robot.id) }) { Text("Marcar como revisada") }
                            }
                        }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = state.onlyLowBattery, onCheckedChange = onlyLowBattery)
                    Spacer(Modifier.width(8.dp))
                    Text("Solo batería baja (< $LOW_BATTERY_LIMIT %)")
                }
            }
            item { Text("Unidades (${state.visibleRows.size})", style = MaterialTheme.typography.titleMedium) }
            if (state.onlyLowBattery && state.visibleRows.isEmpty()) {
                item { Text("Ninguna unidad con batería baja.") }
            }
            items(state.visibleRows, key = { it.id }) { robot ->
                OutlinedButton(onClick = { inspect(robot) }, modifier = Modifier.fillMaxWidth()) {
                    Text("${robot.id} · ${robot.sector} · ${robot.battery}%")
                }
            }
        }
        // Ley de Fitts: la acción principal va abajo (zona del pulgar), a todo el ancho y alta.
        Button(
            onClick = refresh,
            enabled = !state.busy,
            modifier = Modifier.fillMaxWidth().padding(16.dp).height(56.dp)
        ) { Text("Actualizar flota", style = MaterialTheme.typography.titleMedium) }
      }
    }
}

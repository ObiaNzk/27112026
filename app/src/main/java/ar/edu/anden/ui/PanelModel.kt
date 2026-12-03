package ar.edu.anden.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import ar.edu.anden.data.FleetRepository
import ar.edu.anden.data.RefreshResult
import ar.edu.anden.domain.Robot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class Notice(val text: String = "", val isError: Boolean = false)

data class PanelState(
    val rows: List<Robot> = emptyList(),
    val selectedId: String? = null,
    val busy: Boolean = false,
    val notice: Notice = Notice(),
    val onlyLowBattery: Boolean = false,
    val inspectedIds: Set<String> = emptySet()
) {
    val detail: Robot? get() = rows.firstOrNull { it.id == selectedId }
    val detailInspected: Boolean get() = selectedId != null && selectedId in inspectedIds
    val visibleRows: List<Robot> get() = if (onlyLowBattery) rows.filter { it.isLowBattery } else rows
}

private fun PanelState.withRows(newRows: List<Robot>) = copy(
    rows = newRows,
    selectedId = selectedId?.takeIf { id -> newRows.any { it.id == id } }
)

class PanelModel(private val repo: FleetRepository) : ViewModel() {
    private val current = MutableStateFlow(PanelState())
    val state = current.asStateFlow()

    init { load(false) }

    fun inspect(robot: Robot) = current.update { it.copy(selectedId = robot.id) }

    fun setOnlyLowBattery(enabled: Boolean) = current.update { it.copy(onlyLowBattery = enabled) }

    /** Se guarda en SQLite y se vuelve a leer: la base es la fuente de verdad, también sin red. */
    fun markInspected(id: String) {
        viewModelScope.launch {
            try {
                repo.markInspected(id)
                val ids = repo.inspectedIds()
                current.update { it.copy(inspectedIds = ids) }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                current.update { it.copy(notice = Notice("No se pudo guardar la inspección. Podés reintentar.", isError = true)) }
            }
        }
    }

    fun load(remote: Boolean) {
        if (current.value.busy) return
        current.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                if (remote) applyRefresh(repo.refresh())
                else {
                    val rows = repo.local()
                    val inspected = repo.inspectedIds()
                    current.update { it.withRows(rows).copy(inspectedIds = inspected, notice = Notice("Copia local")) }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                current.update { it.copy(notice = Notice("Lectura fallida. Podés reintentar.", isError = true)) }
            } finally {
                current.update { it.copy(busy = false) }
            }
        }
    }

    private fun applyRefresh(result: RefreshResult) = current.update { state ->
        when (result) {
            is RefreshResult.Accepted -> state.withRows(result.rows).copy(notice = Notice("Actualización recibida"))
            is RefreshResult.Rejected -> state.copy(
                notice = Notice("Ronda rechazada: ${result.reason} Se conserva la última copia válida.", isError = true)
            )
            RefreshResult.Unavailable -> state.copy(
                notice = Notice("Sin conexión con la flota. Se muestra la copia local.", isError = true)
            )
        }
    }

    override fun onCleared() { repo.close() }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                PanelModel(FleetRepository.create(app))
            }
        }
    }
}

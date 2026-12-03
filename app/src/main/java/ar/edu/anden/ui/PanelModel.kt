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
    val notice: Notice = Notice()
) {
    val detail: Robot? get() = rows.firstOrNull { it.id == selectedId }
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

    fun load(remote: Boolean) {
        if (current.value.busy) return
        current.update { it.copy(busy = true) }
        viewModelScope.launch {
            try {
                if (remote) applyRefresh(repo.refresh())
                else {
                    val rows = repo.local()
                    current.update { it.withRows(rows).copy(notice = Notice("Copia local")) }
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

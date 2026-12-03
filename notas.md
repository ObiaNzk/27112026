# Notas de trabajo · Andén

Registro de lo que se fue haciendo. La nota de entrega (hasta 8 líneas) está al final.

## 1. Refactor de responsabilidades + validación de la ronda (pedido 4)

**Síntoma:**
- `FleetRepository.refresh()` guardaba en SQLite cualquier respuesta: una batería de 145 % pisaba la última copia válida.
- El ViewModel solo podía decir "Lectura fallida", sin motivo.
- `PanelModel` creaba su propio repositorio, y el repositorio armaba Retrofit adentro.

**Decisión:**
- Separar el código en `domain/`, `data/` y `ui/`.
- Tratar la respuesta de la API como entrada externa: validarla completa antes de tocar SQLite y devolver un resultado tipado.
- El ViewModel recibe el repositorio por constructor y lo utiliza como fuente de verdad.

**Cambios:**

- **`domain/Robot.kt`:** el modelo validado.
- **`domain/RoundValidation.kt`:** `validateRound()` Rechaza la ronda **completa** si hay:
  - un id vacío o repetido,
  - un sector vacío,
  - una batería nula o fuera de 0..100.

- **`data/FleetRepository.kt`:** `refresh()` devuelve `RefreshResult`:
  - `Accepted(rows)`
  - `Rejected(reason)`: no llama a `replace()`, así que la copia anterior se conserva también después de reiniciar.
  - `Unavailable`: sin red o HTTP con error.

- **`ui/PanelModel.kt`:**
  - Pasa a ser un `ViewModel` con el repositorio por constructor y un `Factory`.
  - El `status: String` se reemplaza por `Notice(text, isError)`.
- **`ui/Board.kt`:** el aviso de error se muestra en rojo.

**Pruebas en la app:**

| # | Entrada | Acción | Resultado observado |
|---|---|---|---|
| 1 | Ronda `a` | Actualizar | "Actualización recibida", Unidades (3) |
| 2 | Ronda `invalida` | Actualizar | En rojo: "Ronda rechazada: AMR-03 informa batería 145 % (debe estar entre 0 y 100). Se conserva la última copia válida." La lista sigue siendo la de la ronda A |
| 3 | Después de la 2 | Forzar la detención y reabrir | "Copia local" con la ronda A |
| 4 | Ronda `vacia` | Actualizar | Aceptada, Unidades (0) |
| 5 | Servidor detenido | Actualizar | En rojo: "Sin conexión con la flota. Se muestra la copia local." |
| 6 | Ronda `a` | Rotar | Mismo estado, sin recargar |

**Visto en las pruebas 4 y 5:** la ficha de G1-02 quedaba abierta aunque la unidad ya no estaba en la ronda. Se resuelve en el paso 2.

## 2. Seguir una unidad entre rondas (pedido 2)

**Síntoma:**
- El ViewModel guardaba en `detail` una **copia** del `Robot` tocado.
- Al actualizar a la ronda B, la ficha seguía mostrando "Recepción 76 %".
- Si la unidad desaparecía de la ronda, la ficha quedaba abierta.

**Decisión:** el estado guarda solo el **id** seleccionado (`selectedId`).

**Cambios (`ui/PanelModel.kt`):**
- **`PanelState`:**
  - `detail: Robot?` se reemplaza por `selectedId: String?`.
  - `detail` pasa a ser una propiedad calculada: `rows.firstOrNull { it.id == selectedId }`.
- **`withRows(newRows)`:** reemplaza la lista y limpia `selectedId` si la unidad ya no está. Así, si vuelve en otra ronda, la ficha no se reabre sola.
- **Dónde se usa:** al leer la copia local y al aceptar una ronda.
- **Lo que no se toca:** una ronda rechazada o sin conexión no cambia la lista ni la selección.

**Pruebas en la app:**

| # | Entrada | Acción | Resultado observado |
|---|---|---|---|
| 1 | Ronda `a`, ficha G1-02 abierta | Pasar a la ronda `b` y Actualizar | Ficha G1-02: "Ascensor · Batería 22%", Unidades (2) |
| 2 | Ronda `b` con la ficha abierta | Rotar | La ficha sigue abierta con Ascensor 22 % |
| 3 | Ficha G1-02 abierta | Pasar a la ronda `vacia` y Actualizar | La ficha se cierra, Unidades (0) |
| 4 | Después de la 3 | Volver a la ronda `a` y Actualizar | G1-02 vuelve a la lista, pero la ficha queda cerrada |
| 5 | Ronda `b`, ficha abierta | Pasar a la ronda `invalida` y Actualizar | Aviso de rechazo; la lista y la ficha (Ascensor 22 %) no cambian |

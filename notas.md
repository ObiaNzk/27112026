# NOTA MANU
- No se porque no se estan mostrando las fotos en el .MD, las deje en /capturas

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

**Capturas:**

Ronda `invalida` → Actualizar: se rechaza con el motivo y se conserva la ronda A:

![Ronda inválida rechazada](capturas/1-1_ronda_invalida_rechazada.png)

Forzar la detención y reabrir: la copia local sigue siendo la ronda A:

![Reinicio conserva la copia válida](capturas/1-2_reinicio_conserva_copia.png)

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

**Capturas:**

G1-02 abierta en la ronda A → ronda `b`: la ficha muestra Ascensor 22 %:

![Ronda B, Ascensor 22 %](capturas/2-1_ronda_b_ascensor_22.png)

Ronda `vacia`: G1-02 desaparece y su ficha se cierra:

![Unidad desaparece, ficha cerrada](capturas/2-2_unidad_desaparece_ficha_cerrada.png)

## 3. Priorizar visitas: filtro «Solo batería baja» (pedido 1)

**Decisión:**
- El filtro es una **vista derivada**: el estado guarda la lista completa (`rows`) más un `onlyLowBattery`, y la lista visible se calcula.
- Así, al desactivarlo se recuperan todas las unidades sin pedir nada a la red ni a SQLite.
- Tampoco toca `selectedId`: "filtrar la lista solo cambia la lista" (completa el pedido 2).

**Cambios:**
- **`domain/Robot.kt`:** `isLowBattery` (menos de 30 %; 30 % justo no cuenta) y `LOW_BATTERY_LIMIT = 30`. La regla queda en el dominio.
- **`ui/PanelModel.kt`:**
  - `PanelState.onlyLowBattery`
  - `visibleRows`, calculada a partir de `rows`
  - `setOnlyLowBattery(enabled)`
  - Como el estado vive en el ViewModel, sobrevive a la rotación.
- **`ui/Board.kt`:**
  - Un `Switch` con la etiqueta "Solo batería baja (< 30 %)".
  - El contador y la lista usan `visibleRows`.
  - Si el filtro deja la lista vacía, muestra "Ninguna unidad con batería baja."
- **`ui/PanelActivity.kt`:** le pasa `model::setOnlyLowBattery` a `Board`.

**Pruebas en la app:**

| # | Entrada | Acción | Resultado observado |
|---|---|---|---|
| 1 | Ronda `a` (3 unidades) | Activar el filtro | Unidades (1): GO2-07 · 29 %. AMR-03 (30 % justo) queda afuera |
| 2 | Filtro activo | Rotar | El filtro sigue activo, Unidades (1) |
| 3 | Ficha G1-02 (76 %) abierta | Activar el filtro | G1-02 sale de la lista, pero la ficha sigue abierta |
| 4 | Servidor detenido, filtro activo | Actualizar y después desactivar el filtro | "Sin conexión…" y Unidades (3) con las tres unidades |

**Capturas:**

Filtro activo: solo GO2-07 (29 %); la ficha de G1-02 (76 %) sigue abierta:

![Filtro activo](capturas/3-1_filtro_activo.png)

Sin red: al desactivar el filtro vuelven todas las unidades:

![Sin red, filtro desactivado](capturas/3-2_sin_red_desactivar_filtro.png)

## 4. Recordar la inspección (pedido 3)

**Decisión:**
- La marca de "revisada" va en una **tabla aparte**, `inspections(id TEXT PRIMARY KEY)`, y no como columna de `fleet`.
- La idempotencia la garantiza la base: el id es la clave primaria y se inserta con `CONFLICT_IGNORE`.

**Cambios:**
- **`data/FleetStore.kt`:**
  - La base pasa a la **versión 2**. `onCreate` crea las dos tablas y `onUpgrade` crea `inspections` en las instalaciones existentes (sin borrar `fleet`).
  - `markInspected(id)` y `inspectedIds()`.
- **`data/FleetRepository.kt`:** `markInspected(id)` e `inspectedIds()`, en `Dispatchers.IO`.
- **`ui/PanelModel.kt`:**
  - `PanelState.inspectedIds` y `detailInspected`.
  - Al leer la copia local también se leen las inspecciones.
  - `markInspected(id)` guarda en SQLite y **vuelve a leer** de la base, que es la fuente de verdad.
- **`ui/Board.kt`:** en la ficha, el botón "Marcar como revisada" o, si ya está marcada, "✓ Revisada".

**Pruebas en la app:**

| # | Entrada | Acción | Resultado observado |
|---|---|---|---|
| 1 | App instalada con la base v1 | Instalar la versión nueva y abrir | Abre sin errores con la copia local (la migración v1 → v2 creó `inspections`) |
| 2 | Ronda `a`, ficha G1-02 | Marcar como revisada | La ficha muestra "✓ Revisada" |
| 3 | Después de la 2 | Abrir GO2-07 y volver a G1-02 | GO2-07 muestra el botón; G1-02, "✓ Revisada" |
| 4 | G1-02 revisada | Pasar a la ronda `b` y Actualizar | Ascensor 22 %, sigue "✓ Revisada" |
| 5 | Servidor detenido | Forzar la detención, reabrir y abrir G1-02 | "Copia local", "✓ Revisada" |
| 6 | Ficha AMR-03 sin marcar | Dos toques rápidos en "Marcar como revisada" | "✓ Revisada"; en la base hay una sola fila de AMR-03 (`SELECT id, COUNT(*) FROM inspections GROUP BY id` → `AMR-03|1`, `G1-02|1`) |

**Capturas:**

Marcar G1-02 como revisada:

![Marcada como revisada](capturas/4-1_marcar_revisada.png)

Tras actualizar a la ronda `b` y reabrir sin red: sigue revisada:

![Reinicio sin red, sigue revisada](capturas/4-2_reinicio_sin_red_sigue_revisada.png)

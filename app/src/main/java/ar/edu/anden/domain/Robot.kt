package ar.edu.anden.domain

/** Unidad de la flota ya validada: es lo único que se guarda y se muestra. */
data class Robot(val id: String, val sector: String, val battery: Int) {
    /** Prioridad de visita: menos de 30 % (30 % justo no cuenta). */
    val isLowBattery: Boolean get() = battery < LOW_BATTERY_LIMIT
}

const val LOW_BATTERY_LIMIT = 30

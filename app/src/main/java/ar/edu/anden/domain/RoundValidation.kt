package ar.edu.anden.domain

/** Una unidad tal como llega de afuera: cualquier campo puede faltar. */
data class Reading(val id: String?, val sector: String?, val battery: Int?)

sealed interface RoundCheck {
    data class Valid(val robots: List<Robot>) : RoundCheck
    data class Invalid(val reason: String) : RoundCheck
}

val BATTERY_RANGE = 0..100

/**
 * Una ronda se acepta o se rechaza completa: basta una unidad inválida para rechazarla.
 * Una ronda vacía es válida.
 */
fun validateRound(readings: List<Reading>): RoundCheck {
    val seen = mutableSetOf<String>()
    val robots = readings.map { reading ->
        val id = reading.id?.trim().orEmpty()
        if (id.isEmpty()) return RoundCheck.Invalid("Una unidad llegó sin identificador.")
        if (!seen.add(id)) return RoundCheck.Invalid("$id aparece repetido.")
        val sector = reading.sector?.trim().orEmpty()
        if (sector.isEmpty()) return RoundCheck.Invalid("$id llegó sin sector.")
        val battery = reading.battery ?: return RoundCheck.Invalid("$id llegó sin batería.")
        if (battery !in BATTERY_RANGE) {
            return RoundCheck.Invalid("$id informa batería $battery % (debe estar entre 0 y 100).")
        }
        Robot(id, sector, battery)
    }
    return RoundCheck.Valid(robots)
}

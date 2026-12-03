package ar.edu.anden.domain

/** Unidad de la flota ya validada: es lo único que se guarda y se muestra. */
data class Robot(val id: String, val sector: String, val battery: Int)

package ar.edu.anden.data

import ar.edu.anden.domain.Reading
import retrofit2.http.GET

/** Forma del JSON de GET /fleet. Es entrada externa: Gson puede dejar cualquier campo en null. */
data class RobotDto(val id: String?, val sector: String?, val battery: Int?)

fun RobotDto?.toReading() = Reading(this?.id, this?.sector, this?.battery)

interface FleetApi {
    @GET("fleet") suspend fun read(): List<RobotDto?>
}

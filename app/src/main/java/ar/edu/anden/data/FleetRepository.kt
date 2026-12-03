package ar.edu.anden.data

import android.content.Context
import ar.edu.anden.domain.Robot
import ar.edu.anden.domain.RoundCheck
import ar.edu.anden.domain.validateRound
import com.google.gson.JsonParseException
import com.google.gson.stream.MalformedJsonException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException

sealed interface RefreshResult {
    /** La ronda pasó la validación y reemplazó la copia local. */
    data class Accepted(val rows: List<Robot>) : RefreshResult
    /** La ronda se descartó completa; la copia local no se tocó. */
    data class Rejected(val reason: String) : RefreshResult
    /** No se pudo leer la API (sin red, servidor caído, HTTP con error). */
    data object Unavailable : RefreshResult
}

/** Coordina API → validación → SQLite. Es main-safe: hace su trabajo en Dispatchers.IO. */
class FleetRepository(private val api: FleetApi, private val store: FleetStore) {

    suspend fun local(): List<Robot> = withContext(Dispatchers.IO) { store.read() }

    suspend fun inspectedIds(): Set<String> = withContext(Dispatchers.IO) { store.inspectedIds() }

    suspend fun markInspected(id: String) = withContext(Dispatchers.IO) { store.markInspected(id) }

    suspend fun refresh(): RefreshResult = withContext(Dispatchers.IO) {
        val response = try {
            api.read()
        } catch (e: JsonParseException) {
            return@withContext RefreshResult.Rejected("La respuesta no tiene el formato esperado.")
        } catch (e: MalformedJsonException) {
            return@withContext RefreshResult.Rejected("La respuesta no tiene el formato esperado.")
        } catch (e: IOException) {
            return@withContext RefreshResult.Unavailable
        } catch (e: HttpException) {
            return@withContext RefreshResult.Unavailable
        }
        when (val check = validateRound(response.map { it.toReading() })) {
            is RoundCheck.Invalid -> RefreshResult.Rejected(check.reason)
            is RoundCheck.Valid -> {
                store.replace(check.robots)
                RefreshResult.Accepted(store.read())
            }
        }
    }

    fun close() = store.close()

    companion object {
        fun create(context: Context): FleetRepository {
            val api = Retrofit.Builder().baseUrl("http://localhost:8765/")
                .addConverterFactory(GsonConverterFactory.create()).build().create(FleetApi::class.java)
            return FleetRepository(api, FleetStore(context.applicationContext))
        }
    }
}

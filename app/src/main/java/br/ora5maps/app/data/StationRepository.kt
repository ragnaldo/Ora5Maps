package br.ora5maps.app.data

import br.ora5maps.core.api.ApiError
import br.ora5maps.core.api.StationSource
import br.ora5maps.core.station.Station
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

sealed interface RefreshResult {
    data class Ok(val count: Int) : RefreshResult
    data object NoKey : RefreshResult
    data object Unauthorized : RefreshResult
    data object Offline : RefreshResult
}

/** Cache local dos postos; o Open Charge Map só é chamado no [refresh]. */
class StationRepository(private val dao: StationDao, private val ocm: (String) -> StationSource) {

    fun all(): Flow<List<Station>> = dao.all().map { list -> list.map { it.toStation() } }

    suspend fun count(): Int = dao.count()

    suspend fun refresh(apiKey: String): RefreshResult {
        if (apiKey.isBlank()) return RefreshResult.NoKey
        val list = try {
            ocm(apiKey.trim()).stationsBrazil()
        } catch (e: ApiError.Unauthorized) {
            return RefreshResult.Unauthorized
        } catch (e: ApiError) {
            return RefreshResult.Offline
        }
        // Resposta vazia não apaga o cache.
        if (list.isNotEmpty()) dao.upsertFromSource(list.map { StationEntity.from(it) })
        return RefreshResult.Ok(list.size)
    }

    suspend fun setFavorite(id: String, fav: Boolean) = dao.setFavorite(id, fav)

    suspend fun addManual(s: Station) = dao.upsert(listOf(StationEntity.from(s.copy(isManual = true))))
}

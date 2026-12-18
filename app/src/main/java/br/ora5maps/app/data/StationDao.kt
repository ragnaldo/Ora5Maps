package br.ora5maps.app.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface StationDao {
    @Query("SELECT * FROM stations")
    fun all(): Flow<List<StationEntity>>

    @Query("SELECT COUNT(*) FROM stations")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(list: List<StationEntity>)

    @Query("SELECT id FROM stations WHERE isFavorite = 1")
    suspend fun favoriteIds(): List<String>

    @Query("DELETE FROM stations WHERE isManual = 0")
    suspend fun deleteFromSource()

    @Query("UPDATE stations SET isFavorite = :fav WHERE id = :id")
    suspend fun setFavorite(id: String, fav: Boolean)

    /** Troca os postos do Open Charge Map; mantém favoritos e nunca apaga os manuais. */
    @Transaction
    suspend fun upsertFromSource(list: List<StationEntity>) {
        val favorites = favoriteIds().toSet()
        deleteFromSource()
        upsert(list.map { if (it.id in favorites) it.copy(isFavorite = true) else it })
    }
}

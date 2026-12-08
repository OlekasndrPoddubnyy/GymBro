package com.my.gymbro.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CardioDao {
    @Query("SELECT * FROM sessioni_cardio ORDER BY inizio DESC")
    fun sessioni(): Flow<List<SessioneCardio>>

    @Query("SELECT * FROM punti_gps WHERE sessioneId = :sessioneId ORDER BY tempo")
    fun punti(sessioneId: Long): Flow<List<PuntoGps>>

    @Insert suspend fun inserisci(s: SessioneCardio): Long
    @Update suspend fun aggiorna(s: SessioneCardio)
    @Insert suspend fun inserisciPunti(p: List<PuntoGps>)

    @Query("DELETE FROM sessioni_cardio WHERE id = :id") suspend fun elimina(id: Long)

    /** Sessione e tracciato insieme: o tutto o niente. */
    @Transaction
    suspend fun salvaConTracciato(s: SessioneCardio, punti: List<PuntoGps>): Long {
        val id = inserisci(s)
        if (punti.isNotEmpty()) inserisciPunti(punti.map { it.copy(id = 0, sessioneId = id) })
        return id
    }

    // Backup
    @Query("SELECT * FROM sessioni_cardio") suspend fun tutteSessioni(): List<SessioneCardio>
    @Query("SELECT * FROM punti_gps") suspend fun tuttiPunti(): List<PuntoGps>
    @Insert suspend fun inserisciSessioni(s: List<SessioneCardio>)
    @Query("DELETE FROM punti_gps") suspend fun svuotaPunti()
    @Query("DELETE FROM sessioni_cardio") suspend fun svuotaSessioni()
}

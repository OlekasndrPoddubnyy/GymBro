package com.my.gymbro.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface GymBroDao {

    // ---------- Esercizi (libreria) ----------
    @Query("SELECT * FROM esercizi ORDER BY nome")
    fun getEsercizi(): Flow<List<Esercizio>>

    @Query("SELECT * FROM esercizi")
    suspend fun tuttiEsercizi(): List<Esercizio>

    @Insert suspend fun insertEsercizio(esercizio: Esercizio): Long
    @Insert suspend fun insertEsercizi(esercizi: List<Esercizio>)
    @Update suspend fun updateEsercizio(esercizio: Esercizio)
    @Delete suspend fun deleteEsercizio(esercizio: Esercizio)

    /** Nomi delle schede che contengono l'esercizio (bloccano l'eliminazione). */
    @Query(
        """
        SELECT DISTINCT s.nome FROM schede s
        JOIN esercizi_scheda es ON es.schedaId = s.id
        WHERE es.esercizioId = :esercizioId
        ORDER BY s.nome
        """
    )
    suspend fun schedeConEsercizio(esercizioId: Long): List<String>

    /** true se l'esercizio compare nello storico degli allenamenti (anche questo blocca l'eliminazione). */
    @Query("SELECT EXISTS(SELECT 1 FROM serie_eseguite WHERE esercizioId = :esercizioId)")
    suspend fun esercizioNelloStorico(esercizioId: Long): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM esercizi WHERE id = :id)")
    suspend fun esercizioEsiste(id: Long): Boolean

    // ---------- Schede ----------
    @Query("SELECT * FROM schede ORDER BY dataCreazione DESC")
    fun getSchede(): Flow<List<Scheda>>

    @Transaction
    @Query("SELECT * FROM schede WHERE id = :schedaId")
    fun getSchedaConEsercizi(schedaId: Long): Flow<SchedaConEsercizi?>

    // Letture una-tantum (non Flow): usabili dentro una transazione.
    @Query("SELECT * FROM schede")
    suspend fun tutteSchede(): List<Scheda>

    @Transaction
    @Query("SELECT * FROM schede WHERE id = :schedaId")
    suspend fun schedaConEserciziOra(schedaId: Long): SchedaConEsercizi?

    @Insert suspend fun insertScheda(scheda: Scheda): Long
    @Update suspend fun updateScheda(scheda: Scheda)
    @Delete suspend fun deleteScheda(scheda: Scheda)

    // ---------- Esercizi in scheda + serie ----------
    @Insert suspend fun insertEsercizioScheda(es: EsercizioScheda): Long

    @Insert suspend fun insertSerie(serie: List<SeriePianificata>)

    @Query("DELETE FROM esercizi_scheda WHERE schedaId = :schedaId")
    suspend fun deleteEserciziDiScheda(schedaId: Long)

    /**
     * Salva una scheda con i suoi esercizi e le relative serie in un'unica transazione.
     * Per le schede esistenti rimpiazza l'intero contenuto (cancella gli esercizi-in-scheda —
     * CASCADE rimuove le serie — e reinserisce). La riga Scheda è conservata per non azzerare
     * gli eventuali riferimenti delle Sessioni (FK SET_NULL). [ordine] è derivato dalla posizione.
     */
    @Transaction
    suspend fun salvaSchedaConEsercizi(
        scheda: Scheda,
        esercizi: List<Pair<EsercizioScheda, List<SeriePianificata>>>
    ): Long {
        val schedaId = if (scheda.id == 0L) insertScheda(scheda)
        else { updateScheda(scheda); scheda.id }
        deleteEserciziDiScheda(schedaId)
        esercizi.forEachIndexed { idx, (es, serie) ->
            val esId = insertEsercizioScheda(es.copy(id = 0, schedaId = schedaId, ordine = idx))
            insertSerie(serie.map { it.copy(id = 0, esercizioSchedaId = esId) })
        }
        return schedaId
    }

    // ---------- Sessioni / serie eseguite ----------
    @Insert suspend fun insertSessione(sessione: Sessione): Long

    /**
     * Segna la fine della sessione [id]. Tocca solo dataFine: riscrivere tutta la riga rimetterebbe
     * uno schedaId non più valido se nel frattempo la scheda è stata eliminata (FK SET_NULL).
     */
    @Query("UPDATE sessioni SET dataFine = :fine WHERE id = :id")
    suspend fun chiudiSessione(id: Long, fine: Long)

    @Insert suspend fun insertSerieEseguita(serie: SerieEseguita): Long

    /**
     * Sposta avanti la fine della sessione [id] a [fine], mai indietro: dopo ogni serie, così un
     * allenamento interrotto (app chiusa da Android, crash) ha comunque una durata. MAX rende
     * innocuo l'ordine con cui arriva rispetto a [chiudiSessione].
     */
    @Query("UPDATE sessioni SET dataFine = MAX(COALESCE(dataFine, 0), :fine) WHERE id = :id")
    suspend fun estendiSessione(id: Long, fine: Long)

    /** Cancella la sessione [id] solo se non ha nessuna serie registrata. */
    @Query(
        """
        DELETE FROM sessioni WHERE id = :id
          AND NOT EXISTS (SELECT 1 FROM serie_eseguite WHERE sessioneId = :id)
        """
    )
    suspend fun deleteSessioneVuota(id: Long)

    // ---------- Correzioni dello storico ----------
    /** Corregge i valori di una serie registrata (es. 800 kg scritti al posto di 80). */
    @Query("UPDATE serie_eseguite SET ripetizioni = :ripetizioni, pesoKg = :pesoKg, durataSec = :durataSec WHERE id = :id")
    suspend fun correggiSerie(id: Long, ripetizioni: Int?, pesoKg: Float?, durataSec: Int?)

    @Query("SELECT sessioneId FROM serie_eseguite WHERE id = :id")
    suspend fun sessioneDiSerie(id: Long): Long?

    @Query("DELETE FROM serie_eseguite WHERE id = :id")
    suspend fun deleteSerieEseguita(id: Long)

    @Query("DELETE FROM serie_eseguite WHERE sessioneId = :id")
    suspend fun deleteSerieDiSessione(id: Long)

    @Query("DELETE FROM sessioni WHERE id = :id")
    suspend fun deleteSessione(id: Long)

    @Query("SELECT * FROM sessioni ORDER BY dataInizio DESC")
    fun getSessioni(): Flow<List<Sessione>>

    @Query("SELECT * FROM sessioni WHERE id = :id")
    suspend fun sessione(id: Long): Sessione?

    /** Le serie già registrate della sessione [id], nell'ordine in cui sono state fatte. */
    @Query("SELECT * FROM serie_eseguite WHERE sessioneId = :id ORDER BY id")
    suspend fun serieDiSessione(id: Long): List<SerieEseguita>

    /**
     * Serie realmente eseguite per [esercizioId] nell'ultima sessione che lo conteneva
     * (esclusa [sessioneCorrente]), ordinate per numero e poi per esecuzione. Alimenta la
     * pre-compilazione (sovraccarico progressivo).
     */
    @Query(
        """
        SELECT se.* FROM serie_eseguite se
        WHERE se.esercizioId = :esercizioId
          AND se.sessioneId = (
            SELECT s2.id FROM sessioni s2
            JOIN serie_eseguite se2 ON se2.sessioneId = s2.id
            WHERE se2.esercizioId = :esercizioId AND s2.id != :sessioneCorrente
            ORDER BY s2.dataInizio DESC
            LIMIT 1
          )
        ORDER BY se.numero, se.id
        """
    )
    suspend fun ultimeSerieEseguite(esercizioId: Long, sessioneCorrente: Long): List<SerieEseguita>

    // ---------- Backup: tutte le righe, e ripristino con gli stessi id ----------
    @Query("SELECT * FROM esercizi_scheda") suspend fun tuttiEserciziScheda(): List<EsercizioScheda>
    @Query("SELECT * FROM serie_pianificate") suspend fun tutteSeriePianificate(): List<SeriePianificata>
    @Query("SELECT * FROM sessioni") suspend fun tutteSessioni(): List<Sessione>
    @Query("SELECT * FROM serie_eseguite") suspend fun tutteSerieEseguite(): List<SerieEseguita>

    @Insert suspend fun insertSchede(schede: List<Scheda>)
    @Insert suspend fun insertEserciziScheda(righe: List<EsercizioScheda>)
    @Insert suspend fun insertSessioni(sessioni: List<Sessione>)
    @Insert suspend fun insertSerieEseguite(serie: List<SerieEseguita>)

    // Dai figli ai genitori, per non violare le chiavi esterne.
    @Query("DELETE FROM serie_eseguite") suspend fun svuotaSerieEseguite()
    @Query("DELETE FROM sessioni") suspend fun svuotaSessioni()
    @Query("DELETE FROM serie_pianificate") suspend fun svuotaSeriePianificate()
    @Query("DELETE FROM esercizi_scheda") suspend fun svuotaEserciziScheda()
    @Query("DELETE FROM schede") suspend fun svuotaSchede()
    @Query("DELETE FROM esercizi") suspend fun svuotaEsercizi()

    // ---------- Report ----------
    @Query(
        """
        SELECT s.id AS sessioneId, s.dataInizio AS dataInizio,
               se.esercizioId AS esercizioId, e.nome AS nomeEsercizio, e.gruppoMuscolare AS gruppoMuscolare,
               se.numero AS numero, se.ripetizioni AS ripetizioni, se.pesoKg AS pesoKg, se.durataSec AS durataSec,
               e.chiaveSeed AS chiaveSeed, se.id AS serieId
        FROM serie_eseguite se
        JOIN sessioni s ON s.id = se.sessioneId
        JOIN esercizi e ON e.id = se.esercizioId
        ORDER BY s.dataInizio
        """
    )
    fun getRigheReport(): Flow<List<RigaReport>>
}
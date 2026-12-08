package com.my.gymbro.ui

import android.content.Context
import android.os.SystemClock
import com.my.gymbro.CorsaService
import com.my.gymbro.GymBroApplication
import com.my.gymbro.data.AttivitaCardio
import com.my.gymbro.data.PuntoGps
import com.my.gymbro.data.SessioneCardio
import com.my.gymbro.data.TracciaGps
import com.my.gymbro.data.calorieStimate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/**
 * Allenamento all'aperto con il GPS. Vive nel processo (tenuto in vita da [CorsaService], che riceve
 * le posizioni): la schermata si può chiudere e riaprire senza perdere niente.
 * I tempi attivi usano [SystemClock.elapsedRealtime], che non salta se cambia l'ora del telefono.
 */
object CorsaEngine {

    data class Stato(
        val attivita: AttivitaCardio,
        /** Ora di inizio, per la data della sessione. */
        val inizio: Long,
        /** Millisecondi di movimento prima dell'ultima ripresa. */
        val attivoPrimaMs: Long = 0,
        /** elapsedRealtime dell'ultima ripresa; null = in pausa. */
        val ripresoIl: Long? = SystemClock.elapsedRealtime(),
        val distanzaM: Double = 0.0,
        val salitaM: Double = 0.0,
        /** Precisione dell'ultimo fix ricevuto; null = nessun segnale ancora. */
        val precisioneM: Float? = null,
        val tracciato: List<PuntoGps> = emptyList(),
    ) {
        val inPausa: Boolean get() = ripresoIl == null
        fun attivoMs(ora: Long = SystemClock.elapsedRealtime()): Long = attivoPrimaMs + (ripresoIl?.let { ora - it } ?: 0)
        val segnaleBuono: Boolean get() = precisioneM != null && precisioneM <= com.my.gymbro.data.PRECISIONE_MAX_M
    }

    private val _stato = MutableStateFlow<Stato?>(null)
    val stato: StateFlow<Stato?> = _stato.asStateFlow()
    private var traccia: TracciaGps? = null

    val attiva: Boolean get() = _stato.value != null

    fun avvia(context: Context, attivita: AttivitaCardio) {
        if (attiva) return
        traccia = TracciaGps(attivita)
        _stato.value = Stato(attivita = attivita, inizio = System.currentTimeMillis())
        CorsaService.start(context)
    }

    fun pausa() {
        val s = _stato.value ?: return
        val ripreso = s.ripresoIl ?: return
        traccia?.pausa()
        _stato.value = s.copy(attivoPrimaMs = s.attivoPrimaMs + SystemClock.elapsedRealtime() - ripreso, ripresoIl = null)
    }

    fun riprendi() {
        val s = _stato.value ?: return
        if (!s.inPausa) return
        _stato.value = s.copy(ripresoIl = SystemClock.elapsedRealtime())
    }

    /** Nuova posizione dal servizio (thread principale). In pausa aggiorna solo la precisione. */
    fun posizione(tempo: Long, lat: Double, lon: Double, precisioneM: Float?, altitudine: Double?) {
        val s = _stato.value ?: return
        val t = traccia ?: return
        if (s.inPausa) {
            _stato.value = s.copy(precisioneM = precisioneM)
            return
        }
        val accettato = t.aggiungi(tempo, lat, lon, precisioneM, altitudine)
        _stato.value = if (accettato) {
            s.copy(precisioneM = precisioneM, distanzaM = t.distanzaM, salitaM = t.salitaM, tracciato = t.punti.toList())
        } else {
            s.copy(precisioneM = precisioneM)
        }
    }

    /** GPS spento o permesso tolto: la sessione resta aperta ma senza segnale. */
    fun segnalePerso() {
        _stato.value = _stato.value?.copy(precisioneM = null)
    }

    /** Salva la sessione con il tracciato e chiude. @return l'id salvato, null se non c'era niente. */
    suspend fun termina(app: GymBroApplication): Long? {
        val s = _stato.value ?: return null
        val punti = traccia?.punti?.toList().orEmpty()
        val durata = (s.attivoMs() / 1000).toInt()
        if (durata <= 0) { chiudi(); return null }
        val distanza = s.distanzaM.roundToInt().takeIf { it > 0 }
        val peso = app.memoriaBuddy.dati.value.profilo.pesoKg
        val sessione = SessioneCardio(
            attivita = s.attivita,
            inizio = s.inizio,
            durataSec = durata,
            distanzaM = distanza,
            dislivelloM = s.salitaM.roundToInt().takeIf { it > 0 },
            calorie = calorieStimate(s.attivita, durata, distanza, null, peso),
            gps = punti.isNotEmpty(),
        )
        // Si chiude solo dopo il salvataggio: se fallisce, la sessione resta aperta e si può riprovare.
        val id = app.repository.salvaCardio(sessione, punti)
        chiudi()
        return id
    }

    /** Chiude senza salvare. */
    fun chiudi() {
        traccia = null
        _stato.value = null
    }
}

package com.my.gymbro.ui

import com.my.gymbro.MainActivity
import com.my.gymbro.data.Modalita
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Stato dell'allenamento in corso visibile al resto dell'app (barra "in corso", notifica del
 * [com.my.gymbro.TimerService]) e segnali per beep/vibrazione, che il servizio riproduce anche
 * con l'app in background.
 */
object AllenamentoAttivo {

    data class Info(
        val nomeScheda: String,
        /** Per la barra "in corso" nell'app: con i secondi, cambia a ogni secondo. */
        val testo: String,
        /** Per la notifica: cambia solo con fase e serie, i secondi li conta Android. */
        val notifica: ContenutoNotifica,
    )

    private val _info = MutableStateFlow<Info?>(null)
    /** null = nessun allenamento in corso. */
    val info: StateFlow<Info?> = _info.asStateFlow()

    private val _segnali = MutableSharedFlow<Segnale>(extraBufferCapacity = 8)
    val segnali: SharedFlow<Segnale> = _segnali.asSharedFlow()

    fun aggiorna(info: Info?) {
        _info.value = info
    }

    fun segnala(s: Segnale) {
        _segnali.tryEmit(s)
    }
}

/**
 * Tempo da far contare ad Android nella notifica, in ora di sistema: la fine di un conto alla
 * rovescia ([indietro]) o l'inizio di un cronometro in avanti. Così la notifica non va
 * ricostruita a ogni secondo.
 */
data class CronometroNotifica(val baseMs: Long, val indietro: Boolean)

/** I pulsanti delle notifiche. Il [com.my.gymbro.TimerService] li riceve e li passa ai motori. */
enum class ComandoNotifica {
    TIMER_SALTA, TIMER_AVANTI, TIMER_FINE_SERIE, TIMER_STOP,
    ALLENAMENTO_SALTA_PREPARAZIONE, ALLENAMENTO_COMPLETA, ALLENAMENTO_SALTA_RECUPERO, ALLENAMENTO_INIZIA,
}

data class PulsanteNotifica(val etichetta: String, val comando: ComandoNotifica)

/**
 * Quello che mostra la notifica di timer o allenamento. Non contiene i secondi, quindi resta uguale
 * per tutta una fase: il servizio la ripubblica solo quando cambia.
 * [passo]: la serie dell'allenamento a cui valgono i pulsanti (null per il timer).
 * [apri]: dove porta il tocco ([MainActivity.APRI_TIMER] o APRI_ALLENAMENTO).
 */
data class ContenutoNotifica(
    val titolo: String,
    val testo: String,
    val cronometro: CronometroNotifica? = null,
    val pulsanti: List<PulsanteNotifica> = emptyList(),
    val passo: Int? = null,
    val apri: String? = null,
)

/** La notifica dell'allenamento in corso: cosa si sta facendo e il pulsante per andare avanti. */
fun notificaAllenamento(s: StatoEsecuzione): ContenutoNotifica {
    val es = s.esercizioCorrente
    val nome = es?.nome ?: "Esercizio"
    val serie = es?.let { " · serie ${s.indiceSerie + 1}/${it.serie.size}" }.orEmpty()
    val aTempo = es?.modalita == Modalita.TEMPO
    val (testo, pulsante) = when (s.fase) {
        Fase.PREPARAZIONE -> "Preparati · $nome" to
            PulsanteNotifica("Salta", ComandoNotifica.ALLENAMENTO_SALTA_PREPARAZIONE)
        Fase.ESECUZIONE -> {
            // Completa registra i valori proposti (o quelli scelti nell'app): si vedono qui.
            val valori = if (aTempo) "" else valoriProposti(s.ripInput, s.pesoInput)
            val completa = PulsanteNotifica("Completa", ComandoNotifica.ALLENAMENTO_COMPLETA)
                // Senza ripetizioni proposte si salverebbe una serie vuota: si sceglie nell'app.
                .takeIf { aTempo || s.ripInput.isNotBlank() }
            "$nome$serie$valori" to completa
        }
        Fase.RECUPERO -> "Riposo · poi $nome$serie" to
            PulsanteNotifica("Salta recupero", ComandoNotifica.ALLENAMENTO_SALTA_RECUPERO)
        Fase.ATTESA -> "Prossimo: $nome" to PulsanteNotifica("Inizia", ComandoNotifica.ALLENAMENTO_INIZIA)
        Fase.COMPLETATO -> "Completato" to null
    }
    val conTempo = s.fase == Fase.PREPARAZIONE || s.fase == Fase.RECUPERO || (s.fase == Fase.ESECUZIONE && aTempo)
    return ContenutoNotifica(
        titolo = "Allenamento · ${s.nomeScheda}",
        testo = testo,
        cronometro = s.cronometro.takeIf { conTempo },
        pulsanti = listOfNotNull(pulsante),
        passo = s.indicePasso,
        apri = MainActivity.APRI_ALLENAMENTO,
    )
}

/** "10 × 60 kg", "10 rip" o niente, come la serie verrebbe salvata. */
private fun valoriProposti(rip: String, peso: String): String = when {
    rip.isBlank() -> ""
    peso.isBlank() -> " · $rip rip"
    else -> " · $rip × $peso kg"
}

/** La notifica del Timer a serie (null in configurazione: il timer non è attivo). */
fun notificaTimer(s: StatoTimer): ContenutoNotifica? {
    val serie = "serie ${s.serieCorrente + 1}/${s.serieTotali}"
    val testo = when (s.fase) {
        FaseTimer.CONFIG -> return null
        FaseTimer.PREPARAZIONE -> "Si parte · $serie"
        FaseTimer.SERIE -> "Lavoro · $serie"
        FaseTimer.RECUPERO -> "Riposo · $serie"
        FaseTimer.ATTESA -> "In attesa · serie ${s.serieCorrente + 2}/${s.serieTotali}"
    }
    val avanti = when {
        s.fase == FaseTimer.ATTESA -> PulsanteNotifica("Avanti", ComandoNotifica.TIMER_AVANTI)
        s.fase == FaseTimer.SERIE && s.lavoroLibero ->
            PulsanteNotifica(if (s.ultimaSerie) "Fine" else "Recupero", ComandoNotifica.TIMER_FINE_SERIE)
        else -> PulsanteNotifica("Salta", ComandoNotifica.TIMER_SALTA)
    }
    return ContenutoNotifica(
        titolo = "GymBro Timer",
        testo = testo,
        cronometro = s.cronometro.takeIf { s.fase != FaseTimer.ATTESA },
        pulsanti = listOf(avanti, PulsanteNotifica("Stop", ComandoNotifica.TIMER_STOP)),
        apri = MainActivity.APRI_TIMER,
    )
}

/** Testo breve dello stato di esecuzione per la barra "in corso" (es. "Riposo · 0:42"). */
fun descriviEsecuzione(s: StatoEsecuzione): String {
    val tempo = "%d:%02d".format(s.secondiRimanenti / 60, s.secondiRimanenti % 60)
    val es = s.esercizioCorrente
    return when (s.fase) {
        Fase.PREPARAZIONE -> "Preparati · $tempo"
        Fase.ESECUZIONE -> {
            val nome = es?.nome ?: "Esercizio"
            val serie = es?.let { " · serie ${s.indiceSerie + 1}/${it.serie.size}" }.orEmpty()
            when {
                // Il nome resta fuori dalla stringa di formato: può contenere "%".
                s.lavoroLibero -> "$nome · " + "+%d:%02d".format(s.secondiTrascorsi / 60, s.secondiTrascorsi % 60)
                es?.modalita == Modalita.TEMPO ->"$nome · $tempo"
                else -> "$nome$serie"
            }
        }
        Fase.RECUPERO -> "Riposo · $tempo"
        Fase.ATTESA -> "Prossimo: ${es?.nome ?: "esercizio"}"
        Fase.COMPLETATO -> "Completato"
    }
}

/** Testo breve dello stato del timer libero (es. "Lavoro · 0:32 · serie 2/5"). */
fun descriviTimer(s: StatoTimer): String {
    val tempo = if (s.fase == FaseTimer.SERIE && s.lavoroLibero)
        "+%d:%02d".format(s.secondiTrascorsi / 60, s.secondiTrascorsi % 60)
    else "%d:%02d".format(s.secondiRimanenti / 60, s.secondiRimanenti % 60)
    val fase = when (s.fase) {
        FaseTimer.PREPARAZIONE -> "Si parte"
        FaseTimer.SERIE -> "Lavoro"
        FaseTimer.RECUPERO -> "Riposo"
        FaseTimer.ATTESA -> return "In attesa · serie ${s.serieCorrente + 2}/${s.serieTotali}"
        FaseTimer.CONFIG -> return "Timer"
    }
    return "$fase · $tempo · serie ${s.serieCorrente + 1}/${s.serieTotali}"
}

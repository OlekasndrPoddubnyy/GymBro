package com.my.gymbro.data

import kotlin.math.roundToInt

// Regole di Gym Buddy (progressione doppia guidata dall'obiettivo), senza dipendenze da Android né dal database.

private const val MARGINE_PROGRESSIONE_RAPIDA = 2

/** Oltre questa quota del carico l'incremento si dimezza: 4 kg → 5 kg, non 6. */
private const val QUOTA_MASSIMA_AUMENTO = 0.25f

/**
 * Per cosa ci si allena. Ogni obiettivo ha parametri fissi: l'utente sceglie l'obiettivo, non i numeri.
 *
 * - Forza: poche ripetizioni e carichi alti. Una ripetizione alla volta e una sola conferma, perché la
 *   leva principale è il peso; vicino al massimo si stalla prima, quindi lo scarico arriva dopo due
 *   sessioni incomplete.
 * - Ipertrofia: doppia progressione classica 8-12, due ripetizioni alla volta confermate due volte;
 *   chi supera l'obiettivo di slancio conferma il doppio.
 * - Resistenza: tante ripetizioni, recuperi brevi e carico che sale piano (metà incremento). Le serie
 *   si giudicano sulla media: un calo nelle ultime è normale e non è un fallimento.
 */
enum class Scopo(
    val label: String,
    val ripMin: Int,
    val ripMax: Int,
    /** Corpo libero: senza peso da aggiungere il range si allunga prima della variante più difficile. */
    val ripMaxCorpoLibero: Int,
    val passoRip: Int,
    val conferme: Int,
    /** Frazione dell'incremento dell'attrezzo usata a ogni aumento di peso. */
    val quotaIncremento: Float,
    val incompletePerScarico: Int,
    val quotaScarico: Float,
    val progressioneRapida: Boolean,
    /** Sessione completa se la media delle ripetizioni raggiunge l'obiettivo, non ogni serie. */
    val sullaMedia: Boolean,
    val recupero: String,
    val descrizione: String,
) {
    FORZA(
        "Forza", ripMin = 4, ripMax = 6, ripMaxCorpoLibero = 8, passoRip = 1, conferme = 1,
        quotaIncremento = 1f, incompletePerScarico = 2, quotaScarico = 0.10f,
        progressioneRapida = false, sullaMedia = false, recupero = "2-3 min",
        descrizione = "4-6 ripetizioni pesanti: una in più a ogni sessione riuscita, poi più peso.",
    ),
    IPERTROFIA(
        "Ipertrofia", ripMin = 8, ripMax = 12, ripMaxCorpoLibero = 15, passoRip = 2, conferme = 2,
        quotaIncremento = 1f, incompletePerScarico = 3, quotaScarico = 0.10f,
        progressioneRapida = true, sullaMedia = false, recupero = "60-90 s",
        descrizione = "8-12 ripetizioni: due in più ogni due sessioni riuscite, poi più peso.",
    ),
    RESISTENZA(
        "Resistenza", ripMin = 15, ripMax = 20, ripMaxCorpoLibero = 30, passoRip = 2, conferme = 1,
        quotaIncremento = 0.5f, incompletePerScarico = 3, quotaScarico = 0.10f,
        progressioneRapida = true, sullaMedia = true, recupero = "30-60 s",
        descrizione = "15-20 ripetizioni con recuperi brevi: conta la media delle serie, il peso sale di poco.",
    );

    companion object {
        /** Dati salvati prima degli obiettivi: si deduce dal vecchio minimo del range. */
        fun daRange(ripMin: Int?): Scopo = when {
            ripMin == null -> IPERTROFIA
            ripMin <= FORZA.ripMax -> FORZA
            ripMin >= RESISTENZA.ripMin -> RESISTENZA
            else -> IPERTROFIA
        }
    }
}

data class RegoleBuddy(
    val scopo: Scopo = Scopo.IPERTROFIA,
    val incrementoKg: Float? = 2.5f,   // null = corpo libero: il carico non sale
    /** Macchine assistite: più carico = più aiuto. Non si salva, si ricava dal nome ([caricoInverso]). */
    val caricoInverso: Boolean = false,
) {
    val ripMin: Int get() = scopo.ripMin
    val ripMax: Int get() = if (incrementoKg == null) scopo.ripMaxCorpoLibero else scopo.ripMax
    val passoRip: Int get() = scopo.passoRip
    val conferme: Int get() = scopo.conferme

    /** Le ripetizioni scritte in scheda, riportate nel range dell'obiettivo. */
    fun ripetizioniIniziali(inScheda: Int?): Int = (inScheda ?: ripMin).coerceIn(ripMin, ripMax)
}

/** Trazioni e dip assistiti: il peso impostato alleggerisce, quindi progredire vuol dire toglierne. */
fun caricoInverso(nomeEsercizio: String): Boolean = "assistit" in nomeEsercizio.lowercase()

data class Obiettivo(val ripetizioni: Int, val caricoKg: Float?)

data class SerieFatta(val ripetizioni: Int, val caricoKg: Float?)

/** Ciò che Gym Buddy propone: non vale finché l'utente non lo accetta. */
sealed interface Proposta {
    /** Obiettivo che varrebbe accettando; null = solo un consiglio, la scheda non cambia. */
    val obiettivo: Obiettivo?

    data class PiuRipetizioni(override val obiettivo: Obiettivo) : Proposta
    data class PiuPeso(override val obiettivo: Obiettivo) : Proposta
    data class Scarico(override val obiettivo: Obiettivo) : Proposta
    data class CorreggiCarico(override val obiettivo: Obiettivo) : Proposta

    /** Macchina assistita: meno aiuto, cioè meno peso impostato. */
    data class MenoAiuto(override val obiettivo: Obiettivo) : Proposta

    /** Corpo libero a fine range: zavorra o variante più difficile. */
    data object VariantePiuDifficile : Proposta {
        override val obiettivo: Obiettivo? = null
    }
}

data class StatoBuddy(
    val obiettivo: Obiettivo,
    val completeDiFila: Int = 0,
    val incompleteDiFila: Int = 0,
    val calibrazione: Boolean = false, // prima sessione dopo una sostituzione o un cambio di obiettivo
    val proposta: Proposta? = null,
)

/**
 * Stato dopo una sessione. L'obiettivo non cambia mai qui, solo con [accetta].
 *
 * @param seriePreviste serie in scheda: una saltata rende la sessione incompleta.
 * @param fatte serie registrate; se nessuna, l'esercizio non è stato svolto e nulla cambia.
 */
fun StatoBuddy.dopoSessione(regole: RegoleBuddy, seriePreviste: Int, fatte: List<SerieFatta>): StatoBuddy {
    if (fatte.isEmpty()) return this
    // Senza carico in obiettivo (es. iperestensioni) si progredisce a ripetizioni finché non si usa un peso.
    if (calibrazione || obiettivo.caricoKg == null) {
        val usato = fatte.last().caricoKg
        if (usato != null && usato != obiettivo.caricoKg) {
            return copy(
                calibrazione = false,
                completeDiFila = 0,
                incompleteDiFila = 0,
                proposta = Proposta.CorreggiCarico(obiettivo.copy(caricoKg = usato)),
            )
        }
    }

    val scopo = regole.scopo
    val completa = fatte.size >= seriePreviste &&
        fatte.all { it.caricoBasta(obiettivo, regole.caricoInverso) } &&
        fatte.ripetizioniValide(scopo) >= obiettivo.ripetizioni
    if (!completa) {
        // La calibrazione non conta come sessione fallita.
        val incomplete = if (calibrazione) 0 else incompleteDiFila + 1
        return copy(
            calibrazione = false,
            completeDiFila = 0,
            incompleteDiFila = incomplete,
            proposta = if (incomplete >= scopo.incompletePerScarico) scarico(obiettivo, regole) else null,
        )
    }

    val doppia = scopo.progressioneRapida &&
        fatte.ripetizioniValide(scopo) >= obiettivo.ripetizioni + MARGINE_PROGRESSIONE_RAPIDA
    val complete = completeDiFila + if (doppia) 2 else 1
    return copy(
        calibrazione = false,
        completeDiFila = complete,
        incompleteDiFila = 0,
        proposta = if (complete >= regole.conferme) avanzamento(obiettivo, regole) else null,
    )
}

/** L'utente accetta: il nuovo obiettivo vale dalla sessione successiva e i contatori ripartono. */
fun StatoBuddy.accetta(): StatoBuddy {
    val p = proposta ?: return this
    return StatoBuddy(obiettivo = p.obiettivo ?: obiettivo)
}

/** L'utente rifiuta: obiettivo invariato; i contatori ripartono per non riproporlo ogni volta. */
fun StatoBuddy.rifiuta(): StatoBuddy = if (proposta == null) this else StatoBuddy(obiettivo = obiettivo)

/**
 * Obiettivo equivalente con un altro scopo: stesso massimale stimato (formula di Epley), ripetizioni al
 * minimo del nuovo range. Da 12 × 40 kg: forza 4 × 50 kg, resistenza 15 × 37,5 kg. Il carico è una stima,
 * quindi la sessione successiva va in calibrazione. Sulle macchine assistite l'aiuto resta quello.
 */
fun Obiettivo.perScopo(regole: RegoleBuddy, nuovo: Scopo): Obiettivo {
    val nuoveRegole = regole.copy(scopo = nuovo)
    val rip = nuoveRegole.ripMin
    val carico = caricoKg
    if (carico == null || regole.caricoInverso) return Obiettivo(rip, carico)
    val massimale = carico * (1 + ripetizioni / 30f)
    val stima = massimale / (1 + rip / 30f)
    val passo = regole.incrementoKg?.takeIf { it > 0f } ?: 0.5f
    val arrotondato = (stima / passo).roundToInt() * passo
    return Obiettivo(rip, arrotondato.takeIf { it > 0f } ?: passo)
}

/** Con meno peso dell'obiettivo la serie non conta; sulle macchine assistite, con più aiuto. */
private fun SerieFatta.caricoBasta(obiettivo: Obiettivo, inverso: Boolean): Boolean {
    val richiesto = obiettivo.caricoKg ?: return true
    val usato = caricoKg ?: 0f
    return if (inverso) usato <= richiesto else usato >= richiesto
}

/**
 * Le ripetizioni da confrontare con l'obiettivo: la serie peggiore, oppure la media per la resistenza
 * (20-20-17 vale 19). Anche lì però una serie crollata sotto il minimo del range rende la sessione incompleta.
 */
private fun List<SerieFatta>.ripetizioniValide(scopo: Scopo): Int {
    val peggiore = minOf { it.ripetizioni }
    if (!scopo.sullaMedia) return peggiore
    if (peggiore < scopo.ripMin) return peggiore
    return sumOf { it.ripetizioni } / size
}

/**
 * Di quanto cambia il carico: la quota dell'incremento dell'attrezzo prevista dall'obiettivo. Sui pesi
 * piccoli l'incremento pieno sarebbe un salto troppo grande (manubri da 4 kg + 2 = +50%): oltre un
 * quarto del carico si usa metà incremento. Sulle macchine assistite il carico è aiuto, non fatica:
 * si toglie sempre l'incremento pieno.
 */
private fun passoKg(carico: Float, regole: RegoleBuddy, incremento: Float): Float {
    if (regole.caricoInverso) return incremento
    val base = incremento * regole.scopo.quotaIncremento
    return if (base > carico * QUOTA_MASSIMA_AUMENTO) base / 2 else base
}

private fun avanzamento(attuale: Obiettivo, regole: RegoleBuddy): Proposta {
    if (regole.passoRip > 0 && attuale.ripetizioni < regole.ripMax) {
        // L'ultimo passo si accorcia per arrivare al massimo: 15 → 17 → 19 → 20.
        val prossime = minOf(attuale.ripetizioni + regole.passoRip, regole.ripMax)
        return Proposta.PiuRipetizioni(attuale.copy(ripetizioni = prossime))
    }
    val carico = attuale.caricoKg
    val incremento = regole.incrementoKg
    if (carico == null || incremento == null || incremento <= 0f) return Proposta.VariantePiuDifficile
    val passo = passoKg(carico, regole, incremento)
    if (!regole.caricoInverso) return Proposta.PiuPeso(Obiettivo(regole.ripMin, carico + passo))
    // Senza più aiuto da togliere si passa alla versione libera.
    val aiuto = carico - passo
    return if (aiuto > 0f) Proposta.MenoAiuto(Obiettivo(regole.ripMin, aiuto)) else Proposta.VariantePiuDifficile
}

/**
 * La quota di scarico dell'obiettivo (circa 10%) a multipli del passo, almeno uno, tornando al minimo
 * del range. Sulle macchine assistite si aggiunge un passo di aiuto.
 */
private fun scarico(attuale: Obiettivo, regole: RegoleBuddy): Proposta? {
    val carico = attuale.caricoKg
    val incremento = regole.incrementoKg
    val ridotto = if (carico != null && incremento != null && incremento > 0f) {
        val passo = passoKg(carico, regole, incremento)
        if (regole.caricoInverso) {
            carico + passo
        } else {
            val passi = (carico * regole.scopo.quotaScarico / passo).roundToInt().coerceAtLeast(1)
            (carico - passi * passo).takeIf { it > 0f } ?: carico
        }
    } else {
        carico
    }
    val nuovo = Obiettivo(regole.ripMin, ridotto)
    return if (nuovo == attuale) null else Proposta.Scarico(nuovo)
}

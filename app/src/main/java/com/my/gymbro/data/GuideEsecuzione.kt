package com.my.gymbro.data

/**
 * Guida di esecuzione di un esercizio predefinito. Il testo finisce nella descrizione dopo la frase
 * di sintesi, sempre con le stesse sezioni e nello stesso ordine ([testo]).
 */
class Guida(
    val partenza: String,
    val passi: List<String>,
    val respirazione: String,
    val errori: List<String>,
    val sicurezza: String,
)

/** Titoli delle sezioni, nell'ordine in cui compaiono. */
val SEZIONI_GUIDA = listOf("Posizione di partenza", "Esecuzione", "Respirazione", "Errori da evitare", "Sicurezza")

/** Testo della guida: una sezione per blocco, passi numerati ed errori a elenco puntato. */
fun Guida.testo(): String = buildString {
    append(SEZIONI_GUIDA[0]).append('\n').append(partenza)
    append("\n\n").append(SEZIONI_GUIDA[1])
    passi.forEachIndexed { i, p -> append('\n').append(i + 1).append(". ").append(p) }
    append("\n\n").append(SEZIONI_GUIDA[2]).append('\n').append(respirazione)
    append("\n\n").append(SEZIONI_GUIDA[3])
    errori.forEach { append("\n• ").append(it) }
    append("\n\n").append(SEZIONI_GUIDA[4]).append('\n').append(sicurezza)
}

/** Descrizione completa: frase di sintesi (la sola che si vede negli elenchi) e guida. */
fun descrizioneCompleta(sintesi: String, guida: Guida?): String =
    if (guida == null) sintesi else "$sintesi\n\n${guida.testo()}"

/** Costruttore compatto per le tabelle delle guide. */
internal fun g(
    partenza: String,
    vararg passi: String,
    respiro: String,
    errori: List<String>,
    sicurezza: String,
) = Guida(partenza, passi.toList(), respiro, errori, sicurezza)

/** Guide di tutti gli esercizi predefiniti, per nome di catalogo. */
val guideEsecuzione: Map<String, Guida> by lazy {
    guidePetto + guideSchiena + guideSpalle + guideBraccia + guideGambe + guideGlutei +
        guidePolpacci + guideCore + guideStretching + guideCardio + guideVarianti
}

// ---- Respirazione ricorrente ----
internal const val R_SPINTA =
    "Inspira mentre scendi o porti il carico verso di te, espira mentre spingi. Non trattenere il fiato per tutta la serie."
internal const val R_TIRATA =
    "Espira mentre tiri, inspira mentre torni alla posizione di partenza in modo controllato."
internal const val R_ISOLAMENTO =
    "Espira durante la fase di sforzo (quando il muscolo si accorcia), inspira durante il ritorno lento."
internal const val R_BRACING =
    "Prima di ogni ripetizione inspira a fondo con la pancia e contrai l'addome come per ricevere un colpo; mantieni la tensione nella fase più dura ed espira solo dopo averla superata o in cima."
internal const val R_ISOMETRIA =
    "Respira in modo lento e regolare per tutta la tenuta, senza mai trattenere il fiato; l'addome resta contratto anche mentre respiri."
internal const val R_STRETCHING =
    "Respira lentamente con la pancia; a ogni espirazione lasciati andare un poco di più nell'allungamento. Mantieni 20-40 secondi per lato."
internal const val R_CARDIO =
    "Respira in modo ritmico usando naso e bocca. In un lavoro aerobico devi riuscire a dire una frase breve: se non ci riesci, riduci l'intensità."

// ---- Sicurezza ricorrente ----
internal const val S_DOLORE =
    "Fermati se senti dolore acuto alle articolazioni (diverso dal bruciore della fatica muscolare) e riduci il carico."
internal const val S_STRETCHING =
    "Allunga fino a una tensione piacevole, mai fino al dolore; niente molleggi. Non farlo a freddo prima di sforzi massimali: è pensato per fine allenamento."
internal const val S_CARDIO =
    "Fai 5 minuti di riscaldamento a ritmo blando e altrettanti di defaticamento; con problemi cardiaci o pressione alta chiedi prima il parere del medico."

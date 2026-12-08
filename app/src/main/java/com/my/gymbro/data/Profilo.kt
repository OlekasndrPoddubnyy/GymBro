package com.my.gymbro.data

import kotlin.math.roundToInt

// Profilo personale e stime che se ne ricavano, senza dipendenze da Android.

enum class Sesso(val label: String) {
    UOMO("Uomo"),
    DONNA("Donna"),
}

/**
 * Cosa si vuole ottenere con l'allenamento e l'alimentazione. [deltaKcal] si somma al fabbisogno,
 * [proteine] è il range in grammi per kg di peso.
 */
enum class ObiettivoPersonale(
    val label: String,
    val descrizione: String,
    val deltaKcal: Int,
    val proteine: ClosedFloatingPointRange<Float>,
) {
    DIMAGRIRE("Dimagrire", "Perdere grasso, tenendo i muscoli.", -400, 1.8f..2.2f),
    RICOMPOSIZIONE("Ricomposizione", "Tonico e asciutto: meno grasso e un po' di muscolo.", -250, 1.6f..2.0f),
    MASSA("Massa", "Aumentare i muscoli accettando un po' di grasso.", 300, 1.6f..2.0f),
    MANTENIMENTO("Mantenimento", "Restare in forma senza cambiare peso.", 0, 1.4f..1.8f),
}

data class Profilo(
    val nome: String? = null,
    val sesso: Sesso? = null,
    val eta: Int? = null,
    val altezzaCm: Int? = null,
    val pesoKg: Float? = null,
    val obiettivo: ObiettivoPersonale? = null,
    val allenamentiSettimana: Int = 3,
    /** Minuti di cardio a settimana scelti; null = quelli consigliati per l'obiettivo. */
    val minutiCardio: Int? = null,
) {
    /** Obiettivo settimanale di cardio in minuti. */
    val obiettivoCardio: Int get() = minutiCardio ?: minutiConsigliati(obiettivo)

    val vuoto: Boolean get() = sesso == null && eta == null && altezzaCm == null && pesoKg == null

    /** Indice di massa corporea; null se mancano peso o altezza. */
    val bmi: Float?
        get() {
            val peso = pesoKg ?: return null
            val metri = (altezzaCm ?: return null) / 100f
            return peso / (metri * metri)
        }

    /** Metabolismo basale con la formula di Mifflin-St Jeor; null se manca un dato. */
    val metabolismoBasale: Int?
        get() {
            val peso = pesoKg ?: return null
            val altezza = altezzaCm ?: return null
            val anni = eta ?: return null
            val base = 10 * peso + 6.25f * altezza - 5 * anni
            return (base + if ((sesso ?: return null) == Sesso.UOMO) 5 else -161).roundToInt()
        }

    /** Calorie per mantenere il peso, con l'attività data dagli allenamenti a settimana. */
    val fabbisogno: Int?
        get() = metabolismoBasale?.let { (it * fattoreAttivita(allenamentiSettimana)).roundToInt() }

    /** Calorie consigliate per l'obiettivo; senza obiettivo, quelle di mantenimento. */
    val calorieObiettivo: Int?
        get() = fabbisogno?.let { it + (obiettivo?.deltaKcal ?: 0) }

    /** Grammi di proteine al giorno, minimo e massimo. */
    val proteine: IntRange?
        get() {
            val peso = pesoKg ?: return null
            val range = (obiettivo ?: ObiettivoPersonale.MANTENIMENTO).proteine
            return (peso * range.start).roundToInt()..(peso * range.endInclusive).roundToInt()
        }
}

/** Fattori di attività classici: sedentario con pochi allenamenti, moderato con 3-4, attivo oltre. */
fun fattoreAttivita(allenamentiSettimana: Int): Float = when {
    allenamentiSettimana <= 0 -> 1.2f
    allenamentiSettimana <= 2 -> 1.375f
    allenamentiSettimana <= 4 -> 1.55f
    else -> 1.725f
}

/** Categoria dell'indice di massa corporea secondo l'OMS. */
fun categoriaBmi(bmi: Float): String = when {
    bmi < 18.5f -> "sottopeso"
    bmi < 25f -> "normopeso"
    bmi < 30f -> "sovrappeso"
    else -> "obesità"
}

// Forma salvata: una chiave per campo, così un campo nuovo non rompe i dati vecchi.

internal fun Profilo.comeMappa(): Map<String, String> = buildMap {
    nome?.let { put("nome", it) }
    sesso?.let { put("sesso", it.name) }
    eta?.let { put("eta", it.toString()) }
    altezzaCm?.let { put("altezza", it.toString()) }
    pesoKg?.let { put("peso", it.toString()) }
    obiettivo?.let { put("obiettivo", it.name) }
    put("allenamenti", allenamentiSettimana.toString())
    minutiCardio?.let { put("cardio", it.toString()) }
}

internal fun profiloDa(v: Map<String, String>): Profilo = Profilo(
    nome = v["nome"]?.takeIf { it.isNotBlank() },
    sesso = Sesso.entries.firstOrNull { it.name == v["sesso"] },
    eta = v["eta"]?.toIntOrNull(),
    altezzaCm = v["altezza"]?.toIntOrNull(),
    pesoKg = v["peso"]?.toFloatOrNull(),
    obiettivo = ObiettivoPersonale.entries.firstOrNull { it.name == v["obiettivo"] },
    allenamentiSettimana = v["allenamenti"]?.toIntOrNull() ?: 3,
    minutiCardio = v["cardio"]?.toIntOrNull(),
)

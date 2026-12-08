package com.my.gymbro.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Macro sezione Cardio: sessioni registrate a mano o con il GPS, calorie e obiettivo settimanale.

/**
 * Le attività cardio. [allAperto] = si può tracciare con il GPS; [conDistanza] = ha senso chiedere i km;
 * [met] = equivalente metabolico quando la velocità non basta a stimarlo.
 */
enum class AttivitaCardio(
    val label: String,
    val allAperto: Boolean,
    val conDistanza: Boolean,
    val conPendenza: Boolean,
    val met: Double,
) {
    CORSA("Corsa", allAperto = true, conDistanza = true, conPendenza = false, met = 9.8),
    CAMMINATA("Camminata", allAperto = true, conDistanza = true, conPendenza = false, met = 3.5),
    BICI("Bici", allAperto = true, conDistanza = true, conPendenza = false, met = 7.5),
    TAPIS_ROULANT("Tapis roulant", allAperto = false, conDistanza = true, conPendenza = true, met = 5.0),
    CYCLETTE("Cyclette", allAperto = false, conDistanza = true, conPendenza = false, met = 6.8),
    ELLITTICA("Ellittica", allAperto = false, conDistanza = false, conPendenza = false, met = 5.0),
    VOGATORE("Vogatore", allAperto = false, conDistanza = true, conPendenza = false, met = 7.0),
    STAIRMASTER("Stairmaster", allAperto = false, conDistanza = false, conPendenza = false, met = 9.0),
    ALTRO("Altro", allAperto = false, conDistanza = false, conPendenza = false, met = 6.0),
}

@Entity(tableName = "sessioni_cardio", indices = [Index("inizio")])
data class SessioneCardio(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val attivita: AttivitaCardio,
    val inizio: Long,
    val durataSec: Int,
    val distanzaM: Int? = null,
    /** Pendenza media del tapis roulant, in percentuale. */
    val pendenzaPct: Float? = null,
    val dislivelloM: Int? = null,
    val fcMedia: Int? = null,
    val calorie: Int? = null,
    val note: String? = null,
    /** true = registrata con il GPS: ha un tracciato in [PuntoGps]. */
    val gps: Boolean = false,
) {
    val velocitaKmh: Double?
        get() = distanzaM?.takeIf { it > 0 && durataSec > 0 }?.let { it / 1000.0 / (durataSec / 3600.0) }

    /** Secondi per km; null senza distanza. */
    val passoSecKm: Int?
        get() = distanzaM?.takeIf { it > 0 }?.let { (durataSec * 1000.0 / it).roundToInt() }
}

@Entity(
    tableName = "punti_gps",
    foreignKeys = [
        ForeignKey(entity = SessioneCardio::class, parentColumns = ["id"], childColumns = ["sessioneId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("sessioneId")],
)
data class PuntoGps(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessioneId: Long,
    val tempo: Long,
    val lat: Double,
    val lon: Double,
    val altitudine: Double? = null,
)

/**
 * Equivalente metabolico della sessione. Camminata, corsa e tapis roulant usano le equazioni ACSM
 * (velocità e pendenza); le altre attività un valore medio. Sopra gli 8 km/h il tapis roulant è corsa.
 */
fun metDi(attivita: AttivitaCardio, velocitaKmh: Double?, pendenzaPct: Float?): Double {
    val v = velocitaKmh ?: return attivita.met
    val metriMinuto = v * 1000 / 60
    val pendenza = (pendenzaPct ?: 0f) / 100.0
    val corsa = when (attivita) {
        AttivitaCardio.CORSA -> true
        AttivitaCardio.CAMMINATA -> false
        AttivitaCardio.TAPIS_ROULANT -> v > 8.0
        else -> return attivita.met
    }
    val vo2 = if (corsa) 0.2 * metriMinuto + 0.9 * metriMinuto * pendenza + 3.5
    else 0.1 * metriMinuto + 1.8 * metriMinuto * pendenza + 3.5
    return max(vo2 / 3.5, 2.0)
}

/** Calorie spese: MET × kg × ore. Null senza peso nel profilo. */
fun calorieStimate(attivita: AttivitaCardio, durataSec: Int, distanzaM: Int?, pendenzaPct: Float?, pesoKg: Float?): Int? {
    val peso = pesoKg ?: return null
    if (durataSec <= 0) return null
    val velocita = distanzaM?.takeIf { it > 0 }?.let { it / 1000.0 / (durataSec / 3600.0) }
    return (metDi(attivita, velocita, pendenzaPct) * peso * durataSec / 3600.0).roundToInt()
}

/** Distanza in metri tra due punti (formula dell'emisenoverso). */
fun distanzaM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6_371_000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * r * asin(sqrt(a))
}

/** Lunedì della settimana che contiene [giorno]. */
fun inizioSettimana(giorno: LocalDate): LocalDate = giorno.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

fun giornoDi(ms: Long, zona: ZoneId = ZoneId.systemDefault()): LocalDate = Instant.ofEpochMilli(ms).atZone(zona).toLocalDate()

/** Minuti di cardio nella settimana di [oggi]. */
fun minutiSettimana(sessioni: List<SessioneCardio>, oggi: LocalDate, zona: ZoneId = ZoneId.systemDefault()): Int {
    val lunedi = inizioSettimana(oggi)
    return sessioni
        .filter { inizioSettimana(giornoDi(it.inizio, zona)) == lunedi }
        .sumOf { it.durataSec } / 60
}

/** Minuti consigliati a settimana per l'obiettivo (linee guida OMS: 150-300 min moderati). */
fun minutiConsigliati(obiettivo: ObiettivoPersonale?): Int = when (obiettivo) {
    ObiettivoPersonale.DIMAGRIRE -> 200
    ObiettivoPersonale.MASSA -> 90
    else -> 150
}

/** "5:30" per un passo in secondi al km. */
fun formattaPasso(secKm: Int): String = "%d:%02d".format(secKm / 60, secKm % 60)

/** "1:05:12" o "32:10". */
fun formattaDurata(sec: Int): String {
    val h = sec / 3600
    val m = sec % 3600 / 60
    val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** "5,24 km" o "850 m". */
fun formattaDistanza(m: Int): String =
    if (m < 1000) "$m m" else "%.2f km".format(java.util.Locale.ITALIAN, m / 1000.0)

// ---------- Tracciato GPS ----------

/** Precisione oltre la quale (in metri) un punto si scarta: in città o sotto gli alberi capita spesso. */
const val PRECISIONE_MAX_M = 25f

/** Velocità massima credibile per l'attività, in m/s: oltre è un salto del GPS. */
fun velocitaMaxMs(attivita: AttivitaCardio): Double = when (attivita) {
    AttivitaCardio.BICI -> 25.0       // 90 km/h, in discesa
    AttivitaCardio.CAMMINATA -> 4.0   // 14 km/h
    else -> 9.0                       // 32 km/h, uno sprint
}

/**
 * Accumula i punti del GPS scartando quelli imprecisi e i salti impossibili. Il tremolio da fermo
 * non allunga la distanza: un punto conta solo se si è spostati di più della sua precisione.
 */
class TracciaGps(private val attivita: AttivitaCardio) {
    private val _punti = ArrayList<PuntoGps>()
    val punti: List<PuntoGps> get() = _punti
    var distanzaM: Double = 0.0
        private set
    /** Dislivello positivo sommato, in metri (solo se il GPS dà l'altitudine). */
    var salitaM: Double = 0.0
        private set
    /** Dopo una pausa il primo punto riparte da lì: lo spostamento in pausa non si conta. */
    private var nuovoTratto = true

    /** @return true se il punto è stato accettato. */
    fun aggiungi(tempo: Long, lat: Double, lon: Double, precisioneM: Float?, altitudine: Double? = null): Boolean {
        if (precisioneM != null && precisioneM > PRECISIONE_MAX_M) return false
        val ultimo = _punti.lastOrNull()
        if (ultimo == null || nuovoTratto) {
            _punti += PuntoGps(sessioneId = 0, tempo = tempo, lat = lat, lon = lon, altitudine = altitudine)
            nuovoTratto = false
            return true
        }
        val d = distanzaM(ultimo.lat, ultimo.lon, lat, lon)
        val secondi = (tempo - ultimo.tempo) / 1000.0
        if (secondi <= 0) return false
        if (d / secondi > velocitaMaxMs(attivita)) return false
        if (d < max(precisioneM ?: 5f, 3f)) return false
        distanzaM += d
        if (altitudine != null && ultimo.altitudine != null && altitudine > ultimo.altitudine) {
            salitaM += altitudine - ultimo.altitudine
        }
        _punti += PuntoGps(sessioneId = 0, tempo = tempo, lat = lat, lon = lon, altitudine = altitudine)
        return true
    }

    fun pausa() { nuovoTratto = true }
}

// ---------- Riepiloghi ----------

/** Minuti per ognuna delle ultime [n] settimane, dalla più vecchia a quella di [oggi]. */
fun minutiPerSettimana(sessioni: List<SessioneCardio>, oggi: LocalDate, n: Int, zona: ZoneId = ZoneId.systemDefault()): List<Pair<LocalDate, Int>> {
    val perSettimana = sessioni.groupBy { inizioSettimana(giornoDi(it.inizio, zona)) }
        .mapValues { (_, l) -> l.sumOf { it.durataSec } / 60 }
    val ultima = inizioSettimana(oggi)
    return (n - 1 downTo 0).map { i -> ultima.minusWeeks(i.toLong()).let { it to (perSettimana[it] ?: 0) } }
}

data class TotaleAttivita(val attivita: AttivitaCardio, val sessioni: Int, val durataSec: Int, val distanzaM: Int, val calorie: Int)

/** Totali per attività, dalla più praticata (per tempo). */
fun totaliPerAttivita(sessioni: List<SessioneCardio>): List<TotaleAttivita> =
    sessioni.groupBy { it.attivita }.map { (a, l) ->
        TotaleAttivita(a, l.size, l.sumOf { it.durataSec }, l.sumOf { it.distanzaM ?: 0 }, l.sumOf { it.calorie ?: 0 })
    }.sortedByDescending { it.durataSec }

package com.my.gymbro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.my.gymbro.data.AttivitaCardio
import com.my.gymbro.data.SessioneCardio
import com.my.gymbro.data.calorieStimate
import com.my.gymbro.data.giornoDi
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Registra a mano una sessione (o ne modifica una). Le calorie, se non scritte, si stimano dal peso.
 * [onSalva] riceve la sessione e se le calorie sono state scritte a mano.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DialogoSessioneCardio(
    iniziale: SessioneCardio?,
    pesoKg: Float?,
    onSalva: (SessioneCardio, Boolean) -> Unit,
    onAnnulla: () -> Unit,
) {
    val zona = ZoneId.systemDefault()
    var attivita by remember { mutableStateOf(iniziale?.attivita ?: AttivitaCardio.TAPIS_ROULANT) }
    var giorno by remember { mutableStateOf(iniziale?.let { giornoDi(it.inizio) } ?: LocalDate.now()) }
    var minuti by remember { mutableStateOf(iniziale?.let { (it.durataSec / 60.0).roundToInt().toString() }.orEmpty()) }
    var km by remember { mutableStateOf(iniziale?.distanzaM?.let { decimale(it / 1000.0, 2) }.orEmpty()) }
    var pendenza by remember { mutableStateOf(iniziale?.pendenzaPct?.let { formattaKgRuota(it) }.orEmpty()) }
    var fc by remember { mutableStateOf(iniziale?.fcMedia?.toString().orEmpty()) }
    var calorie by remember { mutableStateOf(iniziale?.calorie?.toString().orEmpty()) }
    var calorieToccate by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf(iniziale?.note.orEmpty()) }
    var scegliData by remember { mutableStateOf(false) }

    val minutiValidi = minuti.toIntOrNull()?.takeIf { it in 1..600 }
    val kmValidi = km.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= 300 }
    val pendenzaValida = pendenza.replace(',', '.').toFloatOrNull()?.takeIf { it in 0f..40f }
    val fcValida = fc.toIntOrNull()?.takeIf { it in 40..230 }
    val calorieValide = calorie.toIntOrNull()?.takeIf { it in 1..5000 }
    val errori = minutiValidi == null ||
        (km.isNotBlank() && kmValidi == null) ||
        (pendenza.isNotBlank() && pendenzaValida == null) ||
        (fc.isNotBlank() && fcValida == null) ||
        (calorie.isNotBlank() && calorieValide == null)

    val distanzaM = if (attivita.conDistanza) kmValidi?.let { (it * 1000).roundToInt() } else null
    val pendenzaPct = if (attivita.conPendenza) pendenzaValida else null
    val stima = minutiValidi?.let { calorieStimate(attivita, it * 60, distanzaM, pendenzaPct, pesoKg) }
    // Calorie scritte a mano solo se toccate: altrimenti si ricalcolano (durata o distanza possono
    // essere cambiate). Senza peso non c'è stima, e quelle che c'erano restano.
    val aMano = calorieValide != null && (calorieToccate || pesoKg == null)

    AlertDialog(
        onDismissRequest = onAnnulla,
        title = { Text(if (iniziale == null) "Nuova sessione" else "Modifica sessione") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AttivitaCardio.entries.forEach { a -> ChipForge(a == attivita, { attivita = a }, a.label) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val oggi = LocalDate.now()
                    ChipForge(giorno == oggi, { giorno = oggi }, "Oggi")
                    ChipForge(giorno == oggi.minusDays(1), { giorno = oggi.minusDays(1) }, "Ieri")
                    val altro = giorno != oggi && giorno != oggi.minusDays(1)
                    ChipForge(altro, { scegliData = true }, if (altro) FORMATO_DATA.format(giorno) else "Altro…")
                }
                CampoCardio("Durata (minuti)", minuti, { minuti = it.filter(Char::isDigit).take(3) }, KeyboardType.Number,
                    errore = minuti.isNotBlank() && minutiValidi == null)
                if (attivita.conDistanza) {
                    CampoCardio("Distanza (km, facoltativa)", km, { km = soloDecimali(it, 6) }, KeyboardType.Decimal,
                        errore = km.isNotBlank() && kmValidi == null)
                }
                if (attivita.conPendenza) {
                    CampoCardio("Pendenza media (%)", pendenza, { pendenza = soloDecimali(it, 4) }, KeyboardType.Decimal,
                        errore = pendenza.isNotBlank() && pendenzaValida == null)
                }
                CampoCardio("Frequenza cardiaca media (facoltativa)", fc, { fc = it.filter(Char::isDigit).take(3) }, KeyboardType.Number,
                    errore = fc.isNotBlank() && fcValida == null)
                CampoCardio(
                    "Calorie" + (stima?.let { " (stima $it)" } ?: " (facoltative)"),
                    calorie,
                    { calorie = it.filter(Char::isDigit).take(4); calorieToccate = true },
                    KeyboardType.Number,
                    errore = calorie.isNotBlank() && calorieValide == null,
                )
                if (pesoKg == null) TestoSecondario("Inserisci il peso nel Profilo per stimare le calorie.")
                CampoCardio("Note", note, { note = it.take(300) }, KeyboardType.Text, singolaRiga = false)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !errori,
                onClick = {
                    val durataSec = (minutiValidi ?: return@TextButton) * 60
                    val inizio = if (iniziale != null && giornoDi(iniziale.inizio) == giorno) iniziale.inizio
                    else if (giorno == LocalDate.now()) System.currentTimeMillis() - durataSec * 1000L
                    else LocalDateTime.of(giorno, LocalDateTime.now().toLocalTime()).atZone(zona).toInstant().toEpochMilli()
                    // Una sessione GPS modificata tiene la durata precisa al secondo se i minuti non cambiano.
                    val durata = if (iniziale != null && (iniziale.durataSec / 60.0).roundToInt() == minutiValidi) iniziale.durataSec else durataSec
                    val distanza = if (iniziale?.gps == true && distanzaM != null &&
                        iniziale.distanzaM?.let { decimale(it / 1000.0, 2) } == km) iniziale.distanzaM else distanzaM
                    val s = (iniziale ?: SessioneCardio(attivita = attivita, inizio = inizio, durataSec = durata)).copy(
                        attivita = attivita,
                        inizio = inizio,
                        durataSec = durata,
                        distanzaM = distanza,
                        pendenzaPct = pendenzaPct,
                        fcMedia = fcValida,
                        calorie = if (aMano) calorieValide else null,
                        note = note.trim().takeIf { it.isNotEmpty() },
                    )
                    onSalva(s, aMano)
                },
            ) { Text("Salva") }
        },
        dismissButton = { TextButton(onClick = onAnnulla) { Text("Annulla") } },
    )

    if (scegliData) {
        val stato = rememberDatePickerState(
            initialSelectedDateMillis = giorno.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : androidx.compose.material3.SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) =
                    Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate() <= LocalDate.now()
            },
        )
        DatePickerDialog(
            onDismissRequest = { scegliData = false },
            confirmButton = {
                TextButton(onClick = {
                    stato.selectedDateMillis?.let { giorno = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    scegliData = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { scegliData = false }) { Text("Annulla") } },
        ) { DatePicker(stato) }
    }
}

private val FORMATO_DATA: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ITALIAN)

private fun decimale(v: Double, cifre: Int): String =
    String.format(Locale.ITALIAN, "%.${cifre}f", v).trimEnd('0').trimEnd(',')

private fun soloDecimali(testo: String, max: Int) = testo.filter { it.isDigit() || it == ',' || it == '.' }.take(max)

@Composable
private fun CampoCardio(
    etichetta: String,
    valore: String,
    onCambia: (String) -> Unit,
    tastiera: KeyboardType,
    errore: Boolean = false,
    singolaRiga: Boolean = true,
) {
    OutlinedTextField(
        value = valore,
        onValueChange = onCambia,
        label = { Text(etichetta) },
        singleLine = singolaRiga,
        isError = errore,
        keyboardOptions = KeyboardOptions(keyboardType = tastiera),
        shape = FormaCampo,
        colors = coloriCampo(),
        modifier = Modifier.fillMaxWidth(),
    )
}

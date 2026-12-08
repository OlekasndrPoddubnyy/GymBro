package com.my.gymbro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.my.gymbro.GymBroApplication
import com.my.gymbro.data.Figura
import com.my.gymbro.data.GymBroRepository
import com.my.gymbro.data.Impostazioni
import com.my.gymbro.data.MemoriaBuddy
import com.my.gymbro.data.ObiettivoPersonale
import com.my.gymbro.data.Profilo
import com.my.gymbro.data.Scheda
import com.my.gymbro.data.Scopo
import com.my.gymbro.data.Sesso
import com.my.gymbro.data.categoriaBmi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.util.Locale

data class VistaProfilo(
    val pronta: Boolean = false,
    val profilo: Profilo = Profilo(),
    val scopoPredefinito: Scopo = Scopo.IPERTROFIA,
    /** Ogni scheda con il suo indicatore Gym Buddy (null = nessuno). */
    val schede: List<Pair<Scheda, Scopo?>> = emptyList(),
)

class ProfiloViewModel(
    repo: GymBroRepository,
    private val memoria: MemoriaBuddy,
    private val impostazioni: Impostazioni,
) : ViewModel() {

    val vista: StateFlow<VistaProfilo> = combine(memoria.dati, repo.schede) { dati, schede ->
        VistaProfilo(
            pronta = true,
            profilo = dati.profilo,
            scopoPredefinito = dati.impostazioni.scopo,
            schede = schede.map { it to dati.scopiScheda[it.id] },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VistaProfilo())

    fun salva(p: Profilo) {
        val prima = memoria.dati.value.profilo
        memoria.profilo(p)
        // La mappa dei muscoli segue il sesso appena scelto; si può sempre cambiare dalla mappa.
        if (p.sesso != prima.sesso) {
            when (p.sesso) {
                Sesso.UOMO -> impostazioni.impostaFigura(Figura.UOMO)
                Sesso.DONNA -> impostazioni.impostaFigura(Figura.DONNA)
                null -> Unit
            }
        }
    }

    fun obiettivo(o: ObiettivoPersonale) = memoria.profilo(memoria.dati.value.profilo.copy(obiettivo = o))

    fun minutiCardio(m: Int?) = memoria.profilo(memoria.dati.value.profilo.copy(minutiCardio = m))

    fun scopoPredefinito(s: Scopo) = memoria.impostazioni(memoria.dati.value.impostazioni.copy(scopo = s))

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as GymBroApplication
                ProfiloViewModel(app.repository, app.memoriaBuddy, app.impostazioni)
            }
        }
    }
}

/** Profilo personale: dati del corpo, stime che se ne ricavano e obiettivi. */
@Composable
fun ProfiloScreen(modifier: Modifier = Modifier) {
    val vm: ProfiloViewModel = viewModel(factory = ProfiloViewModel.Factory)
    val vista by vm.vista.collectAsStateWithLifecycle()
    var modifica by remember { mutableStateOf(false) }
    if (!vista.pronta) return
    val p = vista.profilo

    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RiquadroProfilo {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(56.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            p.nome?.firstOrNull()?.uppercase() ?: "?",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(p.nome ?: "Il tuo profilo", style = MaterialTheme.typography.titleLarge)
                    Text(
                        descriviDati(p) ?: "Aggiungi sesso, età, altezza e peso",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            BottoneSecondario("Modifica dati", { modifica = true }, Modifier.fillMaxWidth(), icona = Icons.Filled.Edit)
        }

        RiquadroProfilo(titolo = "Il tuo corpo") {
            val bmi = p.bmi
            val fabbisogno = p.fabbisogno
            if (bmi == null && fabbisogno == null) {
                TestoSecondario("Inserisci i tuoi dati per vedere indice di massa corporea e fabbisogno calorico.")
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    bmi?.let { TesseraStat("BMI", formatta1(it), Modifier.weight(1f)) }
                    p.metabolismoBasale?.let { TesseraStat("Basale", "$it kcal", Modifier.weight(1f)) }
                }
                bmi?.let { TestoSecondario("Indice di massa corporea: ${categoriaBmi(it)}. Non distingue muscoli e grasso: è solo un riferimento.") }
                fabbisogno?.let {
                    TestoSecondario("Mantenimento con ${p.allenamentiSettimana} allenamenti a settimana: circa $it kcal al giorno.")
                }
                if (p.metabolismoBasale == null) TestoSecondario("Per il fabbisogno servono anche sesso ed età.")
            }
        }

        RiquadroProfilo(titolo = "Obiettivo personale") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ObiettivoPersonale.entries.forEach { o ->
                    ChipForge(o == p.obiettivo, { vm.obiettivo(o) }, o.label)
                }
            }
            val o = p.obiettivo
            if (o == null) {
                TestoSecondario("Scegli cosa vuoi ottenere: calorie e proteine si adattano.")
            } else {
                TestoSecondario(o.descrizione)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    p.calorieObiettivo?.let { TesseraStat("Calorie", "$it", Modifier.weight(1f)) }
                    p.proteine?.let { TesseraStat("Proteine (g)", "${it.first}-${it.last}", Modifier.weight(1f)) }
                }
                if (p.calorieObiettivo == null) TestoSecondario("Completa i tuoi dati per calorie e proteine consigliate.")
            }
        }

        RiquadroProfilo(titolo = "Cardio a settimana") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ChipForge(p.minutiCardio == null, { vm.minutiCardio(null) }, "Consigliato")
                OPZIONI_MINUTI_CARDIO.forEach { m -> ChipForge(p.minutiCardio == m, { vm.minutiCardio(m) }, "$m min") }
            }
            TestoSecondario(
                if (p.minutiCardio == null) "${p.obiettivoCardio} minuti" + (p.obiettivo?.let { " per l'obiettivo ${it.label.lowercase()}" } ?: "") + ". Le linee guida OMS indicano 150-300 minuti di attività moderata a settimana."
                else "Obiettivo: ${p.obiettivoCardio} minuti a settimana. Lo segui dalla sezione Cardio."
            )
        }

        RiquadroProfilo(titolo = "Obiettivi di allenamento") {
            TestoSecondario("Per i nuovi esercizi seguiti da Gym Buddy")
            SelettoreScopo(vista.scopoPredefinito, vm::scopoPredefinito)
            if (vista.schede.isNotEmpty()) {
                Sopratitolo("Le tue schede", Modifier.padding(top = 8.dp))
                vista.schede.forEach { (scheda, scopo) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(scheda.nome, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        if (scopo != null) EtichettaScopo(scopo)
                        else Text("nessuno", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                TestoSecondario("L'obiettivo di una scheda si cambia dalla sua card Gym Buddy.")
            }
        }

        TestoSecondario("Stime indicative (formula di Mifflin-St Jeor), non sostituiscono il parere di un medico o di un nutrizionista.")
    }

    if (modifica) {
        DialogoProfilo(p, onSalva = { vm.salva(it); modifica = false }, onAnnulla = { modifica = false })
    }
}

internal val OPZIONI_MINUTI_CARDIO = listOf(60, 90, 120, 150, 200, 300)

private fun descriviDati(p: Profilo): String? = listOfNotNull(
    p.sesso?.label,
    p.eta?.let { "$it anni" },
    p.altezzaCm?.let { "$it cm" },
    p.pesoKg?.let { "${formattaKgRuota(it)} kg" },
).takeIf { it.isNotEmpty() }?.joinToString(" · ")

private fun formatta1(v: Float) = String.format(Locale.ITALIAN, "%.1f", v)

@Composable
internal fun RiquadroProfilo(titolo: String? = null, contenuto: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = bordoCard(),
        modifier = Modifier.fillMaxWidth().magnesite(RoundedCornerShape(24.dp)),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (titolo != null) Sopratitolo(titolo)
            contenuto()
        }
    }
}

@Composable
internal fun TestoSecondario(testo: String) {
    Text(testo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun DialogoProfilo(iniziale: Profilo, onSalva: (Profilo) -> Unit, onAnnulla: () -> Unit) {
    var nome by remember { mutableStateOf(iniziale.nome.orEmpty()) }
    var sesso by remember { mutableStateOf(iniziale.sesso) }
    var eta by remember { mutableStateOf(iniziale.eta?.toString().orEmpty()) }
    var altezza by remember { mutableStateOf(iniziale.altezzaCm?.toString().orEmpty()) }
    var peso by remember { mutableStateOf(iniziale.pesoKg?.let(::formattaKgRuota).orEmpty()) }
    var allenamenti by remember { mutableStateOf(iniziale.allenamentiSettimana) }

    val etaValida = eta.toIntOrNull()?.takeIf { it in 12..100 }
    val altezzaValida = altezza.toIntOrNull()?.takeIf { it in 100..250 }
    val pesoValido = peso.replace(',', '.').toFloatOrNull()?.takeIf { it in 25f..300f }
    val errori = (eta.isNotBlank() && etaValida == null) ||
        (altezza.isNotBlank() && altezzaValida == null) ||
        (peso.isNotBlank() && pesoValido == null)

    AlertDialog(
        onDismissRequest = onAnnulla,
        title = { Text("I tuoi dati") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CampoProfilo("Nome (facoltativo)", nome, { nome = it }, KeyboardType.Text)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Sesso.entries.forEach { s -> ChipForge(s == sesso, { sesso = s.takeUnless { it == sesso } }, s.label) }
                }
                CampoProfilo("Età (anni)", eta, { eta = it.filter(Char::isDigit).take(3) }, KeyboardType.Number,
                    errore = eta.isNotBlank() && etaValida == null)
                CampoProfilo("Altezza (cm)", altezza, { altezza = it.filter(Char::isDigit).take(3) }, KeyboardType.Number,
                    errore = altezza.isNotBlank() && altezzaValida == null)
                CampoProfilo("Peso (kg)", peso, { peso = it.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(5) },
                    KeyboardType.Decimal, errore = peso.isNotBlank() && pesoValido == null)
                RigaNumero("Allenamenti a settimana", allenamenti, 1..7) { allenamenti = it }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !errori,
                onClick = {
                    onSalva(
                        iniziale.copy(
                            nome = nome.trim().takeIf { it.isNotEmpty() },
                            sesso = sesso,
                            eta = etaValida,
                            altezzaCm = altezzaValida,
                            pesoKg = pesoValido,
                            allenamentiSettimana = allenamenti,
                        )
                    )
                },
            ) { Text("Salva") }
        },
        dismissButton = { TextButton(onClick = onAnnulla) { Text("Annulla") } },
    )
}

@Composable
private fun CampoProfilo(
    etichetta: String,
    valore: String,
    onCambia: (String) -> Unit,
    tastiera: KeyboardType,
    errore: Boolean = false,
) {
    OutlinedTextField(
        value = valore,
        onValueChange = onCambia,
        label = { Text(etichetta) },
        singleLine = true,
        isError = errore,
        keyboardOptions = KeyboardOptions(keyboardType = tastiera),
        shape = FormaCampo,
        colors = coloriCampo(),
        modifier = Modifier.fillMaxWidth(),
    )
}

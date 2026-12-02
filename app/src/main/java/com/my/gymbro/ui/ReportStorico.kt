package com.my.gymbro.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

// Report: storico degli allenamenti, dettaglio di una sessione e correzione delle serie.

@Composable
internal fun StoricoRow(v: VoceStorico, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        modifier.fillMaxWidth().magnesite(MaterialTheme.shapes.medium),
        colors = coloriCard(),
        border = bordoCard(),
        elevation = elevazioneCard()
    ) {
        Row(
            Modifier.clickable(onClick = onClick).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(v.nome, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Text(
                        dataStorico(v.dataMs),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(2.dp))
                val durata = if (v.durataMs > 0) "${durataBreve(v.durataMs)} · " else ""
                val volume = if (v.volume > 0) " · ${compatto(v.volume)} kg" else ""
                Text(
                    "$durata${v.numSerie} serie · ${v.dettaglio.size} ${if (v.dettaglio.size == 1) "esercizio" else "esercizi"}$volume",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Apri dettaglio",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DettaglioSessioneSheet(
    v: VoceStorico,
    modificabile: Boolean,
    onCorreggi: (SerieStorico, CorrezioneSerie) -> Unit,
    onEliminaSerie: (SerieStorico) -> Unit,
    onEliminaSessione: () -> Unit,
    onDismiss: () -> Unit,
) {
    var daCorreggere by remember { mutableStateOf<Pair<String, SerieStorico>?>(null) }
    var confermaElimina by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TitoloSezione(v.nome)
            Text(
                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(v.dataMs)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val durata = if (v.durataMs > 0) formattaDurata(v.durataMs) else "—"
            val volume = if (v.volume > 0) " · volume ${compatto(v.volume)} kg" else ""
            Text(
                "Durata $durata · ${v.numSerie} serie$volume",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider(Modifier.padding(vertical = 6.dp))

            if (v.dettaglio.isEmpty()) {
                Text("Nessuna serie registrata.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (modificabile) {
                Text(
                    "Tocca una serie per correggerla o eliminarla.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    "Allenamento in corso: potrai correggerlo quando sarà finito.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            v.dettaglio.forEach { es ->
                Text(es.nome, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
                es.serie.forEach { s ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable(enabled = modificabile) { daCorreggere = es.nome to s }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("• ${s.testo}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        if (modificabile) {
                            Icon(
                                Icons.Filled.Edit,
                                contentDescription = "Correggi",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            if (modificabile) {
                TextButton(
                    onClick = { confermaElimina = true },
                    modifier = Modifier.padding(top = 12.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Elimina allenamento")
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    daCorreggere?.let { (nome, serie) ->
        DialogoCorreggiSerie(
            nomeEsercizio = nome,
            serie = serie,
            onSalva = { correzione ->
                onCorreggi(serie, correzione)
                daCorreggere = null
            },
            onElimina = {
                onEliminaSerie(serie)
                daCorreggere = null
            },
            onAnnulla = { daCorreggere = null },
        )
    }

    if (confermaElimina) {
        AlertDialog(
            onDismissRequest = { confermaElimina = false },
            title = { Text("Eliminare l'allenamento?") },
            text = {
                Text(
                    "\"${v.nome}\" del ${dataStorico(v.dataMs)} sparirà dallo storico con le sue ${v.numSerie} serie. " +
                        "Record, massimali e grafici verranno ricalcolati senza. Non si può annullare."
                )
            },
            confirmButton = {
                TextButton(onClick = { confermaElimina = false; onEliminaSessione() }) { Text("Elimina") }
            },
            dismissButton = { TextButton(onClick = { confermaElimina = false }) { Text("Annulla") } },
        )
    }
}

/** Correzione di una serie registrata: ripetizioni e peso, o la durata per le serie a tempo. */
@Composable
internal fun DialogoCorreggiSerie(
    nomeEsercizio: String,
    serie: SerieStorico,
    onSalva: (CorrezioneSerie) -> Unit,
    onElimina: () -> Unit,
    onAnnulla: () -> Unit,
) {
    val aTempo = serie.durataSec != null
    var rip by rememberSaveable { mutableStateOf(serie.ripetizioni?.toString().orEmpty()) }
    var kg by rememberSaveable { mutableStateOf(serie.pesoKg?.toBigDecimal()?.stripTrailingZeros()?.toPlainString().orEmpty()) }
    var sec by rememberSaveable { mutableStateOf(serie.durataSec?.toString().orEmpty()) }
    var confermaElimina by remember { mutableStateOf(false) }
    val correzione = correzioneDa(aTempo, rip, kg, sec)

    if (confermaElimina) {
        AlertDialog(
            onDismissRequest = { confermaElimina = false },
            title = { Text("Eliminare la serie?") },
            text = { Text("\"${serie.testo}\" di $nomeEsercizio sparirà dallo storico. Non si può annullare.") },
            confirmButton = { TextButton(onClick = onElimina) { Text("Elimina") } },
            dismissButton = { TextButton(onClick = { confermaElimina = false }) { Text("Annulla") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onAnnulla,
        title = { Text("Correggi serie") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(nomeEsercizio, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (aTempo) {
                    OutlinedTextField(
                        value = sec,
                        onValueChange = { t -> sec = t.filter(Char::isDigit).take(5) },
                        label = { Text("Durata (secondi)") },
                        singleLine = true,
                        isError = correzione == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                } else {
                    OutlinedTextField(
                        value = rip,
                        onValueChange = { t -> rip = t.filter(Char::isDigit).take(3) },
                        label = { Text("Ripetizioni") },
                        singleLine = true,
                        isError = rip.toIntOrNull() == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        value = kg,
                        onValueChange = { t -> kg = t.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(7) },
                        label = { Text("Peso (kg)") },
                        placeholder = { Text("Corpo libero: lascia vuoto") },
                        singleLine = true,
                        isError = rip.toIntOrNull() != null && correzione == null,
                        supportingText = { Text("Massimo ${KG_MASSIMI_CORREZIONE} kg") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
                TextButton(
                    onClick = { confermaElimina = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Elimina serie") }
            }
        },
        confirmButton = {
            TextButton(onClick = { correzione?.let(onSalva) }, enabled = correzione != null) { Text("Salva") }
        },
        dismissButton = { TextButton(onClick = onAnnulla) { Text("Annulla") } },
    )
}

private const val KG_MASSIMI_CORREZIONE = 1000

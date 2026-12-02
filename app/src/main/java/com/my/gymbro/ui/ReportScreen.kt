package com.my.gymbro.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun ReportScreen() {
    val vm: ReportViewModel = viewModel(factory = ReportViewModel.Factory)
    val stato by vm.stato.collectAsStateWithLifecycle()
    // Per id, non la voce: dopo una correzione il dettaglio mostra i valori nuovi.
    var sessioneAperta by rememberSaveable { mutableStateOf<Long?>(null) }
    var storicoCompleto by rememberSaveable { mutableStateOf(false) }

    when {
        !stato.pronto -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        stato.sessioniTotali == 0 -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                "Completa un allenamento\nper vedere le statistiche.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(32.dp)
            )
        }

        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { FiltroPeriodo(stato.periodo, vm::setPeriodo) }
            item { RiepilogoReport(stato) }
            item { SezioneCostanza(stato) }
            item { SezioneVolume(stato) }
            item { SezioneAndamento(stato, vm) }

            if (stato.distribuzioneMuscolare.isNotEmpty()) {
                item { SezioneMuscoli(stato) }
            }

            item { TitoloSezione("Record personali", Modifier.padding(top = 8.dp)) }
            if (stato.pr.isEmpty()) {
                item { Text("Nessun record nel periodo.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            // Chiavi con prefisso: id di esercizi e di sessioni si sovrappongono nella stessa lista.
            items(stato.pr, key = { "pr_${it.id}" }) { PrRow(it, Modifier.animateItem()) }

            item { TitoloSezione("Storico", Modifier.padding(top = 8.dp)) }
            if (stato.storico.isEmpty()) {
                item { Text("Nessuna sessione nel periodo.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            val storicoVisibile = if (storicoCompleto) stato.storico else stato.storico.take(STORICO_INIZIALE)
            items(storicoVisibile, key = { "sessione_${it.id}" }) { v ->
                StoricoRow(v, onClick = { sessioneAperta = v.id }, modifier = Modifier.animateItem())
            }
            if (stato.storico.size > STORICO_INIZIALE) {
                item(key = "storico_altro") {
                    TextButton(
                        onClick = { storicoCompleto = !storicoCompleto },
                        modifier = Modifier.fillMaxWidth().animateItem()
                    ) {
                        Text(if (storicoCompleto) "Mostra meno" else "Mostra tutte (${stato.storico.size})")
                    }
                }
            }
        }
    }

    // Sparita dallo storico (eliminata, o ultima serie tolta): il dettaglio si chiude.
    val voceAperta = sessioneAperta?.let { id -> stato.storico.firstOrNull { it.id == id } }
    if (voceAperta != null) {
        DettaglioSessioneSheet(
            v = voceAperta,
            modificabile = vm.modificabile(voceAperta.id),
            onCorreggi = { serie, correzione -> vm.correggiSerie(voceAperta.id, serie, correzione) },
            onEliminaSerie = { serie -> vm.eliminaSerie(voceAperta.id, serie) },
            onEliminaSessione = {
                vm.eliminaSessione(voceAperta.id)
                sessioneAperta = null
            },
            onDismiss = { sessioneAperta = null },
        )
    } else if (sessioneAperta != null && stato.pronto) {
        LaunchedEffect(Unit) { sessioneAperta = null }
    }

    vm.avviso?.let { a ->
        AlertDialog(
            onDismissRequest = vm::chiudiAvviso,
            title = { Text(a.titolo) },
            text = { Text(a.testo) },
            confirmButton = { TextButton(onClick = vm::chiudiAvviso) { Text("OK") } },
        )
    }
}

private const val STORICO_INIZIALE = 5

// ---------- filtro periodo ----------

@Composable
internal fun FiltroPeriodo(corrente: PeriodoReport, onSelezione: (PeriodoReport) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(PeriodoReport.entries) { p ->
            ChipForge(selezionato = corrente == p, onClick = { onSelezione(p) }, testo = p.label)
        }
    }
}

@Composable
internal fun SezioneCard(titolo: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        Modifier.fillMaxWidth().magnesite(MaterialTheme.shapes.medium),
        colors = coloriCard(),
        border = bordoCard(),
        elevation = elevazioneCard()
    ) {
        Column(Modifier.padding(18.dp)) {
            TitoloSezione(titolo)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

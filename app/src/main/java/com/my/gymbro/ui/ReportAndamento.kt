package com.my.gymbro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.dp

// Report: volume settimanale/mensile, andamento del carico e muscoli allenati.

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SezioneVolume(stato: ReportState) {
    var mensile by rememberSaveable { mutableStateOf(false) }
    SezioneCard("Volume (kg)") {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !mensile,
                onClick = { mensile = false },
                shape = SegmentedButtonDefaults.itemShape(0, 2)
            ) { Text("Settimanale") }
            SegmentedButton(
                selected = mensile,
                onClick = { mensile = true },
                shape = SegmentedButtonDefaults.itemShape(1, 2)
            ) { Text("Mensile") }
        }
        val barre = if (mensile) stato.volumeMensile else stato.volumeSettimanale
        // Selezionata di default l'ultima barra (settimana o mese in corso)
        var selezionata by rememberSaveable(mensile) {
            mutableIntStateOf(barre.indexOfLast { it.valore > 0 }.takeIf { it >= 0 } ?: barre.lastIndex)
        }
        Spacer(Modifier.height(14.dp))
        barre.getOrNull(selezionata)?.let { b ->
            val inCorso = selezionata == barre.lastIndex
            val nome = when {
                mensile && inCorso -> "Questo mese"
                mensile -> "Mese ${b.etichetta}"
                inCorso -> "Questa settimana"
                else -> "Settimana del ${b.etichetta}"
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Text(nome, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    if (b.valore > 0) "${compatto(b.valore)} kg" else "nessun volume",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (b.valore > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        BarChart(barre, selezionata, onSeleziona = { selezionata = it })
        Spacer(Modifier.height(6.dp))
        Text(
            "Tocca una barra per vederne il valore.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// ---------- andamento carico ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SezioneAndamento(stato: ReportState, vm: ReportViewModel) {
    SezioneCard("Andamento") {
        if (stato.eserciziDisponibili.isEmpty()) {
            Text("Nessun dato nel periodo.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@SezioneCard
        }
        val selNome = stato.eserciziDisponibili.firstOrNull { it.id == stato.esercizioAndamento }?.nome
            ?: stato.eserciziDisponibili.first().nome
        var expanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
            OutlinedTextField(
                value = selNome,
                onValueChange = {},
                readOnly = true,
                label = { Text("Esercizio") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable).fillMaxWidth()
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                stato.eserciziDisponibili.forEach { e ->
                    DropdownMenuItem(text = { Text(e.nome) }, onClick = { vm.selezionaEsercizio(e.id); expanded = false })
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            MetricaTrend.entries.forEachIndexed { i, m ->
                SegmentedButton(
                    selected = stato.metrica == m,
                    onClick = { vm.setMetrica(m) },
                    shape = SegmentedButtonDefaults.itemShape(i, MetricaTrend.entries.size)
                ) { Text(m.label) }
            }
        }
        Spacer(Modifier.height(12.dp))
        val fmt: (Float) -> String = when (stato.metrica) {
            MetricaTrend.PESO -> { v -> "${formattaPesoReport(v)} kg" }
            MetricaTrend.VOLUME -> { v -> "${compatto(v.toDouble())} kg" }
        }
        LineChart(stato.andamento, fmt)
    }
}

// ---------- muscoli ----------

@Composable
internal fun SezioneMuscoli(stato: ReportState) {
    val cs = MaterialTheme.colorScheme
    SezioneCard("Muscoli allenati") {
        stato.muscoliPeriodo?.let { muscoli ->
            Text(
                "In pieno i muscoli che hai allenato di più nel periodo, più chiari gli altri (in base alle serie).",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            MappaMuscoli(muscoli, Modifier.fillMaxWidth())
            Spacer(Modifier.height(18.dp))
        }
        Sopratitolo("Serie per gruppo")
        Spacer(Modifier.height(8.dp))
        BarreOrizzontali(stato.distribuzioneMuscolare)
    }
}

package com.my.gymbro.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// Report: righe dei record personali.

@Composable
internal fun EtichettaNuovo() {
    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.primaryContainer) {
        Text(
            "NUOVO",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
internal fun PrRow(r: RecordEsercizio, modifier: Modifier = Modifier) {
    Card(
        modifier.fillMaxWidth().magnesite(MaterialTheme.shapes.medium),
        colors = coloriCard(),
        border = bordoCard(),
        elevation = elevazioneCard()
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(r.nome, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyLarge)
                    if (r.nuovo) EtichettaNuovo()
                }
                val stima = r.e1rm?.let { "1RM stimato ~${formattaPesoReport(it)} kg · " } ?: ""
                Text(
                    "${stima}fatto il ${dataBreve(r.dataMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                r.pesoMax?.let { Text("${formattaPesoReport(it)} kg", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary) }
                r.ripMax?.let {
                    Text("$it rip max", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

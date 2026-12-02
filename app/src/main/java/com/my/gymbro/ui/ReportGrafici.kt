package com.my.gymbro.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// Report: grafici disegnati a mano (barre, linee, barre orizzontali), senza librerie.

@Composable
internal fun BarChart(barre: List<BarraValore>, selezionata: Int, onSeleziona: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val max = barre.maxOfOrNull { it.valore } ?: 0.0
    Row(
        Modifier.fillMaxWidth().height(150.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        barre.forEachIndexed { i, b ->
            val frac = if (max > 0) (b.valore / max).toFloat() else 0f
            val sel = i == selezionata
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(8.dp))
                    // TalkBack: valore intero (non "12k") e quale barra è selezionata.
                    .clearAndSetSemantics {
                        contentDescription = "${b.etichetta}: ${b.valore.roundToInt()} kg"
                        selected = sel
                        role = Role.Tab
                        onClick { onSeleziona(i); true }
                    }
                    .clickable { onSeleziona(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                // Valore solo sulle barre piene: tanti "0" erano solo rumore
                if (b.valore > 0) {
                    Text(
                        compatto(b.valore),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (sel) cs.onSurface else cs.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(if (b.valore > 0) (6f + frac * 104f).dp else 4.dp)
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                        .background(
                            when {
                                b.valore <= 0 -> cs.surfaceVariant
                                sel -> cs.primaryContainer
                                else -> cs.primaryContainer.copy(alpha = 0.4f)
                            }
                        )
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    b.etichetta,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (sel) cs.onSurface else cs.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
internal fun LineChart(punti: List<PuntoAndamento>, fmt: (Float) -> String) {
    if (punti.size < 2) {
        Text(
            "Servono almeno 2 sessioni con questo esercizio per il grafico.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }
    val valori = punti.map { it.valore }
    val maxV = valori.max()
    val minV = valori.min()
    val range = (maxV - minV).coerceAtLeast(1f)
    val colore = MaterialTheme.colorScheme.primary
    val riempimento = MaterialTheme.colorScheme.primaryContainer
    val griglia = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
    val internoPunto = MaterialTheme.colorScheme.surfaceContainerHighest

    Column {
        Text(
            "max ${fmt(maxV)} · min ${fmt(minV)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Canvas(Modifier.fillMaxWidth().height(150.dp).padding(vertical = 8.dp)) {
            val w = size.width
            val h = size.height
            for (i in 0..3) {
                val y = h * i / 3f
                drawLine(griglia, Offset(0f, y), Offset(w, y), strokeWidth = 2f)
            }
            val dx = w / (punti.size - 1)
            val offs = valori.mapIndexed { i, v -> Offset(i * dx, h - ((v - minV) / range) * h) }

            val area = Path().apply {
                moveTo(offs.first().x, h)
                offs.forEach { lineTo(it.x, it.y) }
                lineTo(offs.last().x, h)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(riempimento.copy(alpha = 0.35f), riempimento.copy(alpha = 0.02f))))

            for (i in 0 until offs.size - 1) {
                drawLine(colore, offs[i], offs[i + 1], strokeWidth = 5f)
            }
            offs.forEach { drawCircle(colore, radius = 6f, center = it) }
            // Ultimo punto evidenziato
            drawCircle(colore, radius = 11f, center = offs.last())
            drawCircle(internoPunto, radius = 5f, center = offs.last())
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(dataBreve(punti.first().dataMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "${dataBreve(punti.last().dataMs)} · ${fmt(punti.last().valore)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun BarreOrizzontali(barre: List<BarraValore>) {
    val max = barre.maxOfOrNull { it.valore }?.coerceAtLeast(1.0) ?: 1.0
    val totale = barre.sumOf { it.valore }.coerceAtLeast(1.0)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        barre.forEach { b ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(b.etichetta, Modifier.width(78.dp), style = MaterialTheme.typography.bodySmall)
                Box(
                    Modifier.weight(1f).height(18.dp).clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth((b.valore / max).toFloat().coerceIn(0.02f, 1f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                    )
                }
                Text(
                    "${b.valore.toInt()} · ${(b.valore / totale * 100).roundToInt()}%",
                    Modifier.padding(start = 8.dp).width(64.dp),
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.End
                )
            }
        }
    }
}

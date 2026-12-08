package com.my.gymbro.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.my.gymbro.GymBroApplication
import com.my.gymbro.data.AttivitaCardio
import com.my.gymbro.data.GymBroRepository
import com.my.gymbro.data.MemoriaBuddy
import com.my.gymbro.data.Profilo
import com.my.gymbro.data.PuntoGps
import com.my.gymbro.data.SessioneCardio
import com.my.gymbro.data.calorieStimate
import com.my.gymbro.data.formattaDistanza
import com.my.gymbro.data.formattaDurata
import com.my.gymbro.data.formattaPasso
import com.my.gymbro.data.giornoDi
import com.my.gymbro.data.inizioSettimana
import com.my.gymbro.data.minutiPerSettimana
import com.my.gymbro.data.minutiSettimana
import com.my.gymbro.data.totaliPerAttivita
import com.my.gymbro.ui.theme.StileTitoloSchermata
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt

// Macro sezione Cardio: allenarsi (GPS o a mano), storico e riepilogo.

enum class TabCardio(val label: String, val sopratitolo: String, val icon: ImageVector) {
    ALLENATI("Allenati", "Cardio", Icons.AutoMirrored.Filled.DirectionsRun),
    STORICO("Storico", "Sessioni", Icons.Filled.History),
    RIEPILOGO("Riepilogo", "Statistiche", Icons.Filled.BarChart),
}

data class VistaCardio(
    val pronta: Boolean = false,
    val sessioni: List<SessioneCardio> = emptyList(),
    val profilo: Profilo = Profilo(),
)

class CardioViewModel(
    private val repo: GymBroRepository,
    private val memoria: MemoriaBuddy,
) : ViewModel() {

    val vista: StateFlow<VistaCardio> = combine(repo.sessioniCardio, memoria.dati) { s, d ->
        VistaCardio(pronta = true, sessioni = s, profilo = d.profilo)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VistaCardio())

    fun punti(sessioneId: Long): Flow<List<PuntoGps>> = repo.puntiGps(sessioneId)

    /** Salva (nuova o modificata). Senza calorie scritte a mano si stimano dal peso del profilo. */
    fun salva(s: SessioneCardio, calorieAMano: Boolean) {
        val peso = memoria.dati.value.profilo.pesoKg
        val conCalorie = if (calorieAMano) s
        else s.copy(calorie = calorieStimate(s.attivita, s.durataSec, s.distanzaM, s.pendenzaPct, peso))
        viewModelScope.launch { repo.salvaCardio(conCalorie) }
    }

    fun elimina(id: Long) = viewModelScope.launch { repo.eliminaCardio(id) }

    fun minutiObiettivo(m: Int?) = memoria.profilo(memoria.dati.value.profilo.copy(minutiCardio = m))

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as GymBroApplication
                CardioViewModel(app.repository, app.memoriaBuddy)
            }
        }
    }
}

/** La macro sezione Cardio, con le sue schede in basso. */
@Composable
fun CardioArea(
    onHome: () -> Unit,
    onProfilo: () -> Unit,
    onImpostazioni: () -> Unit,
) {
    val vm: CardioViewModel = viewModel(factory = CardioViewModel.Factory)
    val vista by vm.vista.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(TabCardio.ALLENATI) }
    var dettaglio by rememberSaveable { mutableStateOf<Long?>(null) }
    var modifica by remember { mutableStateOf<SessioneCardio?>(null) }
    var nuova by rememberSaveable { mutableStateOf(false) }
    val corsa by CorsaEngine.stato.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme

    val aperta = dettaglio?.let { id -> vista.sessioni.firstOrNull { it.id == id } }
    if (aperta != null) {
        BackHandler { dettaglio = null }
        DettaglioSessione(
            sessione = aperta,
            punti = vm.punti(aperta.id),
            onIndietro = { dettaglio = null },
            onModifica = { modifica = aperta },
            onElimina = { vm.elimina(aperta.id); dettaglio = null },
        )
    } else {
        BackHandler(onBack = onHome)
        Scaffold(
            topBar = {
                IntestazioneMacro(
                    sopratitolo = tab.sopratitolo,
                    titolo = tab.label,
                    onHome = onHome,
                    onProfilo = onProfilo,
                    onImpostazioni = onImpostazioni,
                )
            },
            bottomBar = {
                Column {
                    val c = corsa
                    if (c != null && tab != TabCardio.ALLENATI) {
                        BarraInCorso(
                            etichetta = c.attivita.label + if (c.inPausa) " · in pausa" else "",
                            testo = formattaDistanza(c.distanzaM.roundToInt()),
                            azione = "Apri",
                            onClick = { tab = TabCardio.ALLENATI },
                        )
                    }
                    NavigationBar(containerColor = cs.surfaceContainerLow, tonalElevation = 0.dp) {
                        TabCardio.entries.forEach { t ->
                            NavigationBarItem(
                                selected = tab == t,
                                onClick = { tab = t },
                                icon = { Icon(t.icon, contentDescription = null) },
                                label = { Text(t.label, style = MaterialTheme.typography.labelMedium) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = cs.onPrimaryContainer,
                                    selectedTextColor = cs.onSurface,
                                    indicatorColor = cs.primaryContainer,
                                    unselectedIconColor = cs.onSurfaceVariant,
                                    unselectedTextColor = cs.onSurfaceVariant,
                                ),
                            )
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize().sfondoApp(),
            containerColor = Color.Transparent,
            contentColor = cs.onSurface,
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                if (vista.pronta) {
                    Crossfade(targetState = tab, animationSpec = tween(300), label = "tabCardio") { t ->
                        when (t) {
                            TabCardio.ALLENATI -> TabAllenati(
                                vista = vista,
                                onNuova = { nuova = true },
                                onApri = { dettaglio = it },
                                onObiettivo = vm::minutiObiettivo,
                                onSalvata = { dettaglio = it },
                            )
                            TabCardio.STORICO -> TabStorico(vista.sessioni, onApri = { dettaglio = it }, onNuova = { nuova = true })
                            TabCardio.RIEPILOGO -> TabRiepilogo(vista)
                        }
                    }
                }
            }
        }
    }

    if (nuova || modifica != null) {
        DialogoSessioneCardio(
            iniziale = modifica,
            pesoKg = vista.profilo.pesoKg,
            onSalva = { s, aMano -> vm.salva(s, aMano); nuova = false; modifica = null },
            onAnnulla = { nuova = false; modifica = null },
        )
    }
}

// ---------- Allenati ----------

private val ATTIVITA_GPS = listOf(AttivitaCardio.CORSA, AttivitaCardio.CAMMINATA, AttivitaCardio.BICI)

@Composable
private fun TabAllenati(
    vista: VistaCardio,
    onNuova: () -> Unit,
    onApri: (Long) -> Unit,
    onObiettivo: (Int?) -> Unit,
    onSalvata: (Long) -> Unit,
) {
    val corsa by CorsaEngine.stato.collectAsStateWithLifecycle()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val c = corsa
        if (c != null) PannelloCorsa(c, onSalvata) else AvvioGps()
        ObiettivoSettimana(vista, onObiettivo)
        BottoneSecondario("Registra una sessione", onNuova, Modifier.fillMaxWidth(), icona = Icons.Filled.Add)
        val ultime = vista.sessioni.take(3)
        if (ultime.isNotEmpty()) {
            Sopratitolo("Ultime sessioni", Modifier.padding(top = 8.dp))
            ultime.forEach { RigaSessione(it) { onApri(it.id) } }
        }
    }
}

@Composable
private fun AvvioGps() {
    val context = LocalContext.current
    var attivita by rememberSaveable { mutableStateOf(AttivitaCardio.CORSA) }
    var avviso by remember { mutableStateOf<String?>(null) }
    var gpsSpento by remember { mutableStateOf(false) }
    val chiediNotifiche = rememberRichiestaNotifiche()

    fun parti() {
        val lm = context.getSystemService(LocationManager::class.java)
        if (lm != null && !lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            gpsSpento = true
            return
        }
        chiediNotifiche()
        CorsaEngine.avvia(context.applicationContext, attivita)
    }

    val permessi = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { esito ->
        if (esito[Manifest.permission.ACCESS_FINE_LOCATION] == true) parti()
        else if (esito[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
            avviso = "Serve la posizione precisa: con quella approssimativa distanza e passo non sono affidabili. " +
                "Puoi attivarla dalle impostazioni dell'app."
        } else {
            avviso = "Senza il permesso di posizione non si può tracciare il percorso. " +
                "Puoi sempre registrare la sessione a mano."
        }
    }

    RiquadroProfilo(titolo = "All'aperto con il GPS") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ATTIVITA_GPS.forEach { a -> ChipForge(a == attivita, { attivita = a }, a.label) }
        }
        TestoSecondario("Distanza, passo e percorso registrati anche a schermo spento.")
        BottonePrincipale(
            "Inizia",
            onClick = {
                val concesso = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
                if (concesso) parti()
                else permessi.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            },
            modifier = Modifier.fillMaxWidth(),
            icona = iconaAttivita(attivita),
        )
    }

    avviso?.let { testo ->
        AlertDialog(
            onDismissRequest = { avviso = null },
            title = { Text("Posizione") },
            text = { Text(testo) },
            confirmButton = { TextButton(onClick = { avviso = null }) { Text("OK") } },
        )
    }
    if (gpsSpento) {
        AlertDialog(
            onDismissRequest = { gpsSpento = false },
            title = { Text("GPS spento") },
            text = { Text("Attiva la geolocalizzazione del telefono per tracciare il percorso.") },
            confirmButton = {
                TextButton(onClick = {
                    gpsSpento = false
                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                }) { Text("Apri impostazioni") }
            },
            dismissButton = { TextButton(onClick = { gpsSpento = false }) { Text("Annulla") } },
        )
    }
}

@Composable
private fun PannelloCorsa(c: CorsaEngine.Stato, onSalvata: (Long) -> Unit) {
    val app = LocalContext.current.applicationContext as GymBroApplication
    val scope = rememberCoroutineScope()
    var ora by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var chiedi by remember { mutableStateOf(false) }
    var errore by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            ora = SystemClock.elapsedRealtime()
            delay(500)
        }
    }
    val attivoMs = c.attivoMs(ora)
    val distanza = c.distanzaM.roundToInt()
    val cs = MaterialTheme.colorScheme

    RiquadroProfilo {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Sopratitolo(c.attivita.label + if (c.inPausa) " · in pausa" else " · in corso", Modifier.weight(1f), colore = cs.primary)
            StatoSegnale(c)
        }
        Text(
            formattaDurata((attivoMs / 1000).toInt()),
            style = StileTitoloSchermata.copy(fontSize = 64.sp, lineHeight = 68.sp),
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TesseraStat("Distanza", formattaDistanza(distanza), Modifier.weight(1f))
            if (c.attivita == AttivitaCardio.BICI) {
                val kmh = if (attivoMs > 0) distanza / 1000.0 / (attivoMs / 3_600_000.0) else 0.0
                TesseraStat("Media km/h", String.format(Locale.ITALIAN, "%.1f", kmh), Modifier.weight(1f))
            } else {
                val passo = if (distanza >= 50) formattaPasso((attivoMs / 1000.0 * 1000 / distanza).roundToInt()) else "–"
                TesseraStat("Passo /km", passo, Modifier.weight(1f))
            }
        }
        if (c.tracciato.size >= 2) {
            Tracciato(c.tracciato, Modifier.fillMaxWidth().height(160.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (c.inPausa) {
                BottonePrincipale("Riprendi", CorsaEngine::riprendi, Modifier.weight(1f), icona = Icons.Filled.PlayArrow)
            } else {
                BottoneSecondario("Pausa", CorsaEngine::pausa, Modifier.weight(1f), icona = Icons.Filled.Pause)
            }
            BottoneSecondario("Termina", { chiedi = true }, Modifier.weight(1f), icona = Icons.Filled.Stop)
        }
    }

    if (chiedi) {
        AlertDialog(
            onDismissRequest = { chiedi = false },
            title = { Text("Terminare?") },
            text = {
                Text(
                    "${formattaDurata((attivoMs / 1000).toInt())} · ${formattaDistanza(distanza)}.\n\n" +
                        "Salva la sessione nello storico, oppure scartala."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    chiedi = false
                    scope.launch {
                        runCatching { CorsaEngine.termina(app) }
                            .onSuccess { id -> id?.let(onSalvata) }
                            .onFailure { errore = true }
                    }
                }) { Text("Salva") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { chiedi = false; CorsaEngine.chiudi() }) { Text("Scarta") }
                    TextButton(onClick = { chiedi = false }) { Text("Continua") }
                }
            },
        )
    }
    if (errore) {
        AlertDialog(
            onDismissRequest = { errore = false },
            title = { Text("Salvataggio non riuscito") },
            text = { Text("La sessione è ancora aperta: riprova a terminarla.") },
            confirmButton = { TextButton(onClick = { errore = false }) { Text("OK") } },
        )
    }
}

@Composable
private fun StatoSegnale(c: CorsaEngine.Stato) {
    val cs = MaterialTheme.colorScheme
    val (colore, testo) = when {
        c.precisioneM == null -> cs.error to "Nessun GPS"
        !c.segnaleBuono -> cs.tertiary to "GPS debole"
        else -> cs.primary to "GPS ±${c.precisioneM.roundToInt()} m"
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(8.dp)) { drawCircle(colore) }
        Text(testo, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun ObiettivoSettimana(vista: VistaCardio, onObiettivo: (Int?) -> Unit) {
    var scegli by remember { mutableStateOf(false) }
    val oggi = LocalDate.now()
    val lunedi = inizioSettimana(oggi)
    val settimana = vista.sessioni.filter { inizioSettimana(giornoDi(it.inizio)) == lunedi }
    val minuti = minutiSettimana(vista.sessioni, oggi)
    val obiettivo = vista.profilo.obiettivoCardio
    val km = settimana.sumOf { it.distanzaM ?: 0 }
    val kcal = settimana.sumOf { it.calorie ?: 0 }

    RiquadroProfilo(titolo = "Questa settimana") {
        Row(verticalAlignment = Alignment.Bottom) {
            Text("$minuti", style = StileTitoloSchermata.copy(fontSize = 40.sp, lineHeight = 44.sp))
            Text(
                " / $obiettivo min",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 6.dp).weight(1f),
            )
            TextButton(onClick = { scegli = true }) { Text("Obiettivo") }
        }
        LinearProgressIndicator(
            progress = { (minuti.toFloat() / max(obiettivo, 1)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(8.dp),
            strokeCap = StrokeCap.Round,
            drawStopIndicator = {},
        )
        TestoSecondario(
            listOfNotNull(
                if (settimana.size == 1) "1 sessione" else "${settimana.size} sessioni",
                km.takeIf { it > 0 }?.let { formattaDistanza(it) },
                kcal.takeIf { it > 0 }?.let { "$it kcal" },
            ).joinToString(" · ") +
                if (minuti >= obiettivo) ". Obiettivo raggiunto!" else ". Mancano ${obiettivo - minuti} minuti."
        )
    }

    if (scegli) {
        AlertDialog(
            onDismissRequest = { scegli = false },
            title = { Text("Minuti a settimana") },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChipForge(vista.profilo.minutiCardio == null, { onObiettivo(null); scegli = false }, "Consigliato")
                    OPZIONI_MINUTI_CARDIO.forEach { m ->
                        ChipForge(vista.profilo.minutiCardio == m, { onObiettivo(m); scegli = false }, "$m min")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { scegli = false }) { Text("Chiudi") } },
        )
    }
}

// ---------- Storico ----------

@Composable
private fun TabStorico(sessioni: List<SessioneCardio>, onApri: (Long) -> Unit, onNuova: () -> Unit) {
    if (sessioni.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Nessuna sessione", style = MaterialTheme.typography.titleMedium)
            TestoSecondario("Le corse con il GPS e le sessioni registrate a mano compaiono qui.")
            BottoneSecondario("Registra una sessione", onNuova, icona = Icons.Filled.Add)
        }
        return
    }
    val settimane = remember(sessioni) { sessioni.groupBy { inizioSettimana(giornoDi(it.inizio)) } }
    val questa = inizioSettimana(LocalDate.now())
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        settimane.forEach { (lunedi, lista) ->
            item(key = "s$lunedi") {
                val titolo = when (lunedi) {
                    questa -> "Questa settimana"
                    questa.minusWeeks(1) -> "Settimana scorsa"
                    else -> "Settimana del " + FORMATO_GIORNO.format(lunedi)
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Sopratitolo(titolo, Modifier.weight(1f))
                    Text("${lista.sumOf { it.durataSec } / 60} min", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(lista, key = { it.id }) { s -> RigaSessione(s) { onApri(s.id) } }
        }
    }
}

@Composable
private fun RigaSessione(s: SessioneCardio, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = cs.surfaceContainer,
        border = bordoCard(),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = CircleShape, color = cs.primaryContainer, modifier = Modifier.size(40.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(iconaAttivita(s.attivita), null, tint = cs.onPrimaryContainer, modifier = Modifier.size(22.dp))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(s.attivita.label + if (s.gps) " · GPS" else "", style = MaterialTheme.typography.titleSmall)
                Text(quando(s.inizio), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(formattaDurata(s.durataSec), style = MaterialTheme.typography.titleSmall)
                Text(
                    listOfNotNull(s.distanzaM?.let(::formattaDistanza), s.calorie?.let { "$it kcal" }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------- Dettaglio ----------

@Composable
private fun DettaglioSessione(
    sessione: SessioneCardio,
    punti: Flow<List<PuntoGps>>,
    onIndietro: () -> Unit,
    onModifica: () -> Unit,
    onElimina: () -> Unit,
) {
    val tracciato by remember(sessione.id) { punti }.collectAsStateWithLifecycle(emptyList())
    var conferma by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            IntestazioneDettaglio(
                titolo = sessione.attivita.label,
                sopratitolo = quando(sessione.inizio),
                onIndietro = onIndietro,
                modifier = Modifier.statusBarsPadding(),
                azioni = {
                    BottoneIcona(Icons.Filled.Edit, "Modifica", onModifica)
                    BottoneIcona(Icons.Filled.Delete, "Elimina") { conferma = true }
                },
            )
        },
        modifier = Modifier.fillMaxSize().sfondoApp(),
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) { padding ->
        Column(
            Modifier.padding(padding).navigationBarsPadding().fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (tracciato.size >= 2) {
                RiquadroProfilo(titolo = "Percorso") {
                    Tracciato(tracciato, Modifier.fillMaxWidth().height(260.dp))
                }
            }
            val tessere = buildList {
                add("Durata" to formattaDurata(sessione.durataSec))
                sessione.distanzaM?.let { add("Distanza" to formattaDistanza(it)) }
                if (sessione.attivita == AttivitaCardio.BICI || sessione.attivita == AttivitaCardio.CYCLETTE) {
                    sessione.velocitaKmh?.let { add("Media km/h" to String.format(Locale.ITALIAN, "%.1f", it)) }
                } else {
                    sessione.passoSecKm?.let { add("Passo /km" to formattaPasso(it)) }
                }
                sessione.calorie?.let { add("Calorie" to "$it") }
                sessione.dislivelloM?.let { add("Salita" to "$it m") }
                sessione.pendenzaPct?.let { add("Pendenza" to "${formattaKgRuota(it)}%") }
                sessione.fcMedia?.let { add("FC media" to "$it bpm") }
            }
            tessere.chunked(2).forEach { riga ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    riga.forEach { (e, v) -> TesseraStat(e, v, Modifier.weight(1f)) }
                    if (riga.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            sessione.note?.let { RiquadroProfilo(titolo = "Note") { Text(it, style = MaterialTheme.typography.bodyMedium) } }
            if (sessione.calorie != null) TestoSecondario("Calorie stimate dal peso del profilo e dall'intensità (MET): sono indicative.")
        }
    }
    if (conferma) {
        AlertDialog(
            onDismissRequest = { conferma = false },
            title = { Text("Eliminare la sessione?") },
            text = { Text("La sessione" + (if (sessione.gps) " e il suo percorso" else "") + " non si potranno recuperare.") },
            confirmButton = { TextButton(onClick = { conferma = false; onElimina() }) { Text("Elimina") } },
            dismissButton = { TextButton(onClick = { conferma = false }) { Text("Annulla") } },
        )
    }
}

/** Il percorso disegnato in proporzione (proiezione equirettangolare: per pochi km è fedele). */
@Composable
private fun Tracciato(punti: List<PuntoGps>, modifier: Modifier = Modifier) {
    val colore = MaterialTheme.colorScheme.primary
    val inizio = MaterialTheme.colorScheme.tertiary
    val fondo = MaterialTheme.colorScheme.surfaceContainerHigh
    Canvas(modifier.then(Modifier.padding(4.dp))) {
        drawRoundRect(fondo, cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()))
        val lat0 = punti.sumOf { it.lat } / punti.size
        val kx = cos(Math.toRadians(lat0))
        val xs = punti.map { it.lon * kx }
        val ys = punti.map { -it.lat }
        val minX = xs.min(); val maxX = xs.max(); val minY = ys.min(); val maxY = ys.max()
        val margine = 16.dp.toPx()
        val w = size.width - 2 * margine
        val h = size.height - 2 * margine
        val scala = minOf(w / max(maxX - minX, 1e-9), h / max(maxY - minY, 1e-9))
        val offX = margine + (w - (maxX - minX) * scala) / 2
        val offY = margine + (h - (maxY - minY) * scala) / 2
        fun p(i: Int) = Offset((offX + (xs[i] - minX) * scala).toFloat(), (offY + (ys[i] - minY) * scala).toFloat())
        val path = Path().apply {
            moveTo(p(0).x, p(0).y)
            for (i in 1 until punti.size) lineTo(p(i).x, p(i).y)
        }
        drawPath(path, colore, style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(inizio, radius = 6.dp.toPx(), center = p(0))
        drawCircle(colore, radius = 6.dp.toPx(), center = p(punti.lastIndex))
    }
}

// ---------- Riepilogo ----------

@Composable
private fun TabRiepilogo(vista: VistaCardio) {
    val oggi = LocalDate.now()
    val settimane = remember(vista.sessioni) { minutiPerSettimana(vista.sessioni, oggi, 8) }
    val obiettivo = vista.profilo.obiettivoCardio
    val mese = vista.sessioni.filter { giornoDi(it.inizio).let { d -> d.year == oggi.year && d.month == oggi.month } }
    val ultimi30 = vista.sessioni.filter { giornoDi(it.inizio) > oggi.minusDays(30) }
    val cs = MaterialTheme.colorScheme

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RiquadroProfilo(titolo = "Minuti a settimana") {
            val massimo = max(settimane.maxOf { it.second }, obiettivo).toFloat()
            val barra = cs.primary
            val vuota = cs.surfaceContainerHighest
            val linea = cs.tertiary
            Canvas(Modifier.fillMaxWidth().height(140.dp)) {
                val passo = size.width / settimane.size
                val largh = passo * 0.6f
                settimane.forEachIndexed { i, (_, min) ->
                    val altezza = size.height * min / massimo
                    val x = i * passo + (passo - largh) / 2
                    drawRoundRect(vuota, Offset(x, 0f), androidx.compose.ui.geometry.Size(largh, size.height),
                        androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
                    if (min > 0) drawRoundRect(barra, Offset(x, size.height - altezza), androidx.compose.ui.geometry.Size(largh, altezza),
                        androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
                }
                val yObiettivo = size.height * (1 - obiettivo / massimo)
                drawLine(linea, Offset(0f, yObiettivo), Offset(size.width, yObiettivo), strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            }
            Row(Modifier.fillMaxWidth()) {
                settimane.forEach { (lunedi, _) ->
                    Text(FORMATO_GIORNO.format(lunedi), Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 1)
                }
            }
            val raggiunte = settimane.count { it.second >= obiettivo }
            TestoSecondario("Tratteggio: obiettivo di $obiettivo minuti. Raggiunto in $raggiunte settimane su ${settimane.size}.")
        }

        RiquadroProfilo(titolo = "Questo mese") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TesseraStat("Sessioni", "${mese.size}", Modifier.weight(1f))
                TesseraStat("Minuti", "${mese.sumOf { it.durataSec } / 60}", Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TesseraStat("Km", String.format(Locale.ITALIAN, "%.1f", mese.sumOf { it.distanzaM ?: 0 } / 1000.0), Modifier.weight(1f))
                TesseraStat("Kcal", "${mese.sumOf { it.calorie ?: 0 }}", Modifier.weight(1f))
            }
        }

        val totali = totaliPerAttivita(ultimi30)
        RiquadroProfilo(titolo = "Ultimi 30 giorni per attività") {
            if (totali.isEmpty()) TestoSecondario("Nessuna sessione negli ultimi 30 giorni.")
            totali.forEach { t ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(iconaAttivita(t.attivita), null, tint = cs.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.attivita.label, style = MaterialTheme.typography.titleSmall)
                        Text(if (t.sessioni == 1) "1 sessione" else "${t.sessioni} sessioni",
                            style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${t.durataSec / 60} min", style = MaterialTheme.typography.titleSmall)
                        if (t.distanzaM > 0) Text(formattaDistanza(t.distanzaM), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ---------- Utilità ----------

private val FORMATO_GIORNO: DateTimeFormatter = DateTimeFormatter.ofPattern("d/M", Locale.ITALIAN)
private val FORMATO_QUANDO: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d MMM · HH:mm", Locale.ITALIAN)

private fun quando(ms: Long): String {
    val momento = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    val giorno = momento.toLocalDate()
    val oggi = LocalDate.now()
    val ora = DateTimeFormatter.ofPattern("HH:mm").format(momento)
    return when (giorno) {
        oggi -> "Oggi · $ora"
        oggi.minusDays(1) -> "Ieri · $ora"
        else -> FORMATO_QUANDO.format(momento).replaceFirstChar { it.uppercase() }
    }
}

internal fun iconaAttivita(a: AttivitaCardio): ImageVector = when (a) {
    AttivitaCardio.CORSA, AttivitaCardio.TAPIS_ROULANT -> Icons.AutoMirrored.Filled.DirectionsRun
    AttivitaCardio.CAMMINATA, AttivitaCardio.STAIRMASTER -> Icons.AutoMirrored.Filled.DirectionsWalk
    AttivitaCardio.BICI, AttivitaCardio.CYCLETTE -> Icons.AutoMirrored.Filled.DirectionsBike
    else -> Icons.Filled.FitnessCenter
}

package com.my.gymbro.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Settings
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.my.gymbro.ui.theme.StileTitoloSchermata
import com.my.gymbro.GymBroApplication
import com.my.gymbro.MainActivity
import com.my.gymbro.data.Tema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun GymBroApp(
    temaCorrente: Tema,
    onTema: (Tema) -> Unit,
    /** Richiesta arrivata da una notifica ([MainActivity.APRI_ALLENAMENTO], [MainActivity.APRI_TIMER]). */
    daAprire: String? = null,
    onAperto: () -> Unit = {},
) {
    var sezione by rememberSaveable { mutableStateOf(Sezione.ESERCIZI) }
    // false = allenamento ridotto: continua in sottofondo e si naviga nel resto dell'app
    var allenamentoAperto by rememberSaveable { mutableStateOf(false) }
    // Profilo o impostazioni aperti sopra la sezione: indietro si torna dove si era.
    var pagina by rememberSaveable { mutableStateOf<PaginaUtente?>(null) }
    // null = Home: l'app si apre lì e indietro da una macro sezione ci torna.
    var macro by rememberSaveable { mutableStateOf<MacroSezione?>(null) }
    // Stato salvabile di ogni sezione: creato prima del ramo "allenamento a schermo intero",
    // così aprire e ridurre l'allenamento non fa perdere i form lasciati aperti.
    val statoSezioni = rememberSaveableStateHolder()
    // L'allenamento vive in AllenamentoEngine (di processo): sopravvive anche alla ricreazione dell'Activity.
    val schedaInCorso by AllenamentoEngine.schedaInCorso.collectAsStateWithLifecycle()
    val app = LocalContext.current.applicationContext as GymBroApplication

    // Tocco sulla notifica: si va a quello che mostrava (se nel frattempo è finito, si resta dove si è).
    LaunchedEffect(daAprire) {
        when (daAprire) {
            MainActivity.APRI_ALLENAMENTO -> if (AllenamentoEngine.schedaInCorso.value != null) {
                allenamentoAperto = true
                macro = MacroSezione.PALESTRA
            }
            MainActivity.APRI_TIMER -> {
                allenamentoAperto = false
                pagina = null
                macro = MacroSezione.PALESTRA
                sezione = Sezione.TIMER
            }
            MainActivity.APRI_CORSA -> {
                allenamentoAperto = false
                pagina = null
                macro = MacroSezione.CARDIO
            }
            null -> return@LaunchedEffect
        }
        onAperto()
    }

    // Problemi del motore dell'allenamento (salvataggi, avvio, ripresa): visibili sia durante
    // l'allenamento a schermo intero sia nel resto dell'app, per questo stanno prima del ramo.
    val avviso by AllenamentoEngine.avviso.collectAsStateWithLifecycle()
    avviso?.let { a ->
        AlertDialog(
            onDismissRequest = AllenamentoEngine::chiudiAvviso,
            title = { Text(a.titolo) },
            text = { Text(a.testo) },
            confirmButton = { TextButton(onClick = AllenamentoEngine::chiudiAvviso) { Text("OK") } },
        )
    }

    if (schedaInCorso != null && allenamentoAperto) {
        AllenamentoScreen(
            onRiduci = { allenamentoAperto = false },
            onFine = {
                AllenamentoEngine.chiudi()
                allenamentoAperto = false
            }
        )
        return
    }

    pagina?.let { p ->
        BackHandler { pagina = null }
        Scaffold(
            topBar = {
                IntestazioneDettaglio(
                    titolo = p.label,
                    sopratitolo = p.sopratitolo,
                    onIndietro = { pagina = null },
                    modifier = Modifier.statusBarsPadding(),
                )
            },
            modifier = Modifier.fillMaxSize().sfondoApp(),
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) { padding ->
            val dentro = Modifier.padding(padding).navigationBarsPadding()
            when (p) {
                PaginaUtente.PROFILO -> ProfiloScreen(dentro)
                PaginaUtente.IMPOSTAZIONI -> ImpostazioniScreen(temaCorrente, onTema, dentro)
            }
        }
        return
    }

    val allenamentoInCorso by AllenamentoAttivo.info.collectAsStateWithLifecycle()
    var avvisoInCorso by remember { mutableStateOf(false) }
    val chiediNotifiche = rememberRichiestaNotifiche()
    val timer by TimerEngine.stato.collectAsStateWithLifecycle()

    val corsa by CorsaEngine.stato.collectAsStateWithLifecycle()
    val apriProfilo = { pagina = PaginaUtente.PROFILO }
    val apriImpostazioni = { pagina = PaginaUtente.IMPOSTAZIONI }

    if (macro == null) {
        HomeScreen(
            onApri = { macro = it },
            onProfilo = apriProfilo,
            onImpostazioni = apriImpostazioni,
            inCorso = {
                // Quello che sta andando avanti in sottofondo, per tornarci con un tocco.
                val info = allenamentoInCorso
                if (schedaInCorso != null) {
                    CardInCorso(
                        etichetta = "Allenamento" + (info?.let { " · ${it.nomeScheda}" } ?: ""),
                        testo = info?.testo ?: "Completato · vedi il riepilogo",
                        azione = "Torna",
                    ) { macro = MacroSezione.PALESTRA; allenamentoAperto = true }
                }
                corsa?.let { c ->
                    CardInCorso(
                        etichetta = c.attivita.label + if (c.inPausa) " · in pausa" else " · in corso",
                        testo = com.my.gymbro.data.formattaDistanza(kotlin.math.round(c.distanzaM).toInt()),
                        azione = "Apri",
                    ) { macro = MacroSezione.CARDIO }
                }
                if (timer.fase != FaseTimer.CONFIG) {
                    CardInCorso("Timer", descriviTimer(timer), "Apri") { macro = MacroSezione.PALESTRA; sezione = Sezione.TIMER }
                }
            },
        )
    } else if (macro == MacroSezione.CARDIO) {
        CardioArea(onHome = { macro = null }, onProfilo = apriProfilo, onImpostazioni = apriImpostazioni)
    } else {
    BackHandler { macro = null }
    val cs = MaterialTheme.colorScheme
    Scaffold(
        topBar = {
            IntestazioneMacro(
                sopratitolo = sezione.sopratitolo,
                titolo = sezione.label,
                onHome = { macro = null },
                onProfilo = { pagina = PaginaUtente.PROFILO },
                onImpostazioni = { pagina = PaginaUtente.IMPOSTAZIONI },
            )
        },
        bottomBar = {
          Column {
            // Barra "in corso": allenamento ridotto o timer attivo mentre sei su un'altra schermata
            val info = allenamentoInCorso
            if (schedaInCorso != null) {
                // Senza info l'allenamento è finito ma il riepilogo non è ancora stato chiuso.
                BarraInCorso(
                    etichetta = "Allenamento" + (info?.let { " · ${it.nomeScheda}" } ?: ""),
                    testo = info?.testo ?: "Completato · vedi il riepilogo",
                    azione = "Torna",
                    onClick = { allenamentoAperto = true }
                )
            } else if (timer.fase != FaseTimer.CONFIG && sezione != Sezione.TIMER) {
                BarraInCorso(
                    etichetta = "Timer",
                    testo = descriviTimer(timer),
                    azione = "Apri",
                    onClick = { sezione = Sezione.TIMER }
                )
            } else corsa?.let { c ->
                BarraInCorso(
                    etichetta = c.attivita.label + if (c.inPausa) " · in pausa" else "",
                    testo = com.my.gymbro.data.formattaDistanza(kotlin.math.round(c.distanzaM).toInt()),
                    azione = "Apri",
                    onClick = { macro = MacroSezione.CARDIO }
                )
            }
            NavigationBar(
                containerColor = cs.surfaceContainerLow,
                tonalElevation = 0.dp
            ) {
                Sezione.entries.forEach { s ->
                    NavigationBarItem(
                        selected = sezione == s,
                        onClick = { sezione = s },
                        icon = { Icon(s.icon, contentDescription = null) },
                        label = { Text(s.label, style = MaterialTheme.typography.labelMedium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = cs.onPrimaryContainer,
                            selectedTextColor = cs.onSurface,
                            indicatorColor = cs.primaryContainer,
                            unselectedIconColor = cs.onSurfaceVariant,
                            unselectedTextColor = cs.onSurfaceVariant
                        )
                    )
                }
            }
          }
        },
        // Fondo con la magnesite sparsa dietro a tutte le sezioni (le sezioni sono trasparenti).
        modifier = Modifier.fillMaxSize().sfondoApp(),
        containerColor = Color.Transparent,
        contentColor = cs.onSurface
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            Crossfade(targetState = sezione, animationSpec = tween(300), label = "sezione") { s ->
              // Conserva lo stato "salvabile" di ogni sezione (campi dei form, scroll delle liste)
              // quando si passa a un'altra sezione e poi si torna indietro.
              statoSezioni.SaveableStateProvider(s.name) {
                when (s) {
                    Sezione.TIMER -> TimerScreen()
                    Sezione.ESERCIZI -> EserciziScreen()
                    Sezione.SCHEDE -> SchedeScreen(
                        onAvviaAllenamento = { id ->
                            if (AllenamentoEngine.inEsecuzione && schedaInCorso != id) {
                                // Un altro allenamento è già in corso: non lo si sostituisce in silenzio.
                                avvisoInCorso = true
                            } else {
                                // Stessa scheda già in corso: il motore ignora l'avvio e si torna a quella.
                                chiediNotifiche()
                                AllenamentoEngine.avvia(app, id)
                                allenamentoAperto = true
                            }
                        }
                    )
                    Sezione.REPORT -> ReportScreen()
                }
              }
            }
        }
    }

    }

    // Allenamento interrotto da Android (app chiusa per memoria o batteria): si chiede cosa farne.
    // La prima lettura va sul disco e il testo va decodificato: fuori dal main thread.
    val ripresaLetta by produceState<AllenamentoSalvato?>(null, schedaInCorso) {
        value = null
        if (schedaInCorso == null) value = withContext(Dispatchers.IO) { app.ripresa.leggi() }
    }
    var ripresaRimandata by remember { mutableStateOf(false) }
    val interrotto = ripresaLetta.takeIf { schedaInCorso == null }
    if (interrotto != null && !ripresaRimandata) {
        DialogoRipresa(
            salvato = interrotto,
            onRiprendi = {
                chiediNotifiche()
                AllenamentoEngine.riprendi(app, interrotto, terminaSubito = false)
                allenamentoAperto = true
            },
            onTermina = {
                AllenamentoEngine.riprendi(app, interrotto, terminaSubito = true)
                allenamentoAperto = true
            },
            onRimanda = { ripresaRimandata = true },
        )
    }
    if (avvisoInCorso) {
        val nome = allenamentoInCorso?.nomeScheda
        AlertDialog(
            onDismissRequest = { avvisoInCorso = false },
            title = { Text("Allenamento già in corso") },
            text = {
                Text(
                    "Stai già facendo " + (nome?.let { "\"$it\"" } ?: "un allenamento") +
                        ". Riprendilo, oppure terminalo prima di iniziarne un altro."
                )
            },
            confirmButton = {
                TextButton(onClick = { avvisoInCorso = false; allenamentoAperto = true }) { Text("Riprendi") }
            },
            dismissButton = {
                TextButton(onClick = { avvisoInCorso = false }) { Text("Annulla") }
            }
        )
    }
}

@Composable
private fun DialogoRipresa(
    salvato: AllenamentoSalvato,
    onRiprendi: () -> Unit,
    onTermina: () -> Unit,
    onRimanda: () -> Unit,
) {
    val fatte = salvato.completati.size
    val quando = salvato.aggiornatoIl.takeIf { it > 0 }?.let { ms ->
        val momento = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
        val ora = DateTimeFormatter.ofPattern("HH:mm").format(momento)
        if (momento.toLocalDate() == LocalDate.now()) " alle $ora"
        else " il ${DateTimeFormatter.ofPattern("d/M").format(momento)} alle $ora"
    }.orEmpty()
    AlertDialog(
        onDismissRequest = onRimanda,
        title = { Text("Allenamento interrotto") },
        text = {
            Text(
                "\"${salvato.nomeScheda}\" si è fermato$quando: Android ha chiuso l'app mentre era in corso. " +
                    (if (fatte == 0) "Non avevi ancora registrato nessuna serie."
                    else if (fatte == 1) "Avevi registrato 1 serie, che resta salvata."
                    else "Avevi registrato $fatte serie, che restano salvate.") +
                    "\n\nRiprendi da dove eri rimasto, oppure terminalo qui" +
                    (if (fatte == 0) " (non verrà salvato)." else " e guarda il riepilogo.")
            )
        },
        confirmButton = { TextButton(onClick = onRiprendi) { Text("Riprendi") } },
        dismissButton = { TextButton(onClick = onTermina) { Text("Termina") } },
    )
}

/** Intestazione grande: Home a sinistra (nelle macro sezioni), sopratitolo + titolo condensato, profilo e impostazioni a destra. */
@Composable
internal fun IntestazioneMacro(
    sopratitolo: String,
    titolo: String,
    onHome: (() -> Unit)?,
    onProfilo: () -> Unit,
    onImpostazioni: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = if (onHome == null) 20.dp else 4.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        if (onHome != null) {
            IconButton(onClick = onHome, modifier = Modifier.padding(bottom = 6.dp)) { Icon(Icons.Filled.Home, contentDescription = "Home") }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Sopratitolo(sopratitolo)
            Text(titolo, style = StileTitoloSchermata.copy(fontSize = 32.sp, lineHeight = 48.sp))
        }
        IconButton(onClick = onProfilo) { Icon(Icons.Filled.AccountCircle, contentDescription = "Profilo") }
        IconButton(onClick = onImpostazioni) { Icon(Icons.Filled.Settings, contentDescription = "Impostazioni") }
    }
}

/** Barra compatta sopra il menu: mostra cosa sta andando avanti in sottofondo e ci riporta. */
@Composable
internal fun BarraInCorso(etichetta: String, testo: String, azione: String, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        color = cs.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(cs.primaryContainer))
            Column(Modifier.weight(1f)) {
                Sopratitolo(etichetta, colore = cs.primary)
                Text(testo, style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
            Text(azione, style = MaterialTheme.typography.labelLarge, color = cs.primary)
        }
    }
}

/** [BarraInCorso] come card arrotondata, per la Home. */
@Composable
private fun CardInCorso(etichetta: String, testo: String, azione: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))) {
        BarraInCorso(etichetta, testo, azione, onClick)
    }
}

package com.my.gymbro

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.IBinder
import android.util.Log
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.my.gymbro.ui.AllenamentoAttivo
import com.my.gymbro.ui.AllenamentoEngine
import com.my.gymbro.ui.ComandoNotifica
import com.my.gymbro.ui.ContenutoNotifica
import com.my.gymbro.ui.Segnale
import com.my.gymbro.ui.StatoTimer
import com.my.gymbro.ui.TimerEngine
import com.my.gymbro.ui.gestoreErrori
import com.my.gymbro.ui.notificaTimer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * Foreground service che tiene vivo il processo mentre è attivo il Timer a serie oppure un
 * allenamento di una scheda: il conteggio prosegue con schermo bloccato, app ridotta o su
 * un'altra schermata. Tiene un wake lock parziale (la CPU resta sveglia), riproduce beep e
 * vibrazione e mostra lo stato in notifica. Si spegne da solo quando non c'è più niente di attivo.
 */
class TimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + gestoreErrori("servizio"))
    private var osservaJob: Job? = null
    private var segnaliJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var tono: ToneGenerator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        comandoDa(intent?.action)?.let { esegui(it, intent?.getIntExtra(EXTRA_PASSO, -1) ?: -1) }

        creaCanale()
        // Va sempre chiamato dopo startForegroundService, anche se poi ci si spegne subito.
        startForeground(NOTIF_ID, costruisciNotifica(contenutoAttuale()), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)

        if (!qualcosaAttivo()) {
            // intent null = Android ha riavviato il servizio dopo aver chiuso l'app (START_STICKY):
            // l'allenamento in memoria è perso, ma si può riprendere riaprendo l'app.
            if (intent == null) avvisaSeInterrotto()
            spegni()
            return START_NOT_STICKY
        }

        tieniSveglio()
        avviaOsservazione()
        return START_STICKY
    }

    private fun qualcosaAttivo(): Boolean = TimerEngine.attivo || AllenamentoAttivo.info.value != null

    /** Pulsante toccato in notifica: [passo] è la serie dell'allenamento che la notifica mostrava. */
    private fun esegui(comando: ComandoNotifica, passo: Int) {
        when (comando) {
            ComandoNotifica.TIMER_SALTA -> TimerEngine.skip()
            ComandoNotifica.TIMER_AVANTI -> TimerEngine.avanti()
            ComandoNotifica.TIMER_FINE_SERIE -> TimerEngine.fineSerie()
            ComandoNotifica.TIMER_STOP -> TimerEngine.stop()
            ComandoNotifica.ALLENAMENTO_SALTA_PREPARAZIONE,
            ComandoNotifica.ALLENAMENTO_COMPLETA,
            ComandoNotifica.ALLENAMENTO_SALTA_RECUPERO,
            ComandoNotifica.ALLENAMENTO_INIZIA -> AllenamentoEngine.daNotifica(comando, passo)
        }
    }

    /** Il timer ha la precedenza: se sono attivi entrambi, la notifica mostra lui. null = niente di attivo. */
    private fun contenuto(timer: StatoTimer, allenamento: AllenamentoAttivo.Info?): ContenutoNotifica? =
        notificaTimer(timer) ?: allenamento?.notifica

    private fun contenutoAttuale() = contenuto(TimerEngine.stato.value, AllenamentoAttivo.info.value)

    private fun avviaOsservazione() {
        if (osservaJob == null) {
            osservaJob = scope.launch {
                // Il contenuto non ha i secondi (li conta Android): si ripubblica solo al cambio di
                // fase o di serie, non a ogni secondo.
                combine(TimerEngine.stato, AllenamentoAttivo.info, ::contenuto)
                    .distinctUntilChanged()
                    .collect { c ->
                        if (c != null) notifManager().notify(NOTIF_ID, costruisciNotifica(c))
                        else spegni()
                    }
            }
        }
        if (segnaliJob == null) {
            segnaliJob = scope.launch {
                merge(TimerEngine.segnali, AllenamentoAttivo.segnali).collect { feedback(it) }
            }
        }
    }

    // ---------- beep + vibrazione (funzionano anche con l'app in background) ----------
    // Canale sveglia: i beep si sentono anche con il volume dei media a zero.

    private fun feedback(s: Segnale) {
        val vibratore = runCatching {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        }.getOrNull()
        when (s) {
            Segnale.TICK -> {
                beep(ToneGenerator.TONE_PROP_BEEP, 120)
                vibratore?.vibrate(VibrationEffect.createOneShot(40, VibrationEffect.DEFAULT_AMPLITUDE))
            }
            Segnale.FINE -> {
                beep(ToneGenerator.TONE_PROP_BEEP2, 250)
                vibratore?.vibrate(VibrationEffect.createOneShot(250, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        }
    }

    private var streamTono = -1

    /**
     * Suona sul canale sveglia; se il volume sveglia è a zero ripiega sui media, così il beep non
     * sparisce in silenzio. Il ToneGenerator si può invalidare (es. riavvio del server audio):
     * se il tono non parte lo si ricrea e si riprova una volta.
     */
    private fun beep(tipo: Int, durataMs: Int) {
        val audio = getSystemService(AudioManager::class.java)
        val stream = if (audio != null && audio.getStreamVolume(AudioManager.STREAM_ALARM) == 0)
            AudioManager.STREAM_MUSIC else AudioManager.STREAM_ALARM
        if (stream != streamTono) {
            tono?.release()
            tono = null
        }
        repeat(2) {
            if (tono == null) {
                tono = runCatching { ToneGenerator(stream, 100) }.getOrNull()
                streamTono = stream
            }
            val partito = runCatching { tono?.startTone(tipo, durataMs) == true }.getOrDefault(false)
            if (partito) return
            Log.w("GymBro", "Beep non partito (stream $stream): ricreo il ToneGenerator")
            tono?.release()
            tono = null
        }
    }

    // ---------- wake lock ----------

    private fun tieniSveglio() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java) ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GymBro:timer").apply {
            setReferenceCounted(false)
            acquire(4 * 60 * 60 * 1000L) // sicurezza: massimo 4 ore
        }
    }

    private fun rilascia() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun spegni() {
        rilascia()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // ---------- notifica ----------

    private fun costruisciNotifica(c: ContenutoNotifica?): Notification {
        // Il tocco porta a quello che la notifica mostra, non alla sezione aperta per ultima.
        val apri = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_APRI, c?.apri),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CANALE_ID)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentIntent(apri)
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            // Testo e pulsanti anche sul blocco schermo: si va avanti senza sbloccare il telefono.
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentTitle(c?.titolo ?: "GymBro")
            .setContentText(c?.testo.orEmpty())

        val conto = c?.cronometro
        if (conto != null) {
            // Il cronometro di Android tronca i secondi, l'app li arrotonda per eccesso (a 59,5 s
            // rimasti mostra 1:00): +999 ms fa vedere la stessa cifra dell'app.
            val base = if (conto.indietro) conto.baseMs + 999 else conto.baseMs
            builder.setWhen(base)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(conto.indietro)
        } else {
            builder.setShowWhen(false)
        }

        if (c != null) c.pulsanti.forEach { p -> builder.addAction(0, p.etichetta, azione(p.comando, c.passo)) }
        return builder.build()
    }

    private fun avvisaSeInterrotto() {
        val salvato = (application as GymBroApplication).ripresa.leggi() ?: return
        val apri = PendingIntent.getActivity(
            this, 1,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notifica = NotificationCompat.Builder(this, CANALE_ID)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle("Allenamento interrotto · ${salvato.nomeScheda}")
            .setContentText("Android ha chiuso l'app. Tocca per riprendere da dove eri rimasto.")
            .setContentIntent(apri)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { notifManager().notify(NOTIF_INTERROTTO, notifica) }
    }

    private fun azione(comando: ComandoNotifica, passo: Int?): PendingIntent {
        val i = Intent(this, TimerService::class.java).setAction(azioneDi(comando))
        if (passo != null) i.putExtra(EXTRA_PASSO, passo)
        // Un requestCode per comando: con FLAG_UPDATE_CURRENT l'extra del passo si aggiorna.
        return PendingIntent.getForegroundService(
            this, CODICE_AZIONI + comando.ordinal, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun notifManager(): NotificationManager =
        getSystemService(NotificationManager::class.java)

    private fun creaCanale() {
        val canale = NotificationChannel(CANALE_ID, "Timer", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Timer e allenamento in corso"
            setShowBadge(false)
        }
        notifManager().createNotificationChannel(canale)
    }

    override fun onDestroy() {
        osservaJob?.cancel()
        segnaliJob?.cancel()
        scope.cancel()
        rilascia()
        tono?.release()
        tono = null
    }

    companion object {
        private const val CANALE_ID = "timer"
        private const val NOTIF_ID = 1001
        private const val NOTIF_INTERROTTO = 1002
        private const val CODICE_AZIONI = 100
        private const val EXTRA_PASSO = "com.my.gymbro.extra.PASSO"
        private const val PREFISSO_AZIONE = "com.my.gymbro.action."
        const val ACTION_START = PREFISSO_AZIONE + "TIMER_START"

        private fun azioneDi(comando: ComandoNotifica) = PREFISSO_AZIONE + comando.name

        private fun comandoDa(azione: String?): ComandoNotifica? =
            ComandoNotifica.entries.firstOrNull { azioneDi(it) == azione }

        fun start(context: Context) {
            val i = Intent(context, TimerService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, i)
        }

        /** Toglie l'avviso "allenamento interrotto": è stato ripreso, chiuso o sostituito. */
        fun togliAvvisoInterrotto(context: Context) {
            context.getSystemService(NotificationManager::class.java)?.cancel(NOTIF_INTERROTTO)
        }
    }
}

package com.my.gymbro

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.my.gymbro.data.formattaDistanza
import com.my.gymbro.data.formattaPasso
import com.my.gymbro.ui.CorsaEngine
import com.my.gymbro.ui.gestoreErrori
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Foreground service di tipo "location" per gli allenamenti all'aperto: riceve le posizioni dal GPS
 * anche a schermo spento e le passa a [CorsaEngine]. Si spegne quando la sessione finisce.
 */
class CorsaService : Service(), LocationListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + gestoreErrori("corsa"))
    private var osservaJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var inAscolto = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSA -> CorsaEngine.pausa()
            ACTION_RIPRENDI -> CorsaEngine.riprendi()
        }
        creaCanale()
        val avviato = runCatching {
            startForeground(NOTIF_ID, notifica(CorsaEngine.stato.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        }
        // Senza permesso di posizione Android non concede il servizio: niente da tracciare.
        if (avviato.isFailure || CorsaEngine.stato.value == null) {
            avviato.exceptionOrNull()?.let { Log.w("GymBro", "Servizio corsa non avviato", it) }
            if (avviato.isFailure) CorsaEngine.segnalePerso()
            spegni()
            return START_NOT_STICKY
        }
        ascolta()
        tieniSveglio()
        osserva()
        // La sessione vive in memoria: se Android chiude il processo è persa, inutile riavviare.
        return START_NOT_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun ascolta() {
        if (inAscolto) return
        val permesso = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val lm = getSystemService(LocationManager::class.java) ?: return
        if (!permesso || !lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            CorsaEngine.segnalePerso()
            return
        }
        lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, INTERVALLO_MS, 0f, this, Looper.getMainLooper())
        inAscolto = true
    }

    override fun onLocationChanged(l: Location) {
        CorsaEngine.posizione(
            tempo = l.time.takeIf { it > 0 } ?: System.currentTimeMillis(),
            lat = l.latitude,
            lon = l.longitude,
            precisioneM = if (l.hasAccuracy()) l.accuracy else null,
            altitudine = if (l.hasAltitude()) l.altitude else null,
        )
    }

    override fun onProviderDisabled(provider: String) = CorsaEngine.segnalePerso()
    override fun onProviderEnabled(provider: String) = Unit

    private fun osserva() {
        if (osservaJob != null) return
        osservaJob = scope.launch {
            // Si ripubblica a ogni pausa/ripresa e ogni 50 m: il tempo lo conta il cronometro di Android.
            CorsaEngine.stato
                .map { s -> s?.let { Triple(it.inPausa, (it.distanzaM / 50).roundToInt(), it.segnaleBuono) } to s }
                .distinctUntilChanged { a, b -> a.first == b.first }
                .collect { (_, s) ->
                    if (s == null) spegni()
                    else getSystemService(NotificationManager::class.java).notify(NOTIF_ID, notifica(s))
                }
        }
    }

    private fun notifica(s: CorsaEngine.Stato?): Notification {
        val apri = PendingIntent.getActivity(
            this, 10,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(MainActivity.EXTRA_APRI, MainActivity.APRI_CORSA),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val b = NotificationCompat.Builder(this, CANALE_ID)
            .setSmallIcon(R.drawable.ic_corsa)
            .setContentIntent(apri)
            .setOngoing(true)
            .setSilent(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentTitle((s?.attivita?.label ?: "Allenamento") + if (s?.inPausa == true) " · in pausa" else "")
        if (s == null) return b.build()
        val distanza = s.distanzaM.roundToInt()
        val attivoMs = s.attivoMs()
        val passo = if (distanza >= 100) " · " + formattaPasso((attivoMs / 1000.0 * 1000 / distanza).roundToInt()) + " /km" else ""
        b.setContentText(
            if (!s.segnaleBuono && distanza == 0) "In attesa del GPS…" else formattaDistanza(distanza) + passo
        )
        if (s.inPausa) {
            b.setShowWhen(false)
            b.addAction(0, "Riprendi", azione(ACTION_RIPRENDI))
        } else {
            // Il cronometro parte da "adesso meno il tempo già fatto" e Android lo fa avanzare da solo.
            b.setWhen(System.currentTimeMillis() - attivoMs).setShowWhen(true).setUsesChronometer(true)
            b.addAction(0, "Pausa", azione(ACTION_PAUSA))
        }
        return b.build()
    }

    private fun azione(action: String): PendingIntent = PendingIntent.getService(
        this, action.hashCode(), Intent(this, CorsaService::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun creaCanale() {
        val canale = NotificationChannel(CANALE_ID, "Cardio", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Allenamento all'aperto in corso"
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(canale)
    }

    private fun tieniSveglio() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "GymBro:corsa")
            ?.apply {
                setReferenceCounted(false)
                acquire(6 * 60 * 60 * 1000L) // sicurezza: massimo 6 ore
            }
    }

    private fun spegni() {
        if (inAscolto) getSystemService(LocationManager::class.java)?.removeUpdates(this)
        inAscolto = false
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (inAscolto) getSystemService(LocationManager::class.java)?.removeUpdates(this)
        inAscolto = false
        wakeLock?.let { if (it.isHeld) it.release() }
        osservaJob?.cancel()
        scope.cancel()
    }

    companion object {
        private const val CANALE_ID = "cardio"
        private const val NOTIF_ID = 1101
        private const val INTERVALLO_MS = 2000L
        private const val ACTION_PAUSA = "com.my.gymbro.action.CORSA_PAUSA"
        private const val ACTION_RIPRENDI = "com.my.gymbro.action.CORSA_RIPRENDI"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, CorsaService::class.java))
        }
    }
}

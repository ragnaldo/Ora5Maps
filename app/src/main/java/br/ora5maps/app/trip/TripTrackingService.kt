package br.ora5maps.app.trip

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.Looper
import androidx.core.content.ContextCompat
import br.ora5maps.app.MainActivity
import br.ora5maps.app.Ora5App
import br.ora5maps.app.R
import br.ora5maps.core.geo.LatLng
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Aviso da faixa da viagem quando o GPS não pode ser lido. */
fun trackingWarning(hasLocation: Boolean): String? =
    if (hasLocation) null else "Sem localização: a carga não é acompanhada"

/** Lê o GPS durante a viagem ativa (a cada 5 s / 50 m), mesmo com o Maps na frente. */
class TripTrackingService : Service() {
    companion object {
        private const val CHANNEL = "viagem"
        private const val NOTIF_ID = 58
        private const val INTERVAL_MS = 5_000L
        private const val MIN_METERS = 50f

        fun hasLocation(context: Context) =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

        /** Sem permissão de localização não há o que acompanhar: não inicia. */
        fun start(context: Context) {
            if (!hasLocation(context)) return
            ContextCompat.startForegroundService(context, Intent(context, TripTrackingService::class.java))
        }

        /** Retoma o acompanhamento de uma viagem salva (app reaberto, celular reiniciado). */
        suspend fun resume(context: Context, session: TripSession) {
            session.awaitLoaded()
            if (session.active.value == null) return
            try {
                start(context)
            } catch (e: RuntimeException) {
                // Android pode recusar serviço em primeiro plano vindo do fundo; o app aberto tenta de novo.
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val session get() = (application as Ora5App).container.trip
    private val client by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private var tracking = false

    private val callback = object : LocationCallback() {
        override fun onLocationResult(r: LocationResult) {
            val l = r.lastLocation ?: return
            scope.launch { session.onLocation(LatLng(l.latitude, l.longitude)) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Viagem ativa", NotificationManager.IMPORTANCE_LOW))
        try {
            startForeground(NOTIF_ID, notification("Viagem ativa"), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } catch (e: RuntimeException) {
            stopSelf(); return START_NOT_STICKY
        }
        if (!tracking && hasLocation(this)) {
            try {
                val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, INTERVAL_MS).setMinUpdateDistanceMeters(MIN_METERS).build()
                client.requestLocationUpdates(req, callback, Looper.getMainLooper())
                tracking = true
            } catch (e: SecurityException) {
                stopSelf(); return START_NOT_STICKY
            }
            scope.launch {
                session.awaitLoaded()
                session.active.collect { t ->
                    if (t == null) stopSelf() else nm.notify(NOTIF_ID, notification(activeTripLine(t)))
                }
            }
        }
        // O sistema não recria o serviço sozinho (no fundo ele seria recusado); o app o retoma ao abrir.
        return START_NOT_STICKY
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_trip)
            .setContentTitle("Ora5Maps")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    override fun onDestroy() {
        if (tracking) client.removeLocationUpdates(callback)
        scope.cancel()
        super.onDestroy()
    }
}

package br.ora5maps.app.map

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Looper
import androidx.core.content.ContextCompat
import br.ora5maps.core.geo.LatLng
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/** Posição e rumo (graus, 0 = norte) do GPS. */
data class Fix(val pos: LatLng, val bearingDeg: Float)

interface LocationSource {
    /** `null` = sem permissão ou sem GPS. */
    val fixes: Flow<Fix?>

    /** Chamar depois que o dono responder ao pedido de permissão. */
    fun refreshPermission() {}
}

class FusedLocationSource(private val context: Context) : LocationSource {
    private val granted = MutableStateFlow(hasPermission())

    private fun hasPermission() = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    override fun refreshPermission() { granted.value = hasPermission() }

    @OptIn(ExperimentalCoroutinesApi::class)
    override val fixes: Flow<Fix?> = granted.flatMapLatest { if (it) updates() else flowOf(null) }

    @SuppressLint("MissingPermission")
    private fun updates(): Flow<Fix?> = callbackFlow {
        val client = LocationServices.getFusedLocationProviderClient(context)
        var lastBearing = 0f
        val cb = object : LocationCallback() {
            override fun onLocationResult(r: LocationResult) {
                val l = r.lastLocation ?: return
                if (l.hasBearing()) lastBearing = l.bearing
                trySend(Fix(LatLng(l.latitude, l.longitude), lastBearing))
            }
        }
        val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 2_000).setMinUpdateDistanceMeters(5f).build()
        try {
            client.requestLocationUpdates(req, cb, Looper.getMainLooper())
        } catch (e: SecurityException) {
            trySend(null)
        }
        awaitClose { client.removeLocationUpdates(cb) }
    }
}

package com.tournees.chauffeur

import android.annotation.SuppressLint
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority

/**
 * Foreground service de type "location" : c'est lui qui permet de recevoir les positions
 * écran verrouillé. Il affiche une notification permanente tant qu'il tourne.
 */
class ServiceLocalisation : Service() {

    private lateinit var fused: FusedLocationProviderClient

    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.locations.forEach { loc ->
                PositionsEnAttente.ajouter(
                    PositionGps(loc.latitude, loc.longitude, loc.accuracy.toDouble(), java.time.Instant.ofEpochMilli(loc.time).toString())
                )
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        fused = LocationServices.getFusedLocationProviderClient(this)
        try {
            demarrerAuPremierPlan()
        } catch (e: SecurityException) {
            // Permission de localisation refusée : Android 14+ interdit alors le service de localisation
            stopSelf()
            return
        }
        demarrerLesMisesAJour()
        PositionsEnAttente.definirActif(true)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        fused.removeLocationUpdates(callback)
        PositionsEnAttente.definirActif(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun demarrerAuPremierPlan() {
        val manager = NotificationManagerCompat.from(this)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CANAL, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName("Tournée en cours")
                .build()
        )
        val notification = NotificationCompat.Builder(this, CANAL)
            .setContentTitle("Tournée en cours")
            .setContentText("Ta position est partagée avec ton entreprise pendant la tournée")
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setOngoing(true)
            .build()

        ServiceCompat.startForeground(this, 1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
    }

    @SuppressLint("MissingPermission") // permissions demandées par MainActivity avant le démarrage
    private fun demarrerLesMisesAJour() {
        val requete = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, INTERVALLE_MS)
            .setMinUpdateIntervalMillis(INTERVALLE_MS / 2)
            .build()
        try {
            fused.requestLocationUpdates(requete, callback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            stopSelf()
        }
    }

    private companion object {
        const val CANAL = "suivi_gps"
        const val INTERVALLE_MS = 10_000L
    }
}

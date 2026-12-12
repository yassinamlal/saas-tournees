package com.tournees.gpsproto

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Renseigné par MainActivity au démarrage. */
lateinit var appContext: Context

actual object SuiviGps {

    actual fun demarrer() {
        ContextCompat.startForegroundService(appContext, Intent(appContext, LocationService::class.java))
    }

    actual fun arreter() {
        appContext.stopService(Intent(appContext, LocationService::class.java))
    }
}

actual fun formaterHeure(horodatageMs: Long): String =
    SimpleDateFormat("HH:mm:ss", Locale.FRANCE).format(Date(horodatageMs))

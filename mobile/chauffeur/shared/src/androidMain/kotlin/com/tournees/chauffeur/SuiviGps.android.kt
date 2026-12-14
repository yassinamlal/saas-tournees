package com.tournees.chauffeur

import android.content.Intent
import androidx.core.content.ContextCompat

actual object SuiviGps {

    actual fun demarrer() {
        ContextCompat.startForegroundService(contexteAppli, Intent(contexteAppli, ServiceLocalisation::class.java))
    }

    actual fun arreter() {
        contexteAppli.stopService(Intent(contexteAppli, ServiceLocalisation::class.java))
    }
}

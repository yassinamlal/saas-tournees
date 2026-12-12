package com.tournees.gpsproto

/**
 * Suivi GPS en arrière-plan, implémenté séparément pour Android (foreground service)
 * et pour iOS (CLLocationManager avec mises à jour en arrière-plan).
 */
expect object SuiviGps {
    fun demarrer()
    fun arreter()
}

/** Heure locale au format HH:mm:ss. */
expect fun formaterHeure(horodatageMs: Long): String

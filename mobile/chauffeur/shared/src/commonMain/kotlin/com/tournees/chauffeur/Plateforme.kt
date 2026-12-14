package com.tournees.chauffeur

import androidx.compose.runtime.Composable

/** Suivi GPS en arrière-plan (service au premier plan sur Android, CLLocationManager sur iOS). */
expect object SuiviGps {
    fun demarrer()
    fun arreter()
}

/** Ouvre l'application de navigation du téléphone vers l'adresse. */
expect fun ouvrirNavigation(adresse: String)

/** Instant actuel au format ISO (UTC), pour horodater livraisons, incidents et positions. */
expect fun maintenantIso(): String

/** Heure locale (HH:MM) d'un instant ISO renvoyé par l'API, ou "" s'il est absent. */
expect fun heureLocale(instantIso: String?): String

/**
 * Prise de photo par l'appareil du téléphone. Renvoie une fonction qui ouvre l'appareil ;
 * [quandPrise] reçoit le JPEG (réduit pour l'envoi), ou null si le chauffeur a annulé.
 */
@Composable
expect fun rememberPrisePhoto(quandPrise: (ByteArray?) -> Unit): () -> Unit

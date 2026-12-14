package com.tournees.chauffeur

import kotlinx.serialization.Serializable

/** Tournée du jour telle que renvoyée par GET /api/chauffeurs/moi/tournee-du-jour. */
@Serializable
data class Tournee(
    val id: String,
    val date: String,
    val statut: String,
    val progression: String,
    val arrets: List<Arret>,
)

@Serializable
data class Arret(
    val id: String,
    val rang: Int,
    val clientNom: String,
    val adresse: String,
    val debutCreneau: String? = null,
    val finCreneau: String? = null,
    /** Heure prévue (instant ISO, UTC), calculée par l'optimisation. */
    val eta: String? = null,
    val statut: StatutArret,
    val livreLe: String? = null,
) {
    val termine: Boolean get() = statut == StatutArret.LIVRE || statut == StatutArret.ECHEC || statut == StatutArret.ANNULE
}

@Serializable
enum class StatutArret { PLANIFIE, EN_ROUTE, LIVRE, ECHEC, ANNULE }

/** Types acceptés par POST /api/arrets/{id}/incident, avec leur libellé. */
enum class TypeIncident(val libelle: String) {
    CLIENT_ABSENT("Client absent"),
    REFUS("Livraison refusée"),
    ADRESSE_INTROUVABLE("Adresse introuvable"),
    AUTRE("Autre problème"),
}

@Serializable
data class ValiderLivraison(
    val horodatage: String,
    val photoCle: String? = null,
    val nomReceptionnaire: String? = null,
    val commentaire: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
)

@Serializable
data class DeclarerIncident(val type: String, val commentaire: String? = null, val horodatage: String)

@Serializable
data class PositionGps(
    val latitude: Double,
    val longitude: Double,
    val precisionMetres: Double? = null,
    /** Heure de la mesure, instant ISO (UTC). */
    val horodatage: String,
)

@Serializable
internal data class LotPositions(val positions: List<PositionGps>)

@Serializable
internal data class PhotoEnregistree(val cle: String)

@Serializable
internal data class Probleme(val detail: String? = null)

/** « 08:00:00 » → « 08:00 ». */
fun heureCourte(valeur: String?): String = valeur?.take(5) ?: ""

/** Créneau lisible : « 10:00 – 11:00 », « avant 09:00 », « après 14:00 » ou "". */
fun Arret.creneau(): String = when {
    debutCreneau != null && finCreneau != null -> "${heureCourte(debutCreneau)} – ${heureCourte(finCreneau)}"
    finCreneau != null -> "avant ${heureCourte(finCreneau)}"
    debutCreneau != null -> "après ${heureCourte(debutCreneau)}"
    else -> ""
}

/** Prochain arrêt à faire : le premier, dans l'ordre de la tournée, qui n'est pas terminé. */
fun Tournee.prochainArret(): Arret? = arrets.sortedBy { it.rang }.firstOrNull { !it.termine }

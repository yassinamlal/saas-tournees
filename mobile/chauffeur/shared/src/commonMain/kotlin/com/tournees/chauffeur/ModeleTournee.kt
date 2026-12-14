package com.tournees.chauffeur

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Ce que l'écran affiche. */
data class EtatTournee(
    val chargement: Boolean = false,
    val tournee: Tournee? = null,
    /** true quand le serveur a répondu « pas de tournée aujourd'hui ». */
    val aucuneTournee: Boolean = false,
    /** Arrêt ouvert en détail, ou null pour la liste. */
    val arretOuvertId: String? = null,
    val envoi: Boolean = false,
    val erreur: String? = null,
    val message: String? = null,
) {
    val arretOuvert: Arret? get() = tournee?.arrets?.firstOrNull { it.id == arretOuvertId }
}

/**
 * Logique de l'app chauffeur, indépendante de l'affichage (testée sans téléphone) :
 * chargement de la tournée, livraison avec photo, incident, envoi périodique des positions.
 */
class ModeleTournee(
    private val api: ApiChauffeur,
    private val scope: CoroutineScope,
    private val maintenant: () -> String = ::maintenantIso,
) {
    private val _etat = MutableStateFlow(EtatTournee())
    val etat: StateFlow<EtatTournee> = _etat.asStateFlow()

    private var envoiPositions: Job? = null

    fun charger() {
        scope.launch {
            _etat.update { it.copy(chargement = true, erreur = null) }
            try {
                val tournee = api.tourneeDuJour()
                _etat.update { it.copy(chargement = false, tournee = tournee, aucuneTournee = tournee == null) }
            } catch (e: ErreurApi) {
                _etat.update { it.copy(chargement = false, erreur = e.message) }
            }
        }
    }

    fun ouvrir(arretId: String?) = _etat.update { it.copy(arretOuvertId = arretId, erreur = null, message = null) }

    fun effacerMessages() = _etat.update { it.copy(erreur = null, message = null) }

    /** Étape 1 : envoi de la photo ; étape 2 : validation avec la clé reçue et la dernière position. */
    fun livrer(arret: Arret, photo: ByteArray, nomReceptionnaire: String?, commentaire: String?) {
        executer("Livraison chez ${arret.clientNom} enregistrée") {
            val cle = api.envoyerPhoto(arret.id, photo)
            val position = PositionsEnAttente.derniere.value
            api.livrer(arret.id, ValiderLivraison(
                horodatage = maintenant(),
                photoCle = cle,
                nomReceptionnaire = nomReceptionnaire?.trim()?.ifEmpty { null },
                commentaire = commentaire?.trim()?.ifEmpty { null },
                latitude = position?.latitude,
                longitude = position?.longitude,
            ))
        }
    }

    fun declarerIncident(arret: Arret, type: TypeIncident, commentaire: String?) {
        executer("Incident « ${type.libelle} » signalé pour ${arret.clientNom}") {
            api.declarerIncident(arret.id, DeclarerIncident(type.name, commentaire?.trim()?.ifEmpty { null }, maintenant()))
        }
    }

    /** Lance une action sur un arrêt ; en cas de succès, remplace l'arrêt et revient à la liste. */
    private fun executer(succes: String, action: suspend () -> Arret) {
        if (_etat.value.envoi) return
        scope.launch {
            _etat.update { it.copy(envoi = true, erreur = null, message = null) }
            try {
                val modifie = action()
                _etat.update { e ->
                    e.copy(
                        envoi = false,
                        tournee = e.tournee?.remplacer(modifie),
                        arretOuvertId = null,
                        message = succes,
                    )
                }
            } catch (e: ErreurApi) {
                _etat.update { it.copy(envoi = false, erreur = e.message) }
            }
        }
    }

    /** Démarre le GPS et l'envoi périodique des positions (tant que la tournée est ouverte). */
    fun demarrerSuivi() {
        SuiviGps.demarrer()
        if (envoiPositions?.isActive == true) return
        envoiPositions = scope.launch {
            while (isActive) {
                delay(Config.ENVOI_POSITIONS_MS)
                envoyerPositionsMaintenant()
            }
        }
    }

    suspend fun envoyerPositionsMaintenant() {
        // En cas d'échec (réseau), les positions restent en attente pour le prochain essai
        try {
            PositionsEnAttente.envoyer { lot -> api.envoyerPositions(lot) }
        } catch (_: ErreurApi) {
            // réessayé au prochain envoi
        }
    }

    fun arreterSuivi() {
        SuiviGps.arreter()
        envoiPositions?.cancel()
        envoiPositions = null
        scope.launch { envoyerPositionsMaintenant() }
    }
}

/** Tournée avec l'arrêt mis à jour, et la progression recalculée. */
internal fun Tournee.remplacer(modifie: Arret): Tournee {
    val arrets = arrets.map { if (it.id == modifie.id) modifie else it }
    return copy(arrets = arrets, progression = "${arrets.count { it.termine && it.statut != StatutArret.ANNULE }}/${arrets.size}")
}

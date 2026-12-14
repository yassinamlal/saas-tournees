package com.tournees.chauffeur

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Positions mesurées par le GPS du téléphone, en attente d'envoi au serveur.
 * En cas de coupure réseau, elles s'accumulent et partent au prochain envoi réussi.
 */
object PositionsEnAttente {

    /** Au-delà (≈ 8 h à une position toutes les 10 s), les plus anciennes sont oubliées. */
    const val MAXIMUM = 3_000

    private val attente = ArrayDeque<PositionGps>()

    private val _derniere = MutableStateFlow<PositionGps?>(null)
    /** Dernière position connue, pour la joindre à la preuve de livraison. */
    val derniere: StateFlow<PositionGps?> = _derniere.asStateFlow()

    private val _actif = MutableStateFlow(false)
    val actif: StateFlow<Boolean> = _actif.asStateFlow()

    fun ajouter(position: PositionGps) = synchronise {
        attente.addLast(position)
        while (attente.size > MAXIMUM) attente.removeFirst()
        _derniere.value = position
    }

    fun definirActif(valeur: Boolean) {
        _actif.value = valeur
    }

    val nombre: Int get() = synchronise { attente.size }

    /**
     * Envoie les positions en attente par lots de [taille] ; s'arrête à la première erreur
     * (les positions non envoyées restent en attente).
     */
    suspend fun envoyer(taille: Int = 200, envoi: suspend (List<PositionGps>) -> Unit) {
        while (true) {
            val lot = synchronise { attente.take(taille) }
            if (lot.isEmpty()) return
            envoi(lot)
            synchronise { repeat(lot.size) { if (attente.isNotEmpty()) attente.removeFirst() } }
        }
    }

    fun vider() = synchronise {
        attente.clear()
        _derniere.value = null
    }

    private val verrou = Any()
    private inline fun <T> synchronise(bloc: () -> T): T = verrouiller(verrou, bloc)
}

/** Exclusion mutuelle entre le thread du GPS et celui des envois. */
internal expect inline fun <T> verrouiller(verrou: Any, bloc: () -> T): T

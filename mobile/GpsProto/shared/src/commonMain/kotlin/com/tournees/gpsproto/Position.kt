package com.tournees.gpsproto

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class Position(
    val latitude: Double,
    val longitude: Double,
    val precisionMetres: Float,
    val horodatageMs: Long,
)

/**
 * Positions reçues pendant la session, partagées entre le suivi GPS (Android ou iOS) et l'écran.
 * En mémoire seulement : si le système tue l'app, la liste repart de zéro, ce qui est en soi un résultat de test.
 */
object PositionStore {

    private val _positions = MutableStateFlow<List<Position>>(emptyList())
    val positions: StateFlow<List<Position>> = _positions.asStateFlow()

    private val _actif = MutableStateFlow(false)
    val actif: StateFlow<Boolean> = _actif.asStateFlow()

    fun ajouter(position: Position) = _positions.update { it + position }

    fun definirActif(valeur: Boolean) {
        _actif.value = valeur
    }

    fun vider() {
        _positions.value = emptyList()
    }
}

/** Plus grand écart, en secondes, entre deux positions consécutives : l'indicateur clé du test. */
fun List<Position>.plusGrandTrouSecondes(): Long =
    zipWithNext { a, b -> (b.horodatageMs - a.horodatageMs) / 1000 }.maxOrNull() ?: 0

fun List<Position>.dureeMinutes(): Long =
    if (size < 2) 0 else (last().horodatageMs - first().horodatageMs) / 60_000

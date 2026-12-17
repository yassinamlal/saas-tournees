package com.tournees.chauffeur

/**
 * Adresses du serveur, choisies à la compilation (-Penvironnement=local|staging|production) :
 * voir mobile/chauffeur/environnements/ et la tâche genererEnvironnement de shared/build.gradle.kts.
 *
 * En local, le téléphone (ou l'émulateur) joint le PC par « adb reverse » (voir README) :
 * localhost désigne alors le PC, et le jeton Keycloak porte le même émetteur
 * (http://localhost:8081/realms/tournees) que celui attendu par le backend.
 */
object Config {
    const val ENVIRONNEMENT = Environnement.NOM
    const val API = Environnement.API
    const val KEYCLOAK = Environnement.KEYCLOAK
    const val CLIENT_ID = "app-chauffeur"
    const val REDIRECTION = "com.tournees.chauffeur:/oauth2redirect"

    /** Les positions GPS sont envoyées par lots, à cet intervalle. */
    const val ENVOI_POSITIONS_MS = 30_000L
}

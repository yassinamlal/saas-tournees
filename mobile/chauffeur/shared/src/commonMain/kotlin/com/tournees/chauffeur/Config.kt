package com.tournees.chauffeur

/**
 * Adresses du serveur. En développement, le téléphone (ou l'émulateur) joint le PC par
 * « adb reverse » (voir README) : localhost désigne alors le PC, et le jeton Keycloak porte
 * le même émetteur (http://localhost:8081/realms/tournees) que celui attendu par le backend.
 */
object Config {
    const val API = "http://localhost:8080"
    const val KEYCLOAK = "http://localhost:8081/realms/tournees"
    const val CLIENT_ID = "app-chauffeur"
    const val REDIRECTION = "com.tournees.chauffeur:/oauth2redirect"

    /** Les positions GPS sont envoyées par lots, à cet intervalle. */
    const val ENVOI_POSITIONS_MS = 30_000L
}

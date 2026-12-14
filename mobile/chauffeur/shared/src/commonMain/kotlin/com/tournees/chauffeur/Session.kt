package com.tournees.chauffeur

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.types.CodeChallengeMethod
import org.publicvalue.multiplatform.oidc.types.remote.AccessTokenResponse
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Connexion Keycloak (code + PKCE, dans un onglet de navigateur) et jetons en mémoire.
 * Les sessions de navigateur sont éphémères : après « Se déconnecter », la connexion suivante
 * redemande l'identifiant, ce qu'on veut sur un téléphone partagé entre chauffeurs.
 */
class Session(private val fabrique: CodeAuthFlowFactory) {

    private val client = OpenIdConnectClient(discoveryUri = "${Config.KEYCLOAK}/.well-known/openid-configuration") {
        clientId = Config.CLIENT_ID
        scope = "openid profile"
        codeChallengeMethod = CodeChallengeMethod.S256
        redirectUri = Config.REDIRECTION
    }

    private val verrou = Mutex()
    private var jetons: AccessTokenResponse? = null

    val connecte: Boolean get() = jetons != null

    /** Nom affiché (claim « name » du jeton d'identité), ou null. */
    var nom: String? = null
        private set

    suspend fun connecter() {
        val reponse = fabrique.createAuthFlow(client).getAccessToken()
        verrou.withLock {
            jetons = reponse
            nom = reponse.id_token?.let(::nomDuJeton)
        }
    }

    fun deconnecter() {
        jetons = null
        nom = null
    }

    /** Jeton d'accès valide, rafraîchi s'il expire dans moins de 30 s. */
    @OptIn(ExperimentalTime::class)
    suspend fun jetonAcces(): String = verrou.withLock {
        val actuels = jetons ?: throw ErreurApi(401, "Session expirée : reconnecte-toi")
        val expireA = actuels.received_at + (actuels.expires_in ?: 300)
        if (expireA - Clock.System.now().epochSeconds > 30) {
            return actuels.access_token
        }
        val rafraichissement = actuels.refresh_token ?: throw ErreurApi(401, "Session expirée : reconnecte-toi")
        val nouveaux = try {
            client.refreshToken(rafraichissement)
        } catch (e: Exception) {
            jetons = null
            throw ErreurApi(401, "Session expirée : reconnecte-toi")
        }
        // Keycloak ne renvoie pas toujours un nouveau jeton de rafraîchissement
        jetons = nouveaux.copy(refresh_token = nouveaux.refresh_token ?: rafraichissement)
        nouveaux.access_token
    }
}

/** Lit le claim « name » (ou « preferred_username ») d'un JWT, sans vérifier sa signature. */
internal fun nomDuJeton(jwt: String): String? {
    val charge = jwt.split('.').getOrNull(1) ?: return null
    val texte = runCatching { decoderBase64Url(charge) }.getOrNull() ?: return null
    val objet = runCatching { kotlinx.serialization.json.Json.parseToJsonElement(texte) }.getOrNull() ?: return null
    val champs = (objet as? kotlinx.serialization.json.JsonObject) ?: return null
    return listOf("name", "preferred_username").firstNotNullOfOrNull { cle ->
        (champs[cle] as? kotlinx.serialization.json.JsonPrimitive)?.content
    }
}

@OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)
internal fun decoderBase64Url(valeur: String): String {
    val complete = valeur.replace('-', '+').replace('_', '/').let { it + "=".repeat((4 - it.length % 4) % 4) }
    return kotlin.io.encoding.Base64.decode(complete).decodeToString()
}

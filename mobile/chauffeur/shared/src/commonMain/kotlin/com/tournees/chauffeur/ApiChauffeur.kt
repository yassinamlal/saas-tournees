package com.tournees.chauffeur

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/** Erreur lisible par le chauffeur, avec le code HTTP (0 si le serveur est injoignable). */
class ErreurApi(val statut: Int, message: String) : Exception(message)

/**
 * Appels au backend pour le chauffeur connecté. [jeton] fournit un jeton d'accès valide
 * (rafraîchi si besoin) à chaque appel.
 */
class ApiChauffeur(
    private val jeton: suspend () -> String,
    moteur: HttpClient? = null,
    private val base: String = Config.API,
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val http: HttpClient = (moteur ?: HttpClient()).config {
        install(ContentNegotiation) { json(json) }
        expectSuccess = false
    }

    /** null s'il n'y a pas de tournée aujourd'hui. */
    suspend fun tourneeDuJour(): Tournee? = appel {
        val reponse = http.get("$base/api/chauffeurs/moi/tournee-du-jour") { bearerAuth(jeton()) }
        if (reponse.status == HttpStatusCode.NotFound) null else verifier(reponse).body<Tournee>()
    }

    /** Envoie la photo de la livraison ; renvoie la clé à citer dans [livrer]. */
    suspend fun envoyerPhoto(arretId: String, jpeg: ByteArray): String = appel {
        val reponse = http.post("$base/api/arrets/$arretId/photo") {
            bearerAuth(jeton())
            setBody(MultiPartFormDataContent(formData {
                append("fichier", jpeg, Headers.build {
                    append(HttpHeaders.ContentType, "image/jpeg")
                    append(HttpHeaders.ContentDisposition, "filename=\"livraison.jpg\"")
                })
            }))
        }
        verifier(reponse).body<PhotoEnregistree>().cle
    }

    suspend fun livrer(arretId: String, preuve: ValiderLivraison): Arret = appel {
        verifier(http.post("$base/api/arrets/$arretId/livrer") {
            bearerAuth(jeton())
            contentType(ContentType.Application.Json)
            setBody(preuve)
        }).body()
    }

    suspend fun declarerIncident(arretId: String, incident: DeclarerIncident): Arret = appel {
        verifier(http.post("$base/api/arrets/$arretId/incident") {
            bearerAuth(jeton())
            contentType(ContentType.Application.Json)
            setBody(incident)
        }).body()
    }

    suspend fun envoyerPositions(positions: List<PositionGps>) = appel {
        verifier(http.post("$base/api/chauffeurs/moi/positions") {
            bearerAuth(jeton())
            contentType(ContentType.Application.Json)
            setBody(LotPositions(positions))
        })
        Unit
    }

    private suspend fun verifier(reponse: HttpResponse): HttpResponse {
        if (reponse.status.isSuccess()) return reponse
        val detail = runCatching { json.decodeFromString<Probleme>(reponse.bodyAsText()).detail }.getOrNull()
        throw ErreurApi(reponse.status.value, detail ?: messagePour(reponse.status.value))
    }

    /** Toute erreur réseau devient une [ErreurApi] au message compréhensible. */
    private suspend fun <T> appel(bloc: suspend () -> T): T = try {
        bloc()
    } catch (e: ErreurApi) {
        throw e
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        throw ErreurApi(0, "Pas de connexion au serveur : vérifie le réseau et réessaie")
    }

    companion object {
        fun messagePour(statut: Int): String = when (statut) {
            401 -> "Session expirée : reconnecte-toi"
            403 -> "Ce compte n'est pas un compte chauffeur"
            404 -> "Introuvable : la tournée a peut-être changé, actualise"
            409 -> "Cet arrêt est déjà terminé"
            else -> "Erreur du serveur ($statut), réessaie"
        }
    }
}

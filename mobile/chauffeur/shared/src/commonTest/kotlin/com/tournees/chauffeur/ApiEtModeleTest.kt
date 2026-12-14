package com.tournees.chauffeur

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val TOURNEE = """
    {"id": "t1", "date": "2026-12-13", "chauffeurId": "c1", "vehiculeId": null, "statut": "PUBLIEE",
     "progression": "0/2", "arrets": [
       {"id": "a2", "rang": 2, "commandeId": "k2", "clientNom": "Brasserie", "adresse": "30 cours Gambetta, Lyon",
        "debutCreneau": "13:00:00", "finCreneau": "14:00:00", "eta": "2026-12-13T12:00:00Z", "statut": "PLANIFIE", "livreLe": null},
       {"id": "a1", "rang": 1, "commandeId": "k1", "clientNom": "Café", "adresse": "5 place des Terreaux, Lyon",
        "debutCreneau": null, "finCreneau": "09:00:00", "eta": "2026-12-13T07:05:00Z", "statut": "PLANIFIE", "livreLe": null}
     ]}
""".trimIndent()

private fun arretJson(id: String, statut: String) = """
    {"id": "$id", "rang": 1, "commandeId": "k1", "clientNom": "Café", "adresse": "5 place des Terreaux, Lyon",
     "statut": "$statut", "livreLe": null}
""".trimIndent()

private val JSON = headersOf(HttpHeaders.ContentType, "application/json")

/** Serveur simulé : chaque requête reçue est notée, la réponse vient de [repondre]. */
private class Serveur(val repondre: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) {
    val requetes = mutableListOf<HttpRequestData>()
    val api = ApiChauffeur(jeton = { "jeton-test" }, moteur = HttpClient(MockEngine { requete ->
        requetes += requete
        repondre(requete)
    }), base = "http://serveur")
}

/** Attend (en temps réel : le serveur simulé répond sur un autre thread) que l'état vérifie [condition]. */
private suspend fun ModeleTournee.attendre(condition: (EtatTournee) -> Boolean): EtatTournee =
    withContext(Dispatchers.Default) { withTimeout(5_000) { etat.first(condition) } }

private fun nouveauModele(serveur: Serveur) =
    ModeleTournee(serveur.api, CoroutineScope(SupervisorJob() + Dispatchers.Default), maintenant = { "2026-12-13T07:06:00Z" })

private fun corps(requete: HttpRequestData): String =
    (requete.body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString() ?: ""

class ApiEtModeleTest {

    @AfterTest
    fun nettoyer() = PositionsEnAttente.vider()

    @Test
    fun laTourneeDuJourEstLueAvecLeJeton() = runTest {
        val serveur = Serveur { respond(TOURNEE, HttpStatusCode.OK, JSON) }
        val tournee = serveur.api.tourneeDuJour()!!

        assertEquals("Bearer jeton-test", serveur.requetes.single().headers[HttpHeaders.Authorization])
        assertEquals("Café", tournee.prochainArret()?.clientNom)
        assertEquals("avant 09:00", tournee.arrets.first { it.id == "a1" }.creneau())
        assertEquals("13:00 – 14:00", tournee.arrets.first { it.id == "a2" }.creneau())
    }

    @Test
    fun pasDeTourneeAujourdhui() = runTest {
        val serveur = Serveur { respond("""{"detail": "Aucune tournée aujourd'hui"}""", HttpStatusCode.NotFound, JSON) }
        assertNull(serveur.api.tourneeDuJour())
    }

    @Test
    fun leMessageDuServeurEstMontreAuChauffeur() = runTest {
        val serveur = Serveur { respond("""{"detail": "Cet arrêt est déjà terminé"}""", HttpStatusCode.Conflict, JSON) }
        val erreur = assertFailsWith<ErreurApi> {
            serveur.api.declarerIncident("a1", DeclarerIncident("REFUS", null, "2026-12-13T08:00:00Z"))
        }
        assertEquals(409, erreur.statut)
        assertEquals("Cet arrêt est déjà terminé", erreur.message)
    }

    @Test
    fun serveurInjoignable() = runTest {
        val serveur = Serveur { throw IllegalStateException("réseau coupé") }
        val erreur = assertFailsWith<ErreurApi> { serveur.api.tourneeDuJour() }
        assertEquals(0, erreur.statut)
        assertTrue(erreur.message!!.startsWith("Pas de connexion au serveur"))
    }

    @Test
    fun livrerEnvoieLaPhotoPuisValideAvecSaCleEtLaPosition() = runTest {
        val serveur = Serveur { requete ->
            when {
                requete.url.encodedPath.endsWith("/photo") -> respond("""{"cle": "t/a1/p.jpg"}""", HttpStatusCode.Created, JSON)
                requete.url.encodedPath.endsWith("/livrer") -> respond(arretJson("a1", "LIVRE"), HttpStatusCode.OK, JSON)
                else -> respond(TOURNEE, HttpStatusCode.OK, JSON)
            }
        }
        PositionsEnAttente.ajouter(PositionGps(45.7676, 4.8344, 8.0, "2026-12-13T07:04:00Z"))
        val modele = nouveauModele(serveur)
        modele.charger()
        val arret = modele.attendre { it.tournee != null }.tournee!!.arrets.first { it.id == "a1" }
        modele.ouvrir("a1")

        modele.livrer(arret, byteArrayOf(1, 2, 3), nomReceptionnaire = "  Paul ", commentaire = "")
        modele.attendre { it.message != null || it.erreur != null }

        val chemins = serveur.requetes.map { it.url.encodedPath }
        assertEquals(listOf("/api/chauffeurs/moi/tournee-du-jour", "/api/arrets/a1/photo", "/api/arrets/a1/livrer"), chemins)
        val preuve = corps(serveur.requetes.last())
        assertTrue(""""photoCle":"t/a1/p.jpg"""" in preuve, preuve)
        assertTrue(""""nomReceptionnaire":"Paul"""" in preuve, preuve)
        assertTrue(""""latitude":45.7676""" in preuve, preuve)
        assertTrue(""""horodatage":"2026-12-13T07:06:00Z"""" in preuve, preuve)
        assertTrue("commentaire" !in preuve, "un commentaire vide n'est pas envoyé : $preuve")

        val etat = modele.etat.value
        assertNull(etat.erreur)
        assertEquals(StatutArret.LIVRE, etat.tournee!!.arrets.first { it.id == "a1" }.statut)
        assertEquals("1/2", etat.tournee!!.progression)
        assertNull(etat.arretOuvertId, "retour à la liste après la livraison")
        assertEquals("Livraison chez Café enregistrée", etat.message)
        assertEquals("Brasserie", etat.tournee!!.prochainArret()?.clientNom)
    }

    @Test
    fun unEchecDeLivraisonLaisseLArretOuvertAvecLErreur() = runTest {
        val serveur = Serveur { requete ->
            if (requete.url.encodedPath.endsWith("/photo")) {
                respond("""{"detail": "Stockage des photos indisponible, réessaie dans un instant"}""",
                    HttpStatusCode.ServiceUnavailable, JSON)
            } else respond(TOURNEE, HttpStatusCode.OK, JSON)
        }
        val modele = nouveauModele(serveur)
        modele.charger()
        modele.attendre { it.tournee != null }
        modele.ouvrir("a1")

        modele.livrer(modele.etat.value.arretOuvert!!, byteArrayOf(1), null, null)
        modele.attendre { it.erreur != null }

        val etat = modele.etat.value
        assertEquals("a1", etat.arretOuvertId)
        assertEquals("Stockage des photos indisponible, réessaie dans un instant", etat.erreur)
        assertEquals(StatutArret.PLANIFIE, etat.arretOuvert!!.statut)
        assertTrue(serveur.requetes.none { it.url.encodedPath.endsWith("/livrer") })
    }

    @Test
    fun lesPositionsPartentParLotsEtRestentEnAttenteSiLeReseauTombe() = runTest {
        repeat(250) { i -> PositionsEnAttente.ajouter(PositionGps(45.0, 4.0, null, "2026-12-13T07:00:${i % 60}Z")) }
        var reseauOk = false
        val serveur = Serveur {
            if (reseauOk) respond("", HttpStatusCode.NoContent) else throw IllegalStateException("hors ligne")
        }
        val modele = ModeleTournee(serveur.api, this)

        modele.envoyerPositionsMaintenant()
        assertEquals(250, PositionsEnAttente.nombre, "rien n'est perdu hors ligne")

        reseauOk = true
        modele.envoyerPositionsMaintenant()
        assertEquals(0, PositionsEnAttente.nombre)
        val lots = serveur.requetes.filter { it.url.encodedPath == "/api/chauffeurs/moi/positions" }
        assertEquals(3, lots.size, "1 essai échoué puis 2 lots (200 + 50)")
    }

    @Test
    fun leNomDuChauffeurEstLuDansLeJetonDIdentite() {
        // {"name":"Karim Démo","preferred_username":"chauffeur@demo.fr"}
        val charge = "eyJuYW1lIjoiS2FyaW0gRMOpbW8iLCJwcmVmZXJyZWRfdXNlcm5hbWUiOiJjaGF1ZmZldXJAZGVtby5mciJ9"
        assertEquals("Karim Démo", nomDuJeton("entete.$charge.signature"))
        assertNull(nomDuJeton("pas-un-jwt"))
    }
}

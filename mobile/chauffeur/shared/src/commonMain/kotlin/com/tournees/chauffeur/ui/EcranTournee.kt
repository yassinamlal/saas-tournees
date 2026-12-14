package com.tournees.chauffeur.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tournees.chauffeur.Arret
import com.tournees.chauffeur.ModeleTournee
import com.tournees.chauffeur.PositionsEnAttente
import com.tournees.chauffeur.StatutArret
import com.tournees.chauffeur.creneau
import com.tournees.chauffeur.heureLocale
import com.tournees.chauffeur.prochainArret

@Composable
fun EcranTournee(modele: ModeleTournee, nomChauffeur: String?, seDeconnecter: () -> Unit) {
    val etat by modele.etat.collectAsState()
    val gpsActif by PositionsEnAttente.actif.collectAsState()

    LaunchedEffect(Unit) { modele.charger() }
    // Le suivi GPS tourne tant qu'il reste des arrêts à faire
    val resteAFaire = etat.tournee?.prochainArret() != null
    LaunchedEffect(resteAFaire) { if (resteAFaire) modele.demarrerSuivi() else modele.arreterSuivi() }

    val ouvert = etat.arretOuvert
    if (ouvert != null) {
        EcranArret(arret = ouvert, etat = etat, modele = modele)
        return
    }

    Column(Modifier.fillMaxSize().safeContentPadding().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Ma tournée", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                nomChauffeur?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            TextButton(onClick = seDeconnecter) { Text("Se déconnecter") }
        }

        etat.tournee?.let { t ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${t.progression} arrêts terminés", fontWeight = FontWeight.Bold)
                Box(Modifier.size(10.dp).background(if (gpsActif) Succes else Color.Gray, CircleShape))
                Text(if (gpsActif) "Position partagée" else "Position non partagée", style = MaterialTheme.typography.bodySmall)
            }
        }
        etat.message?.let { Bandeau(it, Succes) }
        etat.erreur?.let { Bandeau(it, Erreur) }

        when {
            etat.chargement && etat.tournee == null -> Centre { CircularProgressIndicator() }
            etat.aucuneTournee -> Centre {
                Text("Pas de tournée pour toi aujourd'hui.", textAlign = TextAlign.Center)
                OutlinedButton(onClick = modele::charger) { Text("Actualiser") }
            }
            etat.tournee != null -> {
                val tournee = etat.tournee!!
                val prochain = tournee.prochainArret()
                LazyColumn(
                    modifier = Modifier.weight(1f).padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(tournee.arrets.sortedBy { it.rang }, key = { it.id }) { arret ->
                        CarteArret(arret, prochain = arret.id == prochain?.id) { modele.ouvrir(arret.id) }
                    }
                    item {
                        OutlinedButton(onClick = modele::charger, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                            Text(if (etat.chargement) "Actualisation…" else "Actualiser")
                        }
                    }
                }
                if (prochain == null) {
                    Bandeau("Tournée terminée, merci ! Pense à rentrer au dépôt.", Succes)
                }
            }
        }
    }
}

@Composable
private fun CarteArret(arret: Arret, prochain: Boolean, ouvrir: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = ouvrir),
        colors = CardDefaults.cardColors(
            containerColor = when {
                prochain -> Color(0xFFE7EEFC)
                arret.termine -> Color(0xFFF3F4F6)
                else -> Color.White
            },
        ),
        border = if (prochain) androidx.compose.foundation.BorderStroke(2.dp, Principal) else null,
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Text(
                arret.rang.toString(),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.width(32.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    val heure = heureLocale(arret.eta)
                    if (heure.isNotEmpty()) Text(heure, fontWeight = FontWeight.Bold)
                    Text(arret.clientNom, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                }
                Text(arret.adresse, style = MaterialTheme.typography.bodyMedium)
                val creneau = arret.creneau()
                if (creneau.isNotEmpty()) Text("Créneau : $creneau", style = MaterialTheme.typography.bodySmall)
                if (prochain) Text("Prochain arrêt", color = Principal, style = MaterialTheme.typography.labelMedium)
            }
            Pastille(arret.statut)
        }
    }
}

@Composable
internal fun Pastille(statut: StatutArret) {
    val (texte, couleur) = when (statut) {
        StatutArret.PLANIFIE -> "À faire" to Color.Gray
        StatutArret.EN_ROUTE -> "En route" to Principal
        StatutArret.LIVRE -> "Livré" to Succes
        StatutArret.ECHEC -> "Échec" to Erreur
        StatutArret.ANNULE -> "Annulé" to Color.Gray
    }
    Text(
        texte,
        color = Color.White,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.background(couleur, RoundedCornerShape(12.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
internal fun Bandeau(texte: String, couleur: Color) {
    Text(
        texte,
        color = couleur,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
            .background(couleur.copy(alpha = 0.1f), RoundedCornerShape(8.dp)).padding(10.dp),
    )
}

@Composable
private fun Centre(contenu: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { contenu() }
}

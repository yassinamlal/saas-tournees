package com.tournees.chauffeur.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tournees.chauffeur.Arret
import com.tournees.chauffeur.EtatTournee
import com.tournees.chauffeur.ModeleTournee
import com.tournees.chauffeur.TypeIncident
import com.tournees.chauffeur.creneau
import com.tournees.chauffeur.heureLocale
import com.tournees.chauffeur.ouvrirNavigation
import com.tournees.chauffeur.rememberPrisePhoto

private enum class Mode { DETAIL, LIVRAISON, INCIDENT }

@Composable
fun EcranArret(arret: Arret, etat: EtatTournee, modele: ModeleTournee) {
    var mode by remember(arret.id) { mutableStateOf(Mode.DETAIL) }
    var photo by remember(arret.id) { mutableStateOf<ByteArray?>(null) }
    var receptionnaire by remember(arret.id) { mutableStateOf("") }
    var commentaire by remember(arret.id) { mutableStateOf("") }
    var typeIncident by remember(arret.id) { mutableStateOf<TypeIncident?>(null) }

    val prendrePhoto = rememberPrisePhoto { prise ->
        if (prise != null) {
            photo = prise
            mode = Mode.LIVRAISON
        }
    }

    Column(
        Modifier.fillMaxSize().safeContentPadding().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = { if (mode == Mode.DETAIL) modele.ouvrir(null) else mode = Mode.DETAIL }, enabled = !etat.envoi) {
            Text("← Retour")
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Arrêt ${arret.rang}", style = MaterialTheme.typography.titleMedium)
            Pastille(arret.statut)
        }
        Text(arret.clientNom, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(arret.adresse, style = MaterialTheme.typography.bodyLarge)
        val heure = heureLocale(arret.eta)
        if (heure.isNotEmpty()) Text("Heure prévue : $heure")
        val creneau = arret.creneau()
        if (creneau.isNotEmpty()) Text("Créneau du client : $creneau", fontWeight = FontWeight.SemiBold)

        etat.erreur?.let { Bandeau(it, Erreur) }

        when {
            arret.termine -> Bandeau("Cet arrêt est terminé.", Succes)

            mode == Mode.DETAIL -> {
                GrosBouton("Y aller", onClick = { ouvrirNavigation(arret.adresse) }, secondaire = true)
                GrosBouton("Livré : prendre la photo", onClick = prendrePhoto)
                GrosBouton("Signaler un problème", onClick = { mode = Mode.INCIDENT }, couleur = Attention)
            }

            mode == Mode.LIVRAISON -> {
                Text("Photo prise (${(photo?.size ?: 0) / 1024} ko)", color = Succes, fontWeight = FontWeight.SemiBold)
                OutlinedButton(onClick = prendrePhoto, enabled = !etat.envoi) { Text("Reprendre la photo") }
                OutlinedTextField(
                    value = receptionnaire,
                    onValueChange = { receptionnaire = it },
                    label = { Text("Nom de la personne qui a reçu (facultatif)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = commentaire,
                    onValueChange = { commentaire = it },
                    label = { Text("Commentaire (facultatif)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                GrosBouton(
                    if (etat.envoi) "Envoi…" else "Valider la livraison",
                    enabled = !etat.envoi && photo != null,
                    couleur = Succes,
                    onClick = { photo?.let { modele.livrer(arret, it, receptionnaire, commentaire) } },
                )
            }

            mode == Mode.INCIDENT -> {
                Text("Quel est le problème ?", fontWeight = FontWeight.SemiBold)
                TypeIncident.entries.forEach { type ->
                    Row(
                        Modifier.fillMaxWidth().selectable(selected = typeIncident == type, onClick = { typeIncident = type })
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = typeIncident == type, onClick = { typeIncident = type })
                        Text(type.libelle)
                    }
                }
                OutlinedTextField(
                    value = commentaire,
                    onValueChange = { commentaire = it },
                    label = { Text("Précisions (facultatif)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                GrosBouton(
                    if (etat.envoi) "Envoi…" else "Envoyer",
                    enabled = !etat.envoi && typeIncident != null,
                    couleur = Erreur,
                    onClick = { typeIncident?.let { modele.declarerIncident(arret, it, commentaire) } },
                )
            }
        }
    }
}

@Composable
private fun GrosBouton(
    texte: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    couleur: androidx.compose.ui.graphics.Color = Principal,
    secondaire: Boolean = false,
) {
    val modifier = Modifier.fillMaxWidth().height(60.dp)
    if (secondaire) {
        OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier) { Text(texte, fontSize = 18.sp) }
    } else {
        Button(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            colors = ButtonDefaults.buttonColors(containerColor = couleur),
        ) { Text(texte, fontSize = 18.sp) }
    }
}

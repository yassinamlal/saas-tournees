package com.tournees.chauffeur.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tournees.chauffeur.ApiChauffeur
import com.tournees.chauffeur.ModeleTournee
import com.tournees.chauffeur.Session
import kotlinx.coroutines.launch
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlowFactory

/** Couleurs du back-office, pour que les deux applications se ressemblent. */
internal val Principal = Color(0xFF2563EB)
internal val Succes = Color(0xFF15803D)
internal val Erreur = Color(0xFFB91C1C)
internal val Attention = Color(0xFFB45309)

@Composable
fun App(fabriqueAuth: CodeAuthFlowFactory) {
    MaterialTheme(colorScheme = lightColorScheme(primary = Principal, error = Erreur)) {
        val scope = rememberCoroutineScope()
        val session = remember { Session(fabriqueAuth) }
        var connecte by remember { mutableStateOf(session.connecte) }
        var connexionEnCours by remember { mutableStateOf(false) }
        var erreur by remember { mutableStateOf<String?>(null) }

        if (connecte) {
            val modele = remember(session) {
                ModeleTournee(ApiChauffeur(jeton = { session.jetonAcces() }), scope)
            }
            EcranTournee(
                modele = modele,
                nomChauffeur = session.nom,
                seDeconnecter = {
                    modele.arreterSuivi()
                    session.deconnecter()
                    connecte = false
                },
            )
        } else {
            EcranConnexion(
                enCours = connexionEnCours,
                erreur = erreur,
                seConnecter = {
                    scope.launch {
                        connexionEnCours = true
                        erreur = null
                        try {
                            session.connecter()
                            connecte = true
                        } catch (e: Exception) {
                            erreur = "Connexion impossible : vérifie ton identifiant et le réseau, puis réessaie"
                        }
                        connexionEnCours = false
                    }
                },
            )
        }
    }
}

@Composable
private fun EcranConnexion(enCours: Boolean, erreur: String?, seConnecter: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().safeContentPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Tournées", style = MaterialTheme.typography.headlineLarge, color = Principal)
        Text(
            "Connecte-toi avec le compte chauffeur fourni par ton entreprise.",
            textAlign = TextAlign.Center,
        )
        if (enCours) {
            CircularProgressIndicator()
        } else {
            Button(onClick = seConnecter, modifier = Modifier.fillMaxWidth().height(64.dp)) {
                Text("Se connecter", fontSize = 20.sp)
            }
        }
        erreur?.let { Text(it, color = Erreur, textAlign = TextAlign.Center) }
    }
}

package com.tournees.gpsproto

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.pow
import kotlin.math.round

@Composable
fun App() {
    MaterialTheme {
        val positions by PositionStore.positions.collectAsState()
        val actif by PositionStore.actif.collectAsState()
        val trou = positions.plusGrandTrouSecondes()

        Column(
            modifier = Modifier.fillMaxSize().safeContentPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Prototype GPS", style = MaterialTheme.typography.headlineSmall)

            Button(
                onClick = { if (actif) SuiviGps.arreter() else SuiviGps.demarrer() },
                modifier = Modifier.fillMaxWidth().height(72.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (actif) Color(0xFFC62828) else Color(0xFF2E7D32),
                ),
            ) {
                Text(if (actif) "Arrêter" else "Démarrer", fontSize = 22.sp)
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Ligne("Suivi", if (actif) "actif" else "arrêté")
                    Ligne("Positions reçues", positions.size.toString())
                    Ligne("Durée", "${positions.dureeMinutes()} min")
                    Ligne("Plus grand trou", "$trou s", alerte = trou > 60)
                    positions.lastOrNull()?.let {
                        Ligne("Dernière position", "${formaterHeure(it.horodatageMs)} (±${it.precisionMetres.toInt()} m)")
                    }
                }
            }

            Text(
                "Intervalle demandé : 10 s. Un trou de plus de 60 s signifie que le système a suspendu le suivi.",
                style = MaterialTheme.typography.bodySmall,
            )

            OutlinedButton(onClick = { PositionStore.vider() }, enabled = !actif) {
                Text("Effacer")
            }

            HorizontalDivider()

            LazyColumn(modifier = Modifier.fillMaxWidth()) {
                items(positions.asReversed()) { p ->
                    Text(
                        "${formaterHeure(p.horodatageMs)}   ${p.latitude.arrondi(5)}, ${p.longitude.arrondi(5)}   ±${p.precisionMetres.toInt()} m",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Ligne(libelle: String, valeur: String, alerte: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(libelle)
        Spacer(Modifier.padding(horizontal = 8.dp))
        Text(
            valeur,
            fontWeight = FontWeight.Bold,
            color = if (alerte) Color(0xFFC62828) else Color.Unspecified,
        )
    }
}

private fun Double.arrondi(decimales: Int): String {
    val facteur = 10.0.pow(decimales)
    return (round(this * facteur) / facteur).toString()
}

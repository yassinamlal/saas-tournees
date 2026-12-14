package com.tournees.chauffeur.android

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import com.tournees.chauffeur.contexteAppli
import com.tournees.chauffeur.ui.App
import org.publicvalue.multiplatform.oidc.appsupport.AndroidCodeAuthFlowFactory

class MainActivity : ComponentActivity() {

    /** Connexion Keycloak dans un onglet Chrome ; session éphémère (téléphone partagé). */
    private val fabriqueAuth = AndroidCodeAuthFlowFactory(ephemeralSession = true)

    private val demandePermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        contexteAppli = applicationContext
        fabriqueAuth.registerActivity(this)

        // « Pendant l'utilisation » suffit : le service de localisation au premier plan, démarré
        // depuis l'app, continue à recevoir les positions écran verrouillé.
        demandePermissions.launch(buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray())

        setContent { App(fabriqueAuth) }
    }
}

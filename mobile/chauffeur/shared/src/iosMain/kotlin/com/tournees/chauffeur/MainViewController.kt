package com.tournees.chauffeur

import androidx.compose.ui.window.ComposeUIViewController
import com.tournees.chauffeur.ui.App
import org.publicvalue.multiplatform.oidc.appsupport.IosCodeAuthFlowFactory

/** Connexion Keycloak dans une session de navigateur éphémère (téléphone partagé). */
private val fabriqueAuth = IosCodeAuthFlowFactory(ephemeralBrowserSession = true)

fun MainViewController() = ComposeUIViewController { App(fabriqueAuth) }

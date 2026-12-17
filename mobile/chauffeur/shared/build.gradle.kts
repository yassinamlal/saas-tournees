import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

/**
 * Adresses du serveur choisies à la compilation : -Penvironnement=local|staging|production
 * (local par défaut). Valeurs dans mobile/chauffeur/environnements/<environnement>.properties.
 * Pour Xcode : variable d'environnement ORG_GRADLE_PROJECT_environnement.
 */
abstract class GenererEnvironnement : DefaultTask() {
    @get:Input abstract val environnement: Property<String>
    @get:InputFile abstract val fichier: RegularFileProperty
    @get:OutputDirectory abstract val sortie: DirectoryProperty

    @TaskAction
    fun generer() {
        val nom = environnement.get()
        val valeurs = Properties().apply { fichier.get().asFile.reader(Charsets.UTF_8).use { load(it) } }
        fun valeur(cle: String) = valeurs.getProperty(cle)?.trim()?.takeIf { it.isNotEmpty() }
            ?: throw GradleException("« $cle » manquant dans ${fichier.get().asFile.name}")
        val api = valeur("api").trimEnd('/')
        val keycloak = valeur("keycloak").trimEnd('/')
        // Hors développement, jamais de jeton ni de photo en clair sur le réseau
        if (nom != "local") {
            listOf(api, keycloak).filterNot { it.startsWith("https://") }.forEach {
                throw GradleException("Environnement $nom : HTTPS obligatoire, « $it » refusé")
            }
        }
        val dossier = sortie.get().asFile.resolve("com/tournees/chauffeur").apply { mkdirs() }
        dossier.resolve("Environnement.kt").writeText(
            """
            |// Généré par la tâche genererEnvironnement (shared/build.gradle.kts) : ne pas modifier.
            |package com.tournees.chauffeur
            |
            |internal object Environnement {
            |    const val NOM = "$nom"
            |    const val API = "$api"
            |    const val KEYCLOAK = "$keycloak"
            |}
            |""".trimMargin()
        )
    }
}

val environnementChoisi = providers.gradleProperty("environnement").orElse("local")

val genererEnvironnement = tasks.register<GenererEnvironnement>("genererEnvironnement") {
    environnement.set(environnementChoisi)
    fichier.set(environnementChoisi.map { rootProject.layout.projectDirectory.file("environnements/$it.properties") })
    sortie.set(layout.buildDirectory.dir("generated/environnement/commonMain/kotlin"))
}

kotlin {
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }
    android {
        namespace = "com.tournees.chauffeur"
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
        androidResources {
            enable = true
        }
        withHostTest {
            isIncludeAndroidResources = true
        }
        withDeviceTestBuilder {
            sourceSetTreeName = "test"
        }.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }
    sourceSets {
        androidMain.dependencies {
            implementation(libs.play.services.location)
            implementation(libs.androidx.core)
            implementation(libs.androidx.activity.compose)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.compose.uiTooling)
        }
        commonMain {
            kotlin.srcDir(genererEnvironnement.flatMap { it.sortie })
        }
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            api(libs.oidc.appsupport)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.androidx.testRunner)
        }
    }
}

dependencies {
    androidRuntimeClasspath(libs.compose.uiTooling)
}

package com.tournees.chauffeur

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Renseigné par MainActivity au démarrage. */
lateinit var contexteAppli: Context

actual fun ouvrirNavigation(adresse: String) {
    val encodee = Uri.encode(adresse)
    // Google Maps en mode guidage s'il est installé, sinon n'importe quelle app de cartes (Waze…)
    val intentions = listOf(
        Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$encodee")),
        Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$encodee")),
    )
    for (intention in intentions) {
        try {
            contexteAppli.startActivity(intention.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        } catch (_: ActivityNotFoundException) {
            // essai suivant
        }
    }
}

actual fun maintenantIso(): String = Instant.now().toString()

private val formatHeure = DateTimeFormatter.ofPattern("HH:mm")

actual fun heureLocale(instantIso: String?): String =
    instantIso?.let { runCatching { Instant.parse(it).atZone(ZoneId.systemDefault()).format(formatHeure) }.getOrNull() } ?: ""

internal actual inline fun <T> verrouiller(verrou: Any, bloc: () -> T): T = synchronized(verrou, bloc)

@Composable
actual fun rememberPrisePhoto(quandPrise: (ByteArray?) -> Unit): () -> Unit {
    val contexte = LocalContext.current
    val fichier = remember { File(File(contexte.cacheDir, "photos").apply { mkdirs() }, "livraison.jpg") }
    val uri = remember { FileProvider.getUriForFile(contexte, "${contexte.packageName}.photos", fichier) }
    val lanceur = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { prise ->
        quandPrise(if (prise) reduire(fichier) else null)
    }
    return { lanceur.launch(uri) }
}

/** Ramène la photo à 1600 px de côté au plus, en JPEG qualité 80 (~300 ko) pour un envoi rapide en 4G. */
internal fun reduire(fichier: File, cote: Int = 1600): ByteArray? {
    val dimensions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(fichier.path, dimensions)
    if (dimensions.outWidth <= 0) return null
    var echantillon = 1
    while (maxOf(dimensions.outWidth, dimensions.outHeight) / (echantillon * 2) >= cote) echantillon *= 2
    val image = BitmapFactory.decodeFile(fichier.path, BitmapFactory.Options().apply { inSampleSize = echantillon })
        ?: return null
    val echelle = minOf(1f, cote.toFloat() / maxOf(image.width, image.height))
    val finale = if (echelle < 1f) {
        Bitmap.createScaledBitmap(image, (image.width * echelle).toInt(), (image.height * echelle).toInt(), true)
    } else image
    return ByteArrayOutputStream().use { sortie ->
        finale.compress(Bitmap.CompressFormat.JPEG, 80, sortie)
        sortie.toByteArray()
    }
}

@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.tournees.chauffeur

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSCharacterSet
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSISO8601DateFormatter
import platform.Foundation.NSRecursiveLock
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.URLQueryAllowedCharacterSet
import platform.Foundation.stringByAddingPercentEncodingWithAllowedCharacters
import platform.UIKit.UIApplication
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.darwin.NSObject
import platform.posix.memcpy

actual fun ouvrirNavigation(adresse: String) {
    @Suppress("CAST_NEVER_SUCCEEDS")
    val encodee = (adresse as NSString).stringByAddingPercentEncodingWithAllowedCharacters(
        NSCharacterSet.URLQueryAllowedCharacterSet,
    ) ?: return
    // Plans d'Apple en mode itinéraire (Google Maps / Waze proposent ensuite de prendre le relais)
    val url = NSURL.URLWithString("http://maps.apple.com/?daddr=$encodee") ?: return
    UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any>(), completionHandler = null)
}

private val formatIso = NSISO8601DateFormatter()

actual fun maintenantIso(): String = formatIso.stringFromDate(NSDate())

actual fun heureLocale(instantIso: String?): String {
    val date = instantIso?.let { formatIso.dateFromString(it) } ?: return ""
    val format = NSDateFormatter()
    format.dateFormat = "HH:mm"
    return format.stringFromDate(date)
}

@PublishedApi
internal val verrouGlobal = NSRecursiveLock()

internal actual inline fun <T> verrouiller(verrou: Any, bloc: () -> T): T {
    verrouGlobal.lock()
    try {
        return bloc()
    } finally {
        verrouGlobal.unlock()
    }
}

@Composable
actual fun rememberPrisePhoto(quandPrise: (ByteArray?) -> Unit): () -> Unit {
    val delegue = remember { DeleguePhoto() }
    delegue.quandPrise = quandPrise
    return {
        val selecteur = UIImagePickerController()
        selecteur.sourceType = if (UIImagePickerController.isSourceTypeAvailable(
                UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera,
            )
        ) UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
        else UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypePhotoLibrary // simulateur
        selecteur.delegate = delegue
        UIApplication.sharedApplication.keyWindow?.rootViewController
            ?.presentViewController(selecteur, animated = true, completion = null)
    }
}

private class DeleguePhoto : NSObject(), UIImagePickerControllerDelegateProtocol, UINavigationControllerDelegateProtocol {

    var quandPrise: (ByteArray?) -> Unit = {}

    override fun imagePickerController(picker: UIImagePickerController, didFinishPickingMediaWithInfo: Map<Any?, *>) {
        val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
        picker.dismissViewControllerAnimated(true, completion = null)
        quandPrise(image?.let(::jpeg))
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true, completion = null)
        quandPrise(null)
    }
}

/** JPEG qualité 0,6 : une photo d'iPhone passe d'environ 3 Mo à quelques centaines de ko. */
private fun jpeg(image: UIImage): ByteArray? {
    val donnees = UIImageJPEGRepresentation(image, 0.6) ?: return null
    val taille = donnees.length.toInt()
    return ByteArray(taille).also { octets ->
        if (taille > 0) octets.usePinned { memcpy(it.addressOf(0), donnees.bytes, donnees.length) }
    }
}

@file:OptIn(ExperimentalForeignApi::class)

package com.tournees.gpsproto

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreLocation.CLActivityTypeAutomotiveNavigation
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLDistanceFilterNone
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSError
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.darwin.NSObject

/**
 * Suivi en arrière-plan avec CLLocationManager.
 * Prérequis dans Xcode : Background Modes > Location updates, et les clés NSLocation... dans Info.plist
 * (voir README). Sans le mode d'arrière-plan, allowsBackgroundLocationUpdates fait planter l'app.
 */
actual object SuiviGps {

    private val manager = CLLocationManager()
    private val delegate = DelegueLocalisation()

    init {
        manager.delegate = delegate
        manager.desiredAccuracy = kCLLocationAccuracyBest
        manager.distanceFilter = kCLDistanceFilterNone
        manager.activityType = CLActivityTypeAutomotiveNavigation
        manager.pausesLocationUpdatesAutomatically = false
    }

    actual fun demarrer() {
        // "Pendant l'utilisation" suffit : le suivi démarré au premier plan continue écran verrouillé,
        // avec l'indicateur bleu dans la barre d'état.
        manager.requestWhenInUseAuthorization()
        manager.allowsBackgroundLocationUpdates = true
        manager.showsBackgroundLocationIndicator = true
        manager.startUpdatingLocation()
        PositionStore.definirActif(true)
    }

    actual fun arreter() {
        manager.stopUpdatingLocation()
        manager.allowsBackgroundLocationUpdates = false
        PositionStore.definirActif(false)
    }
}

private class DelegueLocalisation : NSObject(), CLLocationManagerDelegateProtocol {

    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        didUpdateLocations.filterIsInstance<CLLocation>().forEach { loc ->
            loc.coordinate.useContents {
                PositionStore.ajouter(
                    Position(
                        latitude = latitude,
                        longitude = longitude,
                        precisionMetres = loc.horizontalAccuracy.toFloat(),
                        horodatageMs = (loc.timestamp.timeIntervalSince1970 * 1000).toLong(),
                    )
                )
            }
        }
    }

    override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
        println("Erreur de localisation : ${didFailWithError.localizedDescription}")
    }
}

actual fun formaterHeure(horodatageMs: Long): String {
    val formateur = NSDateFormatter()
    formateur.dateFormat = "HH:mm:ss"
    return formateur.stringFromDate(NSDate.dateWithTimeIntervalSince1970(horodatageMs / 1000.0))
}

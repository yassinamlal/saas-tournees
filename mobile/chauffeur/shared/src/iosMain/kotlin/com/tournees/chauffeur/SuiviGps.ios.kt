@file:OptIn(ExperimentalForeignApi::class)

package com.tournees.chauffeur

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreLocation.CLActivityTypeAutomotiveNavigation
import platform.CoreLocation.CLLocation
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLDistanceFilterNone
import platform.CoreLocation.kCLLocationAccuracyBest
import platform.Foundation.NSISO8601DateFormatter
import platform.Foundation.NSError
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
        PositionsEnAttente.definirActif(true)
    }

    actual fun arreter() {
        manager.stopUpdatingLocation()
        manager.allowsBackgroundLocationUpdates = false
        PositionsEnAttente.definirActif(false)
    }
}

private val formatIso = NSISO8601DateFormatter()

private class DelegueLocalisation : NSObject(), CLLocationManagerDelegateProtocol {

    override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
        didUpdateLocations.filterIsInstance<CLLocation>().forEach { loc ->
            loc.coordinate.useContents {
                PositionsEnAttente.ajouter(
                    PositionGps(
                        latitude = latitude,
                        longitude = longitude,
                        precisionMetres = loc.horizontalAccuracy,
                        horodatage = formatIso.stringFromDate(loc.timestamp),
                    )
                )
            }
        }
    }

    override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
        println("Erreur de localisation : ${didFailWithError.localizedDescription}")
    }
}

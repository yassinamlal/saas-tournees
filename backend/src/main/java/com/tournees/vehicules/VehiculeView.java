package com.tournees.vehicules;

import java.util.UUID;

public record VehiculeView(UUID id, String immatriculation, int capaciteKg) {

    static VehiculeView of(Vehicule v) {
        return new VehiculeView(v.getId(), v.getImmatriculation(), v.getCapaciteKg());
    }
}

package com.tournees;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Point d'entrée du backend.
 *
 * Chaque sous-package direct de com.tournees est un module Spring Modulith :
 * tenants, commandes, tournees, shared. Les classes à la racine d'un module
 * forment son API publique ; les sous-packages (web, ...) sont internes.
 */
@SpringBootApplication
public class TourneesApplication {

    public static void main(String[] args) {
        SpringApplication.run(TourneesApplication.class, args);
    }
}

package com.tournees;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

/**
 * Vérifie que les modules respectent leurs frontières (pas de cycle, pas d'accès aux classes
 * internes d'un autre module) et génère leur documentation dans target/spring-modulith-docs.
 * Ce test ne demande ni Docker ni base de données.
 */
class ModularityTest {

    private final ApplicationModules modules = ApplicationModules.of(TourneesApplication.class);

    @Test
    void lesModulesRespectentLeursFrontieres() {
        modules.verify();
    }

    @Test
    void genereLaDocumentationDesModules() {
        new Documenter(modules).writeDocumentation();
    }
}

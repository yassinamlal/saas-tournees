package com.tournees;

import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.modulith.events.EventExternalizationConfiguration;

/**
 * Publication des événements @Externalized vers Kafka.
 *
 * <p>Spring Modulith convertit l'événement en JSON ; on y ajoute l'en-tête {@value #EN_TETE_TYPE}
 * (nom de l'événement, ex. « LivraisonValidee ») pour que les consommateurs sachent le décoder :
 * un même topic transporte plusieurs types (delivery.events : livraisons et incidents).
 */
@Configuration(proxyBeanMethods = false)
class EvenementsExternesConfiguration {

    static final String EN_TETE_TYPE = "evenement";

    @Bean
    EventExternalizationConfiguration externalisationDesEvenements() {
        return EventExternalizationConfiguration.defaults("com.tournees")
            .headers(evenement -> Map.of(EN_TETE_TYPE, evenement.getClass().getSimpleName()))
            .build();
    }
}

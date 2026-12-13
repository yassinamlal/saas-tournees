package com.tournees.commandes;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Géocodage par le service public de la Géoplateforme (IGN, Base Adresse Nationale) :
 * gratuit, sans clé, limité à la France. Documentation : https://geoservices.ign.fr/documentation/services/services-geoplateforme/geocodage
 */
@Component
class GeoplateformeGeocodeur implements Geocodeur {

    private static final Logger log = LoggerFactory.getLogger(GeoplateformeGeocodeur.class);

    /** En dessous, le résultat ressemble trop peu à l'adresse cherchée pour être utilisé. */
    static final double SCORE_MINIMUM = 0.5;

    private final RestClient http;

    GeoplateformeGeocodeur(@Value("${tournees.geocodage.url:https://data.geopf.fr/geocodage}") String url) {
        var fabrique = new SimpleClientHttpRequestFactory();
        fabrique.setConnectTimeout(Duration.ofSeconds(3));
        fabrique.setReadTimeout(Duration.ofSeconds(5));
        this.http = RestClient.builder().baseUrl(url).requestFactory(fabrique).build();
    }

    record Reponse(List<Resultat> features) {
    }

    record Resultat(Geometrie geometry, Proprietes properties) {
    }

    record Geometrie(List<Double> coordinates) {
    }

    record Proprietes(String label, Double score) {
    }

    @Override
    public Optional<Position> localiser(String adresse) {
        try {
            Reponse reponse = http.get()
                .uri(u -> u.path("/search").queryParam("q", adresse).queryParam("limit", 1).build())
                .retrieve()
                .body(Reponse.class);
            if (reponse == null || reponse.features() == null || reponse.features().isEmpty()) {
                return Optional.empty();
            }
            Resultat r = reponse.features().get(0);
            if (r.properties() == null || r.properties().score() == null || r.properties().score() < SCORE_MINIMUM
                || r.geometry() == null || r.geometry().coordinates() == null || r.geometry().coordinates().size() < 2) {
                return Optional.empty();
            }
            // GeoJSON : [longitude, latitude]
            return Optional.of(new Position(r.geometry().coordinates().get(1), r.geometry().coordinates().get(0)));
        } catch (RestClientException e) {
            log.warn("Géocodage impossible pour « {} » : {}", adresse, e.getMessage());
            return Optional.empty();
        }
    }
}

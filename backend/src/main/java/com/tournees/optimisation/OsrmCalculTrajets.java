package com.tournees.optimisation;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.Locale;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Matrice des trajets par OSRM (service « table »), servi en local par docker compose
 * (voir infra/osrm). Si OSRM ne répond pas, les trajets sont estimés à vol d'oiseau.
 */
@Component
class OsrmCalculTrajets implements CalculTrajets {

    private static final Logger log = LoggerFactory.getLogger(OsrmCalculTrajets.class);

    /** Les routes font des détours : distance par la route ≈ 1,3 × distance à vol d'oiseau. */
    static final double FACTEUR_DETOUR = 1.3;
    /** Vitesse moyenne en ville, arrêts et feux compris. */
    static final double VITESSE_MOYENNE_KMH = 30;

    private final RestClient http;

    OsrmCalculTrajets(@Value("${tournees.osrm.url:http://localhost:5000}") String url) {
        var fabrique = new SimpleClientHttpRequestFactory();
        fabrique.setConnectTimeout(Duration.ofSeconds(2));
        fabrique.setReadTimeout(Duration.ofSeconds(20));
        this.http = RestClient.builder().baseUrl(url).requestFactory(fabrique).build();
    }

    record ReponseTable(String code, Double[][] durations, Double[][] distances, List<PointRattache> sources) {
    }

    /** distance : écart en mètres entre le point demandé et la route la plus proche sur la carte. */
    record PointRattache(Double distance) {
    }

    /**
     * Au-delà, le point est considéré hors de la carte : OSRM le rattache quand même à la route
     * la plus proche (parfois à des centaines de kilomètres), sans signaler d'erreur.
     */
    static final double ECART_MAX_METRES = 2_000;

    @Override
    public Trajets calculer(List<Point> points) {
        // OSRM attend « longitude,latitude » séparés par des points-virgules
        String coordonnees = points.stream()
            .map(p -> String.format(Locale.ROOT, "%.6f,%.6f", p.longitude(), p.latitude()))
            .collect(Collectors.joining(";"));
        try {
            ReponseTable reponse = http.get()
                .uri("/table/v1/driving/{coordonnees}?annotations=duration,distance", coordonnees)
                .retrieve()
                .body(ReponseTable.class);
            if (reponse != null && "Ok".equals(reponse.code()) && reponse.durations() != null && reponse.distances() != null) {
                return new Trajets(arrondir(reponse.durations()), arrondir(reponse.distances()), false,
                    horsCarte(reponse.sources()));
            }
            log.warn("Réponse OSRM inattendue ({}), trajets estimés à vol d'oiseau", reponse == null ? null : reponse.code());
        } catch (RestClientException e) {
            log.warn("OSRM injoignable ({}), trajets estimés à vol d'oiseau", e.getMessage());
        }
        return estimer(points);
    }

    static Set<Integer> horsCarte(List<PointRattache> sources) {
        Set<Integer> resultat = new TreeSet<>();
        if (sources != null) {
            for (int i = 0; i < sources.size(); i++) {
                Double ecart = sources.get(i) == null ? null : sources.get(i).distance();
                if (ecart != null && ecart > ECART_MAX_METRES) {
                    resultat.add(i);
                }
            }
        }
        return resultat;
    }

    /** OSRM renvoie null pour un point inaccessible par la route : on le rend très coûteux. */
    static final long INACCESSIBLE = 24 * 3600 * 100L;

    private static long[][] arrondir(Double[][] valeurs) {
        long[][] resultat = new long[valeurs.length][];
        for (int i = 0; i < valeurs.length; i++) {
            resultat[i] = new long[valeurs[i].length];
            for (int j = 0; j < valeurs[i].length; j++) {
                resultat[i][j] = valeurs[i][j] == null ? INACCESSIBLE : Math.round(valeurs[i][j]);
            }
        }
        return resultat;
    }

    static Trajets estimer(List<Point> points) {
        int n = points.size();
        long[][] secondes = new long[n][n];
        long[][] metres = new long[n][n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) {
                double m = haversineMetres(points.get(i), points.get(j)) * FACTEUR_DETOUR;
                metres[i][j] = Math.round(m);
                secondes[i][j] = Math.round(m / (VITESSE_MOYENNE_KMH / 3.6));
            }
        }
        return new Trajets(secondes, metres, true, Set.of());
    }

    static double haversineMetres(Point a, Point b) {
        double rayonTerre = 6_371_000;
        double dLat = Math.toRadians(b.latitude() - a.latitude());
        double dLon = Math.toRadians(b.longitude() - a.longitude());
        double h = Math.pow(Math.sin(dLat / 2), 2)
            + Math.cos(Math.toRadians(a.latitude())) * Math.cos(Math.toRadians(b.latitude())) * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * rayonTerre * Math.asin(Math.sqrt(h));
    }
}

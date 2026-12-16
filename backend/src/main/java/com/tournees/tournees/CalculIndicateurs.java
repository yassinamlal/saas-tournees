package com.tournees.tournees;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import com.tournees.tournees.TableauDeBord.Indicateurs;

/** Calcul des indicateurs à partir des arrêts d'une période : sans base de données, testable seul. */
final class CalculIndicateurs {

    static final ZoneId PARIS = ZoneId.of("Europe/Paris");

    /** Un arrêt vu par le tableau de bord. motifEchec : type de l'incident si non livré. */
    record Ligne(UUID tourneeId, UUID chauffeurId, LocalDate date, StatutArret statut, Instant eta,
                 Instant livreLe, LocalTime debutCreneau, LocalTime finCreneau, String motifEchec) {

        boolean livree() {
            return statut == StatutArret.LIVRE;
        }

        boolean nonLivree() {
            return statut == StatutArret.ECHEC;
        }

        boolean enAttente() {
            return statut == StatutArret.PLANIFIE || statut == StatutArret.EN_ROUTE;
        }

        boolean aUnCreneau() {
            return debutCreneau != null || finCreneau != null;
        }

        boolean dansLeCreneau() {
            LocalTime heure = livreLe.atZone(PARIS).toLocalTime();
            return (debutCreneau == null || !heure.isBefore(debutCreneau))
                && (finCreneau == null || !heure.isAfter(finCreneau));
        }
    }

    private CalculIndicateurs() {
    }

    /** Les arrêts annulés ne comptent pas. */
    static Indicateurs indicateurs(Collection<Ligne> lignes) {
        List<Ligne> utiles = lignes.stream().filter(l -> l.statut() != StatutArret.ANNULE).toList();
        int livrees = (int) utiles.stream().filter(Ligne::livree).count();
        int nonLivrees = (int) utiles.stream().filter(Ligne::nonLivree).count();
        int enAttente = (int) utiles.stream().filter(Ligne::enAttente).count();
        int tournees = (int) utiles.stream().map(Ligne::tourneeId).distinct().count();

        List<Ligne> livreesAvecCreneau = utiles.stream()
            .filter(l -> l.livree() && l.livreLe() != null && l.aUnCreneau()).toList();
        long ponctuelles = livreesAvecCreneau.stream().filter(Ligne::dansLeCreneau).count();

        List<Long> ecarts = utiles.stream()
            .filter(l -> l.livree() && l.livreLe() != null && l.eta() != null)
            .map(l -> Duration.between(l.eta(), l.livreLe()).toMinutes())
            .toList();

        return new Indicateurs(tournees, utiles.size(), livrees, nonLivrees, enAttente,
            pourcentage(livrees, livrees + nonLivrees),
            pourcentage(ponctuelles, livreesAvecCreneau.size()),
            ecarts.isEmpty() ? null : (int) Math.round(ecarts.stream().mapToLong(Long::longValue).average().orElse(0)));
    }

    /** Chaque jour de la période, même sans livraison (le graphique garde un axe régulier). */
    static List<TableauDeBord.Jour> parJour(Collection<Ligne> lignes, LocalDate du, LocalDate au) {
        Map<LocalDate, List<Ligne>> parDate = lignes.stream()
            .filter(l -> l.statut() != StatutArret.ANNULE)
            .collect(Collectors.groupingBy(Ligne::date));
        List<TableauDeBord.Jour> jours = new ArrayList<>();
        for (LocalDate d = du; !d.isAfter(au); d = d.plusDays(1)) {
            List<Ligne> duJour = parDate.getOrDefault(d, List.of());
            jours.add(new TableauDeBord.Jour(d,
                (int) duJour.stream().filter(Ligne::livree).count(),
                (int) duJour.stream().filter(Ligne::nonLivree).count(),
                (int) duJour.stream().filter(Ligne::enAttente).count()));
        }
        return jours;
    }

    static List<TableauDeBord.MotifEchec> echecsParMotif(Collection<Ligne> lignes) {
        Map<String, Long> compte = lignes.stream()
            .filter(Ligne::nonLivree)
            .collect(Collectors.groupingBy(l -> l.motifEchec() == null ? "AUTRE" : l.motifEchec(), Collectors.counting()));
        return compte.entrySet().stream()
            .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
            .map(e -> new TableauDeBord.MotifEchec(e.getKey(), e.getValue().intValue()))
            .toList();
    }

    /** @param noms nom de chaque chauffeur ; « Chauffeur inconnu » s'il a été supprimé */
    static List<TableauDeBord.Chauffeur> parChauffeur(Collection<Ligne> lignes, Map<UUID, String> noms) {
        Map<UUID, List<Ligne>> parId = lignes.stream()
            .filter(l -> l.chauffeurId() != null)
            .collect(Collectors.groupingBy(Ligne::chauffeurId, LinkedHashMap::new, Collectors.toList()));
        return parId.entrySet().stream()
            .map(e -> new TableauDeBord.Chauffeur(e.getKey(), noms.getOrDefault(e.getKey(), "Chauffeur inconnu"),
                indicateurs(e.getValue())))
            .sorted(Comparator.comparingInt((TableauDeBord.Chauffeur c) -> c.indicateurs().arrets()).reversed()
                .thenComparing(TableauDeBord.Chauffeur::nom))
            .toList();
    }

    private static Double pourcentage(long partie, long total) {
        return total == 0 ? null : Math.round(1000.0 * partie / total) / 10.0;
    }
}

package com.tournees.commandes;

import java.time.LocalDate;

/**
 * Lit un document libre et en extrait les commandes. L'implémentation réelle appelle Claude
 * ({@link ClaudeExtracteurCommandes}) ; les tests la remplacent par une doublure.
 */
public interface ExtracteurCommandes {

    /**
     * @param aujourdhui date du jour, pour résoudre « demain », « lundi prochain »…
     * @throws ImportIaException si l'IA est indisponible, non configurée ou refuse le document
     */
    ExtractionIa extraire(DocumentAAnalyser document, LocalDate aujourdhui);
}

/**
 * Prévient les clients livrés de leur livraison (prévue, effectuée, ou impossible).
 *
 * <p>Premier consommateur des événements Kafka : il écoute les topics {@code routes.planned}
 * et {@code delivery.events} publiés par le module tournees. L'envoi se fait donc en dehors
 * de la requête du chauffeur ou du gérant, qui n'attendent jamais le serveur de mails.
 */
package com.tournees.notifications;

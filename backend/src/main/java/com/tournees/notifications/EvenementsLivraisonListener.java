package com.tournees.notifications;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tournees.tournees.Evenements.IncidentDeclare;
import com.tournees.tournees.Evenements.LivraisonValidee;
import com.tournees.tournees.Evenements.TourneePlanifiee;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consommateur Kafka du groupe « notifications ». L'en-tête « evenement » ajouté à la
 * publication dit quel événement contient le message JSON.
 */
@Component
class EvenementsLivraisonListener {

    private static final Logger log = LoggerFactory.getLogger(EvenementsLivraisonListener.class);

    private final NotificationsService notifications;
    private final ObjectMapper json;

    EvenementsLivraisonListener(NotificationsService notifications, ObjectMapper json) {
        this.notifications = notifications;
        this.json = json;
    }

    @KafkaListener(
        id = "notifications",
        groupId = "notifications",
        topics = {"routes.planned", "delivery.events"},
        autoStartup = "${tournees.notifications.actives:true}")
    void recevoir(ConsumerRecord<String, byte[]> message) {
        String type = typeDe(message);
        try {
            switch (type) {
                case "TourneePlanifiee" -> notifications.livraisonPrevue(lire(message, TourneePlanifiee.class));
                case "LivraisonValidee" -> notifications.livree(lire(message, LivraisonValidee.class));
                case "IncidentDeclare" -> notifications.echec(lire(message, IncidentDeclare.class));
                default -> log.debug("Message ignoré ({}) : {}-{}@{}", type, message.topic(), message.partition(),
                    message.offset());
            }
        } catch (IOException e) {
            // Un message illisible ne deviendra pas lisible en réessayant : on le passe
            log.warn("Message {} illisible ({}-{}@{}) : ignoré", type, message.topic(), message.partition(),
                message.offset(), e);
        }
    }

    private <T> T lire(ConsumerRecord<String, byte[]> message, Class<T> type) throws IOException {
        return json.readValue(message.value(), type);
    }

    /** Nom de l'événement, ou « inconnu » (messages publiés avant l'ajout de l'en-tête). */
    private static String typeDe(ConsumerRecord<String, byte[]> message) {
        Header entete = message.headers().lastHeader("evenement");
        if (entete == null || entete.value() == null || message.value() == null) {
            return "inconnu";
        }
        // Spring peut encoder un en-tête texte en JSON : « "LivraisonValidee" »
        return new String(entete.value(), StandardCharsets.UTF_8).replace("\"", "").strip();
    }
}

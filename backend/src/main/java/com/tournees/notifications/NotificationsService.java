package com.tournees.notifications;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import com.tournees.commandes.CommandeService;
import com.tournees.commandes.ContactClient;
import com.tournees.notifications.EmailClient.PieceJointe;
import com.tournees.tenants.EntrepriseService;
import com.tournees.tournees.Evenements.IncidentDeclare;
import com.tournees.tournees.Evenements.LivraisonValidee;
import com.tournees.tournees.Evenements.TourneePlanifiee;
import com.tournees.tournees.PreuvesService;
import com.tournees.tournees.PreuvesService.PreuvePourClient;
import com.tournees.tournees.StockagePhotos;
import com.tournees.tournees.StockagePhotos.FichierStocke;
import com.tournees.tournees.TourneeService;
import com.tournees.tournees.TourneeView;
import com.tournees.tournees.TourneeView.ArretView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Transforme les événements de livraison en e-mails aux clients livrés.
 *
 * <p>Kafka garantit qu'un événement est traité au moins une fois, pas exactement une fois :
 * chaque envoi est enregistré sous une clé unique (type + arrêt) et n'est jamais refait.
 */
@Service
class NotificationsService {

    private static final Logger log = LoggerFactory.getLogger(NotificationsService.class);

    /** Un événement plus ancien n'est plus annoncé (ex. rattrapage au premier démarrage). */
    static final Duration FRAICHEUR_MAX = Duration.ofHours(24);

    private final TourneeService tournees;
    private final PreuvesService preuves;
    private final StockagePhotos stockage;
    private final CommandeService commandes;
    private final EntrepriseService entreprises;
    private final NotificationRepository notifications;
    private final Messagerie messagerie;
    private final EnvoiSms envoiSms;
    private final String urlSuivi;

    NotificationsService(TourneeService tournees, PreuvesService preuves, StockagePhotos stockage,
                         CommandeService commandes, EntrepriseService entreprises,
                         NotificationRepository notifications, Messagerie messagerie, EnvoiSms envoiSms,
                         @Value("${tournees.suivi-client.url:http://localhost:4200/ma-livraison/}") String urlSuivi) {
        this.urlSuivi = urlSuivi.endsWith("/") ? urlSuivi : urlSuivi + "/";
        this.tournees = tournees;
        this.preuves = preuves;
        this.stockage = stockage;
        this.commandes = commandes;
        this.entreprises = entreprises;
        this.notifications = notifications;
        this.messagerie = messagerie;
        this.envoiSms = envoiSms;
    }

    /** Tournée validée : chaque client est prévenu du jour et de l'heure prévue, avec son lien de suivi. */
    void livraisonPrevue(TourneePlanifiee evenement) {
        if (evenement.date().isBefore(LocalDate.now(Messages.PARIS))) {
            return;
        }
        TourneeView tournee = tournees.detailPourEntreprise(evenement.tenantId(), evenement.tourneeId()).orElse(null);
        if (tournee == null) {
            return;
        }
        List<UUID> commandeIds = tournee.arrets().stream().map(ArretView::commandeId).toList();
        Map<UUID, ContactClient> contacts = commandes.contactsDesCommandes(evenement.tenantId(), commandeIds);
        String entreprise = entreprises.nom(evenement.tenantId());
        for (ArretView arret : tournee.arrets()) {
            ContactClient contact = contacts.get(arret.commandeId());
            if (contact == null) {
                continue;
            }
            String lien = urlSuivi + arret.jetonSuivi();
            envoyerUneFois(evenement.tenantId(), Notification.Type.LIVRAISON_PREVUE, arret.id(), contact,
                () -> Messages.livraisonPrevue(contact.email(), entreprise, contact.nom(), contact.adresse(),
                    tournee.date(), arret.eta(), arret.debutCreneau(), arret.finCreneau(), lien),
                () -> MessagesSms.livraisonPrevue(contact.telephone(), entreprise, tournee.date(), arret.eta(), lien));
        }
    }

    /** Livraison faite : le client reçoit l'heure, le réceptionnaire (et la photo par e-mail). */
    void livree(LivraisonValidee evenement) {
        if (perime(evenement.livreLe())) {
            return;
        }
        ContactClient contact = contact(evenement.tenantId(), evenement.commandeId());
        if (contact == null) {
            return;
        }
        PreuvePourClient preuve = preuves.preuvePourClient(evenement.tenantId(), evenement.arretId()).orElse(null);
        String receptionnaire = preuve == null ? null : preuve.nomReceptionnaire();
        String entreprise = entreprises.nom(evenement.tenantId());
        envoyerUneFois(evenement.tenantId(), Notification.Type.LIVREE, evenement.arretId(), contact,
            () -> Messages.livree(contact.email(), entreprise, contact.nom(), contact.adresse(), evenement.livreLe(),
                receptionnaire, preuve == null || preuve.photoCle() == null ? null : photo(preuve.photoCle())),
            () -> MessagesSms.livree(contact.telephone(), entreprise, evenement.livreLe(), receptionnaire));
    }

    /** Passage sans livraison (client absent, adresse introuvable) : le client sait quoi faire. */
    void echec(IncidentDeclare evenement) {
        if (perime(evenement.horodatage())) {
            return;
        }
        ContactClient contact = contact(evenement.tenantId(), evenement.commandeId());
        if (contact == null) {
            return;
        }
        String entreprise = entreprises.nom(evenement.tenantId());
        envoyerUneFois(evenement.tenantId(), Notification.Type.ECHEC, evenement.arretId(), contact,
            () -> Messages.echec(contact.email(), entreprise, contact.nom(), contact.adresse(), evenement.type(),
                evenement.horodatage()),
            () -> MessagesSms.echec(contact.telephone(), entreprise, evenement.type(), evenement.horodatage()));
    }

    /**
     * Envoie l'e-mail et le SMS que le client peut recevoir, chacun une seule fois. Un message
     * null (échec qu'on n'annonce pas) n'est pas envoyé. Si un envoi échoue, l'exception remonte
     * et Kafka représente l'événement : seul ce qui n'est pas encore parti est retenté.
     */
    private void envoyerUneFois(UUID tenantId, Notification.Type type, UUID arretId, ContactClient contact,
                                Supplier<EmailClient> email, Supplier<SmsClient> sms) {
        if (contact.email() != null) {
            uneFois(tenantId, Notification.Canal.EMAIL, type, arretId, contact.email(), () -> {
                EmailClient message = email.get();
                if (message == null) return false;
                messagerie.envoyer(message);
                return true;
            });
        }
        if (contact.telephone() != null) {
            uneFois(tenantId, Notification.Canal.SMS, type, arretId, contact.telephone(), () -> {
                SmsClient message = sms.get();
                if (message == null) return false;
                envoiSms.envoyer(message);
                return true;
            });
        }
    }

    private void uneFois(UUID tenantId, Notification.Canal canal, Notification.Type type, UUID arretId,
                         String destinataire, BooleanSupplier envoi) {
        String cle = Notification.cle(canal, type, arretId);
        if (notifications.existsByCle(cle)) {
            log.debug("Notification {} déjà envoyée", cle);
            return;
        }
        if (!envoi.getAsBoolean()) {
            return;
        }
        try {
            notifications.save(new Notification(tenantId, cle, canal, type, destinataire, Instant.now()));
        } catch (DataIntegrityViolationException e) {
            log.debug("Notification {} enregistrée en parallèle", cle);
        }
    }

    /** Le client de la commande, s'il peut être prévenu (e-mail ou portable). */
    private ContactClient contact(UUID tenantId, UUID commandeId) {
        ContactClient contact = commandes.contactsDesCommandes(tenantId, List.of(commandeId)).get(commandeId);
        return contact == null || (contact.email() == null && contact.telephone() == null) ? null : contact;
    }

    /** La photo est un plus : si le stockage ne répond pas, l'e-mail part sans elle. */
    private PieceJointe photo(String cle) {
        try {
            FichierStocke fichier = stockage.lire(cle);
            try (InputStream contenu = fichier.contenu()) {
                String type = fichier.typeContenu() != null ? fichier.typeContenu() : "image/jpeg";
                String extension = type.endsWith("png") ? "png" : type.endsWith("webp") ? "webp" : "jpg";
                return new PieceJointe("photo-livraison." + extension, type, contenu.readAllBytes());
            }
        } catch (IOException | RuntimeException e) {
            log.warn("Photo {} indisponible : e-mail envoyé sans elle", cle, e);
            return null;
        }
    }

    private static boolean perime(Instant moment) {
        return moment != null && moment.isBefore(Instant.now().minus(FRAICHEUR_MAX));
    }
}

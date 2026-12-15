package com.tournees.notifications;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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

    NotificationsService(TourneeService tournees, PreuvesService preuves, StockagePhotos stockage,
                         CommandeService commandes, EntrepriseService entreprises,
                         NotificationRepository notifications, Messagerie messagerie) {
        this.tournees = tournees;
        this.preuves = preuves;
        this.stockage = stockage;
        this.commandes = commandes;
        this.entreprises = entreprises;
        this.notifications = notifications;
        this.messagerie = messagerie;
    }

    /** Tournée validée : chaque client est prévenu du jour et de l'heure prévue. */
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
            if (contact == null || contact.email() == null) {
                continue;
            }
            envoyerUneFois(evenement.tenantId(), Notification.Type.LIVRAISON_PREVUE, arret.id(), contact.email(),
                () -> Messages.livraisonPrevue(contact.email(), entreprise, contact.nom(), contact.adresse(),
                    tournee.date(), arret.eta(), arret.debutCreneau(), arret.finCreneau()));
        }
    }

    /** Livraison faite : le client reçoit l'heure, le réceptionnaire et la photo. */
    void livree(LivraisonValidee evenement) {
        if (perime(evenement.livreLe())) {
            return;
        }
        ContactClient contact = contact(evenement.tenantId(), evenement.commandeId());
        if (contact == null) {
            return;
        }
        PreuvePourClient preuve = preuves.preuvePourClient(evenement.tenantId(), evenement.arretId()).orElse(null);
        String entreprise = entreprises.nom(evenement.tenantId());
        envoyerUneFois(evenement.tenantId(), Notification.Type.LIVREE, evenement.arretId(), contact.email(),
            () -> Messages.livree(contact.email(), entreprise, contact.nom(), contact.adresse(), evenement.livreLe(),
                preuve == null ? null : preuve.nomReceptionnaire(),
                preuve == null || preuve.photoCle() == null ? null : photo(preuve.photoCle())));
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
        EmailClient email = Messages.echec(contact.email(), entreprise, contact.nom(), contact.adresse(),
            evenement.type(), evenement.horodatage());
        if (email != null) {
            envoyerUneFois(evenement.tenantId(), Notification.Type.ECHEC, evenement.arretId(), contact.email(),
                () -> email);
        }
    }

    private void envoyerUneFois(UUID tenantId, Notification.Type type, UUID arretId, String destinataire,
                                Supplier<EmailClient> email) {
        String cle = Notification.cle(type, arretId);
        if (notifications.existsByCle(cle)) {
            log.debug("Notification {} déjà envoyée", cle);
            return;
        }
        // Si l'envoi échoue, l'exception remonte : Kafka représentera l'événement plus tard
        messagerie.envoyer(email.get());
        try {
            notifications.save(new Notification(tenantId, cle, type, destinataire, Instant.now()));
        } catch (DataIntegrityViolationException e) {
            log.debug("Notification {} enregistrée en parallèle", cle);
        }
    }

    private ContactClient contact(UUID tenantId, UUID commandeId) {
        ContactClient contact = commandes.contactsDesCommandes(tenantId, List.of(commandeId)).get(commandeId);
        return contact == null || contact.email() == null ? null : contact;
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

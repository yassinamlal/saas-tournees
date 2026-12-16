package com.tournees.commandes;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.tournees.tenants.CurrentTenant;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * API publique du module commandes.
 */
@Service
public class CommandeService {

    private final CommandeRepository commandes;
    private final ClientRepository clients;
    private final CurrentTenant currentTenant;
    private final ApplicationEventPublisher events;
    private final ExtracteurCommandes extracteur;
    private final Geocodeur geocodeur;

    /** Fuseau des clients : « demain » dans un e-mail se comprend à l'heure de Paris. */
    static final ZoneId FUSEAU = ZoneId.of("Europe/Paris");
    static final int MAX_CARACTERES_TEXTE = 100_000;

    CommandeService(CommandeRepository commandes, ClientRepository clients,
                    CurrentTenant currentTenant, ApplicationEventPublisher events,
                    ExtracteurCommandes extracteur, Geocodeur geocodeur) {
        this.commandes = commandes;
        this.clients = clients;
        this.currentTenant = currentTenant;
        this.events = events;
        this.extracteur = extracteur;
        this.geocodeur = geocodeur;
    }

    @Transactional
    public CommandeView creer(CreerCommande demande) {
        return creer(currentTenant.tenantId(), demande, SourceCommande.MANUELLE);
    }

    /**
     * Importe un fichier CSV de commandes, en « tout ou rien » : si une seule ligne est invalide,
     * aucune commande n'est créée et le rapport liste toutes les erreurs à corriger.
     */
    @Transactional
    public RapportImport importerCsv(byte[] contenu) {
        UUID tenantId = currentTenant.tenantId();
        CommandeCsvParser.Analyse analyse = CommandeCsvParser.analyser(contenu);

        if (!analyse.erreurs().isEmpty()) {
            return new RapportImport(analyse.lignesLues(), 0, analyse.erreurs());
        }
        analyse.commandes().forEach(demande -> creer(tenantId, demande, SourceCommande.CSV));
        return new RapportImport(analyse.lignesLues(), analyse.commandes().size(), List.of());
    }

    /**
     * Première étape de l'import IA : l'IA lit le document et propose des commandes.
     * Rien n'est enregistré ; le gérant relit, corrige, puis confirme.
     */
    public PropositionImportIa analyserAvecIa(DocumentAAnalyser document) {
        currentTenant.tenantId(); // refuse un utilisateur sans entreprise avant de payer un appel à l'IA
        DocumentAAnalyser normalise = normaliser(document);
        LocalDate aujourdhui = LocalDate.now(FUSEAU);
        return PropositionImportIa.depuis(extracteur.extraire(normalise, aujourdhui), aujourdhui);
    }

    /**
     * Seconde étape de l'import IA : crée les commandes relues par le gérant, en « tout ou rien »
     * comme l'import CSV. Le numéro de ligne des erreurs est la position dans la liste (1 = première).
     */
    @Transactional
    public RapportImport confirmerImportIa(List<CreerCommande> demandes) {
        UUID tenantId = currentTenant.tenantId();
        List<RapportImport.ErreurLigne> erreurs = new ArrayList<>();
        for (int i = 0; i < demandes.size(); i++) {
            CreerCommande d = demandes.get(i);
            if (d.debutCreneau() != null && d.finCreneau() != null && !d.debutCreneau().isBefore(d.finCreneau())) {
                erreurs.add(new RapportImport.ErreurLigne(i + 1, "Le début du créneau doit être avant la fin"));
            }
        }
        if (!erreurs.isEmpty()) {
            return new RapportImport(demandes.size(), 0, erreurs);
        }
        demandes.forEach(demande -> creer(tenantId, demande, SourceCommande.EMAIL_IA));
        return new RapportImport(demandes.size(), demandes.size(), List.of());
    }

    /** Un fichier texte (.txt, .eml) est lu comme du texte collé ; vérifie les types et les tailles. */
    private static DocumentAAnalyser normaliser(DocumentAAnalyser document) {
        String texte = document.aDuTexte() ? document.texte() : null;
        byte[] fichier = document.aUnFichier() ? document.fichier() : null;
        String type = document.typeMime() == null ? "" : document.typeMime().toLowerCase(Locale.ROOT);
        int pointVirgule = type.indexOf(';');
        if (pointVirgule >= 0) {
            type = type.substring(0, pointVirgule).strip();
        }

        if (fichier != null && (type.startsWith("text/") || type.equals("message/rfc822"))) {
            String contenu = new String(fichier, StandardCharsets.UTF_8);
            texte = texte == null ? contenu : texte + "\n\n" + contenu;
            fichier = null;
            type = null;
        } else if (fichier != null && !List.of("application/pdf", "image/jpeg", "image/png", "image/gif", "image/webp")
                .contains(type)) {
            throw new ImportIaException(415,
                "Format non pris en charge : envoie un PDF, une image (JPEG, PNG, GIF, WebP) ou un texte");
        }

        if (texte == null && fichier == null) {
            throw new ImportIaException(400, "Colle un texte ou joins un fichier");
        }
        if (texte != null && texte.length() > MAX_CARACTERES_TEXTE) {
            throw new ImportIaException(413, "Texte trop long (" + MAX_CARACTERES_TEXTE + " caractères maximum)");
        }
        return new DocumentAAnalyser(texte, fichier, fichier == null ? null : type);
    }

    private CommandeView creer(UUID tenantId, CreerCommande demande, SourceCommande source) {
        Client client = clients
            .findFirstByTenantIdAndNomIgnoreCaseAndAdresseIgnoreCase(tenantId, demande.clientNom(), demande.adresse())
            .orElseGet(() -> clients.save(new Client(tenantId, demande.clientNom(), demande.adresse(),
                demande.latitude(), demande.longitude())));
        String email = AdresseEmail.normaliser(demande.clientEmail());
        if (email != null) {
            client.definirEmail(email);
        }
        String telephone = telephone(demande.clientTelephone());
        if (telephone != null) {
            client.definirTelephone(telephone);
        }

        Commande commande = commandes.save(new Commande(tenantId, client.getId(), demande.dateLivraison(),
            demande.debutCreneau(), demande.finCreneau(), source, demande.notes()));

        events.publishEvent(new CommandeCreee(commande.getId(), tenantId, commande.getDateLivraison()));
        return CommandeView.of(commande, client);
    }

    @Transactional(readOnly = true)
    public List<CommandeView> listerPourLe(LocalDate date) {
        UUID tenantId = currentTenant.tenantId();
        List<Commande> duJour = commandes.findByTenantIdAndDateLivraisonOrderByCreeLe(tenantId, date);
        return enVues(duJour);
    }

    /**
     * Coordonnées du client de chaque commande, pour les notifications. Sans utilisateur connecté
     * (appelé depuis un consommateur Kafka) : l'entreprise est donnée explicitement.
     */
    @Transactional(readOnly = true)
    public Map<UUID, ContactClient> contactsDesCommandes(UUID tenantId, Collection<UUID> commandeIds) {
        if (commandeIds.isEmpty()) {
            return Map.of();
        }
        List<Commande> trouvees = commandes.findByTenantIdAndIdIn(tenantId, commandeIds);
        Map<UUID, Client> clientsParId = clients.findAllById(trouvees.stream().map(Commande::getClientId).toList())
            .stream()
            .collect(Collectors.toMap(Client::getId, Function.identity()));
        Map<UUID, ContactClient> resultat = new HashMap<>();
        for (Commande commande : trouvees) {
            Client client = clientsParId.get(commande.getClientId());
            if (client != null) {
                resultat.put(commande.getId(), new ContactClient(client.getNom(), client.getAdresse(), client.getEmail(),
                    client.getTelephone()));
            }
        }
        return resultat;
    }

    /**
     * Position du client de chaque commande, pour la carte de suivi.
     * Les commandes dont le client n'est pas localisé sont absentes du résultat.
     */
    @Transactional(readOnly = true)
    public Map<UUID, Coordonnees> coordonneesDesCommandes(UUID tenantId, Collection<UUID> commandeIds) {
        if (commandeIds.isEmpty()) {
            return Map.of();
        }
        List<Commande> trouvees = commandes.findByTenantIdAndIdIn(tenantId, commandeIds);
        Map<UUID, Client> clientsParId = clients.findAllById(trouvees.stream().map(Commande::getClientId).toList())
            .stream()
            .collect(Collectors.toMap(Client::getId, Function.identity()));
        Map<UUID, Coordonnees> resultat = new HashMap<>();
        for (Commande commande : trouvees) {
            Client client = clientsParId.get(commande.getClientId());
            if (client != null && client.estLocalise()) {
                resultat.put(commande.getId(), new Coordonnees(client.getLatitude(), client.getLongitude()));
            }
        }
        return resultat;
    }

    /**
     * Commandes à planifier d'une date, avec la position de leur client. Les clients sans
     * coordonnées sont géocodés et leur position est enregistrée pour les fois suivantes.
     * Pas de transaction englobante : on ne garde pas de connexion ouverte pendant les appels HTTP.
     */
    public List<CommandeALivrer> aPlanifierAvecPosition(UUID tenantId, LocalDate date) {
        List<Commande> aPlanifier = commandes.findByTenantIdAndDateLivraisonOrderByCreeLe(tenantId, date).stream()
            .filter(c -> c.getStatut() == StatutCommande.A_PLANIFIER)
            .toList();
        Map<UUID, Client> clientsParId = clients.findAllById(aPlanifier.stream().map(Commande::getClientId).toList())
            .stream()
            .collect(Collectors.toMap(Client::getId, Function.identity()));

        clientsParId.values().stream()
            .filter(client -> !client.estLocalise())
            .forEach(client -> geocodeur.localiser(client.getAdresse()).ifPresent(p -> {
                client.localiser(p.latitude(), p.longitude());
                clients.save(client);
            }));

        return aPlanifier.stream()
            .map(c -> {
                Client client = clientsParId.get(c.getClientId());
                return new CommandeALivrer(c.getId(), client.getNom(), client.getAdresse(),
                    client.getLatitude(), client.getLongitude(), c.getDebutCreneau(), c.getFinCreneau(),
                    client.getTempsServiceMinutes());
            })
            .toList();
    }

    /**
     * Passe les commandes au statut PLANIFIEE et les renvoie dans l'ordre demandé.
     * Utilisé par le module tournees lors de la création d'une tournée.
     */
    @Transactional
    public List<CommandeView> reserverPourTournee(UUID tenantId, List<UUID> ids) {
        Map<UUID, Commande> trouvees = commandes.findByTenantIdAndIdIn(tenantId, ids).stream()
            .collect(Collectors.toMap(Commande::getId, Function.identity()));

        if (trouvees.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Commande introuvable dans cette entreprise");
        }

        List<Commande> ordonnees = ids.stream().map(trouvees::get).toList();
        try {
            ordonnees.forEach(Commande::planifier);
        } catch (IllegalStateException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, e.getMessage());
        }
        return enVues(ordonnees);
    }

    private List<CommandeView> enVues(List<Commande> liste) {
        Map<UUID, Client> clientsParId = clients.findAllById(liste.stream().map(Commande::getClientId).toList())
            .stream()
            .collect(Collectors.toMap(Client::getId, Function.identity()));
        return liste.stream()
            .map(c -> CommandeView.of(c, clientsParId.get(c.getClientId())))
            .toList();
    }

    private static String telephone(String saisi) {
        try {
            return NumeroTelephone.normaliser(saisi);
        } catch (IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, e.getMessage());
        }
    }
}

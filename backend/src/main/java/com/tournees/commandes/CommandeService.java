package com.tournees.commandes;

import java.time.LocalDate;
import java.util.List;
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

    CommandeService(CommandeRepository commandes, ClientRepository clients,
                    CurrentTenant currentTenant, ApplicationEventPublisher events) {
        this.commandes = commandes;
        this.clients = clients;
        this.currentTenant = currentTenant;
        this.events = events;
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

    private CommandeView creer(UUID tenantId, CreerCommande demande, SourceCommande source) {
        Client client = clients
            .findFirstByTenantIdAndNomIgnoreCaseAndAdresseIgnoreCase(tenantId, demande.clientNom(), demande.adresse())
            .orElseGet(() -> clients.save(new Client(tenantId, demande.clientNom(), demande.adresse(),
                demande.latitude(), demande.longitude())));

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
}

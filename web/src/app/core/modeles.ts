/** Types des échanges avec l'API (voir http://localhost:8080/swagger-ui.html). */

export type StatutCommande = 'A_PLANIFIER' | 'PLANIFIEE' | 'LIVREE' | 'ANNULEE' | string;
export type SourceCommande = 'MANUELLE' | 'CSV' | 'EMAIL_IA' | string;

export interface Commande {
  id: string;
  clientId: string;
  clientNom: string;
  adresse: string;
  dateLivraison: string;
  debutCreneau: string | null;
  finCreneau: string | null;
  statut: StatutCommande;
  source: SourceCommande;
  notes: string | null;
  /** E-mail du client, pour le prévenir de sa livraison. */
  clientEmail: string | null;
  /** Portable du client (+33…), pour le prévenir par SMS. */
  clientTelephone: string | null;
}

/** Corps de POST /api/commandes et des commandes confirmées par l'import IA. */
export interface CreerCommande {
  clientNom: string;
  adresse: string;
  dateLivraison: string;
  debutCreneau?: string | null;
  finCreneau?: string | null;
  notes?: string | null;
  clientEmail?: string | null;
  clientTelephone?: string | null;
}

export interface RapportImport {
  lignesLues: number;
  importees: number;
  erreurs: { ligne: number; message: string }[];
  reussi?: boolean;
}

export interface CommandeProposee {
  clientNom: string | null;
  adresse: string | null;
  dateLivraison: string | null;
  debutCreneau: string | null;
  finCreneau: string | null;
  notes: string | null;
  clientEmail: string | null;
  clientTelephone: string | null;
  complete: boolean;
  alertes: string[];
}

/** Tableau de bord du gérant : GET /api/tableau-de-bord?du=&au=. Taux en % (0–100). */
export interface Indicateurs {
  tournees: number;
  arrets: number;
  livrees: number;
  nonLivrees: number;
  enAttente: number;
  tauxReussite: number | null;
  ponctualite: number | null;
  /** Minutes entre l'heure prévue et la livraison : positif = retard. */
  ecartMoyenMinutes: number | null;
}

export interface TableauDeBord {
  du: string;
  au: string;
  totaux: Indicateurs;
  parJour: { date: string; livrees: number; nonLivrees: number; enAttente: number }[];
  echecsParMotif: { motif: string; nombre: number }[];
  parChauffeur: { chauffeurId: string; nom: string; indicateurs: Indicateurs }[];
}

/** Page publique du client : GET /api/public/suivi/{jeton}. */
export type EtatSuiviClient = 'PREVUE' | 'EN_ROUTE' | 'LIVREE' | 'NON_LIVREE' | 'ANNULEE' | string;

export interface SuiviClient {
  entreprise: string;
  clientNom: string;
  adresse: string;
  date: string;
  debutCreneau: string | null;
  finCreneau: string | null;
  etat: EtatSuiviClient;
  heureEstimee: string | null;
  arretsAvant: number;
  livreeLe: string | null;
  nomReceptionnaire: string | null;
  motifEchec: string | null;
  misAJourLe: string;
}

export interface PropositionImportIa {
  commandes: CommandeProposee[];
  remarques: string[];
}

export interface Chauffeur {
  id: string;
  nom: string;
  telephone: string | null;
}

export interface Vehicule {
  id: string;
  immatriculation: string;
  capaciteKg: number;
}

export interface EnregistrerVehicule {
  immatriculation: string;
  capaciteKg: number | null;
}

export interface Arret {
  id: string;
  rang: number;
  commandeId: string;
  clientNom: string;
  adresse: string;
  debutCreneau: string | null;
  finCreneau: string | null;
  eta: string | null;
  statut: string;
  livreLe: string | null;
  /** Jeton du lien de suivi envoyé au client. */
  jetonSuivi?: string;
}

export interface Tournee {
  id: string;
  date: string;
  chauffeurId: string;
  vehiculeId: string | null;
  statut: string;
  progression: string;
  arrets: Arret[];
}

export interface CreerTournee {
  date: string;
  chauffeurId: string;
  vehiculeId?: string | null;
  commandeIds: string[];
  /** Heure prévue de chaque arrêt (HH:MM), dans l'ordre de commandeIds. */
  heuresPrevues?: string[] | null;
}

export interface ArretPropose {
  commandeId: string;
  clientNom: string;
  adresse: string;
  heurePrevue: string | null;
  debutCreneau: string | null;
  finCreneau: string | null;
  retardMinutes: number;
}

export interface TourneeProposee {
  chauffeurId: string;
  chauffeurNom: string;
  /** Véhicule libre proposé ; le gérant peut le changer avant de valider. */
  vehiculeId: string | null;
  immatriculation: string | null;
  depart: string;
  retour: string | null;
  distanceKm: number;
  conduiteMinutes: number;
  arrets: ArretPropose[];
}

export interface PropositionTournees {
  date: string;
  tournees: TourneeProposee[];
  nonPlanifiees: { commandeId: string; clientNom: string; adresse: string; raison: string }[];
  remarques: string[];
  trajetsEstimes: boolean;
  realisable: boolean;
}

/** Carte de suivi du gérant (GET /api/suivi). */
export interface SuiviDuJour {
  date: string;
  /** null si le dépôt n'est pas localisé */
  depot: PointCarte | null;
  tournees: TourneeSuivie[];
}

export interface PointCarte {
  libelle: string;
  latitude: number;
  longitude: number;
}

export interface PositionChauffeur {
  latitude: number;
  longitude: number;
  precisionMetres: number | null;
  horodatage: string;
}

export interface TourneeSuivie {
  id: string;
  chauffeurId: string;
  chauffeurNom: string;
  immatriculation: string | null;
  statut: string;
  progression: string;
  /** null si le chauffeur n'a jamais envoyé de position */
  position: PositionChauffeur | null;
  arrets: ArretSuivi[];
}

export interface ArretSuivi {
  id: string;
  rang: number;
  clientNom: string;
  adresse: string;
  statut: string;
  debutCreneau: string | null;
  finCreneau: string | null;
  eta: string | null;
  livreLe: string | null;
  /** null si l'adresse n'a pas pu être localisée */
  latitude: number | null;
  longitude: number | null;
}

/** Fiche d'un arrêt pour le gérant (GET /api/arrets/{id}). */
export interface DetailArret {
  id: string;
  tourneeId: string;
  rang: number;
  clientNom: string;
  adresse: string;
  statut: string;
  debutCreneau: string | null;
  finCreneau: string | null;
  eta: string | null;
  /** null si l'arrêt n'a pas été livré */
  livraison: LivraisonEffectuee | null;
  /** null si aucun problème n'a été signalé */
  incident: IncidentSignale | null;
}

export interface LivraisonEffectuee {
  horodatage: string;
  nomReceptionnaire: string | null;
  commentaire: string | null;
  /** lieu où le chauffeur a validé, null si le téléphone ne l'a pas donné */
  latitude: number | null;
  longitude: number | null;
  photo: boolean;
  signature: boolean;
}

export interface IncidentSignale {
  type: string;
  commentaire: string | null;
  horodatage: string;
}

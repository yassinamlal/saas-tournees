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
}

/** Corps de POST /api/commandes et des commandes confirmées par l'import IA. */
export interface CreerCommande {
  clientNom: string;
  adresse: string;
  dateLivraison: string;
  debutCreneau?: string | null;
  finCreneau?: string | null;
  notes?: string | null;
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
  complete: boolean;
  alertes: string[];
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

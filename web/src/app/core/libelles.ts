/** Libellés affichés pour les valeurs renvoyées par l'API. */

export const LIBELLES_STATUT: Record<string, string | undefined> = {
  A_VALIDER: 'À valider',
  A_PLANIFIER: 'À planifier',
  PLANIFIEE: 'Planifiée',
  LIVREE: 'Livrée',
  ANNULEE: 'Annulée',
};

export const LIBELLES_SOURCE: Record<string, string | undefined> = {
  MANUELLE: 'Saisie',
  CSV: 'Import CSV',
  EMAIL_IA: 'Import IA',
};

export const LIBELLES_ARRET: Record<string, string | undefined> = {
  PLANIFIE: 'Planifié',
  EN_ROUTE: 'En route',
  LIVRE: 'Livré',
  ECHEC: 'Échec',
  ANNULE: 'Annulé',
};

export const LIBELLES_TOURNEE: Record<string, string | undefined> = {
  PUBLIEE: 'Publiée',
  EN_COURS: 'En cours',
  TERMINEE: 'Terminée',
};

export const LIBELLES_INCIDENT: Record<string, string | undefined> = {
  CLIENT_ABSENT: 'Client absent',
  REFUS: 'Livraison refusée',
  ADRESSE_INTROUVABLE: 'Adresse introuvable',
  AUTRE: 'Autre problème',
};

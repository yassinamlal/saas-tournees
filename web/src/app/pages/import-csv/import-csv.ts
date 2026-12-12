import { Component, inject, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { RouterLink } from '@angular/router';

import { Api, messageErreur } from '../../core/api';
import { RapportImport } from '../../core/modeles';

@Component({
  selector: 'app-import-csv',
  imports: [RouterLink],
  templateUrl: './import-csv.html',
})
export class ImportCsv {
  private readonly api = inject(Api);

  protected readonly fichier = signal<File | null>(null);
  protected readonly envoi = signal(false);
  protected readonly rapport = signal<RapportImport | null>(null);
  protected readonly erreur = signal<string | null>(null);

  protected choisir(evenement: Event): void {
    const input = evenement.target as HTMLInputElement;
    this.fichier.set(input.files?.[0] ?? null);
    this.rapport.set(null);
    this.erreur.set(null);
  }

  protected importer(): void {
    const fichier = this.fichier();
    if (!fichier) {
      return;
    }
    this.envoi.set(true);
    this.rapport.set(null);
    this.erreur.set(null);
    this.api.importerCsv(fichier).subscribe({
      next: (rapport) => {
        this.rapport.set(rapport);
        this.envoi.set(false);
      },
      error: (e: unknown) => {
        // 422 : le fichier a des erreurs, le rapport les liste
        if (e instanceof HttpErrorResponse && e.status === 422 && e.error?.erreurs) {
          this.rapport.set(e.error as RapportImport);
        } else {
          this.erreur.set(messageErreur(e));
        }
        this.envoi.set(false);
      },
    });
  }
}

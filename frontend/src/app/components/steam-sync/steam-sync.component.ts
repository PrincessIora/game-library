import { CommonModule } from '@angular/common';
import { Component, DestroyRef, OnInit, inject, output, signal } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { Subscription, finalize, switchMap, takeWhile, timer } from 'rxjs';

import { SteamAccountService } from '../../services/steam-account.service';
import { SteamAccount, SteamSyncResult } from '../../models/steam-account.model';

const STATUS_POLL_MS = 4000;

/**
 * Connect a Steam account and sync its library into the collection.
 * Emits librarySynced after a sync, and again once background details
 * (genres, achievements) finish, so the parent can reload.
 */
@Component({
  selector: 'app-steam-sync',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './steam-sync.component.html',
  styleUrl: './steam-sync.component.scss',
})
export class SteamSyncComponent implements OnInit {
  private readonly destroyRef = inject(DestroyRef);
  private readonly steamAccountService = inject(SteamAccountService);

  librarySynced = output<void>();

  account = signal<SteamAccount | null>(null);
  loadingAccount = signal(true);
  linking = signal(false);
  syncing = signal(false);
  confirmingUnlink = signal(false);

  errorMessage = signal('');
  result = signal<SteamSyncResult | null>(null);
  pendingDetails = signal(0);
  detailsFailed = signal(0);
  pendingImports = signal(0);
  achievementsPrivate = signal(false);

  private pollSub?: Subscription;

  constructor() {
    this.destroyRef.onDestroy(() => this.pollSub?.unsubscribe());
  }

  ngOnInit(): void {
    this.steamAccountService
      .getAccount()
      .pipe(finalize(() => this.loadingAccount.set(false)))
      .subscribe({
        next: (account) => {
          this.account.set(account);
          if (account) this.checkStatus();
        },
        error: (error) => this.errorMessage.set(this.messageFor(error, 'Could not load your Steam connection.')),
      });
  }

  link(input: HTMLInputElement): void {
    const profile = input.value.trim();
    if (!profile || this.linking()) return;

    this.linking.set(true);
    this.errorMessage.set('');

    this.steamAccountService
      .link(profile)
      .pipe(finalize(() => this.linking.set(false)))
      .subscribe({
        next: (account) => {
          this.account.set(account);
          input.value = '';
        },
        error: (error) => this.errorMessage.set(this.messageFor(error, 'Could not connect that Steam account.')),
      });
  }

  sync(): void {
    if (this.syncing()) return;

    this.syncing.set(true);
    this.errorMessage.set('');
    this.result.set(null);
    this.detailsFailed.set(0);
    this.achievementsPrivate.set(false);

    this.steamAccountService
      .sync()
      .pipe(finalize(() => this.syncing.set(false)))
      .subscribe({
        next: (result) => {
          this.result.set(result);
          this.librarySynced.emit();
          if (result.detailsPending > 0 || result.achievementImportsQueued > 0) {
            this.pendingDetails.set(result.detailsPending);
            this.pendingImports.set(result.achievementImportsQueued);
            this.pollStatus();
          }
        },
        error: (error) => this.errorMessage.set(this.messageFor(error, 'Could not sync your Steam library.')),
      });
  }

  unlink(): void {
    this.steamAccountService.unlink().subscribe({
      next: () => {
        this.pollSub?.unsubscribe();
        this.account.set(null);
        this.result.set(null);
        this.pendingDetails.set(0);
        this.pendingImports.set(0);
        this.achievementsPrivate.set(false);
        this.confirmingUnlink.set(false);
      },
      error: (error) => this.errorMessage.set(this.messageFor(error, 'Could not disconnect Steam.')),
    });
  }

  // On load, pick up a background run still going from an earlier sync.
  private checkStatus(): void {
    this.steamAccountService.status().subscribe({
      next: (status) => {
        if (status.inProgress) {
          this.pendingDetails.set(status.pending);
          this.pendingImports.set(status.achievementImportsPending);
          this.pollStatus();
        }
      },
      error: () => {},
    });
  }

  private pollStatus(): void {
    this.pollSub?.unsubscribe();
    this.pollSub = timer(STATUS_POLL_MS, STATUS_POLL_MS)
      .pipe(
        switchMap(() => this.steamAccountService.status()),
        takeWhile(status => status.inProgress, true),
      )
      .subscribe({
        next: (status) => {
          this.pendingDetails.set(status.pending);
          this.pendingImports.set(status.achievementImportsPending);
          this.achievementsPrivate.set(status.achievementsPrivate);
          if (!status.inProgress) {
            // Anything still pending now failed on Steam's side this round.
            this.detailsFailed.set(status.pending);
            this.pendingDetails.set(0);
            this.pendingImports.set(0);
            this.librarySynced.emit();
          }
        },
        error: () => {
          this.pendingDetails.set(0);
          this.pendingImports.set(0);
        },
      });
  }

  private messageFor(error: unknown, fallback: string): string {
    if (error instanceof HttpErrorResponse) {
      if (error.status === 401) return 'Your session has expired. Please sign in again.';
      const apiMessage = error.error?.fieldErrors?.profile ?? error.error?.message;
      if (typeof apiMessage === 'string' && apiMessage) return apiMessage;
    }
    return fallback;
  }
}

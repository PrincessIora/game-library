import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';

import { SteamService } from '../../services/steam.service';
import { GameDetails } from '../../models/game-details.model';

import { AuthService } from '../../services/auth.service';
import { CollectionService } from '../../services/collection.service';
import { OwnershipStatus, PlayStatus } from '../../models/collection.model';
import { SteamUrlPipe } from '../../pipes/steam-url.pipe';

@Component({
  selector: 'app-game-details',
  standalone: true,
  imports: [CommonModule, RouterLink, SteamUrlPipe],
  templateUrl: './game-details.component.html',
  styleUrl: './game-details.component.scss',
})
export class GameDetailsComponent implements OnInit {
  game = signal<GameDetails | null>(null);
  loading = signal(false);
  errorMessage = signal('');

  protected appId = 0;

  constructor(
    private route: ActivatedRoute,
    private steamService: SteamService,
    public authService: AuthService,
    private collectionService: CollectionService,
  ) {}

  ngOnInit(): void {
    const id = Number(this.route.snapshot.paramMap.get('id'));

    if (!Number.isInteger(id) || id <= 0) {
      this.errorMessage.set('This game has an invalid Steam App ID.');
      return;
    }

    this.appId = id;
    this.loadGameDetails();
  }

  loadGameDetails(): void {
    this.loading.set(true);
    this.errorMessage.set('');
    this.game.set(null);

    this.steamService
      .getGameDetails(this.appId)
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: (details) => {
          if (!details) {
            this.errorMessage.set('Game details could not be found.');
            return;
          }

          this.game.set(details);
        },
        error: (error) => {
          console.error('Failed to load game details:', error);

          if (error.status === 404) {
            this.errorMessage.set('We could not find details for this game on Steam.');
          } else {
            this.errorMessage.set(
              'Could not load game details. Check that the backend is running and try again.',
            );
          }
        },
      });
  }

  addingToCollection = signal(false);
  collectionMessage = signal('');
  collectionError = signal('');

  ownershipStatus: OwnershipStatus = 'OWNED';
  playStatus: PlayStatus = 'NOT_YET_PLAYED';

  addToCollection(): void {
    if (!this.authService.isAuthenticated()) {
      this.collectionError.set('Please sign in to add games.');
      return;
    }

    if (this.addingToCollection()) return;

    this.addingToCollection.set(true);
    this.collectionMessage.set('');
    this.collectionError.set('');

    this.collectionService
      .addGame({
        steamAppId: this.appId,
        ownershipStatus: this.ownershipStatus,
        playStatus: this.playStatus,
      })
      .pipe(finalize(() => this.addingToCollection.set(false)))
      .subscribe({
        next: () => {
          this.collectionMessage.set('Game added to your collection! ♡');
        },
        error: (error) => {
          this.collectionError.set(
            error.status === 400
              ? typeof error.error === 'string'
                ? error.error
                : 'This game could not be added.'
              : error.status === 401
                ? 'Please sign in to add games.'
                : 'Could not add this game. Please try again.',
          );
        },
      });
  }
}

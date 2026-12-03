import { CommonModule } from '@angular/common';
import { Component, OnInit, computed, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { HttpErrorResponse } from '@angular/common/http';
import { finalize } from 'rxjs';

import { GoalService } from '../../services/goal.service';
import { CollectionService } from '../../services/collection.service';
import { GAME_GOAL_TYPES, Goal, GoalRequest, GoalType } from '../../models/goal.model';
import { ApiError, CollectionEntry } from '../../models/collection.model';

interface GoalTypeOption {
  type: GoalType;
  label: string;
  hint: string;
}

@Component({
  selector: 'app-goals',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink],
  templateUrl: './goals.component.html',
  styleUrl: './goals.component.scss'
})
export class GoalsComponent implements OnInit {
  readonly typeOptions: GoalTypeOption[] = [
    { type: 'FINISH_GAME', label: 'Finish a game', hint: 'Done when you mark it as played.' },
    { type: 'GAME_ACHIEVEMENTS', label: "Complete a game's achievements", hint: 'Reach a percentage of one game\'s achievements.' },
    { type: 'FINISH_COUNT', label: 'Finish a number of games', hint: 'Counts games you mark as played from now on.' },
    { type: 'ACHIEVEMENT_COUNT', label: 'Unlock a number of achievements', hint: 'Counts achievements unlocked from now on, in any game.' },
  ];

  goals = signal<Goal[]>([]);
  collection = signal<CollectionEntry[]>([]);
  loading = signal(false);
  loaded = signal(false);
  errorMessage = signal('');
  deletingId = signal<number | null>(null);

  // Form
  showForm = signal(false);
  formType = signal<GoalType>('FINISH_GAME');
  formGame = signal<number | null>(null);
  formTarget = signal<number | null>(null);
  formDeadline = signal('');
  saving = signal(false);
  formError = signal('');

  readonly today = new Date().toISOString().slice(0, 10);

  activeGoals = computed(() => this.goals().filter(g => g.status !== 'COMPLETED'));
  completedGoals = computed(() => this.goals().filter(g => g.status === 'COMPLETED'));

  needsGame = computed(() => GAME_GOAL_TYPES.includes(this.formType()));
  selectedHint = computed(() => this.typeOptions.find(o => o.type === this.formType())?.hint ?? '');

  // Finished games can't be a "finish" goal; anything can be an achievement goal.
  gameOptions = computed(() => {
    const games = this.collection();
    return this.formType() === 'FINISH_GAME'
      ? games.filter(g => g.playStatus !== 'PLAYED')
      : games;
  });

  constructor(
    private goalService: GoalService,
    private collectionService: CollectionService,
    private route: ActivatedRoute
  ) {}

  ngOnInit(): void {
    // e.g. /goals?type=FINISH_GAME&game=1145360 from the play-next page.
    const params = this.route.snapshot.queryParamMap;
    const type = params.get('type') as GoalType | null;
    const game = Number(params.get('game'));
    if (type && this.typeOptions.some(o => o.type === type)) {
      this.openForm(type);
      if (game) this.formGame.set(game);
    }

    this.loadGoals();
    this.collectionService.getMyCollection({ sort: 'title' }).subscribe({
      next: entries => this.collection.set(entries),
      error: error => console.error('Could not load collection for goals:', error)
    });
  }

  loadGoals(): void {
    this.loading.set(true);
    this.errorMessage.set('');

    this.goalService.getGoals()
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: goals => {
          this.goals.set(goals);
          this.loaded.set(true);
        },
        error: error => {
          console.error('Could not load goals:', error);
          this.errorMessage.set(error?.status === 401 || !(error instanceof HttpErrorResponse)
            ? 'Please sign in to see your goals.'
            : 'Could not load your goals. Please try again.');
        }
      });
  }

  openForm(type: GoalType = 'FINISH_GAME'): void {
    this.formType.set(type);
    this.formGame.set(null);
    this.formTarget.set(this.defaultTarget(type));
    this.formDeadline.set('');
    this.formError.set('');
    this.showForm.set(true);
  }

  onTypeChange(type: GoalType): void {
    this.formType.set(type);
    this.formTarget.set(this.defaultTarget(type));
    // A finished game picked for an achievement goal can't be finished again.
    if (type === 'FINISH_GAME' && !this.gameOptions().some(g => g.steamAppId === this.formGame())) {
      this.formGame.set(null);
    }
  }

  submit(): void {
    if (this.saving()) return;
    this.formError.set('');

    const type = this.formType();
    if (this.needsGame() && !this.formGame()) {
      this.formError.set('Choose a game from your collection.');
      return;
    }
    if (type !== 'FINISH_GAME' && !this.formTarget()) {
      this.formError.set(type === 'GAME_ACHIEVEMENTS' ? 'Enter a percentage from 1 to 100.' : 'Enter how many you\'re aiming for.');
      return;
    }

    const request: GoalRequest = {
      type,
      steamAppId: this.needsGame() ? this.formGame() : null,
      target: type === 'FINISH_GAME' ? null : this.formTarget(),
      deadline: this.formDeadline() || null
    };

    this.saving.set(true);
    this.goalService.createGoal(request)
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: goal => {
          this.goals.update(goals => [goal, ...goals]);
          this.showForm.set(false);
        },
        error: error => this.formError.set(this.describeError(error, 'Could not save this goal.'))
      });
  }

  deleteGoal(goal: Goal): void {
    if (this.deletingId() !== null) return;
    if (!confirm(`Remove the goal "${goal.description}"?`)) return;

    this.deletingId.set(goal.id);
    this.goalService.deleteGoal(goal.id)
      .pipe(finalize(() => this.deletingId.set(null)))
      .subscribe({
        next: () => this.goals.update(goals => goals.filter(g => g.id !== goal.id)),
        error: error => this.errorMessage.set(this.describeError(error, 'Could not remove this goal.'))
      });
  }

  deadlineLabel(goal: Goal): string {
    if (goal.daysLeft === null) return '';
    if (goal.status === 'COMPLETED') return '';
    if (goal.daysLeft < 0) {
      const days = -goal.daysLeft;
      return `${days} ${days === 1 ? 'day' : 'days'} overdue`;
    }
    if (goal.daysLeft === 0) return 'Due today';
    return `${goal.daysLeft} ${goal.daysLeft === 1 ? 'day' : 'days'} left`;
  }

  trackById(_: number, goal: Goal): number {
    return goal.id;
  }

  private defaultTarget(type: GoalType): number | null {
    switch (type) {
      case 'GAME_ACHIEVEMENTS': return 100;
      case 'FINISH_COUNT': return 3;
      case 'ACHIEVEMENT_COUNT': return 10;
      default: return null;
    }
  }

  private describeError(error: unknown, fallback: string): string {
    if (error instanceof HttpErrorResponse) {
      if (error.status === 401) return 'Your session has expired. Please sign in again.';
      const body = error.error as Partial<ApiError> | null;
      const fields = Object.values(body?.fieldErrors ?? {});
      if (fields.length) return fields.join(' ');
      if (body?.message) return body.message;
    }
    return `${fallback} Please try again.`;
  }
}

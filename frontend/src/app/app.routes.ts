
import { Routes } from '@angular/router';

import { AuthComponent } from './pages/auth/auth.component';
import { HomeComponent } from './pages/home/home.component';
import { GameSearchComponent } from './pages/game-search/game-search.component';
import { GameDetailsComponent } from './pages/game-details/game-details.component';
import { AchievementsComponent } from './pages/achievements/achievements.component';
import { CollectionComponent } from './pages/collection/collection.component';
import { FriendsComponent } from './pages/friends/friends.component';
import { GoalsComponent } from './pages/goals/goals.component';
import { PlayNextComponent } from './pages/play-next/play-next.component';

export const routes: Routes = [
  { path: 'login', component: AuthComponent },
  { path: 'register', component: AuthComponent },

  { path: 'home', component: HomeComponent },
  { path: 'games/search', component: GameSearchComponent },
  { path: 'games/:id/achievements', component: AchievementsComponent },
  { path: 'games/:id', component: GameDetailsComponent },
  { path: 'collection', component: CollectionComponent },
  { path: 'play-next', component: PlayNextComponent },
  { path: 'goals', component: GoalsComponent },
  { path: 'friends', component: FriendsComponent },
  { path: 'friends/:steamId', component: FriendsComponent },

  { path: '', redirectTo: 'login', pathMatch: 'full' },
  { path: '**', redirectTo: 'login' }



];

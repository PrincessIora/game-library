
import { environment } from '../../environments/environment';
import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable } from 'rxjs';
import { SteamGame } from '../models/steam-game.model';
import { GameDetails } from '../models/game-details.model';
import { Achievement } from '../models/achievement.model';

@Injectable({
  providedIn: 'root'
})
export class SteamService {
  private readonly apiUrl = `${environment.apiUrl}/api/steam`;

  constructor(private http: HttpClient) {}

  searchGames(term: string): Observable<SteamGame[]> {
    const params = new HttpParams().set('term', term);

    return this.http.get<SteamGame[]>(
      `${this.apiUrl}/search`,
      { params }
    );
  }

  getGameDetails(appId: number): Observable<GameDetails> {
    const params = new HttpParams().set('appId', appId);
    return this.http.get<GameDetails>(
      `${this.apiUrl}/appdetails`,
      { params }
    );
  }

  getAchievements(appId: number): Observable<Achievement[]> {
    const params = new HttpParams().set('appId', appId);
    return this.http.get<Achievement[]>(
      `${this.apiUrl}/achievements`,
      { params }
    );
  }

}

import {inject, Injectable} from '@angular/core';
import {HttpClient, HttpParams} from '@angular/common/http';
import {environment} from '../../../environments/environment';
import {Analytics, Change} from '../models/insights.model';

@Injectable({providedIn: 'root'})
export class InsightsService {
  private readonly http = inject(HttpClient);
  private readonly base = environment.apiUrl + '/v1';

  history(groupId: number, before?: number) {
    let params = new HttpParams();
    if (groupId) params = params.set('groupId', groupId);
    if (before) params = params.set('before', before);
    return this.http.get<Change[]>(this.base + '/activity', {params});
  }

  undo(id: number) {
    return this.http.post<void>(this.base + '/activity/' + id + '/undo', {});
  }

  analytics() {
    return this.http.get<Analytics>(this.base + '/analytics');
  }
}

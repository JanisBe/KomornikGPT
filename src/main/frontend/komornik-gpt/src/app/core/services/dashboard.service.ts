import {HttpClient} from '@angular/common/http';
import {inject, Injectable} from '@angular/core';
import {environment} from '../../../environments/environment';
import {Dashboard} from '../models/dashboard.model';

@Injectable({providedIn: 'root'})
export class DashboardService {
  private readonly http = inject(HttpClient);

  load(pln: boolean) {
    return this.http.get<Dashboard>(`${environment.apiUrl}/v1/dashboard`, {params: {pln}});
  }
}

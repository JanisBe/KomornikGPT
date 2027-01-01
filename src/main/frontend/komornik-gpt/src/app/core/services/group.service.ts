import {GroupStyle} from './group-style.service';
import {inject, Injectable} from '@angular/core';
import {HttpClient} from '@angular/common/http';
import {DashboardService} from './dashboard.service';
import {catchError, forkJoin, map, Observable, of} from 'rxjs';
import {CreateGroupRequest, Group, GroupResponse, UpdateGroupRequest} from '../models/group.model';
import {environment} from '../../../environments/environment';

@Injectable({
  providedIn: 'root'
})
export class GroupService {
  private readonly apiUrl = `${environment.apiUrl}/groups`;
  private readonly http = inject(HttpClient);

  preferences() {
    return this.http.get<GroupStyle[]>(environment.apiUrl + '/v1/groups/preferences');
  }

  savePreference(value: GroupStyle) {
    return this.http.put<GroupStyle>(environment.apiUrl + '/v1/groups/preferences', value);
  }

  getGroups(): Observable<Group[]> {
    return this.http.get<GroupResponse[]>(this.apiUrl).pipe(
      map(groups => groups.map(group => this.mapGroupResponse(group)))
    );
  }

  getGroup(id: number, viewToken?: string | null): Observable<Group> {
    let url = `${this.apiUrl}/${id}`;
    if (viewToken) {
      url += '?viewToken=' + viewToken;
    }
    return this.http.get<GroupResponse>(url).pipe(
      map(group => this.mapGroupResponse(group))
    );
  }

  createGroup(request: CreateGroupRequest): Observable<Group> {
    return this.http.post<GroupResponse>(this.apiUrl, request).pipe(
      map(group => this.mapGroupResponse(group))
    );
  }

  updateGroup(id: number, request: UpdateGroupRequest): Observable<Group> {
    return this.http.put<Group>(`${this.apiUrl}/${id}`, request).pipe(
      map(group => this.mapGroupResponse(group))
    );
  }

  private readonly dashboard = inject(DashboardService);

  getMyGroups(withBalances = false): Observable<Group[]> {
    const memberships = this.http.get<Group[]>(`${this.apiUrl}/my`).pipe(
      map(groups => groups.map(group => this.mapGroupResponse(group)))
    );
    if (!withBalances) return memberships;
    return forkJoin([memberships, this.dashboard.load(false).pipe(catchError(() => of(null)))]).pipe(
      map(([groups, dashboard]) => {
        const balances = new Map(dashboard?.groups.map(group => [group.id, group.balances]));
        return groups.map(group => ({...group, balances: balances.get(group.id)}));
      })
    );
  }

  private mapGroupResponse(group: Group): Group {
    return {
      ...group,
      members: group.members ?? group.members ?? [],
      createdAt: group.createdAt ? new Date(group.createdAt) : undefined,
      updatedAt: group.updatedAt ? new Date(group.updatedAt) : undefined,
      isPublic: group.isPublic ?? group.isPublic ?? false
    };
  }

  deleteGroup(id: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }
}

import {Injectable, signal} from '@angular/core';

export interface GroupStyle {
  groupId: number;
  pinned: boolean;
  archived: boolean;
  icon: string;
  color: string;
}

@Injectable({providedIn: 'root'})
export class GroupStyleService {
  private readonly preferences = signal(new Map<number, GroupStyle>());

  replace(items: GroupStyle[]) {
    this.preferences.set(new Map(items.map(item => [item.groupId, item])));
  }

  update(item: GroupStyle) {
    this.preferences.update(current => new Map(current).set(item.groupId, item));
  }

  get(id: number): GroupStyle {
    return this.preferences().get(id) ?? {groupId: id, pinned: false, archived: false, icon: 'groups', color: 'teal'};
  }

  ordered<T extends { id: number }>(groups: T[], archived = false) {
    return groups.filter(g => this.get(g.id).archived === archived)
      .sort((a, b) => Number(this.get(b.id).pinned) - Number(this.get(a.id).pinned));
  }
}

import {InjectionToken, Signal} from '@angular/core';
import {User} from './user.model';
import {Expense} from './expense.model';
import {Currency} from './currency.model';

import {Balance} from './dashboard.model';

export const GROUP_MEMBERSHIPS = new InjectionToken<Signal<Group[]>>('Group memberships');

export interface Group {
  balances?: Balance[];
  id: number;
  name: string;
  description?: string;
  members: User[];
  expenses?: Expense[];
  createdAt?: Date;
  updatedAt?: Date;
  createdBy?: User;
  isPublic?: boolean;
  defaultCurrency?: Currency;
  currencies?: Currency[];
  viewToken?: string;
}

export interface GroupExpenses {
  group: Group;
  expenses: Expense[];
}

export interface CreateGroupRequest {
  name: string;
  description?: string;
  isPublic: boolean;
  defaultCurrency: Currency;
  currencies: Currency[];
  members: { userId?: number; userName: string; email?: string }[];
  sendInvitationEmail: boolean;
}

export interface UpdateGroupRequest {
  name?: string;
  description?: string;
  isPublic?: boolean;
  members: {
    userId?: number;
    userName: string;
    email: string;
  }[];
}

export interface CreateGroupRequest {
  name: string;
  members: {
    userId?: number;
    userName: string;
    email?: string;
  }[];
}

export interface GroupResponse {
  id: number;
  name: string;
  members: {
    id: number;
    username: string;
    email: string;
    name: string;
    surname: string;
    role: string;
  }[];
  expenses?: Expense[];
  createdAt?: Date;
  updatedAt?: Date;
  createdBy?: {
    id: number;
    username: string;
    email: string;
    name: string;
    surname: string;
    role: string;
  };
}

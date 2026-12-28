export interface Snapshot {
  title: string;
  description: string | null;
  visible: boolean | null;
  currencies: string[] | null;
  amount: number | null;
  currency: string;
  date: string | null;
  payerId: number | null;
  payer: string | null;
  category: string | null;
  paid: boolean;
  people: { id: number; name: string; share: number | null }[];
}

export interface Change {
  id: number;
  groupId: number;
  actor: string;
  time: string;
  kind: 'GROUP_CREATED' | 'GROUP_EDITED' | 'CREATED' | 'EDITED' | 'DELETED' | 'SETTLED' | 'UNDONE';
  before: Snapshot | null;
  after: Snapshot | null;
  undoable: boolean;
}

export interface Entry {
  id: number;
  groupId: number;
  title: string;
  date: string;
  category: string;
  currency: string;
  amount: number;
  payerId: number;
  payer: string;
  myShare: number;
  paid: boolean;
  participants: number[];
}

export interface Analytics {
  entries: Entry[];
  movements: { groupId: number; currency: string; month: string; change: number }[];
}

export interface Balance {
  currency: string;
  amount: number;
}

export interface Dashboard {
  name: string | null;
  totals: { currency: string; incoming: number; outgoing: number; net: number }[];
  groups: { id: number; name: string; balances: Balance[] }[];
  transfers: (Balance & { groupId: number; personId: number; name: string })[];
  activity: (Balance & {
    id: number;
    groupId: number;
    description: string;
    payer: string;
    time: string;
    paid: boolean;
  })[];
  estimatedPln: number | null;
}

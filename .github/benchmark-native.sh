#!/usr/bin/env bash
# Called by bash .github/smoke-native.sh --benchmark IMAGE
set -euo pipefail
out=$(mktemp)
trap 'rm -f "$out"' EXIT
db=$1
app=$2
sql() { docker exec -i "$db" psql -XAtq -U postgres -v ON_ERROR_STOP=1 "$@"; }
sql <<'SQL'
CREATE EXTENSION pg_stat_statements;
INSERT INTO users (username,email,password,name,enabled,role)
SELECT 'u'||i,'u'||i||'@example.invalid','unused','User '||i,true,'USER' FROM generate_series(3,4) i;
INSERT INTO groups (name,default_currency,created_by_id,created_at,is_public)
SELECT 'Group '||i,'PLN',2,'2026-01-01',false FROM generate_series(1,10) i;
INSERT INTO group_currencies SELECT id,'PLN' FROM groups;
INSERT INTO group_users SELECT g.id,u.id FROM groups g CROSS JOIN users u;
INSERT INTO expenses (payer_id,amount,description,date,currency,group_id,created_at,is_paid,category)
SELECT 1+i%4,4*(1+i%31),'Item '||i,t,'PLN',1+(i-1)/1000,t,i%5=0,'NO_CATEGORY_GENERAL'
FROM (SELECT i,timestamp '2026-04-01' + i*interval '1 minute' t FROM generate_series(1,10000) i) x;
INSERT INTO expense_splits (expense_id,user_id,amount_owed)
SELECT e.id,u.id,e.amount/4 FROM expenses e CROSS JOIN users u;
ANALYZE;
SQL
memory() { docker exec "$app" grep -E '^VmRSS|^VmHWM' /proc/1/status; }
memory
for path in v1/dashboard expenses/groups/1/settlement v1/analytics expenses/group/1 expenses/user/1 \
  'expenses/group/1/between?startDate=2026-04-01T00:00:00&endDate=2026-04-30T00:00:00'; do
  sql -c 'SELECT pg_stat_statements_reset()' >/dev/null
  docker exec "$app" sh -ec '
    for i in 1 2 3 4 5 6 7; do
      curl --max-time 60 -kfsS -b /tmp/cookies -o /tmp/result -w "%{time_total}\n" "https://localhost/api/$1"
    done
  ' sh "$path" > "$out"
  median=$(head -7 "$out" | tail -5 | LC_ALL=C sort -n | sed -n 3p)
  calls=$(sql -c "SELECT round(sum(calls)/7.0,2) FROM pg_stat_statements WHERE dbid=(SELECT oid FROM pg_database WHERE datname=current_database()) AND query NOT LIKE '%pg_stat_statements%'")
  # Normalize unordered collections only. Preserve the order of expense lists and recent activity.
  digest=$(docker exec "$app" cat /tmp/result | node -e '
    const data = JSON.parse(require("fs").readFileSync(0, "utf8"));
    const byId = (a,b) => a.id - b.id;
    data.groups?.sort(byId);
    data.transfers?.sort((a,b) => a.groupId - b.groupId || a.personId - b.personId);
    for (const e of Array.isArray(data.entries) ? data.entries : []) e.participants.sort((a,b) => a-b);
    if (data[0]?.expenses) data.sort((a,b) => a.group.id - b.group.id);
    if (process.argv[1].endsWith("/settlement")) {
      data.sort((a,b) => a.currency.localeCompare(b.currency) || a.from.localeCompare(b.from)
        || a.to.localeCompare(b.to) || a.amount - b.amount);
    }
    if (process.argv[1].includes("/between")) data.sort(byId);
    if (Array.isArray(data)) for (const e of data) {
      for (const item of e.expenses ?? []) {
        item.group.members.sort(byId);
        item.splits.sort(byId);
      }
      e.group?.members.sort(byId);
      e.splits?.sort(byId);
    }
    console.log(require("crypto").createHash("sha256").update(JSON.stringify(data)).digest("hex"));
  ' "$path")
  echo "$path median=${median}s SQL=$calls sha256=$digest"
  memory
done

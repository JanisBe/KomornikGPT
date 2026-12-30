const {execFileSync} = require('node:child_process');
const assert = require('node:assert/strict');
const {request} = require('./smoke-http.cjs');

// A valid access token would preload the owner and hide a broken lazy association.
const member = '/tmp/refreshed';
execFileSync('docker', ['exec', process.argv[2], 'sh', '-ec',
    'grep -E "JWT_REFRESH_TOKEN|XSRF-TOKEN" /tmp/cookies > /tmp/refreshed']);
request(member, '/api/auth/refresh', {});
const get = path => JSON.parse(request(member, path));
const current = get('/api/auth/user');
assert.equal(current.email, 'smoke@example.invalid');

// Use a different creator and payer so the authenticated User cannot mask missing fetches.
const owner = '/tmp/owner';
request(owner, '/index.html');
const other = JSON.parse(request(owner, '/api/auth/login', {email: 'other@example.invalid', password: 'test-only'}));
request(owner, '/api/auth/user');
const group = JSON.parse(request(owner, '/api/groups', {
    name: 'Shared', isPublic: false, currencies: ['PLN'], defaultCurrency: 'PLN',
    members: [{userId: current.id}], sendInvitationEmail: false
}, 'POST', 201));
const entry = {
    description: 'Sample', amount: 25, currency: 'PLN', date: '2026-04-15T10:00:00',
    payerId: other.id, groupId: group.id, category: 'NO_CATEGORY_GENERAL',
    splits: [{userId: current.id, amountOwed: 10}, {userId: other.id, amountOwed: 15}]
};
const expense = JSON.parse(request(member, '/api/expenses', entry));
const byGroup = '/api/expenses/group/' + group.id;
const byPayer = '/api/expenses/user/' + other.id;
const interval = '/between?startDate=2026-04-01T00:00:00&endDate=2026-05-01T00:00:00';
assert.equal(get(byGroup)[0].group.createdBy.id, other.id);
assert.equal(get(byGroup + interval)[0].splits.length, 2);
assert.equal(get(byPayer)[0].expenses[0].id, expense.id);
assert.equal(get(byPayer + interval)[0].payer.id, other.id);
assert.equal(get('/api/expenses/groups/' + group.id + '/settlement')[0].amount, 10);
assert.equal(get('/api/v1/dashboard').totals[0].net, -10);
assert.equal(get('/api/v1/analytics').entries[0].myShare, 10);
assert.ok(Array.isArray(get('/api/v1/category-preferences').entries));
assert.equal(JSON.parse(request(member, '/api/v1/expenses/similar', entry)), true);
const notes = '/api/v1/expenses/' + expense.id + '/notes';
request(member, notes, new URLSearchParams({body: 'Comment'}), 'POST', 204);
assert.equal(get(notes)[0].body, 'Comment');
request(member, '/api/expenses/' + expense.id, {...entry, description: 'Updated'}, 'PUT');
const [edit] = get('/api/v1/activity?groupId=' + group.id);
assert.equal(edit.before.title, entry.description);
request(member, '/api/v1/activity/' + edit.id + '/undo', {}, 'POST', 204);
assert.equal(get(byGroup)[0].description, entry.description);
request(member, '/api/expenses/' + expense.id, undefined, 'DELETE', 204);
const [removed] = get('/api/v1/activity?groupId=' + group.id);
request(member, '/api/v1/activity/' + removed.id + '/undo', {}, 'POST', 204);
const [restored] = get(byGroup);
assert.equal(get('/api/v1/expenses/' + restored.id + '/notes')[0].body, 'Comment');
request(member, '/api/expenses/groups/' + group.id + '/settle', {}, 'POST', 204);
assert.equal(get(byGroup)[0].isPaid, true);
assert.deepEqual(get('/api/v1/dashboard').totals, []);
assert.deepEqual(get('/api/expenses/groups/' + group.id + '/settlement'), []);
assert.equal(get('/api/v1/analytics').entries[0].paid, true);
console.log('Refresh, group membership, expenses, history, undo and settlement OK');

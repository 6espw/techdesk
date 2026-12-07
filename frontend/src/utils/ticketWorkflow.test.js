// Regression tests for the workflow panel (run with: npm test). Uses Node's built-in test runner.
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { applyPendingChanges, getPendingChanges, hasPendingChanges, initialDraft, singleFlight } from './ticketWorkflow.js';

const ticket = { id: 7, status: 'OPEN', assignee: { id: 2, fullName: 'Sam Taylor' } };

function fakeApi() {
  const calls = [];
  return {
    calls,
    assignTicket: async (id, assigneeId) => { calls.push(['assign', id, assigneeId]); },
    changeTicketStatus: async (id, status) => { calls.push(['status', id, status]); },
  };
}

test('an untouched draft has no pending changes (Apply stays disabled)', () => {
  assert.equal(hasPendingChanges(getPendingChanges(ticket, initialDraft(ticket))), false);
  const unassigned = { ...ticket, assignee: null };
  assert.equal(hasPendingChanges(getPendingChanges(unassigned, initialDraft(unassigned))), false);
});

test('selecting a technician only changes the local draft', () => {
  const draft = { ...initialDraft(ticket), assigneeId: '3' };
  assert.deepEqual(getPendingChanges(ticket, draft), { assigneeId: 3 });
});

test('selecting the current assignee again is not a change', () => {
  assert.deepEqual(getPendingChanges(ticket, { status: '', assigneeId: '2' }), {});
});

test('unassigning and changing status are both collected', () => {
  assert.deepEqual(getPendingChanges(ticket, { status: 'RESOLVED', assigneeId: '' }), { assigneeId: null, status: 'RESOLVED' });
});

test('apply sends the assignment before the status change', async () => {
  const api = fakeApi();
  await applyPendingChanges(7, { assigneeId: 3, status: 'CLOSED' }, api);
  assert.deepEqual(api.calls, [['assign', 7, 3], ['status', 7, 'CLOSED']]);
});

test('apply without changes makes no API call', async () => {
  const api = fakeApi();
  await applyPendingChanges(7, {}, api);
  assert.deepEqual(api.calls, []);
});

test('a double click submits only once', async () => {
  let runs = 0;
  let release;
  const submit = singleFlight(() => { runs += 1; return new Promise((resolve) => { release = resolve; }); });
  const first = submit();
  await submit();
  release();
  await first;
  assert.equal(runs, 1);
  const second = submit();
  release();
  await second;
  assert.equal(runs, 2, 'a new submission is possible once the previous one finished');
});

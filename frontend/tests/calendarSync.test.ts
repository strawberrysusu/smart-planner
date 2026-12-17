import assert from 'node:assert/strict'
import { test } from 'node:test'
import { applyUpdate, type MonthUpdate } from '../src/calendarSync.ts'

test('apply deletions and ordered updates without changing the previous baseline', () => {
  const previous = {
    month: '2030-12',
    labels: [{ id: 1, name: 'A', color: 'green' }, { id: 2, name: 'B', color: 'blue' }],
    dayLabels: [{ date: '2030-12-01', labelId: 1 }],
    schedules: [{ id: 3, date: '2030-12-01', title: 'A', startTime: '12:00',
      endTime: null, remindMinutes: null, privateToMe: false, revision: 0 }],
  }
  const update: MonthUpdate = {
    month: previous.month, cursor: 'next', reset: false,
    labels: { upserts: [{ id: 1, name: 'C', color: 'green' }], deleted: [], order: [2, 1] },
    dayLabels: { upserts: [], deleted: ['2030-12-01'] },
    schedules: { upserts: [], deleted: [3] },
  }
  const next = applyUpdate(previous, update)
  assert.deepEqual(next.labels.map(row => row.name), ['B', 'C'])
  assert.deepEqual(next.dayLabels, [])
  assert.deepEqual(next.schedules, [])
  assert.equal(previous.schedules.length, 1)
  const empty = { upserts: [], deleted: [] }
  assert.deepEqual(applyUpdate(previous, { ...update, reset: true, labels: empty,
    schedules: empty, dayLabels: empty }), { month: previous.month, labels: [], schedules: [], dayLabels: [] })
})

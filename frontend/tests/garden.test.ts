import assert from 'node:assert/strict'
import { test } from 'node:test'
import {
  startGarden,
  restoreGarden,
  recordFor,
  trackedDays,
  settle,
  stage,
  milestones,
  resizeRange,
  validRange,
  buy,
  wear,
  catalog,
} from '../src/garden/garden.ts'

test('closed days earn once at inclusive limits, including after absence', () => {
  const start = startGarden('2026-12-01', 10)
  const loads = [2.9, 3, 7, 7.1, 11, 4]
  const end = settle(start, start.next, '2026-12-06', loads, 10)
  assert.equal(end.dew, 30)
  assert.equal(end.current.days.length, 5)
  assert.equal(settle(end, start.next, '2026-12-06', loads, 10), end)
  assert.equal(settle(end, end.next, end.next, [4], 10), end)
  assert.equal(settle(end, end.next, '2026-12-08', [NaN, 4], 10), end)
})
test('inventory persists and final outfits and stages freeze across leap month rollover', () => {
  const bow = catalog.find((item) => item[0] === 'bow')!
  const start = startGarden('2028-02-16', 10)
  assert.equal(buy(start, bow), start)
  assert.equal(wear(start, bow), start)
  const teen = settle(start, start.next, '2028-02-23', Array(7).fill(5), 10)
  assert.equal(stage(teen.current), 1)
  const dressed = wear(buy(teen, bow), bow)
  assert.equal(buy(dressed, bow), dressed)
  const march = settle(dressed, dressed.next, '2028-03-02', Array(8).fill(5), 10)
  assert.equal(march.dew, 140)
  assert.equal(march.shelf[0].look.knot, 'bow')
  assert.equal(stage(march.shelf[0]), 2)
  assert.equal(stage(march.current), 0)
  assert.equal(march.current.look.knot, 'twine')
  assert.equal(wear(wear(march, bow), bow).current.look.knot, undefined)
})

test('weekday thresholds vary, weekends grow, over range pays half without growth', () => {
  assert.deepEqual(milestones('2026-02'), [0, 7, 14])
  assert.deepEqual(milestones('2026-12'), [0, 8, 16])
  const g = startGarden('2026-12-05', 10)
  const result = settle(g, g.next, '2026-12-08', [3, 7, 12], 10)
  assert.equal(result.current.balanced, 2)
  assert.equal(result.current.over, 1)
  assert.equal(result.current.earned, 25)
  assert.deepEqual(
    result.current.days.map((d) => d.reward),
    [10, 10, 5],
  )
  assert.equal(validRange({ low: 0, high: 7 }, 10), false)
  assert.equal(validRange({ low: 4, high: 4 }, 10), false)
  assert.equal(validRange({ low: 4, high: 11 }, 10), false)
  assert.deepEqual(resizeRange({ low: 8, high: 9 }, 6), { low: 5, high: 6 })
})

test('settled records retain their original range and earnings across later settings and purchases', () => {
  const start = startGarden('2026-12-30', 10)
  const last = settle(start, start.next, '2026-12-31', [7], 10)
  const next = settle({ ...last, low: 2, high: 6 }, last.next, '2027-01-01', [7], 8)
  const spent = buy(
    next,
    catalog.find((item) => item[0] === 'rose')!,
  )
  assert.equal(spent.dew, 0)
  assert.equal(spent.shelf[0].earned, 15)
  assert.deepEqual(
    spent.shelf[0].days.map((d) => [d.limit, d.low, d.high, d.zone]),
    [
      [10, 3, 7, 'ideal'],
      [8, 2, 6, 'over'],
    ],
  )
  assert.equal(spent.current.days.length, 0)
})

test('first preview numeric day counts reopen without resetting the wallet or replaying rewards', () => {
  const base = startGarden('2026-12-18', 10)
  const current = { month: '2026-12', days: 0, balanced: 0, look: base.current.look }
  const old = { ...current, month: '2026-07', days: 20, balanced: 14 }
  const restored = restoreGarden({ ...base, current, shelf: [old], dew: 30 })
  assert.equal(recordFor(restored, base.next), undefined)
  assert.equal(stage(restored.current), 0)
  assert.equal(stage(restored.shelf[0]), 2)
  assert.equal(trackedDays(restored.shelf[0]), 20)
  assert.equal(restored.shelf[0].earned, 140)
  const next = settle(restored, base.next, '2026-12-19', [4], 10)
  assert.equal(next.dew, 40)
  assert.deepEqual(restoreGarden(next), next)
})
